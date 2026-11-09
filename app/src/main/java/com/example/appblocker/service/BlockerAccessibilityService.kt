package com.example.appblocker.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import com.example.appblocker.data.repository.PreferencesRepository
import com.example.appblocker.ui.BlockOverlayActivity
import com.example.appblocker.util.TimeScheduleValidator

class BlockerAccessibilityService : AccessibilityService() {

    private lateinit var preferencesRepository: PreferencesRepository
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastBlockedTime: Long = 0L
    private var lastBlockedPackage: String? = null

    companion object {
        private const val TAG = "BlockerService"
        private const val DEBOUNCE_INTERVAL_MS = 250L

        // Common system packages and fallbacks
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
            "com.motorola.launcher3",
            "com.nothing.launcher",
            "com.teslacoilsw.launcher",
            "android"
        )

        fun isServiceEnabled(context: Context): Boolean {
            try {
                val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
                val enabledServices = am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK) ?: emptyList()
                for (service in enabledServices) {
                    val serviceInfo = service.resolveInfo?.serviceInfo ?: continue
                    if (serviceInfo.packageName == context.packageName &&
                        serviceInfo.name == BlockerAccessibilityService::class.java.name) {
                        return true
                    }
                }
            } catch (e: Exception) {
                // Fallback below
            }

            val expectedServiceName = "${context.packageName}/${BlockerAccessibilityService::class.java.canonicalName}"
            val expectedShortName = "${context.packageName}/.${BlockerAccessibilityService::class.java.simpleName}"
            val enabledServicesSetting = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false

            val colonSplitter = TextUtils.SimpleStringSplitter(':')
            colonSplitter.setString(enabledServicesSetting)

            while (colonSplitter.hasNext()) {
                val componentName = colonSplitter.next()
                if (componentName.equals(expectedServiceName, ignoreCase = true) ||
                    componentName.equals(expectedShortName, ignoreCase = true) ||
                    componentName.contains(BlockerAccessibilityService::class.java.simpleName, ignoreCase = true)) {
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
            info.notificationTimeout = 0 // Instant delivery
            info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            serviceInfo = info
            Log.d(TAG, "BlockerAccessibilityService connected successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Error configuring serviceInfo", e)
        }
    }

    private fun isLauncher(targetPackage: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
            }
            val resolveInfo = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            resolveInfo?.activityInfo?.packageName == targetPackage
        } catch (e: Exception) {
            false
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
            if (targetPackage == packageName || SYSTEM_WHITELIST.contains(targetPackage) || isLauncher(targetPackage)) {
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

            // 1. IMMEDIATELY kick the user out of the blocked app to Home Screen (unbreakable, zero-latency)
            performGlobalAction(GLOBAL_ACTION_HOME)

            // 2. Show instant feedback toast
            mainHandler.post {
                try {
                    Toast.makeText(
                        applicationContext,
                        "🔒 FocusGuard: App locked during focus window",
                        Toast.LENGTH_SHORT
                    ).show()
                } catch (e: Exception) {
                    // Ignore toast exception
                }
            }

            // 3. Launch full screen mindfulness overlay over the home screen
            mainHandler.postDelayed({
                try {
                    val overlayIntent = Intent(applicationContext, BlockOverlayActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra(BlockOverlayActivity.EXTRA_PACKAGE_NAME, targetPackage)
                    }
                    startActivity(overlayIntent)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to launch BlockOverlayActivity", e)
                }
            }, 120L)

        } catch (e: Exception) {
            Log.e(TAG, "Error in onAccessibilityEvent", e)
        }
    }

    override fun onInterrupt() {
        Log.d(TAG, "BlockerAccessibilityService interrupted")
    }
}
