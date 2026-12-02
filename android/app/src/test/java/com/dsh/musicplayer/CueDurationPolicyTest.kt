package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CueDurationPolicyTest {
    private fun track(number: Int, startMs: Long) = CueTrack(
        number = number,
        title = "Track $number",
        performer = "Artist",
        startMs = startMs,
        endMs = null,
    )

    @Test
    fun `音频完整时保留全部曲目`() {
        val tracks = listOf(track(1, 0L), track(2, 180_000L), track(3, 360_000L))
        assertEquals(3, CueDurationPolicy.playableTracks(tracks, 540_000L).size)
    }

    @Test
    fun `音频只覆盖前四首时删除越界曲目并把末首改为开放结尾`() {
        val tracks = listOf(
            track(1, 0L),
            track(2, 180_000L),
            track(3, 360_000L),
            track(4, 540_000L),
            track(5, 720_000L),
        )
        val kept = CueDurationPolicy.playableTracks(tracks, 700_000L)

        assertEquals(listOf(1, 2, 3, 4), kept.map { it.number })
        assertEquals(540_000L, kept[2].endMs)
        assertNull(kept[3].endMs)
    }

    @Test
    fun `未知时长不做过滤`() {
        val tracks = listOf(track(1, 0L), track(2, 180_000L))
        assertEquals(tracks, CueDurationPolicy.playableTracks(tracks, 0L))
    }

    @Test
    fun `所有曲目都在音频之外时不保留死曲目`() {
        val tracks = listOf(track(1, 180_000L), track(2, 360_000L))
        assertEquals(emptyList<CueTrack>(), CueDurationPolicy.playableTracks(tracks, 100_000L))
    }
}
