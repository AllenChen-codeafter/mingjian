package com.dsh.musicplayer

/** Prefer a human-readable SAF name over provider-returned numeric document IDs. */
internal fun chooseDirectoryDisplayName(
    displayedName: String?,
    documentIdName: String?,
    fallback: String,
): String {
    val displayed = displayedName?.trim().orEmpty()
    val fromId = documentIdName?.trim().orEmpty()
    if (displayed.any(Char::isLetter)) return displayed
    if (fromId.any(Char::isLetter)) return fromId
    if (displayed.isNotBlank()) return displayed
    if (fromId.isNotBlank()) return fromId
    return fallback
}
