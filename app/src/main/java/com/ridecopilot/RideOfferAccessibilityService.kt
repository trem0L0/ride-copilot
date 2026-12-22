package com.ridecopilot

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.ConcurrentHashMap

class RideOfferAccessibilityService : AccessibilityService() {

    private lateinit var config: ConfigStore
    private var powerManager: PowerManager? = null

    @Volatile
    private var lastMapsScanMs: Long = 0L

    @Volatile
    private var lastOfferScanMs: Long = 0L

    @Volatile
    private var configuredPackagesKey: Set<String> = emptySet()

    private val lastScannedHashByPkg = ConcurrentHashMap<String, Pair<Int, Long>>()

    private val remoteConfigListener: (ParserConfig) -> Unit = { updated ->
        applyPackageFilter(updated)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        config = ConfigStore(applicationContext)
        powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        Log.d(TAG, "AccessibilityService connected")
        config.appendDebugCapture(
            "Service",
            packageName,
            listOf("AccessibilityService connected")
        )
        RemoteLogUploader.sendServiceHealthEvent(
            context = applicationContext,
            serviceName = "AccessibilityService",
            eventType = "Connected"
        )
        val active = RemoteConfigManager.getActiveConfig(applicationContext)
        applyPackageFilter(active)
        RemoteConfigManager.addListener(remoteConfigListener)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        RemoteConfigManager.removeListener(remoteConfigListener)
        lastScannedHashByPkg.clear()
        Log.w(TAG, "AccessibilityService unbound")
        RemoteLogUploader.sendServiceHealthEvent(
            context = applicationContext,
            serviceName = "AccessibilityService",
            eventType = "Disconnected"
        )
        return super.onUnbind(intent)
    }

    private fun applyPackageFilter(activeConfig: ParserConfig) {
        val watched = activeConfig.driverPackages + ParserConfig.GOOGLE_MAPS_PACKAGE
        if (watched == configuredPackagesKey) return
        runCatching {
            val info = serviceInfo ?: return
            info.packageNames = watched.toTypedArray()
            serviceInfo = info
            configuredPackagesKey = watched
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        try {
            if (!::config.isInitialized) {
                config = ConfigStore(applicationContext)
                powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            }
            if (!config.copilotEnabled) return
            if (powerManager?.isInteractive == false) return

            val activeConfig = RemoteConfigManager.getActiveConfig(applicationContext)
            val targetPackages = activeConfig.driverPackages
            val eventPkg = event.packageName?.toString()
            val isWindowState = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            val isMapsEvent = eventPkg == ParserConfig.GOOGLE_MAPS_PACKAGE
            val isDriverEvent = eventPkg != null && eventPkg in targetPackages

            // Fast-path: ignore unrelated apps or null-package storms before touching WindowManager IPC
            if (!isMapsEvent && !isDriverEvent) {
                return
            }

            val now = System.currentTimeMillis()
            if (isMapsEvent) {
                if (!isWindowState && (now - lastMapsScanMs) < activeConfig.tuning.mapsScanIntervalMs) {
                    return
                }
            } else {
                if (config.isPausedNow()) return
                if (!isWindowState && (now - lastOfferScanMs) < MIN_OFFER_SCAN_INTERVAL_MS) {
                    return
                }
                lastOfferScanMs = now
            }

            val candidateRoots = LinkedHashMap<String, AccessibilityNodeInfo>()
            var mapsRoot: AccessibilityNodeInfo? = null
            val paused = config.isPausedNow()

            val allWindows = runCatching { windows }.getOrNull()
            if (allWindows != null) {
                for (win in allWindows) {
                    val root = runCatching { win.root }.getOrNull() ?: continue
                    val pkg = root.packageName?.toString() ?: continue
                    if (!paused && pkg in targetPackages) {
                        candidateRoots[pkg] = root
                    } else if (pkg == ParserConfig.GOOGLE_MAPS_PACKAGE && mapsRoot == null) {
                        mapsRoot = root
                    }
                }
            }

            if (!paused && isDriverEvent && eventPkg !in candidateRoots) {
                val fallbackRoot = findRootForPackage(event, eventPkg!!)
                if (fallbackRoot != null) {
                    candidateRoots[eventPkg] = fallbackRoot
                }
            } else if (isMapsEvent && mapsRoot == null) {
                mapsRoot = findRootForPackage(event, ParserConfig.GOOGLE_MAPS_PACKAGE)
            }

            if (mapsRoot != null) {
                scanGoogleMapsWindow(mapsRoot, activeConfig.tuning.mapsScanIntervalMs)
            }

            for ((pkg, root) in candidateRoots) {
                val lines = mutableListOf<String>()
                collectTextNodes(root, lines, depth = 0, maxNodes = MAX_OFFER_NODES, maxDepth = MAX_TREE_DEPTH)
                if (lines.isEmpty()) {
                    OfferOcrFallback.tryFallbackIfNeeded(this, pkg, lines, activeConfig, isWindowState)
                    continue
                }

                // Skip redundant parsing/dispatch when the exact same text is still on screen
                val contentHash = lines.hashCode()
                val prev = lastScannedHashByPkg[pkg]
                if (!isWindowState && prev != null && prev.first == contentHash && (now - prev.second) < UNCHANGED_SCREEN_COOLDOWN_MS) {
                    continue
                }
                lastScannedHashByPkg[pkg] = contentHash to now

                // Only pay for the second multi-card tree walk when 2+ action buttons are actually visible
                if (hasMultipleActionButtons(lines)) {
                    val cardGroups = extractMultiCardLineGroups(root, activeConfig)
                    if (cardGroups.size >= 2) {
                        val bestLines = cardGroups.firstOrNull { card ->
                            RideOfferParser.parse(pkg, card, activeConfig) != null
                        } ?: cardGroups.first()
                        OfferDispatcher.processLines(applicationContext, "Overlay/Card", pkg, bestLines)
                        continue
                    }
                }

                OfferDispatcher.processLines(applicationContext, "Overlay/App", pkg, lines)
                ActiveTripDestinationParser.parse(pkg, lines, activeConfig)?.let { activeTrip ->
                    MapsDestinationTracker.onRideAcceptedDestination(
                        context = applicationContext,
                        platform = activeTrip.platform,
                        destination = activeTrip.destination,
                        channel = "active_trip_ui"
                    )
                }
                OfferOcrFallback.tryFallbackIfNeeded(this, pkg, lines, activeConfig, isWindowState)
            }
        } catch (e: Exception) {
            RemoteLogUploader.sendErrorEvent(
                context = applicationContext,
                component = "RideOfferAccessibilityService",
                throwable = e,
                details = mapOf("event_pkg" to event.packageName?.toString())
            )
        }
    }

    private fun findRootForPackage(event: AccessibilityEvent, expectedPkg: String): AccessibilityNodeInfo? {
        return runCatching {
            var sourceRoot = event.source
            var guard = 0
            while (sourceRoot?.parent != null && guard < 35) {
                sourceRoot = sourceRoot.parent
                guard++
            }
            val candidate = sourceRoot ?: rootInActiveWindow
            candidate?.takeIf { it.packageName?.toString() == expectedPkg }
        }.getOrNull()
    }

    private fun scanGoogleMapsWindow(root: AccessibilityNodeInfo, intervalMs: Long) {
        val now = System.currentTimeMillis()
        if ((now - lastMapsScanMs) < intervalMs) return
        lastMapsScanMs = now

        val nodes = mutableListOf<MapsUiNode>()
        collectMapsNodes(root, nodes, depth = 0, maxNodes = 120, maxDepth = MAX_TREE_DEPTH)
        if (nodes.isEmpty()) return

        val parsed = MapsUiParser.parse(nodes) ?: return
        val rawUiLines = nodes.mapNotNull { n ->
            val idPart = n.viewId?.substringAfterLast("/")?.let { "[$it] " } ?: ""
            val txt = n.text?.takeIf { it.isNotBlank() } ?: n.contentDescription?.takeIf { it.isNotBlank() }
            txt?.let { "$idPart$it" }
        }.distinct().take(20)

        MapsDestinationTracker.onNavigationCaptured(
            context = applicationContext,
            channel = "accessibility_ui",
            parsed = parsed,
            rawUiLines = rawUiLines
        )
    }

    override fun onInterrupt() {
        // Nothing to release
    }

    /**
     * Isolates individual offer cards on multi-order queue screens (such as LoadShare "Orders Near You"
     * and Rapido multi-order lists) by locating each Accept/Choose button and walking up to its
     * card container so fares and distances from separate cards never mix.
     */
    private fun extractMultiCardLineGroups(
        root: AccessibilityNodeInfo,
        cfg: ParserConfig
    ): List<List<String>> {
        val actionButtons = mutableListOf<AccessibilityNodeInfo>()
        findActionButtons(root, actionButtons, depth = 0, maxDepth = MAX_TREE_DEPTH)
        if (actionButtons.size < 2) return emptyList()

        val cardLineGroups = mutableListOf<List<String>>()
        val seenSignatures = HashSet<String>()
        for (btn in actionButtons.take(6)) {
            var current = btn.parent
            var bestCardLines: List<String>? = null
            var hops = 0
            while (current != null && hops < 5) {
                val subButtons = mutableListOf<AccessibilityNodeInfo>()
                findActionButtons(current, subButtons, depth = 0, maxDepth = 6)
                if (subButtons.size > 1) break
                val subLines = mutableListOf<String>()
                collectTextNodes(current, subLines, depth = 0, maxNodes = 40, maxDepth = 8)
                val hasFare = subLines.any { cfg.prefixFareRegex.containsMatchIn(it) || cfg.suffixFareRegex.containsMatchIn(it) }
                val hasDist = subLines.any { cfg.distanceRegex.containsMatchIn(it) }
                if (hasFare && hasDist) {
                    bestCardLines = subLines
                }
                current = current.parent
                hops++
            }
            if (bestCardLines != null) {
                val sig = bestCardLines.take(8).joinToString("|")
                if (seenSignatures.add(sig)) {
                    cardLineGroups.add(bestCardLines)
                }
            }
        }
        return cardLineGroups
    }

    private fun findActionButtons(
        node: AccessibilityNodeInfo?,
        out: MutableList<AccessibilityNodeInfo>,
        depth: Int,
        maxDepth: Int
    ) {
        if (node == null || depth > maxDepth || out.size >= 8) return
        runCatching {
            val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
            if (txt == "accept" || txt == "accept order" || txt == "choose order" || txt == "confirm") {
                out.add(node)
                return
            }
            val count = node.childCount
            for (i in 0 until count) {
                if (out.size >= 8) break
                findActionButtons(node.getChild(i), out, depth + 1, maxDepth)
            }
        }
    }

    private fun collectTextNodes(
        node: AccessibilityNodeInfo?,
        out: MutableList<String>,
        depth: Int,
        maxNodes: Int,
        maxDepth: Int
    ) {
        if (node == null || out.size >= maxNodes || depth > maxDepth) return
        runCatching {
            node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
            node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
            val count = node.childCount
            for (i in 0 until count) {
                if (out.size >= maxNodes) break
                collectTextNodes(node.getChild(i), out, depth + 1, maxNodes, maxDepth)
            }
        }
    }

    private fun collectMapsNodes(
        node: AccessibilityNodeInfo?,
        out: MutableList<MapsUiNode>,
        depth: Int,
        maxNodes: Int,
        maxDepth: Int
    ) {
        if (node == null || out.size >= maxNodes || depth > maxDepth) return
        runCatching {
            val text = node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            val desc = node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            val viewId = node.viewIdResourceName?.trim()?.takeIf { it.isNotEmpty() }
            if (text != null || desc != null) {
                out.add(MapsUiNode(viewId = viewId, text = text, contentDescription = desc))
            }
            val count = node.childCount
            for (i in 0 until count) {
                if (out.size >= maxNodes) break
                collectMapsNodes(node.getChild(i), out, depth + 1, maxNodes, maxDepth)
            }
        }
    }

    companion object {
        private const val TAG = "RideCopilotA11y"
        private const val MIN_OFFER_SCAN_INTERVAL_MS = 350L
        private const val UNCHANGED_SCREEN_COOLDOWN_MS = 4_000L
        private const val MAX_OFFER_NODES = 160
        private const val MAX_TREE_DEPTH = 18
        private val ACTION_BUTTON_LABELS = setOf("accept", "accept order", "choose order", "confirm")

        internal fun hasMultipleActionButtons(lines: List<String>): Boolean {
            var hits = 0
            for (line in lines) {
                if (line.trim().lowercase() in ACTION_BUTTON_LABELS) {
                    hits++
                    if (hits >= 2) return true
                }
            }
            return false
        }
    }
}
