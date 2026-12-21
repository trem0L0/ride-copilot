package com.ridecopilot

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class RideOfferAccessibilityService : AccessibilityService() {

    @Volatile
    private var lastMapsScanMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d(TAG, "AccessibilityService connected")
        ConfigStore(applicationContext).appendDebugCapture(
            "Service",
            packageName,
            listOf("AccessibilityService connected")
        )
        RemoteLogUploader.sendServiceHealthEvent(
            context = applicationContext,
            serviceName = "AccessibilityService",
            eventType = "Connected"
        )
        RemoteConfigManager.getActiveConfig(applicationContext)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Log.w(TAG, "AccessibilityService unbound")
        RemoteLogUploader.sendServiceHealthEvent(
            context = applicationContext,
            serviceName = "AccessibilityService",
            eventType = "Disconnected"
        )
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        try {
            val activeConfig = RemoteConfigManager.getActiveConfig(applicationContext)
            val targetPackages = activeConfig.driverPackages
            val candidateRoots = LinkedHashMap<String, AccessibilityNodeInfo>()
            var mapsRoot: AccessibilityNodeInfo? = null

            val allWindows = runCatching { windows }.getOrNull()
            if (allWindows != null) {
                for (win in allWindows) {
                    val root = runCatching { win.root }.getOrNull() ?: continue
                    val pkg = root.packageName?.toString() ?: continue
                    if (pkg in targetPackages) {
                        candidateRoots[pkg] = root
                    } else if (pkg == ParserConfig.GOOGLE_MAPS_PACKAGE && mapsRoot == null) {
                        mapsRoot = root
                    }
                }
            }

            val eventPkg = event.packageName?.toString()
            if (eventPkg != null && eventPkg in targetPackages && eventPkg !in candidateRoots) {
                val fallbackRoot = findRootForPackage(event, eventPkg)
                if (fallbackRoot != null) {
                    candidateRoots[eventPkg] = fallbackRoot
                }
            } else if (eventPkg == ParserConfig.GOOGLE_MAPS_PACKAGE && mapsRoot == null) {
                mapsRoot = findRootForPackage(event, ParserConfig.GOOGLE_MAPS_PACKAGE)
            }

            if (mapsRoot != null) {
                scanGoogleMapsWindow(mapsRoot, activeConfig.tuning.mapsScanIntervalMs)
            }

            for ((pkg, root) in candidateRoots) {
                val lines = mutableListOf<String>()
                collectTextNodes(root, lines, depth = 0, maxNodes = MAX_OFFER_NODES, maxDepth = MAX_TREE_DEPTH)
                if (lines.isNotEmpty()) {
                    OfferDispatcher.processLines(applicationContext, "Overlay/App", pkg, lines)
                    ActiveTripDestinationParser.parse(pkg, lines, activeConfig)?.let { activeTrip ->
                        MapsDestinationTracker.onRideAcceptedDestination(
                            context = applicationContext,
                            platform = activeTrip.platform,
                            destination = activeTrip.destination,
                            channel = "active_trip_ui"
                        )
                    }
                }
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
        private const val MAX_OFFER_NODES = 160
        private const val MAX_TREE_DEPTH = 18
    }
}
