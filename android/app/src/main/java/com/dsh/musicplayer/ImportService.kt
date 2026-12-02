package com.dsh.musicplayer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat

/** Keeps APE album conversion alive while the user switches to another app. */
class ImportService : Service() {
    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "专辑导入",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { setShowBadge(false) },
            )
        }
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            Notification.Builder(this)
        }
        startForeground(
            NOTIFICATION_ID,
            builder
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("正在导入专辑")
                .setContentText("APE 转换会在后台继续，完成后自动停止")
                .setOngoing(true)
                .setContentIntent(openApp)
                .build(),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "album_import"
        private const val RESULT_CHANNEL_ID = "album_import_result"
        private const val NOTIFICATION_ID = 1001
        private const val RESULT_NOTIFICATION_ID = 1002

        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, ImportService::class.java),
                )
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, ImportService::class.java)) }
        }

        fun notifyResult(context: Context, success: Boolean) {
            FeedbackController.initialize(context)
            if (!FeedbackController.backgroundNotificationsEnabled()) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        RESULT_CHANNEL_ID,
                        "专辑导入结果",
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply { setShowBadge(true) },
                )
            }
            val openApp = PendingIntent.getActivity(
                context,
                RESULT_NOTIFICATION_ID,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(context, RESULT_CHANNEL_ID)
            } else {
                Notification.Builder(context)
            }
            val notification = builder
                .setSmallIcon(
                    if (success) {
                        android.R.drawable.stat_sys_download_done
                    } else {
                        android.R.drawable.stat_notify_error
                    },
                )
                .setContentTitle(if (success) "专辑导入完成" else "专辑导入失败")
                .setContentText(
                    if (success) {
                        "点击回到音乐库查看新专辑"
                    } else {
                        "点击查看错误并重新导入"
                    },
                )
                .setAutoCancel(true)
                .setContentIntent(openApp)
                .build()
            manager.notify(RESULT_NOTIFICATION_ID, notification)
        }
    }
}
