package tw.edu.pu.csim.CHUNG.voice2melody.feedback

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale
import kotlinx.coroutines.delay
import tw.edu.pu.csim.CHUNG.voice2melody.settings.SpeechRate
import tw.edu.pu.csim.CHUNG.voice2melody.settings.Vibration

/** 震動、提示音、語音朗讀。任何一項裝置不支援都只是安靜略過，不影響錄音。 */
class Feedback(private val context: Context) {

    @Suppress("DEPRECATION")
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    private var tone: ToneGenerator? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pending: Pair<String, SpeechRate>? = null

    fun vibrate(level: Vibration) {
        if (level == Vibration.OFF) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            v.vibrate(VibrationEffect.createOneShot(level.millis, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(level.millis)
        }
    }

    fun beep(start: Boolean) {
        runCatching {
            val generator = tone ?: ToneGenerator(AudioManager.STREAM_MUSIC, 90).also { tone = it }
            generator.startTone(
                if (start) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_BEEP2,
                180,
            )
        }.onFailure { Log.w(TAG, "無法播放提示音", it) }
    }

    fun speak(text: String, rate: SpeechRate) {
        val engine = tts
        if (engine != null && ttsReady) {
            engine.setSpeechRate(rate.rate)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "v2m")
            return
        }
        // 第一次使用時才啟動語音引擎，啟動完成後補唸最後一句
        pending = text to rate
        if (engine == null) {
            tts = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.TAIWAN
                    ttsReady = true
                    pending?.let { (t, r) -> speak(t, r) }
                    pending = null
                } else {
                    Log.w(TAG, "這台裝置沒有可用的語音引擎")
                }
            }
        }
    }

    /** 等震動、提示音、語音都結束，免得被麥克風錄進去。 */
    suspend fun awaitQuiet() {
        delay(300)
        var waited = 0
        while (waited < 3_000 && (pending != null || tts?.isSpeaking == true)) {
            delay(100)
            waited += 100
        }
    }

    fun release() {
        tone?.release()
        tone = null
        tts?.shutdown()
        tts = null
        ttsReady = false
    }

    private companion object {
        const val TAG = "Feedback"
    }
}
