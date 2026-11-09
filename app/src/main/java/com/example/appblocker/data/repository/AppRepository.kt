package com.example.appblocker.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.example.appblocker.data.model.BlockedApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AppRepository(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    /**
     * Retrieves all launchable user apps, matching against the currently blocked packages set.
     */
    suspend fun getInstalledApps(blockedPackages: Set<String>): List<BlockedApp> = withContext(Dispatchers.IO) {
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfoList = packageManager.queryIntentActivities(intent, 0)
        val ourPackage = context.packageName

        resolveInfoList
            .asSequence()
            .map { it.activityInfo }
            .filter { it.packageName != ourPackage }
            .distinctBy { it.packageName }
            .map { info ->
                val appName = try {
                    info.loadLabel(packageManager).toString()
                } catch (e: Exception) {
                    info.packageName
                }
                val icon = try {
                    info.loadIcon(packageManager)
                } catch (e: Exception) {
                    null
                }
                BlockedApp(
                    packageName = info.packageName,
                    appName = appName,
                    isBlocked = blockedPackages.contains(info.packageName),
                    icon = icon
                )
            }
            .sortedWith(
                compareByDescending<BlockedApp> { it.isBlocked }
                    .thenBy { it.appName.lowercase() }
            )
            .toList()
    }

    /**
     * Retrieves the friendly display name for a given package.
     */
    fun getAppName(packageName: String): String {
        return try {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            packageName
        }
    }
}
