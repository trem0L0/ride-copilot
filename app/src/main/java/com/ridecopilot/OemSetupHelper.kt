package com.ridecopilot

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat

data class OemPlaybook(
    val brandLabel: String,
    val steps: List<String>,
    val hasAutostartShortcut: Boolean
)

data class CopilotHealthReport(
    val accessibilityOk: Boolean,
    val overlayOk: Boolean,
    val notificationsOk: Boolean,
    val batteryUnrestricted: Boolean,
    val installedDriverApps: List<String>,
    val isPaused: Boolean,
    val pauseRemainingMin: Int,
    val diagnosticSummary: String
)

object OemSetupHelper {

    fun isAccessibilityEnabled(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
        val enabled = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        return enabled.any { it.resolveInfo?.serviceInfo?.packageName == context.packageName }
    }

    fun isOverlayEnabled(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun isNotificationListenerEnabled(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    @Volatile private var cachedAppsKey: Set<String> = emptySet()
    @Volatile private var cachedAppsMs: Long = 0L
    @Volatile private var cachedAppsList: List<String> = emptyList()
    private const val INSTALLED_APPS_TTL_MS = 60_000L

    fun detectInstalledDriverApps(context: Context, parserConfig: ParserConfig): List<String> {
        val now = System.currentTimeMillis()
        if (parserConfig.driverPackages == cachedAppsKey && (now - cachedAppsMs) < INSTALLED_APPS_TTL_MS) {
            return cachedAppsList
        }
        val pm = context.packageManager
        val found = LinkedHashSet<String>()
        for (pkg in parserConfig.driverPackages) {
            val installed = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, android.content.pm.PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                true
            }.getOrDefault(false)
            if (installed) {
                found.add(parserConfig.resolvePlatformName(pkg))
            }
        }
        val result = found.toList()
        cachedAppsKey = parserConfig.driverPackages
        cachedAppsMs = now
        cachedAppsList = result
        return result
    }

    fun buildHealthReport(context: Context): CopilotHealthReport {
        val config = ConfigStore(context)
        val parserCfg = RemoteConfigManager.getActiveConfig(context)
        val a11yOk = isAccessibilityEnabled(context)
        val overlayOk = isOverlayEnabled(context)
        val notifOk = isNotificationListenerEnabled(context)
        val batteryOk = isIgnoringBatteryOptimizations(context)
        val installed = detectInstalledDriverApps(context, parserCfg)
        val paused = config.isPausedNow()
        val pauseMin = config.pauseRemainingMinutes()

        val lastEntry = RideHistoryStore(context).getAll().firstOrNull()
        val summary = when {
            !config.copilotEnabled ->
                "Copilot is switched OFF. Turn on the main toggle to resume live alerts."
            paused ->
                "Copilot is paused for $pauseMin min. Tap Resume in the floating bubble or app."
            !a11yOk ->
                "Blocking: Accessibility service is OFF (Android may have disabled it). Re-enable Tafer in Accessibility settings."
            !overlayOk ->
                "Blocking: 'Display over other apps' is OFF. Offers are parsed but banners cannot appear."
            !batteryOk ->
                "Warning: Battery optimization is active — ${getPlaybook().brandLabel} may stop Tafer in the background. Set Battery to Unrestricted."
            installed.isEmpty() ->
                "No driver or delivery app detected on this phone. Download Uber Driver, Rapido, Ola, Zomato, or Swiggy to start evaluating offers."
            lastEntry == null ->
                "All systems healthy (${installed.joinToString(", ")} detected). Open your driver app to evaluate offers."
            else -> {
                val note = lastEntry.filterNote.ifBlank { "Verdict: ${lastEntry.verdict}" }
                "All systems healthy. Last offer (${lastEntry.platform} ${lastEntry.currencySymbol}${lastEntry.grossFare.toInt()}): $note"
            }
        }

        return CopilotHealthReport(
            accessibilityOk = a11yOk,
            overlayOk = overlayOk,
            notificationsOk = notifOk,
            batteryUnrestricted = batteryOk,
            installedDriverApps = installed,
            isPaused = paused,
            pauseRemainingMin = pauseMin,
            diagnosticSummary = summary
        )
    }

    fun getPlaybook(): OemPlaybook {
        val m = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        return when {
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> OemPlaybook(
                brandLabel = "Xiaomi / Redmi / Poco",
                steps = listOf(
                    "1. Battery saver → choose 'No restrictions' for Tafer.",
                    "2. Enable 'Autostart' (Background autostart) for Tafer.",
                    "3. Lock Tafer in Recent Apps (long-press card → Lock icon)."
                ),
                hasAutostartShortcut = true
            )
            m.contains("samsung") -> OemPlaybook(
                brandLabel = "Samsung",
                steps = listOf(
                    "1. App info → Battery → select 'Unrestricted'.",
                    "2. Device Care → Battery → Background usage limits → add Tafer to 'Never sleeping apps'."
                ),
                hasAutostartShortcut = false
            )
            m.contains("oppo") || m.contains("realme") || m.contains("oneplus") -> OemPlaybook(
                brandLabel = "Oppo / Realme / OnePlus",
                steps = listOf(
                    "1. App info → Battery usage → enable 'Allow background activity' & 'Allow auto-launch'.",
                    "2. Lock Tafer in Recent Apps so ColorOS/OxygenOS never kills it."
                ),
                hasAutostartShortcut = true
            )
            m.contains("vivo") || m.contains("iqoo") -> OemPlaybook(
                brandLabel = "Vivo / iQOO",
                steps = listOf(
                    "1. App info → Battery → 'Background power consumption' → Allow.",
                    "2. iManager → App Manager → Autostart → enable Tafer."
                ),
                hasAutostartShortcut = true
            )
            m.contains("huawei") || m.contains("honor") -> OemPlaybook(
                brandLabel = "Huawei / Honor",
                steps = listOf(
                    "1. Battery → App launch → find Tafer → switch OFF 'Manage automatically'.",
                    "2. Enable all three: Auto-launch, Secondary launch, Run in background."
                ),
                hasAutostartShortcut = true
            )
            else -> OemPlaybook(
                brandLabel = Build.MANUFACTURER.ifBlank { "Android" },
                steps = listOf(
                    "1. App info → Battery → choose 'Unrestricted' / 'Don't optimize'.",
                    "2. Keep Tafer unlocked from adaptive battery restrictions."
                ),
                hasAutostartShortcut = false
            )
        }
    }

    fun requestIgnoreBatteryOptimizations(context: Context) {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (!opened) {
            openAppDetails(context)
        }
    }

    fun openAutostartSettings(context: Context): Boolean {
        val candidates = listOf(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.oplus.safecenter", "com.oplus.safecenter.startupapp.StartupAppListActivity"),
            ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
            ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity")
        )
        for (cn in candidates) {
            val intent = Intent().apply {
                component = cn
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) {
                return true
            }
        }
        openAppDetails(context)
        return false
    }

    fun openAppDetails(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}
