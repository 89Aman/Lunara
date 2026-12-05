package com.lunara.tracker.domain

import com.lunara.tracker.model.OwnerForecast
import com.lunara.tracker.model.PartnerForecast
import com.lunara.tracker.model.PeriodRecord
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/**
 * Timezone-independent calendar arithmetic matching backend/src/domain/forecast.ts.
 * Never fabricates dates and excludes fertility/ovulation calculations.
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
                    predictedStartOn = latestStart.plusDays(usualCycleLength!!.toLong()).toString(),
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
