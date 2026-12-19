package com.example.appblocker.util

import android.content.Context
import android.os.SystemClock
import android.util.Log
import org.json.JSONObject
import java.io.File

/**
 * Manages Semi-Strict Mode temporary passes:
 * - Each semi-strict app can be unlocked for 1..10 minutes (hard max 10 min)
 * - Maximum 2 passes per active block schedule window
 * - Persisted per schedule windowKey so service restarts cannot reset pass counts
 */
object SemiStrictPassManager {

    const val MAX_PASSES_PER_WINDOW = 2
    const val MIN_DURATION_MINUTES = 1
    const val MAX_DURATION_MINUTES = 10

    private const val STATE_FILE_NAME = "semi_strict_passes.json"
    private const val TAG = "SemiStrictPassManager"

    private data class PassEntry(
        val passesUsed: Int,
        val passExpiresAtElapsedMs: Long,
        val passExpiresAtWallMs: Long
    )

    private var cachedWindowKey: String? = null
    private val entries = mutableMapOf<String, PassEntry>()
    private var loadedFromDisk = false

    @Synchronized
    private fun ensureLoaded(context: Context, windowKey: String) {
        if (!loadedFromDisk) {
            loadFromDisk(context)
            loadedFromDisk = true
        }
        if (cachedWindowKey != windowKey) {
            cachedWindowKey = windowKey
            entries.clear()
            saveToDisk(context)
        }
    }

    @Synchronized
    fun getPassesRemaining(context: Context, windowKey: String, packageName: String): Int {
        ensureLoaded(context, windowKey)
        val used = entries[packageName]?.passesUsed ?: 0
        return (MAX_PASSES_PER_WINDOW - used).coerceIn(0, MAX_PASSES_PER_WINDOW)
    }

    @Synchronized
    fun isPassActive(context: Context, windowKey: String, packageName: String): Boolean {
        ensureLoaded(context, windowKey)
        val entry = entries[packageName] ?: return false
        val elapsedNow = SystemClock.elapsedRealtime()
        val wallNow = System.currentTimeMillis()
        // If we have a valid monotonic anchor from this process, enforce it strictly
        return if (entry.passExpiresAtElapsedMs > 0L) {
            elapsedNow < entry.passExpiresAtElapsedMs
        } else {
            // Fallback after process restart: enforce wall-clock cap
            wallNow < entry.passExpiresAtWallMs
        }
    }

    @Synchronized
    fun activatePass(
        context: Context,
        windowKey: String,
        packageName: String,
        durationMinutes: Int
    ): Boolean {
        ensureLoaded(context, windowKey)
        val current = entries[packageName]
        val used = current?.passesUsed ?: 0
        if (used >= MAX_PASSES_PER_WINDOW) {
            return false
        }
        val clampedMinutes = durationMinutes.coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES)
        val durationMs = clampedMinutes * 60_000L
        val elapsedExpiry = SystemClock.elapsedRealtime() + durationMs
        val wallExpiry = System.currentTimeMillis() + durationMs

        entries[packageName] = PassEntry(
            passesUsed = used + 1,
            passExpiresAtElapsedMs = elapsedExpiry,
            passExpiresAtWallMs = wallExpiry
        )
        saveToDisk(context)
        Log.d(TAG, "Activated ${clampedMinutes}m pass for $packageName (${used + 1}/$MAX_PASSES_PER_WINDOW used)")
        return true
    }

    private fun loadFromDisk(context: Context) {
        try {
            val file = File(context.filesDir, STATE_FILE_NAME)
            if (!file.exists()) return
            val root = JSONObject(file.readText())
            cachedWindowKey = root.optString("windowKey", "").takeIf { it.isNotEmpty() }
            val appsObj = root.optJSONObject("apps") ?: return
            entries.clear()
            val keys = appsObj.keys()
            while (keys.hasNext()) {
                val pkg = keys.next()
                val obj = appsObj.optJSONObject(pkg) ?: continue
                entries[pkg] = PassEntry(
                    passesUsed = obj.optInt("passesUsed", 0).coerceIn(0, MAX_PASSES_PER_WINDOW),
                    passExpiresAtElapsedMs = 0L, // Reset monotonic anchor on fresh process start
                    passExpiresAtWallMs = obj.optLong("passExpiresAtWallMs", 0L)
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading semi-strict pass state", e)
        }
    }

    private fun saveToDisk(context: Context) {
        try {
            val appsObj = JSONObject()
            for ((pkg, entry) in entries) {
                appsObj.put(
                    pkg,
                    JSONObject().apply {
                        put("passesUsed", entry.passesUsed)
                        put("passExpiresAtWallMs", entry.passExpiresAtWallMs)
                    }
                )
            }
            val root = JSONObject().apply {
                put("windowKey", cachedWindowKey ?: "")
                put("apps", appsObj)
            }
            val file = File(context.filesDir, STATE_FILE_NAME)
            val tempFile = File(context.filesDir, "$STATE_FILE_NAME.tmp")
            tempFile.writeText(root.toString())
            if (!tempFile.renameTo(file)) {
                file.writeText(root.toString())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error saving semi-strict pass state", e)
        }
    }
}
