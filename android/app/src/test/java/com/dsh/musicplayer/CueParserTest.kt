package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CueParserTest {
    @Test
    fun `解析专辑元数据 WAV 路径和 75 帧时间轴`() {
        val cue = CueParser.parse(
            """
            PERFORMER "测试艺术家"
            TITLE "测试专辑"
            FILE "Album\\CD Image.wav" WAVE
              TRACK 01 AUDIO
                TITLE "第一首"
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "第二首"
                PERFORMER "另一位艺术家"
                INDEX 01 03:27:38
              TRACK 03 AUDIO
                TITLE "第三首"
                INDEX 01 05:00:00
            """.trimIndent(),
        )

        assertEquals("测试专辑", cue.title)
        assertEquals("测试艺术家", cue.artist)
        assertEquals("CD Image.wav", cue.audioFileName)
        assertEquals(3, cue.tracks.size)
        assertEquals(0L, cue.tracks[0].startMs)
        assertEquals(207_506L, cue.tracks[1].startMs)
        assertEquals(300_000L, cue.tracks[2].startMs)
        assertEquals("另一位艺术家", cue.tracks[1].performer)
    }

    @Test
    fun `曲目标题和艺术家有安全回退`() {
        val cue = CueParser.parse(
            """
            PERFORMER "Album Artist"
            FILE CDImage.wav WAVE
              TRACK 01 AUDIO
                INDEX 01 00:00:00
            """.trimIndent(),
        )

        assertEquals("CDImage", cue.title)
        assertEquals("曲目 01", cue.tracks.single().title)
        assertEquals("Album Artist", cue.tracks.single().performer)
    }

    @Test
    fun `拒绝非 WAVE 和缺失时间轴`() {
        val errors = listOf(
            """
            FILE "Album.mp3" MP3
              TRACK 01 AUDIO
                INDEX 01 00:00:00
            """.trimIndent(),
            """
            FILE "Album.wav" WAVE
              TRACK 01 AUDIO
                TITLE "没有 INDEX"
            """.trimIndent(),
        ).map { source ->
            runCatching { CueParser.parse(source) }.exceptionOrNull()
        }

        assertTrue(errors.all { it is CueParseException })
    }

    @Test
    fun `APE 和 FLAC 引用可等待同名 WAV 兼容`() {
        val cues = listOf("ape" to "WAVE", "flac" to "FLAC").map { (extension, declaredType) ->
            CueParser.parse(
                """
                FILE "成龙精选.$extension" $declaredType
                  TRACK 01 AUDIO
                    INDEX 01 00:00:00
                """.trimIndent(),
            )
        }

        assertEquals("成龙精选.ape", cues[0].audioFileName)
        assertEquals("成龙精选.flac", cues[1].audioFileName)
        assertEquals(1, cues[0].tracks.size)
    }

    @Test
    fun `拒绝非递增或重复的时间轴`() {
        val error = runCatching {
            CueParser.parse(
                """
                FILE "Album.wav" WAVE
                  TRACK 01 AUDIO
                    INDEX 01 01:00:00
                  TRACK 02 AUDIO
                    INDEX 01 01:00:00
                """.trimIndent(),
            )
        }.exceptionOrNull()

        assertTrue(error is CueParseException)
        assertTrue(error?.message?.contains("递增") == true)
    }
}
