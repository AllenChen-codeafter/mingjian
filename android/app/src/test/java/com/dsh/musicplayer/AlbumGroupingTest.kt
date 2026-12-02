package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class AlbumGroupingTest {
    @Test
    fun `同一目录的不同艺术家曲目仍是一整张专辑`() {
        val tracks = listOf(
            track("1", "甲", "content://folder", "content://cover.jpg"),
            track("2", "乙", "content://folder", "content://cover.jpg"),
        )
        val albums = groupAlbums(tracks)
        assertEquals(1, albums.size)
        assertEquals("多位艺术家", albums.single().artist)
        assertEquals(listOf(0, 1), albums.single().indexes)
        assertEquals("content://cover.jpg", albums.single().artworkUri)
    }

    @Test
    fun `不同目录不会合并`() {
        val tracks = listOf(
            track("1", "甲", "content://one", null),
            track("2", "甲", "content://two", null),
        )
        assertEquals(2, groupAlbums(tracks).size)
    }

    @Test
    fun `播放列表单曲不会生成专辑`() {
        val tracks = listOf(
            track("1", "甲", null, null),
            track("2", "乙", null, null),
        )
        assertEquals(0, groupAlbums(tracks).size)
    }

    @Test
    fun `专辑库只统计目录歌曲并保留原索引`() {
        val tracks = listOf(
            track("single", "甲", null, null),
            track("album", "乙", "content://folder", null),
        )
        val albums = groupAlbums(tracks)
        assertEquals(1, albums.size)
        assertEquals(listOf(1), albums.single().indexes)
    }

    @Test
    fun `文件夹歌曲不进入单曲播放列表且保留原索引`() {
        val tracks = listOf(
            track("1", "甲", null, null),
            track("2", "乙", "content://folder", "content://cover.jpg"),
            track("3", "丙", null, null),
        )
        val playlist = playlistEntries(tracks)
        assertEquals(2, playlist.size)
        assertEquals(listOf(0, 2), playlist.map { it.sourceIndex })
    }

    @Test
    fun `目录专辑优先使用真实文件夹名`() {
        assertEquals("Download", resolveDirectoryAlbumName(" Actual Album ", " Download "))
    }

    @Test
    fun `缺失或未知专辑标签才回退到目录名`() {
        assertEquals("Folder Album", resolveDirectoryAlbumName(null, "Folder Album"))
        assertEquals("Folder Album", resolveDirectoryAlbumName("未知专辑", "Folder Album"))
        assertEquals("Folder Album", resolveDirectoryAlbumName("Unknown Album", "Folder Album"))
    }

    @Test
    fun `数字目录名会用于新 CUE 和旧未知专辑且不会被当成空值`() {
        assertEquals("214", resolveDirectoryAlbumName("", "214"))
        assertEquals("191", resolveDirectoryAlbumName("未知专辑", "191"))
        assertEquals("191", resolveDirectoryAlbumName(null, " 191 "))
    }

    @Test
    fun `数字文件夹名保留且优先于内嵌专辑名`() {
        assertEquals("214", resolveDirectoryAlbumName("CUE 专辑", "214"))
        assertEquals("214", resolveDirectoryAlbumName(" 191 ", "214"))
    }

    @Test
    fun `目录名缺失时才使用有效内嵌专辑名`() {
        assertEquals("Actual Album", resolveDirectoryAlbumName(" Actual Album ", " "))
    }

    @Test
    fun `目录名也为空时保持明确占位`() {
        assertEquals("未知专辑", resolveDirectoryAlbumName("", " "))
    }

    private fun track(
        suffix: String,
        artist: String,
        directoryUri: String?,
        artworkUri: String?,
    ) = TrackItem(
        uri = "content://track/$suffix",
        title = "歌曲 $suffix",
        artist = artist,
        album = "测试专辑",
        artworkUri = artworkUri,
        directoryUri = directoryUri,
    )
}
