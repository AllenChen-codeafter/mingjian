package com.dsh.musicplayer

import java.text.Normalizer
import java.util.Locale

/** A directory LRC document, represented without Android types so matching is JVM-testable. */
internal data class LyricsFile(
    val uri: String,
    val name: String,
)

/** Exact normalized base names which may identify lyrics for one media id. */
internal data class LyricsTarget(
    val mediaId: String,
    val normalizedNames: Set<String>,
) {
    companion object {
        fun forAudio(mediaId: String, audioFileName: String): LyricsTarget = LyricsTarget(
            mediaId = mediaId,
            normalizedNames = setOfNotNull(LyricsMatcher.normalizedBaseName(audioFileName)),
        )

        fun forCueTrack(mediaId: String, track: CueTrack): LyricsTarget {
            val title = LyricsMatcher.normalize(track.title)
            if (title.isEmpty()) return LyricsTarget(mediaId, emptySet())
            val names = mutableSetOf(title)
            if (track.number in 1..99) {
                val number = "%02d".format(Locale.ROOT, track.number)
                // Only established numbered-file forms are accepted; no fuzzy title matching.
                listOf("", " ", ".", ". ", "-", "- ", " - ", "、").forEach { separator ->
                    names += LyricsMatcher.normalize(number + separator + track.title)
                }
            }
            return LyricsTarget(mediaId, names)
        }
    }
}

/** Matches whole normalized file base names and refuses every ambiguous one-to-many relation. */
internal object LyricsMatcher {
    fun match(targets: List<LyricsTarget>, files: List<LyricsFile>): Map<String, String> {
        val candidates = files.distinctBy { it.uri }.mapNotNull { file ->
            if (!file.name.endsWith(".lrc", ignoreCase = true)) return@mapNotNull null
            val baseName = normalizedBaseName(file.name) ?: return@mapNotNull null
            Candidate(file.uri, baseName)
        }
        val proposals = targets.mapNotNull { target ->
            if (target.mediaId.isEmpty() || target.normalizedNames.isEmpty()) return@mapNotNull null
            val selected = candidates.filter { it.normalizedName in target.normalizedNames }
            val candidate = selected.singleOrNull() ?: return@mapNotNull null
            Proposal(target.mediaId, candidate.uri)
        }

        // A file which is a valid alias for two tracks is just as ambiguous as two files for one.
        return proposals.groupBy { it.mediaId }.values.mapNotNull { byMediaId ->
            byMediaId.singleOrNull()
        }.groupBy { it.fileUri }.values.mapNotNull { byFile ->
            byFile.singleOrNull()?.let { it.mediaId to it.fileUri }
        }.toMap()
    }

    internal fun normalizedBaseName(fileName: String): String? {
        val baseName = fileName.trim().substringBeforeLast('.')
        return normalize(baseName).takeIf { it.isNotEmpty() }
    }

    internal fun normalize(value: String): String = Normalizer
        .normalize(value.trim(), Normalizer.Form.NFKC)
        .replace(Regex("\\s+"), " ")
        .lowercase(Locale.ROOT)

    private data class Candidate(
        val uri: String,
        val normalizedName: String,
    )

    private data class Proposal(
        val mediaId: String,
        val fileUri: String,
    )
}
