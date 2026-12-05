package com.lunara.tracker.domain

import com.lunara.tracker.model.CycleSettings
import com.lunara.tracker.model.DailyLog
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

data class PeriodWindow(
    val start: LocalDate,
    val end: LocalDate
) {
    fun contains(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)

    val lengthDays: Int
        get() = ChronoUnit.DAYS.between(start, end).toInt() + 1
}

enum class CyclePhase(val label: String, val guidance: String) {
    MENSTRUAL(
        label = "Menstrual",
        guidance = "Rest, hydrate, and track flow changes as your cycle begins."
    ),
    FOLLICULAR(
        label = "Follicular",
        guidance = "Energy often rises as your body prepares for ovulation."
    ),
    OVULATION(
        label = "Fertile Window",
        guidance = "Estimated peak fertility window based on your cycle pattern."
    ),
    LUTEAL(
        label = "Luteal",
        guidance = "Pre-period phase. Note mood shifts, cramps, or fatigue early."
    ),
    UNKNOWN(
        label = "Ready to Track",
        guidance = "Log your first period day to personalize cycle phase and forecasts."
    )
}

data class CycleForecast(
    val averageCycleLength: Int,
    val averagePeriodLength: Int,
    val completedCycleCount: Int,
    val loggedPeriods: List<PeriodWindow>,
    val lastPeriodStart: LocalDate?,
    val currentCycleDay: Int?,
    val currentPhase: CyclePhase,
    val nextPeriodWindow: PeriodWindow?,
    val predictedPeriods: List<PeriodWindow>,
    val fertileWindow: PeriodWindow?,
    val ovulationDate: LocalDate?,
    val daysUntilNextPeriod: Long?
)

object CycleForecastEngine {

    private const val MIN_VALID_CYCLE_DAYS = 18
    private const val MAX_VALID_CYCLE_DAYS = 60
    private const val MAX_CYCLES_FOR_AVERAGE = 6
    private const val FORECAST_CYCLES_AHEAD = 3
    private const val LUTEAL_PHASE_ESTIMATE_DAYS = 14L

    fun compute(
        logs: Map<LocalDate, DailyLog>,
        settings: CycleSettings,
        today: LocalDate
    ): CycleForecast {
        val safeSettings = settings.sanitized()
        val periodDates = logs.entries
            .filter { it.value.flow.isPeriodFlow }
            .map { it.key }
            .sorted()

        val loggedPeriods = groupIntoPeriodWindows(periodDates)
        if (loggedPeriods.isEmpty()) {
            return CycleForecast(
                averageCycleLength = safeSettings.defaultCycleLengthDays,
                averagePeriodLength = safeSettings.defaultPeriodLengthDays,
                completedCycleCount = 0,
                loggedPeriods = emptyList(),
                lastPeriodStart = null,
                currentCycleDay = null,
                currentPhase = CyclePhase.UNKNOWN,
                nextPeriodWindow = null,
                predictedPeriods = emptyList(),
                fertileWindow = null,
                ovulationDate = null,
                daysUntilNextPeriod = null
            )
        }

        val cycleLengths = loggedPeriods
            .zipWithNext { prev, next ->
                ChronoUnit.DAYS.between(prev.start, next.start).toInt()
            }
            .filter { it in MIN_VALID_CYCLE_DAYS..MAX_VALID_CYCLE_DAYS }
            .takeLast(MAX_CYCLES_FOR_AVERAGE)

        val averageCycleLength = if (cycleLengths.isNotEmpty()) {
            cycleLengths.average().roundToInt().coerceIn(21, 45)
        } else {
            safeSettings.defaultCycleLengthDays
        }

        val recentPeriodLengths = loggedPeriods
            .map { it.lengthDays }
            .filter { it in 2..10 }
            .takeLast(MAX_CYCLES_FOR_AVERAGE)

        val averagePeriodLength = if (recentPeriodLengths.isNotEmpty()) {
            recentPeriodLengths.average().roundToInt().coerceIn(2, 10)
        } else {
            safeSettings.defaultPeriodLengthDays
        }

        val referencePeriod = loggedPeriods.lastOrNull { !it.start.isAfter(today) }
            ?: loggedPeriods.last()
        val lastPeriodStart = referencePeriod.start

        var nextStart = lastPeriodStart.plusDays(averageCycleLength.toLong())
        while (nextStart.isBefore(today)) {
            nextStart = nextStart.plusDays(averageCycleLength.toLong())
        }

        val predictedPeriods = (0 until FORECAST_CYCLES_AHEAD).map { index ->
            val start = nextStart.plusDays(index.toLong() * averageCycleLength.toLong())
            val end = start.plusDays((averagePeriodLength - 1).toLong())
            PeriodWindow(start = start, end = end)
        }

        val nextPeriodWindow = predictedPeriods.first()
        val ovulationDate = nextPeriodWindow.start.minusDays(LUTEAL_PHASE_ESTIMATE_DAYS)
        val fertileWindow = PeriodWindow(
            start = ovulationDate.minusDays(5),
            end = ovulationDate.plusDays(1)
        )

        val daysSinceStart = ChronoUnit.DAYS.between(lastPeriodStart, today).toInt()
        val currentCycleDay = if (daysSinceStart >= 0) daysSinceStart + 1 else null

        val isTodayLoggedPeriod = logs[today]?.flow?.isPeriodFlow == true
        val currentPhase = when {
            isTodayLoggedPeriod -> CyclePhase.MENSTRUAL
            currentCycleDay != null && currentCycleDay <= averagePeriodLength -> CyclePhase.MENSTRUAL
            fertileWindow.contains(today) -> CyclePhase.OVULATION
            today.isBefore(fertileWindow.start) -> CyclePhase.FOLLICULAR
            else -> CyclePhase.LUTEAL
        }

        val daysUntilNextPeriod = ChronoUnit.DAYS.between(today, nextPeriodWindow.start)

        return CycleForecast(
            averageCycleLength = averageCycleLength,
            averagePeriodLength = averagePeriodLength,
            completedCycleCount = cycleLengths.size,
            loggedPeriods = loggedPeriods,
            lastPeriodStart = lastPeriodStart,
            currentCycleDay = currentCycleDay,
            currentPhase = currentPhase,
            nextPeriodWindow = nextPeriodWindow,
            predictedPeriods = predictedPeriods,
            fertileWindow = fertileWindow,
            ovulationDate = ovulationDate,
            daysUntilNextPeriod = daysUntilNextPeriod
        )
    }

    internal fun groupIntoPeriodWindows(sortedDates: List<LocalDate>): List<PeriodWindow> {
        if (sortedDates.isEmpty()) return emptyList()
        val windows = mutableListOf<PeriodWindow>()
        var windowStart = sortedDates.first()
        var windowEnd = sortedDates.first()

        for (i in 1 until sortedDates.size) {
            val current = sortedDates[i]
            val gap = ChronoUnit.DAYS.between(windowEnd, current)
            if (gap <= 2L) {
                windowEnd = current
            } else {
                windows += PeriodWindow(start = windowStart, end = windowEnd)
                windowStart = current
                windowEnd = current
            }
        }
        windows += PeriodWindow(start = windowStart, end = windowEnd)
        return windows
    }
}
