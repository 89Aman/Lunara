package com.lunara.tracker.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lunara.tracker.MainActivity
import com.lunara.tracker.R
import com.lunara.tracker.data.LunaraErrorReporter
import com.lunara.tracker.data.SessionStore
import com.lunara.tracker.domain.CycleForecastEngine
import kotlinx.coroutines.flow.firstOrNull
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

object LunaraNotificationScheduler {
    const val CHANNEL_DAILY_CARE = "lunara_daily_care"
    const val CHANNEL_PERIOD_REMINDER = "lunara_period_reminders"
    private const val DAILY_WORK_NAME = "lunara_daily_greeting_work"
    private const val TWO_DAY_WORK_NAME = "lunara_two_day_reminder_work"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val dailyChannel = NotificationChannel(
                CHANNEL_DAILY_CARE,
                "Daily Greetings & Period Wishes",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily warm greetings and comforting wishes during your period."
            }
            val reminderChannel = NotificationChannel(
                CHANNEL_PERIOD_REMINDER,
                "Period Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Reminders 2 days before your predicted period starts."
            }
            manager.createNotificationChannel(dailyChannel)
            manager.createNotificationChannel(reminderChannel)
        }
    }

    fun syncSchedules(
        context: Context,
        enabled: Boolean,
        reminderEnabled: Boolean,
        hourOfDay: Int,
        predictedStartIso: String?,
        irregularMode: Boolean = false
    ) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(DAILY_WORK_NAME)
            workManager.cancelUniqueWork(TWO_DAY_WORK_NAME)
            return
        }

        ensureChannels(context)

        val safeHour = hourOfDay.coerceIn(6, 22)
        val now = LocalDateTime.now()
        var nextDaily = now.toLocalDate().atTime(LocalTime.of(safeHour, 0))
        if (!nextDaily.isAfter(now.plusMinutes(1))) {
            nextDaily = nextDaily.plusDays(1)
        }
        val initialDelayMs = Duration.between(now, nextDaily).toMillis().coerceAtLeast(60_000L)

        val dailyRequest = PeriodicWorkRequestBuilder<DailyGreetingWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
            .build()

        workManager.enqueueUniquePeriodicWork(
            DAILY_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            dailyRequest
        )

        if (irregularMode || !reminderEnabled || predictedStartIso.isNullOrBlank()) {
            workManager.cancelUniqueWork(TWO_DAY_WORK_NAME)
            return
        }

        val predicted = runCatching { LocalDate.parse(predictedStartIso) }.getOrNull()
        if (predicted == null) {
            workManager.cancelUniqueWork(TWO_DAY_WORK_NAME)
            return
        }

        val targetDateTime = predicted.minusDays(2).atTime(LocalTime.of(safeHour, 0))
        val delayMs = Duration.between(now, targetDateTime).toMillis()
        if (delayMs > 0L) {
            val reminderRequest = OneTimeWorkRequestBuilder<DailyGreetingWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .build()
            workManager.enqueueUniqueWork(
                TWO_DAY_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                reminderRequest
            )
        } else {
            workManager.cancelUniqueWork(TWO_DAY_WORK_NAME)
        }
    }
}

class DailyGreetingWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            doWorkInternal()
        } catch (err: Throwable) {
            LunaraErrorReporter.reportException("daily_greeting_worker", err)
            Result.failure()
        }
    }

    private suspend fun doWorkInternal(): Result {
        val store = SessionStore(applicationContext)
        val prefs = store.readAppPreferences()
        if (!prefs.notificationsEnabled) {
            return Result.success()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                return Result.success()
            }
        }

        LunaraNotificationScheduler.ensureChannels(applicationContext)

        val profile = store.readUserProfile()
        val cache = store.ownerCacheFlow.firstOrNull()
        val periods = cache?.periods ?: emptyList()
        val forecast = cache?.forecast ?: CycleForecastEngine.compute(
            periods = periods,
            usualCycleLength = prefs.preferredCycleLength
        )

        val irregularMode = prefs.irregularMode || (cache?.onboarding?.irregularMode == true)
        val message = NotificationCopyEngine.buildMessage(
            today = LocalDate.now(),
            userName = profile.name,
            periods = periods,
            forecast = forecast,
            allowPeriodReminder = prefs.periodReminderEnabled,
            irregularMode = irregularMode
        )

        val channelId = if (message.kind == NotificationKind.TWO_DAY_REMINDER) {
            LunaraNotificationScheduler.CHANNEL_PERIOD_REMINDER
        } else {
            LunaraNotificationScheduler.CHANNEL_DAILY_CARE
        }

        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            message.kind.ordinal,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(message.title)
            .setContentText(message.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.body))
            .setPriority(
                if (message.kind == NotificationKind.TWO_DAY_REMINDER) {
                    NotificationCompat.PRIORITY_HIGH
                } else {
                    NotificationCompat.PRIORITY_DEFAULT
                }
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(
                1000 + message.kind.ordinal,
                notification
            )
        }

        return Result.success()
    }
}
