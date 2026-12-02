@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.dsh.musicplayer

import android.content.ComponentCallbacks2
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var player: Player? = null
    private val retryHandler = Handler(Looper.getMainLooper())
    private var retryRunnable: Runnable? = null
    private var stablePlaybackRunnable: Runnable? = null
    private var networkRetryCount = 0

    private val playerListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady) {
                cancelNetworkRetry(resetCount = true)
                PlaybackDiagnostics.record(
                    this@PlaybackService,
                    playWhenReadyCategory(reason),
                    playWhenReadyDetail(reason),
                )
            } else {
                cancelNetworkRetry(resetCount = false)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            cancelNetworkRetry(resetCount = true)
        }

        override fun onPlaybackSuppressionReasonChanged(reason: Int) {
            if (reason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) {
                PlaybackDiagnostics.record(
                    this@PlaybackService,
                    "音频焦点暂时丢失",
                    "其他应用暂时占用音频焦点；Media3 会在焦点恢复后尝试继续。",
                )
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                cancelPendingNetworkRetry(resetCount = false)
                startStablePlaybackReset()
            } else {
                cancelStablePlaybackReset()
            }
            PlaybackDiagnostics.updatePlaying(this@PlaybackService, isPlaying)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                cancelPendingNetworkRetry(resetCount = false)
                if (player?.isPlaying == true) startStablePlaybackReset()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            cancelStablePlaybackReset()
            PlaybackDiagnostics.record(
                this@PlaybackService,
                "播放错误",
                "${error.errorCodeName}；请结合是本地歌曲还是网络电台判断。",
            )
            scheduleNetworkRetry(error)
        }
    }

    private fun scheduleNetworkRetry(error: PlaybackException) {
        val currentPlayer = player ?: return
        val currentMediaId = currentPlayer.currentMediaItem?.mediaId ?: return
        if (!NetworkRetryPolicy.shouldRetry(
                scheme = currentPlayer.currentMediaItem?.localConfiguration?.uri?.scheme,
                playWhenReady = currentPlayer.playWhenReady,
                hasCurrentMedia = true,
                errorCode = error.errorCode,
                retryCount = networkRetryCount,
                hasPendingRetry = retryRunnable != null,
                httpStatus = httpStatusCode(error),
                cause = error,
            )
        ) return

        networkRetryCount += 1
        val attempt = networkRetryCount
        PlaybackDiagnostics.record(
            this,
            "网络电台自动重连",
            "连接失败/超时，准备进行第 $attempt/${NetworkRetryPolicy.MAX_ATTEMPTS} 次有界重试。",
        )
        lateinit var task: Runnable
        task = Runnable {
            if (retryRunnable !== task) return@Runnable
            retryRunnable = null
            val target = player ?: return@Runnable
            val currentMedia = target.currentMediaItem ?: return@Runnable
            if (!target.playWhenReady ||
                currentMedia.mediaId != currentMediaId ||
                target.playbackState != Player.STATE_IDLE
            ) return@Runnable
            runCatching {
                if (target.isCurrentMediaItemLive) target.seekToDefaultPosition()
                target.prepare()
            }.onFailure {
                PlaybackDiagnostics.record(this, "网络重连失败", "重新准备播放器时发生异常。")
            }
        }
        retryRunnable = task
        retryHandler.postDelayed(task, NetworkRetryPolicy.delayMillis(attempt))
    }

    private fun httpStatusCode(error: Throwable): Int? =
        generateSequence(error) { it.cause }
            .take(16)
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
            ?.responseCode

    private fun startStablePlaybackReset() {
        if (stablePlaybackRunnable != null) return
        val currentPlayer = player ?: return
        if (!currentPlayer.isPlaying) return
        val mediaId = currentPlayer.currentMediaItem?.mediaId ?: return
        postStablePlaybackCheck(mediaId, SystemClock.elapsedRealtime(), NetworkRetryPolicy.STABLE_PLAYBACK_RESET_MS)
    }

    private fun postStablePlaybackCheck(mediaId: String, startedAtMs: Long, delayMs: Long) {
        lateinit var task: Runnable
        task = Runnable {
            if (stablePlaybackRunnable !== task) return@Runnable
            stablePlaybackRunnable = null
            val target = player ?: return@Runnable
            val now = SystemClock.elapsedRealtime()
            val sameMedia = target.currentMediaItem?.mediaId == mediaId
            if (NetworkRetryPolicy.shouldResetAfterStablePlayback(
                    isPlaying = target.isPlaying,
                    sameMedia = sameMedia,
                    startedAtMs = startedAtMs,
                    nowMs = now,
                )
            ) {
                networkRetryCount = 0
                return@Runnable
            }
            if (!target.isPlaying || !sameMedia) return@Runnable
            val elapsed = (now - startedAtMs).coerceAtLeast(0L)
            val remaining = (NetworkRetryPolicy.STABLE_PLAYBACK_RESET_MS - elapsed).coerceAtLeast(1L)
            postStablePlaybackCheck(mediaId, startedAtMs, remaining)
        }
        stablePlaybackRunnable = task
        retryHandler.postDelayed(task, delayMs)
    }

    private fun cancelStablePlaybackReset() {
        stablePlaybackRunnable?.let(retryHandler::removeCallbacks)
        stablePlaybackRunnable = null
    }

    private fun cancelPendingNetworkRetry(resetCount: Boolean) {
        retryRunnable?.let(retryHandler::removeCallbacks)
        retryRunnable = null
        if (resetCount) networkRetryCount = 0
    }

    private fun cancelNetworkRetry(resetCount: Boolean) {
        cancelPendingNetworkRetry(resetCount)
        cancelStablePlaybackReset()
    }

    override fun onCreate() {
        super.onCreate()
        val sharedPlayer = PlaybackHost.get(this)
        player = sharedPlayer
        PlaybackDiagnostics.detectUnexpectedStop(this, sharedPlayer.isPlaying)
        sharedPlayer.addListener(playerListener)
        mediaSession = MediaSession.Builder(this, sharedPlayer)
            .setId("mingjian_playback")
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        PlaybackDiagnostics.record(
            this,
            "应用任务被移除",
            "系统向播放服务发送了任务移除回调；此回调本身不等于播放已经停止。",
        )
        super.onTaskRemoved(rootIntent)
    }

    override fun onLowMemory() {
        PlaybackDiagnostics.record(this, "系统低内存", "系统要求应用释放内存，需警惕后台进程回收。")
        super.onLowMemory()
    }

    override fun onTrimMemory(level: Int) {
        if (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level == ComponentCallbacks2.TRIM_MEMORY_COMPLETE
        ) {
            PlaybackDiagnostics.record(this, "系统内存压力", "收到内存压力级别 $level。")
        }
        super.onTrimMemory(level)
    }

    override fun onDestroy() {
        cancelNetworkRetry(resetCount = true)
        val currentPlayer = player
        if (currentPlayer?.isPlaying == true) {
            PlaybackDiagnostics.record(
                this,
                "播放服务销毁时仍在播放",
                "服务销毁不是正常暂停原因，需要结合系统回收与控制器生命周期继续排查。",
            )
        }
        currentPlayer?.removeListener(playerListener)
        player = null
        mediaSession?.release()
        mediaSession = null
        // PlaybackHost remains process-scoped so an attached Activity can keep using the player.
        super.onDestroy()
    }
}

private fun playWhenReadyCategory(reason: Int): String = when (reason) {
    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "音频焦点丢失"
    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "输出设备变化"
    Player.PLAY_WHEN_READY_CHANGE_REASON_SUPPRESSED_TOO_LONG -> "播放被抑制过久"
    Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "外部媒体控制暂停"
    Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "媒体播放结束"
    Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "应用/用户请求暂停"
    else -> "其他暂停原因"
}

private fun playWhenReadyDetail(reason: Int): String = when (reason) {
    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ->
        "其他应用可能申请了音频焦点；这是 Media3 的自动焦点处理，不是性能调优可以解决的问题。"
    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY ->
        "耳机拔出或音频输出设备切换触发了防外放暂停。"
    Player.PLAY_WHEN_READY_CHANGE_REASON_SUPPRESSED_TOO_LONG ->
        "音频焦点等临时抑制持续过久，Media3 已转为暂停；需要检查同时打开的应用是否持续占用音频。"
    Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE ->
        "可能来自通知栏、锁屏、蓝牙设备或其他媒体控制器。"
    Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM ->
        "当前媒体到达末尾；若列表仍应继续，需要另查媒体队列。"
    Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST ->
        "播放器收到普通暂停请求；若并非本人操作，可继续排查界面或媒体控制来源。"
    else -> "Media3 报告的原因代码：$reason。"
}
