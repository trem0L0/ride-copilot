package com.ridecopilot

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Synthesizes instantly recognizable, crisp audio chimes for ride offers:
 * - playAccept: bright ascending major-fifth double chime ("ding-DING!") = GOOD RIDE
 * - playReject: low descending two-tone buzz-chime ("bonk-bonk") = BAD / FILTERED RIDE
 * Works 100% offline with zero external audio assets.
 */
object OfferSoundPlayer {

    private const val SAMPLE_RATE = 44100
    private val audioExecutor = Executors.newSingleThreadExecutor()

    private data class ToneStep(
        val freqHz: Double,
        val harmonicRatio: Double,
        val harmonicAmp: Double,
        val durationMs: Int,
        val gapAfterMs: Int,
        val volume: Double,
        val decayRate: Double
    )

    fun playForVerdict(context: Context, verdict: DecisionVerdict) {
        when (verdict) {
            DecisionVerdict.ACCEPT -> playGreen(context)
            DecisionVerdict.MAYBE -> playOrange(context)
            DecisionVerdict.DECLINE -> playRed(context)
        }
    }

    private val greenChime by lazy {
        // GREEN (Good): bright ascending major-fifth validation chime: A5 (880 Hz) -> E6 (1318.5 Hz)
        val steps = listOf(
            ToneStep(freqHz = 880.0, harmonicRatio = 2.0, harmonicAmp = 0.25, durationMs = 115, gapAfterMs = 20, volume = 0.85, decayRate = 4.5),
            ToneStep(freqHz = 1318.5, harmonicRatio = 2.0, harmonicAmp = 0.22, durationMs = 215, gapAfterMs = 0, volume = 0.90, decayRate = 3.8)
        )
        buildPcmBuffer(steps) to (steps.sumOf { it.durationMs + it.gapAfterMs } + 60)
    }

    private val orangeChime by lazy {
        // ORANGE (Maybe / Borderline): neutral mid-pitch double beep: F5 (698.5 Hz) -> F5 (698.5 Hz)
        val steps = listOf(
            ToneStep(freqHz = 698.5, harmonicRatio = 2.0, harmonicAmp = 0.16, durationMs = 110, gapAfterMs = 45, volume = 0.78, decayRate = 3.2),
            ToneStep(freqHz = 698.5, harmonicRatio = 2.0, harmonicAmp = 0.16, durationMs = 135, gapAfterMs = 0, volume = 0.78, decayRate = 3.2)
        )
        buildPcmBuffer(steps) to (steps.sumOf { it.durationMs + it.gapAfterMs } + 60)
    }

    private val redChime by lazy {
        // RED (Skip / Bad): low descending negative buzzer-chime: F#4 (370 Hz) -> C4 (261.6 Hz)
        val steps = listOf(
            ToneStep(freqHz = 370.0, harmonicRatio = 3.0, harmonicAmp = 0.18, durationMs = 125, gapAfterMs = 30, volume = 0.80, decayRate = 2.2),
            ToneStep(freqHz = 261.6, harmonicRatio = 3.0, harmonicAmp = 0.18, durationMs = 195, gapAfterMs = 0, volume = 0.82, decayRate = 2.4)
        )
        buildPcmBuffer(steps) to (steps.sumOf { it.durationMs + it.gapAfterMs } + 60)
    }

    fun playGreen(context: Context) = playCachedAsync { greenChime }

    fun playOrange(context: Context) = playCachedAsync { orangeChime }

    fun playRed(context: Context) = playCachedAsync { redChime }

    private fun playCachedAsync(provider: () -> Pair<ShortArray, Int>) {
        audioExecutor.execute {
            runCatching {
                val (pcm, totalMs) = provider()
                if (pcm.isEmpty()) return@runCatching
                val byteSize = pcm.size * 2
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                val track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(byteSize)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                try {
                    track.write(pcm, 0, pcm.size)
                    track.play()
                    Thread.sleep(totalMs.toLong())
                } finally {
                    runCatching { track.stop() }
                    runCatching { track.release() }
                }
            }
        }
    }

    private fun buildPcmBuffer(steps: List<ToneStep>): ShortArray {
        val totalSamples = steps.sumOf { ((it.durationMs + it.gapAfterMs) * SAMPLE_RATE) / 1000 }
        val buffer = ShortArray(totalSamples)
        var offset = 0
        for (step in steps) {
            val toneSamples = (step.durationMs * SAMPLE_RATE) / 1000
            val gapSamples = (step.gapAfterMs * SAMPLE_RATE) / 1000
            val attackSamples = (0.008 * SAMPLE_RATE).toInt().coerceAtLeast(1)
            val releaseSamples = (0.020 * SAMPLE_RATE).toInt().coerceAtLeast(1)
            for (i in 0 until toneSamples) {
                val t = i.toDouble() / SAMPLE_RATE.toDouble()
                val progress = i.toDouble() / toneSamples.toDouble()
                val attack = if (i < attackSamples) i.toDouble() / attackSamples.toDouble() else 1.0
                val release = if (i > toneSamples - releaseSamples) {
                    (toneSamples - i).toDouble() / releaseSamples.toDouble()
                } else 1.0
                val env = attack * release * exp(-step.decayRate * progress)
                val fundamental = sin(2.0 * PI * step.freqHz * t)
                val harmonic = step.harmonicAmp * sin(2.0 * PI * (step.freqHz * step.harmonicRatio) * t)
                val sample = ((fundamental + harmonic) / (1.0 + step.harmonicAmp)) * env * step.volume
                val clamped = sample.coerceIn(-1.0, 1.0)
                if (offset + i < buffer.size) {
                    buffer[offset + i] = (clamped * Short.MAX_VALUE).roundToInt().toShort()
                }
            }
            offset += toneSamples + gapSamples
        }
        return buffer
    }
}
