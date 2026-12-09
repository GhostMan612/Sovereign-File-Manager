package com.sovereign.filemanager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrialClockTest {

    private val dayMs = 86_400_000L
    private val firstRun = 1_700_000_000_000L

    @Test
    fun freshTrialHasTenDays() {
        assertEquals(10L, TrialClock.daysRemaining(firstRun, firstRun))
        assertTrue(TrialClock.isTrialActive(firstRun, firstRun))
    }

    @Test
    fun oneDayElapsedLeavesNine() {
        assertEquals(9L, TrialClock.daysRemaining(firstRun, firstRun + dayMs))
    }

    @Test
    fun nineDaysElapsedLeavesOne() {
        assertEquals(1L, TrialClock.daysRemaining(firstRun, firstRun + 9 * dayMs))
        assertTrue(TrialClock.isTrialActive(firstRun, firstRun + 9 * dayMs))
    }

    @Test
    fun tenDaysElapsedExpires() {
        assertEquals(0L, TrialClock.daysRemaining(firstRun, firstRun + 10 * dayMs))
        assertFalse(TrialClock.isTrialActive(firstRun, firstRun + 10 * dayMs))
    }

    @Test
    fun longAfterExpiryStaysAtZero() {
        assertEquals(0L, TrialClock.daysRemaining(firstRun, firstRun + 20 * dayMs))
        assertFalse(TrialClock.isTrialActive(firstRun, firstRun + 20 * dayMs))
    }

    @Test
    fun futureFirstRunClampsToTen() {
        // Device clock moved backwards: never report more than a fresh trial.
        assertEquals(10L, TrialClock.daysRemaining(firstRun + 5 * dayMs, firstRun))
    }
}
