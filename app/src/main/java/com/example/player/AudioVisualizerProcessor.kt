package com.example.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin helper that turns PCM mono samples into smoothed normalized frequency/energy bands.
 */
object VisualizerBandMath {
    const val BAND_COUNT = 28

    /**
     * Evaluates a small set of Goertzel-like frequency bins across [samples] in [-1f, 1f],
     * writing normalized magnitudes into [out] without allocating.
     */
    fun computeBands(
        samples: FloatArray,
        sampleCount: Int,
        sampleRateHz: Int,
        out: FloatArray,
    ) {
        val count = out.size
        if (sampleCount <= 0 || count <= 0) {
            out.fill(0f)
            return
        }
        val n = min(sampleCount, samples.size)
        val safeSr = sampleRateHz.coerceAtLeast(8_000).toFloat()

        // Compute overall RMS so quiet passages still read naturally without clipping loud ones
        var energySum = 0f
        for (i in 0 until n) {
            val s = samples[i]
            energySum += s * s
        }
        val rms = sqrt((energySum / n).coerceAtLeast(0f))

        // Log-spaced center frequencies from ~65 Hz up to ~7 kHz
        val minFreq = 65.0
        val maxFreq = min(7_000.0, safeSr * 0.42)
        val ratio = maxFreq / minFreq
        val twoPi = Math.PI * 2.0

        for (b in 0 until count) {
            val t = if (count > 1) b.toDouble() / (count - 1).toDouble() else 0.0
            val freq = minFreq * Math.pow(ratio, t)
            val omega = twoPi * freq / safeSr
            val coeff = 2.0 * cos(omega)
            var s0: Double
            var s1 = 0.0
            var s2 = 0.0
            // Stride down when buffer is very large to keep CPU minimal
            val step = if (n > 256) 2 else 1
            var processed = 0
            var i = 0
            while (i < n) {
                s0 = samples[i].toDouble() + coeff * s1 - s2
                s2 = s1
                s1 = s0
                processed++
                i += step
            }
            val power = (s1 * s1 + s2 * s2 - coeff * s1 * s2).coerceAtLeast(0.0)
            val mag = if (processed > 0) sqrt(power) / (processed * 0.45) else 0.0
            // Blend bin magnitude with RMS for smooth musical response
            val tilted = mag * (0.85 + 0.55 * t) + rms * 0.55
            out[b] = tilted.toFloat().coerceIn(0f, 1f)
        }
    }

    fun smooth(previous: FloatArray, target: FloatArray, out: FloatArray, attack: Float = 0.55f, decay: Float = 0.16f) {
        val len = min(previous.size, min(target.size, out.size))
        for (i in 0 until len) {
            val p = previous[i]
            val t = target[i]
            val alpha = if (t > p) attack else decay
            out[i] = (p + (t - p) * alpha).coerceIn(0f, 1f)
        }
    }
}

/**
 * Zero-permission Media3 [BaseAudioProcessor] that taps the app's own decoded PCM audio stream
 * to drive the Canvas Visualizer theme without requesting RECORD_AUDIO.
 * Audio bytes are copied through untouched.
 */
@OptIn(UnstableApi::class)
class AudioVisualizerProcessor : BaseAudioProcessor() {

    private val scratchMono = FloatArray(512)
    private val scratchBands = FloatArray(VisualizerBandMath.BAND_COUNT)
    private val smoothedBands = FloatArray(VisualizerBandMath.BAND_COUNT)
    private var lastEmitNs = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        // Analyze a snapshot of the buffer without disturbing position for passthrough copy
        val nowNs = System.nanoTime()
        if (nowNs - lastEmitNs >= EMIT_INTERVAL_NS) {
            lastEmitNs = nowNs
            val dup = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
            val sampleCount = extractMonoSamples(dup, channels, inputAudioFormat.encoding)
            if (sampleCount > 0) {
                VisualizerBandMath.computeBands(
                    samples = scratchMono,
                    sampleCount = sampleCount,
                    sampleRateHz = inputAudioFormat.sampleRate,
                    out = scratchBands,
                )
                VisualizerBandMath.smooth(smoothedBands, scratchBands, smoothedBands)
                _bands.value = smoothedBands.copyOf()
            }
        }

        // Exact passthrough copy — audio is never altered
        val outBuffer = replaceOutputBuffer(remaining)
        outBuffer.put(inputBuffer)
        outBuffer.flip()
    }

    private fun extractMonoSamples(buffer: ByteBuffer, channels: Int, encoding: Int): Int {
        var outIdx = 0
        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val frameBytes = channels * 2
                while (buffer.remaining() >= frameBytes && outIdx < scratchMono.size) {
                    var sum = 0f
                    for (ch in 0 until channels) {
                        sum += buffer.short / 32768f
                    }
                    scratchMono[outIdx++] = (sum / channels).coerceIn(-1f, 1f)
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                val frameBytes = channels * 4
                while (buffer.remaining() >= frameBytes && outIdx < scratchMono.size) {
                    var sum = 0f
                    for (ch in 0 until channels) {
                        sum += buffer.float
                    }
                    scratchMono[outIdx++] = (sum / channels).coerceIn(-1f, 1f)
                }
            }
        }
        return outIdx
    }

    override fun onFlush() {
        // Keep last bands briefly or fade cleanly on seek
    }

    override fun onReset() {
        smoothedBands.fill(0f)
        _bands.value = FloatArray(VisualizerBandMath.BAND_COUNT)
    }

    companion object {
        private const val EMIT_INTERVAL_NS = 33_000_000L // ~30 fps
        private val _bands = MutableStateFlow(FloatArray(VisualizerBandMath.BAND_COUNT))
        val bands: StateFlow<FloatArray> = _bands.asStateFlow()

        fun clearLevels() {
            _bands.value = FloatArray(VisualizerBandMath.BAND_COUNT)
        }
    }
}
