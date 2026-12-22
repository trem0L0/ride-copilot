package com.ridecopilot

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.PowerManager
import android.util.Log
import android.view.Display
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * Read-only on-device OCR fallback for driver apps that draw fares, distances, or destinations
 * on a Canvas / obfuscated view hierarchy. Uses Android 11+ AccessibilityService.takeScreenshot()
 * (no MediaProjection prompt, no automated clicks) + Google ML Kit Text Recognition.
 */
object OfferOcrFallback {

    private const val TAG = "OfferOcrFallback"
    private const val BASE_INTERVAL_MS = 3_500L
    private const val WINDOW_CHANGE_INTERVAL_MS = 2_000L
    private const val MAX_ATTEMPTS_PER_SCREEN = 3
    private const val MAX_OCR_WIDTH_PX = 720

    // Passive words that appear on idle home/earnings screens; any other trigger from parser_config.json counts as an offer signal
    private val PASSIVE_HOME_TRIGGERS = setOf(
        "captain", "wallet", "ride", "trip", "delivery",
        "cash", "upi", "prepaid", "moto", "uber go", "parcel"
    )

    private val executor by lazy { Executors.newSingleThreadExecutor() }
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val inFlight = AtomicBoolean(false)

    @Volatile
    private var lastAttemptMs: Long = 0L

    @Volatile
    private var lastScreenKey: String = ""

    @Volatile
    private var consecutiveMisses: Int = 0

    internal fun shouldTriggerForDiagnosis(
        accessibilityLines: List<String>,
        diag: OfferParseDiagnosis
    ): Boolean {
        if (diag.offer != null) return false
        if (accessibilityLines.size <= 6) return true
        if (diag.failReason != "no_fare_matched" && diag.failReason != "no_distance_matched") {
            return false
        }
        val hasOfferTrigger = diag.matchedTriggers.any { it !in PASSIVE_HOME_TRIGGERS }
        if (hasOfferTrigger) return true
        // If only passive words matched (e.g. "Captain" + "₹520" on idle earnings screen), require a distance signal too
        return diag.extractedDistancesKm.isNotEmpty()
    }

    internal fun backoffIntervalMs(misses: Int, isWindowStateChange: Boolean): Long = when {
        misses <= 0 && isWindowStateChange -> WINDOW_CHANGE_INTERVAL_MS
        misses <= 0 -> BASE_INTERVAL_MS
        misses == 1 -> 10_000L
        else -> 30_000L
    }

    internal fun canAttemptOnScreen(
        sameScreen: Boolean,
        misses: Int,
        elapsedMs: Long,
        isWindowStateChange: Boolean
    ): Boolean {
        if (sameScreen && !isWindowStateChange && misses >= MAX_ATTEMPTS_PER_SCREEN) return false
        val effectiveMisses = if (sameScreen) misses else 0
        return elapsedMs >= backoffIntervalMs(effectiveMisses, isWindowStateChange)
    }

    fun tryFallbackIfNeeded(
        service: AccessibilityService,
        packageName: String,
        accessibilityLines: List<String>,
        parserConfig: ParserConfig,
        isWindowStateChange: Boolean = false
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val appCtx = service.applicationContext
        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm?.isInteractive == false) return
        val config = ConfigStore(appCtx)
        if (!config.copilotEnabled || config.isPausedNow() || !parserConfig.tuning.ocrFallbackEnabled || !config.ocrFallbackEnabled) return

        // Only run OCR when accessibility text did not parse into an offer.
        val diag = RideOfferParser.parseWithDiagnosis(packageName, accessibilityLines, parserConfig)
        if (diag.offer != null) {
            consecutiveMisses = 0
            lastScreenKey = ""
            return
        }

        if (!shouldTriggerForDiagnosis(accessibilityLines, diag)) return

        val now = System.currentTimeMillis()
        val screenKey = "$packageName|${accessibilityLines.hashCode()}"
        val sameScreen = (screenKey == lastScreenKey)
        if (!canAttemptOnScreen(sameScreen, consecutiveMisses, now - lastAttemptMs, isWindowStateChange)) {
            return
        }
        if (!inFlight.compareAndSet(false, true)) return
        if (!sameScreen) {
            lastScreenKey = screenKey
            consecutiveMisses = 0
        }
        lastAttemptMs = now

        runCatching {
            service.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                executor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                        var ocrBitmap: Bitmap? = null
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
                            val fullBitmap = wrapped.copy(Bitmap.Config.ARGB_8888, false)
                            wrapped.recycle()
                            if (fullBitmap == null) {
                                inFlight.set(false)
                                return
                            }

                            // Downscale before ML Kit OCR to cut CPU/GPU & memory ~3-4x while keeping offer text legible
                            ocrBitmap = if (fullBitmap.width > MAX_OCR_WIDTH_PX) {
                                val targetH = (fullBitmap.height.toFloat() * MAX_OCR_WIDTH_PX / fullBitmap.width)
                                    .roundToInt().coerceAtLeast(1)
                                Bitmap.createScaledBitmap(fullBitmap, MAX_OCR_WIDTH_PX, targetH, true).also {
                                    if (it !== fullBitmap) fullBitmap.recycle()
                                }
                            } else {
                                fullBitmap
                            }

                            val bitmapRef = ocrBitmap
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
                                            val matched = RideOfferParser.parse(packageName, merged, parserConfig) != null
                                            if (matched) {
                                                consecutiveMisses = 0
                                            } else if (lastScreenKey == screenKey) {
                                                consecutiveMisses = (consecutiveMisses + 1).coerceAtMost(MAX_ATTEMPTS_PER_SCREEN)
                                            }
                                            OfferDispatcher.processLines(
                                                appCtx,
                                                "Overlay/OCR",
                                                packageName,
                                                merged
                                            )
                                        } else if (lastScreenKey == screenKey) {
                                            consecutiveMisses = (consecutiveMisses + 1).coerceAtMost(MAX_ATTEMPTS_PER_SCREEN)
                                        }
                                    } finally {
                                        runCatching { bitmapRef.recycle() }
                                        inFlight.set(false)
                                    }
                                }
                                .addOnFailureListener(executor) { err ->
                                    Log.w(TAG, "ML Kit OCR failed: ${err.message}")
                                    if (lastScreenKey == screenKey) {
                                        consecutiveMisses = (consecutiveMisses + 1).coerceAtMost(MAX_ATTEMPTS_PER_SCREEN)
                                    }
                                    runCatching { bitmapRef.recycle() }
                                    inFlight.set(false)
                                }
                        } catch (t: Throwable) {
                            Log.w(TAG, "Screenshot OCR processing error: ${t.message}")
                            runCatching { ocrBitmap?.recycle() }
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
