package com.ridecopilot

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import android.view.Display
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Read-only on-device OCR fallback for driver apps that draw fares, distances, or destinations
 * on a Canvas / obfuscated view hierarchy. Uses Android 11+ AccessibilityService.takeScreenshot()
 * (no MediaProjection prompt, no automated clicks) + Google ML Kit Text Recognition.
 */
object OfferOcrFallback {

    private const val TAG = "OfferOcrFallback"
    private const val MIN_INTERVAL_MS = 2_500L

    private val executor by lazy { Executors.newSingleThreadExecutor() }
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val inFlight = AtomicBoolean(false)

    @Volatile
    private var lastAttemptMs: Long = 0L

    fun tryFallbackIfNeeded(
        service: AccessibilityService,
        packageName: String,
        accessibilityLines: List<String>,
        parserConfig: ParserConfig
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val appCtx = service.applicationContext
        val config = ConfigStore(appCtx)
        if (!config.copilotEnabled || config.isPausedNow() || !config.ocrFallbackEnabled) return

        // Only run OCR when accessibility text did not parse into an offer.
        val diag = RideOfferParser.parseWithDiagnosis(packageName, accessibilityLines, parserConfig)
        if (diag.offer != null) return

        // Run OCR if accessibility tree was sparse OR had a trigger word but missed fare/distance.
        val shouldTryOcr = accessibilityLines.size <= 6 ||
            diag.failReason == "no_fare_matched" ||
            diag.failReason == "no_distance_matched"
        if (!shouldTryOcr) return

        val now = System.currentTimeMillis()
        if ((now - lastAttemptMs) < MIN_INTERVAL_MS) return
        if (!inFlight.compareAndSet(false, true)) return
        lastAttemptMs = now

        runCatching {
            service.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                executor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                        var softwareBitmap: Bitmap? = null
                        try {
                            val hwBuffer = screenshot.hardwareBuffer
                            val colorSpace = screenshot.colorSpace
                            val wrapped = try {
                                Bitmap.wrapHardwareBuffer(hwBuffer, colorSpace)
                            } finally {
                                runCatching { hwBuffer.close() }
                            }
                            if (wrapped == null) {
                                inFlight.set(false)
                                return
                            }
                            softwareBitmap = wrapped.copy(Bitmap.Config.ARGB_8888, false)
                            wrapped.recycle()
                            if (softwareBitmap == null) {
                                inFlight.set(false)
                                return
                            }

                            val bitmapRef = softwareBitmap
                            val inputImage = InputImage.fromBitmap(bitmapRef, 0)
                            recognizer.process(inputImage)
                                .addOnSuccessListener(executor) { visionText ->
                                    try {
                                        val ocrLines = visionText.textBlocks
                                            .flatMap { it.lines }
                                            .map { it.text.trim() }
                                            .filter { it.isNotEmpty() }
                                        if (ocrLines.isNotEmpty()) {
                                            val merged = (accessibilityLines + ocrLines).distinct()
                                            OfferDispatcher.processLines(
                                                appCtx,
                                                "Overlay/OCR",
                                                packageName,
                                                merged
                                            )
                                        }
                                    } finally {
                                        runCatching { bitmapRef.recycle() }
                                        inFlight.set(false)
                                    }
                                }
                                .addOnFailureListener(executor) { err ->
                                    Log.w(TAG, "ML Kit OCR failed: ${err.message}")
                                    runCatching { bitmapRef.recycle() }
                                    inFlight.set(false)
                                }
                        } catch (t: Throwable) {
                            Log.w(TAG, "Screenshot OCR processing error: ${t.message}")
                            runCatching { softwareBitmap?.recycle() }
                            inFlight.set(false)
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        Log.d(TAG, "takeScreenshot failed with code=$errorCode")
                        inFlight.set(false)
                    }
                }
            )
        }.onFailure { err ->
            Log.w(TAG, "takeScreenshot threw: ${err.message}")
            inFlight.set(false)
        }
    }
}
