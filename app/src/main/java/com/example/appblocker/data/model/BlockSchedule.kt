package com.example.appblocker.data.model

data class BlockSchedule(
    val startHour: Int = 21,    // 9:00 PM
    val startMinute: Int = 0,
    val endHour: Int = 12,      // 12:00 PM next day
    val endMinute: Int = 0,
    val isEnabled: Boolean = true,
    val activeDays: Set<Int> = (1..7).toSet(), // 1 = Monday, 7 = Sunday (java.time.DayOfWeek.value)
    val strictMode: Boolean = false
)
