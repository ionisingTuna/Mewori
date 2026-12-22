package com.mewori.app.feature.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class MeworiWidgetRouterTest {

    private val zone = ZoneId.of("Europe/Istanbul")

    @Test
    fun nextMidnightTriggerMillis_midDayResolvesToNextDay000005() {
        val now = ZonedDateTime.of(2026, 12, 13, 14, 30, 0, 0, zone)
        val expected = ZonedDateTime.of(2026, 12, 14, 0, 0, 5, 0, zone)
            .toInstant()
            .toEpochMilli()

        assertEquals(expected, MeworiWidgetRouter.nextMidnightTriggerMillis(now))
    }

    @Test
    fun nextMidnightTriggerMillis_235959ResolvesTo6SecondsLater() {
        val now = ZonedDateTime.of(2026, 12, 13, 23, 59, 59, 0, zone)
        val trigger = MeworiWidgetRouter.nextMidnightTriggerMillis(now)

        assertEquals(now.toInstant().toEpochMilli() + 6_000L, trigger)
    }

    @Test
    fun nextMidnightTriggerMillis_exactMidnightResolvesToFollowingDay000005() {
        val now = ZonedDateTime.of(2026, 12, 14, 0, 0, 0, 0, zone)
        val expected = ZonedDateTime.of(2026, 12, 15, 0, 0, 5, 0, zone)
            .toInstant()
            .toEpochMilli()

        assertEquals(expected, MeworiWidgetRouter.nextMidnightTriggerMillis(now))
    }

    @Test
    fun nextMidnightTriggerMillis_yearRolloverResolvesToJan1() {
        val now = ZonedDateTime.of(2026, 12, 31, 21, 15, 0, 0, zone)
        val expected = ZonedDateTime.of(2027, 1, 1, 0, 0, 5, 0, zone)
            .toInstant()
            .toEpochMilli()

        assertEquals(expected, MeworiWidgetRouter.nextMidnightTriggerMillis(now))
    }

    @Test
    fun shouldRedactWidgetContent_mirrorsAppLockState() {
        assertTrue(MeworiWidgetRouter.shouldRedactWidgetContent(appLockEnabled = true))
        assertFalse(MeworiWidgetRouter.shouldRedactWidgetContent(appLockEnabled = false))
    }

    @Test
    fun cycleWidgetErrorSummary_doesNotRouteToSettingsAndHidesProgress() {
        val summary = MeworiCycleWidgetProvider.errorSummary("Error", "Tap to refresh")
        assertEquals("", summary.phaseLabel)
        assertEquals("Error", summary.headline)
        assertEquals("Tap to refresh", summary.subtitle)
        assertEquals(0, summary.progressPercent)
        assertFalse(summary.showProgress)
        assertFalse(summary.openSettingsOnClick)
    }

    @Test
    fun shouldUseExactMidnightRefresh_usesExactOnPreSOrWhenPermitted() {
        assertTrue(MeworiWidgetRouter.shouldUseExactMidnightRefresh(sdkInt = 30, canScheduleExactAlarms = false))
        assertTrue(MeworiWidgetRouter.shouldUseExactMidnightRefresh(sdkInt = 34, canScheduleExactAlarms = true))
        assertFalse(MeworiWidgetRouter.shouldUseExactMidnightRefresh(sdkInt = 34, canScheduleExactAlarms = false))
    }
}
