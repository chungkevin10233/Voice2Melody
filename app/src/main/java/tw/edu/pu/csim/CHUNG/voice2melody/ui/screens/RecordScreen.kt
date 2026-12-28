package tw.edu.pu.csim.CHUNG.voice2melody.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import tw.edu.pu.csim.CHUNG.voice2melody.R
import tw.edu.pu.csim.CHUNG.voice2melody.settings.AppSettings
import tw.edu.pu.csim.CHUNG.voice2melody.settings.ButtonPosition
import tw.edu.pu.csim.CHUNG.voice2melody.settings.ButtonSize
import tw.edu.pu.csim.CHUNG.voice2melody.settings.LiveSpeed
import tw.edu.pu.csim.CHUNG.voice2melody.settings.SingMode
import tw.edu.pu.csim.CHUNG.voice2melody.settings.StopMode
import tw.edu.pu.csim.CHUNG.voice2melody.ui.RecordPhase
import tw.edu.pu.csim.CHUNG.voice2melody.ui.UiState
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.GameButton
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.GameSurface
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.MenuRow
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.Panel
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.Picture
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.VolumeControl
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.LocalPalette
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.LocalSettings

@Composable
fun RecordScreen(
    state: UiState,
    onToggle: () -> Unit,
    onOpenDraft: () -> Unit,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onPickSong: () -> Unit,
) {
    val settings = LocalSettings.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        val showSideArt = maxWidth >= 340.dp && !settings.simpleMode
        // 按鈕跟著螢幕大小與「按鈕大小」設定縮放
        val sizeFactor = when (settings.buttonSize) {
            ButtonSize.SMALL -> 0.40f
            ButtonSize.STANDARD -> 0.50f
            ButtonSize.LARGE -> 0.62f
            ButtonSize.XLARGE -> 0.74f
        }

        if (landscape) {
            // 橫向：按鈕和說明左右分開，按鈕一定整顆看得到
            val buttonSize = min(maxWidth * 0.45f, maxHeight * (sizeFactor + 0.24f).coerceAtMost(0.92f))
                .coerceIn(120.dp, 440.dp)
            val button = @Composable {
                Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
                    RecordButton(state, buttonSize, onToggle)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(32.dp),
            ) {
                if (settings.buttonPosition == ButtonPosition.LEFT) button()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StatusPanel(state, showSideArt)
                    DraftButton(state, onOpenDraft)
                    SingPicker(state, onChange, onPickSong)
                }
                if (settings.buttonPosition != ButtonPosition.LEFT) button()
            }
        } else {
            val buttonSize = min(maxWidth * sizeFactor, maxHeight * (sizeFactor - 0.08f))
                .coerceIn(140.dp, 440.dp)
            val alignment = when (settings.buttonPosition) {
                ButtonPosition.LEFT -> Alignment.CenterStart
                ButtonPosition.CENTER -> Alignment.Center
                ButtonPosition.RIGHT -> Alignment.CenterEnd
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 大按鈕上方只有這一塊，固定兩行，按鈕才不會在開始／停止時移位
                StatusPanel(state, showSideArt)
                Box(Modifier.fillMaxWidth(), contentAlignment = alignment) {
                    RecordButton(state, buttonSize, onToggle)
                }
                DraftButton(state, onOpenDraft)
                SingPicker(state, onChange, onPickSong)
            }
        }
    }
}

@Composable
private fun DraftButton(state: UiState, onOpenDraft: () -> Unit) {
    if (state.draft == null || state.phase != RecordPhase.IDLE) return
    GameButton(
        text = "剛剛的歌",
        label = "回到剛剛那首還沒保存的歌",
        onClick = onOpenDraft,
        block = LocalPalette.current.secondary,
        modifier = Modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth(),
    )
}

/** 選怎麼唱。兒歌另外開一頁選歌；即時伴奏選節奏。錄音時收起來。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SingPicker(
    state: UiState,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onPickSong: () -> Unit,
) {
    if (state.phase != RecordPhase.IDLE) return
    val settings = LocalSettings.current
    val palette = LocalPalette.current
    Column(
        modifier = Modifier.widthIn(max = 560.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SingMode.entries.forEach { mode ->
                val isSelected = mode == settings.singMode
                GameSurface(
                    label = "唱法：${mode.label}",
                    block = if (isSelected) palette.accent else palette.plain,
                    onClick = {
                        onChange { it.copy(singMode = mode) }
                        if (mode == SingMode.NURSERY) onPickSong()
                    },
                    role = Role.RadioButton,
                    selectedState = isSelected,
                    borderWidth = if (isSelected) 5.dp else 2.dp,
                    modifier = Modifier.widthIn(min = 92.dp),
                ) {
                    Text(
                        if (isSelected) "✓ ${mode.label}" else mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
        if (settings.singMode == SingMode.NURSERY) {
            GameButton(
                text = "${settings.nurserySong.label} ›",
                label = "換一首兒歌，目前是${settings.nurserySong.label}",
                onClick = onPickSong,
                block = palette.secondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (settings.singMode == SingMode.LIVE) {
            MenuRow("節奏", LiveSpeed.entries, settings.liveSpeed, { speed ->
                onChange { it.copy(liveSpeed = speed) }
            })
        }
        if (settings.singMode != SingMode.FREE) {
            Panel {
                VolumeControl("伴奏", settings.defaultBackingVolume) { volume ->
                    onChange { it.copy(defaultBackingVolume = volume) }
                }
            }
        }
    }
}

@Composable
private fun StatusPanel(state: UiState, showSideArt: Boolean) {
    val settings = LocalSettings.current
    val palette = LocalPalette.current
    val recording = state.phase == RecordPhase.RECORDING
    val (first, second) = when {
        state.askRerecord -> "還沒保存！" to "再按一次重唱"
        state.phase == RecordPhase.COUNTDOWN -> "準備…" to if (state.countdownLeft > 0) "要開始囉" else "聽提示開唱"
        recording ->
            (state.backingStatus
                ?: if (settings.stopMode == StopMode.HOLD) "按住停止" else "錄音中") to
                "● %02d:%02d".format(state.elapsedSeconds / 60, state.elapsedSeconds % 60)

        else -> "唱歌囉！" to when (settings.singMode) {
            SingMode.FREE -> "清唱"
            SingMode.NURSERY -> settings.nurserySong.label
            SingMode.LIVE -> "即時伴奏"
        }
    }

    Panel(
        block = if (recording || state.askRerecord) palette.accent else palette.plain,
        modifier = Modifier.widthIn(max = 560.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (showSideArt) Picture(R.drawable.img_headphone, 56.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = first,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            if (state.backingStatus == null || !recording) {
                                liveRegion =
                                    if (state.askRerecord) LiveRegionMode.Assertive else LiveRegionMode.Polite
                            }
                        },
                )
                // 計時不設為即時區域，避免 TalkBack 每秒朗讀
                Text(
                    text = second,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            if (recording) {
                                contentDescription =
                                    "已錄 ${state.elapsedSeconds / 60} 分 ${state.elapsedSeconds % 60} 秒"
                            }
                        },
                )
            }
        }
    }
}

@Composable
private fun RecordButton(
state: UiState, size: Dp, onToggle: () -> Unit) {
    val settings = LocalSettings.current
    val palette = LocalPalette.current
    val recording = state.phase == RecordPhase.RECORDING
    val holdToStop = recording && settings.stopMode == StopMode.HOLD
    // 圓形按鈕內的倒數數字大小固定跟按鈕走，不再跟著字型倍率放大
    val density = LocalDensity.current
    // 長按模式下只按一下時，提醒要按住
    var showHoldHint by remember(state.phase) { mutableStateOf(false) }

    // 錄音中向外擴散的光圈（「減少動畫」時不顯示）
    val ring = if (recording && !settings.reduceMotion) {
        val transition = rememberInfiniteTransition(label = "ring")
        val progress by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
            label = "ringProgress",
        )
        progress
    } else {
        null
    }

    val label = when (state.phase) {
        RecordPhase.IDLE -> "開始唱歌"
        RecordPhase.COUNTDOWN -> "取消倒數"
        RecordPhase.RECORDING -> if (holdToStop) "長按停止錄音" else "停止錄音"
    }
    // 顏色、圖示、文字同時改變，不只靠顏色分辨狀態
    val block = if (recording) palette.secondary else palette.primary

    GameSurface(
        label = label,
        block = block,
        onClick = { if (holdToStop) showHoldHint = true else onToggle() },
        onLongClick = if (holdToStop) onToggle else null,
        longClickLabel = if (holdToStop) "停止錄音" else null,
        shape = CircleShape,
        borderWidth = 6.dp,
        minHeight = size,
        modifier = Modifier
            .size(width = size, height = size + 5.dp)
            .drawBehind {
                if (ring != null) {
                    drawCircle(
                        color = block.face.copy(alpha = 0.45f * (1f - ring)),
                        radius = this.size.width / 2 * (1f + 0.22f * ring),
                    )
                }
            },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val art = size * 0.38f
            when {
                state.phase == RecordPhase.COUNTDOWN && state.countdownLeft > 0 -> Text(
                    "${state.countdownLeft}",
                    fontSize = with(density) { (size * 0.34f).toSp() },
                    lineHeight = with(density) { (size * 0.4f).toSp() },
                )
                recording -> Icon(Icons.Rounded.Stop, contentDescription = null, Modifier.size(art))
                settings.showPictures -> Picture(R.drawable.img_mic, art)
                else -> Icon(Icons.Rounded.Mic, contentDescription = null, Modifier.size(art))
            }
            Text(
                text = when (state.phase) {
                    RecordPhase.IDLE -> "開始"
                    RecordPhase.COUNTDOWN -> "取消"
                    RecordPhase.RECORDING -> when {
                        !holdToStop -> "停止"
                        showHoldHint -> "要按住不放"
                        else -> "按住停止"
                    }
                },
                // 倒數時字比較多，用小一號避免超出圓形按鈕
                style = if (state.phase == RecordPhase.COUNTDOWN) MaterialTheme.typography.titleLarge
                else MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

