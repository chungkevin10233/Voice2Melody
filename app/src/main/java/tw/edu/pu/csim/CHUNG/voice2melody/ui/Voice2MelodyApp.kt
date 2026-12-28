package tw.edu.pu.csim.CHUNG.voice2melody.ui

import android.Manifest
import android.content.pm.ActivityInfo
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tw.edu.pu.csim.CHUNG.voice2melody.settings.AppSettings
import tw.edu.pu.csim.CHUNG.voice2melody.settings.MessageTime
import tw.edu.pu.csim.CHUNG.voice2melody.settings.ScreenDirection
import tw.edu.pu.csim.CHUNG.voice2melody.settings.ScreenOn
import tw.edu.pu.csim.CHUNG.voice2melody.settings.VolumeKeyMode
import tw.edu.pu.csim.CHUNG.voice2melody.share.SongSharing
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.GameSurface
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.InfoButton
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.appBackground
import tw.edu.pu.csim.CHUNG.voice2melody.ui.screens.ArrangeScreen
import tw.edu.pu.csim.CHUNG.voice2melody.ui.screens.RecordScreen
import tw.edu.pu.csim.CHUNG.voice2melody.ui.screens.SongPickerScreen
import tw.edu.pu.csim.CHUNG.voice2melody.ui.screens.SettingsScreen
import tw.edu.pu.csim.CHUNG.voice2melody.ui.screens.SongbookScreen
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.LocalPalette
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.Voice2MelodyTheme

@Composable
fun Voice2MelodyApp(viewModel: AppViewModel) {
    Voice2MelodyTheme(settings = viewModel.settings, press = viewModel::onPress) {
        AppContent(viewModel)
    }
}

@Composable
private fun AppContent(viewModel: AppViewModel) {
    val state = viewModel.uiState
    val settings = viewModel.settings
    val palette = LocalPalette.current
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val view = LocalView.current
    val activity = LocalActivity.current
    val busy = state.phase != RecordPhase.IDLE

    // 螢幕常亮
    val keepOn = busy || state.playing != null || state.songPlayback != null || settings.screenOn == ScreenOn.ALWAYS
    DisposableEffect(keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }

    // 螢幕方向（Android 16 以上的平板會忽略這項要求）
    LaunchedEffect(settings.screenDirection) {
        activity?.requestedOrientation = when (settings.screenDirection) {
            ScreenDirection.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ScreenDirection.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            ScreenDirection.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
    }

    // 系統列圖示顏色跟著底色
    val darkStatusIcons = palette.primary.face.luminance() > 0.4f
    LaunchedEffect(darkStatusIcons, palette.isDark) {
        val clear = Color.TRANSPARENT
        (activity as? ComponentActivity)?.enableEdgeToEdge(
            statusBarStyle = if (darkStatusIcons) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear),
            navigationBarStyle = if (palette.isDark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear),
        )
    }

    val microphone = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
        viewModel::onPermissionResult,
    )
    LaunchedEffect(state.needPermission) {
        if (state.needPermission) {
            viewModel.permissionRequested()
            microphone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // 返回鍵：倒數中＝取消；錄音中＝停止；其他畫面＝回唱歌畫面
    BackHandler(enabled = busy || state.screen != Screen.RECORD) {
        if (busy) viewModel.abortOrStop() else viewModel.openRecord()
    }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbar.showSnackbar(
            message = message,
            actionLabel = if (settings.messageTime == MessageTime.UNTIL_TAPPED) "知道了" else null,
            duration = when (settings.messageTime) {
                MessageTime.SHORT -> SnackbarDuration.Short
                MessageTime.LONG -> SnackbarDuration.Long
                MessageTime.UNTIL_TAPPED -> SnackbarDuration.Indefinite
            },
        )
        viewModel.messageShown()
    }

    // 手機橫放時高度很少，標題列和分頁改用扁版
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val compact = windowHeight < 480.dp

    Scaffold(
        topBar = {
            Header(
                title = if (state.screen == Screen.RECORD) "心聲成曲" else state.screen.title,
                showBack = state.screen == Screen.ARRANGE || state.screen == Screen.SONGS,
                help = if (settings.showHints && !busy) helpFor(state.screen, settings) else null,
                onBack = viewModel::openRecord,
                compact = compact,
            )
        },
        bottomBar = { BottomTabs(state.screen, enabled = !busy, compact = compact, viewModel = viewModel) },
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Snackbar(data, shape = RoundedCornerShape(18.dp))
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .appBackground()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            val draft = state.draft
            when {
                state.screen == Screen.SETTINGS -> SettingsScreen(
                    settings = settings,
                    onChange = viewModel::updateSettings,
                )

                state.screen == Screen.SONGS -> SongPickerScreen(
                    selected = settings.nurserySong,
                    speed = settings.nurserySpeed,
                    onSpeed = { speed -> viewModel.updateSettings { it.copy(nurserySpeed = speed) } },
                    onPick = viewModel::chooseSong,
                )

                state.screen == Screen.SONGBOOK -> SongbookScreen(
                    songs = songs,
                    playback = state.songPlayback,
                    positionMs = { viewModel.songPositionMs },
                    onRecord = viewModel::openRecord,
                    onPlay = viewModel::toggleSong,
                    onShare = { song, kind ->
                        val file = viewModel.fileToShare(song, kind)
                        if (file != null && activity != null) {
                            val version = if (kind == Preview.MIX) "配樂版" else "原音"
                            val name = SongSharing.fileName(song.title, version)
                            if (!SongSharing.share(activity, file, name)) viewModel.showMessage("無法分享這首歌")
                        }
                    },
                )

                state.screen == Screen.ARRANGE && draft != null -> ArrangeScreen(
                    draft = draft,
                    isAnalyzing = state.isAnalyzing,
                    playing = state.playing,
                    preparing = state.preparing,
                    isSaving = state.isSaving,
                    onChange = viewModel::updateDraft,
                    onSave = viewModel::saveDraft,
                    onPreview = viewModel::togglePreview,
                )

                else -> RecordScreen(
                    state = state,
                    onToggle = viewModel::toggleRecording,
                    onOpenDraft = viewModel::openDraft,
                    onChange = viewModel::updateSettings,
                    onPickSong = viewModel::openSongPicker,
                )
            }
        }
    }
}

@Composable
private fun Header(
    title: String,
    showBack: Boolean,
    onBack: () -> Unit,
    compact: Boolean,
    help: List<String>?,
) {
    val block = LocalPalette.current.primary
    val shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .background(block.edge, shape)
            .padding(bottom = 6.dp)
            .background(block.face, shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .heightIn(min = if (compact) 48.dp else 60.dp)
                .padding(horizontal = 12.dp, vertical = if (compact) 2.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (showBack) {
                GameSurface(
                    label = "返回唱歌畫面",
                    block = LocalPalette.current.plain,
                    onClick = onBack,
                    minHeight = 44.dp,
                    modifier = Modifier.size(width = 48.dp, height = 50.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, Modifier.size(26.dp))
                }
            } else if (help != null) {
                Box(Modifier.size(48.dp)) // 讓標題保持置中
            }
            Text(
                text = title,
                color = block.content,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            if (help != null) {
                InfoButton(title, help)
            } else if (showBack) {
                Box(Modifier.size(48.dp))
            }
        }
    }
}

@Composable
private fun BottomTabs(screen: Screen, enabled: Boolean, compact: Boolean, viewModel: AppViewModel) {
    val palette = LocalPalette.current
    Box(
        Modifier
            .fillMaxWidth()
            .background(palette.surfaceEdge)
            .padding(top = 3.dp)
            .background(palette.surface)
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(if (compact) 4.dp else 8.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val tabModifier = Modifier
                .weight(1f)
                .fillMaxHeight()
            Tab("唱歌", Icons.Rounded.Mic, screen == Screen.RECORD || screen == Screen.ARRANGE || screen == Screen.SONGS, enabled, compact, tabModifier, viewModel::openRecord)
            Tab("歌本", Icons.Rounded.LibraryMusic, screen == Screen.SONGBOOK, enabled, compact, tabModifier, viewModel::openSongbook)
            Tab("設定", Icons.Rounded.Settings, screen == Screen.SETTINGS, enabled, compact, tabModifier, viewModel::openSettings)
        }
    }
}

@Composable
private fun Tab(
    text: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    compact: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    GameSurface(
        label = "${text}分頁",
        block = if (selected) palette.accent else palette.plain,
        onClick = onClick,
        enabled = enabled,
        role = Role.Tab,
        selectedState = selected,
        borderWidth = if (selected) 4.dp else 2.dp,
        modifier = modifier,
        minHeight = if (compact) 48.dp else null,
    ) {
        // 箭頭：不只靠顏色表示目前分頁
        val name = @Composable {
            Text(
                text = if (selected) "▸$text◂" else text,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
            )
        }
        if (compact) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(icon, contentDescription = null, Modifier.size(28.dp))
                name()
            }
        } else {
            Icon(icon, contentDescription = null, Modifier.size(26.dp))
            name()
        }
    }
}

/** 右上角 ⓘ 的內容：這個畫面的按鈕各是做什麼的。 */
private fun helpFor(screen: Screen, settings: AppSettings): List<String> = when (screen) {
    Screen.RECORD -> listOfNotNull(
        "大按鈕：開始或停止唱歌。",
        when (settings.volumeKeys) {
            VolumeKeyMode.TOGGLE -> "側邊音量鍵：也能開始或停止。"
            VolumeKeyMode.SPLIT -> "音量上鍵開始，音量下鍵停止。"
            VolumeKeyMode.OFF -> null
        },
        "清唱：唱完再配伴奏。",
        "兒歌：選一首，跟著伴奏唱，唱完自動停止。",
        "即時伴奏：先跟著拍子唱，伴奏會自己跟上，和弦會比歌聲晚半小節。",
        "不戴耳機時：開頭會有一聲「咻」用來消除回音，請先別出聲，音量不要開到最大。戴有線耳機最清楚。",
    )

    Screen.SONGS -> listOf("上面選節奏慢、中、快。", "點一首歌就回到唱歌畫面。", "前奏 4 拍後開始唱。")
    Screen.ARRANGE -> listOf(
        "風格：換伴奏的樂器。",
        "清唱、配樂版：試聽，再按一次停止。",
        "減號、加號：調音量。",
        "保存：存到歌本。",
    )

    Screen.SONGBOOK -> listOf(
        "原音、配樂版：播放，再按一次停止。",
        "播放中改按另一個，會從同一個位置接著聽。",
        "分享：把聲音檔傳給別人。",
    )

    Screen.SETTINGS -> listOf("點分類展開，再點項目選擇。", "項目旁邊的 ⓘ 有更多說明。")
}
