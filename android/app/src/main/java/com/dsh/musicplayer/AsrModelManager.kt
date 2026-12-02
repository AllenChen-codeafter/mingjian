package com.dsh.musicplayer

import android.content.Context
import android.content.res.AssetManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal enum class AsrModelStatus {
    NOT_DOWNLOADED,
    DOWNLOADING,
    READY,
    ERROR,
}

internal data class AsrModelUiState(
    val status: AsrModelStatus = AsrModelStatus.NOT_DOWNLOADED,
    val progress: Float = 0f,
    val message: String = "尚未下载本机识别模型",
    val bundled: Boolean = false,
)

internal sealed interface AsrModelLocation {
    data class Bundled(val assetManager: AssetManager, val directory: String) : AsrModelLocation
    data class Files(val directory: File) : AsrModelLocation
}

private data class ModelFile(
    val name: String,
    val expectedBytes: Long,
    val expectedSha256: String?,
    val expectedGitBlob: String?,
)

/** Reads the bundled model directly from assets; downloaded files remain a source-build fallback. */
internal class AsrModelManager(context: Context) {
    private val appContext = context.applicationContext
    private val parent = File(appContext.filesDir, "asr-models")
    private val modelDir = File(parent, MODEL_DIRECTORY)
    private val stagingDir = File(parent, "$MODEL_DIRECTORY.staging")
    private val downloadMutex = Mutex()
    private val bundledReady by lazy { inspectBundledModel() }
    private val mutableState = MutableStateFlow(inspectState())
    val state: StateFlow<AsrModelUiState> = mutableState.asStateFlow()

    fun readyLocation(): AsrModelLocation? = when {
        bundledReady -> AsrModelLocation.Bundled(appContext.assets, ASSET_DIRECTORY)
        isReady(modelDir) -> AsrModelLocation.Files(modelDir)
        else -> null
    }

    fun refresh() {
        mutableState.value = inspectState()
    }

    suspend fun download() = withContext(Dispatchers.IO) {
        downloadMutex.withLock {
            if (bundledReady || isReady(modelDir)) {
                mutableState.value = inspectState()
                return@withLock
            }
            mutableState.value = AsrModelUiState(AsrModelStatus.DOWNLOADING, 0f, "正在获取官方模型清单…")
            try {
                val files = fetchModelManifest()
                val totalBytes = files.sumOf { it.expectedBytes }
                parent.mkdirs()
                stagingDir.deleteRecursively()
                stagingDir.mkdirs()
                if (parent.usableSpace < totalBytes * 2 + 40L * 1024 * 1024) {
                    throw IllegalStateException("可用存储不足，请预留模型两倍以上的空间")
                }
                var downloadedBefore = 0L
                files.forEachIndexed { index, file ->
                    downloadFile(file, index, downloadedBefore, totalBytes)
                    downloadedBefore += file.expectedBytes
                }
                if (!isReady(stagingDir)) throw IllegalStateException("模型文件不完整，请重新下载")
                modelDir.deleteRecursively()
                if (!stagingDir.renameTo(modelDir)) throw IllegalStateException("无法完成模型安装")
                mutableState.value = inspectState()
            } catch (cancelled: CancellationException) {
                stagingDir.deleteRecursively()
                mutableState.value = inspectState()
                throw cancelled
            } catch (error: Exception) {
                stagingDir.deleteRecursively()
                mutableState.value = AsrModelUiState(
                    AsrModelStatus.ERROR,
                    0f,
                    "模型准备失败：${error.message ?: error.javaClass.simpleName}",
                )
            }
        }
    }

    suspend fun delete() = withContext(Dispatchers.IO) {
        downloadMutex.withLock {
            modelDir.deleteRecursively()
            stagingDir.deleteRecursively()
            mutableState.value = inspectState()
        }
    }

    private fun inspectState(): AsrModelUiState {
        return when {
            bundledReady -> AsrModelUiState(
                AsrModelStatus.READY,
                1f,
                "small 中英流式模型已随 App 内置，无需下载",
                bundled = true,
            )
            isReady(modelDir) -> AsrModelUiState(AsrModelStatus.READY, 1f, "small 中英流式模型已就绪")
            else -> AsrModelUiState()
        }
    }

    private fun inspectBundledModel(): Boolean = runCatching {
        EXPECTED_FILE_NAMES.all { name ->
            appContext.assets.open("$ASSET_DIRECTORY/$name").use { input -> input.read() >= 0 }
        }
    }.getOrDefault(false)

    private fun isReady(directory: File): Boolean {
        return directory.isDirectory && EXPECTED_FILE_NAMES.all { name ->
            val file = File(directory, name)
            file.isFile && file.length() > if (name.endsWith(".onnx")) 1024L * 1024 else 1024L
        }
    }

    private fun fetchModelManifest(): List<ModelFile> {
        val connection = httpsConnection(MODEL_MANIFEST_URL)
        val raw = try {
            connection.inputStream.buffered().use { input -> readLimited(input, 4L * 1024 * 1024) }
        } finally {
            connection.disconnect()
        }
        val siblings = JSONObject(raw.toString(Charsets.UTF_8)).getJSONArray("siblings")
        val entries = buildMap<String, JSONObject> {
            for (index in 0 until siblings.length()) {
                val item = siblings.getJSONObject(index)
                val name = item.optString("rfilename")
                if (name in EXPECTED_FILE_NAMES) put(name, item)
            }
        }
        val files = EXPECTED_FILE_NAMES.map { name ->
            val item = entries[name] ?: throw IllegalStateException("官方清单缺少 $name")
            val size = item.optLong("size", 0L)
            if (size <= 0L || size > MAX_MODEL_FILE_BYTES) throw IllegalStateException("$name 的清单大小异常")
            val lfs = item.optJSONObject("lfs")
            val sha256 = lfs?.optString("oid")?.takeIf { it.matches(Regex("[0-9a-fA-F]{64}")) }
            val gitBlob = if (lfs == null) {
                item.optString("blobId").takeIf { it.matches(Regex("[0-9a-fA-F]{40}")) }
            } else {
                null
            }
            if (sha256 == null && gitBlob == null) throw IllegalStateException("$name 缺少完整性校验值")
            ModelFile(name, size, sha256, gitBlob)
        }
        val total = files.sumOf { it.expectedBytes }
        if (total !in 30L * 1024 * 1024..150L * 1024 * 1024) {
            throw IllegalStateException("模型总大小与 small 模型不符")
        }
        return files
    }

    private fun downloadFile(model: ModelFile, index: Int, downloadedBefore: Long, totalBytes: Long) {
        val connection = httpsConnection("$MODEL_BASE_URL/${model.name}")
        val target = File(stagingDir, model.name)
        try {
            connection.inputStream.buffered().use { input ->
                FileOutputStream(target).buffered().use { output ->
                    val algorithm = if (model.expectedSha256 != null) "SHA-256" else "SHA-1"
                    val digest = MessageDigest.getInstance(algorithm)
                    if (model.expectedGitBlob != null) {
                        digest.update("blob ${model.expectedBytes}\u0000".toByteArray(Charsets.US_ASCII))
                    }
                    val buffer = ByteArray(64 * 1024)
                    var fileBytes = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        fileBytes += count
                        if (fileBytes > model.expectedBytes) throw IllegalStateException("${model.name} 大小异常")
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        val overallBytes = downloadedBefore + fileBytes
                        mutableState.value = AsrModelUiState(
                            AsrModelStatus.DOWNLOADING,
                            (overallBytes.toFloat() / totalBytes).coerceIn(0f, 0.99f),
                            "下载模型 ${index + 1}/4 · ${overallBytes / 1024 / 1024}/${totalBytes / 1024 / 1024}MB",
                        )
                    }
                    if (fileBytes != model.expectedBytes) throw IllegalStateException("${model.name} 下载不完整")
                    val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                    val expectedHash = model.expectedSha256 ?: model.expectedGitBlob.orEmpty()
                    if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                        throw IllegalStateException("${model.name} 完整性校验失败")
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun httpsConnection(url: String): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 45_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "MingJian-Local-ASR/1.0")
        }
    }

    private fun readLimited(input: java.io.InputStream, limit: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (output.size() + count > limit) throw IllegalStateException("模型清单过大")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    companion object {
        private const val ASSET_DIRECTORY = "asr"
        private const val MODEL_DIRECTORY = "sherpa-onnx-streaming-zipformer-small-bilingual-zh-en-2023-02-16"
        private const val MODEL_BASE_URL = "https://huggingface.co/csukuangfj/$MODEL_DIRECTORY/resolve/main"
        private const val MODEL_MANIFEST_URL = "https://huggingface.co/api/models/csukuangfj/$MODEL_DIRECTORY?blobs=true"
        private const val MAX_MODEL_FILE_BYTES = 150L * 1024 * 1024
        private val EXPECTED_FILE_NAMES = listOf(
            "encoder-epoch-99-avg-1.int8.onnx",
            "decoder-epoch-99-avg-1.onnx",
            "joiner-epoch-99-avg-1.int8.onnx",
            "tokens.txt",
        )
    }
}
