package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistEntriesTest {
    @Test
    fun `key 与 MediaItem 标识格式一致且保留 URI`() {
        assertEquals("local:content://audio/a", localPlaylistKey("content://audio/a"))
        assertEquals("cue:cue-album:7", cuePlaylistKey("cue-album", 7))
    }

    @Test
    fun `缺失存储迁移只按原顺序接收旧单曲`() {
        val tracks = listOf(
            track("single-a", directoryUri = null),
            track("folder", directoryUri = "content://tree/folder"),
            track("single-b", directoryUri = null),
        )

        assertEquals(
            listOf("local:content://audio/single-a", "local:content://audio/single-b"),
            migrateSingleTrackPlaylistKeys(tracks),
        )
    }

    @Test
    fun `显式空列表不触发迁移且混合解析也为空`() {
        val tracks = listOf(track("single", directoryUri = null))
        val normalized = normalizePlaylistKeys(emptyList())

        assertTrue(normalized.isEmpty())
        assertTrue(playlistEntries(tracks, listOf(cueAlbum("a", 1)), normalized).isEmpty())
    }

    @Test
    fun `混合列表按 key 排序且目录歌曲只能显式加入`() {
        val tracks = listOf(
            track("folder", directoryUri = "content://tree/folder"),
            track("single", directoryUri = null),
        )
        val album = cueAlbum("album", 2, 5)
        val keys = listOf(
            localPlaylistKey(tracks[1].uri),
            cuePlaylistKey(album.id, 5),
            localPlaylistKey(tracks[0].uri),
            cuePlaylistKey(album.id, 2),
        )

        val entries = playlistEntries(tracks, listOf(album), keys)

        assertEquals(keys, entries.map { it.key })
        assertEquals(listOf(1, -1, 0, -1), entries.map { it.sourceIndex })
        assertEquals(listOf(null, 1, null, 0), entries.map { it.cueTrackIndex })
        assertEquals("cue:album:5", entries[1].track.uri)
        assertEquals("Track 5", entries[1].track.title)
        assertEquals(2, tracks.size)
        assertEquals(2, album.tracks.size)
    }

    @Test
    fun `重复 key 去重且缺失引用保留给以后重导入`() {
        val single = track("single", directoryUri = null)
        val key = localPlaylistKey(single.uri)
        val missing = cuePlaylistKey("missing", 9)
        val keys = normalizePlaylistKeys(listOf(key, missing, key))

        assertEquals(listOf(key, missing), keys)
        assertEquals(listOf(key), playlistEntries(listOf(single), emptyList(), keys).map { it.key })
    }

    @Test
    fun `同一 CUE audioUri 的分轨由 number 独立标识且 number 无需连续`() {
        val album = cueAlbum("album", 2, 5, 9)

        val entries = playlistEntries(emptyList(), listOf(album), listOf(
            cuePlaylistKey(album.id, 9),
            cuePlaylistKey(album.id, 2),
            cuePlaylistKey(album.id, 5),
        ))

        assertEquals(listOf(2, 0, 1), entries.map { it.cueTrackIndex })
        assertEquals(listOf("Track 9", "Track 2", "Track 5"), entries.map { it.track.title })
        assertEquals(3, entries.map { it.key }.distinct().size)
        assertTrue(entries.all { it.track.uri == it.key })
    }

    @Test
    fun `同 id 重导入保留存在 number 并清理消失分轨`() {
        val previous = cueAlbum("album", 1, 2, 4)
        val other = cueAlbum("other", 7)
        val updated = previous.copy(audioUri = "content://audio/new", tracks = previous.tracks.filter { it.number != 2 })
        val localKey = localPlaylistKey("content://audio/single")
        val keys = listOf(
            localKey,
            cuePlaylistKey(previous.id, 1),
            cuePlaylistKey(previous.id, 2),
            cuePlaylistKey(previous.id, 4),
            cuePlaylistKey(other.id, 7),
        )

        val result = playlistKeysAfterCueReimport(
            keys,
            listOf(previous, other),
            listOf(updated, other),
            setOf(previous.id),
        )

        assertEquals(listOf(
            localKey,
            cuePlaylistKey(previous.id, 1),
            cuePlaylistKey(previous.id, 4),
            cuePlaylistKey(other.id, 7),
        ), result)
    }

    @Test
    fun `重导入允许 number 非连续但重复 number 无效`() {
        assertTrue(hasUniqueCueTrackNumbers(cueAlbum("a", 1, 3, 9).tracks))
        assertFalse(hasUniqueCueTrackNumbers(cueAlbum("a", 1, 3, 3).tracks))
    }

    @Test
    fun `旧 playlistEntries 重载继续过滤目录并保留源索引`() {
        val tracks = listOf(
            track("single-a", directoryUri = null),
            track("folder", directoryUri = "content://tree/folder"),
            track("single-b", directoryUri = null),
        )

        val entries = playlistEntries(tracks)
        assertEquals(listOf(0, 2), entries.map { it.sourceIndex })
        assertEquals(tracks.filter { it.directoryUri == null }.map { localPlaylistKey(it.uri) }, entries.map { it.key })
        assertNull(entries[0].cueAlbumId)
    }

    @Test
    fun `引用数量有上限且保持最先出现的顺序`() {
        val keys = (1..(MAX_PLAYLIST_KEYS + 5)).map { "local:content://audio/$it" }
        val result = normalizePlaylistKeys(keys)

        assertEquals(MAX_PLAYLIST_KEYS, result.size)
        assertEquals(keys.first(), result.first())
        assertEquals(keys[MAX_PLAYLIST_KEYS - 1], result.last())
    }

    private fun track(name: String, directoryUri: String?) = TrackItem(
        uri = "content://audio/$name",
        title = name,
        artist = "Artist",
        album = "Album",
        directoryUri = directoryUri,
    )

    private fun cueAlbum(id: String, vararg numbers: Int) = CueAlbum(
        id = id,
        title = "Cue Album",
        artist = "Cue Artist",
        directoryUri = "content://tree/$id",
        cueUri = "content://cue/$id",
        audioUri = "content://audio/shared-image",
        coverUri = null,
        tracks = numbers.mapIndexed { index, number ->
            CueTrack(
                number = number,
                title = "Track $number",
                performer = "Performer $number",
                startMs = index * 60_000L,
                endMs = if (index == numbers.lastIndex) null else (index + 1) * 60_000L,
            )
        },
    )
}
