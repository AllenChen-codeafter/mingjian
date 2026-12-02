package com.dsh.musicplayer

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.io.File

/** Converts ExternalStorageProvider document IDs to real paths after a reinstall revokes SAF grants. */
internal object ExternalStorageMigration {
    fun fileUri(value: String?, primaryRoot: String): String? {
        val current = value?.takeIf { it.isNotBlank() } ?: return null
        val uri = runCatching { Uri.parse(current) }.getOrNull() ?: return null
        if (uri.scheme != "content") return null
        val segments = uri.pathSegments
        val isTreeRoot = segments.firstOrNull() == "tree" && segments.size == 2
        val documentId = runCatching {
            if (isTreeRoot) {
                DocumentsContract.getTreeDocumentId(uri)
            } else {
                DocumentsContract.getDocumentId(uri)
            }
        }.getOrNull() ?: return null
        val path = absolutePathFromDocumentId(Uri.decode(documentId), primaryRoot) ?: return null
        val file = File(path)
        if (!file.exists()) return null
        return Uri.fromFile(file).toString()
    }

    /**
     * Huawei Downloads provider exposes MediaStore IDs as msd:<directory> / msf:<file>.
     * After reinstall those SAF grants are gone, but READ_EXTERNAL_STORAGE still allows the
     * corresponding MediaStore file URI.
     */
    fun mediaStoreUri(resolver: ContentResolver, value: String?): String? {
        val current = value?.takeIf { it.isNotBlank() } ?: return null
        val uri = runCatching { Uri.parse(current) }.getOrNull() ?: return null
        if (uri.scheme != "content") return null
        val segments = uri.pathSegments
        val isTreeRoot = segments.firstOrNull() == "tree" && segments.size == 2
        val documentId = runCatching {
            if (isTreeRoot) {
                DocumentsContract.getTreeDocumentId(uri)
            } else {
                DocumentsContract.getDocumentId(uri)
            }
        }.getOrNull() ?: return null
        val id = mediaStoreFileId(Uri.decode(documentId)) ?: return null
        val mediaUri = ContentUris.withAppendedId(MediaStore.Files.getContentUri("external"), id)
        val exists = runCatching {
            resolver.query(
                mediaUri,
                arrayOf(MediaStore.Files.FileColumns._ID),
                null,
                null,
                null,
            )?.use { it.moveToFirst() } == true
        }.getOrDefault(false)
        return if (exists) mediaUri.toString() else null
    }
}

internal fun mediaStoreFileId(documentId: String): Long? {
    val normalized = documentId.trim()
    if (!normalized.startsWith("msf:") && !normalized.startsWith("msd:")) return null
    return normalized.substringAfter(':').toLongOrNull()
}

internal fun absolutePathFromDocumentId(documentId: String, primaryRoot: String): String? {
    val normalized = documentId.trim().replace('\\', '/')
    if (normalized.isEmpty()) return null
    if (normalized.startsWith("/")) return normalized
    val primaryMarker = "/storage/emulated/0/"
    val markerIndex = normalized.indexOf(primaryMarker)
    if (markerIndex >= 0) return normalized.substring(markerIndex)
    if (normalized.startsWith("storage/emulated/0/")) return "/$normalized"

    val separator = normalized.indexOf(':')
    if (separator <= 0) return null
    val volume = normalized.substring(0, separator).substringAfterLast('/')
    val relative = normalized.substring(separator + 1).trimStart('/')
    val root = when (volume) {
        "primary" -> primaryRoot
        "home" -> File(primaryRoot, "Documents").absolutePath
        else -> return null
    }
    return if (relative.isEmpty()) root else File(root, relative).absolutePath
}
