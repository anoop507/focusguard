package com.example.appblocker.service

import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.appblocker.R
import com.example.appblocker.data.model.BlockSchedule
import com.example.appblocker.data.repository.PreferencesRepository
import com.example.appblocker.ui.MainActivity
import com.example.appblocker.ui.SystemOverlayManager
import com.example.appblocker.util.ActiveConfigManager
import com.example.appblocker.util.SemiStrictPassManager
import com.example.appblocker.util.TamperProtectionEngine
import com.example.appblocker.util.TimeScheduleValidator

/**
 * Lightweight Foreground Service running in `:interceptor` that monitors foreground app
 * launches via UsageStatsManager. Uses zero Accessibility permissions so payment apps
 * like Google Pay, PhonePe, Paytm, and banking apps are completely unaffected.
 */
class BlockerMonitorService : Service() {

    private var activeConfig: ActiveConfigManager.Config = ActiveConfigManager.Config(
        blockedPackages = PreferencesRepository.DEFAULT_BLOCKED_PACKAGES,
        schedule = BlockSchedule(strictMode = true),
        uninstallProtection = true,
        quotes = PreferencesRepository.DEFAULT_QUOTES
    )

    private lateinit var usageStatsManager: UsageStatsManager
    private lateinit var powerManager: PowerManager
    private lateinit var keyguardManager: KeyguardManager
    private lateinit var systemOverlayManager: SystemOverlayManager

    private lateinit var workerThread: HandlerThread
    private lateinit var workerHandler: Handler
    private val mainHandler = Handler(Looper.getMainLooper())

    private var lastEventQueryTime: Long = 0L
    private val resumedActivities = mutableMapOf<String, Triple<String, String, Long>>()
    private var currentForegroundPackage: String? = null
    private var currentForegroundClass: String? = null
    private var lastBlockActionTime: Long = 0L
    private var lastBlockedPackage: String? = null
    private var isPollingActive = false
    private var monotonicLockUntilElapsedMs: Long = 0L

    companion object {
        private const val TAG = "BlockerMonitorService"
        private const val CHANNEL_ID = "focusguard_monitor_channel"
        private const val NOTIFICATION_ID = 1001
        private const val POLL_INTERVAL_MS = 350L
        private const val BLOCK_COOLDOWN_MS = 650L

        // Payment and critical system packages that must never be interfered with
        private val ESSENTIAL_SAFE_PACKAGES = setOf(
            "com.google.android.apps.nbu.paisa.user", // Google Pay
            "com.google.android.apps.nbu.paisa.merchant",
            "com.phonepe.app",
            "net.one97.paytm",
            "in.org.npci.upiapp",
            "com.android.systemui",
            "com.android.dialer",
            "com.google.android.dialer"
        )

        fun hasUsageStatsPermission(context: Context): Boolean {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            }
            return mode == AppOpsManager.MODE_ALLOWED
        }

        fun startIfPermitted(context: Context) {
            if (!hasUsageStatsPermission(context)) return
            try {
                val intent = Intent(context, BlockerMonitorService::class.java)
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start BlockerMonitorService", e)
            }
        }
    }

    private val configReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ActiveConfigManager.ACTION_CONFIG_CHANGED) {
                loadConfig()
            }
        }
    }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> scheduleNextPoll(0L)
                Intent.ACTION_SCREEN_OFF -> scheduleNextPoll(2000L)
                Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                    Log.w(TAG, "System time/timezone changed; enforcing monotonic session anchor")
                    scheduleNextPoll(0L)
                }
            }
        }
    }

    private val pollRunnable = Runnable {
        if (!isPollingActive) return@Runnable
        val isAwakeAndUnlocked = powerManager.isInteractive && !keyguardManager.isKeyguardLocked
        if (isAwakeAndUnlocked) {
            try {
                checkForegroundApp()
            } catch (e: Exception) {
                Log.e(TAG, "Error checking foreground app", e)
            }
            scheduleNextPoll(POLL_INTERVAL_MS)
        } else {
            // Keep lightweight watchdog alive so missed screen broadcasts can never halt monitoring
            scheduleNextPoll(2000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        systemOverlayManager = SystemOverlayManager(this)

        workerThread = HandlerThread("FocusGuardMonitorThread").apply { start() }
        workerHandler = Handler(workerThread.looper)
        lastEventQueryTime = System.currentTimeMillis() - 5000L

        loadConfig()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())

        ContextCompat.registerReceiver(
            this,
            configReceiver,
            IntentFilter(ActiveConfigManager.ACTION_CONFIG_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        val systemFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(
            this,
            systemReceiver,
            systemFilter,
            ContextCompat.RECEIVER_EXPORTED
        )

        scheduleNextPoll(0L)
        Log.d(TAG, "BlockerMonitorService created in process ${Process.myPid()}")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        loadConfig()
        if (!isPollingActive) {
            scheduleNextPoll(0L)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        stopPolling()
        systemOverlayManager.hide()
        try {
            unregisterReceiver(configReceiver)
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(systemReceiver)
        } catch (_: Exception) {
        }
        workerThread.quitSafely()
        Log.d(TAG, "BlockerMonitorService destroyed")
    }

    private fun loadConfig() {
        try {
            activeConfig = ActiveConfigManager.readConfig(this)
        } catch (e: Exception) {
            Log.e(TAG, "Error loading active config", e)
        }
    }

    private fun scheduleNextPoll(delayMs: Long) {
        isPollingActive = true
        workerHandler.removeCallbacks(pollRunnable)
        workerHandler.postDelayed(pollRunnable, delayMs)
    }

    private fun stopPolling() {
        isPollingActive = false
        workerHandler.removeCallbacks(pollRunnable)
    }

    private fun checkForegroundApp() {
        if (!hasUsageStatsPermission(this)) return
        if (!powerManager.isInteractive || keyguardManager.isKeyguardLocked) return

        val now = System.currentTimeMillis()
        val queryStart = minOf(lastEventQueryTime, now - 2000L).coerceAtLeast(now - 60_000L)
        val events = usageStatsManager.queryEvents(queryStart, now)
        val event = UsageEvents.Event()

        var latestEventTimestamp = lastEventQueryTime
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.timeStamp < lastEventQueryTime) continue
            if (event.timeStamp > latestEventTimestamp) {
                latestEventTimestamp = event.timeStamp
            }

            val pkg = event.packageName ?: continue
            val cls = event.className ?: ""

            @Suppress("DEPRECATION")
            val isResumed = event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            @Suppress("DEPRECATION")
            val isPausedOrStopped = event.eventType == UsageEvents.Event.ACTIVITY_PAUSED ||
                event.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND ||
                event.eventType == UsageEvents.Event.ACTIVITY_STOPPED

            val activityKey = "$pkg/$cls"
            if (isResumed) {
                resumedActivities[activityKey] = Triple(pkg, cls, event.timeStamp)
                currentForegroundPackage = pkg
                currentForegroundClass = cls
            } else if (isPausedOrStopped) {
                val existing = resumedActivities[activityKey]
                if (existing != null && existing.third <= event.timeStamp) {
                    resumedActivities.remove(activityKey)
                }
                if (currentForegroundPackage == pkg && currentForegroundClass == cls) {
                    val topRemaining = resumedActivities.values.maxByOrNull { it.third }
                    currentForegroundPackage = topRemaining?.first
                    currentForegroundClass = topRemaining?.second
                }
            }
        }
        if (latestEventTimestamp > lastEventQueryTime) {
            lastEventQueryTime = latestEventTimestamp + 1L
        }

        // Cold-start fallback: if service started while an app was already open, resolve recent app
        if (currentForegroundPackage == null) {
            val stats = usageStatsManager.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY,
                now - 3600_000L,
                now
            )
            currentForegroundPackage = stats?.maxByOrNull { it.lastTimeUsed }?.packageName
        }

        val targetPackage = currentForegroundPackage ?: return
        val targetClass = currentForegroundClass ?: ""

        if (targetPackage == packageName || ESSENTIAL_SAFE_PACKAGES.contains(targetPackage)) {
            systemOverlayManager.hide()
            return
        }

        val isWallClockActive = TimeScheduleValidator.isScheduleActive(activeConfig.schedule)
        val elapsedNow = SystemClock.elapsedRealtime()
        if (!activeConfig.schedule.isEnabled) {
            monotonicLockUntilElapsedMs = 0L
        } else if (isWallClockActive && activeConfig.schedule.strictMode) {
            val remainingMs = TimeScheduleValidator.getTimeRemaining(activeConfig.schedule)?.toMillis() ?: 0L
            if (monotonicLockUntilElapsedMs == 0L && remainingMs > 0L) {
                monotonicLockUntilElapsedMs = elapsedNow + remainingMs
            }
        } else if (elapsedNow >= monotonicLockUntilElapsedMs) {
            monotonicLockUntilElapsedMs = 0L
        }

        val isMonotonicLockActive = activeConfig.schedule.strictMode &&
            activeConfig.schedule.isEnabled &&
            elapsedNow < monotonicLockUntilElapsedMs
        val isScheduleActive = isWallClockActive || isMonotonicLockActive

        if (!isScheduleActive) {
            systemOverlayManager.hide()
            return
        }

        // 1. Selected blocked apps (supports full strict or per-app semi-strict passes)
        if (activeConfig.blockedPackages.contains(targetPackage)) {
            val semiMinutes = activeConfig.semiStrictApps[targetPackage]
            val windowKey = TimeScheduleValidator.getActiveWindowKey(activeConfig.schedule)
                ?: "monotonic_$monotonicLockUntilElapsedMs"

            if (semiMinutes != null && SemiStrictPassManager.isPassActive(this, windowKey, targetPackage)) {
                systemOverlayManager.hide()
                return
            }

            if (!systemOverlayManager.isShowing || targetPackage != lastBlockedPackage) {
                lastBlockedPackage = targetPackage
                lastBlockActionTime = now
                if (semiMinutes != null) {
                    val remaining = SemiStrictPassManager.getPassesRemaining(this, windowKey, targetPackage)
                    enforceSemiStrictOverlay(targetPackage, semiMinutes, remaining, windowKey)
                } else {
                    enforceBlockOverlay(targetPackage)
                }
            }
            return
        }

        // 2. Anti-tamper guard (Device Admin deactivation, Uninstaller, Date/Time, Permission revocation)
        if (activeConfig.uninstallProtection) {
            val isDeactivatingAdmin = targetClass.contains("DeviceAdminAdd", ignoreCase = true) ||
                targetClass.contains("DeviceAdminSettings", ignoreCase = true)
            val isUninstalling = TamperProtectionEngine.isInstallerPackage(targetPackage) &&
                targetClass.contains("Uninstall", ignoreCase = true)
            val isTimeTampering = targetClass.contains("DateTimeSettings", ignoreCase = true) ||
                targetClass.contains("ZonePicker", ignoreCase = true)
            val hasOverlayPermission = Settings.canDrawOverlays(this)
            val isPermissionTamper = hasOverlayPermission && (
                targetClass.contains("UsageAccessSettings", ignoreCase = true) ||
                    targetClass.contains("OverlaySettings", ignoreCase = true)
                )

            if (isDeactivatingAdmin || isUninstalling || isTimeTampering || isPermissionTamper) {
                if ((now - lastBlockActionTime) >= 450L || targetPackage != lastBlockedPackage) {
                    lastBlockedPackage = targetPackage
                    lastBlockActionTime = now
                    val reasonMsg = when {
                        isTimeTampering -> "🔒 FocusGuard: Date & time settings are locked during an active focus session."
                        isDeactivatingAdmin -> "🔒 FocusGuard: Device Admin cannot be disabled during an active focus session."
                        isPermissionTamper -> "🔒 FocusGuard: FocusGuard permissions are locked during an active focus session."
                        else -> "🔒 FocusGuard: Uninstallation is locked during an active focus session."
                    }
                    // Eject directly to Home (Android 12+ hides overlays over Device Admin / Uninstaller)
                    ejectHomeWithToast(reasonMsg)
                    enforceBlockOverlay(targetPackage)
                }
                return
            }
        }

        systemOverlayManager.hide()
    }

    private fun enforceBlockOverlay(targetPackage: String) {
        if (Settings.canDrawOverlays(this)) {
            systemOverlayManager.show(
                targetPackage,
                activeConfig.schedule,
                activeConfig.quotes,
                activeConfig.themeStyle
            )
        }
    }

    private fun enforceSemiStrictOverlay(
        targetPackage: String,
        semiMinutes: Int,
        passesRemaining: Int,
        windowKey: String
    ) {
        if (Settings.canDrawOverlays(this)) {
            systemOverlayManager.show(
                packageName = targetPackage,
                schedule = activeConfig.schedule,
                quotes = activeConfig.quotes,
                themeStyle = activeConfig.themeStyle,
                semiStrictMinutes = semiMinutes,
                passesRemaining = passesRemaining,
                onUsePass = if (passesRemaining > 0) {
                    {
                        if (SemiStrictPassManager.activatePass(this, windowKey, targetPackage, semiMinutes)) {
                            systemOverlayManager.hide()
                        }
                    }
                } else null
            )
        }
    }

    private fun ejectHomeWithToast(message: String) {
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(homeIntent)
            mainHandler.post {
                try {
                    Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
                } catch (_: Exception) {
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error ejecting from tamper screen", e)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "FocusGuard Protection",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps your focus schedule active without interfering with payment apps"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("FocusGuard Active")
            .setContentText("Protecting your focus schedule")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
