@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.dsh.musicplayer

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor

/** Process-scoped player shared by the UI ViewModel and MediaSessionService. */
internal object PlaybackHost {
    private val lock = Any()
    private var instance: ExoPlayer? = null

    fun get(context: Context): ExoPlayer {
        instance?.let { return it }
        return synchronized(lock) {
            val appContext = context.applicationContext
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent("MingJianMusicPlayer/Android")
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(20_000)
            val dataSourceFactory = DefaultDataSource.Factory(appContext, httpFactory)
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(30_000, 60_000, 2_500, 5_000)
                .build()
            instance ?: ExoPlayer.Builder(appContext, createRenderersFactory(appContext))
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                .setLoadControl(loadControl)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    true,
                )
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .build()
                .apply {
                    setHandleAudioBecomingNoisy(true)
                    repeatMode = Player.REPEAT_MODE_ALL
                    shuffleModeEnabled = false
                }
                .also { instance = it }
        }
    }

    private fun createRenderersFactory(context: Context): DefaultRenderersFactory {
        return object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    // Media3 skips custom processors on the float-output path.
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(TeeAudioProcessor(RadioAudioTap)))
                    .build()
            }
        }
    }
}
