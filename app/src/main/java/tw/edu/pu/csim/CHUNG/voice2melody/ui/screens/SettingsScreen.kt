package tw.edu.pu.csim.CHUNG.voice2melody.ui.screens

import androidx.annotation.RawRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import tw.edu.pu.csim.CHUNG.voice2melody.R
import tw.edu.pu.csim.CHUNG.voice2melody.model.AccompanimentStyle
import tw.edu.pu.csim.CHUNG.voice2melody.settings.AppSettings
import tw.edu.pu.csim.CHUNG.voice2melody.settings.BackgroundChoice
import tw.edu.pu.csim.CHUNG.voice2melody.settings.ButtonPosition
import tw.edu.pu.csim.CHUNG.voice2melody.settings.ButtonSize
import tw.edu.pu.csim.CHUNG.voice2melody.settings.Countdown
import tw.edu.pu.csim.CHUNG.voice2melody.settings.FontChoice
import tw.edu.pu.csim.CHUNG.voice2melody.settings.Labeled
import tw.edu.pu.csim.CHUNG.voice2melody.settings.MaxLength
import tw.edu.pu.csim.CHUNG.voice2melody.settings.MessageTime
import tw.edu.pu.csim.CHUNG.voice2melody.settings.Preset
import tw.edu.pu.csim.CHUNG.voice2melody.settings.ScreenDirection
import tw.edu.pu.csim.CHUNG.voice2melody.settings.ScreenOn
import tw.edu.pu.csim.CHUNG.voice2melody.settings.SpeechRate
import tw.edu.pu.csim.CHUNG.voice2melody.settings.StopMode
import tw.edu.pu.csim.CHUNG.voice2melody.settings.TapGuard
import tw.edu.pu.csim.CHUNG.voice2melody.settings.TextScale
import tw.edu.pu.csim.CHUNG.voice2melody.settings.ThemeChoice
import tw.edu.pu.csim.CHUNG.voice2melody.settings.Vibration
import tw.edu.pu.csim.CHUNG.voice2melody.settings.VolumeKeyMode
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.GameButton
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.GameDialog
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.GameSurface
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.InfoButton
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.MenuRow
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.Panel
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.VolumeControl
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.LocalPalette
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.paletteOf

/** 設定分類；平常只看到這幾列，點開才列出裡面的項目。 */
private enum class Category(val title: String) {
    PRESET("快速套用"),
    DISPLAY("畫面"),
    SOUND("聲音和震動"),
    CONTROL("操作"),
    SONG("歌曲"),
    ABOUT("關於"),
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf<Category?>(null) }
    var pendingPreset by rememberSaveable { mutableStateOf<Preset?>(null) }
    var showLicenses by rememberSaveable { mutableStateOf(false) }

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
            Category.entries.forEach { category ->
                val open = expanded == category
                CategoryHeader(category.title, open) { expanded = if (open) null else category }
                if (open) {
                    Panel {
                        when (category) {
                            Category.PRESET -> Presets { pendingPreset = it }
                            Category.DISPLAY -> DisplaySettings(settings, onChange)
                            Category.SOUND -> SoundSettings(settings, onChange)
                            Category.CONTROL -> ControlSettings(settings, onChange)
                            Category.SONG -> SongSettings(settings, onChange)
                            Category.ABOUT -> {
                                Text("歌聲只留在這台裝置。", style = MaterialTheme.typography.bodyLarge)
                                GameButton(
                                    text = "素材授權",
                                    onClick = { showLicenses = true },
                                    block = LocalPalette.current.plain,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingPreset?.let { preset ->
        GameDialog(onDismiss = { pendingPreset = null }) {
            Text("套用「${preset.label}」？", style = MaterialTheme.typography.titleLarge)
            Text("目前調整過的設定會被取代。", style = MaterialTheme.typography.bodyLarge)
            GameButton(
                text = "套用",
                onClick = {
                    onChange { current ->
                        // 「恢復預設」全部重設；其他組合保留歌曲預設
                        if (preset == Preset.DEFAULT) preset.settings
                        else preset.settings.copy(
                            defaultStyle = current.defaultStyle,
                            defaultVocalVolume = current.defaultVocalVolume,
                            defaultBackingVolume = current.defaultBackingVolume,
                            singMode = current.singMode,
                            nurserySong = current.nurserySong,
                            nurserySpeed = current.nurserySpeed,
                            liveSpeed = current.liveSpeed,
                        )
                    }
                    pendingPreset = null
                },
                modifier = Modifier.fillMaxWidth(),
            )
            GameButton(
                text = "取消",
                onClick = { pendingPreset = null },
                block = LocalPalette.current.plain,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showLicenses) LicenseDialog(onDismiss = { showLicenses = false })
}

@Composable
private fun CategoryHeader(title: String, open: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    GameSurface(
        label = title,
        block = if (open) palette.accent else palette.plain,
        onClick = onClick,
        borderWidth = if (open) 4.dp else 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { stateDescription = if (open) "已展開" else "已收合" },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(
                if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                Modifier.size(28.dp),
            )
        }
    }
}

@Composable
private fun Presets(onPick: (Preset) -> Unit) {
    Preset.entries.forEach { preset ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GameButton(
                text = preset.label,
                label = "套用${preset.label}",
                onClick = { onPick(preset) },
                block = if (preset == Preset.DEFAULT) LocalPalette.current.plain else LocalPalette.current.accent,
                modifier = Modifier.weight(1f),
            )
            InfoButton(preset.label, listOf(preset.description))
        }
    }
}

@Composable
private fun DisplaySettings(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    MenuRow("字體大小", TextScale.entries, settings.textScale, { v -> onChange { it.copy(textScale = v) } })
    MenuRow("字型", FontChoice.entries, settings.font, { v -> onChange { it.copy(font = v) } })
    Toggle("粗體字", settings.boldText) { v -> onChange { it.copy(boldText = v) } }
    MenuRow(
        "配色",
        ThemeChoice.entries,
        settings.theme,
        { v -> onChange { it.copy(theme = v) } },
        blockOf = { paletteOf(it).primary },
    )
    MenuRow(
        "背景",
        BackgroundChoice.entries,
        settings.background,
        { v -> onChange { it.copy(background = v) } },
        info = "黑底黃字、白底黑字配色下固定用素色，字才看得清楚。",
    )
    MenuRow("按鈕大小", ButtonSize.entries, settings.buttonSize, { v -> onChange { it.copy(buttonSize = v) } })
    Toggle("顯示插圖", settings.showPictures) { v -> onChange { it.copy(showPictures = v) } }
    Toggle("減少動畫", settings.reduceMotion) { v -> onChange { it.copy(reduceMotion = v) } }
    Toggle("簡易畫面", settings.simpleMode, "只留下最需要的按鈕。") { v -> onChange { it.copy(simpleMode = v) } }
    Toggle("說明按鈕 ⓘ", settings.showHints, "畫面右上角的 ⓘ，點了會說明每個按鈕。") { v ->
        onChange { it.copy(showHints = v) }
    }
    MenuRow(
        "螢幕方向",
        ScreenDirection.entries,
        settings.screenDirection,
        { v -> onChange { it.copy(screenDirection = v) } },
        info = "只在手機有效，平板可能不理會。",
    )
    MenuRow("螢幕常亮", ScreenOn.entries, settings.screenOn, { v -> onChange { it.copy(screenOn = v) } })
    MenuRow("訊息停留", MessageTime.entries, settings.messageTime, { v -> onChange { it.copy(messageTime = v) } })
}

@Composable
private fun SoundSettings(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    MenuRow("震動", Vibration.entries, settings.vibration, { v -> onChange { it.copy(vibration = v) } })
    Toggle("錄音提示音", settings.soundCue) { v -> onChange { it.copy(soundCue = v) } }
    Toggle("語音提示", settings.voicePrompt, "唸出開始、停止、切換畫面等狀態。") { v ->
        onChange { it.copy(voicePrompt = v) }
    }
    Toggle("唸出按鈕", settings.speakOnPress, "按下按鈕時唸出名稱。使用 TalkBack 時請關閉，以免重複朗讀。") { v ->
        onChange { it.copy(speakOnPress = v) }
    }
    MenuRow("語音速度", SpeechRate.entries, settings.speechRate, { v -> onChange { it.copy(speechRate = v) } })
}

@Composable
private fun ControlSettings(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    MenuRow(
        "音量鍵",
        VolumeKeyMode.entries,
        settings.volumeKeys,
        { v -> onChange { it.copy(volumeKeys = v) } },
        info = "只在唱歌畫面用音量鍵開始／停止錄音。",
    )
    MenuRow(
        "防誤觸",
        TapGuard.entries,
        settings.tapGuard,
        { v -> onChange { it.copy(tapGuard = v) } },
        info = "這段時間內連按不算，手抖也不會一開始就停止。",
    )
    MenuRow("停止方式", StopMode.entries, settings.stopMode, { v -> onChange { it.copy(stopMode = v) } })
    MenuRow("倒數", Countdown.entries, settings.countdown, { v -> onChange { it.copy(countdown = v) } })
    MenuRow(
        "最長錄音",
        MaxLength.entries,
        settings.maxLength,
        { v -> onChange { it.copy(maxLength = v) } },
        info = "兒歌伴唱會唱完整首，不受這個限制。",
    )
    Toggle("重唱確認", settings.confirmRerecord, "有沒保存的歌時，要按兩次才重唱。") { v ->
        onChange { it.copy(confirmRerecord = v) }
    }
    MenuRow("大按鈕位置", ButtonPosition.entries, settings.buttonPosition, { v ->
        onChange { it.copy(buttonPosition = v) }
    })
}

@Composable
private fun SongSettings(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    MenuRow(
        "伴奏風格",
        StyleOption.all,
        StyleOption(settings.defaultStyle),
        { v -> onChange { it.copy(defaultStyle = v.style) } },
    )
    VolumeControl("人聲", settings.defaultVocalVolume) { v -> onChange { it.copy(defaultVocalVolume = v) } }
    VolumeControl("伴奏", settings.defaultBackingVolume) { v -> onChange { it.copy(defaultBackingVolume = v) } }
}

private data class StyleOption(val style: AccompanimentStyle) : Labeled {
    override val label: String get() = style.label

    companion object {
        val all = AccompanimentStyle.entries.map(::StyleOption)
    }
}

/** 開關：整列都能按；有說明時右邊多一個 ⓘ。 */
@Composable
private fun Toggle(title: String, checked: Boolean, info: String? = null, onChange: (Boolean) -> Unit) {
    val palette = LocalPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GameSurface(
            label = title,
            block = if (checked) palette.accent else palette.plain,
            onClick = { onChange(!checked) },
            role = Role.Switch,
            borderWidth = if (checked) 4.dp else 2.dp,
            modifier = Modifier
                .weight(1f)
                .semantics { toggleableState = ToggleableState(checked) },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                // 用文字寫出開或關，不只靠顏色
                Text(if (checked) "開" else "關", style = MaterialTheme.typography.labelLarge)
            }
        }
        if (info != null) InfoButton(title, listOf(info))
    }
}

@Composable
private fun LicenseDialog(onDismiss: () -> Unit) {
    val fluent = rawText(R.raw.license_fluent_emoji)
    val huninn = rawText(R.raw.license_open_huninn)
    val kenney = rawText(R.raw.license_kenney)
    GameDialog(onDismiss) {
        Column(
            modifier = Modifier
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("插圖：Microsoft Fluent Emoji（MIT）", style = MaterialTheme.typography.titleSmall)
            Text(fluent, style = MaterialTheme.typography.bodySmall)
            Text("背景：Kenney Background Elements Redux（CC0）", style = MaterialTheme.typography.titleSmall)
            Text(kenney, style = MaterialTheme.typography.bodySmall)
            Text("字型：jf open 粉圓（SIL OFL 1.1）", style = MaterialTheme.typography.titleSmall)
            Text(huninn, style = MaterialTheme.typography.bodySmall)
        }
        GameButton(text = "關閉", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun rawText(@RawRes id: Int): String {
    val resources = LocalResources.current
    return remember(id) { resources.openRawResource(id).bufferedReader().useLines { lines ->
        // 去掉授權檔原有的縮排，手機上比較好讀
        lines.joinToString("\n") { it.trim() }
    } }
}
