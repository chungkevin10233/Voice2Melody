package tw.edu.pu.csim.CHUNG.voice2melody.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import tw.edu.pu.csim.CHUNG.voice2melody.model.NurserySong
import tw.edu.pu.csim.CHUNG.voice2melody.settings.LiveSpeed
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.GameSurface
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.LocalPalette

/** 選兒歌：上面選節奏慢／中／快，下面每首列出 BPM 和時長。點一首就回到唱歌畫面。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SongPickerScreen(
    selected: NurserySong,
    speed: LiveSpeed,
    onSpeed: (LiveSpeed) -> Unit,
    onPick: (NurserySong) -> Unit,
) {
    val palette = LocalPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LiveSpeed.entries.forEach { option ->
                    val isSelected = option == speed
                    GameSurface(
                        label = "節奏${option.label}",
                        block = if (isSelected) palette.accent else palette.plain,
                        onClick = { onSpeed(option) },
                        role = Role.RadioButton,
                        selectedState = isSelected,
                        borderWidth = if (isSelected) 5.dp else 2.dp,
                        modifier = Modifier.widthIn(min = 92.dp),
                    ) {
                        Text(
                            if (isSelected) "✓ ${option.label}" else option.label,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            NurserySong.entries.forEach { song ->
                val isSelected = song == selected
                val bpm = song.bpmAt(speed)
                val seconds = song.lengthSec(bpm).toInt()
                GameSurface(
                    label = "${song.label}，節奏${speed.label}，$bpm BPM，長度 $seconds 秒",
                    block = if (isSelected) palette.accent else palette.plain,
                    onClick = { onPick(song) },
                    role = Role.RadioButton,
                    selectedState = isSelected,
                    borderWidth = if (isSelected) 5.dp else 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                if (isSelected) "✓ ${song.label}" else song.label,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                "$bpm BPM ・ %d:%02d ・ 節奏%s".format(seconds / 60, seconds % 60, speed.label),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Text("›", style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        }
    }
}
