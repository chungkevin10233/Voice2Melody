package tw.edu.pu.csim.CHUNG.voice2melody.audio

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tw.edu.pu.csim.CHUNG.voice2melody.model.AccompanimentStyle
import tw.edu.pu.csim.CHUNG.voice2melody.model.SongAnalysis

/**
 * 用「合成的歌聲」測試整條流程。歌聲有泛音、抖音、雜訊、音準偏移，
 * 但仍比真人唱歌乾淨很多，通過不代表真人一定準。
 *
 * 執行後可以在 app/build/demo/ 聽到範例音檔。
 */
class AudioPipelineTest {

    private val rate = 44100

    /** 小星星前兩句（公有領域旋律）：MIDI 音高與拍數。 */
    private val twinkle = listOf(
        60 to 1, 60 to 1, 67 to 1, 67 to 1, 69 to 1, 69 to 1, 67 to 2,
        65 to 1, 65 to 1, 64 to 1, 64 to 1, 62 to 1, 62 to 1, 60 to 2,
    )

    private fun sing(
        melody: List<Pair<Int, Int>>,
        bpm: Int,
        transpose: Int = 0,
        cents: Int = 0,
        lead: Double = 3.0,
        volume: Double = 0.4,
    ): ShortArray {
        val beat = 60.0 / bpm
        val total = lead + melody.sumOf { it.second } * beat + 1.0
        val out = DoubleArray((total * rate).toInt())
        val random = Random(1)
        var time = lead
        var phase = 0.0
        for ((midi, beats) in melody) {
            val length = (beats * beat * 0.9 * rate).toInt()
            val start = (time * rate).toInt()
            val base = 440 * 2.0.pow((midi + transpose - 69 + cents / 100.0) / 12)
            for (i in 0 until length) {
                val t = i.toDouble() / rate
                val vibrato = 2.0.pow(0.3 * sin(2 * PI * 5.5 * t) * min(1.0, t * 3) / 12)
                phase += 2 * PI * base * vibrato / rate
                val envelope = min(1.0, t / 0.04) * min(1.0, (length - i) / (0.06 * rate))
                val voice = sin(phase) + 0.5 * sin(2 * phase) + 0.25 * sin(3 * phase)
                out[start + i] = volume * envelope * voice / 1.75
            }
            time += beats * beat
        }
        return ShortArray(out.size) { ((out[it] + random.nextDouble(-0.003, 0.003)) * 32767).toInt().toShort() }
    }

    @Test
    fun yinFindsKnownPitches() {
        val detector = YinPitchDetector(22050)
        for (hz in listOf(82.4, 220.0, 440.0, 987.8)) {
            val wave = FloatArray(detector.frameLength) { sin(2 * PI * hz * it / 22050).toFloat() }
            val found = detector.detect(wave, 0)!!
            assertEquals(hz, found.toDouble(), hz * 0.01)
        }
    }

    @Test
    fun yinIgnoresSilenceAndOutOfRange() {
        val detector = YinPitchDetector(22050)
        assertEquals(null, detector.detect(FloatArray(detector.frameLength), 0))
        val tooLow = FloatArray(detector.frameLength) { sin(2 * PI * 50.0 * it / 22050).toFloat() }
        assertEquals(null, detector.detect(tooLow, 0))
    }

    @Test
    fun silenceFallsBackToDefaults() {
        val analysis = MelodyAnalyzer.analyze(ShortArray(rate * 3), rate)
        assertFalse(analysis.detected)
        assertEquals("C 大調", analysis.keyName)
        assertEquals(96, analysis.bpm)
        assertEquals("C–G–F–C", analysis.chords)
    }

    @Test
    fun twinkleIsAnalysedCorrectly() {
        val analysis = MelodyAnalyzer.analyze(sing(twinkle, bpm = 100), rate)
        assertEquals(14, analysis.noteCount)
        assertEquals("C 大調", analysis.keyName)
        assertEquals(100.0, analysis.bpm.toDouble(), 4.0)
        assertEquals("C–F–C–F–C–G–C", analysis.chords)
        assertEquals(3.0, analysis.firstBeatSec, 0.1)
    }

    @Test
    fun followsSingerKeyAndTuning() {
        // 移高 4 個半音、整體偏低 30 音分、唱得比較慢又小聲
        val vocal = sing(twinkle, bpm = 80, transpose = 4, cents = -30, volume = 0.05)
        val analysis = MelodyAnalyzer.analyze(vocal, rate)
        assertEquals("E 大調", analysis.keyName)
        assertEquals(80.0, analysis.bpm.toDouble(), 4.0)
        assertEquals("E–A–E–A–E–B–E", analysis.chords)
        assertEquals(-0.30, analysis.tuningSemitones, 0.08)
    }

    @Test
    fun singerBetweenSemitonesKeepsModeAndSoundingPitch() {
        // 偏高或偏低將近四分之一音：調性名稱與偏移合起來仍要等於實際唱的音高
        for (cents in listOf(45, -45)) {
            val analysis = MelodyAnalyzer.analyze(sing(twinkle, bpm = 100, cents = cents), rate)
            assertFalse(analysis.keyName, analysis.isMinor)
            val sounding = (analysis.tonicPc + analysis.tuningSemitones).mod(12.0)
            assertEquals((cents / 100.0).mod(12.0), sounding, 0.08)
        }
    }

    @Test
    fun differentMelodyGivesDifferentAccompaniment() {
        val minor = listOf(
            69 to 1, 72 to 1, 76 to 1, 72 to 1, 74 to 1, 77 to 1, 74 to 2,
            76 to 1, 74 to 1, 72 to 1, 71 to 1, 69 to 4,
        )
        val analysis = MelodyAnalyzer.analyze(sing(minor, bpm = 110), rate)
        assertEquals("A 小調", analysis.keyName)
        assertTrue(analysis.chords, analysis.chords.startsWith("Am"))
        assertTrue(analysis.chords, analysis.chords.contains("Dm"))
    }

    @Test
    fun backingFollowsTheSong() = runBlocking {
        val vocal = sing(twinkle, bpm = 100)
        val analysis = MelodyAnalyzer.analyze(vocal, rate)
        val provider = LocalSynthAccompanimentProvider()
        val folder = File("build/demo").apply { mkdirs() }
        WavFile.write(File(folder, "0_vocal.wav").apply { delete() }, vocal, rate)

        AccompanimentStyle.entries.forEachIndexed { index, style ->
            val backing = provider.generate(analysis, style, vocal.size, rate)
            assertTrue(backing.size > vocal.size)
            val peak = backing.maxOf { abs(it.toInt()) }
            assertTrue("$style 音量 $peak", peak in 15000..20000)
            // 歌聲前 3 秒：最多提早一小節（2.4 秒）開始彈前奏
            assertTrue((0 until rate / 2).all { backing[it].toInt() == 0 })

            val mix = Mixer.mix(vocal, Mixer.vocalGain(vocal) * 0.8f, backing, 0.5f)
            val name = "${index + 1}_mix_${style.name.lowercase()}.wav"
            WavFile.write(File(folder, name).apply { delete() }, mix, rate)
        }
    }

    @Test
    fun fallbackStillProducesSound() = runBlocking {
        val backing = LocalSynthAccompanimentProvider()
            .generate(SongAnalysis(), AccompanimentStyle.PIANO, rate * 4, rate)
        assertTrue(backing.maxOf { abs(it.toInt()) } > 10000)
    }

    @Test
    fun softLimiterNeverClips() {
        assertEquals(0.5f, Mixer.softLimit(0.5f), 0.0001f)
        for (value in listOf(0.9f, 1.5f, 4f, -4f)) assertTrue(abs(Mixer.softLimit(value)) <= 1f)
        val loud = ShortArray(100) { Short.MAX_VALUE }
        val mix = Mixer.mix(loud, 1f, loud, 1f)
        assertTrue(mix.all { it > 30000 })
    }

    @Test
    fun wavHeaderIsValid() {
        val file = File.createTempFile("v2m", ".wav").apply { delete() }
        WavFile.write(file, ShortArray(5000) { it.toShort() }, rate)
        val bytes = file.readBytes()
        val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(bytes, 0, 4))
        assertEquals("WAVE", String(bytes, 8, 4))
        assertEquals(rate, data.getInt(24))
        assertEquals(10000, data.getInt(40))
        assertEquals(10044, bytes.size)
        assertEquals(4999.toShort(), data.getShort(bytes.size - 2))
        file.delete()
    }
}
