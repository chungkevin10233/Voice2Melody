package tw.edu.pu.csim.CHUNG.voice2melody.audio

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** 單聲道 16-bit PCM 的標準 WAV 檔。 */
object WavFile {

    fun header(sampleCount: Int, sampleRate: Int): ByteArray {
        val dataSize = sampleCount * 2
        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + dataSize).put("WAVE".toByteArray())
            .put("fmt ".toByteArray()).putInt(16)
            .putShort(1) // PCM
            .putShort(1) // 單聲道
            .putInt(sampleRate)
            .putInt(sampleRate * 2) // 每秒位元組數
            .putShort(2) // 每個取樣框位元組數
            .putShort(16) // 位元深度
            .put("data".toByteArray()).putInt(dataSize)
            .array()
    }

    /** 先寫到暫存檔再改名，寫到一半失敗時不會留下壞掉的檔案。 */
    fun write(file: File, samples: ShortArray, sampleRate: Int) {
        file.parentFile?.mkdirs()
        val temp = File(file.path + ".tmp")
        temp.outputStream().buffered().use { out ->
            out.write(header(samples.size, sampleRate))
            val chunk = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN)
            for (sample in samples) {
                chunk.putShort(sample)
                if (!chunk.hasRemaining()) {
                    out.write(chunk.array())
                    chunk.clear()
                }
            }
            out.write(chunk.array(), 0, chunk.position())
        }
        if (!temp.renameTo(file)) throw IOException("無法寫入 ${file.name}")
    }
}
