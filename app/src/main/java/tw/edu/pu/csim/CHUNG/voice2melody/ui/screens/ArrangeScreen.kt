package tw.edu.pu.csim.CHUNG.voice2melody.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.effectiveTextScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import tw.edu.pu.csim.CHUNG.voice2melody.R
import tw.edu.pu.csim.CHUNG.voice2melody.model.AccompanimentStyle
import tw.edu.pu.csim.CHUNG.voice2melody.model.Mood
import tw.edu.pu.csim.CHUNG.voice2melody.model.SongAnalysis
import tw.edu.pu.csim.CHUNG.voice2melody.ui.Draft
import tw.edu.pu.csim.CHUNG.voice2melody.ui.Preview
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.GameButton
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.GameSurface
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.Panel
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.Picture
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.SectionTitle
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.VolumeControl
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.picture
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.LocalPalette
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.LocalSettings

@Composable
fun ArrangeScreen(
    draft: Draft,
    isSaving: Boolean,
    isAnalyzing: Boolean,
    playing: Preview?,
    preparing: Preview?,
    onChange: ((Draft) -> Draft) -> Unit,
    onSave: () -> Unit,
    onPreview: (Preview) -> Unit,
) {
    val settings = LocalSettings.current
    val palette = LocalPalette.current
    val simple = settings.simpleMode
    // 字很大時，並排的按鈕改成直排
    val stacked = effectiveTextScale() >= 1.35f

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
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Panel {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Picture(R.drawable.img_party, 64.dp)
                    Text(
                        if (isAnalyzing) "正在聽你的歌…\n請等一下" else "唱得好！",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (!simple && !isAnalyzing) AnalysisPanel(draft.analysis)

            SectionTitle("風格")
            StylePicker(
                selected = draft.style,
                stacked = stacked,
                onSelect = { style -> onChange { it.copy(style = style) } },
            )

            val ready = !isAnalyzing && !isSaving
            val listen = @Composable { kind: Preview, text: String, description: String, modifier: Modifier ->
                val active = playing == kind
                GameButton(
                    text = when {
                        preparing == kind -> "準備中…"
                        active -> "停止"
                        else -> text
                    },
                    label = if (active || preparing == kind) "停止播放" else description,
                    icon = if (active) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    onClick = { onPreview(kind) },
                    enabled = ready,
                    block = if (kind == Preview.MIX) palette.secondary else palette.plain,
                    modifier = modifier,
                )
            }

            if (simple) {
                listen(Preview.MIX, "聽聽看", "播放加上伴奏的版本", Modifier.fillMaxWidth())
            } else {
                val original = @Composable { modifier: Modifier -> listen(Preview.VOCAL, "清唱", "播放原本的清唱", modifier) }
                val mixed = @Composable { modifier: Modifier -> listen(Preview.MIX, "配樂版", "播放加上伴奏的版本", modifier) }
                if (stacked) {
                    original(Modifier.fillMaxWidth())
                    mixed(Modifier.fillMaxWidth())
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        original(Modifier.weight(1f))
                        mixed(Modifier.weight(1f))
                    }
                }

                Panel {
                    VolumeControl("人聲", draft.vocalVolume) { value ->
                        onChange { it.copy(vocalVolume = value) }
                    }
                    VolumeControl("伴奏", draft.accompanimentVolume) { value ->
                        onChange { it.copy(accompanimentVolume = value) }
                    }
                }

                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { title -> onChange { it.copy(title = title.take(30)) } },
                    label = { Text("歌名") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium,
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = palette.surface,
                        focusedContainerColor = palette.surface,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                SectionTitle("心情")
                MoodPicker(
                    selected = draft.mood,
                    onSelect = { mood -> onChange { it.copy(mood = mood) } },
                )
            }

            GameButton(
                text = if (isSaving) "保存中…" else "保存",
                label = "保存這首歌到我的歌本",
                icon = Icons.Rounded.Save,
                onClick = onSave,
                enabled = ready,
                minHeight = (settings.buttonSize.minHeightDp + 12).dp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 和弦做成一格一格的彩色積木。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnalysisPanel(analysis: SongAnalysis) {
    val palette = LocalPalette.current
    Panel(
        block = palette.secondary,
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        Text(
            "${analysis.keyName} ・ ${analysis.bpm} BPM",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            analysis.chords.split("–").forEach { chord ->
                val shape = RoundedCornerShape(14.dp)
                Text(
                    chord,
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.accent.content,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .widthIn(min = 60.dp)
                        .background(palette.accent.face, shape)
                        .border(3.dp, palette.accent.edge, shape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        Text(
            analysis.source
                ?: if (analysis.detected) "依照你的歌聲偵測（${analysis.noteCount} 個音）" else "沒有聽清楚旋律，先用預設和弦",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun StylePicker(
    selected: AccompanimentStyle,
    stacked: Boolean,
    onSelect: (AccompanimentStyle) -> Unit,
) {
    val tile = @Composable { style: AccompanimentStyle, modifier: Modifier ->
        val palette = LocalPalette.current
        val isSelected = style == selected
        GameSurface(
            label = "${style.label}伴奏",
            block = if (isSelected) palette.accent else palette.plain,
            onClick = { onSelect(style) },
            role = Role.RadioButton,
            selectedState = isSelected,
            borderWidth = if (isSelected) 6.dp else 3.dp,
            modifier = modifier,
        ) {
            Picture(style.picture, 52.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // 打勾：不只靠顏色表示已選取
                if (isSelected) Icon(Icons.Rounded.CheckCircle, contentDescription = null, Modifier.size(20.dp))
                Text(style.label, style = MaterialTheme.typography.titleMedium)
            }
        }
    }

    if (stacked) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AccompanimentStyle.entries.forEach { tile(it, Modifier.fillMaxWidth()) }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AccompanimentStyle.entries.forEach {
                tile(
                    it,
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoodPicker(selected: Mood, onSelect: (Mood) -> Unit) {
    val palette = LocalPalette.current
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Mood.entries.forEach { mood ->
            val isSelected = mood == selected
            GameSurface(
                label = "心情：${mood.label}",
                block = if (isSelected) palette.accent else palette.plain,
                onClick = { onSelect(mood) },
                role = Role.RadioButton,
                selectedState = isSelected,
                borderWidth = if (isSelected) 6.dp else 3.dp,
                modifier = Modifier.widthIn(min = 100.dp),
            ) {
                Picture(mood.picture, 48.dp)
                Text(
                    if (isSelected) "✓${mood.label}" else mood.label,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}
