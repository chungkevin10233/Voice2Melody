package tw.edu.pu.csim.CHUNG.voice2melody.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tw.edu.pu.csim.CHUNG.voice2melody.model.AccompanimentStyle
import tw.edu.pu.csim.CHUNG.voice2melody.model.NurserySong

/** 用模擬的「喇叭 → 麥克風」路徑（延遲、反射、喇叭失真、雜訊）檢查回音消除。 */
class EchoCancellerTest {

    private val rate = 44100
    private val bpm = 96
    private val delay = 10_143 // 約 0.23 秒

    /** 直接音、兩個反射、一段衰減殘響 */
    private val room = FloatArray(3000).also { h ->
        val random = Random(1)
        h[0] = 0.8f
        h[310] = 0.3f
        h[1040] = -0.18f
        for (i in 50 until h.size) h[i] += (random.nextFloat() - 0.5f) * 0.04f * exp(-i / 600f)
    }

    /** 麥克風收到的聲音：播出的聲音經過房間，加上 [voice]（從第 [voiceAt] 個取樣開始）。 */
    private class Room(
        private val room: FloatArray,
        private val delay: Int,
        private val drive: Double,
    ) {
        private val speaker = ArrayList<Float>()
        private val random = Random(2)
        var position = 0
            private set

        fun play(block: ShortArray) {
            // 手機小喇叭大聲時會壓縮失真
            block.forEach { speaker += (tanh(it / drive) * drive).toFloat() }
        }

        fun record(count: Int, voice: ShortArray, voiceAt: Int): ShortArray = ShortArray(count) { i ->
            val n = position + i
            var value = 0f
            for (k in room.indices) {
                val at = n - delay - k
                if (at >= 0 && at < speaker.size && room[k] != 0f) value += room[k] * speaker[at]
            }
            val sung = voice.getOrElse(n - voiceAt) { 0 }
            (value + sung + random.nextInt(-60, 61)).toInt().coerceIn(-32768, 32767).toShort()
        }.also { position += count }
    }

    private fun sing(song: NurserySong): ShortArray {
        val beat = 60.0 / bpm
        val out = ShortArray((song.beats * beat * rate).toInt())
        var time = 0.0
        for (note in song.melody) {
            val from = (time * rate).toInt()
            val length = (note.beats * beat * rate * 0.9).toInt()
            val hz = 440.0 * 2.0.pow((note.midi!! - 69) / 12.0)
            for (i in 0 until length) {
                val envelope = minOf(1.0, minOf(i, length - i) / 500.0)
                // 基音加一個泛音，比單一正弦波像人聲一點
                val wave = sin(2 * PI * hz * i / rate) + 0.3 * sin(4 * PI * hz * i / rate)
                out[from + i] = (wave * envelope * 9000).toInt().toShort()
            }
            time += note.beats * beat
        }
        return out
    }

    private fun backing(seconds: Double): ShortArray = runBlocking {
        val song = NurserySong.STAR
        LocalSynthAccompanimentProvider()
            .generate(song.analysis(bpm), AccompanimentStyle.PIANO, (seconds * rate).toInt(), rate)
            .also { samples -> for (i in samples.indices) samples[i] = (samples[i] * 0.5f).toInt().toShort() }
    }

    private fun energy(samples: ShortArray, from: Int, to: Int): Double =
        (from until to).sumOf { samples[it].toDouble().pow(2) }

    /** 播 [preamble] 加伴奏，同時錄音。 */
    private fun record(canceller: EchoCanceller, voice: ShortArray, drive: Double): Pair<ShortArray, ShortArray> {
        val simulated = Room(room, delay, drive)
        val played = canceller.preamble.map { (it * 0.5f).toInt().toShort() }.toShortArray() + backing(12.0)
        val mic = ArrayList<Short>()
        val live = ArrayList<Short>()
        var at = 0
        while (at + 2048 <= played.size) {
            val block = played.copyOfRange(at, at + 2048)
            simulated.play(block)
            canceller.onPlayed(block, block.size)
            val heard = simulated.record(2048, voice, delay + canceller.preamble.size)
            heard.forEach { mic += it }
            canceller.process(heard).forEach { live += it }
            at += 2048
        }
        return mic.toShortArray() to live.toShortArray()
    }

    @Test
    fun removesMostOfTheSpeakerEcho() {
        for (drive in listOf(60_000.0, 20_000.0)) {
            val canceller = EchoCanceller(rate)
            val (mic, _) = record(canceller, ShortArray(0), drive)
            val (cleaned, found) = canceller.clean(mic)!!
            assertTrue("延遲 $found", abs(found - delay) < 100)
            val from = delay + canceller.preamble.size
            val reduction = 10 * log10(energy(mic, from, mic.size) / energy(cleaned, from, cleaned.size))
            println("回音減少 %.1f dB（失真程度參數 %.0f）".format(reduction, drive))
            assertTrue("只減少 $reduction dB", reduction > 12)
        }
    }

    @Test
    fun keepsTheVoice() {
        val canceller = EchoCanceller(rate)
        val voice = sing(NurserySong.STAR)
        val (mic, live) = record(canceller, voice, 30_000.0)
        val (cleaned, _) = canceller.clean(mic)!!
        val start = delay + canceller.preamble.size

        var voiceEnergy = 0.0
        var error = 0.0
        for (i in start until cleaned.size) {
            val expected = voice.getOrElse(i - start) { 0 }.toDouble()
            voiceEnergy += expected * expected
            error += (cleaned[i] - expected).pow(2)
        }
        val ratio = 10 * log10(voiceEnergy / error)
        println("存檔用：歌聲比殘留雜音大 %.1f dB".format(ratio))
        assertTrue("只有 $ratio dB", ratio > 10)

        // 偵測音高用的聲音經過高通和壓抑，波形不同，改看每個音有沒有抓對
        val segments = MelodyAnalyzer.extractSegments(live.copyOfRange(start, live.size), rate)
        var time = 0.0
        var right = 0
        var total = 0
        for (note in NurserySong.STAR.melody) {
            val middle = time + note.beats * 60.0 / bpm / 2
            time += note.beats * 60.0 / bpm
            if (middle * rate >= live.size - start) break
            total++
            if (segments.any { middle >= it.startSec && middle < it.endSec && abs(it.pitch - note.midi!!) < 0.7 }) right++
        }
        println("偵測音高用：$total 個音抓對 $right 個")
        assertTrue(right >= total * 9 / 10)
    }

    @Test
    fun leavesTheRecordingAloneWhenThereIsNoEcho() {
        val canceller = EchoCanceller(rate)
        val voice = sing(NurserySong.STAR)
        canceller.onPlayed(canceller.preamble, canceller.preamble.size)
        val passed = ArrayList<Short>()
        voice.toList().chunked(2048).forEach { chunk ->
            canceller.process(chunk.toShortArray()).forEach { passed += it }
        }
        assertArrayEquals(voice, passed.toShortArray())
        assertNull(canceller.clean(voice))
    }

    /** 邊唱邊配和弦的整個迴路；回傳偵測到的音數和跟歌曲和弦吻合的比例。 */
    private fun live(canceller: EchoCanceller?, voice: ShortArray, echo: Boolean): Pair<Int, Double> {
        val accompanist = LiveAccompanist(AccompanimentStyle.PIANO, bpm, rate)
        val simulated = Room(room, delay, 30_000.0)
        val preamble = EchoCanceller(rate).preamble
        val voiceAt = delay + preamble.size

        fun send(block: ShortArray) {
            val out = ShortArray(block.size) { (block[it] * 0.5f).toInt().toShort() }
            if (echo) simulated.play(out)
            canceller?.onPlayed(out, out.size)
            // 播這一段的同時，麥克風收到同樣長度的聲音
            simulated.record(out.size, voice, voiceAt).toList().chunked(2048).forEach {
                val chunk = it.toShortArray()
                accompanist.feed(canceller?.process(chunk) ?: chunk)
            }
        }

        send(preamble)
        while (simulated.position < voiceAt + voice.size) send(accompanist.nextBlock())

        val analysis = accompanist.analysis()
        assertNotNull("伴奏沒有跟上", analysis)
        val expected = NurserySong.STAR.progression
        val start = (analysis!!.firstBeatSec / (2 * 60.0 / bpm) + 0.5).toInt()
        val possible = analysis.progression.indices.filter { start + it - 1 in expected.indices }
        val matched = possible.count { analysis.progression[it] == expected[start + it - 1] }
        return analysis.noteCount to matched.toDouble() / possible.size
    }

    @Test
    fun liveChordsFollowTheSingerThroughTheSpeaker() {
        val voice = sing(NurserySong.STAR)
        val headphones = live(null, voice, echo = false)
        val speaker = live(EchoCanceller(rate), voice, echo = true)
        val uncancelled = live(null, voice, echo = true)
        println("戴耳機：${headphones.first} 個音，和弦吻合 ${"%.0f".format(headphones.second * 100)}%")
        println("外放＋消除：${speaker.first} 個音，和弦吻合 ${"%.0f".format(speaker.second * 100)}%")
        println("外放不消除：${uncancelled.first} 個音，和弦吻合 ${"%.0f".format(uncancelled.second * 100)}%")
        assertTrue(speaker.second >= headphones.second - 0.15)
    }
}
