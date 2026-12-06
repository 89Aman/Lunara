package com.lunara.tracker.notifications

import com.lunara.tracker.model.OwnerForecast
import com.lunara.tracker.model.PeriodRecord
import java.time.LocalDate

enum class NotificationKind {
    TWO_DAY_REMINDER,
    PERIOD_WARM_WISH,
    DAILY_GREETING
}

data class DailyNotificationMessage(
    val kind: NotificationKind,
    val title: String,
    val body: String
)

object NotificationCopyEngine {

    private val periodWarmWishes = listOf(
        "Be extra gentle with yourself today. Warm tea, soft rest, and slow moments come first.",
        "Sending you warmth today. Take a deep breath, hydrate well, and move at your own pace.",
        "Your body is working hard today. Give yourself permission to rest and stay cozy.",
        "Warm wishes for a calm day. Keep a heating pad or comforting snack close by.",
        "Soft reminder: you are doing enough. Lean into comfort and quiet care today."
    )

    private val dailyGreetings = listOf(
        "Take a calm breath and check your cycle rhythm and daily horoscope in Lunara.",
        "Wishing you a steady, peaceful day. Your daily horoscope and caring tips are ready.",
        "A gentle check-in for your day — see your cycle phase and wellness notes in Lunara.",
        "May today feel light and grounded. Open Lunara for your daily cosmic guidance."
    )

    fun buildMessage(
        today: LocalDate,
        userName: String,
        periods: List<PeriodRecord>,
        forecast: OwnerForecast?,
        allowPeriodReminder: Boolean = true,
        irregularMode: Boolean = false
    ): DailyNotificationMessage {
        val cleanName = userName.trim().substringBefore(" ")
        val greetingPrefix = if (cleanName.isNotEmpty()) "Good morning, $cleanName" else "Good morning"

        val predictedStart = forecast?.predictedStartOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (!irregularMode && allowPeriodReminder && predictedStart != null && predictedStart == today.plusDays(2)) {
            val title = if (cleanName.isNotEmpty()) "$cleanName, your period is 2 days away" else "Period reminder: 2 days away"
            return DailyNotificationMessage(
                kind = NotificationKind.TWO_DAY_REMINDER,
                title = title,
                body = "Your next period is estimated to start in 2 days ($predictedStart). Keep essentials and warm comfort ready."
            )
        }

        val activePeriod = periods.any { record ->
            if (record.deleted) return@any false
            val start = runCatching { LocalDate.parse(record.startsOn) }.getOrNull() ?: return@any false
            val end = record.endsOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            if (end != null) {
                !today.isBefore(start) && !today.isAfter(end)
            } else {
                !today.isBefore(start) && !today.isAfter(start.plusDays(6))
            }
        }

        if (activePeriod) {
            val wish = periodWarmWishes[today.dayOfYear % periodWarmWishes.size]
            val title = if (cleanName.isNotEmpty()) "Warm wishes, $cleanName" else "Warm wishes from Lunara"
            return DailyNotificationMessage(
                kind = NotificationKind.PERIOD_WARM_WISH,
                title = title,
                body = wish
            )
        }

        val body = dailyGreetings[today.dayOfYear % dailyGreetings.size]
        return DailyNotificationMessage(
            kind = NotificationKind.DAILY_GREETING,
            title = greetingPrefix,
            body = body
        )
    }
}
