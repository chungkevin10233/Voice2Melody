package tw.edu.pu.csim.CHUNG.voice2melody.share

import org.junit.Assert.assertEquals
import org.junit.Test

class SongSharingTest {

    @Test
    fun fileNameKeepsTitleAndRemovesUnsafeCharacters() {
        assertEquals("12-23 02-31 的歌（配樂版）.wav", SongSharing.fileName("12/23 02:31 的歌", "配樂版"))
        assertEquals("..-..-x（原音）.wav", SongSharing.fileName("../../x", "原音"))
        assertEquals("我的歌（原音）.wav", SongSharing.fileName("   ", "原音"))
    }
}
