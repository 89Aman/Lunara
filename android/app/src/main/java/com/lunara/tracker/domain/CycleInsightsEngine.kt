package com.lunara.tracker.domain

import com.lunara.tracker.model.DailyLogRecord
import com.lunara.tracker.model.FlowLevel
import com.lunara.tracker.model.MoodBit
import com.lunara.tracker.model.OwnerForecast
import com.lunara.tracker.model.PeriodRecord
import com.lunara.tracker.model.SymptomBit
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

enum class InsightPhase(val displayName: String) {
    MENSTRUAL("Menstrual"),
    FOLLICULAR("Follicular"),
    OVULATORY("Ovulatory"),
    LUTEAL("Luteal / Pre-period")
}

data class SymptomFrequency(
    val symptom: SymptomBit,
    val count: Int
)

data class MoodFrequency(
    val mood: MoodBit,
    val count: Int
)

data class PhaseSymptomPattern(
    val phase: InsightPhase,
    val loggedDays: Int,
    val topSymptoms: List<SymptomFrequency>,
    val topMoods: List<MoodFrequency>,
    val averagePain: Double?
)

data class CycleSummaryRow(
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val durationDays: Int?,
    val cycleLengthDays: Int?
)

data class CycleInsightsReport(
    val generatedOn: LocalDate,
    val windowMonths: Int,
    val totalLoggedPeriods: Int,
    val completedCycles: Int,
    val averageCycleLengthDays: Double?,
    val medianCycleLengthDays: Int?,
    val shortestCycleLengthDays: Int?,
    val longestCycleLengthDays: Int?,
    val averagePeriodDurationDays: Double?,
    val spottingDaysInWindow: Int,
    val bleedingDaysInWindow: Int,
    val totalDailyLogsInWindow: Int,
    val averagePainOnPainDays: Double?,
    val painDaysCount: Int,
    val topSymptoms: List<SymptomFrequency>,
    val topMoods: List<MoodFrequency>,
    val phasePatterns: List<PhaseSymptomPattern>,
    val recentCycles: List<CycleSummaryRow>
)

/**
 * 100% on-device cycle statistics and symptom-by-phase correlation engine.
 */
object CycleInsightsEngine {

    fun compute(
        periods: List<PeriodRecord>,
        dailyLogs: List<DailyLogRecord>,
        forecast: OwnerForecast? = null,
        usualCycleLength: Int = 28,
        periodDurationDays: Int = 5,
        today: LocalDate = LocalDate.now(),
        windowMonths: Int = 12
    ): CycleInsightsReport {
        val windowStart = today.minusMonths(windowMonths.toLong())
        val activePeriods = periods
            .asSequence()
            .filter { !it.deleted }
            .mapNotNull { record ->
                val start = runCatching { LocalDate.parse(record.startsOn) }.getOrNull() ?: return@mapNotNull null
                val end = record.endsOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                Triple(record, start, end)
            }
            .sortedBy { it.second }
            .toList()

        val periodsInWindow = activePeriods.filter { !it.second.isBefore(windowStart) }

        val intervals = mutableListOf<Int>()
        val durations = mutableListOf<Int>()
        val cycleRows = mutableListOf<CycleSummaryRow>()

        for (i in periodsInWindow.indices) {
            val (_, start, end) = periodsInWindow[i]
            val duration = if (end != null && !end.isBefore(start)) {
                (ChronoUnit.DAYS.between(start, end).toInt() + 1).also { durations.add(it) }
            } else {
                null
            }
            val nextStart = periodsInWindow.getOrNull(i + 1)?.second
            val cycleLen = if (nextStart != null) {
                val diff = ChronoUnit.DAYS.between(start, nextStart).toInt()
                if (diff in 10..180) {
                    intervals.add(diff)
                    diff
                } else {
                    null
                }
            } else {
                null
            }
            cycleRows.add(
                CycleSummaryRow(
                    startDate = start,
                    endDate = end,
                    durationDays = duration,
                    cycleLengthDays = cycleLen
                )
            )
        }

        val sortedIntervals = intervals.sorted()
        val avgCycle = if (sortedIntervals.isNotEmpty()) sortedIntervals.average() else null
        val medianCycle = if (sortedIntervals.isNotEmpty()) {
            val mid = sortedIntervals.size / 2
            if (sortedIntervals.size % 2 == 1) {
                sortedIntervals[mid]
            } else {
                ((sortedIntervals[mid - 1] + sortedIntervals[mid]) / 2.0).roundToInt()
            }
        } else {
            null
        }
        val avgDuration = if (durations.isNotEmpty()) durations.average() else null

        val activeLogsInWindow = dailyLogs
            .asSequence()
            .filter { !it.deleted && it.hasAnyData }
            .mapNotNull { log ->
                val date = runCatching { LocalDate.parse(log.logDate) }.getOrNull() ?: return@mapNotNull null
                if (date.isBefore(windowStart) || date.isAfter(today)) return@mapNotNull null
                date to log
            }
            .sortedBy { it.first }
            .toList()

        var spottingDays = 0
        var bleedingDays = 0
        val painScores = mutableListOf<Int>()
        val overallSymptomCounts = mutableMapOf<SymptomBit, Int>()
        val overallMoodCounts = mutableMapOf<MoodBit, Int>()

        val phaseDayCounts = mutableMapOf<InsightPhase, Int>()
        val phaseSymptoms = mutableMapOf<InsightPhase, MutableMap<SymptomBit, Int>>()
        val phaseMoods = mutableMapOf<InsightPhase, MutableMap<MoodBit, Int>>()
        val phasePain = mutableMapOf<InsightPhase, MutableList<Int>>()

        val sortedStartDates = activePeriods.map { it.second }
        val activePeriodRecords = activePeriods.map { it.first }
        val fallbackCycle = medianCycle ?: forecast?.medianIntervalDays ?: usualCycleLength.coerceIn(15, 90)

        for ((date, log) in activeLogsInWindow) {
            when (log.flowLevel) {
                FlowLevel.SPOTTING -> spottingDays++
                FlowLevel.LIGHT, FlowLevel.MEDIUM, FlowLevel.HEAVY -> bleedingDays++
                FlowLevel.NONE -> Unit
            }
            if (log.pain > 0) {
                painScores.add(log.pain)
            }
            val symptoms = log.symptoms
            val moods = log.moods
            symptoms.forEach { s -> overallSymptomCounts[s] = (overallSymptomCounts[s] ?: 0) + 1 }
            moods.forEach { m -> overallMoodCounts[m] = (overallMoodCounts[m] ?: 0) + 1 }

            val phase = classifyHistoricalPhase(
                date = date,
                sortedPeriodStarts = sortedStartDates,
                periods = activePeriodRecords,
                log = log,
                fallbackCycleLength = fallbackCycle,
                periodDurationDays = periodDurationDays.coerceIn(1, 14)
            )
            if (phase != null) {
                phaseDayCounts[phase] = (phaseDayCounts[phase] ?: 0) + 1
                val sMap = phaseSymptoms.getOrPut(phase) { mutableMapOf() }
                symptoms.forEach { s -> sMap[s] = (sMap[s] ?: 0) + 1 }
                val mMap = phaseMoods.getOrPut(phase) { mutableMapOf() }
                moods.forEach { m -> mMap[m] = (mMap[m] ?: 0) + 1 }
                if (log.pain > 0) {
                    phasePain.getOrPut(phase) { mutableListOf() }.add(log.pain)
                }
            }
        }

        val topSymptoms = overallSymptomCounts.entries
            .sortedWith(compareByDescending<Map.Entry<SymptomBit, Int>> { it.value }.thenBy { it.key.bit })
            .map { SymptomFrequency(it.key, it.value) }

        val topMoods = overallMoodCounts.entries
            .sortedWith(compareByDescending<Map.Entry<MoodBit, Int>> { it.value }.thenBy { it.key.bit })
            .map { MoodFrequency(it.key, it.value) }

        val phasePatterns = InsightPhase.entries.mapNotNull { phase ->
            val count = phaseDayCounts[phase] ?: 0
            if (count == 0) return@mapNotNull null
            val pSymptoms = phaseSymptoms[phase].orEmpty().entries
                .sortedWith(compareByDescending<Map.Entry<SymptomBit, Int>> { it.value }.thenBy { it.key.bit })
                .take(4)
                .map { SymptomFrequency(it.key, it.value) }
            val pMoods = phaseMoods[phase].orEmpty().entries
                .sortedWith(compareByDescending<Map.Entry<MoodBit, Int>> { it.value }.thenBy { it.key.bit })
                .take(3)
                .map { MoodFrequency(it.key, it.value) }
            val pPainList = phasePain[phase].orEmpty()
            PhaseSymptomPattern(
                phase = phase,
                loggedDays = count,
                topSymptoms = pSymptoms,
                topMoods = pMoods,
                averagePain = if (pPainList.isNotEmpty()) pPainList.average() else null
            )
        }

        return CycleInsightsReport(
            generatedOn = today,
            windowMonths = windowMonths,
            totalLoggedPeriods = periodsInWindow.size,
            completedCycles = sortedIntervals.size,
            averageCycleLengthDays = avgCycle,
            medianCycleLengthDays = medianCycle,
            shortestCycleLengthDays = sortedIntervals.firstOrNull(),
            longestCycleLengthDays = sortedIntervals.lastOrNull(),
            averagePeriodDurationDays = avgDuration,
            spottingDaysInWindow = spottingDays,
            bleedingDaysInWindow = bleedingDays,
            totalDailyLogsInWindow = activeLogsInWindow.size,
            averagePainOnPainDays = if (painScores.isNotEmpty()) painScores.average() else null,
            painDaysCount = painScores.size,
            topSymptoms = topSymptoms,
            topMoods = topMoods,
            phasePatterns = phasePatterns,
            recentCycles = cycleRows.reversed()
        )
    }

    /**
     * Maps a historical date to one of the four cycle phases using surrounding confirmed periods.
     */
    internal fun classifyHistoricalPhase(
        date: LocalDate,
        sortedPeriodStarts: List<LocalDate>,
        periods: List<PeriodRecord>,
        log: DailyLogRecord,
        fallbackCycleLength: Int,
        periodDurationDays: Int
    ): InsightPhase? {
        // Explicit menstrual flow (Light/Medium/Heavy) or confirmed period range.
        if (log.flow >= FlowLevel.LIGHT.code) {
            return InsightPhase.MENSTRUAL
        }
        val inConfirmedPeriod = periods.any { p ->
            val start = runCatching { LocalDate.parse(p.startsOn) }.getOrNull() ?: return@any false
            val end = p.endsOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: start.plusDays((periodDurationDays - 1).toLong())
            !date.isBefore(start) && !date.isAfter(end)
        }
        if (inConfirmedPeriod) {
            return InsightPhase.MENSTRUAL
        }

        val prevStart = sortedPeriodStarts.lastOrNull { !it.isAfter(date) } ?: return null
        val nextStart = sortedPeriodStarts.firstOrNull { it.isAfter(date) }
        val effectiveNextStart = nextStart ?: prevStart.plusDays(fallbackCycleLength.toLong())
        val cycleLen = ChronoUnit.DAYS.between(prevStart, effectiveNextStart).toInt()
        if (cycleLen <= 0 || date.isAfter(effectiveNextStart.plusDays(14))) {
            return null
        }

        val ovulationDate = effectiveNextStart.minusDays(14)
        val fertileStart = ovulationDate.minusDays(4)
        val fertileEnd = ovulationDate.plusDays(1)

        return when {
            !date.isBefore(fertileStart) && !date.isAfter(fertileEnd) -> InsightPhase.OVULATORY
            date.isBefore(fertileStart) -> InsightPhase.FOLLICULAR
            else -> InsightPhase.LUTEAL
        }
    }
}
