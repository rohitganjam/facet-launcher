package com.facetlauncher.app.data

import android.app.usage.UsageEvents
import com.facetlauncher.app.ui.home.clock.stepsText
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityTrackingTest {

    @Test
    fun `steps count from the first reading of the day`() {
        // Given a first reading of 1000 and a later one of 1250
        val day = StepsDay(day = 10, baseline = 1000, carry = 0, last = 1000).advance(today = 10, total = 1250)

        // Then 250 steps have been taken
        assertEquals(250, day.steps)
    }

    @Test
    fun `a new day starts again from its first reading`() {
        // Given yesterday's steps and a reading on the next day
        val next = StepsDay(day = 10, baseline = 1000, carry = 0, last = 9000).advance(today = 11, total = 9100)

        // Then today starts at zero
        assertEquals(0, next.steps)
        assertEquals(11, next.day)
    }

    @Test
    fun `a restart of the phone keeps the steps taken before it`() {
        // Given 400 steps today, then a counter that has restarted from a low total
        val day = StepsDay(day = 10, baseline = 1000, carry = 0, last = 1400).advance(today = 10, total = 30)

        // Then the 400 are carried and the new total adds to them
        assertEquals(400, day.steps)
        assertEquals(450, day.advance(today = 10, total = 80).steps)
    }

    @Test
    fun `steps read as plain numbers then thousands`() {
        assertEquals("842", stepsText(842, Locale.US))
        assertEquals("6.2k", stepsText(6204, Locale.US))
        assertEquals("12k", stepsText(12480, Locale.US))
    }

    private fun on(time: Long) = UsageEvent(UsageEvents.Event.SCREEN_INTERACTIVE, time)
    private fun off(time: Long) = UsageEvent(UsageEvents.Event.SCREEN_NON_INTERACTIVE, time)
    private fun unlock(time: Long) = UsageEvent(UsageEvents.Event.KEYGUARD_HIDDEN, time)
    private val minute = 60_000L

    @Test
    fun `screen time adds up the intervals the screen was on and counts unlocks`() {
        // Given two on-off intervals of 10 and 5 minutes and two unlocks
        val events = listOf(on(0), unlock(1), off(10 * minute), on(20 * minute), unlock(20 * minute), off(25 * minute))

        // When summarised
        val summary = summarizeUsage(events, start = 0, now = 30 * minute)

        // Then 15 minutes and 2 unlocks
        assertEquals(UsageSummary(screenOnMinutes = 15, unlocks = 2), summary)
    }

    @Test
    fun `a screen still on counts up to now`() {
        assertEquals(8, summarizeUsage(listOf(on(2 * minute)), start = 0, now = 10 * minute).screenOnMinutes)
    }

    @Test
    fun `a screen that was already on at midnight counts from the start of the day`() {
        // Given the first screen event is an off, 7 minutes in
        assertEquals(7, summarizeUsage(listOf(off(7 * minute)), start = 0, now = 30 * minute).screenOnMinutes)
    }

    @Test
    fun `no events is no screen time`() {
        assertEquals(UsageSummary(0, 0), summarizeUsage(emptyList(), start = 0, now = 30 * minute))
    }

    private val hour = 60 * minute

    @Test
    fun `usage detail splits unlocks and screen time by hour and finds the first and last unlock`() {
        // Given a screen on from 00:50 to 01:20 (crossing an hour) and unlocks at 00:50 and 05:10
        val events = listOf(on(50 * minute), unlock(50 * minute), off(80 * minute), unlock(5 * hour + 10 * minute))

        // When summarised in detail
        val detail = summarizeUsageDetail(events, start = 0, now = 6 * hour)

        // Then unlocks land in their hours and the 30 minutes split 10 and 20
        assertEquals(1, detail.unlocksByHour[0])
        assertEquals(1, detail.unlocksByHour[5])
        assertEquals(10, detail.screenMinutesByHour[0])
        assertEquals(20, detail.screenMinutesByHour[1])
        assertEquals(50 * minute, detail.firstUnlock)
        assertEquals(5 * hour + 10 * minute, detail.lastUnlock)
        assertEquals(summarizeUsage(events, 0, 6 * hour), detail.summary)
    }

    @Test
    fun `usage detail with no events is empty for all 24 hours`() {
        val detail = summarizeUsageDetail(emptyList(), start = 0, now = hour)

        assertEquals(List(24) { 0 }, detail.unlocksByHour)
        assertEquals(List(24) { 0 }, detail.screenMinutesByHour)
        assertEquals(null, detail.firstUnlock)
    }
}
