package tw.edu.pu.csim.CHUNG.voice2melody.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import tw.edu.pu.csim.CHUNG.voice2melody.model.AccompanimentStyle
import tw.edu.pu.csim.CHUNG.voice2melody.model.Chord
import tw.edu.pu.csim.CHUNG.voice2melody.model.SongAnalysis

/**
 * 邊唱邊配和弦。速度固定；一開始只打拍子，聽到夠多的歌聲後伴奏加入，
 * 之後每 2 拍依剛唱過的音換和弦（所以和弦會比歌聲晚大約半小節）。
 *
 * [feed] 由錄音執行緒呼叫，[nextBlock] 由播放執行緒呼叫；[analysis] 要等播放停止後才呼叫。
 */
class LiveAccompanist(
    private val style: AccompanimentStyle,
    private val bpm: Int,
    private val sampleRate: Int,
) {
    private val slotSamples = (2 * 60.0 / bpm * sampleRate).roundToInt()
    private val pending = ArrayList<ShortArray>()

    private val sung = mutableListOf<MelodyAnalyzer.Segment>()
    private var previous = emptyList<MelodyAnalyzer.Segment>()
    private val chords = mutableListOf<Chord>()
    private var synth: LiveSynth? = null
    private var tuning = 0.0
    private var tonic = 0
    private var minor = false
    private var produced = 0
    private var startSample = 0

    /** 伴奏是否已經跟上歌聲 */
    @Volatile
    var following = false
        private set

    fun feed(chunk: ShortArray) {
        synchronized(pending) { pending += chunk }
    }

    /** 下一段（2 拍）要播的聲音。 */
    fun nextBlock(): ShortArray {
        val heard = segmentsOf(takePending())
        sung += heard
        val live = synth ?: startIfReady()
        val block = if (live == null) ticks() else accompany(live, heard)
        previous = heard
        produced += block.size
        return block
    }

    /** 實際配出來的內容，供之後重新產生同樣的伴奏；沒有跟上過回傳 null。 */
    fun analysis(): SongAnalysis? {
        if (chords.isEmpty()) return null
        return SongAnalysis(
            tonicPc = tonic,
            isMinor = minor,
            bpm = bpm,
            progression = chords.toList(),
            firstBeatSec = startSample.toDouble() / sampleRate,
            tuningSemitones = tuning,
            noteCount = sung.size,
            intro = false,
            source = "唱的時候即時配上的和弦",
        )
    }

    private fun takePending(): ShortArray = synchronized(pending) {
        val result = ShortArray(pending.sumOf { it.size })
        var offset = 0
        pending.forEach {
            it.copyInto(result, offset)
            offset += it.size
        }
        pending.clear()
        result
    }

    private fun segmentsOf(samples: ShortArray): List<MelodyAnalyzer.Segment> =
        if (samples.isEmpty()) emptyList() else MelodyAnalyzer.extractSegments(samples, sampleRate)

    private fun voicedSeconds() = sung.sumOf { it.endSec - it.startSec }

    private fun startIfReady(): LiveSynth? {
        if (sung.size < 2 || voicedSeconds() < MIN_VOICED_SEC) return null
        tuning = MelodyAnalyzer.estimateTuning(sung)
        updateKey()
        startSample = produced
        following = true
        return LiveSynth(style, bpm, tuning, sampleRate).also { synth = it }
    }

    private fun updateKey() {
        val notes = sung.map { Note(midiOf(it), it.startSec, it.endSec) }
        val key = MelodyAnalyzer.detectKey(notes, finished = false)
        tonic = key.first
        minor = key.second
    }

    private fun midiOf(segment: MelodyAnalyzer.Segment) = (segment.pitch - tuning).roundToInt()

    private fun accompany(live: LiveSynth, heard: List<MelodyAnalyzer.Segment>): ShortArray {
        // 唱得夠久後調性就固定，伴奏才不會一直轉調
        if (voicedSeconds() < KEY_LOCK_SEC) updateKey()
        val chord = chooseChord(heard)
        chords += chord
        return live.slot(chords.size - 1, chord)
    }

    private fun chooseChord(heard: List<MelodyAnalyzer.Segment>): Chord {
        val last = chords.lastOrNull()
        if (heard.isEmpty() && last != null) return last // 換氣時不換和弦

        val weights = DoubleArray(12)
        heard.forEach { weights[midiOf(it).mod(12)] += it.endSec - it.startSec }
        previous.forEach { weights[midiOf(it).mod(12)] += (it.endSec - it.startSec) * 0.4 }
        val total = weights.sum()

        return MelodyAnalyzer.candidates(tonic, minor).maxBy { (chord, prior) ->
            var score = prior
            if (total > 0) {
                val inside = chord.tones.sumOf { weights[it] }
                score += (inside - 0.5 * (total - inside)) / total
            }
            score += if (last == null) {
                if (chord == Chord(tonic, minor)) 0.3 else 0.0
            } else {
                MelodyAnalyzer.transition(tonic, last, chord)
            }
            score
        }.first
    }

    /** 伴奏還沒加入時的拍子聲，讓人知道要唱多快。 */
    private fun ticks(): ShortArray {
        val block = ShortArray(slotSamples)
        val length = sampleRate / 25
        for (beat in 0..1) {
            val from = beat * slotSamples / 2
            for (i in 0 until length) {
                val value = sin(2 * PI * 1500 * i / sampleRate) * exp(-120.0 * i / sampleRate)
                block[from + i] = (value * 0.35 * Short.MAX_VALUE).toInt().toShort()
            }
        }
        return block
    }

    private companion object {
        const val MIN_VOICED_SEC = 1.0
        const val KEY_LOCK_SEC = 8.0
    }
}
