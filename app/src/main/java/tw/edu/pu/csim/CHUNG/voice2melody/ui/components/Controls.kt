package tw.edu.pu.csim.CHUNG.voice2melody.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlin.math.roundToInt
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.LocalPalette

/** 音量：滑桿之外再給「減／加」大按鈕，不方便拖曳的人也能調。 */
@Composable
fun VolumeControl(name: String, value: Float, onChange: (Float) -> Unit) {
    val percent = (value * 100).roundToInt()
    // 以 10% 為一格，避免浮點誤差
    fun step(delta: Int) = onChange(((value * 10).roundToInt() + delta).coerceIn(0, 10) / 10f)

    Column(Modifier.fillMaxWidth()) {
        Text(
            "$name $percent%",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StepButton(Icons.Rounded.Remove, "${name}音量調小") { step(-1) }
            Slider(
                value = value,
                onValueChange = onChange,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .semantics {
                        contentDescription = "${name}音量"
                        stateDescription = "百分之$percent"
                    },
            )
            StepButton(Icons.Rounded.Add, "${name}音量調大") { step(1) }
        }
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    GameSurface(
        label = label,
        block = LocalPalette.current.accent,
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        minHeight = 56.dp,
        modifier = Modifier.size(width = 60.dp, height = 62.dp),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(30.dp))
    }
}

/** App 風格的對話框。 */
@Composable
fun GameDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Panel { content() }
    }
}
