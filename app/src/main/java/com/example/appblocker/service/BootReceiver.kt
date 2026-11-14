package com.example.appblocker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.appblocker.data.repository.PreferencesRepository

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            Log.d("BootReceiver", "Device rebooted or package replaced. Initializing FocusGuard preferences and monitor.")
            // Warm up PreferencesRepository instance
            PreferencesRepository.getInstance(context.applicationContext)
            BlockerMonitorService.startIfPermitted(context.applicationContext)
        }
    }
}
