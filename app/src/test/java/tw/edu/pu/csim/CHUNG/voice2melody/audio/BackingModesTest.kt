package tw.edu.pu.csim.CHUNG.voice2melody.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tw.edu.pu.csim.CHUNG.voice2melody.model.AccompanimentStyle
import tw.edu.pu.csim.CHUNG.voice2melody.model.Chord
import tw.edu.pu.csim.CHUNG.voice2melody.model.NurserySong

class BackingModesTest {

    private val rate = 44100

    /** 依兒歌旋律合成的「歌聲」，不含前奏。 */
    private fun sing(song: NurserySong, bpm: Int): ShortArray {
        val beat = 60.0 / bpm
        val out = ShortArray((song.beats * beat * rate).toInt())
        var time = 0.0
        for (note in song.melody) {
            val from = (time * rate).toInt()
            val length = (note.beats * beat * rate * 0.9).toInt()
            val hz = 440.0 * 2.0.pow((note.midi!! - 69) / 12.0)
            for (i in 0 until length) {
                val envelope = minOf(1.0, minOf(i, length - i) / 500.0)
                out[from + i] = (sin(2 * PI * hz * i / rate) * envelope * 12000).toInt().toShort()
            }
            time += note.beats * beat
        }
        return out
    }

    @Test
    fun everyNurserySongHasOneChordPerTwoBeatsAndWholePhrases() {
        NurserySong.entries.forEach { song ->
            assertEquals(song.label, song.beats, song.progression.size * 2.0, 0.0)
            assertEquals(song.label, 0.0, song.beats % NurserySong.PHRASE_BEATS, 0.0)
        }
    }

    @Test
    fun nurseryBackingStartsWithIntroAndGuideStartsAfterIt() = runBlocking {
        val song = NurserySong.STAR
        val length = (song.lengthSec(song.bpm) * rate).toInt()
        val backing = LocalSynthAccompanimentProvider()
            .generate(song.analysis(song.bpm), AccompanimentStyle.PIANO, length, rate)
        assertTrue("前奏要有聲音", backing.take(rate).any { abs(it.toInt()) > 1000 })

        val silent = ShortArray(length)
        addGuideMelody(silent, song, song.bpm, rate)
        val introEnd = (song.introSec(song.bpm) * rate).toInt()
        assertTrue(silent.take(introEnd).all { it.toInt() == 0 })
        assertTrue(silent.drop(introEnd).take(rate).any { abs(it.toInt()) > 1000 })
    }

    @Test
    fun liveAccompanistTicksThenFollowsTheSinger() = runBlocking {
        val bpm = 96
        val accompanist = LiveAccompanist(AccompanimentStyle.PIANO, bpm, rate)
        val vocal = sing(NurserySong.STAR, bpm)

        var block = accompanist.nextBlock()
        assertFalse("還沒唱就只打拍子", accompanist.following)

        // 模擬：播一段伴奏的同時，麥克風收到同樣長度的歌聲
        var position = 0
        var played = block.size
        while (position < vocal.size) {
            val end = minOf(position + block.size, vocal.size)
            vocal.copyOfRange(position, end).asList().chunked(2048).forEach {
                accompanist.feed(it.toShortArray())
            }
            position = end
            block = accompanist.nextBlock()
            played += block.size
        }

        assertTrue(accompanist.following)
        val analysis = accompanist.analysis()!!
        assertEquals("C 大調", analysis.keyName)
        assertFalse(analysis.intro)
        assertEquals(Chord(0), analysis.progression.first())
        // 小星星的下屬和弦、屬和弦都要有出現
        assertTrue(analysis.chords, Chord(5) in analysis.progression)
        assertTrue(analysis.chords, Chord(7) in analysis.progression)

        // 跟歌曲本身的和弦比：延遲一格之後應該大多吻合
        val expected = NurserySong.STAR.progression
        val start = (analysis.firstBeatSec / (2 * 60.0 / bpm) + 0.5).toInt()
        val matched = analysis.progression.indices.count {
            val at = start + it - 1
            at in expected.indices && analysis.progression[it] == expected[at]
        }
        println("即時和弦吻合 $matched / ${analysis.progression.size}：${analysis.progression.joinToString { it.name }}")

        // 保存時用同樣的分析重新產生伴奏，長度涵蓋整段
        val regenerated = LocalSynthAccompanimentProvider()
            .generate(analysis, AccompanimentStyle.PIANO, played, rate)
        assertTrue(regenerated.size >= played)
    }

    @Test
    fun alignmentTrimsOrPadsTheStartOfTheVocal() {
        val vocal = ShortArray(1000) { it.toShort() }
        // 伴奏晚 10 ms 出聲：歌聲開頭裁掉 10 個取樣（取樣率 1000）
        assertEquals(10, alignToBacking(vocal, 0L, 10_000_000L, 1000).first().toInt())
        val padded = alignToBacking(vocal, 10_000_000L, 0L, 1000)
        assertEquals(1010, padded.size)
        assertArrayEquals(ShortArray(10), padded.copyOfRange(0, 10))
        assertEquals(850, alignToBacking(vocal, null, null, 1000).size)
    }
}
