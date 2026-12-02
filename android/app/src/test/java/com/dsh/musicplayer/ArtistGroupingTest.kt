package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistGroupingTest {
    @Test
    fun `多位歌手专辑出现在每位歌手名下`() {
        val tracks = listOf(
            track("one", "甲", "dir"),
            track("two", "乙", "dir"),
            track("three", "甲", "dir"),
            track("single", "单曲歌手", null),
        )

        val artists = groupArtists(tracks, emptyList())

        assertEquals(setOf("甲", "乙"), artists.map { it.name }.toSet())
        assertEquals(2, artists.single { it.name == "甲" }.trackCount)
        assertEquals(1, artists.single { it.name == "乙" }.trackCount)
        assertEquals(setOf("local:directory:dir"), artists.single { it.name == "甲" }.albumIds)
        assertEquals(artists[0].albumIds, artists[1].albumIds)
    }

    @Test
    fun `CUE分轨表演者为空时回退到专辑艺术家`() {
        val album = CueAlbum(
            id = "album",
            title = "专辑",
            artist = "专辑歌手",
            directoryUri = "dir",
            cueUri = "cue",
            audioUri = "audio",
            coverUri = null,
            tracks = listOf(
                CueTrack(1, "一", "", 0, 1000),
                CueTrack(3, "三", "客座歌手", 1000, null),
            ),
        )

        val artists = groupArtists(emptyList(), listOf(album))

        assertEquals(setOf("专辑歌手", "客座歌手"), artists.map { it.name }.toSet())
        assertEquals(1, artists.single { it.name == "专辑歌手" }.trackCount)
        assertEquals(setOf("cue:album"), artists.single { it.name == "客座歌手" }.albumIds)
    }

    @Test
    fun `空歌手统一为未知歌手并排在最后`() {
        val tracks = listOf(
            track("a", "", "b-dir"),
            track("b", "未知艺术家", "b-dir"),
            track("c", "甲", "a-dir"),
        )

        val artists = groupArtists(tracks, emptyList())

        assertEquals(listOf("甲", UNKNOWN_ARTIST_NAME), artists.map { it.name })
        assertEquals(2, artists.last().trackCount)
        assertTrue(localAlbumArtistNames(tracks.take(2)).contains(UNKNOWN_ARTIST_NAME))
    }

    @Test
    fun `重命名保持派生 id 和自动关联不变`() {
        val tracks = listOf(track("one", "甲", "dir"))
        val id = artistIdForName("甲")

        val artist = groupArtists(tracks, emptyList(), mapOf(
            id to ArtistCustomization(displayName = "新名字"),
        )).single()

        assertEquals(id, artist.id)
        assertEquals("新名字", artist.name)
        assertEquals(setOf("local:directory:dir"), artist.albumIds)
        assertEquals(artist.albumIds, artist.automaticAlbumIds)
        assertEquals(false, artist.custom)
    }

    @Test
    fun `添加跨歌手专辑并取消自动关联后只保留选择`() {
        val tracks = listOf(
            track("a1", "甲", "a-dir"),
            track("a2", "甲", "a-dir"),
            track("b1", "乙", "b-dir"),
            track("b2", "乙", "b-dir"),
            track("b3", "乙", "b-dir"),
        )
        val id = artistIdForName("甲")
        val automatic = setOf("local:directory:a-dir")
        val included = setOf("local:directory:b-dir")

        val artist = groupArtists(tracks, emptyList(), mapOf(
            id to ArtistCustomization(includedAlbumIds = included, excludedAlbumIds = automatic),
        )).single { it.id == id }

        assertEquals(included, artist.albumIds)
        assertEquals(automatic, artist.automaticAlbumIds)
        assertEquals(3, artist.trackCount)
    }

    @Test
    fun `手动额外关联计整张专辑且不减去其他歌手`() {
        val tracks = listOf(
            track("a1", "甲", "a-dir"),
            track("a2", "甲", "a-dir"),
            track("b1", "乙", "b-dir"),
            track("b2", "丙", "b-dir"),
            track("b3", "乙", "b-dir"),
        )
        val customizations = mapOf(
            artistIdForName("甲") to ArtistCustomization(
                includedAlbumIds = setOf("local:directory:b-dir"),
            ),
        )

        val artists = groupArtists(tracks, emptyList(), customizations)

        assertEquals(5, artists.single { it.name == "甲" }.trackCount)
        assertEquals(2, artists.single { it.name == "乙" }.trackCount)
        assertEquals(1, artists.single { it.name == "丙" }.trackCount)
        assertTrue(artists.single { it.name == "乙" }.albumIds.contains("local:directory:b-dir"))
    }

    @Test
    fun `清空自动专辑后保留歌手以便重新关联且不影响其他歌手`() {
        val tracks = listOf(
            track("one", "甲", "dir"),
            track("two", "乙", "dir"),
            track("three", "甲", "dir"),
        )
        val albumId = "local:directory:dir"
        val customizations = mapOf(
            artistIdForName("甲") to ArtistCustomization(excludedAlbumIds = setOf(albumId)),
        )

        val artists = groupArtists(tracks, emptyList(), customizations)

        assertEquals(setOf("甲", "乙"), artists.map { it.name }.toSet())
        val cleared = artists.single { it.name == "甲" }
        assertTrue(cleared.albumIds.isEmpty())
        assertEquals(setOf(albumId), cleared.automaticAlbumIds)
        assertEquals(0, cleared.trackCount)
        assertEquals(setOf(albumId), artists.single { it.name == "乙" }.albumIds)
        assertEquals(1, artists.single { it.name == "乙" }.trackCount)
    }

    @Test
    fun `原自动专辑删除后仍保留派生歌手的手动关联`() {
        val albumB = "local:directory:b-dir"
        val id = artistIdForName("甲")
        val customizations = mapOf(
            id to ArtistCustomization(includedAlbumIds = setOf(albumB)),
        )
        val remainingTracks = listOf(
            track("two", "乙", "b-dir"),
            track("three", "乙", "b-dir"),
        )

        val artists = groupArtists(remainingTracks, emptyList(), customizations)

        val artist = artists.single { it.id == id }
        assertEquals("甲", artist.name)
        assertEquals(setOf(albumB), artist.albumIds)
        assertTrue(artist.automaticAlbumIds.isEmpty())
        assertEquals(2, artist.trackCount)
        assertTrue(!artist.custom)
        assertEquals(setOf(albumB), artists.single { it.name == "乙" }.albumIds)
    }

    @Test
    fun `无自动来源的重命名派生歌手保留空摘要`() {
        val id = artistIdForName("原歌手")
        val artist = groupArtists(emptyList(), emptyList(), mapOf(
            id to ArtistCustomization(displayName = "新歌手"),
        )).single()

        assertEquals(id, artist.id)
        assertEquals("新歌手", artist.name)
        assertTrue(artist.albumIds.isEmpty())
        assertEquals(0, artist.trackCount)
        assertTrue(!artist.custom)
    }

    @Test
    fun `custom 空歌手也显示且缺失专辑引用不计数`() {
        val artist = groupArtists(emptyList(), emptyList(), mapOf(
            "custom:test" to ArtistCustomization(
                displayName = "我的歌手",
                includedAlbumIds = setOf("cue:missing"),
                custom = true,
            ),
        )).single()

        assertEquals("custom:test", artist.id)
        assertEquals("我的歌手", artist.name)
        assertTrue(artist.custom)
        assertTrue(artist.albumIds.isEmpty())
        assertTrue(artist.automaticAlbumIds.isEmpty())
        assertEquals(0, artist.trackCount)
    }

    @Test
    fun `未知歌手重命名后按新名称正常排序且 id 不变`() {
        val tracks = listOf(
            track("unknown", "", "b-dir"),
            track("known", "甲", "a-dir"),
        )
        val unknownId = artistIdForName(UNKNOWN_ARTIST_NAME)

        val artists = groupArtists(tracks, emptyList(), mapOf(
            unknownId to ArtistCustomization(displayName = "Aaa"),
        ))

        assertEquals(listOf("Aaa", "甲"), artists.map { it.name })
        assertEquals(unknownId, artists.first().id)
    }

    @Test
    fun `显式歌手顺序优先且未知歌手也可自由排列`() {
        val tracks = listOf(
            track("a", "甲", "a-dir"),
            track("b", "乙", "b-dir"),
            track("unknown", "", "unknown-dir"),
        )
        val aId = artistIdForName("甲")
        val bId = artistIdForName("乙")
        val unknownId = artistIdForName(UNKNOWN_ARTIST_NAME)

        val artists = groupArtists(
            tracks,
            emptyList(),
            mapOf(
                aId to ArtistCustomization(sortOrder = 2),
                bId to ArtistCustomization(sortOrder = 0),
                unknownId to ArtistCustomization(sortOrder = 1),
            ),
        )

        assertEquals(listOf("乙", UNKNOWN_ARTIST_NAME, "甲"), artists.map { it.name })
        assertEquals(listOf(0, 1, 2), artists.map { it.sortOrder })
    }

    private fun track(uri: String, artist: String, directoryUri: String?) = TrackItem(
        uri = uri,
        title = uri,
        artist = artist,
        album = "专辑",
        directoryUri = directoryUri,
    )
}
