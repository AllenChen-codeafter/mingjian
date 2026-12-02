package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

class WavMetadataReaderTest {
    @Test
    fun `ID3v2_3 支持 UTF16 与常见 GB18030 文本帧`() {
        val tag = id3(
            majorVersion = 3,
            frames = listOf(
                frame(3, "TIT2", byteArrayOf(1) + byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
                    "他一定很爱你".toByteArray(StandardCharsets.UTF_16LE)),
                frame(3, "TPE1", byteArrayOf(0) + "阿杜".toByteArray(charset("GB18030"))),
                frame(3, "TALB", byteArrayOf(0) + "天黑".toByteArray(charset("GB18030"))),
            ),
        )

        val metadata = WavMetadataReader.read(ByteArrayInputStream(wav(chunk("id3 ", tag))))

        assertEquals(WavMetadata("他一定很爱你", "阿杜", "天黑"), metadata)
    }

    @Test
    fun `ID3v2_4 支持 UTF8 UTF16BE 与 syncsafe 帧长度`() {
        val tag = id3(
            majorVersion = 4,
            frames = listOf(
                frame(4, "TIT2", byteArrayOf(3) + "Song 🎵".toByteArray(StandardCharsets.UTF_8)),
                frame(4, "TPE1", byteArrayOf(2) + "Artist".toByteArray(StandardCharsets.UTF_16BE)),
                frame(4, "TALB", byteArrayOf(3) + "Album".toByteArray(StandardCharsets.UTF_8)),
            ),
        )

        val metadata = WavMetadataReader.read(ByteArrayInputStream(wav(chunk("ID3 ", tag))))

        assertEquals(WavMetadata("Song 🎵", "Artist", "Album"), metadata)
    }

    @Test
    fun `RIFF LIST INFO 支持 UTF8 与 GB18030`() {
        val list = chunk(
            "LIST",
            "INFO".toByteArray(StandardCharsets.ISO_8859_1) +
                infoField("INAM", "歌名".toByteArray(StandardCharsets.UTF_8)) +
                infoField("IART", "歌手".toByteArray(charset("GB18030"))) +
                infoField("IPRD", "专辑".toByteArray(charset("GB18030"))),
        )

        val metadata = WavMetadataReader.read(ByteArrayInputStream(wav(list)))

        assertEquals(WavMetadata("歌名", "歌手", "专辑"), metadata)
    }

    @Test
    fun `ID3 有效字段优先于 INFO 且空字段可由 INFO 补齐`() {
        val tag = id3(
            4,
            listOf(frame(4, "TALB", byteArrayOf(3) + "ID3 Album".toByteArray())),
        )
        val info = chunk(
            "LIST",
            "INFO".toByteArray() +
                infoField("INAM", "Info Title".toByteArray()) +
                infoField("IART", "Info Artist".toByteArray()) +
                infoField("IPRD", "Info Album".toByteArray()),
        )

        val metadata = WavMetadataReader.read(ByteArrayInputStream(wav(chunk("id3 ", tag), info)))

        assertEquals(WavMetadata("Info Title", "Info Artist", "ID3 Album"), metadata)
    }

    @Test
    fun `奇数长度未知 chunk 的填充字节不会破坏后续 INFO`() {
        val info = chunk(
            "LIST",
            "INFO".toByteArray() + infoField("INAM", "After Padding".toByteArray()),
        )

        val metadata = WavMetadataReader.read(
            ByteArrayInputStream(wav(chunk("JUNK", byteArrayOf(1, 2, 3)), info)),
        )

        assertEquals("After Padding", metadata.title)
    }

    @Test
    fun `WAV 前导 ID3 后仍可继续读取 RIFF`() {
        val tag = id3(
            3,
            listOf(frame(3, "TPE1", byteArrayOf(3) + "Leading Artist".toByteArray())),
        )

        val tagOnly = WavMetadataReader.read(ByteArrayInputStream(tag))
        assertEquals("Leading Artist", tagOnly.artist)

        val metadata = WavMetadataReader.read(ByteArrayInputStream(tag + wav()))
        assertEquals("Leading Artist", metadata.artist)
    }

    @Test
    fun `大型 data chunk 只跳过不会按音频长度申请读取`() {
        val audio = ByteArray(1024 * 1024)
        val info = chunk(
            "LIST",
            "INFO".toByteArray() + infoField("INAM", "Streamed".toByteArray()),
        )
        val source = TrackingInputStream(wav(chunk("data", audio), info))

        val metadata = WavMetadataReader.read(source)

        assertEquals("Streamed", metadata.title)
        assertTrue("largest read request was ${source.maxReadRequest}", source.maxReadRequest <= 64 * 1024)
    }

    @Test
    fun `截断或非 WAV 输入安全返回而不读取整份输入`() {
        assertEquals(WavMetadata(), WavMetadataReader.read(ByteArrayInputStream("not a wav".toByteArray())))
        assertEquals(
            WavMetadata(),
            WavMetadataReader.read(ByteArrayInputStream("RIFF\u0004\u0000".toByteArray())),
        )
    }

    private fun wav(vararg chunks: ByteArray): ByteArray {
        val body = "WAVE".toByteArray() + chunks.fold(ByteArray(0)) { result, bytes -> result + bytes }
        return "RIFF".toByteArray() + littleEndian(body.size) + body
    }

    private fun chunk(id: String, payload: ByteArray = ByteArray(0)): ByteArray {
        val padding = if (payload.size and 1 == 0) ByteArray(0) else byteArrayOf(0)
        return id.toByteArray(StandardCharsets.ISO_8859_1) + littleEndian(payload.size) + payload + padding
    }

    private fun infoField(id: String, value: ByteArray): ByteArray =
        chunk(id, value + byteArrayOf(0))

    private fun id3(majorVersion: Int, frames: List<ByteArray>): ByteArray {
        val payload = frames.fold(ByteArray(0)) { result, bytes -> result + bytes }
        return "ID3".toByteArray() + byteArrayOf(majorVersion.toByte(), 0, 0) + syncSafe(payload.size) + payload
    }

    private fun frame(majorVersion: Int, id: String, payload: ByteArray): ByteArray {
        val size = if (majorVersion == 4) syncSafe(payload.size) else bigEndian(payload.size)
        return id.toByteArray() + size + byteArrayOf(0, 0) + payload
    }

    private fun littleEndian(value: Int) = byteArrayOf(
        value.toByte(),
        (value ushr 8).toByte(),
        (value ushr 16).toByte(),
        (value ushr 24).toByte(),
    )

    private fun bigEndian(value: Int) = byteArrayOf(
        (value ushr 24).toByte(),
        (value ushr 16).toByte(),
        (value ushr 8).toByte(),
        value.toByte(),
    )

    private fun syncSafe(value: Int) = byteArrayOf(
        ((value ushr 21) and 0x7F).toByte(),
        ((value ushr 14) and 0x7F).toByte(),
        ((value ushr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte(),
    )

    private class TrackingInputStream(bytes: ByteArray) : InputStream() {
        private val delegate = ByteArrayInputStream(bytes)
        var maxReadRequest = 0
            private set

        override fun read(): Int = delegate.read()

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            maxReadRequest = maxOf(maxReadRequest, length)
            return delegate.read(buffer, offset, length)
        }

        override fun skip(count: Long): Long = delegate.skip(count)
    }
}
