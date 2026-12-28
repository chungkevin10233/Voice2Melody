package tw.edu.pu.csim.CHUNG.voice2melody.audio

/** 問不到時間戳時，假設聲音「播出去再錄回來」大約差這麼久。 */
private const val DEFAULT_DELAY_SEC = 0.15

/**
 * 錄音比伴奏早開始，加上播放延遲，歌聲會落後伴奏。
 * 依兩邊第 0 個取樣的實際時間裁掉開頭（或補靜音），讓回傳值的第 0 個取樣對齊伴奏的開頭。
 */
fun alignToBacking(vocal: ShortArray, recordNanos: Long?, playNanos: Long?, sampleRate: Int): ShortArray {
    val delay = if (recordNanos != null && playNanos != null) {
        (playNanos - recordNanos) / 1e9
    } else {
        DEFAULT_DELAY_SEC
    }
    val shift = (delay.coerceIn(-0.2, 1.0) * sampleRate).toInt()
    return when {
        shift == 0 -> vocal
        shift > 0 -> if (shift >= vocal.size) ShortArray(0) else vocal.copyOfRange(shift, vocal.size)
        else -> ShortArray(vocal.size - shift).also { vocal.copyInto(it, -shift) }
    }
}
