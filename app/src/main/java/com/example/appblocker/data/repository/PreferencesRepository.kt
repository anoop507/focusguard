package com.example.appblocker.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.appblocker.data.model.BlockSchedule
import com.example.appblocker.util.TimeScheduleValidator
import com.example.appblocker.util.ActiveConfigManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "blocker_preferences")

class PreferencesRepository(private val context: Context) {

    private val applicationScope = CoroutineScope(Dispatchers.IO)

    companion object {
        private val KEY_BLOCKED_PACKAGES = stringSetPreferencesKey("blocked_packages")
        private val KEY_START_HOUR = intPreferencesKey("start_hour")
        private val KEY_START_MINUTE = intPreferencesKey("start_minute")
        private val KEY_END_HOUR = intPreferencesKey("end_hour")
        private val KEY_END_MINUTE = intPreferencesKey("end_minute")
        private val KEY_ENABLED = booleanPreferencesKey("schedule_enabled")
        private val KEY_ACTIVE_DAYS = stringSetPreferencesKey("active_days")
        private val KEY_STRICT_MODE = booleanPreferencesKey("strict_mode")
        private val KEY_CUSTOM_QUOTES = stringSetPreferencesKey("custom_quotes")
        private val KEY_UNINSTALL_PROTECTION = booleanPreferencesKey("uninstall_protection")

        // Default apps to suggest blocking
        val DEFAULT_BLOCKED_PACKAGES = setOf(
            "com.instagram.android",
            "com.google.android.youtube",
            "com.facebook.katana",
            "com.twitter.android",
            "com.reddit.frontpage",
            "com.zhiliaoapp.musically" // TikTok
        )

        // Inspirational and mindfulness quotes on focus, distraction, and intentional living
        val DEFAULT_QUOTES = listOf(
            "“You have power over your mind - not outside events. Realize this, and you will find strength.” — Marcus Aurelius",
            "“The cost of a thing is the amount of what I call life which is required to be exchanged for it.” — Henry David Thoreau",
            "“Deep work is the ability to focus without distraction on a cognitively demanding task.” — Cal Newport",
            "“It is not that we have a short time to live, but that we waste a lot of it.” — Seneca",
            "“You do not rise to the level of your goals. You fall to the level of your systems.” — James Clear",
            "“Wherever you are, be there totally.” — Eckhart Tolle",
            "“The ability to resist distraction is the single greatest competitive advantage of our time.”",
            "“What you do today is important because you are exchanging a day of your life for it.”",
            "“Notice the urge to scroll. Breathe in, breathe out. Let the impulse pass like a wave.”",
            "“Your future is created by what you do today, not tomorrow.”"
        )

        @Volatile
        private var INSTANCE: PreferencesRepository? = null

        fun getInstance(context: Context): PreferencesRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: PreferencesRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    // Flow for UI observation
    val blockedPackagesFlow: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[KEY_BLOCKED_PACKAGES] ?: DEFAULT_BLOCKED_PACKAGES
    }

    val scheduleFlow: Flow<BlockSchedule> = context.dataStore.data.map { prefs ->
        val daysStrings = prefs[KEY_ACTIVE_DAYS] ?: (1..7).map { it.toString() }.toSet()
        val days = daysStrings.mapNotNull { it.toIntOrNull() }.toSet()

        BlockSchedule(
            startHour = prefs[KEY_START_HOUR] ?: 21,
            startMinute = prefs[KEY_START_MINUTE] ?: 0,
            endHour = prefs[KEY_END_HOUR] ?: 12,
            endMinute = prefs[KEY_END_MINUTE] ?: 0,
            isEnabled = prefs[KEY_ENABLED] ?: true,
            activeDays = if (days.isEmpty()) (1..7).toSet() else days,
            strictMode = prefs[KEY_STRICT_MODE] ?: true // Always true by default
        )
    }

    val customQuotesFlow: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[KEY_CUSTOM_QUOTES] ?: emptySet()
    }

    val allQuotesFlow: Flow<List<String>> = context.dataStore.data.map { prefs ->
        val custom = prefs[KEY_CUSTOM_QUOTES] ?: emptySet()
        (custom.toList() + DEFAULT_QUOTES).distinct()
    }

    val uninstallProtectionFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_UNINSTALL_PROTECTION] ?: true
    }

    // Hot state flow for low-latency queries from AccessibilityService
    val cachedSchedule: StateFlow<BlockSchedule> = scheduleFlow.stateIn(
        scope = applicationScope,
        started = SharingStarted.Eagerly,
        initialValue = BlockSchedule(strictMode = true)
    )

    val cachedBlockedPackages: StateFlow<Set<String>> = blockedPackagesFlow.stateIn(
        scope = applicationScope,
        started = SharingStarted.Eagerly,
        initialValue = DEFAULT_BLOCKED_PACKAGES
    )

    val cachedQuotes: StateFlow<List<String>> = allQuotesFlow.stateIn(
        scope = applicationScope,
        started = SharingStarted.Eagerly,
        initialValue = DEFAULT_QUOTES
    )

    val cachedUninstallProtection: StateFlow<Boolean> = uninstallProtectionFlow.stateIn(
        scope = applicationScope,
        started = SharingStarted.Eagerly,
        initialValue = true
    )

    init {
        applicationScope.launch {
            combine(
                blockedPackagesFlow,
                scheduleFlow,
                uninstallProtectionFlow,
                allQuotesFlow
            ) { blocked, sched, protect, quotes ->
                ActiveConfigManager.writeConfig(context, blocked, sched, protect, quotes)
            }.collect()
        }
    }

    suspend fun setBlockedPackages(packages: Set<String>) {
        val currentSchedule = cachedSchedule.value
        val isLocked = currentSchedule.strictMode && TimeScheduleValidator.isScheduleActive(currentSchedule)
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_BLOCKED_PACKAGES] ?: DEFAULT_BLOCKED_PACKAGES
            // In strict mode, you can only ADD apps, never remove existing blocked apps
            val finalPackages = if (isLocked) (current + packages) else packages
            prefs[KEY_BLOCKED_PACKAGES] = finalPackages
        }
    }

    suspend fun togglePackage(packageName: String, shouldBlock: Boolean): Boolean {
        val currentSchedule = cachedSchedule.value
        if (!shouldBlock && currentSchedule.strictMode && TimeScheduleValidator.isScheduleActive(currentSchedule)) {
            return false // Blocked by strict mode
        }
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_BLOCKED_PACKAGES] ?: DEFAULT_BLOCKED_PACKAGES
            val updated = if (shouldBlock) {
                current + packageName
            } else {
                current - packageName
            }
            prefs[KEY_BLOCKED_PACKAGES] = updated
        }
        return true
    }

    suspend fun updateSchedule(schedule: BlockSchedule): Boolean {
        val currentSchedule = cachedSchedule.value
        // If actively running, disallow modifying schedule (prevents loophole of setting earlier end time)
        if (currentSchedule.strictMode && TimeScheduleValidator.isScheduleActive(currentSchedule)) {
            return false
        }
        context.dataStore.edit { prefs ->
            prefs[KEY_START_HOUR] = schedule.startHour
            prefs[KEY_START_MINUTE] = schedule.startMinute
            prefs[KEY_END_HOUR] = schedule.endHour
            prefs[KEY_END_MINUTE] = schedule.endMinute
            prefs[KEY_ENABLED] = schedule.isEnabled
            prefs[KEY_ACTIVE_DAYS] = schedule.activeDays.map { it.toString() }.toSet()
            prefs[KEY_STRICT_MODE] = schedule.strictMode
        }
        return true
    }

    suspend fun setScheduleEnabled(enabled: Boolean): Boolean {
        val currentSchedule = cachedSchedule.value
        // Non-bypassable strict enforcement during active window
        if (!enabled && currentSchedule.strictMode && TimeScheduleValidator.isScheduleActive(currentSchedule)) {
            return false
        }
        context.dataStore.edit { prefs ->
            prefs[KEY_ENABLED] = enabled
        }
        return true
    }

    suspend fun setUninstallProtection(enabled: Boolean): Boolean {
        val currentSchedule = cachedSchedule.value
        // Non-bypassable strict enforcement during active window
        if (!enabled && currentSchedule.strictMode && TimeScheduleValidator.isScheduleActive(currentSchedule)) {
            return false
        }
        context.dataStore.edit { prefs ->
            prefs[KEY_UNINSTALL_PROTECTION] = enabled
        }
        return true
    }

    suspend fun addCustomQuote(quote: String) {
        val trimmed = quote.trim()
        if (trimmed.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_CUSTOM_QUOTES] ?: emptySet()
            prefs[KEY_CUSTOM_QUOTES] = current + trimmed
        }
    }

    suspend fun removeCustomQuote(quote: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_CUSTOM_QUOTES] ?: emptySet()
            prefs[KEY_CUSTOM_QUOTES] = current - quote
        }
    }
}
