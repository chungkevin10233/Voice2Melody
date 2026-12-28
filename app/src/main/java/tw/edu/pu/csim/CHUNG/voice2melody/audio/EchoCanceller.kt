package tw.edu.pu.csim.CHUNG.voice2melody.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 不戴耳機時，把麥克風收到的伴奏扣掉。
 *
 * 做法：伴奏開始前先播一聲由低到高的「咻」（[preamble]），從麥克風收到的聲音裡找出它，
 * 就知道喇叭到麥克風「晚了多久」和「聲音被改變成什麼樣子」（脈衝響應）。
 * 之後用實際播出的伴奏推算回音，從錄音裡減掉；手機的喇叭音效會隨時間變化，減不乾淨的部分
 * 再依各頻率推算的回音大小壓低（頻域壓抑）。偵測音高用的聲音另外濾掉 200 Hz 以下的低頻雜音。
 * 找不到「咻」（例如其實戴著藍牙耳機）就代表沒有回音，錄音原封不動。
 *
 * [onPlayed] 由播放執行緒呼叫，[process] 由錄音執行緒呼叫；[clean] 要在兩邊都停止後呼叫。
 * 限制：只能扣掉短殘響（約 0.09 秒），喇叭開太大聲而失真的部分扣不乾淨。
 */
class EchoCanceller(
    private val sampleRate: Int,
    /** 存檔的歌聲壓抑多重；0 代表只做減法 */
    private val savedStrength: Double = 1.0,
) {

    /** 要放在伴奏最前面播出的校正聲（含後面一小段安靜）。 */
    val preamble: ShortArray = buildPreamble(sampleRate)

    private val sweepLength = (SWEEP_SEC * sampleRate).roundToInt()
    private val maxDelay = (MAX_DELAY_SEC * sampleRate).roundToInt()
    private val preMargin = (PRE_MARGIN_SEC * sampleRate).roundToInt()

    /** 校正需要的錄音長度 */
    private val needed = maxDelay + sweepLength + FILTER

    private val played = Samples()
    private val pending = Samples()

    private var checked = false
    private var path: Path? = null

    /** 已經處理過的麥克風取樣數 */
    private var emitted = 0

    private val pitchSuppressor = Suppressor(strength = 2.0, floor = 0.0)
    private val lowCut = HighPass(LOW_CUT_HZ, sampleRate)

    /** 喇叭到麥克風的路徑 */
    private class Path(
        /** 第 0 個播出的取樣，在錄音裡出現的位置 */
        val delay: Int,
        /** 做卷積時用的起點，比 [delay] 早一點 */
        val start: Int,
        val filterRe: DoubleArray,
        val filterIm: DoubleArray,
    )

    /** 實際送到喇叭的聲音（已乘上音量）。 */
    fun onPlayed(samples: ShortArray, count: Int) {
        synchronized(played) { played.add(samples, count) }
    }

    /** 邊錄邊清：回傳目前可以拿去偵測音高的聲音（可能比收到的少，之後一起補上）。 */
    fun process(mic: ShortArray): ShortArray {
        pending.add(mic, mic.size)
        if (!checked) {
            if (pending.size < needed) return ShortArray(0)
            path = findPath(pending.copy(0, needed))
            checked = true
        }
        val current = path ?: return pending.copy(0, pending.size).also {
            emitted += it.size
            pending.clear()
        }

        // 校正聲還沒播完的部分一定不是歌聲
        val singingFrom = current.delay + preamble.size
        val blocks = pending.size / BLOCK
        val out = Samples()
        for (b in 0 until blocks) {
            val heard = pending.copy(b * BLOCK, (b + 1) * BLOCK)
            val echo = echoOf(current, emitted)
            val rest = DoubleArray(BLOCK) { if (emitted + it < singingFrom) 0.0 else heard[it] - echo[it] }
            val quieter = pitchSuppressor.add(rest, echo)
            lowCut.apply(quieter)
            val samples = ShortArray(quieter.size) { clip(quieter[it]) }
            out.add(samples, samples.size)
            emitted += BLOCK
        }
        pending.drop(blocks * BLOCK)
        return out.copy(0, out.size)
    }

    /**
     * 整段錄音扣掉回音（減法加上較輕的壓抑，盡量保持歌聲原樣）。
     * 回傳清過的錄音和伴奏開頭（含 [preamble]）在錄音裡的位置；沒有回音時回傳 null。
     */
    fun clean(recording: ShortArray): Pair<ShortArray, Int>? {
        if (!checked && recording.size >= sweepLength + FILTER) {
            path = findPath(recording.copyOf(minOf(needed, recording.size)))
            checked = true
        }
        val current = path ?: return null
        val out = ShortArray(recording.size)
        val suppressor = if (savedStrength > 0) Suppressor(savedStrength, floor = 0.1) else null
        var written = 0
        fun write(values: DoubleArray) {
            var i = 0
            while (i < values.size && written < out.size) out[written++] = clip(values[i++])
        }
        var from = 0
        while (from < recording.size) {
            val echo = echoOf(current, from)
            val count = minOf(BLOCK, recording.size - from)
            val rest = DoubleArray(count) { recording[from + it] - echo[it] }
            write(suppressor?.add(rest, echo) ?: rest)
            from += BLOCK
        }
        // 把還卡在壓抑器裡的最後一小段推出來
        suppressor?.let { write(it.add(DoubleArray(BLOCK), DoubleArray(BLOCK))) }
        return out to current.delay
    }

    /** 找出校正聲在錄音裡的位置，並算出喇叭到麥克風的脈衝響應。 */
    private fun findPath(mic: ShortArray): Path? {
        val sweep = synchronized(played) { played.copy(0, sweepLength) }
        val lags = minOf(maxDelay, mic.size - sweepLength)
        if (lags <= 0 || sweep.all { it.toInt() == 0 }) return null

        // 互相關：找「咻」出現在哪裡
        val size = powerOfTwo(lags + sweepLength * 2)
        val search = Fft(size)
        val x = Spectrum(size).load(sweep, 0, sweepLength)
        val y = Spectrum(size).load(mic, 0, minOf(mic.size, lags + sweepLength))
        search.forward(x)
        search.forward(y)
        for (i in 0 until size) {
            val re = y.re[i] * x.re[i] + y.im[i] * x.im[i]
            val im = y.im[i] * x.re[i] - y.re[i] * x.im[i]
            y.re[i] = re
            y.im[i] = im
        }
        search.inverse(y)

        var peak = 0.0
        var peakAt = 0
        var energy = 0.0
        for (lag in 0 until lags) {
            val value = abs(y.re[lag])
            energy += value * value
            if (value > peak) {
                peak = value
                peakAt = lag
            }
        }
        // 峰值不夠突出代表根本沒收到校正聲，也就沒有回音
        if (peak <= 0.0 || peak < PEAK_RATIO * sqrt(energy / lags)) return null
        // 反射音有時比直接傳來的大，取最早夠大的那一個
        var delay = peakAt
        for (lag in maxOf(0, peakAt - sampleRate / 20) until peakAt) {
            if (abs(y.re[lag]) > peak * 0.5) {
                delay = lag
                break
            }
        }
        val start = maxOf(0, delay - preMargin)

        // 反卷積：收到的聲音 ÷ 播出的聲音 = 路徑的樣子
        val length = powerOfTwo(sweepLength + FILTER)
        val solve = Fft(length)
        val sent = Spectrum(length).load(sweep, 0, sweepLength)
        val got = Spectrum(length).load(mic, start, minOf(mic.size, start + sweepLength + FILTER))
        solve.forward(sent)
        solve.forward(got)
        var strongest = 0.0
        for (i in 0 until length) {
            strongest = maxOf(strongest, sent.re[i] * sent.re[i] + sent.im[i] * sent.im[i])
        }
        for (i in 0 until length) {
            val power = sent.re[i] * sent.re[i] + sent.im[i] * sent.im[i] + strongest * REGULARIZATION
            val re = (got.re[i] * sent.re[i] + got.im[i] * sent.im[i]) / power
            val im = (got.im[i] * sent.re[i] - got.re[i] * sent.im[i]) / power
            got.re[i] = re
            got.im[i] = im
        }
        solve.inverse(got)

        // 只留前面 FILTER 個取樣，尾端淡出
        val filter = Spectrum(BLOCK + FILTER)
        val fade = FILTER / 4
        var gain = 0.0
        for (i in 0 until FILTER) {
            val window = if (i < FILTER - fade) 1.0 else 0.5 + 0.5 * cos(PI * (i - (FILTER - fade)) / fade)
            filter.re[i] = got.re[i] * window
            gain += filter.re[i] * filter.re[i]
        }
        if (sqrt(gain) < MIN_GAIN) return null
        convolution.forward(filter)
        return Path(delay, start, filter.re, filter.im)
    }

    private val convolution by lazy { Fft(BLOCK + FILTER) }

    /** 錄音第 [from] 個取樣起、一個區塊長度的回音估計值。 */
    private fun echoOf(path: Path, from: Int): DoubleArray {
        val size = BLOCK + FILTER
        val block = Spectrum(size)
        synchronized(played) {
            val base = from - path.start - FILTER
            for (i in 0 until size) {
                val at = base + i
                if (at >= 0 && at < played.size) block.re[i] = played[at].toDouble()
            }
        }
        convolution.forward(block)
        for (i in 0 until size) {
            val re = block.re[i] * path.filterRe[i] - block.im[i] * path.filterIm[i]
            val im = block.re[i] * path.filterIm[i] + block.im[i] * path.filterRe[i]
            block.re[i] = re
            block.im[i] = im
        }
        convolution.inverse(block)
        return block.re.copyOfRange(FILTER, size)
    }

    private fun clip(value: Double): Short =
        value.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

    private companion object {
        const val SWEEP_SEC = 0.8
        const val GAP_SEC = 0.3
        const val SWEEP_LOW_HZ = 60.0
        const val SWEEP_HIGH_HZ = 12_000.0

        /** 錄音開始後，最晚多久要聽到校正聲（藍牙喇叭延遲較大） */
        const val MAX_DELAY_SEC = 1.3
        const val PRE_MARGIN_SEC = 0.005

        /** 回音路徑的長度（取樣數）與一次處理的區塊；相加必須是 2 的次方 */
        const val FILTER = 4096
        const val BLOCK = 4096
        const val LOW_CUT_HZ = 200.0

        const val PEAK_RATIO = 9.0
        const val MIN_GAIN = 0.002
        const val REGULARIZATION = 1e-4

        fun buildPreamble(sampleRate: Int): ShortArray {
            val sweep = (SWEEP_SEC * sampleRate).roundToInt()
            val out = ShortArray(sweep + (GAP_SEC * sampleRate).roundToInt())
            val rate = ln(SWEEP_HIGH_HZ / SWEEP_LOW_HZ)
            val fade = sampleRate / 100
            for (i in 0 until sweep) {
                val t = i.toDouble() / sampleRate
                val phase = 2 * PI * SWEEP_LOW_HZ * SWEEP_SEC / rate * (exp(t / SWEEP_SEC * rate) - 1)
                val envelope = minOf(1.0, minOf(i, sweep - 1 - i).toDouble() / fade)
                out[i] = (sin(phase) * envelope * 0.5 * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        fun powerOfTwo(atLeast: Int): Int {
            var size = 1
            while (size < atLeast) size *= 2
            return size
        }
    }
}

/**
 * 頻域壓抑：推算的回音占比越大的頻率壓得越多。
 * 一次收任意長度，回傳已經算完的部分（會落後約 [HOP] 到 [SIZE] 個取樣），順序和長度最後都對得上。
 */
private class Suppressor(private val strength: Double, private val floor: Double) {
    private val window = DoubleArray(SIZE) { sqrt(0.5 - 0.5 * cos(2 * PI * it / SIZE)) }
    private val fft = Fft(SIZE)
    private val input = DoubleArray(SIZE)
    private val estimate = DoubleArray(SIZE)
    private val mix = DoubleArray(SIZE)

    /** 開頭先墊零，第一個取樣才會被完整的幾個視窗蓋到 */
    private var filled = SIZE - HOP
    private var skip = SIZE - HOP

    fun add(rest: DoubleArray, echo: DoubleArray): DoubleArray {
        var out = DoubleArray(rest.size + SIZE)
        var count = 0
        for (i in rest.indices) {
            input[filled] = rest[i]
            estimate[filled] = echo[i]
            if (++filled < SIZE) continue
            frame()
            for (k in 0 until HOP) if (skip > 0) skip-- else out[count++] = mix[k]
            mix.copyInto(mix, 0, HOP, SIZE)
            mix.fill(0.0, SIZE - HOP, SIZE)
            input.copyInto(input, 0, HOP, SIZE)
            estimate.copyInto(estimate, 0, HOP, SIZE)
            filled = SIZE - HOP
        }
        return out.copyOf(count)
    }

    private fun frame() {
        val signal = Spectrum(SIZE)
        val echo = Spectrum(SIZE)
        for (i in 0 until SIZE) {
            signal.re[i] = input[i] * window[i]
            echo.re[i] = estimate[i] * window[i]
        }
        fft.forward(signal)
        fft.forward(echo)
        val half = SIZE / 2
        val power = DoubleArray(half + 1) { echo.re[it] * echo.re[it] + echo.im[it] * echo.im[it] }
        for (k in 0..half) {
            // 回音取鄰近幾格的最大值，容忍推算的頻率有一點誤差
            var around = 0.0
            for (j in maxOf(0, k - 2)..minOf(half, k + 2)) around = maxOf(around, power[j])
            val own = signal.re[k] * signal.re[k] + signal.im[k] * signal.im[k]
            val gain = maxOf(floor, 1 - strength * around / (own + 1e-9))
            signal.re[k] *= gain
            signal.im[k] *= gain
            if (k in 1 until half) {
                signal.re[SIZE - k] *= gain
                signal.im[SIZE - k] *= gain
            }
        }
        fft.inverse(signal)
        // 四個重疊的視窗平方加起來是 2
        for (i in 0 until SIZE) mix[i] += signal.re[i] * window[i] / 2
    }

    private companion object {
        const val SIZE = 2048
        const val HOP = 512
    }
}

/** 四階 Butterworth 高通，狀態跨區塊保留。 */
private class HighPass(hz: Double, sampleRate: Int) {
    private class Section(hz: Double, sampleRate: Int, q: Double) {
        private val w = 2 * PI * hz / sampleRate
        private val a0 = 1 + sin(w) / (2 * q)
        private val b0 = (1 + cos(w)) / 2 / a0
        private val a1 = -2 * cos(w) / a0
        private val a2 = (1 - sin(w) / (2 * q)) / a0
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun apply(x: Double): Double {
            val y = b0 * x - 2 * b0 * x1 + b0 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            return y
        }
    }

    private val first = Section(hz, sampleRate, 0.5412)
    private val second = Section(hz, sampleRate, 1.3066)

    fun apply(samples: DoubleArray) {
        for (i in samples.indices) samples[i] = second.apply(first.apply(samples[i]))
    }
}

/** 會自己長大的 16-bit 緩衝區。 */
private class Samples {
    private var data = ShortArray(1 shl 16)
    var size = 0
        private set

    operator fun get(index: Int): Short = data[index]

    fun add(samples: ShortArray, count: Int) {
        if (size + count > data.size) data = data.copyOf(maxOf(data.size * 2, size + count))
        samples.copyInto(data, size, 0, count)
        size += count
    }

    fun copy(from: Int, to: Int): ShortArray = ShortArray(to - from).also {
        if (from < size) data.copyInto(it, 0, from, minOf(to, size))
    }

    fun drop(count: Int) {
        data.copyInto(data, 0, count, size)
        size -= count
    }

    fun clear() {
        size = 0
    }
}

private class Spectrum(size: Int) {
    val re = DoubleArray(size)
    val im = DoubleArray(size)

    fun load(samples: ShortArray, from: Int, to: Int): Spectrum {
        for (i in from until to) re[i - from] = samples[i].toDouble()
        return this
    }
}

/** 長度為 2 的次方的快速傅立葉轉換。 */
private class Fft(private val size: Int) {
    private val cosine = DoubleArray(size / 2) { cos(-2 * PI * it / size) }
    private val sine = DoubleArray(size / 2) { sin(-2 * PI * it / size) }

    fun forward(data: Spectrum) = run(data.re, data.im, 1.0)

    fun inverse(data: Spectrum) {
        run(data.re, data.im, -1.0)
        for (i in 0 until size) {
            data.re[i] /= size.toDouble()
            data.im[i] /= size.toDouble()
        }
    }

    private fun run(re: DoubleArray, im: DoubleArray, direction: Double) {
        var j = 0
        for (i in 1 until size) {
            var bit = size shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        var half = 1
        while (half < size) {
            val step = size / (half * 2)
            for (start in 0 until size step half * 2) {
                for (k in 0 until half) {
                    val wr = cosine[k * step]
                    val wi = sine[k * step] * direction
                    val a = start + k
                    val b = a + half
                    val tr = re[b] * wr - im[b] * wi
                    val ti = re[b] * wi + im[b] * wr
                    re[b] = re[a] - tr
                    im[b] = im[a] - ti
                    re[a] += tr
                    im[a] += ti
                }
            }
            half *= 2
        }
    }
}
