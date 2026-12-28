package tw.edu.pu.csim.CHUNG.voice2melody.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaRecorder
import android.util.Log
import kotlin.concurrent.thread

/** 用 AudioRecord 收單聲道 16-bit PCM，停止後一次交出整段聲音。 */
class VoiceRecorder(val sampleRate: Int = 44100) {

    private var record: AudioRecord? = null
    private var reader: Thread? = null

    @Volatile
    private var running = false
    private val chunks = ArrayList<ShortArray>()

    /** 第 0 個取樣被麥克風收到的時間（System.nanoTime）；問不到時為 null */
    @Volatile
    var startNanos: Long? = null
        private set

    /** 開始錄音；麥克風打不開（沒有權限、被別的 App 占用）時回傳 false。[onChunk] 在錄音執行緒呼叫。 */
    @SuppressLint("MissingPermission") // 呼叫前由 ViewModel 確認過權限
    fun start(maxSeconds: Int, onChunk: ((ShortArray) -> Unit)? = null): Boolean {
        stop()
        val minimum = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minimum <= 0) return false

        val recorder = try {
            AudioRecord(
                // 不套用通話用的降噪與自動增益，歌聲的音高比較完整
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minimum, sampleRate), // 約半秒的緩衝
            )
        } catch (e: Exception) {
            Log.e(TAG, "無法建立 AudioRecord", e)
            return false
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }
        try {
            recorder.startRecording()
        } catch (e: IllegalStateException) {
            Log.e(TAG, "無法開始錄音", e)
            recorder.release()
            return false
        }
        if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            recorder.release()
            return false
        }

        record = recorder
        chunks.clear()
        running = true
        startNanos = null
        val limit = maxSeconds * sampleRate
        reader = thread(name = "voice-recorder") {
            val buffer = ShortArray(2048)
            var total = 0
            val timestamp = AudioTimestamp()
            while (running && total < limit) {
                val read = recorder.read(buffer, 0, minOf(buffer.size, limit - total))
                if (read < 0) break
                if (read > 0) {
                    val chunk = buffer.copyOf(read)
                    chunks += chunk
                    total += read
                    onChunk?.invoke(chunk)
                    if (recorder.getTimestamp(timestamp, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS &&
                        timestamp.framePosition > 0
                    ) {
                        startNanos = timestamp.nanoTime - timestamp.framePosition * 1_000_000_000L / sampleRate
                    }
                }
            }
        }
        return true
    }

    /** 停止並回傳錄到的聲音；沒有在錄音時回傳空陣列。 */
    fun stop(): ShortArray {
        val recorder = record ?: return ShortArray(0)
        running = false
        reader?.join(1_000)
        reader = null
        runCatching { recorder.stop() }
        recorder.release()
        record = null

        val result = ShortArray(chunks.sumOf { it.size })
        var offset = 0
        chunks.forEach {
            it.copyInto(result, offset)
            offset += it.size
        }
        chunks.clear()
        return result
    }

    private companion object {
        const val TAG = "VoiceRecorder"
    }
}
