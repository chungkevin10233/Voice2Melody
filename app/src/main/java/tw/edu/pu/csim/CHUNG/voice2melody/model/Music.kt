package tw.edu.pu.csim.CHUNG.voice2melody.model

/** 十二個音名（pitch class 0 = C）。 */
val NOTE_NAMES = listOf("C", "C#", "D", "E♭", "E", "F", "F#", "G", "A♭", "A", "B♭", "B")

/** 三和弦。 */
data class Chord(val rootPc: Int, val minor: Boolean = false) {
    val name: String get() = NOTE_NAMES[rootPc] + if (minor) "m" else ""

    /** 組成音的 pitch class：根音、三度、五度。 */
    val tones: List<Int>
        get() = listOf(rootPc, (rootPc + if (minor) 3 else 4) % 12, (rootPc + 7) % 12)
}

/** 偵測失敗時的防呆和弦進行：C–G–F–C。 */
val DEFAULT_PROGRESSION = listOf(Chord(0), Chord(0), Chord(7), Chord(7), Chord(5), Chord(5), Chord(0), Chord(0))

/**
 * 歌曲分析結果。所有預設值就是偵測不到旋律時的防呆值（C 大調、96 BPM、C–G–F–C）。
 */
data class SongAnalysis(
    val tonicPc: Int = 0,
    val isMinor: Boolean = false,
    val bpm: Int = 96,
    /** 每 2 拍一個和弦；長度不夠時從頭循環。 */
    val progression: List<Chord> = DEFAULT_PROGRESSION,
    /** 第一拍（第一個唱出的音）在錄音中的秒數 */
    val firstBeatSec: Double = 0.0,
    /** 最後一個音結束的秒數；0 表示伴奏一路演奏到錄音結束 */
    val endSec: Double = 0.0,
    /** 歌者整體偏高／偏低多少個半音（-0.5..0.5），伴奏跟著調 */
    val tuningSemitones: Double = 0.0,
    /** 偵測到的音符數；0 表示使用防呆值 */
    val noteCount: Int = 0,
    /** 第一拍之前有空檔時要不要彈前奏 */
    val intro: Boolean = true,
    /** 和弦不是從錄音偵測來的時候，畫面上顯示的說明 */
    val source: String? = null,
) {
    val detected: Boolean get() = noteCount > 0

    val keyName: String get() = "${NOTE_NAMES[tonicPc]} ${if (isMinor) "小調" else "大調"}"

    /** 畫面上顯示的和弦進行：合併連續相同的和弦，最多取前 8 個。 */
    val chords: String
        get() {
            val merged = mutableListOf<Chord>()
            progression.forEach { if (merged.lastOrNull() != it) merged += it }
            return merged.take(8).joinToString("–") { it.name }
        }
}
