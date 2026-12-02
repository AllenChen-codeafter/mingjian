package com.dsh.musicplayer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** SharedPreferences-backed persistence for the local library and radio favourites. */
class LibraryStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    @Synchronized
    fun loadTracks(): List<TrackItem> {
        val json = preferences.getString(KEY_TRACKS, null) ?: return emptyList()
        return try {
            val array = JSONArray(json)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val uri = item.optString(KEY_URI).trim()
                    if (uri.isEmpty()) continue
                    add(
                        TrackItem(
                            uri = uri,
                            title = item.optString(KEY_TITLE).ifBlank { uri },
                            artist = item.optString(KEY_ARTIST),
                            album = item.optString(KEY_ALBUM),
                            artworkUri = item.optNullableString(KEY_ARTWORK_URI),
                            directoryUri = item.optNullableString(KEY_DIRECTORY_URI),
                        ),
                    )
                }
            }.distinctBy { it.uri }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun saveTracks(tracks: List<TrackItem>) {
        val array = JSONArray()
        tracks.distinctBy { it.uri }.forEach { track ->
            array.put(
                JSONObject()
                    .put(KEY_URI, track.uri)
                    .put(KEY_TITLE, track.title)
                    .put(KEY_ARTIST, track.artist)
                    .put(KEY_ALBUM, track.album)
                    .put(KEY_ARTWORK_URI, track.artworkUri ?: JSONObject.NULL)
                    .put(KEY_DIRECTORY_URI, track.directoryUri ?: JSONObject.NULL),
            )
        }
        preferences.edit().putString(KEY_TRACKS, array.toString()).apply()
    }

    /** Null means legacy/missing storage; an explicitly saved empty array remains empty. */
    @Synchronized
    fun loadPlaylistKeys(): List<String>? {
        val json = preferences.getString(KEY_PLAYLIST_KEYS, null) ?: return null
        return try {
            val array = JSONArray(json)
            normalizePlaylistKeys(buildList {
                for (index in 0 until array.length()) {
                    val key = array.opt(index) as? String ?: continue
                    if (key.isNotBlank()) add(key)
                }
            })
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun savePlaylistKeys(keys: List<String>) {
        val array = JSONArray()
        normalizePlaylistKeys(keys).forEach { array.put(it) }
        preferences.edit().putString(KEY_PLAYLIST_KEYS, array.toString()).apply()
    }

    /** Null means no multi-playlist data exists yet; callers migrate the legacy playlist key list. */
    @Synchronized
    fun loadPlaylists(): List<Playlist>? {
        val json = preferences.getString(KEY_PLAYLISTS, null) ?: return null
        return try {
            val array = JSONArray(json)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val id = item.optString("id").trim()
                    val name = item.optString("name").trim()
                    if (id.isEmpty() || name.isEmpty()) continue
                    val keys = mutableListOf<String>()
                    val keyArray = item.optJSONArray("keys") ?: JSONArray()
                    for (keyIndex in 0 until keyArray.length()) {
                        val key = keyArray.optString(keyIndex).trim()
                        if (key.isNotEmpty()) keys += key
                    }
                    add(
                        Playlist(
                            id = id,
                            name = name.take(MAX_PLAYLIST_NAME_LENGTH),
                            keys = normalizePlaylistKeys(keys),
                        ),
                    )
                }
            }.distinctBy { it.id }.take(MAX_PLAYLISTS)
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun savePlaylists(playlists: List<Playlist>) {
        val array = JSONArray()
        playlists.distinctBy { it.id }.take(MAX_PLAYLISTS).forEach { playlist ->
            val keys = JSONArray()
            normalizePlaylistKeys(playlist.keys).forEach { keys.put(it) }
            array.put(
                JSONObject()
                    .put("id", playlist.id)
                    .put("name", playlist.name)
                    .put("keys", keys),
            )
        }
        preferences.edit().putString(KEY_PLAYLISTS, array.toString()).apply()
    }

    @Synchronized
    fun loadActivePlaylistId(): String? =
        preferences.getString(KEY_ACTIVE_PLAYLIST_ID, null)?.takeIf { it.isNotBlank() }

    @Synchronized
    fun saveActivePlaylistId(id: String) {
        preferences.edit().putString(KEY_ACTIVE_PLAYLIST_ID, id).apply()
    }

    @Synchronized
    fun loadStations(): List<RadioStation> {
        val json = preferences.getString(KEY_STATIONS, null) ?: return emptyList()
        return try {
            val array = JSONArray(json)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val url = item.optString(KEY_URL).trim()
                    if (url.isEmpty()) continue
                    add(
                        RadioStation(
                            id = item.optString(KEY_ID).ifBlank { url },
                            name = item.optString(KEY_NAME).ifBlank { "未命名电台" },
                            url = url,
                        ),
                    )
                }
            }.distinctBy { it.url }.take(MAX_STATIONS)
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun saveStations(stations: List<RadioStation>) {
        val array = JSONArray()
        stations.distinctBy { it.url }.take(MAX_STATIONS).forEach { station ->
            array.put(
                JSONObject()
                    .put(KEY_ID, station.id)
                    .put(KEY_NAME, station.name)
                    .put(KEY_URL, station.url),
            )
        }
        preferences.edit().putString(KEY_STATIONS, array.toString()).apply()
    }

    @Synchronized
    fun loadCueAlbums(): List<CueAlbum> {
        val json = preferences.getString(KEY_CUE_ALBUMS, null) ?: return emptyList()
        return try {
            val array = JSONArray(json)
            buildList {
                albumLoop@ for (albumIndex in 0 until array.length()) {
                    val item = array.optJSONObject(albumIndex) ?: continue
                    val id = item.optString(KEY_CUE_ID).trim()
                    val audioUri = item.optString(KEY_CUE_AUDIO_URI).trim()
                    val trackArray = item.optJSONArray(KEY_CUE_TRACKS) ?: continue
                    val tracks = mutableListOf<CueTrack>()
                    for (trackIndex in 0 until trackArray.length()) {
                        val track = trackArray.optJSONObject(trackIndex) ?: continue@albumLoop
                        val startMs = track.optLong(KEY_CUE_START_MS, -1L)
                        val endMs = if (track.isNull(KEY_CUE_END_MS)) null
                        else track.optLong(KEY_CUE_END_MS, -1L)
                        val number = track.optInt(KEY_CUE_NUMBER, -1)
                        if (number <= 0 || startMs < 0 || (endMs != null && endMs <= startMs)) {
                            continue@albumLoop
                        }
                        tracks += CueTrack(
                            number = number,
                            title = track.optString(KEY_CUE_TITLE).ifBlank { "曲目 %02d".format(number) },
                            performer = track.optString(KEY_CUE_PERFORMER),
                            startMs = startMs,
                            endMs = endMs,
                        )
                        if (tracks.size > MAX_CUE_TRACKS) continue@albumLoop
                    }
                    if (id.isEmpty() || audioUri.isEmpty() || tracks.isEmpty()) continue
                    if (!hasUniqueCueTrackNumbers(tracks)) continue
                    if (tracks.zipWithNext().any { (current, next) ->
                            current.endMs != next.startMs || next.startMs <= current.startMs
                        } || tracks.last().endMs != null
                    ) continue
                    add(
                        CueAlbum(
                            id = id,
                            title = item.optString(KEY_CUE_TITLE).ifBlank { "未知专辑" },
                            artist = item.optString(KEY_CUE_ARTIST).ifBlank { "未知艺术家" },
                            directoryUri = item.optString(KEY_CUE_DIRECTORY_URI),
                            cueUri = item.optString(KEY_CUE_URI),
                            audioUri = audioUri,
                            coverUri = if (item.isNull(KEY_CUE_COVER_URI)) null
                            else item.optString(KEY_CUE_COVER_URI).takeIf { it.isNotBlank() },
                            tracks = tracks,
                        ),
                    )
                    if (size >= MAX_CUE_ALBUMS) break
                }
            }.distinctBy { it.id }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun saveCueAlbums(albums: List<CueAlbum>) {
        val array = JSONArray()
        albums.distinctBy { it.id }.take(MAX_CUE_ALBUMS).forEach { album ->
            val tracks = JSONArray()
            album.tracks.take(MAX_CUE_TRACKS).forEach { track ->
                tracks.put(
                    JSONObject()
                        .put(KEY_CUE_NUMBER, track.number)
                        .put(KEY_CUE_TITLE, track.title)
                        .put(KEY_CUE_PERFORMER, track.performer)
                        .put(KEY_CUE_START_MS, track.startMs)
                        .put(KEY_CUE_END_MS, track.endMs ?: JSONObject.NULL),
                )
            }
            array.put(
                JSONObject()
                    .put(KEY_CUE_ID, album.id)
                    .put(KEY_CUE_TITLE, album.title)
                    .put(KEY_CUE_ARTIST, album.artist)
                    .put(KEY_CUE_DIRECTORY_URI, album.directoryUri)
                    .put(KEY_CUE_URI, album.cueUri)
                    .put(KEY_CUE_AUDIO_URI, album.audioUri)
                    .put(KEY_CUE_COVER_URI, album.coverUri ?: JSONObject.NULL)
                    .put(KEY_CUE_TRACKS, tracks),
            )
        }
        preferences.edit().putString(KEY_CUE_ALBUMS, array.toString()).apply()
    }

    companion object {
        const val MAX_STATIONS = 50
        private const val MAX_CUE_ALBUMS = 100
        private const val MAX_CUE_TRACKS = 999
        private const val PREFERENCES_NAME = "music_player_library"
        private const val KEY_TRACKS = "tracks"
        private const val KEY_PLAYLIST_KEYS = "playlist_keys"
        private const val KEY_PLAYLISTS = "playlists_v2"
        private const val KEY_ACTIVE_PLAYLIST_ID = "active_playlist_id"
        private const val KEY_STATIONS = "stations"
        private const val KEY_URI = "uri"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"
        private const val KEY_ALBUM = "album"
        private const val KEY_ARTWORK_URI = "artwork_uri"
        private const val KEY_DIRECTORY_URI = "directory_uri"
        private const val KEY_ID = "id"
        private const val KEY_NAME = "name"
        private const val KEY_URL = "url"
        private const val KEY_CUE_ALBUMS = "cue_albums"
        private const val KEY_CUE_ID = "id"
        private const val KEY_CUE_TITLE = "title"
        private const val KEY_CUE_ARTIST = "artist"
        private const val KEY_CUE_PERFORMER = "performer"
        private const val KEY_CUE_DIRECTORY_URI = "directory_uri"
        private const val KEY_CUE_URI = "cue_uri"
        private const val KEY_CUE_AUDIO_URI = "audio_uri"
        private const val KEY_CUE_COVER_URI = "cover_uri"
        private const val KEY_CUE_TRACKS = "tracks"
        private const val KEY_CUE_NUMBER = "number"
        private const val KEY_CUE_START_MS = "start_ms"
        private const val KEY_CUE_END_MS = "end_ms"
    }
}

private fun JSONObject.optNullableString(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }
