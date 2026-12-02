package com.dsh.musicplayer

data class TrackItem(
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUri: String? = null,
    val directoryUri: String? = null,
)

data class CueTrack(
    val number: Int,
    val title: String,
    val performer: String,
    val startMs: Long,
    val endMs: Long?,
) {
    val durationMs: Long?
        get() = endMs?.let { it - startMs }
}

data class CueAlbum(
    val id: String,
    val title: String,
    val artist: String,
    val directoryUri: String,
    val cueUri: String,
    val audioUri: String,
    val coverUri: String?,
    val tracks: List<CueTrack>,
)

data class AlbumCustomization(
    val title: String? = null,
    val starred: Boolean = false,
    val sortOrder: Int? = null,
)

internal fun <T> List<T>.moveElement(fromIndex: Int, toIndex: Int): List<T> {
    require(fromIndex in indices && toIndex in indices)
    if (fromIndex == toIndex) return this
    return toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
}

internal fun <T> List<T>.moveElementWithinGroup(
    fromIndex: Int,
    toIndex: Int,
    sameGroup: (T, T) -> Boolean,
): List<T> {
    require(fromIndex in indices && toIndex in indices)
    val source = this[fromIndex]
    val group = indices.filter { sameGroup(source, this[it]) }
    return moveElement(fromIndex, toIndex.coerceIn(group.first(), group.last()))
}

internal fun withAlbumSortOrder(
    customizations: Map<String, AlbumCustomization>,
    albumIds: List<String>,
    orderedAlbumIds: List<String>,
): Map<String, AlbumCustomization>? {
    val expectedIds = albumIds.toSet()
    if (orderedAlbumIds.size != expectedIds.size || orderedAlbumIds.toSet() != expectedIds) return null
    val updated = customizations.toMutableMap()
    orderedAlbumIds.forEachIndexed { index, id ->
        updated[id] = (updated[id] ?: AlbumCustomization()).copy(sortOrder = index)
    }
    return updated
}

internal fun sanitizeAlbumTitle(value: String): String? = value.trim().takeIf { it.length in 1..80 }

internal fun localPlaylistKey(uri: String): String = "local:$uri"

internal fun cuePlaylistKey(albumId: String, number: Int): String = "cue:$albumId:$number"

internal fun localAlbumCustomizationKey(directoryUri: String): String = "local:directory:$directoryUri"

internal fun cueAlbumCustomizationKey(albumId: String): String = "cue:$albumId"

data class RadioStation(
    val id: String,
    val name: String,
    val url: String,
)

data class Playlist(
    val id: String,
    val name: String,
    val keys: List<String>,
)

data class NowPlaying(
    val title: String,
    val subtitle: String,
    val isRadio: Boolean,
    val artworkUri: String? = null,
)

data class ImportFeedbackEvent(
    val sequence: Long,
    val success: Boolean,
    val foreground: Boolean,
)
