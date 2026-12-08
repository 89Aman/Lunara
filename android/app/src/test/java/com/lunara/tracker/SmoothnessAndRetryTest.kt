package com.lunara.tracker

import com.lunara.tracker.model.DailyLogRecord
import com.lunara.tracker.model.PeriodRecord
import com.lunara.tracker.viewmodel.RetryActionCoordinator
import com.lunara.tracker.viewmodel.RetryableError
import com.lunara.tracker.viewmodel.TrackerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SmoothnessAndRetryTest {

    @Test
    fun trackerUiState_cachesDerivedCollectionsAcrossReads() {
        val state = TrackerUiState(
            periods = listOf(
                PeriodRecord(id = "1", startsOn = "2026-11-01", endsOn = "2026-11-05", revision = 1, deleted = false),
                PeriodRecord(id = "2", startsOn = "2026-12-01", endsOn = null, revision = 1, deleted = false),
                PeriodRecord(id = "3", startsOn = "2026-10-01", endsOn = "2026-10-04", revision = 2, deleted = true)
            ),
            dailyLogs = listOf(
                DailyLogRecord(logDate = "2026-12-01", flow = 2, pain = 1, revision = 1, deleted = false),
                DailyLogRecord(logDate = "2026-12-02", flow = 0, pain = 0, revision = 1, deleted = true)
            )
        )

        val firstPeriods = state.activePeriods
        val secondPeriods = state.activePeriods
        assertSame("activePeriods must be cached, not reallocated per read", firstPeriods, secondPeriods)
        assertEquals(listOf("2", "1"), firstPeriods.map { it.id })
        assertEquals("2", state.openPeriod?.id)

        val firstLogs = state.activeDailyLogsByDate
        val secondLogs = state.activeDailyLogsByDate
        assertSame("activeDailyLogsByDate must be cached, not reallocated per read", firstLogs, secondLogs)
        assertEquals(setOf("2026-12-01"), firstLogs.keys)
    }

    @Test
    fun trackerUiState_separatesIsRefreshingFromSyncLoading() {
        val state = TrackerUiState(syncLoading = true, isRefreshing = false)
        assertTrue(state.syncLoading)
        assertFalse(state.isRefreshing)
        assertNull(state.retryableError)
    }

    @Test
    fun retryActionCoordinator_replaysFailedActionAndGuardsConcurrency() {
        val coordinator = RetryActionCoordinator()
        var runCount = 0

        val err: RetryableError = coordinator.recordFailure("Could not save period. Please try again.") {
            runCount += 1
        }
        assertEquals("Could not save period. Please try again.", err.message)
        assertTrue(coordinator.hasPendingRetry)

        // While busy, retry must be ignored to prevent duplicate requests.
        assertFalse(coordinator.retry(isBusy = true))
        assertEquals(0, runCount)

        // When idle, retry executes once and clears pending action.
        assertTrue(coordinator.retry(isBusy = false))
        assertEquals(1, runCount)
        assertFalse(coordinator.hasPendingRetry)

        // Second tap does nothing.
        assertFalse(coordinator.retry(isBusy = false))
        assertEquals(1, runCount)
    }
}
