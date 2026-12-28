package tw.edu.pu.csim.CHUNG.voice2melody.audio

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

/**
 * 歌本的播放器（Media3 ExoPlayer）。只能在主執行緒使用。
 * 播完、出錯、來電或拔掉耳機而停下時呼叫 [onStopped]；出錯時參數為 true。
 */
class SongPlayer(private val context: Context, private val onStopped: (failed: Boolean) -> Unit) {

    private var player: ExoPlayer? = null

    val positionMs: Long get() = player?.currentPosition ?: 0L

    /** 還沒讀出長度時為 0 */
    val durationMs: Long get() = player?.duration?.takeIf { it != C.TIME_UNSET } ?: 0L

    fun play(file: File, fromMs: Long) {
        val exo = player ?: create().also { player = it }
        exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)), fromMs)
        exo.prepare()
        exo.play()
    }

    fun stop() {
        player?.stop()
        player?.clearMediaItems()
    }

    fun release() {
        player?.release()
        player = null
    }

    private fun create(): ExoPlayer {
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        return ExoPlayer.Builder(context)
            .setAudioAttributes(attributes, true) // 來電時自動讓出聲音
            .setHandleAudioBecomingNoisy(true) // 拔耳機時不要突然外放
            .build()
            .apply {
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_ENDED) onStopped(false)
                    }

                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        val interrupted = reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ||
                            reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
                        if (!playWhenReady && interrupted) onStopped(false)
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e("SongPlayer", "無法播放", error)
                        onStopped(true)
                    }
                })
            }
    }
}
