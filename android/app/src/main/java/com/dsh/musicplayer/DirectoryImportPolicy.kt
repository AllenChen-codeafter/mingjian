package com.dsh.musicplayer

/** Decides which directory entries become ordinary tracks without duplicating CUE WAV images. */
internal object DirectoryImportPolicy {
    fun acceptsAudio(name: String, mimeType: String, isMatchedCueImage: Boolean): Boolean {
        if (isMatchedCueImage) return false
        val extension = name.substringBefore('?').substringAfterLast('.', "").lowercase()
        if (extension == "cue" || extension == "dsf" || extension == "dff") return false
        if (extension in supportedExtensions) return true
        val normalizedMime = mimeType.lowercase()
        return normalizedMime.startsWith("audio/") &&
            !normalizedMime.contains("dsd") &&
            !normalizedMime.contains("dsf") &&
            !normalizedMime.contains("dff")
    }

    private val supportedExtensions = setOf(
        "mp3", "wav", "wave", "ogg", "oga", "m4a", "aac", "flac",
        "opus", "webm", "3gp", "amr", "mka",
    )
}
