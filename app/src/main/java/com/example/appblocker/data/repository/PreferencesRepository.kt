package com.example.appblocker.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.appblocker.data.model.BlockSchedule
import com.example.appblocker.ui.theme.AppThemeStyle
import com.example.appblocker.util.TimeScheduleValidator
import com.example.appblocker.util.ActiveConfigManager
import com.example.appblocker.util.SemiStrictPassManager
import org.json.JSONObject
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
        private val KEY_THEME_STYLE = stringPreferencesKey("theme_style")
        private val KEY_SEMI_STRICT_CONFIGS = stringPreferencesKey("semi_strict_configs")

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

    private fun parseSchedule(prefs: Preferences): BlockSchedule {
        val daysStrings = prefs[KEY_ACTIVE_DAYS] ?: (1..7).map { it.toString() }.toSet()
        val days = daysStrings.mapNotNull { it.toIntOrNull() }.toSet()

        return BlockSchedule(
            startHour = (prefs[KEY_START_HOUR] ?: 21).coerceIn(0, 23),
            startMinute = (prefs[KEY_START_MINUTE] ?: 0).coerceIn(0, 59),
            endHour = (prefs[KEY_END_HOUR] ?: 12).coerceIn(0, 23),
            endMinute = (prefs[KEY_END_MINUTE] ?: 0).coerceIn(0, 59),
            isEnabled = prefs[KEY_ENABLED] ?: true,
            activeDays = if (days.isEmpty()) (1..7).toSet() else days,
            strictMode = prefs[KEY_STRICT_MODE] ?: true
        )
    }

    // Flow for UI observation
    val blockedPackagesFlow: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[KEY_BLOCKED_PACKAGES] ?: DEFAULT_BLOCKED_PACKAGES
    }

    val scheduleFlow: Flow<BlockSchedule> = context.dataStore.data.map { prefs ->
        parseSchedule(prefs)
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

    val themeStyleFlow: Flow<AppThemeStyle> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_THEME_STYLE] ?: AppThemeStyle.MONOCHROME.name
        try {
            AppThemeStyle.valueOf(raw)
        } catch (_: Exception) {
            AppThemeStyle.MONOCHROME
        }
    }

    private fun parseSemiStrictMap(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val json = JSONObject(raw)
            val result = mutableMapOf<String, Int>()
            val keys = json.keys()
            while (keys.hasNext()) {
                val pkg = keys.next()
                result[pkg] = json.optInt(pkg, 5).coerceIn(
                    SemiStrictPassManager.MIN_DURATION_MINUTES,
                    SemiStrictPassManager.MAX_DURATION_MINUTES
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    val semiStrictConfigsFlow: Flow<Map<String, Int>> = context.dataStore.data.map { prefs ->
        parseSemiStrictMap(prefs[KEY_SEMI_STRICT_CONFIGS])
    }

    suspend fun setThemeStyle(style: AppThemeStyle) {
        context.dataStore.edit { prefs ->
            prefs[KEY_THEME_STYLE] = style.name
        }
    }

    suspend fun setAppSemiStrict(
        packageName: String,
        enabled: Boolean,
        durationMinutes: Int = 5
    ): Boolean {
        var allowed = true
        val clampedMinutes = durationMinutes.coerceIn(
            SemiStrictPassManager.MIN_DURATION_MINUTES,
            SemiStrictPassManager.MAX_DURATION_MINUTES
        )
        context.dataStore.edit { prefs ->
            val currentSchedule = parseSchedule(prefs)
            val currentMap = parseSemiStrictMap(prefs[KEY_SEMI_STRICT_CONFIGS]).toMutableMap()
            val locked = isStrictLocked(currentSchedule)

            if (locked) {
                val existingMins = currentMap[packageName]
                // During active strict mode: cannot downgrade a full-strict app to semi-strict,
                // and cannot increase semi-strict duration. Tightening (decreasing mins or switching to full strict) is allowed.
                if (enabled && (existingMins == null || clampedMinutes > existingMins)) {
                    allowed = false
                    return@edit
                }
            }

            if (enabled) {
                currentMap[packageName] = clampedMinutes
            } else {
                currentMap.remove(packageName)
            }

            val json = JSONObject()
            for ((pkg, mins) in currentMap) {
                json.put(pkg, mins)
            }
            prefs[KEY_SEMI_STRICT_CONFIGS] = json.toString()
        }
        return allowed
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
            val coreFlow = combine(
                blockedPackagesFlow,
                scheduleFlow,
                uninstallProtectionFlow
            ) { blocked, sched, protect ->
                Triple(blocked, sched, protect)
            }
            val uiAndSemiFlow = combine(
                allQuotesFlow,
                themeStyleFlow,
                semiStrictConfigsFlow
            ) { quotes, theme, semiStrict ->
                Triple(quotes, theme, semiStrict)
            }
            combine(coreFlow, uiAndSemiFlow) { (blocked, sched, protect), (quotes, theme, semiStrict) ->
                ActiveConfigManager.writeConfig(
                    context = context,
                    blockedPackages = blocked,
                    schedule = sched,
                    uninstallProtection = protect,
                    quotes = quotes,
                    themeStyle = theme,
                    semiStrictApps = semiStrict
                )
            }.collect()
        }
    }

    private fun isStrictLocked(schedule: BlockSchedule): Boolean {
        return schedule.strictMode && TimeScheduleValidator.isScheduleActive(schedule)
    }

    suspend fun setBlockedPackages(packages: Set<String>) {
        context.dataStore.edit { prefs ->
            val currentSchedule = parseSchedule(prefs)
            val current = prefs[KEY_BLOCKED_PACKAGES] ?: DEFAULT_BLOCKED_PACKAGES
            // In strict mode, you can only ADD apps, never remove existing blocked apps
            val finalPackages = if (isStrictLocked(currentSchedule)) (current + packages) else packages
            prefs[KEY_BLOCKED_PACKAGES] = finalPackages
        }
    }

    suspend fun togglePackage(packageName: String, shouldBlock: Boolean): Boolean {
        var allowed = true
        context.dataStore.edit { prefs ->
            val currentSchedule = parseSchedule(prefs)
            if (!shouldBlock && isStrictLocked(currentSchedule)) {
                allowed = false
                return@edit
            }
            val current = prefs[KEY_BLOCKED_PACKAGES] ?: DEFAULT_BLOCKED_PACKAGES
            prefs[KEY_BLOCKED_PACKAGES] = if (shouldBlock) current + packageName else current - packageName
        }
        return allowed
    }

    suspend fun updateSchedule(schedule: BlockSchedule): Boolean {
        var allowed = true
        context.dataStore.edit { prefs ->
            val currentSchedule = parseSchedule(prefs)
            if (isStrictLocked(currentSchedule)) {
                allowed = false
                return@edit
            }
            prefs[KEY_START_HOUR] = schedule.startHour.coerceIn(0, 23)
            prefs[KEY_START_MINUTE] = schedule.startMinute.coerceIn(0, 59)
            prefs[KEY_END_HOUR] = schedule.endHour.coerceIn(0, 23)
            prefs[KEY_END_MINUTE] = schedule.endMinute.coerceIn(0, 59)
            prefs[KEY_ENABLED] = schedule.isEnabled
            prefs[KEY_ACTIVE_DAYS] = schedule.activeDays.map { it.toString() }.toSet()
            prefs[KEY_STRICT_MODE] = schedule.strictMode
        }
        return allowed
    }

    suspend fun setScheduleEnabled(enabled: Boolean): Boolean {
        var allowed = true
        context.dataStore.edit { prefs ->
            val currentSchedule = parseSchedule(prefs)
            if (!enabled && isStrictLocked(currentSchedule)) {
                allowed = false
                return@edit
            }
            prefs[KEY_ENABLED] = enabled
        }
        return allowed
    }

    suspend fun setUninstallProtection(enabled: Boolean): Boolean {
        var allowed = true
        context.dataStore.edit { prefs ->
            val currentSchedule = parseSchedule(prefs)
            if (!enabled && isStrictLocked(currentSchedule)) {
                allowed = false
                return@edit
            }
            prefs[KEY_UNINSTALL_PROTECTION] = enabled
        }
        return allowed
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
