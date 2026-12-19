package com.example.appblocker.util

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.appblocker.data.model.BlockSchedule
import com.example.appblocker.data.repository.PreferencesRepository
import com.example.appblocker.ui.theme.AppThemeStyle
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object ActiveConfigManager {

    const val ACTION_CONFIG_CHANGED = "com.example.appblocker.ACTION_CONFIG_CHANGED"
    private const val CONFIG_FILE_NAME = "active_config.json"
    private const val TAG = "ActiveConfigManager"

    data class Config(
        val blockedPackages: Set<String>,
        val schedule: BlockSchedule,
        val uninstallProtection: Boolean,
        val quotes: List<String> = PreferencesRepository.DEFAULT_QUOTES,
        val themeStyle: AppThemeStyle = AppThemeStyle.MONOCHROME,
        val semiStrictApps: Map<String, Int> = emptyMap()
    )

    fun writeConfig(
        context: Context,
        blockedPackages: Set<String>,
        schedule: BlockSchedule,
        uninstallProtection: Boolean,
        quotes: List<String> = PreferencesRepository.DEFAULT_QUOTES,
        themeStyle: AppThemeStyle = AppThemeStyle.MONOCHROME,
        semiStrictApps: Map<String, Int> = emptyMap()
    ) {
        try {
            val semiStrictJson = JSONObject().apply {
                for ((pkg, mins) in semiStrictApps) {
                    put(pkg, mins.coerceIn(SemiStrictPassManager.MIN_DURATION_MINUTES, SemiStrictPassManager.MAX_DURATION_MINUTES))
                }
            }
            val json = JSONObject().apply {
                put("blockedPackages", JSONArray(blockedPackages))
                put("startHour", schedule.startHour)
                put("startMinute", schedule.startMinute)
                put("endHour", schedule.endHour)
                put("endMinute", schedule.endMinute)
                put("isEnabled", schedule.isEnabled)
                put("activeDays", JSONArray(schedule.activeDays))
                put("strictMode", schedule.strictMode)
                put("uninstallProtection", uninstallProtection)
                put("quotes", JSONArray(quotes))
                put("themeStyle", themeStyle.name)
                put("semiStrictApps", semiStrictJson)
            }

            val file = File(context.filesDir, CONFIG_FILE_NAME)
            val tempFile = File(context.filesDir, "$CONFIG_FILE_NAME.tmp")
            tempFile.writeText(json.toString())
            if (!tempFile.renameTo(file)) {
                // Fallback direct write if rename fails
                file.writeText(json.toString())
            }

            val intent = Intent(ACTION_CONFIG_CHANGED).apply {
                setPackage(context.packageName)
            }
            context.sendBroadcast(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error writing active config", e)
        }
    }

    fun readConfig(context: Context): Config {
        return try {
            val file = File(context.filesDir, CONFIG_FILE_NAME)
            if (!file.exists()) {
                return Config(
                    blockedPackages = PreferencesRepository.DEFAULT_BLOCKED_PACKAGES,
                    schedule = BlockSchedule(strictMode = true),
                    uninstallProtection = true,
                    quotes = PreferencesRepository.DEFAULT_QUOTES
                )
            }

            val json = JSONObject(file.readText())
            val blockedArray = json.optJSONArray("blockedPackages")
            val blocked = mutableSetOf<String>()
            if (blockedArray != null) {
                for (i in 0 until blockedArray.length()) {
                    blocked.add(blockedArray.getString(i))
                }
            } else {
                blocked.addAll(PreferencesRepository.DEFAULT_BLOCKED_PACKAGES)
            }

            val activeDaysArray = json.optJSONArray("activeDays")
            val activeDays = mutableSetOf<Int>()
            if (activeDaysArray != null) {
                for (i in 0 until activeDaysArray.length()) {
                    activeDays.add(activeDaysArray.getInt(i))
                }
            } else {
                activeDays.addAll(1..7)
            }

            val schedule = BlockSchedule(
                startHour = json.optInt("startHour", 21).coerceIn(0, 23),
                startMinute = json.optInt("startMinute", 0).coerceIn(0, 59),
                endHour = json.optInt("endHour", 12).coerceIn(0, 23),
                endMinute = json.optInt("endMinute", 0).coerceIn(0, 59),
                isEnabled = json.optBoolean("isEnabled", true),
                activeDays = if (activeDays.isEmpty()) (1..7).toSet() else activeDays,
                strictMode = json.optBoolean("strictMode", true)
            )

            val uninstallProtection = json.optBoolean("uninstallProtection", true)

            val quotesArray = json.optJSONArray("quotes")
            val quotes = mutableListOf<String>()
            if (quotesArray != null) {
                for (i in 0 until quotesArray.length()) {
                    quotes.add(quotesArray.getString(i))
                }
            }
            val finalQuotes = if (quotes.isEmpty()) PreferencesRepository.DEFAULT_QUOTES else quotes

            val themeStyle = try {
                AppThemeStyle.valueOf(json.optString("themeStyle", AppThemeStyle.MONOCHROME.name))
            } catch (_: Exception) {
                AppThemeStyle.MONOCHROME
            }

            val semiStrictObj = json.optJSONObject("semiStrictApps")
            val semiStrictApps = mutableMapOf<String, Int>()
            if (semiStrictObj != null) {
                val keys = semiStrictObj.keys()
                while (keys.hasNext()) {
                    val pkg = keys.next()
                    val mins = semiStrictObj.optInt(pkg, 5).coerceIn(
                        SemiStrictPassManager.MIN_DURATION_MINUTES,
                        SemiStrictPassManager.MAX_DURATION_MINUTES
                    )
                    semiStrictApps[pkg] = mins
                }
            }

            Config(blocked, schedule, uninstallProtection, finalQuotes, themeStyle, semiStrictApps)
        } catch (e: Exception) {
            Log.e(TAG, "Error reading active config", e)
            Config(
                blockedPackages = PreferencesRepository.DEFAULT_BLOCKED_PACKAGES,
                schedule = BlockSchedule(strictMode = true),
                uninstallProtection = true,
                quotes = PreferencesRepository.DEFAULT_QUOTES
            )
        }
    }
}
