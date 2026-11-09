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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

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

        // Default apps to suggest blocking
        val DEFAULT_BLOCKED_PACKAGES = setOf(
            "com.instagram.android",
            "com.google.android.youtube",
            "com.facebook.katana",
            "com.twitter.android",
            "com.reddit.frontpage",
            "com.zhiliaoapp.musically" // TikTok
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
            strictMode = prefs[KEY_STRICT_MODE] ?: false
        )
    }

    // Hot state flow for low-latency queries from AccessibilityService
    val cachedSchedule: StateFlow<BlockSchedule> = scheduleFlow.stateIn(
        scope = applicationScope,
        started = SharingStarted.Eagerly,
        initialValue = BlockSchedule()
    )

    val cachedBlockedPackages: StateFlow<Set<String>> = blockedPackagesFlow.stateIn(
        scope = applicationScope,
        started = SharingStarted.Eagerly,
        initialValue = DEFAULT_BLOCKED_PACKAGES
    )

    suspend fun setBlockedPackages(packages: Set<String>) {
        context.dataStore.edit { prefs ->
            prefs[KEY_BLOCKED_PACKAGES] = packages
        }
    }

    suspend fun togglePackage(packageName: String, shouldBlock: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_BLOCKED_PACKAGES] ?: DEFAULT_BLOCKED_PACKAGES
            val updated = if (shouldBlock) {
                current + packageName
            } else {
                current - packageName
            }
            prefs[KEY_BLOCKED_PACKAGES] = updated
        }
    }

    suspend fun updateSchedule(schedule: BlockSchedule) {
        context.dataStore.edit { prefs ->
            prefs[KEY_START_HOUR] = schedule.startHour
            prefs[KEY_START_MINUTE] = schedule.startMinute
            prefs[KEY_END_HOUR] = schedule.endHour
            prefs[KEY_END_MINUTE] = schedule.endMinute
            prefs[KEY_ENABLED] = schedule.isEnabled
            prefs[KEY_ACTIVE_DAYS] = schedule.activeDays.map { it.toString() }.toSet()
            prefs[KEY_STRICT_MODE] = schedule.strictMode
        }
    }

    suspend fun setScheduleEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ENABLED] = enabled
        }
    }
}
