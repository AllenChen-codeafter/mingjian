package com.dsh.musicplayer

/** A saved queue source disambiguates playlists that happen to equal an album or all local tracks. */
internal fun resolvePlaybackSourceName(
    savedSource: String?,
    matchesPlaylist: Boolean,
    matchesLocal: Boolean,
    matchesCue: Boolean,
    isRadio: Boolean,
): String? {
    when (savedSource) {
        "PLAYLIST" -> if (matchesPlaylist) return "PLAYLIST"
        "LOCAL" -> if (matchesLocal) return "LOCAL"
        "CUE" -> if (matchesCue) return "CUE"
        "RADIO" -> if (isRadio) return "RADIO"
    }
    return when {
        matchesPlaylist -> "PLAYLIST"
        isRadio -> "RADIO"
        matchesLocal -> "LOCAL"
        matchesCue -> "CUE"
        else -> null
    }
}
