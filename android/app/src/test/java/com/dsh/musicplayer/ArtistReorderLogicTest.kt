package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArtistReorderLogicTest {
    @Test
    fun `排序写连续 index 并保留其他定制和未列出历史项`() {
        val aId = artistIdForName("甲")
        val bId = artistIdForName("乙")
        val customId = "custom:artist"
        val staleId = "custom:stale"
        val a = ArtistCustomization(
            displayName = "显示甲",
            includedAlbumIds = setOf("local:directory:included"),
            excludedAlbumIds = setOf("local:directory:excluded"),
            sortOrder = 99,
        )
        val custom = ArtistCustomization(displayName = "自定义", custom = true)
        val stale = ArtistCustomization(displayName = "历史", custom = true)

        val updated = withArtistSortOrder(
            mapOf(aId to a, customId to custom, staleId to stale),
            listOf(aId, bId, customId),
            listOf(customId, aId, bId),
        )!!

        assertEquals(0, updated.getValue(customId).sortOrder)
        assertEquals(1, updated.getValue(aId).sortOrder)
        assertEquals(2, updated.getValue(bId).sortOrder)
        assertEquals(a.copy(sortOrder = 1), updated.getValue(aId))
        assertEquals(custom.copy(sortOrder = 0), updated.getValue(customId))
        assertEquals(stale, updated.getValue(staleId))
        assertEquals(ArtistCustomization(sortOrder = 2), updated.getValue(bId))
    }

    @Test
    fun `缺失额外或重复歌手 ID 都拒绝整次排序`() {
        val current = listOf("name:a", "name:b")

        assertNull(withArtistSortOrder(emptyMap(), current, listOf("name:a")))
        assertNull(withArtistSortOrder(emptyMap(), current, listOf("name:a", "name:b", "name:c")))
        assertNull(withArtistSortOrder(emptyMap(), current, listOf("name:a", "name:a")))
        assertNull(withArtistSortOrder(emptyMap(), current, listOf("name:a", "name:a", "name:b")))
    }

    @Test
    fun `旧 JSON 默认顺序为空且负顺序规范化为默认`() {
        assertNull(ArtistCustomization().sortOrder)
        assertNull(normalizeArtistSortOrder(null))
        assertNull(normalizeArtistSortOrder(-1))
        assertEquals(0, normalizeArtistSortOrder(0))
        assertEquals(7, normalizeArtistSortOrder(7))
        assertEquals(
            ArtistCustomization(),
            ArtistCustomization(sortOrder = -1).copy(
                sortOrder = normalizeArtistSortOrder(-1),
            ),
        )
    }
}
