package com.example.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import kotlin.math.roundToInt

enum class EqualizerPreset {
    FLAT,
    BASS,
    VOCAL,
    ACOUSTIC,
    ELECTRONIC,
    CUSTOM,
}

data class EqBandUi(
    val index: Int,
    val centerFreqHz: Int,
    val levelMb: Int,
) {
    val label: String
        get() = if (centerFreqHz >= 1000) {
            val khz = centerFreqHz / 1000.0
            if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else String.format(java.util.Locale.US, "%.1f kHz", khz)
        } else {
            "$centerFreqHz Hz"
        }
}

data class EqualizerUiState(
    val isAvailable: Boolean = false,
    val isEnabled: Boolean = false,
    val preset: EqualizerPreset = EqualizerPreset.FLAT,
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val bands: List<EqBandUi> = emptyList(),
    val bassBoostStrength: Int = 0, // 0..1000
)

/**
 * Pure Kotlin curve generator mapping preset curves onto any device's band count/range.
 */
object EqualizerPresetCurves {
    fun curveFor(preset: EqualizerPreset, bandCount: Int, minMb: Int, maxMb: Int): List<Int> {
        if (bandCount <= 0) return emptyList()
        // Normalized 5-point curve in [-1.0, 1.0]
        val anchors = when (preset) {
            EqualizerPreset.FLAT, EqualizerPreset.CUSTOM -> listOf(0f, 0f, 0f, 0f, 0f)
            EqualizerPreset.BASS -> listOf(0.55f, 0.35f, 0.05f, -0.05f, 0.0f)
            EqualizerPreset.VOCAL -> listOf(-0.15f, 0.05f, 0.40f, 0.35f, 0.05f)
            EqualizerPreset.ACOUSTIC -> listOf(0.25f, 0.10f, 0.15f, 0.25f, 0.30f)
            EqualizerPreset.ELECTRONIC -> listOf(0.45f, 0.25f, -0.10f, 0.20f, 0.45f)
        }
        return List(bandCount) { idx ->
            val pos = if (bandCount == 1) 0f else idx.toFloat() / (bandCount - 1).toFloat()
            val scaledPos = pos * (anchors.lastIndex)
            val lowIdx = scaledPos.toInt().coerceIn(0, anchors.lastIndex)
            val highIdx = (lowIdx + 1).coerceIn(0, anchors.lastIndex)
            val frac = scaledPos - lowIdx
            val norm = anchors[lowIdx] + (anchors[highIdx] - anchors[lowIdx]) * frac
            val raw = if (norm >= 0f) norm * maxMb else -norm * minMb
            raw.roundToInt().coerceIn(minMb, maxMb)
        }
    }
}

/**
 * Hardware-backed AudioEffect wrapper attached to ExoPlayer's audio session ID.
 * Fails gracefully when a device or audio output doesn't support Equalizer/BassBoost.
 */
class EqualizerEngine {
    private var attachedSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    private var lastState = EqualizerUiState()

    fun attach(audioSessionId: Int): EqualizerUiState {
        if (audioSessionId <= 0) return lastState.copy(isAvailable = false)
        if (audioSessionId == attachedSessionId && equalizer != null) {
            return lastState
        }
        release()
        attachedSessionId = audioSessionId
        return try {
            val eq = Equalizer(0, audioSessionId)
            val range = eq.bandLevelRange
            val minMb = range.getOrNull(0)?.toInt() ?: -1500
            val maxMb = range.getOrNull(1)?.toInt() ?: 1500
            val count = eq.numberOfBands.toInt().coerceAtLeast(0)
            val bands = if (lastState.bands.size == count && lastState.preset != EqualizerPreset.FLAT) {
                lastState.bands.mapIndexed { idx, band ->
                    val clamped = band.levelMb.coerceIn(minMb, maxMb)
                    eq.setBandLevel(idx.toShort(), clamped.toShort())
                    EqBandUi(idx, eq.getCenterFreq(idx.toShort()) / 1000, clamped)
                }
            } else if (lastState.preset != EqualizerPreset.FLAT && lastState.preset != EqualizerPreset.CUSTOM) {
                val presetLevels = EqualizerPresetCurves.curveFor(lastState.preset, count, minMb, maxMb)
                List(count) { idx ->
                    val freqHz = eq.getCenterFreq(idx.toShort()) / 1000
                    val level = presetLevels.getOrElse(idx) { 0 }.coerceIn(minMb, maxMb)
                    eq.setBandLevel(idx.toShort(), level.toShort())
                    EqBandUi(idx, freqHz, level)
                }
            } else {
                List(count) { idx ->
                    val freqHz = eq.getCenterFreq(idx.toShort()) / 1000
                    val level = eq.getBandLevel(idx.toShort()).toInt()
                    EqBandUi(idx, freqHz, level)
                }
            }
            eq.enabled = lastState.isEnabled
            equalizer = eq

            val bb = runCatching {
                BassBoost(0, audioSessionId).apply {
                    if (strengthSupported) {
                        setStrength(lastState.bassBoostStrength.coerceIn(0, 1000).toShort())
                    }
                    enabled = lastState.isEnabled && lastState.bassBoostStrength > 0
                }
            }.getOrNull()
            bassBoost = bb

            lastState = lastState.copy(
                isAvailable = true,
                minLevelMb = minMb,
                maxLevelMb = maxMb,
                bands = bands,
            )
            lastState
        } catch (_: Exception) {
            attachedSessionId = 0
            lastState = lastState.copy(isAvailable = false)
            lastState
        }
    }

    fun restorePreferences(
        enabled: Boolean,
        preset: EqualizerPreset,
        bassBoostStrength: Int,
    ): EqualizerUiState {
        val clampedBass = bassBoostStrength.coerceIn(0, 1000)
        lastState = lastState.copy(
            isEnabled = enabled,
            preset = preset,
            bassBoostStrength = clampedBass,
        )
        equalizer?.let { eq ->
            if (preset != EqualizerPreset.CUSTOM) {
                val count = lastState.bands.size
                val levels = EqualizerPresetCurves.curveFor(preset, count, lastState.minLevelMb, lastState.maxLevelMb)
                val updatedBands = lastState.bands.mapIndexed { idx, band ->
                    val mb = levels.getOrElse(idx) { 0 }
                    runCatching { eq.setBandLevel(idx.toShort(), mb.toShort()) }
                    band.copy(levelMb = mb)
                }
                lastState = lastState.copy(bands = updatedBands)
            }
            runCatching { eq.enabled = enabled }
        }
        bassBoost?.let { bb ->
            runCatching {
                if (bb.strengthSupported) bb.setStrength(clampedBass.toShort())
                bb.enabled = enabled && clampedBass > 0
            }
        }
        return lastState
    }

    fun setEnabled(enabled: Boolean): EqualizerUiState {
        runCatching { equalizer?.enabled = enabled }
        runCatching { bassBoost?.enabled = enabled && lastState.bassBoostStrength > 0 }
        lastState = lastState.copy(isEnabled = enabled)
        return lastState
    }

    fun applyPreset(preset: EqualizerPreset): EqualizerUiState {
        val count = lastState.bands.size
        val levels = EqualizerPresetCurves.curveFor(preset, count, lastState.minLevelMb, lastState.maxLevelMb)
        val updatedBands = lastState.bands.mapIndexed { idx, band ->
            val mb = levels.getOrElse(idx) { 0 }
            runCatching { equalizer?.setBandLevel(idx.toShort(), mb.toShort()) }
            band.copy(levelMb = mb)
        }
        val nextEnabled = preset != EqualizerPreset.FLAT || lastState.bassBoostStrength > 0 || lastState.isEnabled
        val nextBass = if (preset == EqualizerPreset.BASS && lastState.bassBoostStrength < 400) 450 else if (preset == EqualizerPreset.FLAT) 0 else lastState.bassBoostStrength
        runCatching {
            equalizer?.enabled = nextEnabled
            bassBoost?.let {
                if (it.strengthSupported) it.setStrength(nextBass.coerceIn(0, 1000).toShort())
                it.enabled = nextEnabled && nextBass > 0
            }
        }
        lastState = lastState.copy(
            preset = preset,
            bands = updatedBands,
            bassBoostStrength = nextBass,
            isEnabled = nextEnabled,
        )
        return lastState
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int): EqualizerUiState {
        val clamped = levelMb.coerceIn(lastState.minLevelMb, lastState.maxLevelMb)
        runCatching {
            equalizer?.setBandLevel(bandIndex.toShort(), clamped.toShort())
            if (!lastState.isEnabled) equalizer?.enabled = true
        }
        val updated = lastState.bands.map {
            if (it.index == bandIndex) it.copy(levelMb = clamped) else it
        }
        lastState = lastState.copy(
            isEnabled = true,
            preset = EqualizerPreset.CUSTOM,
            bands = updated,
        )
        return lastState
    }

    fun setBassBoost(strength: Int): EqualizerUiState {
        val clamped = strength.coerceIn(0, 1000)
        runCatching {
            bassBoost?.let {
                if (it.strengthSupported) it.setStrength(clamped.toShort())
                it.enabled = lastState.isEnabled && clamped > 0
            }
        }
        lastState = lastState.copy(bassBoostStrength = clamped)
        return lastState
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        attachedSessionId = 0
    }
}
