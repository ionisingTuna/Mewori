package com.mewori.app.core.util

import com.mewori.app.domain.model.CycleLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CycleCalculatorTest {

    @Test
    fun fertileWindow_matchesCurrentStatusExactlyFor28DayCycle() {
        val lastStart = LocalDate.of(2026, 1, 1)
        val lastStartEpoch = lastStart.toEpochDay()
        val cycleLen = 28
        val duration = 5

        val predictedFertile = CycleCalculator.predictedFertileEpochDaysInRange(
            lastStartEpochDay = lastStartEpoch,
            cycleLengthDays = cycleLen,
            rangeStartEpochDay = lastStartEpoch,
            rangeEndEpochDay = lastStartEpoch + cycleLen - 1,
            periodDurationDays = duration,
        )

        val statusFertile = (0 until cycleLen)
            .map { lastStart.plusDays(it.toLong()) }
            .filter { day ->
                CycleCalculator.currentStatus(lastStartEpoch, cycleLen, duration, day)?.phase == CyclePhase.FERTILE
            }
            .map { it.toEpochDay() }
            .toSet()

        assertEquals(statusFertile, predictedFertile)
        assertEquals(6, predictedFertile.size)
    }

    @Test
    fun fertileWindow_respectsPeriodDurationForShortCycle() {
        val lastStart = LocalDate.of(2026, 3, 1)
        val lastStartEpoch = lastStart.toEpochDay()
        val cycleLen = 21
        val duration = 7

        val predictedFertile = CycleCalculator.predictedFertileEpochDaysInRange(
            lastStartEpochDay = lastStartEpoch,
            cycleLengthDays = cycleLen,
            rangeStartEpochDay = lastStartEpoch,
            rangeEndEpochDay = lastStartEpoch + cycleLen - 1,
            periodDurationDays = duration,
        )

        val statusFertile = (0 until cycleLen)
            .map { lastStart.plusDays(it.toLong()) }
            .filter { day ->
                CycleCalculator.currentStatus(lastStartEpoch, cycleLen, duration, day)?.phase == CyclePhase.FERTILE
            }
            .map { it.toEpochDay() }
            .toSet()

        assertEquals(statusFertile, predictedFertile)
    }

    @Test
    fun predictions_workBeyond120CyclesWithoutReturningPastWindows() {
        val lastStart = LocalDate.of(2010, 1, 1)
        val fromDate = LocalDate.of(2026, 6, 1)

        val windows = CycleCalculator.upcomingPredictedWindows(
            lastStartEpochDay = lastStart.toEpochDay(),
            cycleLengthDays = 28,
            periodDurationDays = 5,
            fromDate = fromDate,
            count = 3,
        )

        assertEquals(3, windows.size)
        assertTrue(windows.first().endEpochDay >= fromDate.toEpochDay())

        val rangeStart = fromDate.toEpochDay()
        val rangeEnd = fromDate.plusDays(40).toEpochDay()
        val periods = CycleCalculator.predictedPeriodEpochDaysInRange(
            lastStartEpochDay = lastStart.toEpochDay(),
            cycleLengthDays = 28,
            periodDurationDays = 5,
            rangeStartEpochDay = rangeStart,
            rangeEndEpochDay = rangeEnd,
        )
        val fertiles = CycleCalculator.predictedFertileEpochDaysInRange(
            lastStartEpochDay = lastStart.toEpochDay(),
            cycleLengthDays = 28,
            rangeStartEpochDay = rangeStart,
            rangeEndEpochDay = rangeEnd,
            periodDurationDays = 5,
        )
        assertTrue(periods.isNotEmpty())
        assertTrue(fertiles.isNotEmpty())
    }

    @Test
    fun currentStatus_dailyRolloverDecrementsCountdownAndTransitionsToExpectedAndLate() {
        val lastStart = LocalDate.of(2026, 11, 1)
        val lastStartEpoch = lastStart.toEpochDay()
        val cycleLen = 28
        val duration = 5

        val day27 = CycleCalculator.currentStatus(lastStartEpoch, cycleLen, duration, lastStart.plusDays(26))!!
        assertEquals(27, day27.cycleDay)
        assertEquals(2L, day27.daysUntilNextPeriod)
        assertEquals(0L, day27.lateDays)

        val day28 = CycleCalculator.currentStatus(lastStartEpoch, cycleLen, duration, lastStart.plusDays(27))!!
        assertEquals(28, day28.cycleDay)
        assertEquals(1L, day28.daysUntilNextPeriod)
        assertEquals(0L, day28.lateDays)

        val expectedDay = CycleCalculator.currentStatus(lastStartEpoch, cycleLen, duration, lastStart.plusDays(28))!!
        assertEquals(29, expectedDay.cycleDay)
        assertEquals(0L, expectedDay.daysUntilNextPeriod)
        assertEquals(0L, expectedDay.lateDays)

        val lateDay1 = CycleCalculator.currentStatus(lastStartEpoch, cycleLen, duration, lastStart.plusDays(29))!!
        assertEquals(30, lateDay1.cycleDay)
        assertEquals(0L, lateDay1.daysUntilNextPeriod)
        assertEquals(1L, lateDay1.lateDays)
        assertEquals(CyclePhase.LATE, lateDay1.phase)
    }

    @Test
    fun multiEntryCycleHistory_computesLoggedDaysIntervalsAndAverage() {
        val log1 = CycleLog(id = 1L, startEpochDay = LocalDate.of(2026, 8, 1).toEpochDay(), durationDays = 5)
        val log2 = CycleLog(id = 2L, startEpochDay = LocalDate.of(2026, 8, 29).toEpochDay(), durationDays = 4) // +28d
        val log3 = CycleLog(id = 3L, startEpochDay = LocalDate.of(2026, 9, 28).toEpochDay(), durationDays = 5) // +30d
        val gapLog = CycleLog(id = 4L, startEpochDay = LocalDate.of(2026, 5, 1).toEpochDay(), durationDays = 5) // >60d gap before log1

        assertNull(CycleCalculator.computeAverageCycleLengthDays(listOf(log1)))
        assertEquals(29, CycleCalculator.computeAverageCycleLengthDays(listOf(gapLog, log1, log2, log3)))

        val intervals = CycleCalculator.computeCycleIntervalsByLogId(listOf(gapLog, log1, log2, log3))
        assertNull(intervals[log1.id])
        assertEquals(28, intervals[log2.id])
        assertEquals(30, intervals[log3.id])

        val loggedDays = CycleCalculator.loggedPeriodEpochDays(
            logs = listOf(log1, log2),
            fallbackLastStartEpochDay = null,
            fallbackDurationDays = 5,
        )
        assertEquals(9, loggedDays.size)
        assertTrue(LocalDate.of(2026, 8, 1).toEpochDay() in loggedDays)
        assertTrue(LocalDate.of(2026, 9, 1).toEpochDay() in loggedDays)

        val fallbackDays = CycleCalculator.loggedPeriodEpochDays(
            logs = emptyList(),
            fallbackLastStartEpochDay = LocalDate.of(2026, 10, 1).toEpochDay(),
            fallbackDurationDays = 4,
        )
        assertEquals(4, fallbackDays.size)
        assertEquals(log3.startEpochDay, CycleCalculator.effectiveLastStartEpochDay(listOf(log1, log3, log2), null))
        assertEquals(4, CycleCalculator.effectivePeriodDurationDays(listOf(log1, log2), 5))
    }

    @Test
    fun longCycle46To60Days_isNotClampedTo45AcrossAverageStatusAndPredictions() {
        val start1 = LocalDate.of(2026, 1, 1)
        val start2 = start1.plusDays(54)
        val logs = listOf(
            CycleLog(id = 1L, startEpochDay = start1.toEpochDay(), durationDays = 5),
            CycleLog(id = 2L, startEpochDay = start2.toEpochDay(), durationDays = 5),
        )

        val avg = CycleCalculator.computeAverageCycleLengthDays(logs)
        assertEquals(54, avg)
        assertEquals(CycleCalculator.MIN_CYCLE_LENGTH_DAYS, CycleCalculator.clampCycleLengthDays(15))
        assertEquals(54, CycleCalculator.clampCycleLengthDays(54))
        assertEquals(CycleCalculator.MAX_CYCLE_LENGTH_DAYS, CycleCalculator.clampCycleLengthDays(75))

        // On day 50 of a 54-day cycle, should NOT be LATE (old 45-day clamp falsely marked it LATE)
        val statusDay50 = CycleCalculator.currentStatus(
            lastStartEpochDay = start2.toEpochDay(),
            cycleLengthDays = 54,
            periodDurationDays = 5,
            today = start2.plusDays(49),
        )!!
        assertEquals(54, statusDay50.cycleLengthDays)
        assertEquals(50, statusDay50.cycleDay)
        assertEquals(5L, statusDay50.daysUntilNextPeriod)
        assertEquals(0L, statusDay50.lateDays)
        assertEquals(CyclePhase.LUTEAL, statusDay50.phase)

        val nextWindows = CycleCalculator.upcomingPredictedWindows(
            lastStartEpochDay = start2.toEpochDay(),
            cycleLengthDays = 54,
            periodDurationDays = 5,
            fromDate = start2.plusDays(10),
            count = 1,
        )
        assertEquals(start2.plusDays(54).toEpochDay(), nextWindows.single().startEpochDay)
    }
}
