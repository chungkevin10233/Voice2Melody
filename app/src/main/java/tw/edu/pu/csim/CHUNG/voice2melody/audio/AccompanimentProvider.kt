package tw.edu.pu.csim.CHUNG.voice2melody.audio

import tw.edu.pu.csim.CHUNG.voice2melody.model.AccompanimentStyle
import tw.edu.pu.csim.CHUNG.voice2melody.model.SongAnalysis

/**
 * 伴奏來源。目前只有本機合成（[LocalSynthAccompanimentProvider]）；
 * 將來要串接雲端 AI，再實作一個 Provider 換上即可，所以宣告成 suspend。
 */
interface AccompanimentProvider {
    /** 回傳單聲道 16-bit PCM，第 0 個取樣對齊錄音的開頭。 */
    suspend fun generate(
        analysis: SongAnalysis,
        style: AccompanimentStyle,
        vocalLength: Int,
        sampleRate: Int,
    ): ShortArray
}
