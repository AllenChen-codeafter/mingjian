package com.dsh.musicplayer

import java.util.UUID

internal const val DEFAULT_PLAYLIST_ID = "playlist-default"
internal const val MAX_PLAYLISTS = 50
internal const val MAX_PLAYLIST_NAME_LENGTH = 40

internal fun sanitizePlaylistName(value: String): String? =
    value.trim().takeIf { it.length in 1..MAX_PLAYLIST_NAME_LENGTH }

internal fun initialPlaylists(
    stored: List<Playlist>?,
    legacyKeys: List<String>?,
    migratedKeys: List<String>,
): List<Playlist> {
    val existing = stored
        ?.filter { it.id.isNotBlank() && it.name.isNotBlank() }
        ?.distinctBy { it.id }
        ?.take(MAX_PLAYLISTS)
    if (!existing.isNullOrEmpty()) return existing
    val keys = legacyKeys ?: migratedKeys
    return listOf(Playlist(DEFAULT_PLAYLIST_ID, "默认播放列表", normalizePlaylistKeys(keys)))
}

internal fun newPlaylist(
    name: String,
    playlists: List<Playlist>,
): Playlist? {
    val validName = sanitizePlaylistName(name) ?: return null
    if (playlists.size >= MAX_PLAYLISTS) return null
    if (playlists.any { it.name.equals(validName, ignoreCase = true) }) return null
    return Playlist(
        id = "playlist-${UUID.randomUUID()}",
        name = validName,
        keys = emptyList(),
    )
}

internal fun replacePlaylistKeys(
    playlists: List<Playlist>,
    playlistId: String,
    keys: List<String>,
): List<Playlist> = playlists.map { playlist ->
    if (playlist.id == playlistId) playlist.copy(keys = normalizePlaylistKeys(keys)) else playlist
}

internal fun removeKeysFromPlaylists(
    playlists: List<Playlist>,
    removedKeys: Set<String>,
): List<Playlist> = playlists.map { playlist ->
    if (playlist.keys.none { it in removedKeys }) {
        playlist
    } else {
        playlist.copy(keys = playlist.keys.filterNot { it in removedKeys })
    }
}
