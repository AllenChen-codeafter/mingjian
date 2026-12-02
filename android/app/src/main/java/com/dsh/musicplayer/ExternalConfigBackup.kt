package com.dsh.musicplayer

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal enum class ExternalBackupValueType(val wireName: String) {
    STRING("string"),
    BOOLEAN("boolean"),
    INT("int"),
    LONG("long"),
    FLOAT("float"),
    STRING_SET("string_set"),
    ;

    companion object {
        fun fromWireName(value: String): ExternalBackupValueType =
            entries.firstOrNull { it.wireName == value }
                ?: throw ExternalBackupException("未知配置类型：$value")
    }
}

/** A JSON preference value whose runtime representation has already been checked. */
internal data class ExternalBackupValue(
    val type: ExternalBackupValueType,
    val value: Any,
)

internal fun externalBackupValueOrNull(
    type: ExternalBackupValueType,
    value: Any?,
): ExternalBackupValue? {
    val checked: Any = when (type) {
        ExternalBackupValueType.STRING -> value as? String ?: return null
        ExternalBackupValueType.BOOLEAN -> value as? Boolean ?: return null
        ExternalBackupValueType.INT -> when (value) {
            is Int -> value
            is Long -> value.takeIf {
                it >= Int.MIN_VALUE.toLong() && it <= Int.MAX_VALUE.toLong()
            }?.toInt() ?: return null
            else -> return null
        }
        ExternalBackupValueType.LONG -> when (value) {
            is Int -> value.toLong()
            is Long -> value
            else -> return null
        }
        ExternalBackupValueType.FLOAT -> {
            if (value !is Float && value !is Double && value !is Int && value !is Long) return null
            (value as Number).toFloat().takeIf { it.isFinite() } ?: return null
        }
        ExternalBackupValueType.STRING_SET -> {
            val source = value as? Set<*> ?: return null
            if (source.size > ExternalConfigBackupPolicy.MAX_STRING_SET_VALUES) return null
            buildSet {
                source.forEach { add(it as? String ?: return null) }
            }
        }
    }
    return ExternalBackupValue(type, checked)
}

private fun meaningfulBackupContent(fileName: String, key: String, text: String?): Boolean {
    if (text.isNullOrEmpty() || text == "[]" || text == "{}") return false
    if (fileName == "music_player_library") {
        // These are migration metadata/defaults, not user library content.
        if (key == "active_playlist_id") return false
        if (key == "playlists_v2" && isDefaultEmptyPlaylistSnapshot(text)) return false
    }
    return true
}

internal fun isDefaultEmptyPlaylistSnapshot(text: String): Boolean {
    if (text.isBlank() || text == "[]") return true
    if (!text.contains("\"id\":\"playlist-default\"")) return false
    if (Regex("\"keys\"\\s*:\\s*\\[\\s*\"").containsMatchIn(text)) return false
    return Regex("\"id\"\\s*:").findAll(text).count() <= 1
}

internal fun shouldPreserveExternalBackupForRestore(
    backupExists: Boolean,
    snapshot: Map<String, Map<String, ExternalBackupValue>>,
): Boolean {
    if (!backupExists) return false
    // ViewModel initialization may save []/{} and migration defaults on a fresh install.
    val containerFiles = setOf(
        "music_player_library",
        "music_player_album_customizations",
        "music_player_artist_customizations",
    )
    containerFiles.forEach { fileName ->
        val hasContent = snapshot[fileName].orEmpty().any { (key, value) ->
            val text = (value.value as? String)?.trim()
            meaningfulBackupContent(fileName, key, text)
        }
        if (hasContent) return false
    }
    // Any LRC entry is user configuration. Subtitle/migration defaults do not block recovery.
    return snapshot["synced_lyrics"].orEmpty().isEmpty()
}

internal fun externalAutoBackupEnabled(storedValue: Boolean?): Boolean = storedValue ?: true

internal fun canWriteExternalBackup(
    backupExists: Boolean,
    snapshot: Map<String, Map<String, ExternalBackupValue>>,
    manual: Boolean,
    overwriteConfirmed: Boolean,
): Boolean = !shouldPreserveExternalBackupForRestore(backupExists, snapshot) ||
    (manual && overwriteConfirmed)

internal data class ExternalBackupFilePolicy(
    val name: String,
    val keys: Map<String, ExternalBackupValueType> = emptyMap(),
    val dynamicKeyType: ExternalBackupValueType? = null,
) {
    fun typeFor(key: String): ExternalBackupValueType? = keys[key] ?: dynamicKeyType
}

/** The only preference files and keys that may leave app-private storage. */
internal object ExternalConfigBackupPolicy {
    const val MAX_BACKUP_BYTES = 32 * 1024 * 1024
    const val MAX_VALUES_PER_FILE = 20_000
    const val MAX_TOTAL_VALUES = 30_000
    const val MAX_KEY_LENGTH = 512
    const val MAX_STRING_SET_VALUES = 4_096

    val files = listOf(
        ExternalBackupFilePolicy(
            name = "music_player_library",
            keys = mapOf(
                "tracks" to ExternalBackupValueType.STRING,
                "playlist_keys" to ExternalBackupValueType.STRING,
                "playlists_v2" to ExternalBackupValueType.STRING,
                "active_playlist_id" to ExternalBackupValueType.STRING,
                "stations" to ExternalBackupValueType.STRING,
                "cue_albums" to ExternalBackupValueType.STRING,
            ),
        ),
        ExternalBackupFilePolicy(
            name = "music_player_album_customizations",
            keys = mapOf("albums" to ExternalBackupValueType.STRING),
        ),
        ExternalBackupFilePolicy(
            name = "music_player_artist_customizations",
            keys = mapOf("artists" to ExternalBackupValueType.STRING),
        ),
        // LRC keys are media IDs; every value must still be a string.
        ExternalBackupFilePolicy(
            name = "synced_lyrics",
            dynamicKeyType = ExternalBackupValueType.STRING,
        ),
        ExternalBackupFilePolicy(
            name = "local_transcription",
            keys = mapOf("enabled" to ExternalBackupValueType.BOOLEAN),
        ),
        ExternalBackupFilePolicy(
            name = "metadata_migrations",
            keys = mapOf("directory_album_tags_v3" to ExternalBackupValueType.BOOLEAN),
        ),
    )

    fun typeFor(fileName: String, key: String): ExternalBackupValueType? =
        files.firstOrNull { it.name == fileName }?.typeFor(key)

    fun capture(
        preferences: Map<String, Map<String, Any?>>,
    ): Map<String, Map<String, ExternalBackupValue>> {
        var total = 0
        return files.associate { policy ->
            val source = preferences[policy.name].orEmpty()
            val result = linkedMapOf<String, ExternalBackupValue>()
            if (policy.dynamicKeyType == null) {
                policy.keys.forEach { (key, type) ->
                    val value = source[key] ?: return@forEach
                    externalBackupValueOrNull(type, value)?.let { result[key] = it }
                }
            } else {
                if (source.size > MAX_VALUES_PER_FILE) {
                    throw ExternalBackupException("${policy.name} 的配置项过多")
                }
                source.toSortedMap().forEach { (key, value) ->
                    if (key.length > MAX_KEY_LENGTH) {
                        throw ExternalBackupException("${policy.name} 含超长配置键")
                    }
                    val type = policy.typeFor(key) ?: return@forEach
                    externalBackupValueOrNull(type, value)?.let { result[key] = it }
                }
            }
            total += result.size
            if (total > MAX_TOTAL_VALUES) throw ExternalBackupException("配置项总数过多")
            policy.name to result.toMap()
        }
    }
}

/** Explicit type tags prevent JSONObject's coercing getters from changing preference types. */
internal object ExternalConfigBackupJson {
    private const val FORMAT = "mingjian-config"
    private const val VERSION = 1

    fun encode(
        snapshot: Map<String, Map<String, ExternalBackupValue>>,
        createdAtMs: Long,
    ): ByteArray {
        val filesJson = JSONObject()
        ExternalConfigBackupPolicy.files.forEach { policy ->
            val valuesJson = JSONObject()
            snapshot[policy.name].orEmpty().toSortedMap().forEach { (key, value) ->
                val jsonValue = when (value.type) {
                    ExternalBackupValueType.STRING_SET -> JSONArray(
                        (value.value as Set<*>).map { it as String }.sorted(),
                    )
                    else -> value.value
                }
                valuesJson.put(
                    key,
                    JSONObject()
                        .put("type", value.type.wireName)
                        .put("value", jsonValue),
                )
            }
            filesJson.put(policy.name, valuesJson)
        }
        val json = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("created_at", createdAtMs)
            .put("files", filesJson)
            .toString()
        val bytes = json.toByteArray(Charsets.UTF_8)
        if (bytes.size > ExternalConfigBackupPolicy.MAX_BACKUP_BYTES) {
            throw ExternalBackupException("配置备份超过 32 MiB，旧备份未被替换")
        }
        return bytes
    }

    fun decode(bytes: ByteArray): Map<String, Map<String, ExternalBackupValue>> {
        if (bytes.size > ExternalConfigBackupPolicy.MAX_BACKUP_BYTES) {
            throw ExternalBackupException("备份文件超过 32 MiB")
        }
        try {
            val root = JSONObject(String(bytes, Charsets.UTF_8))
            if (root.optString("format") != FORMAT || root.optInt("version", -1) != VERSION) {
                throw ExternalBackupException("备份格式或版本不受支持")
            }
            val filesJson = root.optJSONObject("files")
                ?: throw ExternalBackupException("备份缺少配置文件集合")
            var total = 0
            return ExternalConfigBackupPolicy.files.associate { policy ->
                val valuesJson = filesJson.optJSONObject(policy.name)
                    ?: throw ExternalBackupException("备份缺少 ${policy.name}")
                if (valuesJson.length() > ExternalConfigBackupPolicy.MAX_VALUES_PER_FILE) {
                    throw ExternalBackupException("${policy.name} 的配置项过多")
                }
                val result = linkedMapOf<String, ExternalBackupValue>()
                val keys = valuesJson.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key.length > ExternalConfigBackupPolicy.MAX_KEY_LENGTH) {
                        throw ExternalBackupException("备份含超长配置键")
                    }
                    val type = policy.typeFor(key) ?: continue
                    val entry = valuesJson.optJSONObject(key)
                        ?: throw ExternalBackupException("配置 $key 不是带类型的对象")
                    val entryType = ExternalBackupValueType.fromWireName(entry.optString("type"))
                    if (entryType != type || !entry.has("value") || entry.isNull("value")) {
                        throw ExternalBackupException("配置 $key 的类型不匹配")
                    }
                    val rawValue = if (type == ExternalBackupValueType.STRING_SET) {
                        val array = entry.optJSONArray("value")
                            ?: throw ExternalBackupException("配置 $key 不是字符串集合")
                        if (array.length() > ExternalConfigBackupPolicy.MAX_STRING_SET_VALUES) {
                            throw ExternalBackupException("配置 $key 的集合过大")
                        }
                        buildSet {
                            for (index in 0 until array.length()) {
                                add(array.opt(index) as? String
                                    ?: throw ExternalBackupException("配置 $key 含非字符串集合项"))
                            }
                        }
                    } else {
                        entry.opt("value")
                    }
                    val value = externalBackupValueOrNull(type, rawValue)
                        ?: throw ExternalBackupException("配置 $key 的值与类型不匹配")
                    result[key] = value
                    total++
                    if (total > ExternalConfigBackupPolicy.MAX_TOTAL_VALUES) {
                        throw ExternalBackupException("备份配置项总数过多")
                    }
                }
                policy.name to result.toMap()
            }
        } catch (error: JSONException) {
            throw ExternalBackupException("备份 JSON 无法解析", error)
        }
    }
}

internal class ExternalBackupException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

@RequiresApi(Build.VERSION_CODES.O)
internal fun writeExternalBackupAtomically(
    target: File,
    bytes: ByteArray,
    maxBytes: Int = ExternalConfigBackupPolicy.MAX_BACKUP_BYTES,
) {
    if (bytes.size > maxBytes) throw ExternalBackupException("备份超过大小限制")
    val directory = target.parentFile ?: throw IOException("备份没有父目录")
    if (!directory.isDirectory && !directory.mkdirs()) throw IOException("无法创建备份目录")
    val temporary = File(directory, "${target.name}.tmp")
    try {
        FileOutputStream(temporary, false).use { output ->
            output.write(bytes)
            output.flush()
            output.fd.sync()
        }
        if (target.isFile && target.length() > 0L) {
            val previous = File(directory, target.name.substringBeforeLast('.') + ".previous.json")
            runCatching {
                Files.copy(target.toPath(), previous.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
        // Same-directory rename is atomic; failure leaves the previous backup in place.
        Files.move(
            temporary.toPath(),
            target.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    } catch (error: Exception) {
        temporary.delete()
        throw error
    }
}

private fun readExternalBackupLimited(file: File): ByteArray {
    if (!file.isFile) throw ExternalBackupException("没有找到备份文件")
    if (file.length() > ExternalConfigBackupPolicy.MAX_BACKUP_BYTES) {
        throw ExternalBackupException("备份文件超过 32 MiB")
    }
    FileInputStream(file).use { input ->
        val output = ByteArrayOutputStream(file.length().toInt().coerceAtLeast(1024))
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > ExternalConfigBackupPolicy.MAX_BACKUP_BYTES) {
                throw ExternalBackupException("备份文件读取时超过 32 MiB")
            }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
}

internal data class ExternalConfigBackupUiState(
    val supported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
    val authorized: Boolean = false,
    val autoBackupEnabled: Boolean = false,
    val awaitingRestore: Boolean = false,
    val busy: Boolean = false,
    val message: String = "",
    val lastBackupAt: Long? = null,
)

/** Application-scoped so preference listeners remain active after leaving Settings. */
internal class ExternalConfigBackup private constructor(context: Context) {
    private val applicationContext = context.applicationContext
    private val ownPreferences = applicationContext.getSharedPreferences(
        "external_config_backup_state",
        Context.MODE_PRIVATE,
    )
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "MingJian-ConfigBackup")
    }
    private val operationLock = Any()
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        if (!restoring) scheduleAutomaticBackup()
    }
    private val automaticBackupRunnable = Runnable {
        if (isAutoBackupEnabled() && !isAwaitingRestore() && hasAllFilesAccess()) {
            enqueueBackup(manual = false)
        }
    }
    private val backupFile = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
        "MingJian/library-backup.json",
    )
    private val _state = MutableStateFlow(
        ExternalConfigBackupUiState(
            autoBackupEnabled = isAutoBackupEnabled(),
            awaitingRestore = isAwaitingRestore(),
            lastBackupAt = ownPreferences.getLong(KEY_LAST_BACKUP_AT, 0L).takeIf { it > 0L },
        ),
    )
    val state: StateFlow<ExternalConfigBackupUiState> = _state.asStateFlow()
    val relativePath = "Documents/MingJian/library-backup.json"
    val absolutePath: String get() = backupFile.absolutePath

    @Volatile private var pendingEnable = false
    @Volatile private var restoring = false
    @Volatile private var listenersRegistered = false
    private var operationBusy = false
    private var rerunBackup = false
    private var detectionPending = false

    fun refreshAccess() {
        val supported = isSupported()
        val authorized = supported && hasAllFilesAccess()
        if (!authorized) {
            pendingEnable = false
            stopPreferenceListeners()
        }
        if (authorized && pendingEnable) {
            pendingEnable = false
            enableAutoBackup()
            requestOldBackupDetection()
            return
        }
        val awaitingRestore = isAwaitingRestore()
        if (authorized && isAutoBackupEnabled() && !awaitingRestore) startPreferenceListeners()
        _state.update {
            it.copy(
                supported = supported,
                authorized = authorized,
                autoBackupEnabled = isAutoBackupEnabled(),
                awaitingRestore = awaitingRestore,
                message = when {
                    !supported -> "当前系统不支持公共目录自动备份"
                    !authorized -> "未获得公共存储访问权限；不会访问公共目录"
                    awaitingRestore -> "检测到旧备份，请先恢复；自动覆盖已暂停"
                    else -> it.message
                },
            )
        }
        if (authorized) requestOldBackupDetection()
    }

    private fun requestOldBackupDetection() {
        val knownOwnBackup = ownPreferences.getLong(KEY_LAST_BACKUP_AT, 0L) > 0L &&
            !isAwaitingRestore()
        if (!hasAllFilesAccess() || knownOwnBackup) {
            synchronized(operationLock) { detectionPending = false }
            return
        }
        val runNow = synchronized(operationLock) {
            if (operationBusy) {
                detectionPending = true
                false
            } else {
                operationBusy = true
                detectionPending = false
                true
            }
        }
        if (!runNow) return
        _state.update { it.copy(busy = true, message = "正在检测可恢复的旧备份…") }
        executor.execute {
            try {
                val current = captureCurrentPreferences()
                val shouldAwait = shouldPreserveExternalBackupForRestore(
                    backupExists = backupFile.isFile,
                    snapshot = current,
                )
                if (shouldAwait) {
                    ownPreferences.edit().putBoolean(KEY_AWAITING_RESTORE, true).apply()
                    stopPreferenceListeners()
                    mainHandler.removeCallbacks(automaticBackupRunnable)
                    _state.update {
                        it.copy(
                            awaitingRestore = true,
                            message = "检测到旧备份，请先恢复；自动覆盖已暂停",
                        )
                    }
                } else {
                    val staleAwaiting = isAwaitingRestore()
                    if (staleAwaiting) {
                        ownPreferences.edit().putBoolean(KEY_AWAITING_RESTORE, false).apply()
                    }
                    if (isAutoBackupEnabled() && hasAllFilesAccess()) startPreferenceListeners()
                    _state.update {
                        it.copy(
                            awaitingRestore = false,
                            message = if (staleAwaiting) {
                                "旧备份已不可用或本地已有实际配置，已解除恢复提示"
                            } else {
                                it.message
                            },
                        )
                    }
                }
            } catch (error: Exception) {
                _state.update {
                    it.copy(message = "旧备份检测失败：${error.message ?: "请稍后重试"}")
                }
            } finally {
                val (rerunDetection, rerunAutomatic) = synchronized(operationLock) {
                    operationBusy = false
                    val detectAgain = detectionPending
                    detectionPending = false
                    val backupAgain = rerunBackup
                    rerunBackup = false
                    Pair(detectAgain, backupAgain)
                }
                _state.update {
                    it.copy(
                        busy = false,
                        authorized = hasAllFilesAccess(),
                        awaitingRestore = isAwaitingRestore(),
                    )
                }
                val runAutomatic = rerunAutomatic && isAutoBackupEnabled() &&
                    !isAwaitingRestore() && hasAllFilesAccess()
                if (runAutomatic) {
                    if (rerunDetection) {
                        synchronized(operationLock) { detectionPending = true }
                    }
                    enqueueBackup(manual = false)
                } else if (rerunDetection) {
                    requestOldBackupDetection()
                }
            }
        }
    }

    private fun requestPendingOldBackupDetection() {
        val pending = synchronized(operationLock) { detectionPending }
        if (pending) requestOldBackupDetection()
    }

    /** Call only as a result of the user's enable button, before opening system Settings. */
    fun preparePermissionRequest(): Boolean {
        if (!isSupported()) return false
        pendingEnable = true
        _state.update { it.copy(message = "请在系统页面允许公共存储访问，返回后自动开始备份") }
        return true
    }

    fun permissionSettingsFailed() {
        pendingEnable = false
        _state.update { it.copy(message = "无法打开存储权限设置，请检查系统设置") }
    }

    fun enableAutoBackup() {
        if (!hasAllFilesAccess()) {
            _state.update { it.copy(authorized = false, message = "尚未获得公共存储访问权限") }
            return
        }
        pendingEnable = false
        ownPreferences.edit().putBoolean(KEY_AUTO_BACKUP, true).apply()
        if (!isAwaitingRestore()) startPreferenceListeners()
        _state.update {
            it.copy(
                supported = true,
                authorized = true,
                autoBackupEnabled = true,
                awaitingRestore = isAwaitingRestore(),
                message = if (isAwaitingRestore()) "检测到旧备份，请先恢复" else "自动备份已开启",
            )
        }
        // The worker re-checks for an old backup before every automatic write.
        enqueueBackup(manual = false)
    }

    fun disableAutoBackup() {
        ownPreferences.edit().putBoolean(KEY_AUTO_BACKUP, false).apply()
        pendingEnable = false
        mainHandler.removeCallbacks(automaticBackupRunnable)
        stopPreferenceListeners()
        _state.update {
            it.copy(autoBackupEnabled = false, message = "自动备份已停用；已有公共目录备份保留")
        }
    }

    fun backupNow(overwriteConfirmed: Boolean = false) {
        if (!ensureAuthorized()) return
        enqueueBackup(manual = true, overwriteConfirmed = overwriteConfirmed)
    }

    /** Fully parses before changing preferences; the callback should recreate the Activity. */
    fun restoreNow(onRestored: (() -> Unit)? = null) {
        if (!ensureAuthorized()) return
        synchronized(operationLock) {
            if (operationBusy) {
                _state.update { it.copy(message = "另一项备份操作正在执行，请稍后重试") }
                return
            }
            operationBusy = true
            rerunBackup = false
        }
        restoring = true
        mainHandler.removeCallbacks(automaticBackupRunnable)
        stopPreferenceListeners()
        _state.update { it.copy(busy = true, message = "正在校验并恢复配置…") }
        executor.execute {
            try {
                if (!hasAllFilesAccess()) throw ExternalBackupException("公共存储访问权限已撤销")
                val snapshot = ExternalConfigBackupJson.decode(readExternalBackupLimited(backupFile))
                val previous = captureCurrentPreferences()
                try {
                    applySnapshot(snapshot)
                } catch (error: Exception) {
                    runCatching { applySnapshot(previous) }
                    throw error
                }
                val restoredBackupAt = backupFile.lastModified().takeIf { it > 0L }
                    ?: System.currentTimeMillis()
                ownPreferences.edit()
                    .putLong(KEY_LAST_BACKUP_AT, restoredBackupAt)
                    .putBoolean(KEY_AWAITING_RESTORE, false)
                    .apply()
                _state.update {
                    it.copy(
                        awaitingRestore = false,
                        lastBackupAt = restoredBackupAt,
                        message = if (onRestored == null) "恢复成功，请重新打开 App 刷新界面"
                        else "恢复成功，正在重新载入界面…",
                    )
                }
                if (onRestored != null) mainHandler.post { onRestored() }
            } catch (error: Exception) {
                _state.update { it.copy(message = "恢复失败：${error.safeBackupMessage()}") }
            } finally {
                restoring = false
                synchronized(operationLock) { operationBusy = false }
                if (isAutoBackupEnabled() && !isAwaitingRestore() && hasAllFilesAccess()) {
                    startPreferenceListeners()
                }
                _state.update {
                    it.copy(
                        busy = false,
                        authorized = hasAllFilesAccess(),
                        awaitingRestore = isAwaitingRestore(),
                    )
                }
                requestPendingOldBackupDetection()
            }
        }
    }

    private fun enqueueBackup(manual: Boolean, overwriteConfirmed: Boolean = false) {
        if (!manual && isAwaitingRestore()) {
            _state.update {
                it.copy(
                    awaitingRestore = true,
                    message = "检测到旧备份，请先恢复；自动覆盖已暂停",
                )
            }
            return
        }
        synchronized(operationLock) {
            if (operationBusy) {
                if (manual) {
                    _state.update { it.copy(message = "另一项备份操作正在执行，请稍后重试") }
                } else {
                    rerunBackup = true
                }
                return
            }
            operationBusy = true
        }
        _state.update { it.copy(busy = true, message = "正在备份配置…") }
        executor.execute {
            try {
                if (!hasAllFilesAccess()) throw ExternalBackupException("公共存储访问权限已撤销")
                val snapshot = captureCurrentPreferences()
                if (!canWriteExternalBackup(backupFile.isFile, snapshot, manual, overwriteConfirmed)) {
                    ownPreferences.edit().putBoolean(KEY_AWAITING_RESTORE, true).apply()
                    mainHandler.removeCallbacks(automaticBackupRunnable)
                    stopPreferenceListeners()
                    _state.update {
                        it.copy(
                            awaitingRestore = true,
                            message = if (manual) "检测到旧备份；覆盖必须明确确认，本次未写入"
                            else "检测到旧备份，请先恢复；本地为空，未自动覆盖",
                        )
                    }
                    return@execute
                }
                val timestamp = System.currentTimeMillis()
                val bytes = ExternalConfigBackupJson.encode(snapshot, timestamp)
                writeExternalBackupAtomically(backupFile, bytes)
                ownPreferences.edit()
                    .putLong(KEY_LAST_BACKUP_AT, timestamp)
                    .putBoolean(KEY_AWAITING_RESTORE, false)
                    .apply()
                _state.update {
                    it.copy(
                        awaitingRestore = false,
                        message = if (manual) "手动备份成功" else "配置已自动备份",
                        lastBackupAt = timestamp,
                    )
                }
                if (isAutoBackupEnabled()) startPreferenceListeners()
            } catch (error: Exception) {
                _state.update { it.copy(message = "备份失败：${error.safeBackupMessage()}") }
            } finally {
                val rerun = synchronized(operationLock) {
                    operationBusy = false
                    rerunBackup.also { rerunBackup = false }
                }
                _state.update {
                    it.copy(
                        busy = false,
                        authorized = hasAllFilesAccess(),
                        awaitingRestore = isAwaitingRestore(),
                    )
                }
                if (rerun && isAutoBackupEnabled() && !isAwaitingRestore() && hasAllFilesAccess()) {
                    enqueueBackup(manual = false)
                } else {
                    requestPendingOldBackupDetection()
                }
            }
        }
    }

    private fun captureCurrentPreferences(): Map<String, Map<String, ExternalBackupValue>> =
        ExternalConfigBackupPolicy.capture(
            ExternalConfigBackupPolicy.files.associate { policy ->
                policy.name to applicationContext.getSharedPreferences(
                    policy.name,
                    Context.MODE_PRIVATE,
                ).all
            },
        )

    /** Never clears unknown keys. Restoring one file failing triggers a best-effort rollback. */
    private fun applySnapshot(snapshot: Map<String, Map<String, ExternalBackupValue>>) {
        ExternalConfigBackupPolicy.files.forEach { policy ->
            val preferences = applicationContext.getSharedPreferences(policy.name, Context.MODE_PRIVATE)
            val values = snapshot[policy.name]
                ?: throw ExternalBackupException("恢复数据缺少 ${policy.name}")
            val editor = preferences.edit()
            preferences.all.keys.forEach { key ->
                if (policy.typeFor(key) != null && key !in values) editor.remove(key)
            }
            values.forEach { (key, value) ->
                when (value.type) {
                    ExternalBackupValueType.STRING -> editor.putString(key, value.value as String)
                    ExternalBackupValueType.BOOLEAN -> editor.putBoolean(key, value.value as Boolean)
                    ExternalBackupValueType.INT -> editor.putInt(key, value.value as Int)
                    ExternalBackupValueType.LONG -> editor.putLong(key, value.value as Long)
                    ExternalBackupValueType.FLOAT -> editor.putFloat(key, value.value as Float)
                    ExternalBackupValueType.STRING_SET -> {
                        @Suppress("UNCHECKED_CAST")
                        editor.putStringSet(key, (value.value as Set<String>).toSet())
                    }
                }
            }
            if (!editor.commit()) throw IOException("无法写入 ${policy.name}")
        }
    }

    private fun scheduleAutomaticBackup() {
        if (!isAutoBackupEnabled() || isAwaitingRestore() || !hasAllFilesAccess()) return
        mainHandler.removeCallbacks(automaticBackupRunnable)
        mainHandler.postDelayed(automaticBackupRunnable, AUTO_BACKUP_DELAY_MS)
    }

    @Synchronized
    private fun startPreferenceListeners() {
        if (listenersRegistered) return
        ExternalConfigBackupPolicy.files.forEach { policy ->
            applicationContext.getSharedPreferences(policy.name, Context.MODE_PRIVATE)
                .registerOnSharedPreferenceChangeListener(preferenceListener)
        }
        listenersRegistered = true
    }

    @Synchronized
    private fun stopPreferenceListeners() {
        if (!listenersRegistered) return
        ExternalConfigBackupPolicy.files.forEach { policy ->
            applicationContext.getSharedPreferences(policy.name, Context.MODE_PRIVATE)
                .unregisterOnSharedPreferenceChangeListener(preferenceListener)
        }
        listenersRegistered = false
    }

    private fun ensureAuthorized(): Boolean {
        val authorized = hasAllFilesAccess()
        _state.update {
            it.copy(
                supported = isSupported(),
                authorized = authorized,
                autoBackupEnabled = isAutoBackupEnabled(),
                awaitingRestore = isAwaitingRestore(),
                message = if (authorized) it.message else "请先授予公共存储访问权限",
            )
        }
        return authorized
    }

    private fun hasAllFilesAccess(): Boolean =
        isSupported() && PublicStorageAccess.canUsePublicDocuments(applicationContext)

    private fun isAutoBackupEnabled(): Boolean = externalAutoBackupEnabled(
        if (ownPreferences.contains(KEY_AUTO_BACKUP)) {
            ownPreferences.getBoolean(KEY_AUTO_BACKUP, true)
        } else {
            null
        },
    )

    private fun isAwaitingRestore(): Boolean = ownPreferences.getBoolean(KEY_AWAITING_RESTORE, false)

    private fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    companion object {
        private const val KEY_AUTO_BACKUP = "auto_backup_enabled"
        private const val KEY_AWAITING_RESTORE = "awaiting_restore"
        private const val KEY_LAST_BACKUP_AT = "last_backup_at"
        private const val AUTO_BACKUP_DELAY_MS = 1_000L

        @Volatile private var instance: ExternalConfigBackup? = null

        fun getInstance(context: Context): ExternalConfigBackup = instance ?: synchronized(this) {
            instance ?: ExternalConfigBackup(context.applicationContext).also { instance = it }
        }
    }
}

private fun Exception.safeBackupMessage(): String =
    message?.takeIf { it.isNotBlank() }?.take(180) ?: javaClass.simpleName
