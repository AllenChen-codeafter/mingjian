package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackResumePositionTest {
    @Test
    fun `未就绪时保留恢复位置而不是播放器的零`() {
        val resume = PlaybackResumePosition()
        resume.begin(48_000L, "local:a")

        assertEquals(48_000L, resume.resolve(0L, "local:a", isReady = false))
    }

    @Test
    fun `READY 后改用播放器真实位置`() {
        val resume = PlaybackResumePosition()
        resume.begin(48_000L, "local:a")

        assertEquals(48_100L, resume.resolve(48_100L, "local:a", isReady = true))
        assertEquals(48_500L, resume.resolve(48_500L, "local:a", isReady = false))
    }

    @Test
    fun `切换媒体项后不沿用旧进度`() {
        val resume = PlaybackResumePosition()
        resume.begin(48_000L, "local:a")

        assertEquals(0L, resume.resolve(0L, "local:b", isReady = false))
    }

    @Test
    fun `用户主动定位会清除恢复初值`() {
        val resume = PlaybackResumePosition()
        resume.begin(48_000L, "local:a")
        resume.clear()

        assertEquals(12_000L, resume.resolve(12_000L, "local:a", isReady = false))
    }
}
