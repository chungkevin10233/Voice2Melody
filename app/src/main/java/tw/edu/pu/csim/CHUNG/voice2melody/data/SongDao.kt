package tw.edu.pu.csim.CHUNG.voice2melody.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {
    /** 新的歌排在最前面；資料一有變動，Flow 會自動送出新清單。 */
    @Query("SELECT * FROM songs ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<Song>>

    @Insert
    suspend fun insert(song: Song): Long
}
