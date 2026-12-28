package tw.edu.pu.csim.CHUNG.voice2melody.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import tw.edu.pu.csim.CHUNG.voice2melody.model.AccompanimentStyle
import tw.edu.pu.csim.CHUNG.voice2melody.model.Chord
import tw.edu.pu.csim.CHUNG.voice2melody.model.NurserySong
import tw.edu.pu.csim.CHUNG.voice2melody.model.SongAnalysis

/**
 * 純 Kotlin 合成器：依分析出的速度與和弦，一拍一拍排出伴奏。不需要任何音檔素材。
 */
class LocalSynthAccompanimentProvider : AccompanimentProvider {

    override suspend fun generate(
        analysis: SongAnalysis,
        style: AccompanimentStyle,
        vocalLength: Int,
        sampleRate: Int,
    ): ShortArray = SynthRenderer(analysis, style, vocalLength, sampleRate).run()

    internal class SynthRenderer(
        private val analysis: SongAnalysis,
        private val style: AccompanimentStyle,
        vocalLength: Int,
        private val sampleRate: Int,
    ) {
        private val beat = 60.0 / analysis.bpm
        private val vocalSec = vocalLength.toDouble() / sampleRate
        val out = FloatArray(vocalLength + (TAIL_SEC * sampleRate).toInt())
        private val cache = HashMap<String, FloatArray>()
        private val random = Random(7)

        fun run(): ShortArray {
            val end = if (analysis.endSec > 0) analysis.endSec else vocalSec
            // 歌聲前面有空檔就先彈一小節前奏（4 拍），不夠就彈能放下的拍數
            val intro = if (analysis.intro) min(4, floor(analysis.firstBeatSec / beat + 1e-6).toInt()) else 0
            val beats = max(1, ceil((end - analysis.firstBeatSec) / beat - 0.25).toInt())

            for (index in -intro until beats) {
                val time = analysis.firstBeatSec + index * beat
                val chord = chordAt(max(0, index))
                beatAt(time, index, chord)
            }
            ending(analysis.firstBeatSec + beats * beat, chordAt(beats - 1))
            return toPcm()
        }

        /** 在 [time] 秒放入一拍 */
        fun beatAt(time: Double, index: Int, chord: Chord) {
            when (style) {
                AccompanimentStyle.PIANO -> piano(time, index, chord)
                AccompanimentStyle.GUITAR -> guitar(time, index, chord)
                AccompanimentStyle.CHEERFUL -> cheerful(time, index, chord)
            }
        }

        private fun chordAt(beatIndex: Int): Chord =
            analysis.progression[(beatIndex / 2) % analysis.progression.size]

        /** 低音（C2–B2 附近） */
        private fun bass(chord: Chord) = 36 + chord.rootPc

        /** 中音域的三和弦 */
        private fun voicing(chord: Chord): List<Int> =
            chord.tones.map { pc -> 52 + (pc - 52).mod(12) }.sorted()

        // ---------- 三種伴奏型態 ----------

        /** 鋼琴：左手每 2 拍一個低音，右手分解和弦（八分音符）。 */
        private fun piano(time: Double, index: Int, chord: Chord) {
            if (index.mod(2) == 0) add(time, key(bass(chord) + 12, beat * 2), 0.55f)
            val notes = voicing(chord)
            val pattern = listOf(notes[0], notes[2], notes[1] + 12, notes[2])
            val step = index.mod(2) * 2
            add(time, key(pattern[step], beat), 0.34f)
            add(time + beat / 2, key(pattern[step + 1], beat), 0.28f)
        }

        /** 吉他：下、下上的刷弦，每條弦錯開一點點。 */
        private fun guitar(time: Double, index: Int, chord: Chord) {
            val strings = listOf(bass(chord) + 12) + voicing(chord) + (voicing(chord)[0] + 12)
            fun strum(at: Double, up: Boolean, gain: Float) {
                val order = if (up) strings.drop(2).reversed() else strings
                order.forEachIndexed { i, midi -> add(at + i * 0.014, pluck(midi), gain) }
            }
            strum(time, up = false, gain = if (index.mod(4) == 0) 0.30f else 0.22f)
            if (index.mod(2) == 1) strum(time + beat / 2, up = true, gain = 0.14f)
        }

        /** 輕快：跳躍的低音、反拍木琴和弦，加上大鼓、拍手、沙鈴。 */
        private fun cheerful(time: Double, index: Int, chord: Chord) {
            val low = bass(chord) + if (index.mod(2) == 1) 7 else 0
            add(time, key(low + 12, beat * 0.6), 0.5f)
            voicing(chord).forEach { add(time + beat / 2, mallet(it + 12), 0.2f) }
            if (index.mod(2) == 0) add(time, kick(), 0.6f) else add(time, clap(), 0.3f)
            add(time, shaker(), 0.10f)
            add(time + beat / 2, shaker(), 0.16f)
        }

        /** 結尾：最後的和弦輕輕放長。 */
        private fun ending(time: Double, chord: Chord) {
            val notes = listOf(bass(chord) + 12) + voicing(chord)
            notes.forEachIndexed { i, midi ->
                val at = time + i * 0.03
                if (style == AccompanimentStyle.GUITAR) add(at, pluck(midi), 0.3f)
                else add(at, key(midi, 1.8), 0.3f)
            }
        }

        // ---------- 音色 ----------

        /** 跟著歌者的音準偏移調整頻率 */
        private fun frequency(midi: Int) =
            440.0 * 2.0.pow((midi - 69 + analysis.tuningSemitones) / 12.0)

        private fun samples(seconds: Double) = (seconds * sampleRate).toInt()

        /** 類鋼琴：數個泛音疊加，越高的泛音衰減越快。 */
        private fun key(midi: Int, seconds: Double): FloatArray =
            cache.getOrPut("key$midi/${samples(seconds)}") {
                val length = samples(seconds + 0.25)
                val buffer = FloatArray(length)
                val base = frequency(midi)
                PARTIALS.forEachIndexed { n, amplitude ->
                    val step = 2 * PI * base * (n + 1) / sampleRate
                    val decay = exp(-(2.2 + n * 1.4) / sampleRate)
                    var envelope = amplitude.toDouble()
                    for (i in 0 until length) {
                        buffer[i] += (envelope * sin(step * i)).toFloat()
                        envelope *= decay
                    }
                }
                fade(buffer, attack = 0.006, release = 0.2)
            }

        /** Karplus–Strong 撥弦：一段雜訊在延遲線裡不斷平均，聽起來就像弦。 */
        private fun pluck(midi: Int): FloatArray =
            cache.getOrPut("pluck$midi") {
                val exact = sampleRate / frequency(midi)
                val period = exact.toInt()
                // 平均濾波本身延遲半個取樣；用全通濾波補上小數部分，音才準
                val fraction = (exact - period - 0.5).let { if (it < 0.1) it + 1 else it }
                val size = if (exact - period - 0.5 < 0.1) period - 1 else period
                val tune = ((1 - fraction) / (1 + fraction)).toFloat()

                val line = FloatArray(size) { random.nextFloat() * 2 - 1 }
                val buffer = FloatArray(samples(1.2))
                var position = 0
                var previous = 0f
                var allpassIn = 0f
                var allpassOut = 0f
                for (i in buffer.indices) {
                    val current = line[position]
                    buffer[i] = current
                    val average = 0.497f * (current + previous)
                    previous = current
                    val tuned = tune * (average - allpassOut) + allpassIn
                    allpassIn = average
                    allpassOut = tuned
                    line[position] = tuned
                    position = (position + 1) % size
                }
                fade(buffer, attack = 0.002, release = 0.15)
            }

        /** 木琴：基音加一個高泛音，很快消失。 */
        private fun mallet(midi: Int): FloatArray =
            cache.getOrPut("mallet$midi") {
                val step = 2 * PI * frequency(midi) / sampleRate
                val buffer = FloatArray(samples(0.45)) { i ->
                    val t = i.toDouble() / sampleRate
                    (sin(step * i) * exp(-9 * t) + 0.3 * sin(step * 4 * i) * exp(-30 * t)).toFloat()
                }
                fade(buffer, attack = 0.003, release = 0.05)
            }

        private fun kick(): FloatArray = cache.getOrPut("kick") {
            var phase = 0.0
            val buffer = FloatArray(samples(0.25)) { i ->
                val t = i.toDouble() / sampleRate
                phase += 2 * PI * (50 + 70 * exp(-30 * t)) / sampleRate
                (sin(phase) * exp(-14 * t)).toFloat()
            }
            fade(buffer, attack = 0.002, release = 0.03)
        }

        private fun clap(): FloatArray = noise("clap", 0.18, 26.0)

        private fun shaker(): FloatArray = noise("shaker", 0.08, 55.0)

        private fun noise(name: String, seconds: Double, speed: Double): FloatArray =
            cache.getOrPut(name) {
                var last = 0f
                val buffer = FloatArray(samples(seconds)) { i ->
                    val value = random.nextFloat() * 2 - 1
                    // 相鄰相減 = 簡單的高通濾波
                    val high = (value - last) * 0.5f
                    last = value
                    (high * exp(-speed * i / sampleRate)).toFloat()
                }
                fade(buffer, attack = 0.001, release = 0.01)
            }

        /** 開頭淡入、結尾淡出，避免爆音。 */
        private fun fade(buffer: FloatArray, attack: Double, release: Double): FloatArray {
            val up = min(buffer.size, samples(attack))
            val down = min(buffer.size, samples(release))
            for (i in 0 until up) buffer[i] *= i.toFloat() / up
            for (i in 0 until down) buffer[buffer.size - 1 - i] *= i.toFloat() / down
            return buffer
        }

        private fun add(time: Double, sound: FloatArray, gain: Float) {
            val start = (time * sampleRate).roundToInt()
            val from = max(0, -start)
            val to = min(sound.size, out.size - start)
            for (i in from until to) out[start + i] += sound[i] * gain
        }

        /** 整體音量調到固定峰值，三種風格聽起來差不多大聲。 */
        private fun toPcm(): ShortArray {
            var peak = 0f
            for (value in out) peak = max(peak, abs(value))
            val scale = if (peak > 0f) PEAK * Short.MAX_VALUE / peak else 0f
            return ShortArray(out.size) { (out[it] * scale).toInt().toShort() }
        }
    }

    private companion object {
        const val TAIL_SEC = 1.8
        const val PEAK = 0.6f
        val PARTIALS = floatArrayOf(1f, 0.45f, 0.25f, 0.12f, 0.06f)
    }
}

/** 即時伴奏用：一次合成 2 拍，尾音接到下一段。音量固定，不會因為和弦不同忽大忽小。 */
internal class LiveSynth(style: AccompanimentStyle, bpm: Int, tuning: Double, sampleRate: Int) {
    private val beat = 60.0 / bpm
    private val slotSamples = (2 * beat * sampleRate).roundToInt()
    private val renderer = LocalSynthAccompanimentProvider.SynthRenderer(
        SongAnalysis(bpm = bpm, tuningSemitones = tuning),
        style,
        slotSamples + 2 * sampleRate,
        sampleRate,
    )
    private val scale: Float

    init {
        // 用兩拍 C 和弦量出這個風格的音量
        renderer.beatAt(0.0, 0, Chord(0))
        renderer.beatAt(beat, 1, Chord(0))
        val peak = renderer.out.maxOf { abs(it) }
        scale = if (peak > 0f) 0.5f / peak else 0f
        renderer.out.fill(0f)
    }

    fun slot(index: Int, chord: Chord): ShortArray {
        val out = renderer.out
        renderer.beatAt(0.0, index * 2, chord)
        renderer.beatAt(beat, index * 2 + 1, chord)
        val block = ShortArray(slotSamples) { (Mixer.softLimit(out[it] * scale) * Short.MAX_VALUE).toInt().toShort() }
        out.copyInto(out, 0, slotSamples, out.size)
        out.fill(0f, out.size - slotSamples, out.size)
        return block
    }
}

/** 兒歌的示範旋律：柔和的笛聲，只放給歌者聽，不會混進保存的歌。 */
fun addGuideMelody(into: ShortArray, song: NurserySong, tempo: Int, sampleRate: Int) {
    val beat = 60.0 / tempo
    var time = song.introSec(tempo)
    for (note in song.melody) {
        val length = (note.beats * beat * sampleRate).toInt()
        val midi = note.midi
        if (midi != null) {
            val step = 2 * PI * 440.0 * 2.0.pow((midi - 69) / 12.0) / sampleRate
            val from = (time * sampleRate).roundToInt()
            val edge = sampleRate / 40
            for (i in 0 until length) {
                val index = from + i
                if (index >= into.size) break
                val envelope = min(1.0, min(i, length - i).toDouble() / edge)
                val value = (sin(step * i) + 0.2 * sin(step * 2 * i)) * envelope * 0.16 * Short.MAX_VALUE
                into[index] = (into[index] + value).toInt().coerceIn(-32768, 32767).toShort()
            }
        }
        time += note.beats * beat
    }
}
