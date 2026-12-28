package tw.edu.pu.csim.CHUNG.voice2melody.audio

import kotlin.math.ceil

/**
 * YIN 音高偵測（de Cheveigné & Kawahara, 2002）。只接受人聲範圍 80–1000 Hz。
 *
 * 做法：把訊號往後平移 tau 個取樣後跟自己相減，差異最小的 tau 就是一個週期。
 */
class YinPitchDetector(
    private val sampleRate: Int,
    private val windowSize: Int = 1024,
    private val threshold: Float = 0.15f,
) {
    private val tauMin = sampleRate / MAX_HZ.toInt()
    private val tauMax = ceil(sampleRate / MIN_HZ).toInt()
    private val diff = FloatArray(tauMax + 2)

    /** 分析一次需要的取樣數。 */
    val frameLength: Int = windowSize + tauMax + 1

    /** 回傳 [offset] 開始這一格的基頻（Hz）；沒有清楚音高時回傳 null。 */
    fun detect(samples: FloatArray, offset: Int): Float? {
        if (offset < 0 || offset + frameLength > samples.size) return null

        // 1. 差異函數  2. 累積平均正規化（避免 tau 很小時誤判）
        diff[0] = 1f
        var runningSum = 0f
        for (tau in 1..tauMax + 1) {
            var sum = 0f
            for (j in 0 until windowSize) {
                val d = samples[offset + j] - samples[offset + j + tau]
                sum += d * d
            }
            runningSum += sum
            diff[tau] = if (runningSum > 0f) sum * tau / runningSum else 1f
        }

        // 3. 取第一個低於門檻的谷底
        var best = -1
        var tau = tauMin
        while (tau <= tauMax) {
            if (diff[tau] < threshold) {
                while (tau + 1 <= tauMax && diff[tau + 1] < diff[tau]) tau++
                best = tau
                break
            }
            tau++
        }
        if (best < 0) {
            var min = tauMin
            for (t in tauMin..tauMax) if (diff[t] < diff[min]) min = t
            if (diff[min] > UNVOICED) return null
            best = min
        }

        // 4. 拋物線內插，讓週期精確到小數
        val left = diff[best - 1]
        val mid = diff[best]
        val right = diff[best + 1]
        val denominator = left - 2 * mid + right
        val shift = if (denominator != 0f) 0.5f * (left - right) / denominator else 0f
        val hz = sampleRate / (best + shift.coerceIn(-1f, 1f))

        return hz.takeIf { it >= MIN_HZ && it <= MAX_HZ }
    }

    companion object {
        const val MIN_HZ = 80f
        const val MAX_HZ = 1000f
        private const val UNVOICED = 0.35f
    }
}
