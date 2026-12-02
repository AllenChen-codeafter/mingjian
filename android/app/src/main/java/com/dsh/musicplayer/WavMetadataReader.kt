package com.dsh.musicplayer

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

internal data class WavMetadata(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
)

/** Streaming RIFF walker; only bounded metadata chunks, never the audio payload, are buffered. */
internal object WavMetadataReader {
    private const val MAX_ID3_BYTES = 16 * 1024 * 1024
    private const val MAX_INFO_BYTES = 2 * 1024 * 1024
    private const val MAX_TEXT_BYTES = 1024 * 1024
    private val gb18030 = charset("GB18030")

    @Throws(IOException::class)
    fun read(source: InputStream): WavMetadata {
        val input = if (source is BufferedInputStream) source else BufferedInputStream(source)
        var id3 = WavMetadata()
        var info = WavMetadata()
        var signature = readBytes(input, 4) ?: return WavMetadata()
        if (signature.copyOfRange(0, 3).text() == "ID3") {
            val rest = readBytes(input, 6) ?: return WavMetadata()
            val header = signature + rest
            val tagSize = syncSafeSize(header, 6) ?: return WavMetadata()
            if (tagSize <= MAX_ID3_BYTES) {
                val payload = readBytes(input, tagSize) ?: return WavMetadata()
                id3 = parseId3(payload, 0, payload.size, header[3].toInt(), header[5].toInt())
            } else if (!skipFully(input, tagSize.toLong())) {
                return WavMetadata()
            }
            if (header[3].toInt() == 4 && header[5].toInt() and 0x10 != 0 && !skipFully(input, 10)) {
                return id3
            }
            signature = readBytes(input, 4) ?: return id3
        }
        if (signature.text() != "RIFF") return id3
        val riffSize = readBytes(input, 4)?.let(::littleEndianLong) ?: return id3
        if (readBytes(input, 4)?.text() != "WAVE" || riffSize < 4L) return id3

        var remaining = riffSize - 4L
        while (remaining >= 8L) {
            val header = readBytes(input, 8) ?: break
            remaining -= 8L
            val chunkSize = littleEndianLong(header, 4)
            if (chunkSize > remaining) break
            val chunkId = header.copyOfRange(0, 4).text()
            val paddedSize = chunkSize + (chunkSize and 1L)
            when (chunkId) {
                "id3 ", "ID3 " -> {
                    if (chunkSize <= MAX_ID3_BYTES) {
                        val bytes = readBytes(input, chunkSize.toInt()) ?: break
                        id3 = merge(id3, parseId3Chunk(bytes))
                    } else if (!skipFully(input, chunkSize)) {
                        break
                    }
                }
                "LIST" -> {
                    if (chunkSize <= MAX_INFO_BYTES) {
                        val bytes = readBytes(input, chunkSize.toInt()) ?: break
                        info = merge(info, parseInfo(bytes))
                    } else if (!skipFully(input, chunkSize)) {
                        break
                    }
                }
                else -> if (!skipFully(input, chunkSize)) break
            }
            if (chunkSize and 1L != 0L && !skipFully(input, 1)) break
            remaining -= paddedSize
        }
        return merge(id3, info)
    }

    private fun parseId3Chunk(bytes: ByteArray): WavMetadata {
        if (bytes.size < 10 || bytes.copyOfRange(0, 3).text() != "ID3") return WavMetadata()
        val tagSize = syncSafeSize(bytes, 6) ?: return WavMetadata()
        if (tagSize > bytes.size - 10) return WavMetadata()
        return parseId3(bytes, 10, tagSize, bytes[3].toInt(), bytes[5].toInt())
    }

    private fun parseId3(
        source: ByteArray,
        sourceOffset: Int,
        sourceSize: Int,
        majorVersion: Int,
        flags: Int,
    ): WavMetadata {
        if (majorVersion !in 3..4 || sourceSize < 0 || sourceOffset + sourceSize > source.size) {
            return WavMetadata()
        }
        val globallyUnsynchronised = flags and 0x80 != 0
        val bytes = if (globallyUnsynchronised) {
            removeUnsynchronisation(source, sourceOffset, sourceSize)
        } else {
            source
        }
        var offset = if (globallyUnsynchronised) 0 else sourceOffset
        val limit = if (globallyUnsynchronised) bytes.size else sourceOffset + sourceSize
        if (flags and 0x40 != 0) {
            if (offset + 4 > limit) return WavMetadata()
            val extendedSize = if (majorVersion == 4) {
                syncSafeSize(bytes, offset) ?: return WavMetadata()
            } else {
                bigEndianLong(bytes, offset).toInt() + 4
            }
            if (extendedSize < 4 || extendedSize > limit - offset) return WavMetadata()
            offset += extendedSize
        }

        var result = WavMetadata()
        while (offset + 10 <= limit) {
            val frameId = bytes.copyOfRange(offset, offset + 4).text()
            if (frameId.all { it == '\u0000' }) break
            if (!frameId.all { it in 'A'..'Z' || it in '0'..'9' }) break
            val frameSize = if (majorVersion == 4) {
                syncSafeSize(bytes, offset + 4)?.toLong() ?: break
            } else {
                bigEndianLong(bytes, offset + 4)
            }
            val frameFlags = bytes[offset + 9].toInt() and 0xFF
            offset += 10
            if (frameSize < 0 || frameSize > limit - offset) break
            val size = frameSize.toInt()
            val compressedOrEncrypted = if (majorVersion == 4) {
                frameFlags and 0x0C != 0
            } else {
                frameFlags and 0xC0 != 0
            }
            if (!compressedOrEncrypted && frameId in setOf("TIT2", "TPE1", "TALB") &&
                size in 2..MAX_TEXT_BYTES
            ) {
                var dataOffset = offset
                var dataSize = size
                if (majorVersion == 4 && frameFlags and 0x01 != 0) {
                    dataOffset += 4
                    dataSize -= 4
                }
                if ((majorVersion == 3 && frameFlags and 0x20 != 0) ||
                    (majorVersion == 4 && frameFlags and 0x40 != 0)
                ) {
                    dataOffset += 1
                    dataSize -= 1
                }
                if (dataSize > 1 && dataOffset + dataSize <= limit) {
                    var textBytes = bytes.copyOfRange(dataOffset, dataOffset + dataSize)
                    if (!globallyUnsynchronised && majorVersion == 4 && frameFlags and 0x02 != 0) {
                        textBytes = removeUnsynchronisation(textBytes, 0, textBytes.size)
                    }
                    val value = decodeId3Text(textBytes)
                    result = when (frameId) {
                        "TIT2" -> result.copy(title = result.title ?: value)
                        "TPE1" -> result.copy(artist = result.artist ?: value)
                        "TALB" -> result.copy(album = result.album ?: value)
                        else -> result
                    }
                }
            }
            offset += size
        }
        return result
    }

    private fun parseInfo(bytes: ByteArray): WavMetadata {
        if (bytes.size < 4 || bytes.copyOfRange(0, 4).text() != "INFO") return WavMetadata()
        var result = WavMetadata()
        var offset = 4
        while (offset + 8 <= bytes.size) {
            val id = bytes.copyOfRange(offset, offset + 4).text()
            val size = littleEndianLong(bytes, offset + 4)
            offset += 8
            if (size > bytes.size - offset) break
            if (id in setOf("INAM", "IART", "IPRD") && size in 1L..MAX_TEXT_BYTES.toLong()) {
                val value = decodeInfoText(bytes.copyOfRange(offset, offset + size.toInt()))
                result = when (id) {
                    "INAM" -> result.copy(title = result.title ?: value)
                    "IART" -> result.copy(artist = result.artist ?: value)
                    "IPRD" -> result.copy(album = result.album ?: value)
                    else -> result
                }
            }
            offset += size.toInt() + (size.toInt() and 1)
        }
        return result
    }

    private fun decodeId3Text(bytes: ByteArray): String? {
        if (bytes.size < 2) return null
        val content = bytes.copyOfRange(1, bytes.size)
        return when (bytes[0].toInt() and 0xFF) {
            0 -> clean(decodeLegacy(content))
            1 -> clean(String(content, StandardCharsets.UTF_16))
            2 -> clean(String(content, StandardCharsets.UTF_16BE))
            3 -> clean(decodeStrict(content, StandardCharsets.UTF_8) ?: String(content, StandardCharsets.UTF_8))
            else -> null
        }
    }

    private fun decodeInfoText(bytes: ByteArray): String? {
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return clean(String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE))
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return clean(String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE))
        }
        return clean(decodeStrict(bytes, StandardCharsets.UTF_8)
            ?: decodeStrict(bytes, gb18030)
            ?: String(bytes, StandardCharsets.ISO_8859_1))
    }

    private fun decodeLegacy(bytes: ByteArray): String {
        if (bytes.all { it.toInt() and 0xFF < 0x80 }) return String(bytes, StandardCharsets.ISO_8859_1)
        decodeStrict(bytes, StandardCharsets.UTF_8)?.let { return it }
        val gb = decodeStrict(bytes, gb18030)
        if (gb != null && gb.any { it in '\u3400'..'\u9fff' }) return gb
        return String(bytes, StandardCharsets.ISO_8859_1)
    }

    private fun decodeStrict(bytes: ByteArray, charset: java.nio.charset.Charset): String? = try {
        charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (_: CharacterCodingException) {
        null
    }

    private fun clean(value: String): String? = value.substringBefore('\u0000').trim().takeIf { it.isNotEmpty() }

    private fun merge(primary: WavMetadata, secondary: WavMetadata) = WavMetadata(
        title = primary.title ?: secondary.title,
        artist = primary.artist ?: secondary.artist,
        album = primary.album ?: secondary.album,
    )

    private fun removeUnsynchronisation(bytes: ByteArray, offset: Int, size: Int): ByteArray {
        val output = ByteArray(size)
        var readIndex = offset
        var writeIndex = 0
        val limit = offset + size
        while (readIndex < limit) {
            val value = bytes[readIndex++]
            output[writeIndex++] = value
            if (value == 0xFF.toByte() && readIndex < limit && bytes[readIndex] == 0.toByte()) {
                readIndex++
            }
        }
        return output.copyOf(writeIndex)
    }

    private fun syncSafeSize(bytes: ByteArray, offset: Int): Int? {
        if (offset + 4 > bytes.size) return null
        var result = 0
        for (index in offset until offset + 4) {
            val value = bytes[index].toInt() and 0xFF
            if (value and 0x80 != 0) return null
            result = (result shl 7) or value
        }
        return result
    }

    private fun bigEndianLong(bytes: ByteArray, offset: Int): Long {
        var result = 0L
        for (index in offset until offset + 4) result = (result shl 8) or (bytes[index].toLong() and 0xFFL)
        return result
    }

    private fun littleEndianLong(bytes: ByteArray, offset: Int = 0): Long {
        var result = 0L
        for (index in offset + 3 downTo offset) result = (result shl 8) or (bytes[index].toLong() and 0xFFL)
        return result
    }

    private fun readBytes(input: InputStream, size: Int): ByteArray? {
        if (size < 0) return null
        val bytes = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val count = input.read(bytes, offset, size - offset)
            if (count < 0) return null
            if (count == 0) {
                val value = input.read()
                if (value < 0) return null
                bytes[offset++] = value.toByte()
            } else {
                offset += count
            }
        }
        return bytes
    }

    private fun skipFully(input: InputStream, size: Long): Boolean {
        var remaining = size
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                val count = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                if (count < 0) return false
                if (count == 0) {
                    if (input.read() < 0) return false
                    remaining--
                } else {
                    remaining -= count
                }
            }
        }
        return true
    }

    private fun ByteArray.text(): String = String(this, StandardCharsets.ISO_8859_1)
}
