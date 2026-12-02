package com.dsh.musicplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Searches Radio Browser and returns only streams supported by the app. */
class RadioRepository {
    suspend fun search(query: String): List<RadioStation> = withContext(Dispatchers.IO) {
        val trimmedQuery = query.trim()
        val filter = if (trimmedQuery.isEmpty()) {
            "countrycode=CN"
        } else {
            "name=${encode(trimmedQuery)}"
        }
        val endpoint = "$SEARCH_URL?$filter&limit=20&order=votes&reverse=true"
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "MingJian/1.7")
            }

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IOException("Radio Browser HTTP $responseCode")
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use {
                it.readText()
            }
            parseStations(JSONArray(body))
        } finally {
            connection?.disconnect()
        }
    }

    private fun parseStations(array: JSONArray): List<RadioStation> {
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val url = item.optString("url_resolved").trim().ifEmpty {
                    item.optString("url").trim()
                }
                val codec = item.optString("codec")
                    .trim()
                    .uppercase(Locale.ROOT)
                if (!isPlayableStream(url, codec, item.optInt("hls", 0))) continue

                add(
                    RadioStation(
                        id = item.optString("stationuuid").trim().ifEmpty { url },
                        name = item.optString("name").trim().ifEmpty { "未命名电台" },
                        url = url,
                    ),
                )
            }
        }.distinctBy { it.url }.take(20)
    }

    private fun isPlayableStream(url: String, codec: String, hls: Int): Boolean {
        val path = url.substringBefore('?').substringBefore('#')
        return url.startsWith("https://", ignoreCase = true) &&
            hls != 1 &&
            !path.endsWith(".m3u8", ignoreCase = true) &&
            codec in SUPPORTED_CODECS
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        private const val SEARCH_URL =
            "https://de1.api.radio-browser.info/json/stations/search"
        private const val TIMEOUT_MS = 10_000
        private val SUPPORTED_CODECS = setOf("MP3", "AAC", "AAC+", "OGG", "OPUS")
    }
}
