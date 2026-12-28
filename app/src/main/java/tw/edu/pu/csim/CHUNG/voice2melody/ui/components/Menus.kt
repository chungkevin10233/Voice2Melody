package tw.edu.pu.csim.CHUNG.voice2melody.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import tw.edu.pu.csim.CHUNG.voice2melody.settings.Labeled
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.Block
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.LocalPalette

/** 對話框裡可捲動區域的最大高度：留位置給標題和關閉按鈕。 */
@Composable
private fun dialogListHeight(): Dp =
    with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height * 0.55f).toDp() }

/** 右邊的「ⓘ」：點了才顯示附加說明。 */
@Composable
fun InfoButton(title: String, lines: List<String>, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    GameSurface(
        label = "${title}的說明",
        block = LocalPalette.current.plain,
        onClick = { open = true },
        shape = CircleShape,
        borderWidth = 2.dp,
        minHeight = 44.dp,
        modifier = modifier.size(width = 48.dp, height = 50.dp),
    ) {
        Icon(Icons.Rounded.Info, contentDescription = null, Modifier.size(24.dp))
    }
    if (!open) return
    GameDialog(onDismiss = { open = false }) {
        Column(
            modifier = Modifier
                .heightIn(max = dialogListHeight())
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
        }
        GameButton(text = "知道了", onClick = { open = false }, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * 一列選單：平常只顯示「名稱　目前的選擇 ▾」，點開才列出全部選項。
 * [blockOf] 讓選項用自己的顏色預覽（配色用）。
 */
@Composable
fun <T : Labeled> MenuRow(
    title: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    info: String? = null,
    blockOf: (@Composable (T) -> Block)? = null,
) {
    val palette = LocalPalette.current
    var open by rememberSaveable { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GameSurface(
            label = "$title，目前是${selected.label}，點開選擇",
            block = palette.plain,
            onClick = { open = true },
            borderWidth = 2.dp,
            modifier = Modifier.weight(1f),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(selected.label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End)
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, Modifier.size(24.dp))
            }
        }
        if (info != null) InfoButton(title, listOf(info))
    }

    if (!open) return
    GameDialog(onDismiss = { open = false }) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Column(
            modifier = Modifier
                .heightIn(max = dialogListHeight())
                .verticalScroll(rememberScrollState())
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                GameSurface(
                    label = "$title：${option.label}",
                    block = blockOf?.invoke(option) ?: if (isSelected) palette.accent else palette.plain,
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                    role = Role.RadioButton,
                    selectedState = isSelected,
                    borderWidth = if (isSelected) 5.dp else 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (isSelected) "✓ ${option.label}" else option.label,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
