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
        private const val DEBOUNCE_INTERVAL_MS = 800L

        // System packages that should never be intercepted
        private val SYSTEM_WHITELIST = setOf(
            "com.android.systemui",
            "com.google.android.apps.nexuslauncher",
            "com.android.launcher",
            "com.android.launcher3",
            "com.sec.android.app.launcher",
            "com.miui.home",
            "com.oppo.launcher",
            "com.huawei.android.launcher",
            "android"
        )

        /**
         * Checks whether this accessibility service is currently enabled by the user in Android settings.
         */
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
        serviceInfo = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            notificationTimeout = 50
            flags = AccessibilityServiceInfo.FLAG_DEFAULT or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        Log.d(TAG, "BlockerAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val targetPackage = event.packageName?.toString() ?: return

        // Never intercept self or launcher/system UI
        if (targetPackage == packageName || SYSTEM_WHITELIST.contains(targetPackage)) {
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
        Log.w(TAG, "Intercepted launch of blocked app: $targetPackage during active schedule")

        // 1. Immediately send user to Home screen to stop the target app from running
        performGlobalAction(GLOBAL_ACTION_HOME)

        // 2. Launch our full-screen BlockOverlayActivity to inform the user
        val overlayIntent = Intent(this, BlockOverlayActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(BlockOverlayActivity.EXTRA_PACKAGE_NAME, targetPackage)
        }
        startActivity(overlayIntent)
    }

    override fun onInterrupt() {
        Log.d(TAG, "BlockerAccessibilityService interrupted")
    }
}
