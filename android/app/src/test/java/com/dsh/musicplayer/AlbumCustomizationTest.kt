package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumCustomizationTest {
    @Test
    fun `定制模型默认没有标题且未星标`() {
        val customization = AlbumCustomization()

        assertNull(customization.title)
        assertFalse(customization.starred)
        assertNull(customization.sortOrder)
    }

    @Test
    fun `重命名会 trim 且保留有效标题`() {
        assertEquals("我的专辑", sanitizeAlbumTitle("  我的专辑\n"))
    }

    @Test
    fun `空白重命名被拒绝`() {
        assertNull(sanitizeAlbumTitle(""))
        assertNull(sanitizeAlbumTitle(" \t\n "))
    }

    @Test
    fun `八十字标题接受且八十一字拒绝`() {
        assertEquals("专".repeat(80), sanitizeAlbumTitle("专".repeat(80)))
        assertNull(sanitizeAlbumTitle("专".repeat(81)))
    }

    @Test
    fun `trim 后长度才是八十字校验依据`() {
        assertEquals("专".repeat(80), sanitizeAlbumTitle("  ${"专".repeat(80)}  "))
    }

    @Test
    fun `定制 key 与统一专辑列表 ID 完全一致`() {
        assertEquals(
            "local:directory:content://tree/214",
            localAlbumCustomizationKey("content://tree/214"),
        )
        assertEquals("cue:cue-abc123", cueAlbumCustomizationKey("cue-abc123"))
    }

    @Test
    fun `星标和标题可以独立保留`() {
        val renamed = AlbumCustomization(title = "名称", starred = true)

        assertTrue(renamed.copy(title = null).starred)
        assertEquals("名称", renamed.copy(starred = false).title)
    }
}
