package tw.edu.pu.csim.CHUNG.voice2melody

import android.media.AudioManager
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import tw.edu.pu.csim.CHUNG.voice2melody.settings.StopMode
import tw.edu.pu.csim.CHUNG.voice2melody.settings.VolumeKeyMode
import tw.edu.pu.csim.CHUNG.voice2melody.ui.AppViewModel
import tw.edu.pu.csim.CHUNG.voice2melody.ui.RecordPhase
import tw.edu.pu.csim.CHUNG.voice2melody.ui.Screen
import tw.edu.pu.csim.CHUNG.voice2melody.ui.Voice2MelodyApp

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()

    /** 目前被 App 接手、還沒放開的音量鍵（0 表示沒有） */
    private var heldVolumeKey = 0

    /** 這次按壓是否已經觸發過長按停止 */
    private var holdHandled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // 沒在播放時按音量鍵，也是調整歌曲的音量
        volumeControlStream = AudioManager.STREAM_MUSIC
        setContent { Voice2MelodyApp(viewModel) }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) viewModel.onBackground()
    }

    /**
     * 在唱歌畫面，實體音量鍵依設定控制錄音。
     * 其他畫面、或設定為「不使用」時不攔截，音量鍵照常調整音量。
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (!isVolumeKey(keyCode)) return super.onKeyDown(keyCode, event)

        if (event.repeatCount == 0) {
            val takeOver = viewModel.uiState.screen == Screen.RECORD &&
                viewModel.settings.volumeKeys != VolumeKeyMode.OFF
            heldVolumeKey = if (takeOver) keyCode else 0
            holdHandled = false
            if (takeOver && !needsHold(keyCode)) handleKey(keyCode)
        } else if (heldVolumeKey == keyCode && !holdHandled && needsHold(keyCode)) {
            // 系統開始送出重複事件 = 按住超過約半秒
            holdHandled = true
            handleKey(keyCode)
        }
        // 停止錄音後畫面會切換，同一次按壓的後續事件仍要吃掉
        return heldVolumeKey == keyCode || super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (heldVolumeKey == keyCode && isVolumeKey(keyCode)) {
            heldVolumeKey = 0
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun isVolumeKey(code: Int) =
        code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN

    /** 「長按停止」模式下，停止錄音的那次按壓要按住。 */
    private fun needsHold(code: Int): Boolean {
        val isStop = viewModel.settings.volumeKeys == VolumeKeyMode.TOGGLE ||
            code == KeyEvent.KEYCODE_VOLUME_DOWN
        return isStop &&
            viewModel.settings.stopMode == StopMode.HOLD &&
            viewModel.uiState.phase == RecordPhase.RECORDING
    }

    private fun handleKey(code: Int) {
        when {
            viewModel.settings.volumeKeys == VolumeKeyMode.TOGGLE -> viewModel.toggleRecording()
            code == KeyEvent.KEYCODE_VOLUME_UP -> viewModel.startFromKey()
            else -> viewModel.stopFromKey()
        }
    }
}
