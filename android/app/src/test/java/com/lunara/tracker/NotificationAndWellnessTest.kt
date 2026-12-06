package com.lunara.tracker

import com.lunara.tracker.domain.CyclePhase
import com.lunara.tracker.domain.WellnessEngine
import com.lunara.tracker.model.OwnerForecast
import com.lunara.tracker.model.PeriodRecord
import com.lunara.tracker.notifications.NotificationCopyEngine
import com.lunara.tracker.notifications.NotificationKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class NotificationAndWellnessTest {

    @Test
    fun buildMessageTriggersTwoDayReminderBeforePredictedStart() {
        val today = LocalDate.of(2026, 6, 10)
        val forecast = OwnerForecast(
            status = "ready",
            predictedStartOn = "2026-06-12"
        )
        val msg = NotificationCopyEngine.buildMessage(
            today = today,
            userName = "Aria Sharma",
            periods = emptyList(),
            forecast = forecast,
            allowPeriodReminder = true
        )
        assertEquals(NotificationKind.TWO_DAY_REMINDER, msg.kind)
        assertTrue(msg.title.contains("Aria"))
        assertTrue(msg.body.contains("2 days"))
    }

    @Test
    fun buildMessageSendsPeriodWarmWishDuringActivePeriod() {
        val today = LocalDate.of(2026, 6, 10)
        val periods = listOf(
            PeriodRecord(
                id = "p1",
                ownerId = "u1",
                startsOn = "2026-06-09",
                endsOn = null,
                revision = 1,
                deleted = false
            )
        )
        val msg = NotificationCopyEngine.buildMessage(
            today = today,
            userName = "Maya",
            periods = periods,
            forecast = null
        )
        assertEquals(NotificationKind.PERIOD_WARM_WISH, msg.kind)
        assertTrue(msg.title.contains("Warm wishes"))
    }

    @Test
    fun buildMessageSendsDailyGreetingOnRegularDays() {
        val today = LocalDate.of(2026, 6, 10)
        val msg = NotificationCopyEngine.buildMessage(
            today = today,
            userName = "Luna",
            periods = emptyList(),
            forecast = null
        )
        assertEquals(NotificationKind.DAILY_GREETING, msg.kind)
        assertEquals("Good morning, Luna", msg.title)
    }

    @Test
    fun wellnessEnginePrioritizesMatchingCyclePhaseTips() {
        val tips = WellnessEngine.prioritizedTips(WellnessEngine.defaultFeed, CyclePhase.CONFIRMED_PERIOD)
        assertTrue(tips.isNotEmpty())
        assertEquals("period", tips.first().phase)
    }
}
