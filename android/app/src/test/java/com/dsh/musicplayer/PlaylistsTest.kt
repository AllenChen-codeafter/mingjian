package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistsTest {
    @Test
    fun `旧单列表迁移为默认播放列表`() {
        val list = initialPlaylists(
            stored = null,
            legacyKeys = listOf("local:a", "local:b"),
            migratedKeys = emptyList(),
        )
        assertEquals(1, list.size)
        assertEquals(DEFAULT_PLAYLIST_ID, list[0].id)
        assertEquals(listOf("local:a", "local:b"), list[0].keys)
    }

    @Test
    fun `已有多个列表优先于旧键`() {
        val stored = listOf(Playlist("p1", "通勤", listOf("local:a")))
        assertEquals(stored, initialPlaylists(stored, listOf("local:b"), emptyList()))
    }

    @Test
    fun `新建列表校验名称和重复`() {
        val existing = listOf(Playlist("p1", "通勤", emptyList()))
        assertEquals("通勤", newPlaylist("  通勤  ", emptyList())?.name)
        assertNull(newPlaylist("通勤", existing))
        assertNull(newPlaylist("   ", existing))
        assertTrue(newPlaylist("睡前", existing)?.keys?.isEmpty() == true)
    }

    @Test
    fun `切换列表只替换目标列表的键`() {
        val lists = listOf(
            Playlist("p1", "A", listOf("local:a")),
            Playlist("p2", "B", listOf("local:b")),
        )
        val updated = replacePlaylistKeys(lists, "p2", listOf("local:c", "local:c"))
        assertEquals(listOf("local:a"), updated[0].keys)
        assertEquals(listOf("local:c"), updated[1].keys)
    }

    @Test
    fun `删除歌曲会从所有播放列表清理`() {
        val lists = listOf(
            Playlist("p1", "A", listOf("local:a", "local:b")),
            Playlist("p2", "B", listOf("local:b", "local:c")),
        )
        val updated = removeKeysFromPlaylists(lists, setOf("local:b"))
        assertEquals(listOf("local:a"), updated[0].keys)
        assertEquals(listOf("local:c"), updated[1].keys)
    }
}
