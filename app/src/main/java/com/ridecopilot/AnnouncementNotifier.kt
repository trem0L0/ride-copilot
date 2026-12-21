package com.ridecopilot

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object AnnouncementNotifier {

    private const val CHANNEL_ID = "ride_copilot_updates"
    private const val NOTIFICATION_ID = 9001

    fun sync(context: Context, announcement: AnnouncementConfig) {
        val appCtx = context.applicationContext
        val config = ConfigStore(appCtx)

        if (!announcement.enabled || announcement.body.isBlank()) {
            runCatching { NotificationManagerCompat.from(appCtx).cancel(NOTIFICATION_ID) }
            return
        }

        val sig = "${announcement.id}|${announcement.title}|${announcement.body}|${announcement.ctaUrl}"
        if (sig == config.lastNotifiedAnnouncementSig) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appCtx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel(appCtx)

        val tapIntent = if (announcement.ctaUrl.isNotBlank()) {
            Intent(Intent.ACTION_VIEW, Uri.parse(announcement.ctaUrl)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        } else {
            Intent(appCtx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            appCtx,
            NOTIFICATION_ID,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = announcement.title.ifBlank { "Tafer Update" }
        val builder = NotificationCompat.Builder(appCtx, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(announcement.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(announcement.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(announcement.dismissible)
            .setOngoing(!announcement.dismissible)
            .setContentIntent(pendingIntent)

        runCatching {
            NotificationManagerCompat.from(appCtx).notify(NOTIFICATION_ID, builder.build())
            config.lastNotifiedAnnouncementSig = sig
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Tafer Updates",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Beta announcements, Play Store release alerts, and important updates"
            }
            mgr.createNotificationChannel(channel)
        }
    }
}
