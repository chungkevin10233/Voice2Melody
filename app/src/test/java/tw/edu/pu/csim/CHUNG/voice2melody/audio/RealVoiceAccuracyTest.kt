package tw.edu.pu.csim.CHUNG.voice2melody.audio

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assume.assumeTrue
import org.junit.Test
import tw.edu.pu.csim.CHUNG.voice2melody.model.Chord
import tw.edu.pu.csim.CHUNG.voice2melody.model.SongAnalysis

/**
 * 用真人清唱評測辨識準確度。資料集 vocadito（CC BY 4.0）不放在專案裡：
 * https://zenodo.org/records/5578807
 *
 * 把環境變數 VOCADITO_DIR 指到解壓縮後的資料夾才會執行，否則自動跳過。
 * VOCADITO_SPLIT = odd / even / all（預設 all）。
 */
class RealVoiceAccuracyTest {

    private data class Reference(val start: Double, val end: Double, val midi: Double)

    private class Totals {
        var matched50 = 0
        var matched150 = 0
        var found = 0
        var expected = 0
        var voiced = 0
        var correct = 0
        var octave = 0
        var tracks = 0
        var matchA1 = 0
        var matchEither = 0
        var consensus = 0
        var consensusMatch = 0
        val swaps = mutableListOf<Int>()
        var tuningError = 0.0
        var sameTonic = 0
        var related = 0
        var sameTempo = 0
        var chordFit = 0.0
        var humanFit = 0.0
        var tonicFit = 0.0
    }

    private fun label(analysis: SongAnalysis) =
        analysis.keyName.substringBefore(" ") + if (analysis.isMinor) "m" else ""

    private fun parallel(a: String, b: String) = a != b && a.removeSuffix("m") == b.removeSuffix("m")

    @Test
    fun report() {
        val folder = System.getenv("VOCADITO_DIR")?.let(::File)
        assumeTrue(folder != null && folder.isDirectory)
        val split = System.getenv("VOCADITO_SPLIT") ?: "all"

        val totals = Totals()
        val lines = mutableListOf<String>()
        for (id in 1..40) {
            if (split == "odd" && id % 2 == 0) continue
            if (split == "even" && id % 2 == 1) continue
            lines += evaluate(folder!!, id, totals)
        }

        fun f(matched: Int) = 200.0 * matched / (totals.found + totals.expected)
        lines += "== $split: ${totals.tracks} 段"
        lines += "逐格音高正確（±50 音分）: %.1f%%，其中差八度: %.1f%%".format(
            100.0 * totals.correct / totals.voiced, 100.0 * totals.octave / totals.voiced,
        )
        lines += "音符: 偵測 ${totals.found} / 人工標記 ${totals.expected}"
        lines += "音符 F 值（起點 ±50ms）: %.1f，（±150ms）: %.1f".format(f(totals.matched50), f(totals.matched150))
        lines += "主音與人工音符推算一致: ${totals.sameTonic}/${totals.tracks}，含關係調/五度: ${totals.related}/${totals.tracks}"
        lines += "調性對照: 標記者1 ${totals.matchA1}/${totals.tracks}，任一標記者 ${totals.matchEither}/${totals.tracks}，兩人一致的段落 ${totals.consensusMatch}/${totals.consensus}，大小調互換 #${totals.swaps.joinToString(" #")}"
        lines += "音準偏移平均誤差: %.3f 半音".format(totals.tuningError / totals.tracks)
        lines += "速度一致（±8%，含倍半）: ${totals.sameTempo}/${totals.tracks}"
        lines += "旋律落在和弦音上的比例: App %.1f%%，用人工音符算和弦 %.1f%%，整首只彈主和弦 %.1f%%".format(
            100 * totals.chordFit / totals.tracks,
            100 * totals.humanFit / totals.tracks,
            100 * totals.tonicFit / totals.tracks,
        )
        val text = lines.joinToString("\n")
        File("build/accuracy_$split${System.getenv("VOCADITO_SNR")?.let { "_snr$it" } ?: ""}.txt").writeText(text)
        println(text)
    }

    private fun evaluate(folder: File, id: Int, totals: Totals): String {
        val (clean, rate) = readWav(File(folder, "Audio/vocadito_$id.wav"))
        val pcm = System.getenv("VOCADITO_SNR")?.toDouble()?.let { addNoise(clean, it, id) } ?: clean
        val reference = readNotes(folder, id, "A1")
        val f0 = File(folder, "Annotations/F0/vocadito_${id}_f0.csv").readLines()
            .filter { it.isNotBlank() }
            .map { line -> line.split(",").let { it[0].toDouble() to it[1].toDouble() } }

        // 逐格音高：YIN 在人工標記「有聲」的時間點量到的對不對
        val half = FloatArray(pcm.size / 2) { (pcm[it * 2] + pcm[it * 2 + 1]) / 65536f }
        val yin = YinPitchDetector(rate / 2)
        var voiced = 0
        var correct = 0
        var octave = 0
        for (i in f0.indices step 4) {
            val (time, hz) = f0[i]
            if (hz <= 0) continue
            val offset = (time * rate / 2).toInt() - 512
            if (offset < 0 || offset + yin.frameLength > half.size) continue
            voiced++
            val found = yin.detect(half, offset) ?: continue
            val cents = 1200 * ln(found / hz) / ln(2.0)
            if (abs(cents) <= 50) correct++ else if (abs(abs(cents) - 1200) <= 50) octave++
        }

        val began = System.nanoTime()
        val (notes, tuning) = MelodyAnalyzer.extractNotes(pcm, rate)
        val analysis = MelodyAnalyzer.fromNotes(notes, tuning)
        val millis = (System.nanoTime() - began) / 1_000_000

        fun matches(window: Double): Int {
            val used = BooleanArray(notes.size)
            return reference.count { ref ->
                val index = notes.indices.firstOrNull {
                    !used[it] && abs(notes[it].startSec - ref.start) <= window &&
                        abs(notes[it].midi + tuning - ref.midi) <= 0.5 + 1e-9
                }
                if (index != null) used[index] = true
                index != null
            }
        }
        val matched50 = matches(0.05)
        val matched150 = matches(0.15)

        // 同一套調性／速度／和弦演算法，餵兩位標記者的音符當對照
        val human = analyzeReference(reference)
        val human2 = analyzeReference(readNotes(folder, id, "A2"))
        val (b1, b2) = label(human) to label(human2)
        val mine = label(analysis)
        if (mine == b1) totals.matchA1++
        if (mine == b1 || mine == b2) totals.matchEither++
        if (b1 == b2) {
            totals.consensus++
            if (mine == b1) totals.consensusMatch++
            if (parallel(mine, b1)) totals.swaps += id
        }

        val sameTonic = analysis.tonicPc == human.tonicPc && analysis.isMinor == human.isMinor
        val interval = (analysis.tonicPc - human.tonicPc).mod(12)
        val relative = analysis.isMinor != human.isMinor &&
            interval == if (analysis.isMinor) 9 else 3
        val fifth = analysis.isMinor == human.isMinor && (interval == 5 || interval == 7)
        val ratio = analysis.bpm.toDouble() / human.bpm
        val sameTempo = listOf(0.5, 1.0, 2.0).any { abs(ratio / it - 1) <= 0.08 }

        val fit = chordFit(reference, analysis)
        val tonicOnly = analysis.copy(progression = listOf(Chord(analysis.tonicPc, analysis.isMinor)))

        // 音準偏移誤差：跟人工標記音高的整體偏移比較，與調性演算法無關
        var sinSum = 0.0
        var cosSum = 0.0
        reference.forEach {
            val angle = 2 * PI * (it.midi - it.midi.roundToInt())
            sinSum += (it.end - it.start) * sin(angle)
            cosSum += (it.end - it.start) * cos(angle)
        }
        val difference = tuning - atan2(sinSum, cosSum) / (2 * PI)
        totals.tuningError += abs(difference - difference.roundToInt())

        totals.tracks++
        totals.found += notes.size
        totals.expected += reference.size
        totals.matched50 += matched50
        totals.matched150 += matched150
        totals.voiced += voiced
        totals.correct += correct
        totals.octave += octave
        if (sameTonic) totals.sameTonic++
        if (sameTonic || relative || fifth) totals.related++
        if (sameTempo) totals.sameTempo++
        totals.chordFit += fit
        totals.humanFit += chordFit(reference, human)
        totals.tonicFit += chordFit(reference, tonicOnly)

        val humanTuning = atan2(sinSum, cosSum) / (2 * PI)
        return "#%-2d 偏移 %+.2f(%+.2f) 音高 %3d%% 音符 %3d/%-3d F %3.0f 調 %-7s(%-7s) BPM %3d(%3d) 和弦音 %2.0f%% %dms".format(
            id, tuning, humanTuning, 100 * correct / maxOf(1, voiced), notes.size, reference.size,
            200.0 * matched150 / maxOf(1, notes.size + reference.size),
            analysis.keyName, human.keyName, analysis.bpm, human.bpm, 100 * fit, millis,
        )
    }

    private fun readNotes(folder: File, id: Int, annotator: String): List<Reference> =
        File(folder, "Annotations/Notes/vocadito_${id}_notes$annotator.csv").readLines()
            .filter { it.isNotBlank() }
            .map { line ->
                val (start, hz, duration) = line.split(",").map { it.trim().toDouble() }
                Reference(start, start + duration, midiOf(hz))
            }

    private fun analyzeReference(reference: List<Reference>): SongAnalysis {
        var sinSum = 0.0
        var cosSum = 0.0
        reference.forEach {
            val angle = 2 * PI * (it.midi - it.midi.roundToInt())
            sinSum += (it.end - it.start) * sin(angle)
            cosSum += (it.end - it.start) * cos(angle)
        }
        val tuning = atan2(sinSum, cosSum) / (2 * PI)
        return MelodyAnalyzer.fromNotes(
            reference.map { Note((it.midi - tuning).roundToInt(), it.start, it.end) },
            tuning,
        )
    }

    /** 人工標記的旋律，有多少時間落在當下伴奏和弦的組成音上。 */
    private fun chordFit(reference: List<Reference>, analysis: SongAnalysis): Double {
        val beat = 60.0 / analysis.bpm
        var inside = 0.0
        var total = 0.0
        for (note in reference) {
            // 伴奏實際播放的音高包含 tuningSemitones，比對時要扣掉
            val pc = (note.midi - analysis.tuningSemitones).roundToInt().mod(12)
            var time = note.start
            while (time < note.end) {
                val index = maxOf(0, ((time - analysis.firstBeatSec) / beat).toInt()) / 2
                val chord = analysis.progression[index % analysis.progression.size]
                if (pc in chord.tones) inside += 0.02
                total += 0.02
                time += 0.02
            }
        }
        return if (total > 0) inside / total else 0.0
    }

    private fun midiOf(hz: Double) = 69 + 12 * ln(hz / 440.0) / ln(2.0)

    /** 加上白雜訊，模擬手機在不夠安靜的地方收音。 */
    private fun addNoise(pcm: ShortArray, snrDb: Double, seed: Int): ShortArray {
        val rms = sqrt(pcm.sumOf { it.toDouble() * it } / pcm.size)
        val sigma = rms / 10.0.pow(snrDb / 20)
        val random = java.util.Random(seed.toLong())
        return ShortArray(pcm.size) { (pcm[it] + sigma * random.nextGaussian()).toInt().coerceIn(-32768, 32767).toShort() }
    }

    private fun readWav(file: File): Pair<ShortArray, Int> {
        val buffer = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        val rate = buffer.getInt(24)
        require(buffer.getShort(22).toInt() == 1 && buffer.getShort(34).toInt() == 16) { "只支援單聲道 16-bit" }
        var position = 12
        while (position + 8 <= buffer.limit()) {
            val size = buffer.getInt(position + 4)
            if (buffer.getInt(position) == 0x61746164) { // "data"
                val data = ShortArray(size / 2) { buffer.getShort(position + 8 + it * 2) }
                return data to rate
            }
            position += 8 + size + (size and 1)
        }
        error("找不到音訊資料")
    }
}
