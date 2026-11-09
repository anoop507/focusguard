package com.example.appblocker.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.example.appblocker.data.repository.PreferencesRepository
import com.example.appblocker.ui.BlockOverlayActivity
import com.example.appblocker.util.TimeScheduleValidator

class BlockerAccessibilityService : AccessibilityService() {

    private lateinit var preferencesRepository: PreferencesRepository
    private var lastBlockedTime: Long = 0L
    private var lastBlockedPackage: String? = null

    companion object {
        private const val TAG = "BlockerService"
        private const val DEBOUNCE_INTERVAL_MS = 300L

        // System packages and launchers
        private val SYSTEM_WHITELIST = setOf(
            "com.android.systemui",
            "com.google.android.apps.nexuslauncher",
            "com.android.launcher",
            "com.android.launcher3",
            "com.sec.android.app.launcher",
            "com.miui.home",
            "com.oppo.launcher",
            "com.oneplus.launcher",
            "com.huawei.android.launcher",
            "com.transsion.hilauncher",
            "android"
        )

        fun isServiceEnabled(context: Context): Boolean {
            val expectedServiceName = "${context.packageName}/${BlockerAccessibilityService::class.java.canonicalName}"
            val enabledServicesSetting = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false

            val colonSplitter = TextUtils.SimpleStringSplitter(':')
            colonSplitter.setString(enabledServicesSetting)

            while (colonSplitter.hasNext()) {
                val componentName = colonSplitter.next()
                if (componentName.equals(expectedServiceName, ignoreCase = true)) {
                    return true
                }
            }
            return false
        }
    }

    override fun onCreate() {
        super.onCreate()
        preferencesRepository = PreferencesRepository.getInstance(applicationContext)
        Log.d(TAG, "BlockerAccessibilityService created")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        try {
            val info = serviceInfo ?: AccessibilityServiceInfo()
            info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                    AccessibilityEvent.TYPE_WINDOWS_CHANGED
            info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            info.notificationTimeout = 20
            info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            serviceInfo = info
            Log.d(TAG, "BlockerAccessibilityService connected successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Error configuring serviceInfo", e)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        try {
            val targetPackage = event.packageName?.toString()
                ?: rootInActiveWindow?.packageName?.toString()
                ?: return

            // If user is on home screen or in FocusGuard, clear last blocked package
            // so reopening the blocked app is always caught immediately
            if (targetPackage == packageName || SYSTEM_WHITELIST.contains(targetPackage)) {
                lastBlockedPackage = null
                return
            }

            val schedule = preferencesRepository.cachedSchedule.value
            if (!TimeScheduleValidator.isScheduleActive(schedule)) {
                return
            }

            val blockedPackages = preferencesRepository.cachedBlockedPackages.value
            if (!blockedPackages.contains(targetPackage)) {
                return
            }

            val now = System.currentTimeMillis()
            if (targetPackage == lastBlockedPackage && (now - lastBlockedTime) < DEBOUNCE_INTERVAL_MS) {
                return
            }

            lastBlockedTime = now
            lastBlockedPackage = targetPackage
            Log.w(TAG, "Enforcing block on: $targetPackage")

            if (Settings.canDrawOverlays(this)) {
                // Launch full screen overlay directly over the blocked app
                val overlayIntent = Intent(this, BlockOverlayActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION
                    putExtra(BlockOverlayActivity.EXTRA_PACKAGE_NAME, targetPackage)
                }
                startActivity(overlayIntent)
            } else {
                // If overlay permission was not granted by user, fallback to home redirection
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in onAccessibilityEvent", e)
        }
    }

    override fun onInterrupt() {
        Log.d(TAG, "BlockerAccessibilityService interrupted")
    }
}
