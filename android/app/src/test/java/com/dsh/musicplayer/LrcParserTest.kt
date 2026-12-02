package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {
    @Test
    fun `parses timestamps sorts lines and ignores metadata`() {
        val lines = LrcParser.parse(
            "[ar:测试]\r\n[00:03.20]第二句\r\n[00:01]第一句\r\n",
        )

        assertEquals(listOf(1_000L, 3_200L), lines.map { it.startMs })
        assertEquals(listOf("第一句", "第二句"), lines.map { it.text })
    }

    @Test
    fun `expands multiple timestamps on one line`() {
        val lines = LrcParser.parse("[00:01.00][00:03.50] 重复副歌 ")

        assertEquals(2, lines.size)
        assertEquals(listOf(1_000L, 3_500L), lines.map { it.startMs })
        assertTrue(lines.all { it.text == "重复副歌" })
    }

    @Test
    fun `supports common fraction separators and precision`() {
        val lines = LrcParser.parse("[00:02.5]A\n[00:03,25]B\n[00:04:125]C")

        assertEquals(listOf(2_500L, 3_250L, 4_125L), lines.map { it.startMs })
    }

    @Test
    fun `applies offset and clamps negative timestamps`() {
        val lines = LrcParser.parse("[offset:-200]\n[00:01]A\n[00:00.10]B")

        assertEquals(listOf(0L, 800L), lines.map { it.startMs })
        assertEquals(listOf("B", "A"), lines.map { it.text })
    }

    @Test
    fun `rejects plain text and drops empty timestamped lines`() {
        assertTrue(LrcParser.parse("没有同步时间\n[ar:艺术家]").isEmpty())
        assertTrue(LrcParser.parse("[00:01]   \n[00:02]").isEmpty())
    }

    @Test
    fun `finds current line with binary search`() {
        val lines = LrcParser.parse("[00:01]A\n[00:03]B\n[00:08]C")

        assertEquals(-1, LrcParser.indexAt(lines, 999))
        assertEquals(0, LrcParser.indexAt(lines, 1_000))
        assertEquals(1, LrcParser.indexAt(lines, 7_999))
        assertEquals(2, LrcParser.indexAt(lines, 20_000))
        assertEquals(-1, LrcParser.indexAt(emptyList(), 20_000))
    }
}
