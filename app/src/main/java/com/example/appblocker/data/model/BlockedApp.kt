package com.example.appblocker.data.model

import android.graphics.drawable.Drawable

data class BlockedApp(
    val packageName: String,
    val appName: String,
    val isBlocked: Boolean = true,
    val icon: Drawable? = null
)
