package com.dsh.musicplayer

import java.util.Locale

internal const val UNKNOWN_ARTIST_NAME = "未知歌手"

internal data class ArtistSummary(
    val name: String,
    val albumIds: Set<String>,
    val trackCount: Int,
    val id: String = artistIdForName(name),
    val automaticAlbumIds: Set<String> = albumIds,
    val custom: Boolean = false,
    val sortOrder: Int? = null,
)

data class ArtistCustomization(
    val displayName: String? = null,
    val includedAlbumIds: Set<String> = emptySet(),
    val excludedAlbumIds: Set<String> = emptySet(),
    val custom: Boolean = false,
    val sortOrder: Int? = null,
)

internal fun artistIdForName(name: String): String = "name:${normalizedArtistName(name)}"

internal fun sanitizeArtistName(value: String): String? = value.trim().takeIf { it.length in 1..80 }

internal fun normalizeArtistSortOrder(value: Int?): Int? = value?.takeIf { it >= 0 }

internal fun withArtistSortOrder(
    customizations: Map<String, ArtistCustomization>,
    currentIds: List<String>,
    orderedIds: List<String>,
): Map<String, ArtistCustomization>? {
    val expectedIds = currentIds.toSet()
    if (orderedIds.size != expectedIds.size || orderedIds.toSet() != expectedIds) return null
    val updated = customizations.toMutableMap()
    orderedIds.forEachIndexed { index, id ->
        updated[id] = (updated[id] ?: ArtistCustomization()).copy(sortOrder = index)
    }
    return updated
}

internal fun isArtistNameAvailable(
    name: String,
    selfId: String?,
    currentArtists: List<ArtistSummary>,
): Boolean {
    val validName = sanitizeArtistName(name) ?: return false
    return currentArtists.none { artist ->
        artist.id != selfId && artist.name.trim().equals(validName, ignoreCase = true)
    }
}

internal fun normalizedArtistName(value: String?): String {
    val artist = value?.trim().orEmpty()
    return if (artist.isEmpty() || artist == "未知艺术家" || artist.equals("unknown artist", true)) {
        UNKNOWN_ARTIST_NAME
    } else {
        artist
    }
}

internal fun localAlbumArtistNames(tracks: List<TrackItem>): Set<String> = tracks
    .mapTo(linkedSetOf()) { normalizedArtistName(it.artist) }

internal fun cueAlbumArtistNames(album: CueAlbum): Set<String> = album.tracks
    .mapTo(linkedSetOf()) { normalizedArtistName(it.performer.ifBlank { album.artist }) }
    .ifEmpty { setOf(normalizedArtistName(album.artist)) }

internal fun groupArtists(
    tracks: List<TrackItem>,
    cueAlbums: List<CueAlbum>,
): List<ArtistSummary> = groupArtists(tracks, cueAlbums, emptyMap())

internal fun groupArtists(
    tracks: List<TrackItem>,
    cueAlbums: List<CueAlbum>,
    customizations: Map<String, ArtistCustomization>,
): List<ArtistSummary> {
    data class MutableArtist(
        val albumIds: MutableSet<String> = linkedSetOf(),
        val contributions: MutableMap<String, Int> = mutableMapOf(),
        var trackCount: Int = 0,
    )

    val artists = linkedMapOf<String, MutableArtist>()
    fun add(albumId: String, artistNames: Set<String>, trackCounts: Map<String, Int>) {
        artistNames.forEach { name ->
            val artist = artists.getOrPut(name) { MutableArtist() }
            artist.albumIds += albumId
            val contribution = trackCounts[name] ?: 0
            artist.contributions[albumId] = contribution
            artist.trackCount += contribution
        }
    }

    val localAlbums = groupAlbums(tracks)
    localAlbums.forEach { album ->
        val albumTracks = album.indexes.map { tracks[it] }
        val names = localAlbumArtistNames(albumTracks)
        val counts = albumTracks.groupingBy { normalizedArtistName(it.artist) }.eachCount()
        add("local:${album.id}", names, counts)
    }
    cueAlbums.forEach { album ->
        val names = cueAlbumArtistNames(album)
        val counts = album.tracks.groupingBy {
            normalizedArtistName(it.performer.ifBlank { album.artist })
        }.eachCount()
        add("cue:${album.id}", names, counts)
    }

    val availableAlbumIds = buildSet {
        localAlbums.forEach { add("local:${it.id}") }
        cueAlbums.forEach { add("cue:${it.id}") }
    }
    val fullAlbumTrackCounts = buildMap {
        localAlbums.forEach { put("local:${it.id}", it.indexes.size) }
        cueAlbums.forEach { put("cue:${it.id}", it.tracks.size) }
    }
    val automaticIds = artists.keys.mapTo(mutableSetOf(), ::artistIdForName)
    val result = mutableListOf<ArtistSummary>()

    artists.forEach { (automaticName, value) ->
        val id = artistIdForName(automaticName)
        val customization = customizations[id] ?: ArtistCustomization()
        val automaticAlbumIds = value.albumIds.toSet()
        val excluded = customization.excludedAlbumIds.intersect(automaticAlbumIds)
        val manuallyIncluded = customization.includedAlbumIds
            .filterTo(linkedSetOf()) { it in availableAlbumIds && it !in automaticAlbumIds }
        val selected = (automaticAlbumIds - excluded) + manuallyIncluded
        val removedContribution = excluded.sumOf { value.contributions[it] ?: 0 }
        val addedContribution = manuallyIncluded.sumOf { fullAlbumTrackCounts[it] ?: 0 }
        result += ArtistSummary(
            name = customization.displayName?.let(::sanitizeArtistName) ?: automaticName,
            albumIds = selected,
            trackCount = (value.trackCount - removedContribution + addedContribution).coerceAtLeast(0),
            id = id,
            automaticAlbumIds = automaticAlbumIds,
            custom = false,
            sortOrder = customization.sortOrder,
        )
    }

    customizations.forEach { (id, customization) ->
        if (id in automaticIds) return@forEach
        val included = customization.includedAlbumIds.filterTo(linkedSetOf()) { it in availableAlbumIds }
        when {
            customization.custom && id.startsWith("custom:") -> {
                val name = customization.displayName?.let(::sanitizeArtistName) ?: return@forEach
                result += ArtistSummary(
                    name = name,
                    albumIds = included,
                    trackCount = included.sumOf { fullAlbumTrackCounts[it] ?: 0 },
                    id = id,
                    automaticAlbumIds = emptySet(),
                    custom = true,
                    sortOrder = customization.sortOrder,
                )
            }
            !customization.custom && id.startsWith("name:") &&
                (customization.displayName != null || customization.includedAlbumIds.isNotEmpty()) -> {
                val customizedName = customization.displayName?.let(::sanitizeArtistName)
                if (customization.displayName != null && customizedName == null) return@forEach
                val name = customizedName ?: id.removePrefix("name:").ifBlank { UNKNOWN_ARTIST_NAME }
                result += ArtistSummary(
                    name = name,
                    albumIds = included,
                    trackCount = included.sumOf { fullAlbumTrackCounts[it] ?: 0 },
                    id = id,
                    automaticAlbumIds = emptySet(),
                    custom = false,
                    sortOrder = customization.sortOrder,
                )
            }
        }
    }

    return result.sortedWith(
        compareBy<ArtistSummary> { it.sortOrder == null }
            .thenBy { it.sortOrder ?: Int.MAX_VALUE }
            .thenBy { it.name == UNKNOWN_ARTIST_NAME }
            .thenBy { it.name.lowercase(Locale.getDefault()) }
            .thenBy { it.id },
    )
}
