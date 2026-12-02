package com.dsh.musicplayer

internal const val MAX_PLAYLIST_KEYS = 2_000

/** Ordered, stable references; unresolved references are retained for a later re-import. */
internal fun normalizePlaylistKeys(keys: List<String>): List<String> = keys
    .filter { it.isNotBlank() }
    .distinct()
    .take(MAX_PLAYLIST_KEYS)

internal fun migrateSingleTrackPlaylistKeys(tracks: List<TrackItem>): List<String> = tracks
    .filter { it.directoryUri == null }
    .map { localPlaylistKey(it.uri) }
    .let(::normalizePlaylistKeys)

/** Keep surviving numbers for a same-id re-import, even when audioUri/clipping metadata changes. */
internal fun playlistKeysAfterCueReimport(
    keys: List<String>,
    previousAlbums: List<CueAlbum>,
    updatedAlbums: List<CueAlbum>,
    reimportedAlbumIds: Set<String>,
): List<String> {
    val previousReferences = previousAlbums
        .filter { it.id in reimportedAlbumIds }
        .flatMap { album -> album.tracks.map { cuePlaylistKey(album.id, it.number) to (album.id to it.number) } }
        .toMap()
    val newAlbums = updatedAlbums.filter { it.id in reimportedAlbumIds }.associateBy { it.id }
    return normalizePlaylistKeys(keys).filter { key ->
        val reference = previousReferences[key] ?: return@filter true
        val (albumId, number) = reference
        newAlbums[albumId]?.tracks?.any { it.number == number } == true
    }
}

internal fun hasUniqueCueTrackNumbers(tracks: List<CueTrack>): Boolean =
    tracks.map { it.number }.distinct().size == tracks.size
