package com.dsh.musicplayer

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlin.system.exitProcess

/** Stores the latest uncaught Java/Kotlin exceptions locally before delegating to Android. */
internal object CrashReporter {
    private const val MAX_REPORTS = 5
    private const val DIRECTORY = "crash-reports"
    private const val LATEST = "last_crash.txt"
    private val lock = Any()
    @Volatile private var installed = false

    fun install(context: Context) {
        if (installed) return
        synchronized(lock) {
            if (installed) return
            val appContext = context.applicationContext
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                try {
                    val report = buildReport(appContext, thread, error)
                    val directory = File(appContext.filesDir, DIRECTORY).apply { mkdirs() }
                    File(directory, "crash-${System.currentTimeMillis()}.txt").writeText(report)
                    File(appContext.filesDir, LATEST).writeText(report)
                    directory.listFiles()
                        ?.sortedByDescending { it.lastModified() }
                        ?.drop(MAX_REPORTS)
                        ?.forEach { it.delete() }
                } catch (_: Exception) {
                    // Never replace the original crash with a reporting failure.
                } finally {
                    if (previous != null) {
                        previous.uncaughtException(thread, error)
                    } else {
                        android.os.Process.killProcess(android.os.Process.myPid())
                        exitProcess(1)
                    }
                }
            }
            installed = true
        }
    }

    fun latestReport(context: Context): String? {
        val file = File(context.applicationContext.filesDir, LATEST)
        return try {
            file.takeIf { it.isFile && it.length() > 0L }?.readText()
        } catch (_: Exception) {
            null
        }
    }

    fun clearAll(context: Context): Boolean {
        return try {
            val appContext = context.applicationContext
            var cleared = true
            val latest = File(appContext.filesDir, LATEST)
            if (latest.exists() && !latest.delete()) cleared = false
            File(appContext.filesDir, DIRECTORY).listFiles()?.forEach { report ->
                if (!report.delete()) cleared = false
            }
            cleared
        } catch (_: Exception) {
            false
        }
    }

    private fun buildReport(context: Context, thread: Thread, error: Throwable): String = buildString {
        appendLine("鸣涧原生异常报告")
        appendLine("时间: ${DateFormat.getDateTimeInstance().format(Date())}")
        appendLine("应用: ${context.packageName}")
        appendLine("设备: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("线程: ${thread.name}")
        appendLine("异常: ${error.javaClass.name}: ${error.message}")
        appendLine()
        appendLine(Log.getStackTraceString(error))
    }
}
