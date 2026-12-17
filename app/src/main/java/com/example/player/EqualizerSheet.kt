package com.example.player

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSheet(
    onDismiss: () -> Unit,
    onSettingsChanged: (presetIndex: Int, bandLevels: List<Int>, soundBoostPercent: Int) -> Unit
) {
    val fxState by AudioEffectsManager.state.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header + EQ Enable Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Equalizer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Equalizer & Sound Boost",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = if (fxState.isAvailable) "Hardware/SW Audio Engine Active" else "Audio Engine Ready",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = fxState.eqEnabled,
                    onCheckedChange = { AudioEffectsManager.setEqEnabled(it) },
                    modifier = Modifier.testTag("eq_enable_switch")
                )
            }

            // Preset chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                fxState.presets.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = fxState.selectedPresetIndex == idx,
                        onClick = {
                            AudioEffectsManager.selectPreset(idx)
                            val latest = AudioEffectsManager.state.value
                            onSettingsChanged(
                                latest.selectedPresetIndex,
                                latest.bands.map { it.currentLevelMb.toInt() },
                                latest.soundBoostPercent
                            )
                        },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("eq_preset_$idx")
                    )
                }
            }

            // Classic MX-Style Vertical 5-Band Equalizer Sliders
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(vertical = 16.dp, horizontal = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    fxState.bands.forEach { band ->
                        val minMb = band.minLevelMb.toFloat()
                        val maxMb = band.maxLevelMb.toFloat().coerceAtLeast(minMb + 1f)
                        val dbValue = (band.currentLevelMb / 100f)
                        val freqLabel = if (band.centerFreqHz >= 1000) {
                            "${band.centerFreqHz / 1000}k"
                        } else {
                            "${band.centerFreqHz}Hz"
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = String.format("%+.0fdB", dbValue),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (fxState.eqEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            VerticalSlider(
                                value = band.currentLevelMb.toFloat(),
                                valueRange = minMb..maxMb,
                                enabled = fxState.eqEnabled,
                                onValueChange = { newVal ->
                                    AudioEffectsManager.setBandLevel(
                                        band.index,
                                        newVal.roundToInt().toShort()
                                    )
                                },
                                onValueChangeFinished = {
                                    val latest = AudioEffectsManager.state.value
                                    onSettingsChanged(
                                        latest.selectedPresetIndex,
                                        latest.bands.map { it.currentLevelMb.toInt() },
                                        latest.soundBoostPercent
                                    )
                                },
                                modifier = Modifier
                                    .height(132.dp)
                                    .width(48.dp)
                                    .testTag("eq_band_${band.index}")
                            )
                            Text(
                                text = freqLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Extra Sound Boost Amplifier (SW Volume 100% -> 200%)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (fxState.soundBoostPercent > 0) Icons.Rounded.VolumeUp else Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = if (fxState.soundBoostPercent > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Sound Boost (SW Amplifier)",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        text = "${100 + fxState.soundBoostPercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (fxState.soundBoostPercent > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = fxState.soundBoostPercent.toFloat(),
                    onValueChange = { pct ->
                        AudioEffectsManager.setSoundBoost(pct.roundToInt())
                    },
                    onValueChangeFinished = {
                        val latest = AudioEffectsManager.state.value
                        onSettingsChanged(
                            latest.selectedPresetIndex,
                            latest.bands.map { it.currentLevelMb.toInt() },
                            latest.soundBoostPercent
                        )
                    },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.tertiary,
                        activeTrackColor = MaterialTheme.colorScheme.tertiary
                    ),
                    modifier = Modifier.testTag("sound_boost_slider")
                )
            }
        }
    }
}

@Composable
private fun VerticalSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        enabled = enabled,
        colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary,
            activeTrackColor = MaterialTheme.colorScheme.primary
        ),
        modifier = modifier
            .graphicsLayer {
                rotationZ = 270f
                transformOrigin = TransformOrigin(0f, 0f)
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = constraints.minHeight,
                        maxWidth = constraints.maxHeight,
                        minHeight = constraints.minWidth,
                        maxHeight = constraints.maxWidth
                    )
                )
                layout(placeable.height, placeable.width) {
                    placeable.place(-placeable.width, 0)
                }
            }
    )
}
