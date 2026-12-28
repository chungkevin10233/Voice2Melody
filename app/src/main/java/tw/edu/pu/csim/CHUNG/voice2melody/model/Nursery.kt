package tw.edu.pu.csim.CHUNG.voice2melody.model

import kotlin.math.roundToInt
import tw.edu.pu.csim.CHUNG.voice2melody.settings.Labeled
import tw.edu.pu.csim.CHUNG.voice2melody.settings.LiveSpeed

/** 旋律中的一個音：[midi] 為 null 表示休止。 */
data class MelodyNote(val midi: Int?, val beats: Double)

/**
 * 固定伴奏的兒歌，都是沒有版權問題的傳統旋律。一律 C 大調、4/4 拍。
 *
 * 旋律寫法：音名代表中央 C 起的八度，後面加逗號低八度，冒號後是拍數（沒寫是 1 拍）。
 * 和弦寫法：每個字母代表一小節（4 拍）。
 */
enum class NurserySong(
    override val label: String,
    val bpm: Int,
    private val score: String,
    private val bars: String,
) : Labeled {
    STAR(
        "小星星",
        96,
        "C C G G A A G:2 F F E E D D C:2 G G F F E E D:2 G G F F E E D:2 C C G G A A G:2 F F E E D D C:2",
        "C FC  FC GC  CF CG  CF CG  C FC  FC GC",
    ),
    TIGERS(
        "兩隻老虎",
        100,
        "C D E C C D E C E F G:2 E F G:2 " +
            "G:0.5 A:0.5 G:0.5 F:0.5 E C G:0.5 A:0.5 G:0.5 F:0.5 E C C G, C:2 C G, C:2",
        "C C C C C C C C",
    ),
    BEE(
        "小蜜蜂",
        108,
        "G E E:2 F D D:2 C D E F G G G:2 G E E:2 F D D:2 C E G G C:4 " +
            "D D D D D E F:2 E E E E E F G:2 G E E:2 F D D:2 C E G G C:4",
        "C G C C C G C C G G C C C G C C",
    ),
    LAMB(
        "瑪莉的小羊",
        100,
        "E D C D E E E:2 D D D:2 E G G:2 E D C D E E E E D D E D C:4",
        "C C G C C C G C",
    ),
    BRIDGE(
        "倫敦鐵橋",
        100,
        "G:1.5 A:0.5 G F E F G:2 D E F:2 E F G:2 G:1.5 A:0.5 G F E F G:2 D:2 G:2 E C:3",
        "C C G C C C G C",
    ),
    ;

    val melody: List<MelodyNote> by lazy {
        score.split(" ").map { token ->
            val name = token.substringBefore(':')
            val octave = if (name.endsWith(',')) -12 else 0
            val midi = 60 + STEPS.getValue(name.first()) + octave
            MelodyNote(midi, token.substringAfter(':', "1").toDouble())
        }
    }

    /** 每 2 拍一個和弦。兩個字母黏在一起（例如 FC）代表一小節裡各佔 2 拍。 */
    val progression: List<Chord> by lazy {
        bars.split(" ").filter { it.isNotEmpty() }.flatMapIndexed { _, bar ->
            val chords = bar.map { Chord(STEPS.getValue(it)) }
            if (chords.size == 1) listOf(chords[0], chords[0]) else chords
        }
    }

    val beats: Double get() = melody.sumOf { it.beats }

    /** 依節奏快慢調整後的速度 */
    fun bpmAt(speed: LiveSpeed): Int = (bpm * speed.bpm / LiveSpeed.NORMAL.bpm.toDouble()).roundToInt()

    /** 前奏 4 拍後開始唱 */
    fun introSec(tempo: Int): Double = INTRO_BEATS * (60.0 / tempo)

    /** 整首（含前奏）的秒數 */
    fun lengthSec(tempo: Int): Double = introSec(tempo) + beats * (60.0 / tempo)

    /** 兒歌的調性、速度、和弦都是已知的，不需要從歌聲偵測。 */
    fun analysis(tempo: Int) = SongAnalysis(
        bpm = tempo,
        progression = progression,
        firstBeatSec = introSec(tempo),
        endSec = lengthSec(tempo),
        noteCount = melody.size,
        source = "兒歌《$label》的固定伴奏",
    )

    companion object {
        const val INTRO_BEATS = 4

        /** 一句是 2 小節 */
        const val PHRASE_BEATS = 8

        private val STEPS = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)
    }
}
