package tw.edu.pu.csim.CHUNG.voice2melody.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/** 用 SharedPreferences 保存設定；enum 存名稱，讀不到或不認得就用預設值。 */
class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            textScale = prefs.enum("textScale", d.textScale),
            font = prefs.enum("font", d.font),
            boldText = prefs.getBoolean("boldText", d.boldText),
            theme = prefs.enum("theme", d.theme),
            buttonSize = prefs.enum("buttonSize", d.buttonSize),
            showPictures = prefs.getBoolean("showPictures", d.showPictures),
            background = prefs.enum("background", d.background),
            reduceMotion = prefs.getBoolean("reduceMotion", d.reduceMotion),
            showHints = prefs.getBoolean("showHints", d.showHints),
            simpleMode = prefs.getBoolean("simpleMode", d.simpleMode),
            vibration = prefs.enum("vibration", d.vibration),
            soundCue = prefs.getBoolean("soundCue", d.soundCue),
            voicePrompt = prefs.getBoolean("voicePrompt", d.voicePrompt),
            speechRate = prefs.enum("speechRate", d.speechRate),
            speakOnPress = prefs.getBoolean("speakOnPress", d.speakOnPress),
            volumeKeys = prefs.enum("volumeKeys", d.volumeKeys),
            tapGuard = prefs.enum("tapGuard", d.tapGuard),
            stopMode = prefs.enum("stopMode", d.stopMode),
            countdown = prefs.enum("countdown", d.countdown),
            maxLength = prefs.enum("maxLength", d.maxLength),
            confirmRerecord = prefs.getBoolean("confirmRerecord", d.confirmRerecord),
            buttonPosition = prefs.enum("buttonPosition", d.buttonPosition),
            messageTime = prefs.enum("messageTime", d.messageTime),
            screenOn = prefs.enum("screenOn", d.screenOn),
            screenDirection = prefs.enum("screenDirection", d.screenDirection),
            defaultStyle = prefs.enum("defaultStyle", d.defaultStyle),
            defaultVocalVolume = prefs.getFloat("defaultVocalVolume", d.defaultVocalVolume),
            defaultBackingVolume = prefs.getFloat("defaultBackingVolume", d.defaultBackingVolume),
            singMode = prefs.enum("singMode", d.singMode),
            nurserySong = prefs.enum("nurserySong", d.nurserySong),
            nurserySpeed = prefs.enum("nurserySpeed", d.nurserySpeed),
            liveSpeed = prefs.enum("liveSpeed", d.liveSpeed),
        )
    }

    fun save(s: AppSettings) = prefs.edit {
        putString("textScale", s.textScale.name)
        putString("font", s.font.name)
        putBoolean("boldText", s.boldText)
        putString("theme", s.theme.name)
        putString("buttonSize", s.buttonSize.name)
        putBoolean("showPictures", s.showPictures)
        putString("background", s.background.name)
        putBoolean("reduceMotion", s.reduceMotion)
        putBoolean("showHints", s.showHints)
        putBoolean("simpleMode", s.simpleMode)
        putString("vibration", s.vibration.name)
        putBoolean("soundCue", s.soundCue)
        putBoolean("voicePrompt", s.voicePrompt)
        putString("speechRate", s.speechRate.name)
        putBoolean("speakOnPress", s.speakOnPress)
        putString("volumeKeys", s.volumeKeys.name)
        putString("tapGuard", s.tapGuard.name)
        putString("stopMode", s.stopMode.name)
        putString("countdown", s.countdown.name)
        putString("maxLength", s.maxLength.name)
        putBoolean("confirmRerecord", s.confirmRerecord)
        putString("buttonPosition", s.buttonPosition.name)
        putString("messageTime", s.messageTime.name)
        putString("screenOn", s.screenOn.name)
        putString("screenDirection", s.screenDirection.name)
        putString("defaultStyle", s.defaultStyle.name)
        putFloat("defaultVocalVolume", s.defaultVocalVolume)
        putFloat("defaultBackingVolume", s.defaultBackingVolume)
        putString("singMode", s.singMode.name)
        putString("nurserySong", s.nurserySong.name)
        putString("nurserySpeed", s.nurserySpeed.name)
        putString("liveSpeed", s.liveSpeed.name)
    }

    private inline fun <reified T : Enum<T>> SharedPreferences.enum(key: String, default: T): T {
        val name = getString(key, null)
        return enumValues<T>().find { it.name == name } ?: default
    }
}
