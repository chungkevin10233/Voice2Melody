package tw.edu.pu.csim.CHUNG.voice2melody.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tw.edu.pu.csim.CHUNG.voice2melody.audio.AccompanimentProvider
import tw.edu.pu.csim.CHUNG.voice2melody.audio.BackingMonitor
import tw.edu.pu.csim.CHUNG.voice2melody.audio.EchoCanceller
import tw.edu.pu.csim.CHUNG.voice2melody.audio.LiveAccompanist
import tw.edu.pu.csim.CHUNG.voice2melody.audio.LocalSynthAccompanimentProvider
import tw.edu.pu.csim.CHUNG.voice2melody.audio.MelodyAnalyzer
import tw.edu.pu.csim.CHUNG.voice2melody.audio.Mixer
import tw.edu.pu.csim.CHUNG.voice2melody.audio.PreviewPlayer
import tw.edu.pu.csim.CHUNG.voice2melody.audio.SongPlayer
import tw.edu.pu.csim.CHUNG.voice2melody.audio.VoiceRecorder
import tw.edu.pu.csim.CHUNG.voice2melody.audio.WavFile
import tw.edu.pu.csim.CHUNG.voice2melody.audio.addGuideMelody
import tw.edu.pu.csim.CHUNG.voice2melody.audio.alignToBacking
import tw.edu.pu.csim.CHUNG.voice2melody.data.AppDatabase
import tw.edu.pu.csim.CHUNG.voice2melody.data.Song
import tw.edu.pu.csim.CHUNG.voice2melody.feedback.Feedback
import tw.edu.pu.csim.CHUNG.voice2melody.model.AccompanimentStyle
import tw.edu.pu.csim.CHUNG.voice2melody.model.Mood
import tw.edu.pu.csim.CHUNG.voice2melody.model.NurserySong
import tw.edu.pu.csim.CHUNG.voice2melody.model.SongAnalysis
import tw.edu.pu.csim.CHUNG.voice2melody.settings.AppSettings
import tw.edu.pu.csim.CHUNG.voice2melody.settings.SettingsStore
import tw.edu.pu.csim.CHUNG.voice2melody.settings.SingMode

/** 主要畫面。ARRANGE 是錄完音之後的配樂畫面。 */
enum class Screen(val title: String) {
    RECORD("唱歌"),
    ARRANGE("配樂"),
    SONGS("選兒歌"),
    SONGBOOK("我的歌本"),
    SETTINGS("設定"),
}

/** COUNTDOWN 且倒數剩 0 表示正在等提示音講完，麥克風即將打開。 */
enum class RecordPhase { IDLE, COUNTDOWN, RECORDING }

/** 試聽的內容：清唱或配樂版。 */
enum class Preview { VOCAL, MIX }

/** 歌本裡正在播放的歌。 */
data class SongPlayback(val songId: Long, val kind: Preview)

/** 錄好、還沒保存的歌。 */
data class Draft(
    val title: String,
    val createdAt: Long,
    val durationMs: Long,
    val style: AccompanimentStyle,
    val vocalVolume: Float,
    val accompanimentVolume: Float,
    val analysis: SongAnalysis = SongAnalysis(),
    val mood: Mood = Mood.HAPPY,
)

data class UiState(
    val screen: Screen = Screen.RECORD,
    val phase: RecordPhase = RecordPhase.IDLE,
    val countdownLeft: Int = 0,
    val elapsedSeconds: Long = 0,
    /** 有伴奏的錄音中，畫面上的提示（前奏、第幾句……） */
    val backingStatus: String? = null,
    val draft: Draft? = null,
    /** 有沒保存的歌又要重唱時，先要求再按一次 */
    val askRerecord: Boolean = false,
    val isAnalyzing: Boolean = false,
    val playing: Preview? = null,
    /** 按了試聽、伴奏還在產生中 */
    val preparing: Preview? = null,
    val songPlayback: SongPlayback? = null,
    val isSaving: Boolean = false,
    /** 要向使用者要麥克風權限 */
    val needPermission: Boolean = false,
    /** 要用 Snackbar 顯示的一次性訊息 */
    val message: String? = null,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = AppDatabase.get(application).songDao()
    private val store = SettingsStore(application)
    private val feedback = Feedback(application)
    private val recorder = VoiceRecorder()
    private val player = PreviewPlayer()
    private val provider: AccompanimentProvider = LocalSynthAccompanimentProvider()
    private val songFolder = File(application.filesDir, "songs")
    private val songPlayer = SongPlayer(application, ::onSongStopped)
    private val monitor = BackingMonitor()

    /** 這次錄音用的伴奏：兒歌或即時伴奏，清唱時兩個都是 null */
    private var nursery: NurserySong? = null
    private var accompanist: LiveAccompanist? = null

    /** 沒插有線耳機時用來扣掉麥克風收到的伴奏 */
    private var echo: EchoCanceller? = null
    private var nurseryBpm = 0

    /** 歌本播放進度（毫秒）；獨立出來，更新時不必重組整個畫面 */
    var songPositionMs by mutableLongStateOf(0L)
        private set
    private var progressJob: Job? = null

    var settings by mutableStateOf(store.load())
        private set

    /** 用 Compose state（而非 StateFlow），中文輸入法打歌名時游標才不會跳動。 */
    var uiState by mutableStateOf(UiState())
        private set

    val songs: StateFlow<List<Song>?> = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 目前草稿的清唱，以及最後一次產生的伴奏（只留一份，長錄音時三份會用光記憶體） */
    private var vocal = ShortArray(0)
    private var backingCache: Pair<AccompanimentStyle, ShortArray>? = null

    private var recordJob: Job? = null
    private var analyzeJob: Job? = null
    private var previewJob: Job? = null
    private var lastToggleAt = 0L

    // ---------- 設定 ----------

    fun updateSettings(change: (AppSettings) -> AppSettings) {
        settings = change(settings)
        store.save(settings)
    }

    // ---------- 回饋 ----------

    /** 任何按鈕被按下時呼叫。 */
    fun onPress(label: String) {
        // 錄音中不唸按鈕名稱，避免被錄進歌裡
        if (uiState.phase == RecordPhase.RECORDING) return
        feedback.vibrate(settings.vibration)
        if (settings.speakOnPress) feedback.speak(label, settings.speechRate)
    }

    private fun say(text: String) {
        if (settings.voicePrompt) feedback.speak(text, settings.speechRate)
    }

    private fun cue(start: Boolean, text: String) {
        feedback.vibrate(settings.vibration)
        if (settings.soundCue) feedback.beep(start)
        say(text)
    }

    // ---------- 錄音 ----------

    /** 螢幕大按鈕與音量鍵共用：開始、取消倒數或停止。 */
    fun toggleRecording() {
        if (!passTapGuard()) return
        when (uiState.phase) {
            RecordPhase.IDLE -> requestStart()
            RecordPhase.COUNTDOWN -> cancelCountdown()
            RecordPhase.RECORDING -> stopRecording()
        }
    }

    /** 音量鍵「上開始、下停止」模式使用。 */
    fun startFromKey() {
        if (uiState.phase == RecordPhase.IDLE && passTapGuard()) requestStart()
    }

    fun stopFromKey() {
        if (uiState.phase == RecordPhase.IDLE || !passTapGuard()) return
        if (uiState.phase == RecordPhase.COUNTDOWN) cancelCountdown() else stopRecording()
    }

    /** 短時間內的連按會忽略，避免手抖造成「一開始就停止」。 */
    private fun passTapGuard(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (lastToggleAt != 0L && now - lastToggleAt < settings.tapGuard.millis) return false
        lastToggleAt = now
        return true
    }

    private fun hasMicrophonePermission() =
        getApplication<Application>().checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun permissionRequested() {
        uiState = uiState.copy(needPermission = false)
    }

    fun onPermissionResult(granted: Boolean) {
        if (granted) {
            if (uiState.phase == RecordPhase.IDLE) requestStart()
        } else {
            showMessage("需要麥克風權限才能錄音，請到系統設定開啟")
        }
    }

    private fun requestStart() {
        if (uiState.isSaving) return
        if (!hasMicrophonePermission()) {
            uiState = uiState.copy(needPermission = true)
            return
        }
        val mode = settings.singMode
        if (uiState.draft != null && settings.confirmRerecord && !uiState.askRerecord) {
            uiState = uiState.copy(askRerecord = true)
            feedback.vibrate(settings.vibration)
            say("剛剛的歌還沒保存，再按一次就重新唱")
            return
        }
        stopSong()
        stopPreview()
        val countdown = settings.countdown.seconds
        uiState = uiState.copy(
            screen = Screen.RECORD,
            askRerecord = false,
            phase = RecordPhase.COUNTDOWN,
            countdownLeft = countdown,
            elapsedSeconds = 0,
            backingStatus = null,
        )
        nursery = settings.nurserySong.takeIf { mode == SingMode.NURSERY }
        nurseryBpm = nursery?.bpmAt(settings.nurserySpeed) ?: 0
        accompanist = if (mode == SingMode.LIVE) {
            LiveAccompanist(settings.defaultStyle, settings.liveSpeed.bpm, recorder.sampleRate)
        } else {
            null
        }
        echo = if (mode != SingMode.FREE && !hasWiredHeadphones()) EchoCanceller(recorder.sampleRate) else null
        recordJob = viewModelScope.launch {
            val guide = nursery?.let { nurseryBacking(it) }
            for (left in countdown downTo 1) {
                uiState = uiState.copy(countdownLeft = left)
                feedback.vibrate(settings.vibration)
                say(left.toString())
                delay(1_000)
            }
            uiState = uiState.copy(countdownLeft = 0)
            val prompt = when {
                nursery != null -> "先聽前奏"
                echo != null -> "聽完咻一聲再唱"
                else -> "開始唱"
            }
            cue(start = true, text = prompt)
            feedback.awaitQuiet()

            // 兒歌唱完整首就停，不受錄音長度設定限制
            val max = guide?.let { it.size / recorder.sampleRate + 4 } ?: settings.maxLength.seconds
            val live = accompanist
            val canceller = echo
            val listen: ((ShortArray) -> Unit)? = live?.let {
                { chunk -> live.feed(canceller?.process(chunk) ?: chunk) }
            }
            if (!recorder.start(max, listen)) {
                uiState = uiState.copy(phase = RecordPhase.IDLE)
                showMessage("麥克風打不開，請確認沒有其他 App 正在錄音")
                return@launch
            }
            if ((guide != null || live != null) && !startBacking(guide, live)) {
                recorder.stop()
                uiState = uiState.copy(phase = RecordPhase.IDLE)
                showMessage("伴奏播不出來，請再試一次")
                return@launch
            }
            val startedAt = SystemClock.elapsedRealtime()
            // 插著耳機開始的，中途拔掉就停（聲音會突然外放）
            val wearing = hasHeadphones()
            uiState = uiState.copy(phase = RecordPhase.RECORDING)
            while (isActive) {
                delay(200)
                val elapsed = SystemClock.elapsedRealtime() - startedAt
                uiState = uiState.copy(
                    elapsedSeconds = elapsed / 1000,
                    backingStatus = backingStatus(elapsed / 1000.0),
                )
                if (live != null && wearing && !hasHeadphones()) {
                    stopRecording()
                    showMessage("耳機拔掉了，先停下來")
                } else if (elapsed / 1000 >= max) {
                    stopRecording()
                }
            }
        }
    }

    private fun cancelCountdown() {
        recordJob?.cancel()
        uiState = uiState.copy(phase = RecordPhase.IDLE)
        cue(start = false, text = "已取消")
    }

    fun stopRecording() {
        if (uiState.phase != RecordPhase.RECORDING) return
        recordJob?.cancel()
        monitor.stop()
        var samples = recorder.stop()
        val song = nursery
        val live = accompanist
        val canceller = echo
        echo = null // 播出紀錄很大，用完就放掉
        val recordNanos = recorder.startNanos
        val playNanos = monitor.startNanos
        // 有校正聲時，扣掉開頭那段之後還要剩下聲音
        val minimum = canceller?.let { it.preamble.size + recorder.sampleRate / 2 } ?: 0
        if (samples.size <= minimum) {
            uiState = uiState.copy(phase = RecordPhase.IDLE)
            showMessage("沒有錄到聲音，請再試一次")
            return
        }

        analyzeJob?.cancel()
        backingCache = null
        val now = System.currentTimeMillis()
        val date = SimpleDateFormat("M/d HH:mm", Locale.TAIWAN).format(Date(now))
        uiState = uiState.copy(
            phase = RecordPhase.IDLE,
            screen = Screen.ARRANGE,
            isAnalyzing = true,
            draft = Draft(
                title = song?.let { "${it.label} $date" } ?: "$date 的歌",
                createdAt = now,
                durationMs = samples.size * 1000L / recorder.sampleRate,
                style = settings.defaultStyle,
                vocalVolume = settings.defaultVocalVolume,
                accompanimentVolume = settings.defaultBackingVolume,
            ),
        )
        cue(start = false, text = "錄好了")

        analyzeJob = viewModelScope.launch {
            var silent = false
            if (song != null || live != null) {
                samples = withContext(Dispatchers.Default) {
                    alignVocal(samples, canceller, recordNanos, playNanos)
                }
                uiState = uiState.copy(
                    draft = uiState.draft?.copy(durationMs = samples.size * 1000L / recorder.sampleRate),
                )
            }
            vocal = samples
            val analysis = try {
                withContext(Dispatchers.Default) {
                    silent = samples.all { abs(it.toInt()) < SILENCE }
                    // 提早停止時，伴奏收在歌聲結束的地方
                    val vocalSec = samples.size.toDouble() / recorder.sampleRate
                    song?.analysis(nurseryBpm)?.let { it.copy(endSec = minOf(it.endSec, vocalSec)) }
                        ?: live?.analysis()
                        ?: MelodyAnalyzer.analyze(samples, recorder.sampleRate)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "分析失敗，改用預設和弦", e)
                SongAnalysis()
            }
            uiState = uiState.copy(
                isAnalyzing = false,
                draft = uiState.draft?.copy(analysis = analysis),
            )
            if (silent) showMessage("幾乎沒有聲音，請檢查麥克風有沒有被遮住")
        }
    }

    // ---------- 邊唱邊伴奏 ----------

    /** 扣掉回音（如果有），並讓第 0 個取樣對齊伴奏的開頭。 */
    private fun alignVocal(
        samples: ShortArray,
        canceller: EchoCanceller?,
        recordNanos: Long?,
        playNanos: Long?,
    ): ShortArray {
        val rate = recorder.sampleRate
        if (canceller == null) return alignToBacking(samples, recordNanos, playNanos, rate)
        val skip = canceller.preamble.size
        // 有回音時，直接用聽到校正聲的位置對齊，比時間戳準
        canceller.clean(samples)?.let { (cleaned, delay) ->
            return cleaned.copyOfRange(minOf(delay + skip, cleaned.size), cleaned.size)
        }
        val aligned = alignToBacking(samples, recordNanos, playNanos, rate)
        return aligned.copyOfRange(minOf(skip, aligned.size), aligned.size)
    }

    @SuppressLint("InlinedApi") // 只是拿常數比對
    private fun hasWiredHeadphones(): Boolean {
        val audio = getApplication<Application>().getSystemService(AudioManager::class.java)
        return audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
    }

    @SuppressLint("InlinedApi") // 只是拿常數比對，舊版系統不會有這些裝置類型
    private fun hasHeadphones(): Boolean {
        val audio = getApplication<Application>().getSystemService(AudioManager::class.java)
        return audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_HEARING_AID
        }
    }

    /** 兒歌的伴奏加上示範旋律。 */
    private suspend fun nurseryBacking(song: NurserySong): ShortArray = withContext(Dispatchers.Default) {
        val rate = recorder.sampleRate
        val length = (song.lengthSec(nurseryBpm) * rate).toInt()
        provider.generate(song.analysis(nurseryBpm), settings.defaultStyle, length, rate)
            .also { addGuideMelody(it, song, nurseryBpm, rate) }
    }

    private fun startBacking(guide: ShortArray?, live: LiveAccompanist?): Boolean {
        monitor.level = settings.defaultBackingVolume.coerceAtLeast(0.1f)
        val canceller = echo
        var preamble = canceller?.preamble
        var position = 0
        val next: () -> ShortArray? = {
            val first = preamble
            if (first != null) {
                preamble = null
                first
            } else if (guide == null) {
                live?.nextBlock()
            } else if (position >= guide.size) {
                null
            } else {
                val end = minOf(position + 8192, guide.size)
                guide.copyOfRange(position, end).also { position = end }
            }
        }
        // 兒歌的伴奏播完就自動停止錄音
        return monitor.start(recorder.sampleRate, next, canceller?.let { it::onPlayed }, ::stopRecording)
    }

    private fun backingStatus(seconds: Double): String? {
        val calibration = echo?.let { it.preamble.size.toDouble() / recorder.sampleRate } ?: 0.0
        if (seconds < calibration) return "校正中，先別出聲"
        nursery?.let { song ->
            val sungBeats = (seconds - calibration) * nurseryBpm / 60 - NurserySong.INTRO_BEATS
            val phrases = (song.beats / NurserySong.PHRASE_BEATS).toInt()
            return if (sungBeats < 0) {
                "前奏，等一下再唱"
            } else {
                "第 ${minOf(phrases, (sungBeats / NurserySong.PHRASE_BEATS).toInt() + 1)} 句，共 $phrases 句"
            }
        }
        return accompanist?.let { if (it.following) "伴奏跟上了" else "跟著拍子唱" }
    }

    /** 返回鍵在錄音或倒數時的行為。 */
    fun abortOrStop() {
        if (uiState.phase == RecordPhase.COUNTDOWN) cancelCountdown() else stopRecording()
    }

    /** App 退到背景：麥克風和喇叭都要放掉。 */
    fun onBackground() {
        if (uiState.phase != RecordPhase.IDLE) abortOrStop()
        stopPreview()
        stopSong()
    }

    // ---------- 畫面切換 ----------

    fun openRecord() = navigate(Screen.RECORD)

    fun openSongbook() = navigate(Screen.SONGBOOK)

    fun openSettings() = navigate(Screen.SETTINGS)

    fun openSongPicker() = navigate(Screen.SONGS)

    fun chooseSong(song: NurserySong) {
        updateSettings { it.copy(singMode = SingMode.NURSERY, nurserySong = song) }
        navigate(Screen.RECORD)
    }

    fun openDraft() {
        if (uiState.draft != null) navigate(Screen.ARRANGE)
    }

    private fun navigate(screen: Screen) {
        if (uiState.phase != RecordPhase.IDLE || uiState.screen == screen) return
        stopSong()
        stopPreview()
        uiState = uiState.copy(screen = screen, askRerecord = false)
        say(screen.title)
    }

    // ---------- 配樂畫面 ----------

    fun updateDraft(change: (Draft) -> Draft) {
        val old = uiState.draft ?: return
        val new = change(old)
        uiState = uiState.copy(draft = new)
        applyLevels(new)
        // 播放配樂版時換風格，直接用新風格重播
        if (new.style != old.style && (uiState.playing ?: uiState.preparing) == Preview.MIX) {
            startPreview(Preview.MIX)
        }
    }

    /** 再按一次同一個試聽按鈕就停止。 */
    fun togglePreview(kind: Preview) {
        if (uiState.playing == kind || uiState.preparing == kind) stopPreview() else startPreview(kind)
    }

    private fun startPreview(kind: Preview) {
        val draft = uiState.draft ?: return
        if (uiState.isAnalyzing || uiState.isSaving) return
        stopPreview()
        uiState = uiState.copy(preparing = kind)
        previewJob = viewModelScope.launch {
            val backing = if (kind == Preview.MIX) backingFor(draft) else null
            val gain = withContext(Dispatchers.Default) { Mixer.vocalGain(vocal) }
            vocalGain = gain
            previewKind = kind
            applyLevels(uiState.draft ?: draft)
            val started = player.play(vocal, backing, recorder.sampleRate) {
                uiState = uiState.copy(playing = null)
            }
            uiState = uiState.copy(preparing = null, playing = if (started) kind else null)
            if (!started) showMessage("無法播放聲音")
        }
    }

    private var vocalGain = 1f
    private var previewKind = Preview.VOCAL

    private fun applyLevels(draft: Draft) {
        // 「聽清唱」不受人聲滑桿影響
        player.vocalLevel = vocalGain * if (previewKind == Preview.MIX) draft.vocalVolume else 1f
        player.backingLevel = draft.accompanimentVolume
    }

    private fun stopPreview() {
        previewJob?.cancel()
        player.stop()
        uiState = uiState.copy(playing = null, preparing = null)
    }

    private suspend fun backingFor(draft: Draft): ShortArray {
        backingCache?.let { (style, samples) -> if (style == draft.style) return samples }
        backingCache = null // 先放掉舊的，再產生新的
        val samples = withContext(Dispatchers.Default) {
            provider.generate(draft.analysis, draft.style, vocal.size, recorder.sampleRate)
        }
        backingCache = draft.style to samples
        return samples
    }

    /** 原音和配樂版分開存成兩個 WAV，再寫進歌本。 */
    fun saveDraft() {
        val draft = uiState.draft ?: return
        if (uiState.isSaving || uiState.isAnalyzing) return
        stopPreview()
        uiState = uiState.copy(isSaving = true)
        viewModelScope.launch {
            val original = File(songFolder, "${draft.createdAt}_original.wav")
            val mixed = File(songFolder, "${draft.createdAt}_mix.wav")
            try {
                val backing = backingFor(draft)
                withContext(Dispatchers.IO) {
                    val rate = recorder.sampleRate
                    WavFile.write(original, vocal, rate)
                    val mix = Mixer.mix(
                        vocal,
                        Mixer.vocalGain(vocal) * draft.vocalVolume,
                        backing,
                        draft.accompanimentVolume,
                    )
                    WavFile.write(mixed, mix, rate)
                }
                dao.insert(
                    Song(
                        title = draft.title.trim().ifEmpty { "我的歌" },
                        createdAt = draft.createdAt,
                        durationMs = draft.durationMs,
                        style = draft.style.name,
                        mood = draft.mood.name,
                        keyName = draft.analysis.keyName,
                        bpm = draft.analysis.bpm,
                        chords = draft.analysis.chords,
                        vocalVolume = draft.vocalVolume,
                        accompanimentVolume = draft.accompanimentVolume,
                        originalFileName = "songs/${original.name}",
                        mixedFileName = "songs/${mixed.name}",
                    ),
                )
                vocal = ShortArray(0)
                backingCache = null
                uiState = uiState.copy(
                    isSaving = false,
                    draft = null,
                    askRerecord = false,
                    screen = Screen.SONGBOOK,
                    message = "已保存到我的歌本",
                )
                say("已保存")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "保存歌曲失敗", e)
                original.delete()
                mixed.delete()
                uiState = uiState.copy(isSaving = false, message = "保存失敗，請確認手機空間後再試一次")
            }
        }
    }

    // ---------- 歌本 ----------

    private fun songFile(song: Song, kind: Preview): File? {
        val name = if (kind == Preview.MIX) song.mixedFileName else song.originalFileName
        return name?.let { File(getApplication<Application>().filesDir, it) }?.takeIf { it.isFile }
    }

    /** 再按一次停止；同一首歌換原音／配樂版時，從目前位置接著播，方便比較。 */
    fun toggleSong(song: Song, kind: Preview) {
        val current = uiState.songPlayback
        if (current == SongPlayback(song.id, kind)) {
            stopSong()
            return
        }
        val file = songFile(song, kind)
        if (file == null) {
            showMessage("這首歌沒有聲音檔，請重新錄一次")
            return
        }
        // 配樂版多了尾音；換回原音時超過長度就從頭播
        val from = if (current?.songId == song.id) {
            songPlayer.positionMs.takeIf { it < song.durationMs - 300 } ?: 0L
        } else {
            0L
        }
        songPlayer.play(file, from)
        songPositionMs = from
        uiState = uiState.copy(songPlayback = SongPlayback(song.id, kind))
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive) {
                delay(250)
                songPositionMs = songPlayer.positionMs
            }
        }
    }

    fun stopSong() {
        if (uiState.songPlayback == null) return
        progressJob?.cancel()
        uiState = uiState.copy(songPlayback = null)
        songPlayer.stop()
    }

    private fun onSongStopped(failed: Boolean) {
        stopSong()
        if (failed) showMessage("這首歌播不出來")
    }

    /** 取得要分享的檔案；分享前先停止播放。 */
    fun fileToShare(song: Song, kind: Preview): File? {
        stopSong()
        return songFile(song, kind).also {
            if (it == null) showMessage("這首歌沒有聲音檔，請重新錄一次")
        }
    }

    // ---------- 訊息 ----------

    fun showMessage(message: String) {
        uiState = uiState.copy(message = message)
        say(message)
    }

    fun messageShown() {
        uiState = uiState.copy(message = null)
    }

    override fun onCleared() {
        monitor.stop()
        recorder.stop()
        songPlayer.release()
        player.stop()
        feedback.release()
    }

    private companion object {
        const val TAG = "AppViewModel"

        /** 16-bit 振幅低於這個值視為沒收到聲音 */
        const val SILENCE = 200
    }
}
