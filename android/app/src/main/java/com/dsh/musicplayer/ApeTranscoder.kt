package com.dsh.musicplayer

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.OpenableColumns
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest

internal fun isApeFileName(fileName: String): Boolean =
    fileName.substringBefore('?').substringAfterLast('.', "").equals("ape", ignoreCase = true)

/** APE is not supported by Media3, so losslessly transcode it to a private FLAC cache once. */
internal object ApeTranscoder {
    private const val TAG = "MingJianApe"
    private const val CACHE_VERSION = 3
    private const val CACHE_DIR = "ape-flac-cache-v3"
    private val keyLocks = mutableMapOf<String, Any>()
    private var libraryLoaded = false

    @Volatile
    var progressListener: ((Int) -> Unit)? = null

    @Synchronized
    private fun ensureLibrary() {
        if (libraryLoaded) return
        try {
            System.loadLibrary("ape_transcoder")
            libraryLoaded = true
        } catch (error: UnsatisfiedLinkError) {
            throw IOException("APE 解码组件无法加载：${error.message ?: "原生库不兼容"}", error)
        }
    }

    @Synchronized
    private fun lockFor(key: String): Any = keyLocks.getOrPut(key) { Any() }

    fun cachedFile(context: Context, sourceUri: String, versionKey: String = ""): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$sourceUri|$versionKey|v$CACHE_VERSION".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(32)
        val directory = cacheDirectory(context)
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("无法创建 APE 缓存目录")
        }
        return File(directory, "$digest.flac")
    }


    private fun contentFingerprint(context: Context, uri: Uri, versionKey: String): String? {
        var name: String? = null
        var size = -1L
        if (uri.scheme == "file") {
            val file = uri.path?.let(::File)
            name = file?.name
            size = file?.length() ?: -1L
        } else {
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameColumn >= 0) name = cursor.getString(nameColumn)
                        if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) {
                            size = cursor.getLong(sizeColumn)
                        }
                    }
                }
            }
        }
        val safeName = name?.takeIf { it.isNotBlank() } ?: return null
        return MessageDigest.getInstance("SHA-256")
            .digest("$safeName|$size|$versionKey".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    private fun indexFile(context: Context): File = File(cacheDirectory(context), "cache-index.json")

    @Synchronized
    private fun recordIndex(context: Context, fingerprint: String, target: File) {
        runCatching {
            val file = indexFile(context)
            val root = if (file.isFile) {
                JSONObject(file.readText())
            } else {
                JSONObject()
            }
            root.put(fingerprint, target.name)
            file.writeText(root.toString())
        }
    }

    @Synchronized
    private fun indexedCacheFile(context: Context, fingerprint: String): File? = runCatching {
        val file = indexFile(context)
        if (!file.isFile) return@runCatching null
        val name = JSONObject(file.readText()).optString(fingerprint, "")
        if (name.isBlank()) return@runCatching null
        val cached = File(cacheDirectory(context), name)
        if (cached.isFile && cached.length() > 0L) cached else null
    }.getOrNull()

    fun cacheSizeBytes(context: Context): Long =
        cacheDirectories(context).sumOf { directory ->
            directory.listFiles()?.sumOf { it.length() } ?: 0L
        }

    fun clearCache(context: Context): Long {
        var freed = 0L
        cacheDirectories(context).forEach { directory ->
            directory.listFiles()?.forEach { file ->
                freed += file.length()
                file.delete()
            }
        }
        return freed
    }

    private fun cacheDirectories(context: Context): List<File> =
        listOf(cacheDirectory(context), File(context.filesDir, CACHE_DIR)).distinct()

    private fun cacheDirectory(context: Context): File {
        if (PublicStorageAccess.canUsePublicDocuments(context)) {
            val documents = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOCUMENTS,
            )
            val publicDirectory = File(documents, "MingJian/$CACHE_DIR")
            if (publicDirectory.isDirectory || publicDirectory.mkdirs()) {
                return publicDirectory
            }
        }
        return File(context.filesDir, CACHE_DIR)
    }

    fun ensureFlac(
        context: Context,
        uri: Uri,
        versionKey: String = "",
    ): String {
        ensureLibrary()
        val target = cachedFile(context, uri.toString(), versionKey)
        val fingerprint = contentFingerprint(context, uri, versionKey)
        if (target.isFile && target.length() > 0L) {
            fingerprint?.let { recordIndex(context, it, target) }
            return Uri.fromFile(target).toString()
        }
        fingerprint?.let { key ->
            indexedCacheFile(context, key)?.let { cached ->
                return Uri.fromFile(cached).toString()
            }
        }
        synchronized(lockFor(target.absolutePath)) {
            if (target.isFile && target.length() > 0L) {
                fingerprint?.let { recordIndex(context, it, target) }
                return Uri.fromFile(target).toString()
            }
            val previousPriority = Process.getThreadPriority(Process.myTid())
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                transcode(context.applicationContext, uri, target)
            } finally {
                Process.setThreadPriority(previousPriority)
            }
            if (!target.isFile || target.length() <= 0L) {
                target.delete()
                throw IOException("APE 解码结果为空")
            }
            fingerprint?.let { recordIndex(context, it, target) }
            return Uri.fromFile(target).toString()
        }
    }

    private fun transcode(context: Context, source: Uri, target: File) {
        val temporary = File(target.parentFile, "${target.name}.tmp")
        temporary.delete()
        var copiedSource: File? = null
        try {
            var result = when (source.scheme) {
                "file" -> {
                    val path = source.path ?: throw IOException("APE 文件路径无效")
                    nativeTranscode(path, temporary.absolutePath) { reportProgress(it) }
                }
                else -> {
                    val descriptor = context.contentResolver.openFileDescriptor(source, "r")
                        ?: throw IOException("无法读取 APE 文件")
                    descriptor.use { open ->
                        nativeTranscode("/proc/self/fd/${open.fd}", temporary.absolutePath) {
                            reportProgress(it)
                        }
                    }
                }
            }
            if (result == 1 && source.scheme != "file") {
                temporary.delete()
                copiedSource = File(context.cacheDir, "ape-source-${temporary.nameWithoutExtension}.ape")
                context.contentResolver.openInputStream(source)?.use { input ->
                    copiedSource.outputStream().use { output -> input.copyTo(output, 1024 * 1024) }
                } ?: throw IOException("无法复制 APE 文件")
                result = nativeTranscode(copiedSource.absolutePath, temporary.absolutePath) {
                    reportProgress(it)
                }
            }
            if (result != 0) {
                Log.e(TAG, "APE transcode failed code=$result")
                throw IOException(transcodeError(result))
            }
            if (!temporary.isFile || temporary.length() <= 0L) {
                throw IOException("APE 解码结果为空")
            }
            if (!temporary.renameTo(target)) {
                temporary.copyTo(target, overwrite = true)
                temporary.delete()
            }
        } finally {
            temporary.delete()
            copiedSource?.delete()
        }
    }

    private fun transcodeError(code: Int): String = when (code) {
        1 -> "无法打开 APE 文件"
        2 -> "无法读取 APE 信息"
        3 -> "APE 中没有音频轨"
        4 -> "APK 缺少 APE 解码器"
        5 -> "APE 解码器初始化失败"
        6 -> "FLAC 编码器初始化失败"
        7 -> "无法创建无损缓存"
        8 -> "音频重采样失败"
        9 -> "APE 数据损坏或不受支持"
        else -> "APE 解码失败（$code）"
    }

    private fun reportProgress(percent: Int) {
        progressListener?.invoke(percent.coerceIn(0, 100))
    }

    private external fun nativeTranscode(
        inputPath: String,
        outputPath: String,
        progress: ((Int) -> Unit)?,
    ): Int
}
