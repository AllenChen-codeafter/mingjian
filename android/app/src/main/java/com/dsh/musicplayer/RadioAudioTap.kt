@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.dsh.musicplayer

import androidx.media3.common.C
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal data class AudioChunk(
    val samples: FloatArray,
    val sampleRateHz: Int,
)

/** Converts native-endian interleaved PCM16 to normalized mono without resampling. */
internal class Pcm16MonoConverter {
    private var sampleRateHz = 0
    private var channelCount = 0
    private var valid = false
    private var carry = ByteArray(0)

    @Synchronized
    fun configure(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        this.sampleRateHz = sampleRateHz
        this.channelCount = channelCount
        valid = sampleRateHz > 0 && channelCount > 0 && encoding == C.ENCODING_PCM_16BIT
        carry = ByteArray(0)
    }

    /** Clears only a partial frame; the sink's current format survives ASR stop/restart. */
    @Synchronized
    fun reset() {
        carry = ByteArray(0)
    }

    @Synchronized
    fun convert(source: ByteBuffer): AudioChunk? {
        if (!valid) return null
        val input = source.asReadOnlyBuffer().order(ByteOrder.nativeOrder())
        val incoming = ByteArray(input.remaining())
        input.get(incoming)
        val bytes = if (carry.isEmpty()) incoming else carry + incoming
        val frameBytes = channelCount * 2
        val frameCount = bytes.size / frameBytes
        val consumed = frameCount * frameBytes
        carry = if (consumed == bytes.size) ByteArray(0) else bytes.copyOfRange(consumed, bytes.size)
        if (frameCount == 0) return null

        val frames = ByteBuffer.wrap(bytes, 0, consumed).order(ByteOrder.nativeOrder())
        val mono = FloatArray(frameCount)
        repeat(frameCount) { frame ->
            var sum = 0f
            repeat(channelCount) {
                sum += frames.short / 32768f
            }
            mono[frame] = sum / channelCount
        }
        return AudioChunk(mono, sampleRateHz)
    }
}

/** Process-scoped, inexpensive Media3 audio tap. Recognition runs on a separate worker. */
internal object RadioAudioTap : TeeAudioProcessor.AudioBufferSink {
    private val converter = Pcm16MonoConverter()

    @Volatile
    private var enabled = false

    @Volatile
    private var listener: ((AudioChunk) -> Unit)? = null

    fun start(listener: (AudioChunk) -> Unit) {
        this.listener = listener
        enabled = true
    }

    fun stop() {
        enabled = false
        listener = null
        converter.reset()
    }

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        converter.configure(sampleRateHz, channelCount, encoding)
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!enabled) return
        val chunk = converter.convert(buffer) ?: return
        if (enabled) listener?.invoke(chunk)
    }
}
