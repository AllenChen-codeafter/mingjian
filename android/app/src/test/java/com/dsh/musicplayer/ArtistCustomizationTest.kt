package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistCustomizationTest {
    @Test
    fun `名称会 trim 且只接受一到八十个字符`() {
        assertEquals("歌手", sanitizeArtistName("  歌手  "))
        assertNull(sanitizeArtistName(""))
        assertNull(sanitizeArtistName("   "))
        assertNull(sanitizeArtistName("a".repeat(81)))
        assertEquals(80, sanitizeArtistName("a".repeat(80))?.length)
    }

    @Test
    fun `重名比较 trim 忽略大小写但允许当前歌手自身`() {
        val current = listOf(
            ArtistSummary(name = "Alpha", albumIds = emptySet(), trackCount = 0),
            ArtistSummary(
                name = "显示名",
                albumIds = emptySet(),
                trackCount = 0,
                id = "custom:one",
                automaticAlbumIds = emptySet(),
                custom = true,
            ),
        )

        assertFalse(isArtistNameAvailable(" alpha ", null, current))
        assertFalse(isArtistNameAvailable("显示名", "custom:two", current))
        assertTrue(isArtistNameAvailable(" ALPHA ", current[0].id, current))
        assertTrue(isArtistNameAvailable("新名字", null, current))
        assertFalse(isArtistNameAvailable("   ", null, current))
    }

    @Test
    fun `派生 id 规范化空名称且保留实际大小写`() {
        assertEquals("name:甲", artistIdForName("  甲  "))
        assertEquals(artistIdForName(""), artistIdForName("未知艺术家"))
        assertEquals(artistIdForName(UNKNOWN_ARTIST_NAME), artistIdForName("unknown artist"))
        assertNotEquals(artistIdForName("Alpha"), artistIdForName("alpha"))
    }

    @Test
    fun `默认定制不创建额外歌手或关联`() {
        val customization = ArtistCustomization()

        assertNull(customization.displayName)
        assertTrue(customization.includedAlbumIds.isEmpty())
        assertTrue(customization.excludedAlbumIds.isEmpty())
        assertFalse(customization.custom)
        assertNull(customization.sortOrder)
        assertTrue(groupArtists(emptyList(), emptyList(), emptyMap()).isEmpty())
    }
}
