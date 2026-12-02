package com.dsh.musicplayer

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns

private val externalAudioExtensions = setOf(
    "mp3", "wav", "wave", "ogg", "oga", "m4a", "aac", "flac",
    "opus", "webm", "3gp", "amr", "mka",
)

private fun externalAudioExtension(value: String?): String = value
    ?.substringBefore('?')
    ?.substringBefore('#')
    ?.substringAfterLast('.', "")
    ?.lowercase()
    .orEmpty()

private fun normalizedExternalAudioMime(value: String?): String = value
    ?.substringBefore(';')
    ?.trim()
    ?.lowercase()
    .orEmpty()

private fun isRejectedExternalAudioMime(value: String?): Boolean {
    val mime = normalizedExternalAudioMime(value)
    return "dsf" in mime || "dff" in mime || "dsd" in mime || "cue" in mime
}

private fun isRejectedExternalAudioName(value: String?): Boolean =
    externalAudioExtension(value) in setOf("dsf", "dff", "cue")

internal fun isSupportedExternalAudioMime(value: String?): Boolean {
    val mime = normalizedExternalAudioMime(value)
    if (isRejectedExternalAudioMime(mime)) return false
    return (mime.startsWith("audio/") && mime.length > "audio/".length) || mime in setOf(
        "application/ogg",
        "application/x-ogg",
        "application/x-flac",
        "application/x-matroska",
    )
}

/** Pure gate shared by cold/hot VIEW handling; HTTP radio URLs are deliberately excluded. */
internal fun isSupportedExternalAudioView(
    action: String?,
    scheme: String?,
    mimeType: String?,
    displayName: String?,
): Boolean = isSupportedExternalAudioView(
    action,
    scheme,
    listOf(mimeType),
    listOf(displayName),
)

/** Every provider/Intent signal is checked for rejection before any supported fallback. */
internal fun isSupportedExternalAudioView(
    action: String?,
    scheme: String?,
    mimeTypes: List<String?>,
    displayNames: List<String?>,
): Boolean {
    if (action != "android.intent.action.VIEW") return false
    if (scheme?.lowercase() !in setOf("content", "file")) return false
    if (mimeTypes.any(::isRejectedExternalAudioMime) ||
        displayNames.any(::isRejectedExternalAudioName)
    ) return false
    return mimeTypes.any(::isSupportedExternalAudioMime) || displayNames.any { name ->
        externalAudioExtension(name) in externalAudioExtensions
    }
}

/** Held by MusicViewModel so Activity recreation cannot reset request ordering. */
internal class ExternalAudioRequestGate {
    private var generation = 0L

    @Synchronized
    fun begin(): Long {
        generation++
        return generation
    }

    @Synchronized
    fun isLatest(token: Long): Boolean = token == generation
}

internal sealed interface ExternalAudioInspection {
    data class Ready(val uri: Uri) : ExternalAudioInspection
    data class Failure(val message: String) : ExternalAudioInspection
}

/** Validates only the current grant, then delegates metadata and decoder checks to MusicViewModel. */
internal class ExternalAudioOpen(context: Context) {
    private val applicationContext = context.applicationContext
    private val resolver = applicationContext.contentResolver

    fun inspect(intent: Intent): ExternalAudioInspection {
        val uri = intent.data
        if (intent.action != Intent.ACTION_VIEW || uri == null) {
            return ExternalAudioInspection.Failure("打开失败：没有提供本地音频")
        }
        val scheme = uri.scheme?.lowercase()
        if (scheme !in setOf(ContentResolver.SCHEME_CONTENT, ContentResolver.SCHEME_FILE)) {
            return ExternalAudioInspection.Failure("只支持打开设备上的音频，不支持网络电台地址")
        }
        val providerDisplayName = readDisplayName(uri)
        val resolvedType = try {
            resolver.getType(uri)
        } catch (_: Exception) {
            null
        }
        val supported = isSupportedExternalAudioView(
            action = intent.action,
            scheme = scheme,
            mimeTypes = listOf(intent.type, resolvedType),
            displayNames = listOf(providerDisplayName, uri.lastPathSegment, uri.path),
        )
        if (!supported) {
            return ExternalAudioInspection.Failure("打开失败：不是支持的音频格式，DSD/CUE 请使用其他导入方式")
        }
        val readable = try {
            resolver.openInputStream(uri)?.use { true } == true
        } catch (_: Exception) {
            false
        }
        if (!readable) {
            return ExternalAudioInspection.Failure("无法读取该音频：系统读取授权无效或文件已不可用")
        }
        if (scheme == ContentResolver.SCHEME_CONTENT &&
            intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0
        ) {
            try {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
                // A temporary/provider grant still permits this import and playback attempt.
            }
        }
        return ExternalAudioInspection.Ready(uri)
    }

    private fun readDisplayName(uri: Uri): String? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
        return try {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
