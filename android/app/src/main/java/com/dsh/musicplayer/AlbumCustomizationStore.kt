package com.dsh.musicplayer

import android.content.Context
import org.json.JSONObject

/** Stores presentation-only album names and stars independently from imported metadata. */
internal class AlbumCustomizationStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    @Synchronized
    fun load(): Map<String, AlbumCustomization> {
        val json = preferences.getString(KEY_CUSTOMIZATIONS, null) ?: return emptyMap()
        return try {
            val root = JSONObject(json)
            buildMap {
                val keys = root.keys()
                while (keys.hasNext()) {
                    val id = keys.next()
                    if (!isSupportedAlbumId(id)) continue
                    val item = root.optJSONObject(id) ?: continue
                    val title = item.optNullableTitle(KEY_TITLE)?.let(::sanitizeAlbumTitle)
                    val customization = AlbumCustomization(
                        title = title,
                        starred = item.optBoolean(KEY_STARRED, false),
                        sortOrder = item.optInt(KEY_SORT_ORDER, -1).takeIf { it >= 0 },
                    )
                    if (customization != AlbumCustomization()) put(id, customization)
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    @Synchronized
    fun save(customizations: Map<String, AlbumCustomization>) {
        val root = JSONObject()
        customizations.toSortedMap().forEach { (id, customization) ->
            if (!isSupportedAlbumId(id) || customization == AlbumCustomization()) return@forEach
            val title = customization.title?.let(::sanitizeAlbumTitle)
            root.put(
                id,
                JSONObject()
                    .put(KEY_TITLE, title ?: JSONObject.NULL)
                    .put(KEY_STARRED, customization.starred)
                    .put(KEY_SORT_ORDER, customization.sortOrder ?: JSONObject.NULL),
            )
        }
        preferences.edit().putString(KEY_CUSTOMIZATIONS, root.toString()).apply()
    }

    private fun isSupportedAlbumId(id: String): Boolean =
        id.removePrefix("local:directory:").let { suffix ->
            id.startsWith("local:directory:") && suffix.isNotBlank()
        } || id.removePrefix("cue:").let { suffix ->
            id.startsWith("cue:") && suffix.isNotBlank()
        }

    private fun JSONObject.optNullableTitle(key: String): String? =
        if (isNull(key)) null else optString(key)

    companion object {
        private const val PREFERENCES_NAME = "music_player_album_customizations"
        private const val KEY_CUSTOMIZATIONS = "albums"
        private const val KEY_TITLE = "title"
        private const val KEY_STARRED = "starred"
        private const val KEY_SORT_ORDER = "sort_order"
    }
}
