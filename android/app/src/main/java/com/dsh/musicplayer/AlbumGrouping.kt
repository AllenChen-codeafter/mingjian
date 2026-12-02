package com.dsh.musicplayer

internal data class PlaylistEntry(
    val key: String,
    val sourceIndex: Int,
    val track: TrackItem,
    val cueAlbumId: String? = null,
    val cueTrackIndex: Int? = null,
)

/** Legacy single-track view; directory and CUE tracks are never admitted implicitly. */
internal fun playlistEntries(tracks: List<TrackItem>): List<PlaylistEntry> = tracks
    .mapIndexedNotNull { index, track ->
        if (track.directoryUri != null) null
        else PlaylistEntry(localPlaylistKey(track.uri), index, track)
    }

internal fun playlistEntries(
    tracks: List<TrackItem>,
    cueAlbums: List<CueAlbum>,
    keys: List<String>,
): List<PlaylistEntry> {
    val local = tracks.mapIndexed { index, track -> localPlaylistKey(track.uri) to (index to track) }.toMap()
    val cue = buildMap {
        cueAlbums.forEach { album ->
            album.tracks.forEachIndexed { index, track ->
                val key = cuePlaylistKey(album.id, track.number)
                put(key, Triple(album, index, track))
            }
        }
    }
    return normalizePlaylistKeys(keys).mapNotNull { key ->
        local[key]?.let { (index, track) ->
            return@mapNotNull PlaylistEntry(key = key, sourceIndex = index, track = track)
        }
        cue[key]?.let { (album, index, track) ->
            PlaylistEntry(
                key = key,
                sourceIndex = -1,
                track = TrackItem(
                    uri = key,
                    title = track.title,
                    artist = track.performer.ifBlank { album.artist },
                    album = album.title,
                    artworkUri = album.coverUri,
                ),
                cueAlbumId = album.id,
                cueTrackIndex = index,
            )
        }
    }
}

internal data class AlbumEntry(
    val id: String,
    val name: String,
    val artist: String,
    val indexes: List<Int>,
    val artworkUri: String?,
)

internal fun isUnknownAlbumName(albumName: String?): Boolean {
    val album = albumName?.trim().orEmpty()
    return album.isEmpty() || album == "未知专辑" || album.equals("unknown album", ignoreCase = true)
}

internal fun resolveDirectoryAlbumName(embeddedAlbum: String?, directoryName: String): String {
    val directory = directoryName.trim()
    if (directory.isNotEmpty()) return directory
    if (!isUnknownAlbumName(embeddedAlbum)) return embeddedAlbum?.trim().orEmpty()
    return "未知专辑"
}

/** Only directory imports belong to the album library; individual files stay in the playlist. */
internal fun groupAlbums(tracks: List<TrackItem>): List<AlbumEntry> = tracks
    .mapIndexed { index, track -> index to track }
    .filter { (_, track) -> track.directoryUri != null }
    .groupBy { (_, track) -> "directory:${track.directoryUri}" }
    .map { (id, entries) ->
        val albumTracks = entries.map { it.second }
        val artists = albumTracks.map { it.artist }.distinct()
        AlbumEntry(
            id = id,
            name = albumTracks.first().album.ifBlank { "未知专辑" },
            artist = if (albumTracks.first().directoryUri != null && artists.size > 1) {
                "多位艺术家"
            } else {
                artists.firstOrNull().orEmpty().ifBlank { "未知艺术家" }
            },
            indexes = entries.map { it.first },
            artworkUri = albumTracks.firstNotNullOfOrNull { it.artworkUri },
        )
    }
