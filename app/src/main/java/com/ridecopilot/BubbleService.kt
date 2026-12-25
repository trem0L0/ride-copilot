package com.ridecopilot

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Lightweight ForegroundService (`specialUse`) that:
 * 1. Keeps Tafer alive in the background across aggressive OEM battery managers.
 * 2. Shows a discreet, draggable status pill (ON / PAUSE / ⚠) that never performs automated clicks.
 * 3. Expands on tap into a quick destination/pause/mode control panel without leaving the driver app.
 */
class BubbleService : Service() {

    private lateinit var config: ConfigStore
    private var windowManager: WindowManager? = null
    private var powerManager: PowerManager? = null
    private var accessibilityManager: AccessibilityManager? = null
    private var boldTypeface: Typeface? = null
    private var bubbleView: TextView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelView: LinearLayout? = null
    private var bubbleHidden = false
    private var lastNotifText: String? = null
    private var lastBubbleKey: String? = null
    private var receiverRegistered = false

    private val handler = Handler(Looper.getMainLooper())
    private val pauseRefreshRunnable = Runnable {
        refreshBubbleState()
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key in WATCHED_PREF_KEYS) {
            handler.post { refreshBubbleState() }
        }
    }

    private val a11yListener = AccessibilityManager.AccessibilityStateChangeListener {
        handler.post { refreshBubbleState() }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> handler.removeCallbacks(pauseRefreshRunnable)
                Intent.ACTION_SCREEN_ON -> refreshBubbleState()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        config = ConfigStore(applicationContext)
        windowManager = getSystemService(WINDOW_SERVICE) as? WindowManager
        powerManager = getSystemService(POWER_SERVICE) as? PowerManager
        accessibilityManager = getSystemService(ACCESSIBILITY_SERVICE) as? AccessibilityManager
        boldTypeface = runCatching {
            ResourcesCompat.getFont(ContextThemeWrapper(this, R.style.Theme_RideCopilot), R.font.plus_jakarta_sans_bold)
        }.getOrNull()
        ensureChannel()
        config.registerChangeListener(prefListener)
        runCatching { accessibilityManager?.addAccessibilityStateChangeListener(a11yListener) }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        runCatching {
            ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SHOW_BUBBLE -> {
                bubbleHidden = false
            }
        }

        val destText = buildNotificationText()
        lastNotifText = destText
        val notif = buildNotification(destText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }

        if (!bubbleHidden && Settings.canDrawOverlays(this)) {
            showBubbleIfNeeded()
        }
        refreshBubbleState()
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        config.unregisterChangeListener(prefListener)
        runCatching { accessibilityManager?.removeAccessibilityStateChangeListener(a11yListener) }
        if (receiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            receiverRegistered = false
        }
        removePanel()
        removeBubble()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Tafer Copilot Active",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps destination ride evaluation active while driving."
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotificationText(): String = when {
        config.isPausedNow() -> "Paused (${config.pauseRemainingMinutes()} min left)"
        config.goToKeywords.isNotBlank() -> "Go-To: ${config.goToKeywords.take(36)}"
        config.targetDestination.isNotBlank() -> "Dest: ${config.targetDestination.take(36)}"
        else -> "${formatWorkModeLabel(config.workMode)} mode ready"
    }

    private fun formatWorkModeLabel(mode: String): String = when (mode) {
        ConfigStore.WORK_MODE_DELIVERY -> "Delivery"
        ConfigStore.WORK_MODE_RIDE -> "Rides"
        else -> "Auto"
    }

    private fun buildNotification(destText: String = buildNotificationText()): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Tafer Ride Copilot")
            .setContentText(destText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .build()
    }

    private fun showBubbleIfNeeded() {
        if (bubbleView != null || !Settings.canDrawOverlays(this)) return

        val pill = TextView(this).apply {
            text = "TAFER"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(11), dp(7), dp(11), dp(7))
            elevation = dp(6).toFloat()
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(10)
            y = dp(180)
        }

        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false

        pill.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (downRawX - event.rawX).roundToInt()
                    val dy = (event.rawY - downRawY).roundToInt()
                    if (abs(dx) > dp(4) || abs(dy) > dp(4)) moved = true
                    params.x = (startX + dx).coerceAtLeast(0)
                    params.y = (startY + dy).coerceAtLeast(dp(32))
                    runCatching { windowManager?.updateViewLayout(pill, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) togglePanel()
                    true
                }
                else -> false
            }
        }

        val added = runCatching {
            windowManager?.addView(pill, params)
            true
        }.getOrDefault(false)

        if (added) {
            bubbleView = pill
            bubbleParams = params
        }
    }

    private fun refreshBubbleState() {
        if (!config.copilotEnabled || !config.floatingBubbleEnabled) {
            stopSelf()
            return
        }

        val destText = buildNotificationText()
        if (destText != lastNotifText) {
            lastNotifText = destText
            val nm = getSystemService(NotificationManager::class.java)
            runCatching { nm?.notify(NOTIF_ID, buildNotification(destText)) }
        }

        val paused = config.isPausedNow()
        handler.removeCallbacks(pauseRefreshRunnable)
        if (paused && powerManager?.isInteractive != false) {
            val remMs = (config.pausedUntilMs - System.currentTimeMillis()).coerceAtLeast(1_000L)
            val delayMs = (remMs % PAUSE_REFRESH_INTERVAL_MS).let { if (it < 1_000L) PAUSE_REFRESH_INTERVAL_MS else it }
                .coerceAtMost(remMs)
            handler.postDelayed(pauseRefreshRunnable, delayMs)
        }

        if (!bubbleHidden && bubbleView == null && Settings.canDrawOverlays(this)) {
            showBubbleIfNeeded()
            lastBubbleKey = null
        }

        val pill = bubbleView ?: return
        val a11yOk = OemSetupHelper.isAccessibilityEnabled(this)
        val pauseMin = if (paused) config.pauseRemainingMinutes() else 0
        val bubbleKey = "$a11yOk|$paused|$pauseMin"
        if (bubbleKey == lastBubbleKey) return
        lastBubbleKey = bubbleKey

        val themedCtx = ContextThemeWrapper(this, R.style.Theme_RideCopilot)
        val (label, bgColor, textColor) = when {
            !a11yOk -> Triple("Check setup", ContextCompat.getColor(themedCtx, R.color.verdict_amber), Color.WHITE)
            paused -> Triple("Paused ${pauseMin}m", ContextCompat.getColor(themedCtx, R.color.btn_secondary_bg), ContextCompat.getColor(themedCtx, R.color.btn_secondary_ink))
            else -> Triple("Active", ContextCompat.getColor(themedCtx, R.color.verdict_green), Color.WHITE)
        }
        pill.text = label
        pill.setTextColor(textColor)
        if (boldTypeface != null) pill.typeface = boldTypeface
        pill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(20).toFloat()
            setColor(bgColor)
            setStroke(dp(1), ContextCompat.getColor(themedCtx, R.color.border_subtle))
        }
    }

    private fun togglePanel() {
        if (panelView != null) {
            removePanel()
            return
        }
        if (!Settings.canDrawOverlays(this)) return

        val config = ConfigStore(applicationContext)
        val stats = RideHistoryStore(applicationContext).computeTodayStats()
        val a11yOk = OemSetupHelper.isAccessibilityEnabled(this)
        val paused = config.isPausedNow()

        val themedCtx = ContextThemeWrapper(this, R.style.Theme_RideCopilot)
        val textPrimary = ContextCompat.getColor(themedCtx, R.color.text_primary)
        val textSecondary = ContextCompat.getColor(themedCtx, R.color.text_secondary)
        val primaryBg = ContextCompat.getColor(themedCtx, R.color.primary)
        val onPrimaryInk = ContextCompat.getColor(themedCtx, R.color.on_primary)
        val secBg = ContextCompat.getColor(themedCtx, R.color.btn_secondary_bg)
        val secInk = ContextCompat.getColor(themedCtx, R.color.btn_secondary_ink)
        val greenBg = ContextCompat.getColor(themedCtx, R.color.verdict_green)
        val borderColor = ContextCompat.getColor(themedCtx, R.color.border_subtle)
        val surfaceBg = ContextCompat.getColor(themedCtx, R.color.overlay_surface)

        val card = LinearLayout(themedCtx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16).toFloat()
                setColor(surfaceBg)
                setStroke(dp(1), borderColor)
            }
            elevation = dp(10).toFloat()
        }

        val title = TextView(themedCtx).apply {
            text = if (!a11yOk) "Accessibility off" else if (paused) "Paused (${config.pauseRemainingMinutes()}m)" else "Tafer active"
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = ResourcesCompat.getFont(themedCtx, R.font.plus_jakarta_sans_bold)
        }
        card.addView(title)

        val destLine = when {
            config.goToKeywords.isNotBlank() -> "Go-To: ${config.goToKeywords}" +
                if (config.goToAnyAfterKm > 0) " (any ≥${config.goToAnyAfterKm.roundToInt()} km)" else ""
            config.targetDestination.isNotBlank() -> "Maps dest: ${config.targetDestination}"
            else -> "Destination not set"
        }
        val info = TextView(themedCtx).apply {
            text = "$destLine\nToday: ${config.currencySymbol}${stats.totalNet.roundToInt()} net, ${stats.acceptedCount} logged\nMode: ${formatWorkModeLabel(config.workMode)}"
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            fontFeatureSettings = "tnum"
            setLineSpacing(2f * resources.displayMetrics.density, 1f)
            typeface = ResourcesCompat.getFont(themedCtx, R.font.plus_jakarta_sans_regular)
            setPadding(0, dp(6), 0, dp(10))
        }
        card.addView(info)

        val row1 = LinearLayout(themedCtx).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        if (paused) {
            row1.addView(quickBtn(themedCtx, "Resume", greenBg, Color.WHITE) {
                config.resumeFromPause()
                refreshBubbleState()
                removePanel()
            })
        } else {
            row1.addView(quickBtn(themedCtx, "Pause 15m", secBg, secInk) {
                config.pauseForMinutes(15)
                refreshBubbleState()
                removePanel()
            })
            row1.addView(quickBtn(themedCtx, "Pause 30m", secBg, secInk) {
                config.pauseForMinutes(30)
                refreshBubbleState()
                removePanel()
            })
        }
        card.addView(row1)

        val row2 = LinearLayout(themedCtx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, 0)
        }
        val nextMode = when (config.workMode) {
            ConfigStore.WORK_MODE_AUTO -> ConfigStore.WORK_MODE_RIDE
            ConfigStore.WORK_MODE_RIDE -> ConfigStore.WORK_MODE_DELIVERY
            else -> ConfigStore.WORK_MODE_AUTO
        }
        row2.addView(quickBtn(themedCtx, "Switch: ${formatWorkModeLabel(nextMode)}", primaryBg, onPrimaryInk) {
            config.workMode = nextMode
            refreshBubbleState()
            removePanel()
        })
        row2.addView(quickBtn(themedCtx, "Open App", secBg, secInk) {
            removePanel()
            startActivity(Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            })
        })
        card.addView(row2)

        val row3 = LinearLayout(themedCtx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, 0)
        }
        row3.addView(quickBtn(themedCtx, "Hide Bubble", secBg, secInk) {
            bubbleHidden = true
            removePanel()
            removeBubble()
            Toast.makeText(this, "Bubble hidden. Tafer keeps working.", Toast.LENGTH_SHORT).show()
        })
        card.addView(row3)

        card.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                removePanel()
                true
            } else {
                false
            }
        }

        val params = WindowManager.LayoutParams(
            dp(260),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(90)
        }

        val added = runCatching {
            windowManager?.addView(card, params)
            true
        }.getOrDefault(false)
        if (added) {
            panelView = card
            UiMotion.animateOverlayEnter(card, fromBottom = false)
        }
    }

    private fun quickBtn(ctx: Context, label: String, bgColor: Int, inkColor: Int, onClick: () -> Unit): Button {
        return Button(ctx).apply {
            text = label
            isAllCaps = false
            setTextColor(inkColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = ResourcesCompat.getFont(ctx, R.font.plus_jakarta_sans_semibold)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            minHeight = dp(44)
            minimumHeight = dp(44)
            stateListAnimator = null
            elevation = 0f
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(bgColor)
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(3), 0, dp(3), 0)
            }
            UiMotion.attachPressScale(this)
            setOnClickListener { onClick() }
        }
    }

    private fun removePanel() {
        panelView?.let { v -> runCatching { windowManager?.removeView(v) } }
        panelView = null
    }

    private fun removeBubble() {
        bubbleView?.let { v -> runCatching { windowManager?.removeView(v) } }
        bubbleView = null
        bubbleParams = null
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val CHANNEL_ID = "tafer_copilot_fgs"
        private const val NOTIF_ID = 4102
        private const val PAUSE_REFRESH_INTERVAL_MS = 60_000L
        private val WATCHED_PREF_KEYS = setOf(
            "copilot_enabled",
            "floating_bubble_enabled",
            "paused_until_ms",
            "go_to_keywords",
            "target_dest",
            "work_mode"
        )
        const val ACTION_SHOW_BUBBLE = "com.ridecopilot.action.SHOW_BUBBLE"
        const val ACTION_STOP = "com.ridecopilot.action.STOP_BUBBLE"

        fun sync(context: Context, forceShowBubble: Boolean = false) {
            val appCtx = context.applicationContext
            val config = ConfigStore(appCtx)
            if (config.copilotEnabled && config.floatingBubbleEnabled) {
                val intent = Intent(appCtx, BubbleService::class.java).apply {
                    if (forceShowBubble) action = ACTION_SHOW_BUBBLE
                }
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        appCtx.startForegroundService(intent)
                    } else {
                        appCtx.startService(intent)
                    }
                }
            } else {
                runCatching { appCtx.stopService(Intent(appCtx, BubbleService::class.java)) }
            }
        }
    }
}
