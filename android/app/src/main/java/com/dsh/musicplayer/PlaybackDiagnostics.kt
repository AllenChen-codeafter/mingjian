package com.dsh.musicplayer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class PlaybackDiagnosticEvent(
    val timestamp: Long,
    val category: String,
    val detail: String,
)

/** Small, local-only event ring. No titles, URIs, audio or account data are recorded. */
internal object PlaybackDiagnostics {
    private const val PREFS = "playback_diagnostics"
    private const val EVENTS = "events"
    private const val WAS_PLAYING = "was_playing"
    private const val MAX_EVENTS = 20

    @Synchronized
    fun record(context: Context, category: String, detail: String) {
        val prefs = prefs(context)
        val previous = runCatching { JSONArray(prefs.getString(EVENTS, "[]").orEmpty()) }
            .getOrElse { JSONArray() }
        val updated = JSONArray()
        updated.put(
            JSONObject()
                .put("time", System.currentTimeMillis())
                .put("category", category.take(40))
                .put("detail", detail.take(180)),
        )
        for (index in 0 until minOf(previous.length(), MAX_EVENTS - 1)) {
            updated.put(previous.optJSONObject(index) ?: continue)
        }
        prefs.edit().putString(EVENTS, updated.toString()).apply()
    }

    @Synchronized
    fun updatePlaying(context: Context, playing: Boolean) {
        prefs(context).edit().putBoolean(WAS_PLAYING, playing).apply()
    }

    @Synchronized
    fun detectUnexpectedStop(context: Context, currentlyPlaying: Boolean) {
        val prefs = prefs(context)
        val previous = prefs.getBoolean(WAS_PLAYING, false)
        if (previous && !currentlyPlaying) {
            record(
                context,
                "上次播放未正常结束",
                "可能发生过进程/服务终止、系统回收、强制停止或设备重启；这不是确定根因。",
            )
        }
        prefs.edit().putBoolean(WAS_PLAYING, currentlyPlaying).apply()
    }

    @Synchronized
    fun events(context: Context): List<PlaybackDiagnosticEvent> {
        val raw = prefs(context).getString(EVENTS, "[]").orEmpty()
        val array = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(
                    PlaybackDiagnosticEvent(
                        timestamp = item.optLong("time"),
                        category = item.optString("category"),
                        detail = item.optString("detail"),
                    ),
                )
            }
        }
    }

    @Synchronized
    fun clear(context: Context) {
        prefs(context).edit().remove(EVENTS).apply()
    }

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
