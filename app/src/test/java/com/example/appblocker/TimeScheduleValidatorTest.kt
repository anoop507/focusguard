package com.example.appblocker

import com.example.appblocker.data.model.BlockSchedule
import com.example.appblocker.util.TimeScheduleValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class TimeScheduleValidatorTest {

    @Test
    fun testOvernightSchedule_9PM_to_12PM_next_day() {
        // Schedule: 21:00 to 12:00, enabled for all days (1..7)
        val schedule = BlockSchedule(
            startHour = 21,
            startMinute = 0,
            endHour = 12,
            endMinute = 0,
            isEnabled = true
        )

        // Monday 20:59:59 (Before start) -> false
        val beforeStart = LocalDateTime.of(2026, 11, 9, 20, 59, 59)
        assertFalse("20:59 should not be blocked", TimeScheduleValidator.isScheduleActive(schedule, beforeStart))

        // Monday 21:00:00 (Start exact) -> true
        val startExact = LocalDateTime.of(2026, 11, 9, 21, 0, 0)
        assertTrue("21:00 should be blocked", TimeScheduleValidator.isScheduleActive(schedule, startExact))

        // Monday 23:30:00 (Evening) -> true
        val lateNight = LocalDateTime.of(2026, 11, 9, 23, 30, 0)
        assertTrue("23:30 should be blocked", TimeScheduleValidator.isScheduleActive(schedule, lateNight))

        // Tuesday 00:00:01 (Just after midnight) -> true
        val pastMidnight = LocalDateTime.of(2026, 11, 10, 0, 0, 1)
        assertTrue("00:00:01 should be blocked", TimeScheduleValidator.isScheduleActive(schedule, pastMidnight))

        // Tuesday 08:00:00 (Morning) -> true
        val morning = LocalDateTime.of(2026, 11, 10, 8, 0, 0)
        assertTrue("08:00 should be blocked", TimeScheduleValidator.isScheduleActive(schedule, morning))

        // Tuesday 11:59:59 (Just before 12:00 PM unlock) -> true
        val rightBeforeEnd = LocalDateTime.of(2026, 11, 10, 11, 59, 59)
        assertTrue("11:59:59 should be blocked", TimeScheduleValidator.isScheduleActive(schedule, rightBeforeEnd))

        // Tuesday 12:00:00 (End exact - unlocked) -> false
        val endExact = LocalDateTime.of(2026, 11, 10, 12, 0, 0)
        assertFalse("12:00 should not be blocked", TimeScheduleValidator.isScheduleActive(schedule, endExact))

        // Tuesday 15:00:00 (Afternoon unblocked window) -> false
        val afternoon = LocalDateTime.of(2026, 11, 10, 15, 0, 0)
        assertFalse("15:00 should not be blocked", TimeScheduleValidator.isScheduleActive(schedule, afternoon))
    }

    @Test
    fun testScheduleDisabled() {
        val schedule = BlockSchedule(
            startHour = 21,
            startMinute = 0,
            endHour = 12,
            endMinute = 0,
            isEnabled = false
        )
        val evening = LocalDateTime.of(2026, 11, 9, 22, 0, 0)
        assertFalse("Disabled schedule should never be active", TimeScheduleValidator.isScheduleActive(schedule, evening))
    }

    @Test
    fun testDayOfWeekRollover() {
        // Active ONLY on Monday evening (Day 1)
        val schedule = BlockSchedule(
            startHour = 21,
            startMinute = 0,
            endHour = 12,
            endMinute = 0,
            isEnabled = true,
            activeDays = setOf(1) // Monday only
        )

        // Monday 22:00 (Day 1) -> active
        val mondayNight = LocalDateTime.of(2026, 11, 9, 22, 0, 0) // Nov 9 2026 is Monday
        assertTrue("Monday night should be active", TimeScheduleValidator.isScheduleActive(schedule, mondayNight))

        // Tuesday 08:00 (Day 2) -> should STILL be active because session started on Monday!
        val tuesdayMorning = LocalDateTime.of(2026, 11, 10, 8, 0, 0)
        assertTrue("Tuesday morning continuation from Monday should be active", TimeScheduleValidator.isScheduleActive(schedule, tuesdayMorning))

        // Tuesday 22:00 (Day 2) -> Tuesday is not in activeDays, so Tuesday night session is NOT active
        val tuesdayNight = LocalDateTime.of(2026, 11, 10, 22, 0, 0)
        assertFalse("Tuesday night should not be active", TimeScheduleValidator.isScheduleActive(schedule, tuesdayNight))

        // Wednesday 08:00 (Day 3) -> Tuesday night did not start, so Wednesday morning is NOT active
        val wednesdayMorning = LocalDateTime.of(2026, 11, 11, 8, 0, 0)
        assertFalse("Wednesday morning should not be active", TimeScheduleValidator.isScheduleActive(schedule, wednesdayMorning))
    }

    @Test
    fun testTimeRemainingCalculation() {
        val schedule = BlockSchedule(
            startHour = 21,
            startMinute = 0,
            endHour = 12,
            endMinute = 0,
            isEnabled = true
        )

        // At 10:00 AM on Tuesday, ends at 12:00 PM -> 2 hours remaining (120 min)
        val morning = LocalDateTime.of(2026, 11, 10, 10, 0, 0)
        val remaining = TimeScheduleValidator.getTimeRemaining(schedule, morning)
        assertNotNull(remaining)
        assertEquals(120L, remaining!!.toMinutes())
        assertEquals("2h", TimeScheduleValidator.formatRemainingTime(remaining))

        // When inactive (e.g. 15:00) -> null
        val afternoon = LocalDateTime.of(2026, 11, 10, 15, 0, 0)
        assertNull(TimeScheduleValidator.getTimeRemaining(schedule, afternoon))
    }

    @Test
    fun testFormatTime12Hour() {
        assertEquals("9:00 PM", TimeScheduleValidator.formatTime12Hour(21, 0))
        assertEquals("12:00 PM", TimeScheduleValidator.formatTime12Hour(12, 0))
        assertEquals("12:00 AM", TimeScheduleValidator.formatTime12Hour(0, 0))
        assertEquals("9:30 AM", TimeScheduleValidator.formatTime12Hour(9, 30))
    }

    @Test
    fun testOvernightSchedule_9PM_to_3PM_next_day() {
        // Schedule: 21:00 to 15:00 next day
        val schedule = BlockSchedule(
            startHour = 21,
            startMinute = 0,
            endHour = 15,
            endMinute = 0,
            isEnabled = true
        )

        // Monday 2:02 PM (14:02) -> MUST be active (morning/afternoon portion before 3:00 PM)
        val afternoonActive = LocalDateTime.of(2026, 11, 9, 14, 2, 30)
        assertTrue("Monday 2:02 PM must be active for 9 PM -> 3 PM block",
            TimeScheduleValidator.isScheduleActive(schedule, afternoonActive))

        // Monday 2:59 PM (14:59) -> MUST be active
        val rightBeforeEnd = LocalDateTime.of(2026, 11, 9, 14, 59, 0)
        assertTrue("Monday 2:59 PM must be active",
            TimeScheduleValidator.isScheduleActive(schedule, rightBeforeEnd))

        // Monday 3:00 PM (15:00) -> Unlocked
        val endExact = LocalDateTime.of(2026, 11, 9, 15, 0, 0)
        assertFalse("Monday 3:00 PM exact must be unlocked",
            TimeScheduleValidator.isScheduleActive(schedule, endExact))

        // Monday 3:15 PM (15:15) -> Unlocked
        val afterEnd = LocalDateTime.of(2026, 11, 9, 15, 15, 0)
        assertFalse("Monday 3:15 PM must be unlocked",
            TimeScheduleValidator.isScheduleActive(schedule, afterEnd))
    }

    @Test
    fun testActiveWindowKeyAcrossMidnight() {
        val schedule = BlockSchedule(
            startHour = 21,
            startMinute = 0,
            endHour = 12,
            endMinute = 0,
            isEnabled = true
        )

        val night = LocalDateTime.of(2026, 12, 19, 22, 30, 0)
        val nextMorning = LocalDateTime.of(2026, 12, 20, 9, 0, 0)
        val afternoonOutside = LocalDateTime.of(2026, 12, 20, 14, 0, 0)
        val nextNight = LocalDateTime.of(2026, 12, 20, 21, 5, 0)

        val keyNight = TimeScheduleValidator.getActiveWindowKey(schedule, night)
        val keyMorning = TimeScheduleValidator.getActiveWindowKey(schedule, nextMorning)
        val keyOutside = TimeScheduleValidator.getActiveWindowKey(schedule, afternoonOutside)
        val keyNextNight = TimeScheduleValidator.getActiveWindowKey(schedule, nextNight)

        assertNotNull(keyNight)
        assertEquals("Overnight session should keep the same window key across midnight", keyNight, keyMorning)
        assertNull("Outside block schedule should return null window key", keyOutside)
        assertNotNull(keyNextNight)
        assertTrue("Next night should start a new window key", keyNight != keyNextNight)
    }
}
