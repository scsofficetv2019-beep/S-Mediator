package com.example.player

import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class EqBandInfo(
    val index: Short,
    val centerFreqHz: Int,
    val minLevelMb: Short,
    val maxLevelMb: Short,
    val currentLevelMb: Short
)

data class AudioFxState(
    val isAvailable: Boolean = false,
    val eqEnabled: Boolean = true,
    val presets: List<String> = listOf("Flat", "Bass Boost", "Rock", "Pop", "Jazz", "Vocal", "Custom"),
    val selectedPresetIndex: Int = 0,
    val bands: List<EqBandInfo> = defaultBands(),
    val soundBoostPercent: Int = 0
) {
    companion object {
        private fun defaultBands() = listOf(
            EqBandInfo(0, 60, -1500, 1500, 0),
            EqBandInfo(1, 230, -1500, 1500, 0),
            EqBandInfo(2, 910, -1500, 1500, 0),
            EqBandInfo(3, 3600, -1500, 1500, 0),
            EqBandInfo(4, 14000, -1500, 1500, 0)
        )
    }
}

object AudioEffectsManager {

    private var equalizer: Equalizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var currentSessionId: Int = 0

    private val _state = MutableStateFlow(AudioFxState())
    val state: StateFlow<AudioFxState> = _state.asStateFlow()

    private val builtInPresetGains = mapOf(
        0 to listOf(0, 0, 0, 0, 0),           // Flat
        1 to listOf(750, 550, 100, 0, 150),  // Bass Boost
        2 to listOf(500, 250, -150, 400, 600), // Rock
        3 to listOf(-150, 300, 500, 350, -100), // Pop
        4 to listOf(350, 200, -200, 250, 450), // Jazz
        5 to listOf(-300, 100, 600, 450, 100)  // Vocal
    )

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == currentSessionId) return
        release()
        currentSessionId = audioSessionId

        runCatching {
            val eq = Equalizer(0, audioSessionId).apply { enabled = _state.value.eqEnabled }
            equalizer = eq

            val numBands = eq.numberOfBands.toInt().coerceAtLeast(0)
            val range = eq.bandLevelRange
            val minMb = range.getOrNull(0) ?: (-1500).toShort()
            val maxMb = range.getOrNull(1) ?: 1500.toShort()

            val currentBands = (0 until numBands).map { idx ->
                val bandIdx = idx.toShort()
                val savedLevel = _state.value.bands.getOrNull(idx)?.currentLevelMb ?: eq.getBandLevel(bandIdx)
                val clamped = savedLevel.coerceIn(minMb, maxMb)
                eq.setBandLevel(bandIdx, clamped)
                EqBandInfo(
                    index = bandIdx,
                    centerFreqHz = eq.getCenterFreq(bandIdx) / 1000,
                    minLevelMb = minMb,
                    maxLevelMb = maxMb,
                    currentLevelMb = clamped
                )
            }

            val le = LoudnessEnhancer(audioSessionId).apply {
                val boost = _state.value.soundBoostPercent
                enabled = boost > 0
                if (boost > 0) setTargetGain(boost * 18) // up to +1800 mB (~200%)
            }
            loudnessEnhancer = le

            _state.update {
                it.copy(
                    isAvailable = true,
                    bands = if (currentBands.isNotEmpty()) currentBands else it.bands
                )
            }
        }
    }

    fun setEqEnabled(enabled: Boolean) {
        runCatching { equalizer?.enabled = enabled }
        _state.update { it.copy(eqEnabled = enabled) }
    }

    fun selectPreset(index: Int) {
        val gains = builtInPresetGains[index]
        if (gains != null) {
            val bands = _state.value.bands.mapIndexed { i, band ->
                val target = (gains.getOrNull(i) ?: 0).toShort()
                    .coerceIn(band.minLevelMb, band.maxLevelMb)
                runCatching { equalizer?.setBandLevel(band.index, target) }
                band.copy(currentLevelMb = target)
            }
            _state.update { it.copy(selectedPresetIndex = index, bands = bands) }
        } else {
            _state.update { it.copy(selectedPresetIndex = index) }
        }
    }

    fun setBandLevel(bandIndex: Short, levelMb: Short) {
        val bands = _state.value.bands.map { band ->
            if (band.index == bandIndex) {
                val clamped = levelMb.coerceIn(band.minLevelMb, band.maxLevelMb)
                runCatching { equalizer?.setBandLevel(bandIndex, clamped) }
                band.copy(currentLevelMb = clamped)
            } else band
        }
        _state.update {
            it.copy(
                selectedPresetIndex = it.presets.lastIndex, // Custom
                bands = bands
            )
        }
    }

    fun setSoundBoost(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        runCatching {
            loudnessEnhancer?.apply {
                enabled = clamped > 0
                setTargetGain(clamped * 18)
            }
        }
        _state.update { it.copy(soundBoostPercent = clamped) }
    }

    fun applySavedSettings(presetIndex: Int, bandLevelsCsv: String, boostPercent: Int) {
        val parsed = bandLevelsCsv.split(",").mapNotNull { it.trim().toIntOrNull() }
        if (parsed.isNotEmpty()) {
            val updatedBands = _state.value.bands.mapIndexed { idx, band ->
                val lvl = (parsed.getOrNull(idx) ?: 0).toShort().coerceIn(band.minLevelMb, band.maxLevelMb)
                runCatching { equalizer?.setBandLevel(band.index, lvl) }
                band.copy(currentLevelMb = lvl)
            }
            _state.update {
                it.copy(
                    selectedPresetIndex = presetIndex,
                    bands = updatedBands,
                    soundBoostPercent = boostPercent
                )
            }
        } else {
            selectPreset(presetIndex)
            setSoundBoost(boostPercent)
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        loudnessEnhancer = null
        currentSessionId = 0
    }
}
