package com.ridecopilot

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class RideOfferAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val activeConfig = RemoteConfigManager.getActiveConfig(applicationContext)
        val targetPackages = activeConfig.driverPackages
        val candidateRoots = LinkedHashMap<String, AccessibilityNodeInfo>()

        val allWindows = windows
        if (allWindows != null) {
            for (win in allWindows) {
                val root = win.root ?: continue
                val pkg = root.packageName?.toString() ?: continue
                if (pkg in targetPackages) {
                    candidateRoots[pkg] = root
                }
            }
        }

        val eventPkg = event.packageName?.toString()
        if (eventPkg != null && eventPkg in targetPackages && eventPkg !in candidateRoots) {
            var sourceRoot = event.source
            while (sourceRoot?.parent != null) {
                sourceRoot = sourceRoot.parent
            }
            val fallbackRoot = sourceRoot ?: rootInActiveWindow
            if (fallbackRoot != null) {
                candidateRoots[eventPkg] = fallbackRoot
            }
        }

        for ((pkg, root) in candidateRoots) {
            val lines = mutableListOf<String>()
            collectTextNodes(root, lines)
            if (lines.isNotEmpty()) {
                OfferDispatcher.processLines(applicationContext, "Overlay/App", pkg, lines)
            }
        }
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
}
