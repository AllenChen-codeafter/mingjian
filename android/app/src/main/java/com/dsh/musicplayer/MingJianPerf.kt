package com.dsh.musicplayer

import android.os.SystemClock
import android.util.Log
import java.util.Locale

/** Debug-only, content-free performance markers. Hot-path counters emit at most once per second. */
internal object MingJianPerf {
    const val TAG = "MingJianPerf"
    val enabled: Boolean = BuildConfig.DEBUG
    private val pendingCounts = mutableMapOf<String, Int>()
    private val lastCountLogs = mutableMapOf<String, Long>()

    fun count(metric: String) {
        if (!enabled) return
        val now = SystemClock.elapsedRealtimeNanos()
        val count = (pendingCounts[metric] ?: 0) + 1
        pendingCounts[metric] = count
        val last = lastCountLogs[metric] ?: 0L
        if (last == 0L || now - last >= 1_000_000_000L) {
            val windowMs = if (last == 0L) 0L else (now - last) / 1_000_000L
            Log.i(TAG, "$metric count=$count windowMs=$windowMs")
            pendingCounts[metric] = 0
            lastCountLogs[metric] = now
        }
    }

    fun event(message: String) {
        if (enabled) Log.i(TAG, message)
    }

    inline fun <T> measure(name: String, units: Int, block: () -> T): T {
        if (!enabled) return block()
        val start = SystemClock.elapsedRealtimeNanos()
        val result = block()
        val durationMs = (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0
        Log.i(
            TAG,
            "$name durationMs=${String.format(Locale.US, "%.3f", durationMs)} units=$units",
        )
        return result
    }

    fun elapsedMs(startNanos: Long): Long =
        (SystemClock.elapsedRealtimeNanos() - startNanos) / 1_000_000L
}
