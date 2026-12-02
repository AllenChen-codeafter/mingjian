package com.dsh.musicplayer

import java.text.Normalizer
import java.util.Locale

/** Matches a CUE FILE entry without guessing between multiple unrelated WAV files. */
internal object CueFileMatcher {
    private val compressedImageExtensions = setOf("ape", "flac", "wv", "wavpack", "tak")

    fun <T> select(expected: String, waveFiles: List<T>, name: (T) -> String): T? {
        val normalizedExpected = normalize(expected)
        waveFiles.firstOrNull { normalize(name(it)) == normalizedExpected }?.let { return it }

        val expectedStem = compressedImageStem(expected)
        if (expectedStem != null) {
            waveFiles.firstOrNull { candidate ->
                normalize(name(candidate)).substringBeforeLast('.', "") == expectedStem
            }?.let { return it }
        }
        return waveFiles.singleOrNull()
    }

    fun isCompressedImage(fileName: String): Boolean {
        val extension = normalize(fileName).substringAfterLast('.', "")
        return extension in compressedImageExtensions
    }

    private fun compressedImageStem(fileName: String): String? {
        if (!isCompressedImage(fileName)) return null
        return normalize(fileName).substringBeforeLast('.', "").takeIf { it.isNotBlank() }
    }

    fun normalize(value: String): String = Normalizer
        .normalize(value.trim(), Normalizer.Form.NFKC)
        .replace(Regex("\\s+"), " ")
        .lowercase(Locale.ROOT)
}
