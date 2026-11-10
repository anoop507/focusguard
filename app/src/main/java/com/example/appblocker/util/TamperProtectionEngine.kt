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

        // 3. SETTINGS: Distinguish legitimate permission granting from tampering!
        if (isSettingsPackage(targetPackage)) {
            if (targetsFocusGuard) {
                val isPermissionSetup = lowerCombined.contains("display over other apps") ||
                        lowerCombined.contains("appear on top") ||
                        lowerCombined.contains("draw over other apps") ||
                        lowerCombined.contains("allow display over other apps") ||
                        lowerCombined.contains("accessibility") ||
                        lowerCombined.contains("use focusguard") ||
                        lowerCombined.contains("activate this device admin") ||
                        lowerCombined.contains("unrestricted") ||
                        lowerCombined.contains("battery")

                val isDeactivateAdmin = lowerCombined.contains("deactivate")

                val isAppInfoOrUninstall = lowerCombined.contains("uninstall") ||
                        lowerCombined.contains("force stop") ||
                        lowerCombined.contains("clear storage") ||
                        lowerCombined.contains("clear data") ||
                        lowerCombined.contains("clear cache") ||
                        lowerCombined.contains("app info")

                // If user is trying to deactivate Device Admin in Settings -> BLOCK!
                if (isDeactivateAdmin) {
                    return TamperDecision(
                        isBlocked = true,
                        reason = "SETTINGS_DEACTIVATE_ADMIN"
                    )
                }

                // If user is on App Info or attempting uninstall/force stop -> BLOCK!
                // But if they are purely on the overlay/accessibility permission grant page -> ALLOW!
                if (isAppInfoOrUninstall && !isPermissionSetup) {
                    return TamperDecision(
                        isBlocked = true,
                        reason = "SETTINGS_FOCUSGUARD_TAMPER"
                    )
                }
            }
        }

        // 4. UNINSTALL / PACKAGE INSTALLER:
        // ONLY block when it is an UNINSTALLATION prompt!
        // Never block when the user is INSTALLING or UPDATING FocusGuard!
        if (isInstallerPackage(targetPackage)) {
            val isUninstallPrompt = lowerCombined.contains("uninstall") ||
                    lowerCombined.contains("delete") ||
                    lowerCombined.contains("remove") ||
                    lowerCombined.contains("do you want to uninstall")
            val strippedWithoutUninstall = lowerCombined.replace("uninstall", "")
            val isUpdateOrInstall = strippedWithoutUninstall.contains("update") ||
                    strippedWithoutUninstall.contains("install")

            if (targetsFocusGuard && isUninstallPrompt && !isUpdateOrInstall) {
                return TamperDecision(
                    isBlocked = true,
                    reason = "INSTALLER_UNINSTALL_DIALOG"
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
