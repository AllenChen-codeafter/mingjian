package com.dsh.musicplayer

/** Drops CUE entries that start after the actual audio, keeping the last playable track open-ended. */
internal object CueDurationPolicy {
    private const val END_TOLERANCE_MS = 250L

    fun playableTracks(tracks: List<CueTrack>, audioDurationMs: Long): List<CueTrack> {
        if (audioDurationMs <= 0L) return tracks
        val limit = audioDurationMs.coerceAtLeast(0L)
        val kept = tracks.filter { it.startMs < limit - END_TOLERANCE_MS || it.startMs == 0L }
        if (kept.isEmpty()) return emptyList()
        return kept.mapIndexed { index, track ->
            track.copy(endMs = kept.getOrNull(index + 1)?.startMs)
        }
    }
}
