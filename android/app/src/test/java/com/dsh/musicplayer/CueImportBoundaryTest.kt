package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM regression coverage for CUE inputs that can corrupt the playback timeline. */
class CueImportBoundaryTest {
    @Test
    fun `BOM 大小写命令和 INDEX 00 预间隙不会破坏起始时间`() {
        val cue = CueParser.parse(
            "\uFEFF" + """
            performer "Album Artist"
            file "Disc.WAV" wave
              track 01 audio
                title "Opening"
                index 00 00:00:00
                index 01 00:00:02
              track 02 audio
                title "Next"
                index 01 00:01:00
            """.trimIndent(),
        )

        assertEquals("Disc.WAV", cue.audioFileName)
        assertEquals(26L, cue.tracks[0].startMs)
        assertEquals(1_000L, cue.tracks[1].startMs)
    }

    @Test
    fun `超过 99 分钟的时间轴和帧换算保持精确`() {
        val cue = CueParser.parse(
            """
            FILE "Long.wav" WAVE
              TRACK 01 AUDIO
                INDEX 01 100:00:00
              TRACK 02 AUDIO
                INDEX 01 100:00:74
            """.trimIndent(),
        )

        assertEquals(6_000_000L, cue.tracks[0].startMs)
        assertEquals(6_000_986L, cue.tracks[1].startMs)
    }

    @Test
    fun `秒和帧越界必须拒绝而不是静默回到零点`() {
        val sources = listOf("00:60:00", "00:00:75").map { timestamp ->
            """
            FILE "Album.wav" WAVE
              TRACK 01 AUDIO
                INDEX 01 $timestamp
            """.trimIndent()
        }

        sources.forEach { source ->
            val error = runCatching { CueParser.parse(source) }.exceptionOrNull()
            assertTrue(error is CueParseException)
            assertTrue(error?.message?.contains("时间无效") == true)
        }
    }

    @Test
    fun `重复音轨编号不会生成无法区分的播放项`() {
        val error = runCatching {
            CueParser.parse(
                """
                FILE "Album.wav" WAVE
                  TRACK 01 AUDIO
                    INDEX 01 00:00:00
                  TRACK 01 AUDIO
                    INDEX 01 00:01:00
                """.trimIndent(),
            )
        }.exceptionOrNull()

        assertTrue(error is CueParseException)
        assertTrue(error?.message?.contains("重复") == true)
    }

    @Test
    fun `超大时间字段以可理解的 CUE 错误失败`() {
        val error = runCatching {
            CueParser.parse(
                """
                FILE "Album.wav" WAVE
                  TRACK 01 AUDIO
                    INDEX 01 999999999999999999999999:00:00
                """.trimIndent(),
            )
        }.exceptionOrNull()

        assertTrue(error is CueParseException)
        assertTrue(error?.message?.contains("INDEX 01") == true)
    }
}
