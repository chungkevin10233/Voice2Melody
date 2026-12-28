package tw.edu.pu.csim.CHUNG.voice2melody.audio

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign
import kotlin.math.tanh

/** 人聲＋伴奏的 16-bit PCM 混音。試聽和存檔用同一套計算，聽到什麼就存什麼。 */
object Mixer {

    private const val KNEE = 0.8f

    /** 軟限幅：80% 以下原樣通過，超過的部分平滑壓縮，永遠不會破音。 */
    fun softLimit(value: Float): Float {
        val magnitude = abs(value)
        if (magnitude <= KNEE) return value
        val room = 1f - KNEE
        return sign(value) * (KNEE + room * tanh((magnitude - KNEE) / room))
    }

    /**
     * 手機錄音常常很小聲，播放和混音時把人聲放大到適當音量（最多 8 倍）。
     * 只影響播放和配樂版，原音檔完全不改。
     */
    fun vocalGain(vocal: ShortArray): Float {
        var peak = 0
        for (sample in vocal) peak = max(peak, abs(sample.toInt()))
        if (peak == 0) return 1f
        return (0.75f * Short.MAX_VALUE / peak).coerceIn(1f, 8f)
    }

    /** 把 [from] 開始的一段混進 [out]，回傳實際寫入的取樣數。 */
    fun mixInto(
        out: ShortArray,
        from: Int,
        vocal: ShortArray,
        vocalLevel: Float,
        backing: ShortArray?,
        backingLevel: Float,
    ): Int {
        val total = max(vocal.size, backing?.size ?: 0)
        val count = minOf(out.size, total - from).coerceAtLeast(0)
        for (i in 0 until count) {
            val index = from + i
            var value = 0f
            if (index < vocal.size) value += vocal[index] * vocalLevel
            if (backing != null && index < backing.size) value += backing[index] * backingLevel
            out[i] = (softLimit(value / 32768f) * Short.MAX_VALUE).toInt().toShort()
        }
        return count
    }

    /** 產生完整的混音結果。 */
    fun mix(vocal: ShortArray, vocalLevel: Float, backing: ShortArray, backingLevel: Float): ShortArray {
        val out = ShortArray(max(vocal.size, backing.size))
        mixInto(out, 0, vocal, vocalLevel, backing, backingLevel)
        return out
    }
}
