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
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object AnnouncementNotifier {

    private const val CHANNEL_ID = "ride_copilot_updates"
    private const val BASE_NOTIFICATION_ID = 9001

    @Volatile
    private var activeModalSig: String? = null

    @Volatile
    private var loggedPermMissingThisSession: Boolean = false

    fun sync(context: Context, announcement: AnnouncementConfig) {
        val appCtx = context.applicationContext
        val config = ConfigStore(appCtx)
        val matches = announcement.matchesTarget(
            versionCode = BuildConfig.VERSION_CODE,
            alias = config.testerAlias,
            phone = config.driverPhone,
            lang = config.appLanguage
        )
        if (!matches) {
            runCatching { NotificationManagerCompat.from(appCtx).cancel(BASE_NOTIFICATION_ID) }
            return
        }
        postSystemNotificationIfNeeded(appCtx, config, announcement, BASE_NOTIFICATION_ID)
    }

    fun syncAll(context: Context, parserConfig: ParserConfig) {
        val appCtx = context.applicationContext
        val config = ConfigStore(appCtx)
        val activeList = parserConfig.activeAnnouncementsFor(
            versionCode = BuildConfig.VERSION_CODE,
            alias = config.testerAlias,
            phone = config.driverPhone,
            lang = config.appLanguage
        )
        if (activeList.isEmpty()) {
            runCatching { NotificationManagerCompat.from(appCtx).cancel(BASE_NOTIFICATION_ID) }
            return
        }
        activeList.forEachIndexed { idx, ann ->
            if (ann.systemNotification) {
                val notifId = BASE_NOTIFICATION_ID + (ann.id.hashCode() and 0x0FFF).coerceAtLeast(idx)
                postSystemNotificationIfNeeded(appCtx, config, ann, notifId)
            }
        }
    }

    private fun postSystemNotificationIfNeeded(
        appCtx: Context,
        config: ConfigStore,
        announcement: AnnouncementConfig,
        notificationId: Int
    ) {
        val sig = announcement.signature()
        if (config.isAnnouncementSystemNotified(sig)) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appCtx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                if (!loggedPermMissingThisSession) {
                    loggedPermMissingThisSession = true
                    RemoteLogUploader.sendAnnouncementEvent(
                        context = appCtx,
                        eventType = "AnnouncementSystemBlockedNoPerm",
                        announcement = announcement,
                        surface = "system_notification"
                    )
                }
                return
            }
        }

        ensureChannel(appCtx)
        val lang = config.appLanguage
        val title = announcement.localizedTitle(lang).ifBlank { "Tafer Update" }
        val body = announcement.localizedBody(lang)
        if (body.isBlank()) return

        val tapIntent = when {
            announcement.ctaUrl.equals("tafer://update", ignoreCase = true) && BuildConfig.ALLOW_SELF_UPDATE -> {
                Intent(appCtx, UpdateActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            }
            announcement.ctaUrl.isNotBlank() -> {
                Intent(Intent.ACTION_VIEW, Uri.parse(announcement.ctaUrl)).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            }
            else -> {
                Intent(appCtx, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            appCtx,
            notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(appCtx, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(announcement.dismissible)
            .setOngoing(!announcement.dismissible)
            .setContentIntent(pendingIntent)

        val ctaLabel = announcement.localizedCtaLabel(lang)
        if (ctaLabel.isNotBlank() && announcement.ctaUrl.isNotBlank()) {
            builder.addAction(0, ctaLabel, pendingIntent)
        }

        runCatching {
            NotificationManagerCompat.from(appCtx).notify(notificationId, builder.build())
            config.markAnnouncementSystemNotified(sig)
            RemoteLogUploader.sendAnnouncementEvent(
                context = appCtx,
                eventType = "AnnouncementSystemNotified",
                announcement = announcement,
                surface = "system_notification"
            )
        }
    }

    fun bindInAppUi(
        activity: AppCompatActivity,
        parserConfig: ParserConfig,
        bannerCard: LinearLayout,
        titleTv: TextView,
        bodyTv: TextView,
        ctaBtn: Button,
        dismissBtn: Button,
        allowModal: Boolean = true,
        onChanged: (() -> Unit)? = null
    ) {
        val appCtx = activity.applicationContext
        val config = ConfigStore(appCtx)
        val lang = config.appLanguage

        syncAll(appCtx, parserConfig)

        val matching = parserConfig.activeAnnouncementsFor(
            versionCode = BuildConfig.VERSION_CODE,
            alias = config.testerAlias,
            phone = config.driverPhone,
            lang = lang
        ).filter { ann ->
            !ann.dismissible || !config.isAnnouncementDismissed(ann.signature())
        }.sortedByDescending { severityRank(it.severity) }

        val top = matching.firstOrNull()
        if (top == null) {
            bannerCard.visibility = View.GONE
            return
        }

        val sig = top.signature()
        val titleText = top.localizedTitle(lang).ifBlank { "Tafer Beta Update" }
        val bodyText = top.localizedBody(lang)
        val ctaLabel = top.localizedCtaLabel(lang)
        val countSuffix = if (matching.size > 1) " (${1}/${matching.size})" else ""

        val showBanner = top.displayMode != "dialog"
        if (showBanner && bodyText.isNotBlank()) {
            val (bgRes, titleColorRes) = when (top.severity) {
                "urgent", "critical" -> R.drawable.bg_card_red_soft to R.color.verdict_red_text
                "warning" -> R.drawable.bg_card_amber_soft to R.color.verdict_amber_text
                "success" -> R.drawable.bg_card_green_soft to R.color.verdict_green_text
                else -> R.drawable.bg_card_indigo_soft to R.color.text_primary
            }
            bannerCard.setBackgroundResource(bgRes)
            titleTv.setTextColor(ContextCompat.getColor(activity, titleColorRes))
            titleTv.text = "$titleText$countSuffix"
            bodyTv.text = bodyText
            bannerCard.visibility = View.VISIBLE

            if (!config.hasBannerImpressionLogged(sig)) {
                config.markBannerImpressionLogged(sig)
                RemoteLogUploader.sendAnnouncementEvent(
                    context = appCtx,
                    eventType = "AnnouncementShownInApp",
                    announcement = top,
                    surface = "in_app_banner"
                )
            }

            dismissBtn.visibility = if (top.dismissible) View.VISIBLE else View.GONE
            dismissBtn.setOnClickListener {
                config.markAnnouncementDismissed(sig)
                RemoteLogUploader.sendAnnouncementEvent(
                    context = appCtx,
                    eventType = "AnnouncementDismissed",
                    announcement = top,
                    surface = "in_app_banner"
                )
                onChanged?.invoke() ?: bindInAppUi(
                    activity, parserConfig, bannerCard, titleTv, bodyTv, ctaBtn, dismissBtn, allowModal = false
                )
            }

            if (ctaLabel.isNotBlank() && top.ctaUrl.isNotBlank()) {
                ctaBtn.visibility = View.VISIBLE
                ctaBtn.text = ctaLabel
                ctaBtn.setOnClickListener {
                    RemoteLogUploader.sendAnnouncementEvent(
                        context = appCtx,
                        eventType = "AnnouncementCtaClicked",
                        announcement = top,
                        surface = "in_app_banner"
                    )
                    if (top.ctaUrl.equals("tafer://update", ignoreCase = true)) {
                        UpdateActivity.open(activity)
                    } else {
                        runCatching {
                            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(top.ctaUrl)))
                        }
                    }
                }
            } else {
                ctaBtn.visibility = View.GONE
            }
        } else {
            bannerCard.visibility = View.GONE
        }

        val wantsModal = allowModal && (top.displayMode == "dialog" || top.displayMode == "both")
        if (wantsModal &&
            bodyText.isNotBlank() &&
            !config.hasModalAnnouncementShown(sig) &&
            activeModalSig != sig &&
            !activity.isFinishing &&
            !activity.isDestroyed
        ) {
            activeModalSig = sig
            config.markModalAnnouncementShown(sig)
            RemoteLogUploader.sendAnnouncementEvent(
                context = appCtx,
                eventType = "AnnouncementShownInApp",
                announcement = top,
                surface = "in_app_dialog"
            )

            val okText = "Got it"
            val dialogBuilder = AlertDialog.Builder(activity)
                .setTitle(titleText)
                .setMessage(bodyText)
                .setCancelable(top.dismissible)
                .setOnDismissListener {
                    if (activeModalSig == sig) activeModalSig = null
                }

            if (ctaLabel.isNotBlank() && top.ctaUrl.isNotBlank()) {
                dialogBuilder.setPositiveButton(ctaLabel) { d, _ ->
                    RemoteLogUploader.sendAnnouncementEvent(
                        context = appCtx,
                        eventType = "AnnouncementCtaClicked",
                        announcement = top,
                        surface = "in_app_dialog"
                    )
                    if (top.ctaUrl.equals("tafer://update", ignoreCase = true)) {
                        UpdateActivity.open(activity)
                    } else {
                        runCatching {
                            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(top.ctaUrl)))
                        }
                    }
                    d.dismiss()
                }
                if (top.dismissible) {
                    dialogBuilder.setNegativeButton(okText) { d, _ -> d.dismiss() }
                }
            } else {
                dialogBuilder.setPositiveButton(okText) { d, _ -> d.dismiss() }
            }

            runCatching { dialogBuilder.show() }.onFailure { activeModalSig = null }
        }
    }

    fun showLocalPreviewModal(activity: AppCompatActivity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val sample = AnnouncementConfig(
            enabled = true,
            id = "preview_demo",
            title = "Tafer Beta Broadcast (Preview)",
            body = "This is how all beta testers receive your in-app notifications (global banner + modal popup + system push notification) whenever you update parser_config.json.",
            severity = "info",
            displayMode = "both",
            dismissible = true
        )
        AlertDialog.Builder(activity)
            .setTitle(sample.title)
            .setMessage(sample.body)
            .setPositiveButton("Looks great ✓", null)
            .show()
    }

    fun syncFeedbackReplies(context: Context, parserConfig: ParserConfig) {
        val appCtx = context.applicationContext
        val fbCfg = parserConfig.feedbackChannel
        if (!fbCfg.enabled) return

        val config = ConfigStore(appCtx)
        val fbStore = FeedbackStore(appCtx)
        val matching = fbCfg.repliesFor(config.installId, config.testerAlias, config.driverPhone)
        val notified = fbStore.notifiedReplyIds()
        val seen = fbStore.seenReplyIds()

        val freshReply = matching.lastOrNull { reply ->
            !reply.id.startsWith("welcome_", ignoreCase = true) &&
                reply.id !in notified &&
                reply.id !in seen
        } ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appCtx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel(appCtx)
        val title = "Reply from ${freshReply.author}"
        val body = freshReply.message
        if (body.isBlank()) return

        val openIntent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_TAB, "feedback")
        }
        val pi = PendingIntent.getActivity(
            appCtx,
            FEEDBACK_REPLY_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(appCtx, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(appCtx).notify(FEEDBACK_REPLY_NOTIFICATION_ID, notif)
            fbStore.markReplyNotified(freshReply.id)
        }
    }

    private const val FEEDBACK_REPLY_NOTIFICATION_ID = 9601

    private fun severityRank(severity: String): Int = when (severity.lowercase()) {
        "urgent", "critical" -> 4
        "warning" -> 3
        "success" -> 2
        else -> 1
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
