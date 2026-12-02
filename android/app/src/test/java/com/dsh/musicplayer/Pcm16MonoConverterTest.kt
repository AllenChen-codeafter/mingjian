package com.dsh.musicplayer

import androidx.media3.common.C
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Pcm16MonoConverterTest {
    @Test
    fun stereo_isAveragedWithoutShortOverflow() {
        val converter = Pcm16MonoConverter()
        converter.configure(48_000, 2, C.ENCODING_PCM_16BIT)
        val input = pcm(shortArrayOf(16_384, -16_384, 32_767, 0))

        val result = converter.convert(input)!!

        assertEquals(48_000, result.sampleRateHz)
        assertArrayEquals(floatArrayOf(0f, 0.49998474f), result.samples, 0.000001f)
    }

    @Test
    fun partialFrame_isCarriedAcrossCallbacks() {
        val converter = Pcm16MonoConverter()
        converter.configure(44_100, 1, C.ENCODING_PCM_16BIT)
        val bytes = pcm(shortArrayOf(8_192, 16_384)).array()
        val extra = byteArrayOf(99)
        val all = bytes + extra

        val first = converter.convert(ByteBuffer.wrap(all, 0, 3))!!
        val second = converter.convert(ByteBuffer.wrap(all, 3, 2))!!

        assertArrayEquals(floatArrayOf(0.25f), first.samples, 0.000001f)
        assertArrayEquals(floatArrayOf(0.5f), second.samples, 0.000001f)
    }

    @Test
    fun reset_preservesConfiguredFormatForLateAsrEnable() {
        val converter = Pcm16MonoConverter()
        converter.configure(48_000, 2, C.ENCODING_PCM_16BIT)
        converter.reset()

        val result = converter.convert(pcm(shortArrayOf(16_384, 16_384)))!!

        assertEquals(48_000, result.sampleRateHz)
        assertArrayEquals(floatArrayOf(0.5f), result.samples, 0.000001f)
    }

    @Test
    fun unsupportedEncoding_isIgnored() {
        val converter = Pcm16MonoConverter()
        converter.configure(16_000, 1, C.ENCODING_PCM_FLOAT)
        assertNull(converter.convert(pcm(shortArrayOf(1, 2))))
    }

    private fun pcm(values: ShortArray): ByteBuffer {
        val buffer = ByteBuffer.allocate(values.size * 2).order(ByteOrder.nativeOrder())
        values.forEach(buffer::putShort)
        buffer.flip()
        return buffer
    }
}
