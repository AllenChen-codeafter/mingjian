package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CueFileMatcherTest {
    @Test
    fun `优先精确匹配并兼容大小写 Unicode 和连续空白`() {
        val files = listOf("另一张.wav", "优客李林  -  少年游.WAV")
        val selected = CueFileMatcher.select(
            " 优客李林 - 少年游.wav ",
            files,
        ) { it }
        assertEquals(files[1], selected)

        val fullWidth = CueFileMatcher.select("ＡＬＢＵＭ．ＷＡＶ", listOf("album.wav")) { it }
        assertEquals("album.wav", fullWidth)
    }

    @Test
    fun `唯一 WAV 允许 CUE 内旧文件名失效`() {
        val selected = CueFileMatcher.select(
            "优客李林 - 旧名称.wav",
            listOf("优客李林 - 少年游.wav"),
        ) { it }
        assertEquals("优客李林 - 少年游.wav", selected)
    }

    @Test
    fun `多个 WAV 名称均不匹配时不猜测`() {
        val selected = CueFileMatcher.select(
            "不存在.wav",
            listOf("A.wav", "B.wav"),
        ) { it }
        assertNull(selected)
    }

    @Test
    fun `CUE 指向 APE 时优先匹配同名 WAV`() {
        val files = listOf("其他曲目.wav", "成龙精选.WAV")
        val selected = CueFileMatcher.select("成龙精选.ape", files) { it }
        assertEquals("成龙精选.WAV", selected)
    }

    @Test
    fun `APE 没有同名 WAV 且目录有多个 WAV 时不猜测`() {
        val selected = CueFileMatcher.select(
            "成龙精选.ape",
            listOf("A.wav", "B.wav"),
        ) { it }
        assertNull(selected)
    }

    @Test
    fun `空目录没有可匹配的 WAV`() {
        val selected = CueFileMatcher.select("A.wav", emptyList<String>()) { it }
        assertNull(selected)
    }
}
