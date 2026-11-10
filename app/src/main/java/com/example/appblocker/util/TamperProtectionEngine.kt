package com.example.appblocker.util

data class TamperDecision(
    val isBlocked: Boolean,
    val reason: String = ""
)

object TamperProtectionEngine {

    val UNINSTALL_INTERCEPT_PACKAGES = setOf(
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.miui.packageinstaller",
        "com.coloros.packageinstaller",
        "com.oppo.packageinstaller",
        "com.vivo.packageinstaller",
        "android",
        "com.android.vending",
        "com.android.settings"
    )

    fun isInstallerPackage(targetPackage: String): Boolean {
        val lower = targetPackage.lowercase()
        return lower.contains("permissioncontroller") ||
                lower.contains("packageinstaller") ||
                lower.contains("installer") ||
                lower == "android"
    }

    fun isSettingsPackage(targetPackage: String): Boolean {
        val lower = targetPackage.lowercase()
        return lower == "com.android.settings" || lower.contains("settings")
    }

    fun isPlayStorePackage(targetPackage: String): Boolean {
        return targetPackage.equals("com.android.vending", ignoreCase = true)
    }

    fun isTargetFocusGuard(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("focusguard") ||
                lower.contains("appblocker") ||
                lower.contains("com.example.appblocker")
    }

    fun shouldBlockTamper(
        targetPackage: String,
        eventType: Int,
        eventViewText: String,
        windowContent: String,
        isLauncher: Boolean,
        isScheduleActive: Boolean,
        isProtectionEnabled: Boolean
    ): TamperDecision {
        if (!isScheduleActive || !isProtectionEnabled) {
            return TamperDecision(isBlocked = false)
        }

        val combinedContent = "$eventViewText $windowContent"
        val targetsFocusGuard = isTargetFocusGuard(combinedContent)
        val lowerCombined = combinedContent.lowercase()

        // 1. LAUNCHER LONG PRESS: If user long-presses FocusGuard icon on launcher,
        // intercept immediately so the context menu (with Uninstall) never even appears!
        // AccessibilityEvent.TYPE_VIEW_LONG_CLICKED = 0x00000002
        if (isLauncher && eventType == 0x00000002) {
            if (isTargetFocusGuard(eventViewText) || targetsFocusGuard) {
                return TamperDecision(
                    isBlocked = true,
                    reason = "LAUNCHER_LONG_PRESS_FOCUSGUARD"
                )
            }
        }

        // 2. LAUNCHER UNINSTALL CLICK: If user taps "Uninstall" or "Remove" on launcher
        // AccessibilityEvent.TYPE_VIEW_CLICKED = 0x00000001
        if (isLauncher && eventType == 0x00000001) {
            val isUninstallAction = lowerCombined.contains("uninstall") ||
                    lowerCombined.contains("delete") ||
                    lowerCombined.contains("remove")
            if (targetsFocusGuard && isUninstallAction) {
                return TamperDecision(
                    isBlocked = true,
                    reason = "LAUNCHER_UNINSTALL_ACTION"
                )
            }
        }

        // 3. SETTINGS TAMPERING: If in Settings, block if viewing FocusGuard or Device Admin
        if (isSettingsPackage(targetPackage)) {
            val isTamperSettings = targetsFocusGuard ||
                    (lowerCombined.contains("device admin") && lowerCombined.contains("focusguard"))
            if (isTamperSettings) {
                return TamperDecision(
                    isBlocked = true,
                    reason = "SETTINGS_FOCUSGUARD_TAMPER"
                )
            }
        }

        // 4. UNINSTALL / PACKAGE INSTALLER CONFIRMATION DIALOG:
        // Handles com.google.android.permissioncontroller, com.android.packageinstaller, etc.
        if (isInstallerPackage(targetPackage)) {
            val isUninstallPrompt = lowerCombined.contains("uninstall") ||
                    lowerCombined.contains("delete") ||
                    lowerCombined.contains("do you want to uninstall")
            if (targetsFocusGuard && isUninstallPrompt) {
                return TamperDecision(
                    isBlocked = true,
                    reason = "INSTALLER_UNINSTALL_DIALOG"
                )
            }
            // If the uninstaller dialog shows FocusGuard as the title/subject
            if (targetsFocusGuard) {
                return TamperDecision(
                    isBlocked = true,
                    reason = "INSTALLER_FOCUSGUARD_TARGET"
                )
            }
        }

        // 5. GOOGLE PLAY STORE: If user navigates to FocusGuard on Google Play Store
        if (isPlayStorePackage(targetPackage)) {
            if (targetsFocusGuard && lowerCombined.contains("uninstall")) {
                return TamperDecision(
                    isBlocked = true,
                    reason = "PLAY_STORE_UNINSTALL"
                )
            }
        }

        return TamperDecision(isBlocked = false)
    }
}
