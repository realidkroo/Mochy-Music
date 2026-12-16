package com.mochyy.mochymusic.ui.player

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerBottomSheet(onDismiss: () -> Unit) {
    var bass by remember { mutableFloatStateOf(0f) }
    val range = remember { AudioEffectsController.getBandLevelRange() }
    val minLvl = range[0].toFloat()
    val maxLvl = range[1].toFloat()
    val bandLevels = remember { mutableStateListOf(0f, 0f, 0f, 0f, 0f) }
    val labels = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Equalizer & Bass Boost", style = MaterialTheme.typography.titleLarge)
            Text("Bass Boost: ${(bass / 10).toInt()}%")
            Slider(
                value = bass,
                onValueChange = {
                    bass = it
                    AudioEffectsController.setBassStrength(it.toInt().toShort())
                },
                valueRange = 0f..1000f
            )
            labels.forEachIndexed { idx, label ->
                Text("$label (${(bandLevels[idx] / 100).toInt()} dB)", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = bandLevels[idx],
                    onValueChange = {
                        bandLevels[idx] = it
                        AudioEffectsController.setBandLevel(idx.toShort(), it.toInt().toShort())
                    },
                    valueRange = minLvl..maxLvl
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
