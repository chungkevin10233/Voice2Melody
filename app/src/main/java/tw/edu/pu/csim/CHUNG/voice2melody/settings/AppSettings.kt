package tw.edu.pu.csim.CHUNG.voice2melody.settings

import tw.edu.pu.csim.CHUNG.voice2melody.model.AccompanimentStyle
import tw.edu.pu.csim.CHUNG.voice2melody.model.NurserySong

/** 所有可調整的選項都有一個給畫面顯示的中文名稱。 */
interface Labeled {
    val label: String
}

// ---------- 看得清楚 ----------

enum class TextScale(override val label: String, val factor: Float) : Labeled {
    STANDARD("標準", 1.0f),
    LARGE("大", 1.2f),
    XLARGE("特大", 1.4f),
    HUGE("超大", 1.7f),
}

enum class FontChoice(override val label: String) : Labeled {
    ROUND("圓體"),
    SYSTEM("系統字"),
}

enum class ThemeChoice(override val label: String) : Labeled {
    SUNNY("陽光"),
    OCEAN("海洋"),
    FOREST("森林"),
    NIGHT("夜晚"),
    BLACK_YELLOW("黑底黃字"),
    WHITE_BLACK("白底黑字"),
}

enum class ButtonSize(override val label: String, val minHeightDp: Int) : Labeled {
    SMALL("小", 48),
    STANDARD("標準", 56),
    LARGE("大", 68),
    XLARGE("特大", 84),
}

enum class BackgroundChoice(override val label: String) : Labeled {
    GRASS("草原"),
    FOREST("森林"),
    FALL("秋天"),
    DESERT("沙漠"),
    CASTLE("城堡"),
    DOTS("圓點"),
    PLAIN("素色"),
}

// ---------- 聽得到、感覺得到 ----------

enum class Vibration(override val label: String, val millis: Long) : Labeled {
    OFF("關閉", 0),
    LIGHT("輕", 35),
    STRONG("強", 120),
}

enum class SpeechRate(override val label: String, val rate: Float) : Labeled {
    SLOW("慢", 0.7f),
    NORMAL("正常", 1.0f),
    FAST("快", 1.3f),
}

// ---------- 按得到 ----------

enum class VolumeKeyMode(override val label: String) : Labeled {
    TOGGLE("任一鍵開始／停止"),
    SPLIT("上開始、下停止"),
    OFF("不使用"),
}

enum class TapGuard(override val label: String, val millis: Long) : Labeled {
    SHORT("0.3 秒", 300),
    NORMAL("0.8 秒", 800),
    LONG("1.5 秒", 1500),
    VERY_LONG("3 秒", 3000),
}

enum class StopMode(override val label: String) : Labeled {
    TAP("按一下"),
    HOLD("長按"),
}

enum class Countdown(override val label: String, val seconds: Int) : Labeled {
    NONE("不倒數", 0),
    THREE("3 秒", 3),
    FIVE("5 秒", 5),
    TEN("10 秒", 10),
}

enum class MaxLength(override val label: String, val seconds: Int) : Labeled {
    ONE("1 分鐘", 60),
    THREE("3 分鐘", 180),
    FIVE("5 分鐘", 300),
}

enum class ButtonPosition(override val label: String) : Labeled {
    LEFT("靠左"),
    CENTER("置中"),
    RIGHT("靠右"),
}

enum class MessageTime(override val label: String) : Labeled {
    SHORT("短"),
    LONG("長"),
    UNTIL_TAPPED("按掉才消失"),
}

enum class ScreenOn(override val label: String) : Labeled {
    RECORDING("錄音時"),
    ALWAYS("一直亮著"),
}

enum class ScreenDirection(override val label: String) : Labeled {
    AUTO("自動"),
    PORTRAIT("直向"),
    LANDSCAPE("橫向"),
}

// ---------- 怎麼唱 ----------

enum class SingMode(override val label: String) : Labeled {
    FREE("清唱"),
    NURSERY("兒歌"),
    LIVE("即時伴奏"),
}

enum class LiveSpeed(override val label: String, val bpm: Int) : Labeled {
    SLOW("慢", 76),
    NORMAL("中", 96),
    FAST("快", 116),
}

/** 使用者設定。預設值就是「恢復預設值」的結果。 */
data class AppSettings(
    val textScale: TextScale = TextScale.STANDARD,
    val font: FontChoice = FontChoice.ROUND,
    val boldText: Boolean = false,
    val theme: ThemeChoice = ThemeChoice.SUNNY,
    val buttonSize: ButtonSize = ButtonSize.STANDARD,
    val showPictures: Boolean = true,
    val background: BackgroundChoice = BackgroundChoice.GRASS,
    val reduceMotion: Boolean = false,
    val showHints: Boolean = true,
    val simpleMode: Boolean = false,

    val vibration: Vibration = Vibration.LIGHT,
    val soundCue: Boolean = true,
    val voicePrompt: Boolean = false,
    val speechRate: SpeechRate = SpeechRate.NORMAL,
    val speakOnPress: Boolean = false,

    val volumeKeys: VolumeKeyMode = VolumeKeyMode.TOGGLE,
    val tapGuard: TapGuard = TapGuard.NORMAL,
    val stopMode: StopMode = StopMode.TAP,
    val countdown: Countdown = Countdown.NONE,
    val maxLength: MaxLength = MaxLength.FIVE,
    val confirmRerecord: Boolean = true,
    val buttonPosition: ButtonPosition = ButtonPosition.CENTER,
    val messageTime: MessageTime = MessageTime.LONG,
    val screenOn: ScreenOn = ScreenOn.RECORDING,
    val screenDirection: ScreenDirection = ScreenDirection.AUTO,

    val defaultStyle: AccompanimentStyle = AccompanimentStyle.PIANO,
    val defaultVocalVolume: Float = 0.8f,
    val defaultBackingVolume: Float = 0.5f,

    val singMode: SingMode = SingMode.FREE,
    val nurserySong: NurserySong = NurserySong.STAR,
    val nurserySpeed: LiveSpeed = LiveSpeed.NORMAL,
    val liveSpeed: LiveSpeed = LiveSpeed.NORMAL,
)

/** 給老師、教保員一鍵套用的組合；都是從預設值再改幾項。 */
enum class Preset(
    override val label: String,
    val description: String,
    val settings: AppSettings,
) : Labeled {
    VISION(
        "看得清楚",
        "特大字、粗體、黑底黃字、語音提示",
        AppSettings(
            textScale = TextScale.XLARGE,
            boldText = true,
            theme = ThemeChoice.BLACK_YELLOW,
            buttonSize = ButtonSize.LARGE,
            background = BackgroundChoice.PLAIN,
            voicePrompt = true,
            speakOnPress = true,
        ),
    ),
    MOTOR(
        "好按好操作",
        "特大按鈕、防誤觸、倒數、強震動",
        AppSettings(
            buttonSize = ButtonSize.XLARGE,
            tapGuard = TapGuard.LONG,
            countdown = Countdown.THREE,
            vibration = Vibration.STRONG,
            messageTime = MessageTime.UNTIL_TAPPED,
        ),
    ),
    SIMPLE(
        "簡單專心",
        "簡易畫面、大字、關閉動畫、語音提示",
        AppSettings(
            simpleMode = true,
            textScale = TextScale.LARGE,
            reduceMotion = true,
            background = BackgroundChoice.PLAIN,
            voicePrompt = true,
        ),
    ),
    DEFAULT("恢復預設", "全部回到原本的設定", AppSettings()),
}
