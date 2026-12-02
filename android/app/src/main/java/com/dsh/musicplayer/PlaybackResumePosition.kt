package com.dsh.musicplayer

/** Keeps the saved start position authoritative until Media3 reports the restored queue ready. */
internal class PlaybackResumePosition {
    private var pendingPositionMs: Long? = null
    private var pendingMediaId: String? = null

    fun begin(positionMs: Long, mediaId: String) {
        pendingPositionMs = positionMs.coerceAtLeast(0L)
        pendingMediaId = mediaId
    }

    fun clear() {
        pendingPositionMs = null
        pendingMediaId = null
    }

    fun resolve(playerPositionMs: Long, currentMediaId: String?, isReady: Boolean): Long {
        val pending = pendingPositionMs
        val actual = playerPositionMs.coerceAtLeast(0L)
        if (pending == null) return actual
        val current = currentMediaId?.takeIf { it.isNotBlank() }
        if (isReady || (current != null && current != pendingMediaId)) {
            clear()
            return actual
        }
        return pending
    }
}
