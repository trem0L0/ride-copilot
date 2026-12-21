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

        val activeConfig = RemoteConfigManager.getActiveConfig(applicationContext)
        val targetPackages = activeConfig.driverPackages
        val candidateRoots = LinkedHashMap<String, AccessibilityNodeInfo>()
        var mapsRoot: AccessibilityNodeInfo? = null

        val allWindows = windows
        if (allWindows != null) {
            for (win in allWindows) {
                val root = win.root ?: continue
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
            scanGoogleMapsWindow(mapsRoot)
        }

        for ((pkg, root) in candidateRoots) {
            val lines = mutableListOf<String>()
            collectTextNodes(root, lines)
            if (lines.isNotEmpty()) {
                OfferDispatcher.processLines(applicationContext, "Overlay/App", pkg, lines)
            }
        }
    }

    private fun findRootForPackage(event: AccessibilityEvent, expectedPkg: String): AccessibilityNodeInfo? {
        var sourceRoot = event.source
        while (sourceRoot?.parent != null) {
            sourceRoot = sourceRoot.parent
        }
        val candidate = sourceRoot ?: rootInActiveWindow
        return candidate?.takeIf { it.packageName?.toString() == expectedPkg }
    }

    private fun scanGoogleMapsWindow(root: AccessibilityNodeInfo) {
        val now = System.currentTimeMillis()
        if ((now - lastMapsScanMs) < MAPS_SCAN_INTERVAL_MS) return
        lastMapsScanMs = now

        val nodes = mutableListOf<MapsUiNode>()
        collectMapsNodes(root, nodes, maxNodes = 120)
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

    private fun collectTextNodes(node: AccessibilityNodeInfo?, out: MutableList<String>) {
        if (node == null) return
        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        for (i in 0 until node.childCount) {
            collectTextNodes(node.getChild(i), out)
        }
    }

    private fun collectMapsNodes(
        node: AccessibilityNodeInfo?,
        out: MutableList<MapsUiNode>,
        maxNodes: Int
    ) {
        if (node == null || out.size >= maxNodes) return
        val text = node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val desc = node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val viewId = node.viewIdResourceName?.trim()?.takeIf { it.isNotEmpty() }
        if (text != null || desc != null) {
            out.add(MapsUiNode(viewId = viewId, text = text, contentDescription = desc))
        }
        for (i in 0 until node.childCount) {
            if (out.size >= maxNodes) break
            collectMapsNodes(node.getChild(i), out, maxNodes)
        }
    }

    companion object {
        private const val TAG = "RideCopilotA11y"
        private const val MAPS_SCAN_INTERVAL_MS = 2_000L
    }
}
