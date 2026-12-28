package tw.edu.pu.csim.CHUNG.voice2melody.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File

/** 用系統的分享選單把歌交給使用者選的 App；App 本身沒有網路權限。 */
object SongSharing {

    /** 對方看到的檔名：歌名加版本，去掉檔名不能用的字元。 */
    fun fileName(title: String, version: String): String {
        val safe = title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "-").trim().ifEmpty { "我的歌" }
        return "$safe（$version）.wav"
    }

    fun share(context: Context, file: File, name: String): Boolean = try {
        // 只開放這一個檔案的讀取權，不暴露實際路徑
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file, name)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, name)
            clipData = ClipData.newUri(context.contentResolver, name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "分享歌曲"))
        true
    } catch (e: Exception) {
        Log.e("SongSharing", "無法分享", e)
        false
    }
}
