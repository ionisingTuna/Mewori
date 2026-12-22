package com.mewori.app.core.util

import com.mewori.app.domain.model.CycleLog
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

enum class CyclePhase {
    MENSTRUAL,
    FOLLICULAR,
    FERTILE,
    LUTEAL,
    LATE,
}

data class CycleStatus(
    val cycleDay: Int,
    val cycleLengthDays: Int,
    val phase: CyclePhase,
    val daysUntilNextPeriod: Long,
    val lateDays: Long,
    val estimatedOvulationEpochDay: Long,
    val progressFraction: Float,
)

data class CyclePeriodWindow(
    val startEpochDay: Long,
    val endEpochDay: Long,
    val isPredicted: Boolean,
) {
    fun daysRemainingFrom(today: LocalDate): Long {
        return ChronoUnit.DAYS.between(today, LocalDate.ofEpochDay(startEpochDay))
    }
}

object CycleCalculator {

    const val MIN_CYCLE_LENGTH_DAYS = 21
    const val MAX_CYCLE_LENGTH_DAYS = 60
    val CYCLE_LENGTH_RANGE = MIN_CYCLE_LENGTH_DAYS..MAX_CYCLE_LENGTH_DAYS

    fun clampCycleLengthDays(days: Int): Int = days.coerceIn(MIN_CYCLE_LENGTH_DAYS, MAX_CYCLE_LENGTH_DAYS)

    private fun ovulationOffsetDays(cycleLen: Int, duration: Int): Int {
        return (cycleLen - 14).coerceAtLeast(duration + 2)
    }

    fun currentStatus(
        lastStartEpochDay: Long?,
        cycleLengthDays: Int,
        periodDurationDays: Int,
        today: LocalDate,
    ): CycleStatus? {
        if (lastStartEpochDay == null) return null
        val cycleLen = clampCycleLengthDays(cycleLengthDays)
        val duration = periodDurationDays.coerceIn(2, 10)
        val todayEpoch = today.toEpochDay()
        val elapsed = (todayEpoch - lastStartEpochDay).toInt()
        if (elapsed < 0) return null

        val cycleDay = elapsed + 1
        val nextStart = lastStartEpochDay + cycleLen.toLong()
        val daysUntilNext = (nextStart - todayEpoch).coerceAtLeast(0L)
        val lateDays = (todayEpoch - nextStart).coerceAtLeast(0L)
        val ovulationOffset = ovulationOffsetDays(cycleLen, duration)
        val ovulationEpochDay = lastStartEpochDay + ovulationOffset.toLong() - 1L

        val phase = when {
            lateDays > 0L -> CyclePhase.LATE
            cycleDay <= duration -> CyclePhase.MENSTRUAL
            cycleDay in (ovulationOffset - 4)..(ovulationOffset + 1) -> CyclePhase.FERTILE
            cycleDay < ovulationOffset - 4 -> CyclePhase.FOLLICULAR
            else -> CyclePhase.LUTEAL
        }

        val progress = (cycleDay.toFloat() / cycleLen.toFloat()).coerceIn(0f, 1f)
        return CycleStatus(
            cycleDay = cycleDay,
            cycleLengthDays = cycleLen,
            phase = phase,
            daysUntilNextPeriod = daysUntilNext,
            lateDays = lateDays,
            estimatedOvulationEpochDay = ovulationEpochDay,
            progressFraction = progress,
        )
    }

    fun loggedPeriodEpochDays(
        lastStartEpochDay: Long?,
        periodDurationDays: Int,
    ): Set<Long> {
        if (lastStartEpochDay == null) return emptySet()
        val duration = periodDurationDays.coerceIn(2, 10)
        return (0L until duration.toLong()).map { lastStartEpochDay + it }.toSet()
    }

    fun loggedPeriodEpochDays(
        logs: List<CycleLog>,
        fallbackLastStartEpochDay: Long?,
        fallbackDurationDays: Int,
    ): Set<Long> {
        if (logs.isEmpty()) {
            return loggedPeriodEpochDays(fallbackLastStartEpochDay, fallbackDurationDays)
        }
        val days = HashSet<Long>()
        logs.forEach { log ->
            val duration = log.durationDays.coerceIn(2, 10)
            for (offset in 0 until duration) {
                days += log.startEpochDay + offset.toLong()
            }
        }
        return days.toSet()
    }

    fun effectiveLastStartEpochDay(
        logs: List<CycleLog>,
        fallbackLastStartEpochDay: Long?,
    ): Long? {
        return logs.maxOfOrNull { it.startEpochDay } ?: fallbackLastStartEpochDay
    }

    fun effectivePeriodDurationDays(
        logs: List<CycleLog>,
        fallbackDurationDays: Int,
    ): Int {
        return (logs.maxByOrNull { it.startEpochDay }?.durationDays ?: fallbackDurationDays)
            .coerceIn(2, 10)
    }

    fun computeAverageCycleLengthDays(logs: List<CycleLog>): Int? {
        val sorted = logs.sortedBy { it.startEpochDay }
        if (sorted.size < 2) return null
        val diffs = sorted.zipWithNext { prev, curr -> curr.startEpochDay - prev.startEpochDay }
            .filter { it in MIN_CYCLE_LENGTH_DAYS.toLong()..MAX_CYCLE_LENGTH_DAYS.toLong() }
        if (diffs.isEmpty()) return null
        return clampCycleLengthDays(diffs.average().roundToInt())
    }

    fun computeCycleIntervalsByLogId(logs: List<CycleLog>): Map<Long, Int> {
        val sorted = logs.sortedBy { it.startEpochDay }
        if (sorted.size < 2) return emptyMap()
        return buildMap {
            sorted.zipWithNext { prev, curr ->
                val diff = curr.startEpochDay - prev.startEpochDay
                if (diff in MIN_CYCLE_LENGTH_DAYS.toLong()..MAX_CYCLE_LENGTH_DAYS.toLong()) {
                    put(curr.id, diff.toInt())
                }
            }
        }
    }

    fun predictedPeriodEpochDaysInRange(
        lastStartEpochDay: Long?,
        cycleLengthDays: Int,
        periodDurationDays: Int,
        rangeStartEpochDay: Long,
        rangeEndEpochDay: Long,
    ): Set<Long> {
        if (lastStartEpochDay == null || rangeEndEpochDay < rangeStartEpochDay) return emptySet()
        val cycleLen = clampCycleLengthDays(cycleLengthDays).toLong()
        val duration = periodDurationDays.coerceIn(2, 10).toLong()
        val result = mutableSetOf<Long>()

        val firstPredicted = lastStartEpochDay + cycleLen
        val minStartForRange = rangeStartEpochDay - (duration - 1L)
        val cyclesToSkip = if (minStartForRange > firstPredicted) {
            (minStartForRange - firstPredicted) / cycleLen
        } else {
            0L
        }
        var nextStart = firstPredicted + cyclesToSkip * cycleLen
        while (nextStart <= rangeEndEpochDay) {
            val end = nextStart + duration - 1L
            if (end >= rangeStartEpochDay) {
                val clampedStart = maxOf(nextStart, rangeStartEpochDay)
                val clampedEnd = minOf(end, rangeEndEpochDay)
                for (day in clampedStart..clampedEnd) {
                    result += day
                }
            }
            nextStart += cycleLen
        }
        return result
    }

    fun predictedFertileEpochDaysInRange(
        lastStartEpochDay: Long?,
        cycleLengthDays: Int,
        rangeStartEpochDay: Long,
        rangeEndEpochDay: Long,
        periodDurationDays: Int = 5,
    ): Set<Long> {
        if (lastStartEpochDay == null || rangeEndEpochDay < rangeStartEpochDay) return emptySet()
        val cycleLen = clampCycleLengthDays(cycleLengthDays)
        val duration = periodDurationDays.coerceIn(2, 10)
        val cycleLenLong = cycleLen.toLong()
        val ovulationOffset = ovulationOffsetDays(cycleLen, duration).toLong()
        val result = mutableSetOf<Long>()

        // 1-indexed cycleDay in (ovulationOffset - 4)..(ovulationOffset + 1) and > duration
        // maps to 0-indexed epoch days [cycleStart + max(ovulationOffset - 5, duration), cycleStart + ovulationOffset]
        val fertileStartOffset = maxOf(ovulationOffset - 5L, duration.toLong())
        val fertileEndOffset = ovulationOffset
        val minCycleStart = rangeStartEpochDay - fertileEndOffset
        val cyclesToSkip = if (minCycleStart > lastStartEpochDay) {
            (minCycleStart - lastStartEpochDay) / cycleLenLong
        } else {
            0L
        }
        var cycleStart = lastStartEpochDay + cyclesToSkip * cycleLenLong
        while (cycleStart + fertileStartOffset <= rangeEndEpochDay) {
            val fertileStart = cycleStart + fertileStartOffset
            val fertileEnd = cycleStart + fertileEndOffset
            if (fertileEnd >= rangeStartEpochDay && fertileStart <= rangeEndEpochDay) {
                val clampedStart = maxOf(fertileStart, rangeStartEpochDay)
                val clampedEnd = minOf(fertileEnd, rangeEndEpochDay)
                for (day in clampedStart..clampedEnd) {
                    result += day
                }
            }
            cycleStart += cycleLenLong
        }
        return result
    }

    fun upcomingPredictedWindows(
        lastStartEpochDay: Long?,
        cycleLengthDays: Int,
        periodDurationDays: Int,
        fromDate: LocalDate,
        count: Int = 3,
    ): List<CyclePeriodWindow> {
        if (lastStartEpochDay == null || count <= 0) return emptyList()
        val cycleLen = clampCycleLengthDays(cycleLengthDays).toLong()
        val duration = periodDurationDays.coerceIn(2, 10).toLong()
        val fromEpoch = fromDate.toEpochDay()

        val firstPredicted = lastStartEpochDay + cycleLen
        val minStart = fromEpoch - (duration - 1L)
        val cyclesToSkip = if (minStart > firstPredicted) {
            (minStart - firstPredicted + cycleLen - 1L) / cycleLen
        } else {
            0L
        }
        var nextStart = firstPredicted + cyclesToSkip * cycleLen
        while (nextStart + duration - 1L < fromEpoch) {
            nextStart += cycleLen
        }

        val windows = mutableListOf<CyclePeriodWindow>()
        repeat(count) {
            windows += CyclePeriodWindow(
                startEpochDay = nextStart,
                endEpochDay = nextStart + duration - 1L,
                isPredicted = true,
            )
            nextStart += cycleLen
        }
        return windows
    }
}
