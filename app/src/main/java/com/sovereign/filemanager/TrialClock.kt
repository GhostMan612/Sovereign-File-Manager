package com.sovereign.filemanager

/**
 * Pure-JVM 10-day Pro trial clock (decision D1, Glenn 6 Dec 2026).
 *
 * Free edition: the first run starts a 10-day trial of Pro; after it
 * expires the app keeps working as Free. The first-run epoch is stored by
 * MainActivity (SharedPreferences); this object only does the arithmetic
 * so it stays unit-testable on a plain JDK.
 *
 * What this does NOT do: Play Billing / license verification. That is a
 * later WO — nothing here pretends a purchase was verified, and the trial
 * gates nothing by itself (see the PRO-GATE STUB in FileBrowserViewModel).
 */
object TrialClock {
    /** Trial length in whole days (D1: 10-day trial of Pro). */
    const val TRIAL_DAYS = 10L

    private const val MILLIS_PER_DAY = 86_400_000L

    /**
     * Whole days of trial remaining, given the first-run epoch and "now".
     * Clamped to [0, TRIAL_DAYS]: a first-run epoch in the future (device
     * clock moved backwards) reads as a fresh trial, never more than 10.
     */
    fun daysRemaining(firstRunEpochMs: Long, nowEpochMs: Long): Long {
        val elapsedDays = (nowEpochMs - firstRunEpochMs) / MILLIS_PER_DAY
        return (TRIAL_DAYS - elapsedDays).coerceIn(0L, TRIAL_DAYS)
    }

    /** True while at least one trial day remains. */
    fun isTrialActive(firstRunEpochMs: Long, nowEpochMs: Long): Boolean =
        daysRemaining(firstRunEpochMs, nowEpochMs) > 0L
}
