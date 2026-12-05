package com.lunara.tracker

import com.lunara.tracker.domain.CycleForecastEngine
import com.lunara.tracker.domain.CyclePhase
import com.lunara.tracker.model.PeriodRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CycleForecastEngineTest {

    @Test
    fun zeroStartsWithoutUsualLengthReturnsInsufficientHistory() {
        val result = CycleForecastEngine.computeFromStartDates(emptyList(), null)
        assertEquals("insufficient_history", result.status)
        assertFalse(result.isReady)
        assertNull(result.predictedStartOn)
        assertEquals(2, result.requiredStarts)
        assertEquals(2, result.startsNeeded)
    }

    @Test
    fun oneStartWithUsualLengthGivesImmediateEstimateWithoutRange() {
        val result = CycleForecastEngine.computeFromStartDates(
            listOf(LocalDate.parse("2026-03-01")),
            usualCycleLength = 29
        )
        assertTrue(result.isReady)
        assertEquals("2026-03-30", result.predictedStartOn)
        assertNull(result.windowStartOn)
        assertNull(result.windowEndOn)
        assertEquals(29, result.medianIntervalDays)
        assertEquals(0, result.observedIntervals)
    }

    @Test
    fun twoStartsGivesEarlyHistoricalPointEstimateWithoutRange() {
        val result = CycleForecastEngine.computeFromStartDates(
            listOf(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-01-31"))
        )
        assertTrue(result.isReady)
        assertEquals("2026-03-02", result.predictedStartOn)
        assertNull(result.windowStartOn)
        assertNull(result.windowEndOn)
        assertEquals(30, result.medianIntervalDays)
        assertEquals(1, result.observedIntervals)
    }

    @Test
    fun fourStartsGivesMedianAndDescriptiveRange() {
        val result = CycleForecastEngine.computeFromStartDates(
            listOf(
                LocalDate.parse("2026-01-01"),
                LocalDate.parse("2026-01-29"), // 28
                LocalDate.parse("2026-03-01"), // 31
                LocalDate.parse("2026-03-28")  // 27
            )
        )
        assertTrue(result.isReady)
        assertEquals(28, result.medianIntervalDays)
        assertEquals(27, result.shortestIntervalDays)
        assertEquals(31, result.longestIntervalDays)
        assertEquals("2026-04-25", result.predictedStartOn)
        assertEquals("2026-04-24", result.windowStartOn)
        assertEquals("2026-04-28", result.windowEndOn)
    }

    @Test
    fun partnerForecastStripsLatestStartDate() {
        val owner = CycleForecastEngine.computeFromStartDates(
            listOf(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-01-29"))
        )
        val partner = CycleForecastEngine.toPartnerForecast(owner)
        assertTrue(partner.isReady)
        assertEquals(owner.predictedStartOn, partner.predictedStartOn)
        assertEquals(owner.medianIntervalDays, partner.medianIntervalDays)
    }

    @Test
    fun phaseForDateClassifiesAllOwnerCalendarPhases() {
        val periods = listOf(
            PeriodRecord(
                id = "p1",
                startsOn = "2026-03-01",
                endsOn = "2026-03-05"
            )
        )
        val forecast = CycleForecastEngine.compute(periods, usualCycleLength = 28)

        // Confirmed period days
        assertEquals(
            CyclePhase.CONFIRMED_PERIOD,
            CycleForecastEngine.phaseForDate(LocalDate.parse("2026-03-01"), periods, forecast, 28, 5)
        )
        assertEquals(
            CyclePhase.CONFIRMED_PERIOD,
            CycleForecastEngine.phaseForDate(LocalDate.parse("2026-03-05"), periods, forecast, 28, 5)
        )

        // Next predicted start is 2026-03-29; ovulation = 2026-03-15; fertile = 2026-03-11..2026-03-16
        assertEquals(
            CyclePhase.FOLLICULAR,
            CycleForecastEngine.phaseForDate(LocalDate.parse("2026-03-06"), periods, forecast, 28, 5)
        )
        assertEquals(
            CyclePhase.FOLLICULAR,
            CycleForecastEngine.phaseForDate(LocalDate.parse("2026-03-10"), periods, forecast, 28, 5)
        )
        assertEquals(
            CyclePhase.HIGH_PREGNANCY_CHANCE,
            CycleForecastEngine.phaseForDate(LocalDate.parse("2026-03-11"), periods, forecast, 28, 5)
        )
        assertEquals(
            CyclePhase.HIGH_PREGNANCY_CHANCE,
            CycleForecastEngine.phaseForDate(LocalDate.parse("2026-03-15"), periods, forecast, 28, 5)
        )
        assertEquals(
            CyclePhase.HIGH_PREGNANCY_CHANCE,
            CycleForecastEngine.phaseForDate(LocalDate.parse("2026-03-16"), periods, forecast, 28, 5)
        )
        assertEquals(
            CyclePhase.LUTEAL,
            CycleForecastEngine.phaseForDate(LocalDate.parse("2026-03-17"), periods, forecast, 28, 5)
        )
        assertEquals(
            CyclePhase.LUTEAL,
            CycleForecastEngine.phaseForDate(LocalDate.parse("2026-03-28"), periods, forecast, 28, 5)
        )
        assertEquals(
            CyclePhase.PREDICTED_PERIOD,
            CycleForecastEngine.phaseForDate(LocalDate.parse("2026-03-29"), periods, forecast, 28, 5)
        )
        assertEquals(
            CyclePhase.PREDICTED_PERIOD,
            CycleForecastEngine.phaseForDate(LocalDate.parse("2026-04-02"), periods, forecast, 28, 5)
        )
        assertEquals(
            CyclePhase.NONE,
            CycleForecastEngine.phaseForDate(LocalDate.parse("2026-04-03"), periods, forecast, 28, 5)
        )
        assertEquals(
            CyclePhase.NONE,
            CycleForecastEngine.phaseForDate(LocalDate.parse("2026-02-28"), periods, forecast, 28, 5)
        )
    }

    @Test
    fun phaseForDateReturnsNoneWhenNoPeriodsOrForecast() {
        val emptyForecast = CycleForecastEngine.compute(emptyList(), usualCycleLength = 28)
        assertEquals(
            CyclePhase.NONE,
            CycleForecastEngine.phaseForDate(LocalDate.parse("2026-03-15"), emptyList(), emptyForecast, 28, 5)
        )
    }
}
