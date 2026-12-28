package tw.edu.pu.csim.CHUNG.voice2melody.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlin.concurrent.thread

/**
 * 人聲＋伴奏的即時試聽。邊播邊用 [Mixer] 混音，所以拉音量滑桿馬上聽得到變化。
 */
class PreviewPlayer {

    /** 一次播放；換歌或停止時整個丟掉，舊的執行緒不會影響新的播放。 */
    private class Session(val track: AudioTrack) {
        @Volatile
        var stopped = false
    }

    private val main = Handler(Looper.getMainLooper())
    private var session: Session? = null

    @Volatile
    var vocalLevel = 1f

    @Volatile
    var backingLevel = 0.5f

    /** [backing] 為 null 時只播清唱。播完（不是被停止）才呼叫 [onDone]。 */
    fun play(vocal: ShortArray, backing: ShortArray?, sampleRate: Int, onDone: () -> Unit): Boolean {
        stop()
        val minimum = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(maxOf(minimum, sampleRate / 5)) // 約 0.1 秒
                .build()
                .also { it.play() }
        } catch (e: Exception) {
            Log.e(TAG, "無法播放", e)
            return false
        }

        val current = Session(track)
        session = current
        thread(name = "preview-player") {
            val chunk = ShortArray(1024)
            var position = 0
            while (!current.stopped) {
                val count = Mixer.mixInto(chunk, position, vocal, vocalLevel, backing, backingLevel)
                if (count == 0) break
                val written = track.write(chunk, 0, count)
                if (written <= 0) break
                position += written
            }
            // 等緩衝區裡剩下的聲音播完
            if (!current.stopped) {
                runCatching { track.stop() }
                var waited = 0
                while (!current.stopped && track.playbackHeadPosition < position && waited < 1_000) {
                    Thread.sleep(20)
                    waited += 20
                }
            }
            synchronized(current) { track.release() }
            if (!current.stopped) main.post { if (session === current) onDone() }
        }
        return true
    }

    fun stop() {
        val current = session ?: return
        session = null
        current.stopped = true
        // pause 會讓阻塞中的 write 立刻返回；track 可能已經播完並釋放
        synchronized(current) {
            runCatching {
                current.track.pause()
                current.track.flush()
            }
        }
    }

    private companion object {
        const val TAG = "PreviewPlayer"
    }
}
