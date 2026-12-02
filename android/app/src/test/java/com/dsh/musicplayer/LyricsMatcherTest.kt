package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsMatcherTest {
    @Test
    fun `普通音频按去扩展名同名选择且保留现有 mediaId`() {
        val targets = listOf(
            LyricsTarget.forAudio("local:content://audio/one", "First Song.mp3"),
            LyricsTarget.forAudio("local:content://audio/two", "Second Song.flac"),
        )
        val files = listOf(
            LyricsFile("content://lyrics/two", "Second Song.LRC"),
            LyricsFile("content://lyrics/one", "First Song.lrc"),
        )

        assertEquals(
            mapOf(
                "local:content://audio/one" to "content://lyrics/one",
                "local:content://audio/two" to "content://lyrics/two",
            ),
            LyricsMatcher.match(targets, files),
        )
    }

    @Test
    fun `Unicode 大小写与连续空白规范化后仍可同名匹配`() {
        val target = LyricsTarget.forAudio(
            "local:content://audio/fullwidth",
            "  ＦＵＬＬ　  Cafe\u0301  Name.FLAC ",
        )
        val file = LyricsFile("content://lyrics/normalized", "full CAFÉ name.LRC")

        assertEquals(
            mapOf("local:content://audio/fullwidth" to file.uri),
            LyricsMatcher.match(listOf(target), listOf(file)),
        )
    }

    @Test
    fun `普通音频只移除最后一个扩展名`() {
        val target = LyricsTarget.forAudio("local:song", "Song.en.mp3")
        val matching = LyricsFile("lyrics:matching", "Song.en.lrc")
        val wrong = LyricsFile("lyrics:wrong", "Song.lrc")

        assertEquals(
            mapOf("local:song" to matching.uri),
            LyricsMatcher.match(listOf(target), listOf(wrong, matching)),
        )
    }

    @Test
    fun `同一音频有多个规范化同名歌词时不随机选择`() {
        val target = LyricsTarget.forAudio("local:song", "Song.mp3")
        val files = listOf(
            LyricsFile("lyrics:one", "Song.lrc"),
            LyricsFile("lyrics:two", " song .LRC"),
        )

        assertTrue(LyricsMatcher.match(listOf(target), files).isEmpty())
    }

    @Test
    fun `同一歌词符合重复 CUE 标题时两个分轨都不绑定`() {
        val first = cueTrack(1, "Duplicate")
        val second = cueTrack(2, "Duplicate")
        val file = LyricsFile("lyrics:duplicate", "Duplicate.lrc")

        assertTrue(
            LyricsMatcher.match(
                listOf(
                    LyricsTarget.forCueTrack("cue:album:1", first),
                    LyricsTarget.forCueTrack("cue:album:2", second),
                ),
                listOf(file),
            ).isEmpty(),
        )
    }

    @Test
    fun `CUE 分轨可以只按规范化标题匹配`() {
        val track = cueTrack(7, "  Ｓｏｎｇ   NAME ")
        val target = LyricsTarget.forCueTrack("cue:album:7", track)
        val file = LyricsFile("lyrics:title", "song name.LRC")

        assertEquals(
            mapOf("cue:album:7" to file.uri),
            LyricsMatcher.match(listOf(target), listOf(file)),
        )
    }

    @Test
    fun `CUE 分轨支持明确的两位编号加标题形式`() {
        val target = LyricsTarget.forCueTrack("cue:album:3", cueTrack(3, "Title"))
        val names = listOf(
            "03Title.lrc",
            "03 Title.lrc",
            "03.Title.lrc",
            "03. Title.lrc",
            "03-Title.lrc",
            "03- Title.lrc",
            "03 - Title.lrc",
            "03、Title.lrc",
        )

        names.forEachIndexed { index, name ->
            val file = LyricsFile("lyrics:$index", name)
            assertEquals(
                name,
                mapOf("cue:album:3" to file.uri),
                LyricsMatcher.match(listOf(target), listOf(file)),
            )
        }
    }

    @Test
    fun `CUE 标题与编号形式同时存在时属于歧义`() {
        val target = LyricsTarget.forCueTrack("cue:album:1", cueTrack(1, "Song"))
        val files = listOf(
            LyricsFile("lyrics:title", "Song.lrc"),
            LyricsFile("lyrics:numbered", "01 - Song.lrc"),
        )

        assertTrue(LyricsMatcher.match(listOf(target), files).isEmpty())
    }

    @Test
    fun `CUE 编号不同不会只靠相同标题尾部模糊绑定`() {
        val target = LyricsTarget.forCueTrack("cue:album:1", cueTrack(1, "Song"))
        val wrongNumber = LyricsFile("lyrics:wrong", "02 - Song.lrc")

        assertTrue(LyricsMatcher.match(listOf(target), listOf(wrongNumber)).isEmpty())
    }

    @Test
    fun `同一文件同时符合普通音频和 CUE 时拒绝跨目标冲突`() {
        val local = LyricsTarget.forAudio("local:content://song", "Song.mp3")
        val cue = LyricsTarget.forCueTrack("cue:album:1", cueTrack(1, "Song"))
        val file = LyricsFile("lyrics:shared", "Song.lrc")

        assertTrue(LyricsMatcher.match(listOf(local, cue), listOf(file)).isEmpty())
    }

    @Test
    fun `非 LRC 与无关系名不会参与匹配`() {
        val target = LyricsTarget.forAudio("local:song", "Song.mp3")
        val files = listOf(
            LyricsFile("lyrics:text", "Song.txt"),
            LyricsFile("lyrics:other", "Another Song.lrc"),
            LyricsFile("lyrics:hidden", ".lrc"),
        )

        assertTrue(LyricsMatcher.match(listOf(target), files).isEmpty())
    }

    private fun cueTrack(number: Int, title: String) = CueTrack(
        number = number,
        title = title,
        performer = "Performer",
        startMs = 0L,
        endMs = null,
    )
}
