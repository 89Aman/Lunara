package com.lunara.tracker.domain

import com.lunara.tracker.model.OwnerForecast
import com.lunara.tracker.model.PartnerForecast
import com.lunara.tracker.model.PeriodRecord
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

enum class CyclePhase {
    CONFIRMED_PERIOD,
    PREDICTED_PERIOD,
    HIGH_PREGNANCY_CHANCE,
    FOLLICULAR,
    LUTEAL,
    NONE
}

/**
 * Timezone-independent calendar arithmetic matching backend/src/domain/forecast.ts.
 * Owner-only calendar phase helpers are strictly excluded from PartnerForecast.
 */
object CycleForecastEngine {
    const val FORECAST_MAX_STARTS = 7
    const val FORECAST_MIN_INTERVALS = 1
    const val FORECAST_RANGE_MIN_INTERVALS = 3
    const val FORECAST_MIN_STARTS = FORECAST_MIN_INTERVALS + 1

    fun compute(
        periods: List<PeriodRecord>,
        usualCycleLength: Int? = null
    ): OwnerForecast {
        val starts = periods
            .asSequence()
            .filter { !it.deleted }
            .mapNotNull { runCatching { LocalDate.parse(it.startsOn) }.getOrNull() }
            .distinct()
            .sortedDescending()
            .take(FORECAST_MAX_STARTS)
            .toList()

        return computeFromStartDates(starts, usualCycleLength)
    }

    fun computeFromStartDates(
        confirmedStartDates: List<LocalDate>,
        usualCycleLength: Int? = null
    ): OwnerForecast {
        val latestStarts = confirmedStartDates
            .distinct()
            .sortedDescending()
            .take(FORECAST_MAX_STARTS)

        val hasUsualLength = usualCycleLength != null && usualCycleLength in 15..90

        if (latestStarts.isEmpty()) {
            val requiredStarts = if (hasUsualLength) 1 else FORECAST_MIN_STARTS
            return OwnerForecast(
                status = "insufficient_history",
                requiredStarts = requiredStarts,
                observedStarts = 0,
                startsNeeded = requiredStarts,
                observedIntervals = 0
            )
        }

        val chronological = latestStarts.reversed()
        val intervals = mutableListOf<Int>()
        for (i in 1 until chronological.size) {
            val diff = ChronoUnit.DAYS.between(chronological[i - 1], chronological[i]).toInt()
            if (diff > 0) {
                intervals.add(diff)
            }
        }

        val latestStart = chronological.last()

        if (intervals.size < FORECAST_MIN_INTERVALS) {
            if (hasUsualLength) {
                return OwnerForecast(
                    status = "ready",
                    latestStartOn = latestStart.toString(),
                    predictedStartOn = latestStart.plusDays(usualCycleLength.toLong()).toString(),
                    windowStartOn = null,
                    windowEndOn = null,
                    medianIntervalDays = usualCycleLength,
                    shortestIntervalDays = null,
                    longestIntervalDays = null,
                    observedStarts = chronological.size,
                    observedIntervals = 0
                )
            }

            return OwnerForecast(
                status = "insufficient_history",
                requiredStarts = FORECAST_MIN_STARTS,
                observedStarts = chronological.size,
                startsNeeded = maxOf(1, FORECAST_MIN_STARTS - chronological.size),
                observedIntervals = intervals.size
            )
        }

        val sortedIntervals = intervals.sorted()
        val mid = sortedIntervals.size / 2
        val rawMedian = if (sortedIntervals.size % 2 == 1) {
            sortedIntervals[mid].toDouble()
        } else {
            (sortedIntervals[mid - 1] + sortedIntervals[mid]) / 2.0
        }
        val medianDays = rawMedian.roundToInt()
        val hasRange = intervals.size >= FORECAST_RANGE_MIN_INTERVALS
        val shortest = if (hasRange) sortedIntervals.first() else null
        val longest = if (hasRange) sortedIntervals.last() else null

        return OwnerForecast(
            status = "ready",
            latestStartOn = latestStart.toString(),
            predictedStartOn = latestStart.plusDays(medianDays.toLong()).toString(),
            windowStartOn = shortest?.let { latestStart.plusDays(it.toLong()).toString() },
            windowEndOn = longest?.let { latestStart.plusDays(it.toLong()).toString() },
            medianIntervalDays = medianDays,
            shortestIntervalDays = shortest,
            longestIntervalDays = longest,
            observedStarts = chronological.size,
            observedIntervals = intervals.size
        )
    }

    fun phaseForDate(
        date: LocalDate,
        periods: List<PeriodRecord>,
        forecast: OwnerForecast?,
        usualCycleLength: Int = 28,
        periodDurationDays: Int = 5
    ): CyclePhase {
        val safeCycleLength = usualCycleLength.coerceIn(15, 90)
        val safeDuration = periodDurationDays.coerceIn(1, 14)

        val activePeriods = periods.filter { !it.deleted }
        val isConfirmed = activePeriods.any { period ->
            val start = runCatching { LocalDate.parse(period.startsOn) }.getOrNull() ?: return@any false
            val end = period.endsOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: start
            !date.isBefore(start) && !date.isAfter(end)
        }
        if (isConfirmed) return CyclePhase.CONFIRMED_PERIOD

        val predictedStart = forecast
            ?.takeIf { it.isReady }
            ?.predictedStartOn
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

        if (predictedStart != null) {
            val predictedEnd = predictedStart.plusDays((safeDuration - 1).toLong())
            if (!date.isBefore(predictedStart) && !date.isAfter(predictedEnd)) {
                return CyclePhase.PREDICTED_PERIOD
            }
        }

        val latestStart = activePeriods
            .mapNotNull { runCatching { LocalDate.parse(it.startsOn) }.getOrNull() }
            .maxOrNull()
            ?: forecast?.latestStartOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return CyclePhase.NONE

        val cycleLength = forecast?.medianIntervalDays?.takeIf { it in 15..90 } ?: safeCycleLength
        val nextPeriodStart = predictedStart ?: latestStart.plusDays(cycleLength.toLong())

        if (date.isBefore(latestStart) || !date.isBefore(nextPeriodStart)) {
            return CyclePhase.NONE
        }

        val ovulationDate = nextPeriodStart.minusDays(14)
        val fertileStart = ovulationDate.minusDays(4)
        val fertileEnd = ovulationDate.plusDays(1)

        return when {
            !date.isBefore(fertileStart) && !date.isAfter(fertileEnd) -> CyclePhase.HIGH_PREGNANCY_CHANCE
            date.isBefore(fertileStart) -> CyclePhase.FOLLICULAR
            else -> CyclePhase.LUTEAL
        }
    }

    fun toPartnerForecast(forecast: OwnerForecast): PartnerForecast {
        if (!forecast.isReady) {
            return PartnerForecast(
                status = "insufficient_history",
                requiredStarts = forecast.requiredStarts,
                observedStarts = forecast.observedStarts,
                startsNeeded = forecast.startsNeeded,
                observedIntervals = forecast.observedIntervals
            )
        }
        return PartnerForecast(
            status = "ready",
            predictedStartOn = forecast.predictedStartOn,
            windowStartOn = forecast.windowStartOn,
            windowEndOn = forecast.windowEndOn,
            medianIntervalDays = forecast.medianIntervalDays,
            shortestIntervalDays = forecast.shortestIntervalDays,
            longestIntervalDays = forecast.longestIntervalDays,
            observedIntervals = forecast.observedIntervals
        )
    }
}
