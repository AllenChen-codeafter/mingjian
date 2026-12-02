package com.dsh.musicplayer

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

internal data class DirectoryImportResult(
    val albums: List<CueAlbum>,
    val failures: List<String>,
    val warnings: List<String> = emptyList(),
    val audioFiles: List<DirectoryAudioFile>,
    val lyricsFiles: List<DirectoryLyricsFile>,
    val directoryName: String,
    val coverUri: String?,
)

internal data class DirectoryPreview(
    val name: String,
    val coverUri: String?,
    val hasCue: Boolean,
    val cueArtist: String = "",
    val cueTracks: List<CueTrack> = emptyList(),
)

data class DirectoryAudioFile(
    val uri: Uri,
    val name: String,
)

internal data class DirectoryLyricsFile(
    val uri: Uri,
    val name: String,
)

internal class CueImporter(context: Context) {
    private val appContext = context.applicationContext
    private val resolver = context.applicationContext.contentResolver

    fun importDirectory(
        directoryUri: Uri,
        onCueAlbumDiscovered: (CueAlbum) -> Unit = {},
        onCueAlbumReady: (CueAlbum) -> Unit = {},
    ): DirectoryImportResult {
        try {
            resolver.takePersistableUriPermission(
                directoryUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // 当前授权仍可导入；不支持长期授权的 provider 在重启后可能需要重新选择目录。
        }

        val documents = listDirectory(directoryUri)
        val directoryName = readDirectoryName(directoryUri)
        val cueFiles = documents.filter { it.name.endsWith(".cue", ignoreCase = true) }
        val albums = mutableListOf<CueAlbum>()
        val failures = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val matchedCueSourceUris = mutableSetOf<String>()
        cueFiles.forEach { cueFile ->
            try {
                val parsed = CueParser.parse(readCueText(cueFile.uri))
                val coverUri = chooseCover(documents)?.uri?.toString()
                val declaredTracks = parsed.tracks.mapIndexed { index, track ->
                    CueTrack(
                        number = track.number,
                        title = track.title,
                        performer = track.performer,
                        startMs = track.startMs,
                        endMs = parsed.tracks.getOrNull(index + 1)?.startMs,
                    )
                }
                val albumId = "cue-" + sha256(cueFile.uri.toString()).take(32)
                val title = resolveDirectoryAlbumName(parsed.title, directoryName)
                onCueAlbumDiscovered(
                    CueAlbum(
                        id = albumId,
                        title = title,
                        artist = parsed.artist,
                        directoryUri = directoryUri.toString(),
                        cueUri = cueFile.uri.toString(),
                        audioUri = cueFile.uri.toString(),
                        coverUri = coverUri,
                        tracks = declaredTracks,
                    ),
                )
                val audio = resolveCueAudio(parsed.audioFileName, documents)
                matchedCueSourceUris += audio.sourceUri
                matchedCueSourceUris += relatedImageUris(parsed.audioFileName, documents)
                val audioDuration = readAudioDuration(audio.playbackUri)
                val tracks = CueDurationPolicy.playableTracks(declaredTracks, audioDuration)
                if (tracks.isEmpty()) {
                    throw CueParseException("CUE 声明了 ${declaredTracks.size} 首，但音频没有可播放区间")
                }
                if (tracks.size < declaredTracks.size) {
                    warnings += "${cueFile.name}：CUE 声明 ${declaredTracks.size} 首，" +
                        "音频时长只覆盖前 ${tracks.size} 首；请检查音频是否完整"
                }
                val album = CueAlbum(
                    id = albumId,
                    title = title,
                    artist = parsed.artist,
                    directoryUri = directoryUri.toString(),
                    cueUri = cueFile.uri.toString(),
                    audioUri = audio.playbackUri,
                    coverUri = coverUri,
                    tracks = tracks,
                )
                albums += album
                onCueAlbumReady(album)
            } catch (error: Exception) {
                failures += "${cueFile.name}：${error.message ?: "导入失败"}"
            }
        }

        val regularAudioFiles = documents.filter { document ->
            DirectoryImportPolicy.acceptsAudio(
                name = document.name,
                mimeType = document.mimeType,
                isMatchedCueImage = document.uri.toString() in matchedCueSourceUris,
            )
        }.map { DirectoryAudioFile(uri = it.uri, name = it.name) }
        val apeAudioFiles = documents.filter { document ->
            isApe(document) && document.uri.toString() !in matchedCueSourceUris
        }.mapNotNull { document ->
            try {
                DirectoryAudioFile(
                    uri = Uri.parse(
                        ApeTranscoder.ensureFlac(appContext, document.uri, document.cacheVersion()),
                    ),
                    name = document.name,
                )
            } catch (error: Exception) {
                failures += "${document.name}：${error.message ?: "APE 解码失败"}"
                null
            }
        }
        val audioFiles = (regularAudioFiles + apeAudioFiles).sortedBy { it.name.lowercase() }
        if (albums.isEmpty() && audioFiles.isEmpty()) {
            throw CueParseException(
                failures.firstOrNull() ?: "目录中未找到支持的音频或 CUE 文件",
            )
        }
        return DirectoryImportResult(
            albums = albums,
            failures = failures,
            warnings = warnings,
            audioFiles = audioFiles,
            lyricsFiles = findLyricsFiles(documents),
            directoryName = directoryName,
            coverUri = chooseCover(documents)?.uri?.toString(),
        )
    }

    internal fun listLyricsFiles(directoryUri: Uri): List<DirectoryLyricsFile> =
        findLyricsFiles(listDirectory(directoryUri))

    internal fun previewDirectory(directoryUri: Uri): DirectoryPreview {
        val documents = listDirectory(directoryUri)
        val cueFiles = documents.filter { it.name.endsWith(".cue", ignoreCase = true) }
        val firstCue = cueFiles.firstOrNull()?.let { cueFile ->
            runCatching {
                val parsed = CueParser.parse(readCueText(cueFile.uri))
                parsed.artist to parsed.tracks.map { track ->
                    CueTrack(
                        number = track.number,
                        title = track.title,
                        performer = track.performer,
                        startMs = track.startMs,
                        endMs = null,
                    )
                }
            }.getOrNull()
        }
        return DirectoryPreview(
            name = readDirectoryName(directoryUri),
            coverUri = chooseCover(documents)?.uri?.toString(),
            hasCue = cueFiles.isNotEmpty(),
            cueArtist = firstCue?.first.orEmpty(),
            cueTracks = firstCue?.second.orEmpty(),
        )
    }

    private fun findLyricsFiles(documents: List<DocumentEntry>): List<DirectoryLyricsFile> =
        documents.filter { it.name.endsWith(".lrc", ignoreCase = true) }
            .sortedBy { it.name.lowercase() }
            .map { DirectoryLyricsFile(uri = it.uri, name = it.name) }

    internal fun readDirectoryName(directoryUri: Uri): String = try {
        readDirectoryNameForMigration(directoryUri)
    } catch (_: Exception) {
        fallbackDirectoryName(directoryUri)
    }

    /** Migration must distinguish a missing album tag from a temporarily unreadable directory. */
    internal fun readDirectoryNameForMigration(directoryUri: Uri): String {
        val documentUri = directoryDocumentUri(directoryUri)
        val cursor = try {
            resolver.query(
                documentUri,
                arrayOf(
                    OpenableColumns.DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                ),
                null,
                null,
                null,
            )
        } catch (error: Exception) {
            throw CueParseException("暂时无法读取目录名：${error.message ?: "权限或文件提供者错误"}")
        }
        cursor?.use {
            if (it.moveToFirst()) {
                val displayColumn = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val idColumn = it.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val displayed = if (displayColumn >= 0) it.getString(displayColumn)?.trim() else null
                val fromId = if (idColumn >= 0) {
                    directoryNameFromDocumentId(it.getString(idColumn))
                } else {
                    null
                }
                return chooseDirectoryDisplayName(
                    displayedName = displayed,
                    documentIdName = fromId,
                    fallback = fallbackDirectoryName(directoryUri),
                )
            }
        } ?: throw CueParseException("暂时无法读取目录名：文件提供者无响应")
        return fallbackDirectoryName(directoryUri)
    }

    private fun directoryDocumentUri(directoryUri: Uri): Uri =
        if (directoryUri.pathSegments.firstOrNull() == "tree") {
            DocumentsContract.buildDocumentUriUsingTree(
                directoryUri,
                DocumentsContract.getTreeDocumentId(directoryUri),
            )
        } else {
            directoryUri
        }

    private fun directoryNameFromDocumentId(documentId: String?): String? =
        documentId
            ?.let(Uri::decode)
            ?.substringAfterLast('/')
            ?.substringAfterLast(':')
            ?.trim()
            ?.takeIf { it.isNotBlank() }

    private fun fallbackDirectoryName(directoryUri: Uri): String =
        directoryNameFromDocumentId(
            if (directoryUri.pathSegments.firstOrNull() == "tree") {
                DocumentsContract.getTreeDocumentId(directoryUri)
            } else {
                directoryUri.lastPathSegment
            },
        ) ?: "文件夹专辑"

    private fun listDirectory(directoryUri: Uri): List<DocumentEntry> {
        // DocumentsContract.isTreeUri 需要 API 24；tree 路径结构在 API 21 已用于 SAF。
        if (directoryUri.pathSegments.firstOrNull() != "tree") {
            throw CueParseException("请选择包含音乐或 CUE 专辑的目录")
        }
        val treeId = DocumentsContract.getTreeDocumentId(directoryUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(directoryUri, treeId)
        val result = mutableListOf<DocumentEntry>()
        try {
            resolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                    DocumentsContract.Document.COLUMN_SIZE,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modifiedColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val sizeColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                while (cursor.moveToNext()) {
                    val documentId = cursor.getString(idColumn) ?: continue
                    val name = cursor.getString(nameColumn) ?: continue
                    result += DocumentEntry(
                        uri = DocumentsContract.buildDocumentUriUsingTree(directoryUri, documentId),
                        name = name,
                        mimeType = cursor.getString(mimeColumn).orEmpty(),
                        lastModified = if (modifiedColumn >= 0 && !cursor.isNull(modifiedColumn)) {
                            cursor.getLong(modifiedColumn)
                        } else {
                            0L
                        },
                        size = if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) {
                            cursor.getLong(sizeColumn)
                        } else {
                            0L
                        },
                    )
                }
            } ?: throw CueParseException("无法读取所选目录")
        } catch (error: CueParseException) {
            throw error
        } catch (error: Exception) {
            throw CueParseException("无法读取目录：${error.message ?: "权限或文件提供者错误"}")
        }
        return result
    }

    private fun readAudioDuration(uriString: String): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(appContext, uri)
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun readCueText(uri: Uri): String {
        val bytes = try {
            resolver.openInputStream(uri)?.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_CUE_BYTES) throw CueParseException("CUE 文件超过 2 MiB")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            } ?: throw CueParseException("无法打开 CUE 文件")
        } catch (error: CueParseException) {
            throw error
        } catch (error: Exception) {
            throw CueParseException("读取 CUE 失败：${error.message ?: "未知错误"}")
        }

        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
        }
        return try {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            String(bytes, charset("GB18030"))
        }
    }

    private fun chooseCover(documents: List<DocumentEntry>): DocumentEntry? {
        val preferred = listOf("cover", "folder", "front", "album", "artwork")
        return documents.filter { document ->
            document.mimeType.startsWith("image/") || imageExtensions.any {
                document.name.endsWith(it, ignoreCase = true)
            }
        }.minByOrNull { document ->
            val baseName = document.name.substringBeforeLast('.').lowercase()
            val rank = preferred.indexOf(baseName).let { if (it < 0) preferred.size else it }
            "%03d:%s".format(rank, document.name.lowercase())
        }
    }

    private fun relatedImageUris(expected: String, documents: List<DocumentEntry>): Set<String> {
        val stem = CueFileMatcher.normalize(expected).substringBeforeLast('.', "")
        if (stem.isBlank()) return emptySet()
        return documents.filter { document ->
            (isApe(document) || isWav(document) || isFlac(document)) &&
                CueFileMatcher.normalize(document.name).substringBeforeLast('.', "") == stem
        }.mapTo(linkedSetOf()) { it.uri.toString() }
    }

    private fun resolveCueAudio(expected: String, documents: List<DocumentEntry>): CueAudioSource {
        val apeDocuments = documents.filter(::isApe)
        val waveDocuments = documents.filter(::isWav)
        val flacDocuments = documents.filter(::isFlac)

        if (isApeFileName(expected)) {
            CueFileMatcher.select(expected, apeDocuments) { it.name }?.let { document ->
                return CueAudioSource(
                    playbackUri = ApeTranscoder.ensureFlac(
                        appContext,
                        document.uri,
                        document.cacheVersion(),
                    ),
                    sourceUri = document.uri.toString(),
                )
            }
        } else if (isFlacFile(expected)) {
            CueFileMatcher.select(expected, flacDocuments) { it.name }?.let { document ->
                return CueAudioSource(
                    playbackUri = document.uri.toString(),
                    sourceUri = document.uri.toString(),
                )
            }
        }

        CueFileMatcher.select(expected, waveDocuments) { it.name }?.let { document ->
            return CueAudioSource(
                playbackUri = document.uri.toString(),
                sourceUri = document.uri.toString(),
            )
        }

        throw CueParseException(
            if (apeDocuments.isEmpty() && waveDocuments.isEmpty()) {
                "目录中没有 CUE 引用的 APE 或 WAV：$expected"
            } else {
                "找不到 CUE 引用的音频：$expected；" +
                    "目录有 ${apeDocuments.size} 个 APE、${waveDocuments.size} 个 WAV，无法自动判断"
            },
        )
    }

    private fun isApe(document: DocumentEntry): Boolean = isApeFileName(document.name)

    private fun isFlac(document: DocumentEntry): Boolean =
        isFlacFile(document.name) ||
            document.mimeType == "audio/flac" ||
            document.mimeType == "audio/x-flac"

    private fun isFlacFile(fileName: String): Boolean =
        fileName.endsWith(".flac", ignoreCase = true)

    private fun isWav(document: DocumentEntry): Boolean =
        document.name.endsWith(".wav", ignoreCase = true) ||
            document.name.endsWith(".wave", ignoreCase = true) ||
            document.mimeType in setOf("audio/wav", "audio/x-wav", "audio/wave", "audio/vnd.wave")

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun DocumentEntry.cacheVersion(): String = "$size:$lastModified"

    private data class CueAudioSource(
        val playbackUri: String,
        val sourceUri: String,
    )

    private data class DocumentEntry(
        val uri: Uri,
        val name: String,
        val mimeType: String,
        val lastModified: Long = 0L,
        val size: Long = 0L,
    )

    companion object {
        private const val MAX_CUE_BYTES = 2 * 1024 * 1024
        private val imageExtensions = listOf(".jpg", ".jpeg", ".png", ".webp")
    }
}
