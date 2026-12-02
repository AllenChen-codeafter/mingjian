package com.dsh.musicplayer

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

open class ComposeMainActivity : ComponentActivity() {
    private lateinit var musicViewModel: MusicViewModel
    private val externalAudioOpen by lazy { ExternalAudioOpen(this) }
    private var externalAudioIntentConsumed = false
    private var mediaControllerFuture: ListenableFuture<MediaController>? = null
    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Playback remains available if notifications are denied. */ }

    private val folderPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // 本次导入仍可读取，能否在重启后访问取决于文档提供方。
        }
        FeedbackController.queueAccepted()
        musicViewModel.importDirectory(uri)
    }

    private val musicPicker = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val data = result.data ?: return@registerForActivityResult
        val uris = data.clipData?.let { clip ->
            (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
        } ?: listOfNotNull(data.data)
        uris.forEach { uri ->
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: SecurityException) {
                // 部分文档提供方不支持长期授权，本次导入仍可播放。
            }
        }
        musicViewModel.addTracks(uris)
    }

    private fun launchMusicPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "application/ogg", "*/*"))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, storageRootUri())
            }
        }
        musicPicker.launch(intent)
    }

    private fun storageRootUri(): Uri? = runCatching {
        DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            "primary:",
        )
    }.getOrNull()

    private fun handleExternalAudioIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        externalAudioIntentConsumed = true
        val requestToken = musicViewModel.beginExternalAudioOpen()
        val inspection = try {
            externalAudioOpen.inspect(intent)
        } catch (_: Exception) {
            ExternalAudioInspection.Failure("打开失败：无法安全读取该音频")
        }
        // The same Intent must not be consumed again by recreation or a duplicate delivery.
        intent.action = null
        when (inspection) {
            is ExternalAudioInspection.Failure -> {
                musicViewModel.reportExternalAudioError(inspection.message)
            }
            is ExternalAudioInspection.Ready -> {
                val key = localPlaylistKey(inspection.uri.toString())
                musicViewModel.addTracks(listOf(inspection.uri)) {
                    if (musicViewModel.isLatestExternalAudioOpen(requestToken)) {
                        musicViewModel.playPlaylistItem(key)
                    }
                }
            }
        }
    }

    private fun connectMediaSession() {
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        mediaControllerFuture = MediaController.Builder(this, token).buildAsync().also { future ->
            future.addListener(
                {
                    if (!future.isCancelled) {
                        try {
                            future.get()
                        } catch (_: Exception) {
                            musicViewModel.reportMediaSessionError()
                        }
                    }
                },
                ContextCompat.getMainExecutor(this),
            )
        }
    }

    private fun requestNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < 33) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) return
        val preferences = getSharedPreferences("playback_permissions", MODE_PRIVATE)
        if (preferences.getBoolean("notification_requested", false)) return
        preferences.edit().putBoolean("notification_requested", true).apply()
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashReporter.install(this)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        musicViewModel = ViewModelProvider(this)[MusicViewModel::class.java]
        externalAudioIntentConsumed = savedInstanceState?.getBoolean(
            KEY_EXTERNAL_AUDIO_INTENT_CONSUMED,
            false,
        ) == true
        connectMediaSession()
        requestNotificationPermissionOnce()
        setContent {
            MingJianTheme {
                TwoPageMusicApp(
                    viewModel = musicViewModel,
                    onAddMusic = { launchMusicPicker() },
                    onAddDirectory = { folderPicker.launch(storageRootUri()) },
                )
            }
        }
        if (!externalAudioIntentConsumed) handleExternalAudioIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        externalAudioIntentConsumed = false
        handleExternalAudioIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(KEY_EXTERNAL_AUDIO_INTENT_CONSUMED, externalAudioIntentConsumed)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        if (::musicViewModel.isInitialized) musicViewModel.setAppInForeground(true)
    }

    override fun onStop() {
        if (::musicViewModel.isInitialized) musicViewModel.setAppInForeground(false)
        super.onStop()
    }

    override fun onDestroy() {
        mediaControllerFuture?.let(MediaController::releaseFuture)
        mediaControllerFuture = null
        super.onDestroy()
    }

    private companion object {
        const val KEY_EXTERNAL_AUDIO_INTENT_CONSUMED = "external_audio_intent_consumed"
    }
}
