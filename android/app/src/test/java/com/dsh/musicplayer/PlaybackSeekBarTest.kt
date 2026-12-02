package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackSeekBarTest {
    @Test
    fun `无有效时长时进度和seek均为零`() {
        assertEquals(0f, playbackFraction(1000, 0), 0f)
        assertEquals(0L, playbackPositionForFraction(0.8f, 0))
    }

    @Test
    fun `播放位置会限制在有效时长内`() {
        assertEquals(0f, playbackFraction(-5, 10_000), 0f)
        assertEquals(0.25f, playbackFraction(2_500, 10_000), 0.0001f)
        assertEquals(1f, playbackFraction(20_000, 10_000), 0f)
    }

    @Test
    fun `拖动松手只计算一次目标位置`() {
        assertEquals(5_000L, playbackPositionForFraction(0.5f, 10_000))
        assertEquals(3_333L, playbackPositionForFraction(1f / 3f, 10_000))
    }

    @Test
    fun `拖动比例越界时收敛到首尾`() {
        assertEquals(0L, playbackPositionForFraction(-0.2f, 10_000))
        assertEquals(10_000L, playbackPositionForFraction(1.2f, 10_000))
    }
}
