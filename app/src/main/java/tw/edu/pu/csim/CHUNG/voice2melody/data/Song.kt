package tw.edu.pu.csim.CHUNG.voice2melody.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 歌本裡的一首歌。音檔只存檔名（實際位置在 filesDir 底下），階段 2、3 才會有值。 */
@Entity(tableName = "songs")
data class Song(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long,
    val durationMs: Long,
    /** AccompanimentStyle 的名稱 */
    val style: String,
    /** Mood 的名稱 */
    val mood: String,
    val keyName: String,
    val bpm: Int,
    val chords: String,
    val vocalVolume: Float,
    val accompanimentVolume: Float,
    val originalFileName: String? = null,
    val mixedFileName: String? = null,
)
