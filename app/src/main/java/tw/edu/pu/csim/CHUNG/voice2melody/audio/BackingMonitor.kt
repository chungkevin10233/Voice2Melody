package tw.edu.pu.csim.CHUNG.voice2melody.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlin.concurrent.thread

/** 錄音的同時播伴奏給歌者聽。聲音一段一段向來源要，所以可以邊唱邊生成。 */
class BackingMonitor {

    private class Session(val track: AudioTrack) {
        @Volatile
        var stopped = false
        var worker: Thread? = null
    }

    private val main = Handler(Looper.getMainLooper())
    private var session: Session? = null

    @Volatile
    var level = 0.5f

    /** 第 0 個取樣從喇叭／耳機出來的時間（System.nanoTime），用來對齊歌聲；問不到時為 null。 */
    @Volatile
    var startNanos: Long? = null
        private set

    /**
     * [next] 回傳 null 代表播完，這時（不是被停止）呼叫 [onFinished]。
     * [onPlayed] 拿到實際送出的聲音（已乘上音量），供回音消除用。
     */
    fun start(
        sampleRate: Int,
        next: () -> ShortArray?,
        onPlayed: ((ShortArray, Int) -> Unit)? = null,
        onFinished: () -> Unit,
    ): Boolean {
        stop()
        startNanos = null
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
                // 約 0.4 秒：即時配和弦要花一點時間計算，緩衝太小會斷音
                .setBufferSizeInBytes(maxOf(minimum, sampleRate * 4 / 5))
                .build()
                .also { it.play() }
        } catch (e: Exception) {
            Log.e(TAG, "無法播放伴奏", e)
            return false
        }

        val current = Session(track)
        session = current
        current.worker = thread(name = "backing-monitor") {
            val chunk = ShortArray(1024)
            val timestamp = AudioTimestamp()
            var written = 0
            var broken = false
            while (!current.stopped && !broken) {
                val block = next() ?: break
                var offset = 0
                while (!current.stopped && offset < block.size) {
                    val count = minOf(chunk.size, block.size - offset)
                    val gain = level
                    for (i in 0 until count) chunk[i] = (block[offset + i] * gain).toInt().toShort()
                    val result = track.write(chunk, 0, count)
                    if (result <= 0) {
                        broken = true
                        break
                    }
                    onPlayed?.invoke(chunk, result)
                    offset += result
                    written += result
                    if (track.getTimestamp(timestamp) && timestamp.framePosition > 0) {
                        startNanos = timestamp.nanoTime - timestamp.framePosition * 1_000_000_000L / sampleRate
                    }
                }
            }
            if (!current.stopped) {
                runCatching { track.stop() }
                var waited = 0
                while (!current.stopped && track.playbackHeadPosition < written && waited < 1_000) {
                    Thread.sleep(20)
                    waited += 20
                }
            }
            synchronized(current) { track.release() }
            if (!current.stopped) main.post { if (session === current) onFinished() }
        }
        return true
    }

    /** 停止，並等播放執行緒結束。 */
    fun stop() {
        val current = session ?: return
        session = null
        current.stopped = true
        synchronized(current) {
            runCatching {
                current.track.pause()
                current.track.flush()
            }
        }
        current.worker?.join(1_000)
    }

    private companion object {
        const val TAG = "BackingMonitor"
    }
}
