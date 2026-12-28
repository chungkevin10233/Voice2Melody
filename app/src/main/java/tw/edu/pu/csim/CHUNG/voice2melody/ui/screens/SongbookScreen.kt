package tw.edu.pu.csim.CHUNG.voice2melody.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.effectiveTextScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import tw.edu.pu.csim.CHUNG.voice2melody.R
import tw.edu.pu.csim.CHUNG.voice2melody.data.Song
import tw.edu.pu.csim.CHUNG.voice2melody.model.AccompanimentStyle
import tw.edu.pu.csim.CHUNG.voice2melody.model.Mood
import tw.edu.pu.csim.CHUNG.voice2melody.ui.Preview
import tw.edu.pu.csim.CHUNG.voice2melody.ui.SongPlayback
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.GameDialog
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.Block
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.GameButton
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.Panel
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.Picture
import tw.edu.pu.csim.CHUNG.voice2melody.ui.components.picture
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.LocalPalette
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.LocalSettings

/** [songs] 為 null 表示資料庫還在讀取。 */
@Composable
fun SongbookScreen(
    songs: List<Song>?,
    playback: SongPlayback?,
    positionMs: () -> Long,
    onRecord: () -> Unit,
    onPlay: (Song, Preview) -> Unit,
    onShare: (Song, Preview) -> Unit,
) {
    // 按了分享、還在選版本的那首歌
    var sharing by remember { mutableStateOf<Song?>(null) }

    sharing?.let { song ->
        ShareDialog(
            song = song,
            onPick = { kind ->
                sharing = null
                onShare(song, kind)
            },
            onDismiss = { sharing = null },
        )
    }

    // 手機一欄；平板或橫放時自動變兩欄以上
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 320.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (songs != null && songs.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Panel {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Picture(R.drawable.img_note, 96.dp)
                        Text(
                            "還沒有歌\n去唱第一首吧！",
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                        )
                        GameButton(
                            text = "去唱歌",
                            icon = Icons.Rounded.Mic,
                            onClick = onRecord,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        items(songs.orEmpty(), key = { it.id }) { song ->
            SongCard(
                song = song,
                playing = playback?.takeIf { it.songId == song.id }?.kind,
                positionMs = positionMs,
                onPlay = { kind -> onPlay(song, kind) },
                onShare = { sharing = song },
            )
        }
    }
}

@Composable
private fun SongCard(
    song: Song,
    playing: Preview?,
    positionMs: () -> Long,
    onPlay: (Preview) -> Unit,
    onShare: () -> Unit,
) {
    val settings = LocalSettings.current
    val palette = LocalPalette.current
    val style = AccompanimentStyle.fromName(song.style)
    val mood = Mood.fromName(song.mood)
    val date = SimpleDateFormat("yyyy/MM/dd", Locale.TAIWAN).format(Date(song.createdAt))
    // 字很大時，三個按鈕改成直排
    val stacked = effectiveTextScale() >= 1.2f

    Panel {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Picture(mood.picture, 60.dp)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(song.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    // 有插圖時心情用圖片表示，關閉插圖才寫出來
                    "$date ・ ${style.label} ・ ${song.keyName}" +
                        if (settings.showPictures) "" else " ・ ${mood.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.inkSoft,
                )
            }
        }

        Text(
            text = if (playing == null) {
                "長度 ${clock(song.durationMs)}"
            } else {
                "播放中 ${clock(positionMs())}"
            },
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        val play = @Composable { kind: Preview, name: String, block: Block, modifier: Modifier ->
            val active = playing == kind
            GameButton(
                text = if (active) "停止" else name,
                label = if (active) "停止播放「${song.title}」" else "播放「${song.title}」的$name",
                icon = if (active) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                onClick = { onPlay(kind) },
                block = block,
                modifier = modifier,
            )
        }
        val original = @Composable { modifier: Modifier -> play(Preview.VOCAL, "原音", palette.accent, modifier) }
        val mixed = @Composable { modifier: Modifier -> play(Preview.MIX, "配樂版", palette.primary, modifier) }
        val share = @Composable { modifier: Modifier ->
            // 簡易畫面不顯示分享
            if (!settings.simpleMode) {
                GameButton(
                    text = "分享",
                    label = "分享「${song.title}」",
                    icon = Icons.Rounded.Share,
                    onClick = onShare,
                    block = palette.secondary,
                    modifier = modifier,
                )
            }
        }

        if (stacked) {
            original(Modifier.fillMaxWidth())
            mixed(Modifier.fillMaxWidth())
            share(Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                original(Modifier.weight(1f))
                mixed(Modifier.weight(1.25f))
            }
            share(Modifier.fillMaxWidth())
        }
    }
}

/** 毫秒轉成 分:秒 */
private fun clock(ms: Long): String {
    val seconds = (ms + 500) / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

@Composable
private fun ShareDialog(song: Song, onPick: (Preview) -> Unit, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    GameDialog(onDismiss) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "要分享哪一個？",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "對方會拿到「${song.title}」的聲音檔",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            GameButton(
                text = "配樂版",
                onClick = { onPick(Preview.MIX) },
                block = palette.primary,
                modifier = Modifier.fillMaxWidth(),
            )
            GameButton(
                text = "只有歌聲",
                onClick = { onPick(Preview.VOCAL) },
                block = palette.accent,
                modifier = Modifier.fillMaxWidth(),
            )
            GameButton(
                text = "取消",
                onClick = onDismiss,
                block = palette.plain,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
