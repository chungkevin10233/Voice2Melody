package tw.edu.pu.csim.CHUNG.voice2melody.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import tw.edu.pu.csim.CHUNG.voice2melody.model.Chord
import tw.edu.pu.csim.CHUNG.voice2melody.model.SongAnalysis

/** 旋律中的一個音。 */
data class Note(val midi: Int, val startSec: Double, val endSec: Double) {
    val duration: Double get() = endSec - startSec
    val pitchClass: Int get() = midi.mod(12)
}

/**
 * 清唱 → 音符 → 調性、速度、和弦。純 Kotlin，可以在電腦上做單元測試。
 */
object MelodyAnalyzer {

    private const val DEFAULT_BPM = 96
    private const val HOP = 512

    fun analyze(pcm: ShortArray, sampleRate: Int): SongAnalysis {
        val (notes, tuning) = extractNotes(pcm, sampleRate)
        return fromNotes(notes, tuning)
    }

    /** 由音符推算調性、速度與和弦。 */
    fun fromNotes(notes: List<Note>, tuning: Double): SongAnalysis {
        // 防呆：唱得太短或太小聲時，使用 C 大調、96 BPM、C–G–F–C
        if (notes.size < 3 || notes.sumOf { it.duration } < 1.0) return SongAnalysis()

        val (tonic, minor) = detectKey(notes)
        val bpm = detectTempo(notes)
        val firstBeat = notes.first().startSec
        val end = notes.last().endSec
        return SongAnalysis(
            tonicPc = tonic,
            isMinor = minor,
            bpm = bpm,
            progression = chooseChords(notes, tonic, minor, bpm, firstBeat),
            firstBeatSec = firstBeat,
            endSec = end,
            tuningSemitones = tuning,
            noteCount = notes.size,
        )
    }

    // ---------- 1. 音高 → 音符 ----------

    /** 回傳音符清單與歌者的整體音準偏移（半音）。 */
    fun extractNotes(pcm: ShortArray, sampleRate: Int): Pair<List<Note>, Double> {
        val segments = extractSegments(pcm, sampleRate)
        val tuning = estimateTuning(segments)
        return segments.map { Note((it.pitch - tuning).roundToInt(), it.startSec, it.endSec) } to tuning
    }

    /** 切出音，但保留原始音高。 */
    internal fun extractSegments(pcm: ShortArray, sampleRate: Int): List<Segment> {
        // 降到一半取樣率：人聲範圍足夠，運算量減少約四分之三
        val rate = sampleRate / 2
        val samples = FloatArray(pcm.size / 2) { (pcm[it * 2] + pcm[it * 2 + 1]) / 65536f }
        val yin = YinPitchDetector(rate)
        val frames = (samples.size - yin.frameLength) / HOP
        if (frames <= 0) return emptyList()

        val level = FloatArray(frames) { rms(samples, it * HOP, 1024) }
        // 門檻隨錄音音量調整，安靜的手機錄音也能偵測
        val loud = level.sortedArray()[(frames * 0.95).toInt().coerceAtMost(frames - 1)]
        val gate = max(0.004f, loud * 0.12f)

        val raw = DoubleArray(frames) { i ->
            if (level[i] < gate) {
                Double.NaN
            } else {
                yin.detect(samples, i * HOP)
                    ?.let { 69 + 12 * ln(it / 440.0) / ln(2.0) } ?: Double.NaN
            }
        }
        val smooth = median(raw, 2)

        return segment(smooth, level, HOP.toDouble() / rate)
    }

    /** 切出來、還沒對齊到半音的音；pitch 是 MIDI 音高（含小數）。 */
    internal class Segment(val pitch: Double, val startSec: Double, val endSec: Double)

    /**
     * 整首偏高或偏低多少（-0.5..0.5 半音）。
     * 只看切好的穩定音符並按長度加權；滑音和抖音若混進來，偏移會估錯半音的一大段，
     * 大三度和小三度就會在取整時混在一起，造成大小調判錯。
     */
    internal fun estimateTuning(segments: List<Segment>): Double {
        var sinSum = 0.0
        var cosSum = 0.0
        segments.forEach {
            val angle = 2 * PI * (it.pitch - it.pitch.roundToInt())
            val weight = it.endSec - it.startSec
            sinSum += weight * sin(angle)
            cosSum += weight * cos(angle)
        }
        return if (sinSum == 0.0 && cosSum == 0.0) 0.0 else atan2(sinSum, cosSum) / (2 * PI)
    }

    /** 把逐格音高切成音符：換音高、停頓、或同音重新發聲（音量先掉再升）都算新的音。 */
    private fun segment(pitch: DoubleArray, level: FloatArray, secPerFrame: Double): List<Segment> {
        val notes = mutableListOf<Segment>()
        val current = mutableListOf<Double>()
        var start = 0
        var gap = 0
        var drift = 0
        var peak = 0f
        var dipped = false

        fun close(endFrame: Int) {
            // 太短的片段（滑音、雜訊）丟掉
            if (current.size >= 4) {
                val sorted = current.sorted()
                notes += Segment(sorted[sorted.size / 2], start * secPerFrame, endFrame * secPerFrame)
            }
            current.clear()
            drift = 0
            peak = 0f
            dipped = false
        }

        for (i in pitch.indices) {
            val value = pitch[i]
            if (value.isNaN()) {
                if (++gap >= 2 && current.isNotEmpty()) close(i - gap + 1)
                continue
            }
            gap = 0
            if (current.isNotEmpty()) {
                val center = current.sorted()[current.size / 2]
                drift = if (abs(value - center) > 0.7) drift + 1 else 0
                if (level[i] < peak * 0.45f) dipped = true
                val rearticulated = dipped && i > 0 && level[i] > level[i - 1] && level[i] > peak * 0.65f
                if (drift >= 2 || rearticulated) close(i - if (drift >= 2) 1 else 0)
            }
            if (current.isEmpty()) start = i
            // 換音的過渡格不要算進中位數
            if (drift == 0) current += value
            peak = max(peak, level[i])
        }
        close(pitch.size)
        return notes
    }

    private fun rms(samples: FloatArray, offset: Int, length: Int): Float {
        var sum = 0f
        val end = min(samples.size, offset + length)
        for (i in offset until end) sum += samples[i] * samples[i]
        return sqrt(sum / max(1, end - offset))
    }

    /** 中位數濾波，去掉偶發的跳八度。 */
    private fun median(values: DoubleArray, radius: Int) = DoubleArray(values.size) { i ->
        if (values[i].isNaN()) {
            Double.NaN
        } else {
            val window = (i - radius..i + radius)
                .mapNotNull { values.getOrNull(it) }
                .filterNot { it.isNaN() }
                .sorted()
            window[window.size / 2]
        }
    }

    // ---------- 2. 調性（Krumhansl–Schmuckler） ----------

    private val MAJOR_PROFILE =
        doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    private val MINOR_PROFILE =
        doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)

    internal fun detectKey(notes: List<Note>, finished: Boolean = true): Pair<Int, Boolean> {
        val histogram = DoubleArray(12)
        notes.forEach { histogram[it.pitchClass] += it.duration }

        var best = 0 to false
        var bestScore = -Double.MAX_VALUE
        for (tonic in 0 until 12) {
            for (minor in listOf(false, true)) {
                val profile = if (minor) MINOR_PROFILE else MAJOR_PROFILE
                var score = correlation(histogram, DoubleArray(12) { profile[(it - tonic).mod(12)] })
                // 兒歌和流行歌多半結束在主音
                if (finished && notes.last().pitchClass == tonic) score += 0.12
                if (notes.first().pitchClass == tonic) score += 0.05
                if (score > bestScore) {
                    bestScore = score
                    best = tonic to minor
                }
            }
        }
        return best
    }

    private fun correlation(a: DoubleArray, b: DoubleArray): Double {
        val meanA = a.average()
        val meanB = b.average()
        var top = 0.0
        var sumA = 0.0
        var sumB = 0.0
        for (i in a.indices) {
            top += (a[i] - meanA) * (b[i] - meanB)
            sumA += (a[i] - meanA) * (a[i] - meanA)
            sumB += (b[i] - meanB) * (b[i] - meanB)
        }
        return if (sumA == 0.0 || sumB == 0.0) 0.0 else top / sqrt(sumA * sumB)
    }

    // ---------- 3. 速度 ----------

    /** 音符起點的間隔通常是半拍、一拍、兩拍……找最能解釋這些間隔的一拍長度。 */
    private fun detectTempo(notes: List<Note>): Int {
        if (notes.size < 5) return DEFAULT_BPM
        val intervals = notes.zipWithNext { a, b -> b.startSec - a.startSec } +
            notes.windowed(3) { it[2].startSec - it[0].startSec }
        val ratios = listOf(0.5 to 0.6, 1.0 to 1.0, 1.5 to 0.4, 2.0 to 0.8, 3.0 to 0.3, 4.0 to 0.5)

        var bestBpm = DEFAULT_BPM
        var bestScore = 0.0
        for (bpm in 60..160) {
            val beat = 60.0 / bpm
            val fit = intervals.sumOf { interval ->
                ratios.maxOf { (ratio, weight) ->
                    val error = (interval / beat - ratio) / (0.1 * ratio)
                    weight * exp(-error * error)
                }
            }
            // 偏好 100 BPM 附近，避免估成兩倍或一半
            val octave = ln(bpm / 100.0) / ln(2.0)
            val score = fit * exp(-0.5 * (octave / 0.6) * (octave / 0.6))
            if (score > bestScore) {
                bestScore = score
                bestBpm = bpm
            }
        }
        return bestBpm
    }

    // ---------- 4. 和弦 ----------

    /** 調內可用的和弦與「常用程度」加分。 */
    internal fun candidates(tonic: Int, minor: Boolean): List<Pair<Chord, Double>> {
        fun chord(step: Int, isMinor: Boolean) = Chord((tonic + step) % 12, isMinor)
        return if (minor) {
            listOf(
                chord(0, true) to 0.25, chord(5, true) to 0.15, chord(7, false) to 0.16,
                chord(8, false) to 0.10, chord(3, false) to 0.08, chord(10, false) to 0.08,
                chord(7, true) to 0.05,
            )
        } else {
            listOf(
                chord(0, false) to 0.25, chord(7, false) to 0.18, chord(5, false) to 0.15,
                chord(9, true) to 0.10, chord(2, true) to 0.05, chord(4, true) to 0.0,
            )
        }
    }

    /** 和弦接起來順不順。 */
    internal fun transition(tonic: Int, from: Chord, to: Chord): Double {
        val a = (from.rootPc - tonic).mod(12)
        val b = (to.rootPc - tonic).mod(12)
        return when {
            from == to -> 0.12
            a == 7 && b == 0 -> 0.15
            a == 2 && b == 7 -> 0.10
            a == 5 && b == 7 -> 0.08
            a == 7 && b == 5 -> -0.08
            else -> 0.0
        }
    }

    /** 每 2 拍選一個和弦，用 Viterbi 同時考慮「跟旋律合不合」和「接起來順不順」。 */
    private fun chooseChords(
        notes: List<Note>,
        tonic: Int,
        minor: Boolean,
        bpm: Int,
        firstBeat: Double,
    ): List<Chord> {
        val slot = 2 * 60.0 / bpm
        val count = max(1, ceil((notes.last().endSec - firstBeat) / slot - 0.25).toInt())
        val options = candidates(tonic, minor)

        fun emission(index: Int, option: Int): Double {
            val from = firstBeat + index * slot
            val weights = DoubleArray(12)
            notes.forEach { note ->
                val overlap = min(note.endSec, from + slot) - max(note.startSec, from)
                if (overlap > 0) {
                    // 落在重拍上的音比較重要
                    val onBeat = abs(note.startSec - from) < slot * 0.2
                    weights[note.pitchClass] += overlap * if (onBeat) 1.5 else 1.0
                }
            }
            val (chord, prior) = options[option]
            val total = weights.sum()
            var score = prior
            if (total > 0) {
                val inside = chord.tones.sumOf { weights[it] }
                score += (inside - 0.5 * (total - inside)) / total
            }
            // 開頭和結尾回到主和弦
            if (option == 0 && index == 0) score += 0.3
            if (option == 0 && index == count - 1) score += 0.5
            return score
        }

        var scores = DoubleArray(options.size) { emission(0, it) }
        val back = Array(count) { IntArray(options.size) }
        for (i in 1 until count) {
            val next = DoubleArray(options.size)
            for (j in options.indices) {
                var bestPrevious = 0
                var bestValue = -Double.MAX_VALUE
                for (k in options.indices) {
                    val value = scores[k] + transition(tonic, options[k].first, options[j].first)
                    if (value > bestValue) {
                        bestValue = value
                        bestPrevious = k
                    }
                }
                back[i][j] = bestPrevious
                next[j] = bestValue + emission(i, j)
            }
            scores = next
        }

        var state = scores.indices.maxBy { scores[it] }
        val path = IntArray(count)
        for (i in count - 1 downTo 0) {
            path[i] = state
            state = back[i][state]
        }
        return path.map { options[it].first }
    }
}
