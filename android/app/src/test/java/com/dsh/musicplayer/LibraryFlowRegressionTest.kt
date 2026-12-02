package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM coverage for directory admission and UI-to-player source-index mapping. */
class LibraryFlowRegressionTest {
    @Test
    fun `损坏 CUE 不应吞掉同目录普通 WAV`() {
        // A broken CUE contributes no matched image, so its neighbouring ordinary WAV must remain.
        assertTrue(
            DirectoryImportPolicy.acceptsAudio(
                name = "ordinary.wav",
                mimeType = "audio/wav",
                isMatchedCueImage = false,
            ),
        )
    }

    @Test
    fun `有效 CUE 只排除已匹配镜像并保留 bonus WAV`() {
        assertFalse(
            DirectoryImportPolicy.acceptsAudio("image.wav", "audio/wav", isMatchedCueImage = true),
        )
        assertFalse(
            DirectoryImportPolicy.acceptsAudio("image", "audio/wav", isMatchedCueImage = true),
        )
        assertTrue(
            DirectoryImportPolicy.acceptsAudio("bonus.wav", "audio/wav", isMatchedCueImage = false),
        )
    }

    @Test
    fun `无扩展名音频和 DSD MIME 变体走一致的安全策略`() {
        assertTrue(DirectoryImportPolicy.acceptsAudio("track", "AUDIO/MPEG", isMatchedCueImage = false))
        assertFalse(DirectoryImportPolicy.acceptsAudio("track", "audio/x-dsd", isMatchedCueImage = false))
        assertFalse(DirectoryImportPolicy.acceptsAudio("track", "audio/x-dsf", isMatchedCueImage = false))
        assertFalse(DirectoryImportPolicy.acceptsAudio("track", "audio/x-dff", isMatchedCueImage = false))
    }

    @Test
    fun `交错目录与单曲的播放索引不会按过滤后位置错位`() {
        val tracks = listOf(
            track("single-a", directoryUri = null, album = "Single A"),
            track("folder-a-1", directoryUri = "content://tree/a", album = "Folder A"),
            track("single-b", directoryUri = null, album = "Single B"),
            track("folder-a-2", directoryUri = "content://tree/a", album = "Folder A"),
            track("folder-b-1", directoryUri = "content://tree/b", album = "Folder B"),
        )

        assertEquals(listOf(0, 2), playlistEntries(tracks).map { it.sourceIndex })
        val albums = groupAlbums(tracks).associateBy { it.id }
        assertEquals(listOf(1, 3), albums.getValue("directory:content://tree/a").indexes)
        assertEquals(listOf(4), albums.getValue("directory:content://tree/b").indexes)
    }

    @Test
    fun `按专辑原始索引倒序删除不会误删后续专辑`() {
        val tracks = listOf(
            track("a-1", directoryUri = "content://tree/a", album = "Folder A"),
            track("b-1", directoryUri = "content://tree/b", album = "Folder B"),
            track("a-2", directoryUri = "content://tree/a", album = "Folder A"),
            track("b-2", directoryUri = "content://tree/b", album = "Folder B"),
        )
        val deleteIndexes = groupAlbums(tracks)
            .single { it.id == "directory:content://tree/a" }
            .indexes
            .sortedDescending()
        val remaining = tracks.toMutableList().apply {
            deleteIndexes.forEach(::removeAt)
        }

        assertEquals(listOf("b-1", "b-2"), remaining.map { it.title })
        assertEquals(listOf(0, 1), groupAlbums(remaining).single().indexes)
    }

    @Test
    fun `专辑封面跳过空值且空输入没有幽灵专辑`() {
        val tracks = listOf(
            track("1", directoryUri = "content://tree/a", artworkUri = null),
            track("2", directoryUri = "content://tree/a", artworkUri = "content://cover/2"),
        )

        assertEquals("content://cover/2", groupAlbums(tracks).single().artworkUri)
        assertTrue(groupAlbums(emptyList()).isEmpty())
        assertTrue(playlistEntries(emptyList()).isEmpty())
    }

    private fun track(
        suffix: String,
        directoryUri: String?,
        album: String = "Album",
        artworkUri: String? = null,
    ) = TrackItem(
        uri = "content://audio/$suffix",
        title = suffix,
        artist = "Artist",
        album = album,
        artworkUri = artworkUri,
        directoryUri = directoryUri,
    )
}
