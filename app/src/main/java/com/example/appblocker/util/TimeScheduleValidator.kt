package com.example.appblocker.util

import com.example.appblocker.data.model.BlockSchedule
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object TimeScheduleValidator {

    /**
     * Determines whether the given [schedule] is actively blocking at [dateTime].
     * Properly handles cross-midnight schedules (e.g. 21:00 to 12:00 the next day).
     */
    fun isScheduleActive(
        schedule: BlockSchedule,
        dateTime: LocalDateTime = LocalDateTime.now()
    ): Boolean {
        if (!schedule.isEnabled) return false

        val currentTime = dateTime.toLocalTime()
        val startTime = LocalTime.of(schedule.startHour, schedule.startMinute)
        val endTime = LocalTime.of(schedule.endHour, schedule.endMinute)

        // Equal start and end means a 24-hour block if enabled
        if (startTime == endTime) {
            val todayDayValue = dateTime.dayOfWeek.value
            return schedule.activeDays.contains(todayDayValue)
        }

        val isOvernight = startTime.isAfter(endTime)

        return if (!isOvernight) {
            // Same day window (e.g. 09:00 to 17:00)
            val isInTimeWindow = !currentTime.isBefore(startTime) && currentTime.isBefore(endTime)
            val todayDayValue = dateTime.dayOfWeek.value
            isInTimeWindow && schedule.activeDays.contains(todayDayValue)
        } else {
            // Cross-midnight window (e.g. 21:00 to 12:00 next day)
            if (!currentTime.isBefore(startTime)) {
                // Currently in the evening portion (>= 21:00)
                // Associated with today's activation
                val todayDayValue = dateTime.dayOfWeek.value
                schedule.activeDays.contains(todayDayValue)
            } else if (currentTime.isBefore(endTime)) {
                // Currently in the morning portion (< 12:00)
                // Belongs to the session that started yesterday evening!
                val yesterdayDayValue = dateTime.minusDays(1).dayOfWeek.value
                schedule.activeDays.contains(yesterdayDayValue)
            } else {
                // Outside the blocked window (e.g. 12:00 PM to 9:00 PM)
                false
            }
        }
    }

    /**
     * Calculates the time remaining until the active block window ends.
     * Returns null if not currently active.
     */
    fun getTimeRemaining(
        schedule: BlockSchedule,
        dateTime: LocalDateTime = LocalDateTime.now()
    ): Duration? {
        if (!isScheduleActive(schedule, dateTime)) return null

        val currentTime = dateTime.toLocalTime()
        val endTime = LocalTime.of(schedule.endHour, schedule.endMinute)

        val targetEndDateTime = if (currentTime.isBefore(endTime)) {
            // Ends today at endTime
            dateTime.withHour(endTime.hour).withMinute(endTime.minute).withSecond(0).withNano(0)
        } else {
            // Cross-midnight ending tomorrow at endTime
            dateTime.plusDays(1).withHour(endTime.hour).withMinute(endTime.minute).withSecond(0).withNano(0)
        }

        val duration = Duration.between(dateTime, targetEndDateTime)
        return if (duration.isNegative) Duration.ZERO else duration
    }

    /**
     * Returns a deterministic identifier for the currently active block schedule window
     * (e.g. "2026-12-19_21:00_12:00"), or null if the schedule is not active.
     * Ensures overnight sessions share a single key across midnight.
     */
    fun getActiveWindowKey(
        schedule: BlockSchedule,
        dateTime: LocalDateTime = LocalDateTime.now()
    ): String? {
        if (!isScheduleActive(schedule, dateTime)) return null
        val startTime = LocalTime.of(schedule.startHour, schedule.startMinute)
        val endTime = LocalTime.of(schedule.endHour, schedule.endMinute)
        val currentTime = dateTime.toLocalTime()

        val windowStartDate = if (startTime.isAfter(endTime) && currentTime.isBefore(endTime)) {
            dateTime.toLocalDate().minusDays(1)
        } else {
            dateTime.toLocalDate()
        }
        return "${windowStartDate}_${schedule.startHour}:${schedule.startMinute}_${schedule.endHour}:${schedule.endMinute}"
    }

    /**
     * Formats time remaining into human readable string (e.g. "3h 45m" or "12m").
     */
    fun formatRemainingTime(duration: Duration): String {
        val totalMinutes = duration.toMinutes()
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes}m"
        }
    }

    /**
     * Formats an hour and minute into a readable 12-hour format with AM/PM (e.g. "9:00 PM").
     */
    fun formatTime12Hour(hour: Int, minute: Int): String {
        val time = LocalTime.of(hour, minute)
        return time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
    }
}
