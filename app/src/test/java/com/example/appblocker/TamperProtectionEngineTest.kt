package com.example.appblocker

import com.example.appblocker.util.TamperProtectionEngine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class TamperProtectionEngineTest {

    private val TYPE_VIEW_CLICKED = 0x00000001
    private val TYPE_VIEW_LONG_CLICKED = 0x00000002
    private val TYPE_WINDOW_STATE_CHANGED = 0x00000020

    @Test
    fun testLauncherLongPressFocusGuard_IsBlocked() {
        // User long-presses FocusGuard icon on Pixel Launcher
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.google.android.apps.nexuslauncher",
            eventType = TYPE_VIEW_LONG_CLICKED,
            eventViewText = "FocusGuard",
            windowContent = "Home screen FocusGuard",
            isLauncher = true,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertTrue("Long-pressing FocusGuard icon on launcher must be blocked", decision.isBlocked)
        assertEquals("LAUNCHER_LONG_PRESS_FOCUSGUARD", decision.reason)
    }

    @Test
    fun testLauncherRegularClickFocusGuard_IsNotBlocked() {
        // User regularly clicks FocusGuard on launcher to view their remaining time
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.google.android.apps.nexuslauncher",
            eventType = TYPE_VIEW_CLICKED,
            eventViewText = "FocusGuard",
            windowContent = "Home screen FocusGuard",
            isLauncher = true,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertFalse("Regularly clicking FocusGuard to open it must not be blocked by tamper protection", decision.isBlocked)
    }

    @Test
    fun testLauncherLongPressOtherApp_IsNotBlocked() {
        // User long presses some other app (e.g. YouTube)
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.google.android.apps.nexuslauncher",
            eventType = TYPE_VIEW_LONG_CLICKED,
            eventViewText = "YouTube",
            windowContent = "Home screen YouTube",
            isLauncher = true,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertFalse("Long pressing a non-FocusGuard app should not be blocked by tamper guard", decision.isBlocked)
    }

    @Test
    fun testPermissionControllerUninstallDialog_IsBlocked() {
        // Android 11+ PermissionController confirmation dialog
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.google.android.permissioncontroller",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "",
            windowContent = "FocusGuard Do you want to uninstall this app? Cancel OK",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertTrue("PermissionController uninstallation dialog for FocusGuard must be blocked", decision.isBlocked)
    }

    @Test
    fun testAospPackageInstallerDialog_IsBlocked() {
        // AOSP com.android.packageinstaller
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.android.packageinstaller",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "FocusGuard",
            windowContent = "Do you want to uninstall FocusGuard? Cancel OK",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertTrue("PackageInstaller uninstallation dialog must be blocked", decision.isBlocked)
    }

    @Test
    fun testSamsungPackageInstallerDialog_IsBlocked() {
        // Samsung com.samsung.android.packageinstaller
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.samsung.android.packageinstaller",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "",
            windowContent = "Uninstall FocusGuard? Cancel Uninstall",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertTrue("Samsung packageinstaller uninstallation dialog must be blocked", decision.isBlocked)
    }

    @Test
    fun testSettingsFocusGuardAppInfo_IsBlocked() {
        // Going to Settings -> Apps -> FocusGuard (App Info)
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.android.settings",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "FocusGuard",
            windowContent = "App info FocusGuard Uninstall Force stop Storage & cache",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertTrue("Settings App Info for FocusGuard must be blocked", decision.isBlocked)
        assertEquals("SETTINGS_FOCUSGUARD_TAMPER", decision.reason)
    }

    @Test
    fun testSettingsDeviceAdminFocusGuard_IsBlocked() {
        // Going to Settings -> Security -> Device admin apps -> FocusGuard
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.android.settings",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "Device admin apps",
            windowContent = "Device admin apps FocusGuard Deactivate this device admin app",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertTrue("Attempting to deactivate Device Admin in Settings must be blocked", decision.isBlocked)
        assertEquals("SETTINGS_FOCUSGUARD_TAMPER", decision.reason)
    }

    @Test
    fun testSettingsDeviceAdminList_IsBlocked() {
        // User opens Device admin apps list in Settings where FocusGuard has a toggle/switch
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.android.settings",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "Device admin apps",
            windowContent = "Device admin apps FocusGuard Active Find My Device",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertTrue("Viewing FocusGuard in Device Admin apps list must be blocked", decision.isBlocked)
        assertEquals("SETTINGS_FOCUSGUARD_TAMPER", decision.reason)
    }

    @Test
    fun testSettingsDeviceAdminDisableDialog_IsBlocked() {
        // User taps FocusGuard in Device Admin and gets a dialog saying "Disable"
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.android.settings",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "",
            windowContent = "FocusGuard Disable this device admin app? Cancel Disable",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertTrue("Disabling Device Admin must be blocked", decision.isBlocked)
        assertEquals("SETTINGS_FOCUSGUARD_TAMPER", decision.reason)
    }

    @Test
    fun testSettingsDeviceAdminTurnOff_IsBlocked() {
        // OEM phone showing "Turn off" for device admin
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.android.settings",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "",
            windowContent = "Device admin FocusGuard Turn off Cancel",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertTrue("Turning off Device Admin must be blocked", decision.isBlocked)
        assertEquals("SETTINGS_FOCUSGUARD_TAMPER", decision.reason)
    }

    @Test
    fun testSettingsAllowOverlayPermission_IsNotBlocked() {
        // User taps "Grant Permission" for Overlay inside FocusGuard, opening Display Over Other Apps
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.android.settings",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "FocusGuard",
            windowContent = "Display over other apps FocusGuard Allow display over other apps Permit drawing over other apps",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertFalse("Granting Overlay permission in Settings must NOT be blocked", decision.isBlocked)
    }

    @Test
    fun testSettingsAllowAccessibilityPermission_IsNotBlocked() {
        // User taps "Grant Permission" for Accessibility inside FocusGuard
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.android.settings",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "Accessibility",
            windowContent = "Accessibility FocusGuard App Interceptor Use FocusGuard App Interceptor Shortcut",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertFalse("Granting Accessibility permission in Settings must NOT be blocked", decision.isBlocked)
    }

    @Test
    fun testPackageInstallerAppUpdate_IsNotBlocked() {
        // User downloads an APK update for FocusGuard and opens it in Package Installer
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.google.android.packageinstaller",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "FocusGuard",
            windowContent = "FocusGuard Do you want to update this app? Update Cancel",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertFalse("Updating FocusGuard via Package Installer must NOT be blocked", decision.isBlocked)
    }

    @Test
    fun testSettingsNormalSettings_IsNotBlocked() {
        // Normal Settings navigation (e.g. Wi-Fi, Display, Battery)
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.android.settings",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "Network & internet",
            windowContent = "Wi-Fi SIMs Airplane mode Hotspot",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertFalse("Normal Settings screens must not be blocked", decision.isBlocked)
    }

    @Test
    fun testInactiveSchedule_AllowsUninstall() {
        // Outside the focus window, the user has full freedom to uninstall FocusGuard
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.google.android.permissioncontroller",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "",
            windowContent = "FocusGuard Do you want to uninstall this app? Cancel OK",
            isLauncher = false,
            isScheduleActive = false, // Schedule is INACTIVE
            isProtectionEnabled = true
        )
        assertFalse("When focus window is inactive, uninstallation must be permitted", decision.isBlocked)
    }

    @Test
    fun testXiaomiPackageInstaller_IsBlocked() {
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.miui.packageinstaller",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "",
            windowContent = "FocusGuard Uninstall this application? Cancel OK",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertTrue("Xiaomi MIUI packageinstaller uninstallation must be blocked", decision.isBlocked)
    }

    @Test
    fun testColorOsPackageInstaller_IsBlocked() {
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.coloros.packageinstaller",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "",
            windowContent = "Do you want to uninstall FocusGuard? Cancel Uninstall",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertTrue("ColorOS packageinstaller uninstallation must be blocked", decision.isBlocked)
    }

    @Test
    fun testVivoPackageInstaller_IsBlocked() {
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.vivo.packageinstaller",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "",
            windowContent = "Do you want to remove FocusGuard? Cancel OK",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertTrue("Vivo packageinstaller uninstallation must be blocked", decision.isBlocked)
    }

    @Test
    fun testPlayStoreFocusGuardUninstall_IsBlocked() {
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.android.vending",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "FocusGuard",
            windowContent = "FocusGuard Uninstall Open",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertTrue("Google Play Store uninstallation of FocusGuard must be blocked", decision.isBlocked)
    }

    @Test
    fun testLauncherUninstallClickOnFocusGuard_IsBlocked() {
        // In case popup somehow showed with Uninstall option for FocusGuard
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.google.android.apps.nexuslauncher",
            eventType = TYPE_VIEW_CLICKED,
            eventViewText = "Uninstall",
            windowContent = "FocusGuard App info Pause Uninstall",
            isLauncher = true,
            isScheduleActive = true,
            isProtectionEnabled = true
        )
        assertTrue("Tapping Uninstall for FocusGuard in launcher popup must be blocked", decision.isBlocked)
    }

    @Test
    fun testProtectionDisabled_AllowsUninstall() {
        // If user explicitly turned off protection during an inactive window
        val decision = TamperProtectionEngine.shouldBlockTamper(
            targetPackage = "com.google.android.permissioncontroller",
            eventType = TYPE_WINDOW_STATE_CHANGED,
            eventViewText = "",
            windowContent = "FocusGuard Do you want to uninstall this app? Cancel OK",
            isLauncher = false,
            isScheduleActive = true,
            isProtectionEnabled = false // Protection toggle OFF
        )
        assertFalse("When protection is disabled, tamper guard is bypassed", decision.isBlocked)
    }
}
