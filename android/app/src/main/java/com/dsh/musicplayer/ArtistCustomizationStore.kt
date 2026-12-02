package com.dsh.musicplayer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Presentation-only artist names and album links, independent from imported metadata. */
internal class ArtistCustomizationStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    @Synchronized
    fun load(): Map<String, ArtistCustomization> {
        val json = preferences.getString(KEY_CUSTOMIZATIONS, null) ?: return emptyMap()
        return try {
            val root = JSONObject(json)
            buildMap {
                val keys = root.keys()
                while (keys.hasNext() && size < MAX_ARTISTS) {
                    val id = keys.next()
                    val item = root.optJSONObject(id) ?: continue
                    val customization = readCustomization(id, item) ?: continue
                    put(id, customization)
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    @Synchronized
    fun save(customizations: Map<String, ArtistCustomization>) {
        val root = JSONObject()
        customizations.toSortedMap().entries.take(MAX_ARTISTS).forEach { (id, value) ->
            val customization = normalizeCustomization(id, value) ?: return@forEach
            if (customization == ArtistCustomization()) return@forEach
            root.put(
                id,
                JSONObject()
                    .put(KEY_DISPLAY_NAME, customization.displayName ?: JSONObject.NULL)
                    .put(KEY_INCLUDED, stringArray(customization.includedAlbumIds))
                    .put(KEY_EXCLUDED, stringArray(customization.excludedAlbumIds))
                    .put(KEY_CUSTOM, customization.custom)
                    .put(KEY_SORT_ORDER, customization.sortOrder ?: JSONObject.NULL),
            )
        }
        preferences.edit().putString(KEY_CUSTOMIZATIONS, root.toString()).apply()
    }

    private fun readCustomization(id: String, item: JSONObject): ArtistCustomization? {
        val rawName = if (item.isNull(KEY_DISPLAY_NAME)) null else item.optString(KEY_DISPLAY_NAME)
        val displayName = rawName?.let { sanitizeArtistName(it) ?: return null }
        val customization = ArtistCustomization(
            displayName = displayName,
            includedAlbumIds = readAlbumIds(item.optJSONArray(KEY_INCLUDED)),
            excludedAlbumIds = readAlbumIds(item.optJSONArray(KEY_EXCLUDED)),
            custom = item.optBoolean(KEY_CUSTOM, false),
            sortOrder = normalizeArtistSortOrder(item.optInt(KEY_SORT_ORDER, -1)),
        )
        return normalizeCustomization(id, customization)?.takeUnless { it == ArtistCustomization() }
    }

    private fun normalizeCustomization(id: String, value: ArtistCustomization): ArtistCustomization? {
        val customId = id.startsWith("custom:") && id.removePrefix("custom:").isNotBlank()
        val derivedId = id.startsWith("name:") && id.removePrefix("name:").isNotBlank()
        if ((!customId && !derivedId) || value.custom != customId) return null
        val displayName = value.displayName?.let { sanitizeArtistName(it) ?: return null }
        if (customId && displayName == null) return null
        return ArtistCustomization(
            displayName = displayName,
            includedAlbumIds = normalizeAlbumIds(value.includedAlbumIds),
            excludedAlbumIds = normalizeAlbumIds(value.excludedAlbumIds),
            custom = value.custom,
            sortOrder = normalizeArtistSortOrder(value.sortOrder),
        )
    }

    private fun readAlbumIds(array: JSONArray?): Set<String> {
        if (array == null) return emptySet()
        return buildSet {
            for (index in 0 until array.length()) {
                val id = array.opt(index) as? String ?: continue
                if (isSupportedAlbumId(id)) add(id)
                if (size >= MAX_ALBUM_LINKS) break
            }
        }
    }

    private fun normalizeAlbumIds(ids: Set<String>): Set<String> = ids
        .filterTo(linkedSetOf(), ::isSupportedAlbumId)
        .take(MAX_ALBUM_LINKS)
        .toSet()

    private fun stringArray(ids: Set<String>): JSONArray = JSONArray().apply {
        normalizeAlbumIds(ids).forEach { put(it) }
    }

    private fun isSupportedAlbumId(id: String): Boolean =
        id.removePrefix("local:directory:").let { suffix ->
            id.startsWith("local:directory:") && suffix.isNotBlank()
        } || id.removePrefix("cue:").let { suffix ->
            id.startsWith("cue:") && suffix.isNotBlank()
        }

    companion object {
        private const val MAX_ARTISTS = 200
        private const val MAX_ALBUM_LINKS = 500
        private const val PREFERENCES_NAME = "music_player_artist_customizations"
        private const val KEY_CUSTOMIZATIONS = "artists"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_INCLUDED = "included_album_ids"
        private const val KEY_EXCLUDED = "excluded_album_ids"
        private const val KEY_CUSTOM = "custom"
        private const val KEY_SORT_ORDER = "sort_order"
    }
}
