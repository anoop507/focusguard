package com.example.appblocker.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.appblocker.data.model.BlockSchedule
import com.example.appblocker.data.repository.PreferencesRepository
import com.example.appblocker.ui.BlockOverlayActivity
import com.example.appblocker.util.ActiveConfigManager
import com.example.appblocker.util.TamperProtectionEngine
import com.example.appblocker.util.TimeScheduleValidator

class BlockerAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastBlockedTime: Long = 0L
    private var lastBlockedPackage: String? = null
    private var pendingOverlayRunnable: Runnable? = null

    private var activeConfig: ActiveConfigManager.Config = ActiveConfigManager.Config(
        blockedPackages = PreferencesRepository.DEFAULT_BLOCKED_PACKAGES,
        schedule = BlockSchedule(strictMode = true),
        uninstallProtection = true,
        quotes = PreferencesRepository.DEFAULT_QUOTES
    )

    private val configReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ActiveConfigManager.ACTION_CONFIG_CHANGED) {
                loadConfig()
            }
        }
    }

    private fun loadConfig() {
        try {
            activeConfig = ActiveConfigManager.readConfig(this)
            Log.d(TAG, "Active config reloaded: ${activeConfig.blockedPackages.size} packages, active=${TimeScheduleValidator.isScheduleActive(activeConfig.schedule)}")
        } catch (e: Exception) {
            Log.e(TAG, "Error reloading active config", e)
        }
    }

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
        loadConfig()
        val filter = IntentFilter(ActiveConfigManager.ACTION_CONFIG_CHANGED)
        ContextCompat.registerReceiver(
            this,
            configReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        Log.d(TAG, "BlockerAccessibilityService created in process ${android.os.Process.myPid()}")
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(configReceiver)
        } catch (e: Exception) {
            // Ignore
        }
        Log.d(TAG, "BlockerAccessibilityService destroyed")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        try {
            val info = serviceInfo ?: AccessibilityServiceInfo()
            info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            info.notificationTimeout = 0 // Instant delivery
            info.flags = AccessibilityServiceInfo.DEFAULT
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
            val targetPackage = event.packageName?.toString() ?: return

            val isScheduleActive = TimeScheduleValidator.isScheduleActive(activeConfig.schedule)

            // 1. FAST-PATH: INSTANT ZERO-LATENCY REDIRECTION FOR RESTRICTED APPS
            // Zero Binder IPC overhead, 0ms latency, zero ANR risk!
            if (isScheduleActive) {
                val blockedPackages = activeConfig.blockedPackages
                if (blockedPackages.contains(targetPackage)) {
                    // Always immediately eject to Home Screen on EVERY event
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    handleBlockedAppOverlay(targetPackage)
                    return
                }
            }

            // 2. WHITELIST / SYSTEMUI / FOCUSGUARD ITSELF / HOME SCREEN
            val isCurrentLauncher = isLauncher(targetPackage)
            if (targetPackage == packageName || SYSTEM_WHITELIST.contains(targetPackage) || isCurrentLauncher) {
                lastBlockedPackage = null
                // If it's a launcher, don't return immediately if uninstall action might be happening,
                // but for normal home screen usage return to keep UI smooth.
            }

            // 3. ANTI-UNINSTALL & TAMPER PROTECTION (Settings, Installer, Play Store, Launcher)
            val isProtectionEnabled = activeConfig.uninstallProtection
            val isSettings = TamperProtectionEngine.isSettingsPackage(targetPackage)
            val isInstaller = TamperProtectionEngine.isInstallerPackage(targetPackage)
            val isPlayStore = TamperProtectionEngine.isPlayStorePackage(targetPackage)

            if (isScheduleActive && isProtectionEnabled && (isSettings || isInstaller || isPlayStore || isCurrentLauncher)) {
                val eventViewText = buildEventViewText(event)
                val windowContent = getWindowContent(event)

                val tamperDecision = TamperProtectionEngine.shouldBlockTamper(
                    targetPackage = targetPackage,
                    eventType = event.eventType,
                    eventViewText = eventViewText,
                    windowContent = windowContent,
                    isLauncher = isCurrentLauncher,
                    isScheduleActive = isScheduleActive,
                    isProtectionEnabled = isProtectionEnabled
                )

                if (tamperDecision.isBlocked) {
                    Log.w(TAG, "Blocked tamper attempt: ${tamperDecision.reason}")
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    mainHandler.post {
                        try {
                            Toast.makeText(
                                applicationContext,
                                "🔒 FocusGuard: Settings modifications and uninstallation are locked.",
                                Toast.LENGTH_SHORT
                            ).show()
                        } catch (e: Exception) {
                            // Ignore
                        }
                    }
                    return
                }
            }

        } catch (e: Exception) {
            Log.e(TAG, "Error in onAccessibilityEvent", e)
        }
    }

    private fun handleBlockedAppOverlay(targetPackage: String) {
        val now = System.currentTimeMillis()
        val isRapidHammer = (targetPackage == lastBlockedPackage && (now - lastBlockedTime) < DEBOUNCE_INTERVAL_MS)
        lastBlockedTime = now
        lastBlockedPackage = targetPackage

        // Cancel any previously scheduled overlay launch to prevent collisions
        pendingOverlayRunnable?.let { mainHandler.removeCallbacks(it) }

        if (!isRapidHammer) {
            mainHandler.post {
                try {
                    Toast.makeText(
                        applicationContext,
                        "🔒 FocusGuard: App locked during focus window",
                        Toast.LENGTH_SHORT
                    ).show()
                } catch (e: Exception) {
                    // Ignore
                }
            }
        }

        val overlayRunnable = Runnable {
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
        }
        pendingOverlayRunnable = overlayRunnable
        mainHandler.postDelayed(overlayRunnable, 100L)
    }

    private fun buildEventViewText(event: AccessibilityEvent): String {
        val sb = StringBuilder()
        event.text?.forEach { sb.append(it).append(" ") }
        event.contentDescription?.let { sb.append(it).append(" ") }
        return sb.toString().trim()
    }

    private fun getWindowContent(event: AccessibilityEvent): String {
        val sb = StringBuilder()
        event.text?.forEach { sb.append(it).append(" ") }
        event.contentDescription?.let { sb.append(it).append(" ") }

        var count = 0
        val maxNodes = 40

        fun extract(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 8 || count >= maxNodes) return
            count++
            node.text?.let { sb.append(it).append(" ") }
            node.contentDescription?.let { sb.append(it).append(" ") }
            val childCount = node.childCount
            for (i in 0 until childCount) {
                if (count >= maxNodes) break
                try {
                    val child = node.getChild(i)
                    if (child != null) {
                        extract(child, depth + 1)
                    }
                } catch (e: Exception) {
                    // Ignore
                }
            }
        }

        try {
            val root = rootInActiveWindow ?: event.source
            if (root != null) {
                extract(root, 0)
            }
        } catch (e: Exception) {
            // Ignore
        }

        return sb.toString()
    }

    override fun onInterrupt() {
        Log.d(TAG, "BlockerAccessibilityService interrupted")
    }
}
