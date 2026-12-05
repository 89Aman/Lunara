package com.lunara.tracker.domain

import com.lunara.tracker.model.CycleSettings
import com.lunara.tracker.model.DailyLog
import com.lunara.tracker.model.PartnerShareOptions
import com.lunara.tracker.model.PartnerSnapshot
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.Base64

object PartnerShareCodec {
    private const val PREFIX = "LUNARA1:"
    private const val MAX_CODE_LENGTH = 4096

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun createSnapshot(
        forecast: CycleForecast,
        logs: Map<LocalDate, DailyLog>,
        settings: CycleSettings,
        options: PartnerShareOptions,
        today: LocalDate
    ): PartnerSnapshot {
        val recentSymptomsSummary = if (options.shareSymptomsSummary) {
            val recentLogs = logs.entries
                .filter { !it.key.isBefore(today.minusDays(7)) && !it.key.isAfter(today) }
                .sortedByDescending { it.key }

            val topSymptoms = recentLogs
                .flatMap { it.value.symptoms }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .take(3)
                .map { it.key.label }

            val latestMood = recentLogs.firstOrNull { it.value.mood != null }?.value?.mood?.label
            buildList {
                if (latestMood != null) add("Mood: $latestMood")
                if (topSymptoms.isNotEmpty()) add("Recent: ${topSymptoms.joinToString(", ")}")
            }.joinToString(" • ").ifBlank { "No symptoms logged in the past 7 days" }
        } else {
            null
        }

        return PartnerSnapshot(
            version = 1,
            senderName = settings.sanitized().displayName,
            generatedDateIso = today.toString(),
            phaseName = forecast.currentPhase.label,
            cycleDay = forecast.currentCycleDay,
            averageCycleLength = forecast.averageCycleLength,
            nextPeriodStartIso = if (options.shareNextPeriod) {
                forecast.nextPeriodWindow?.start?.toString()
            } else {
                null
            },
            nextPeriodEndIso = if (options.shareNextPeriod) {
                forecast.nextPeriodWindow?.end?.toString()
            } else {
                null
            },
            fertileStartIso = if (options.shareFertileWindow) {
                forecast.fertileWindow?.start?.toString()
            } else {
                null
            },
            fertileEndIso = if (options.shareFertileWindow) {
                forecast.fertileWindow?.end?.toString()
            } else {
                null
            },
            recentSymptomsSummary = recentSymptomsSummary
        )
    }

    fun encode(snapshot: PartnerSnapshot): String {
        val payload = json.encodeToString(snapshot).toByteArray(StandardCharsets.UTF_8)
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(payload)
        return PREFIX + encoded
    }

    fun decode(rawCode: String): Result<PartnerSnapshot> {
        val trimmed = rawCode.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a Lunara share code."))
        }
        if (trimmed.length > MAX_CODE_LENGTH) {
            return Result.failure(IllegalArgumentException("Share code is too long."))
        }
        if (!trimmed.startsWith(PREFIX)) {
            return Result.failure(IllegalArgumentException("Code must start with $PREFIX"))
        }
        val encoded = trimmed.removePrefix(PREFIX)
        return runCatching {
            val decodedBytes = Base64.getUrlDecoder().decode(encoded)
            val jsonText = String(decodedBytes, StandardCharsets.UTF_8)
            val snapshot = json.decodeFromString<PartnerSnapshot>(jsonText)
            require(snapshot.version == 1) { "Unsupported share code version." }
            require(snapshot.senderName.isNotBlank()) { "Share code is missing sender name." }
            snapshot.copy(senderName = snapshot.senderName.trim().take(32))
        }
    }

    fun sampleSnapshot(today: LocalDate): PartnerSnapshot = PartnerSnapshot(
        version = 1,
        senderName = "Alex (Demo)",
        generatedDateIso = today.toString(),
        phaseName = CyclePhase.LUTEAL.label,
        cycleDay = 22,
        averageCycleLength = 28,
        nextPeriodStartIso = today.plusDays(6).toString(),
        nextPeriodEndIso = today.plusDays(10).toString(),
        fertileStartIso = today.minusDays(8).toString(),
        fertileEndIso = today.minusDays(2).toString(),
        recentSymptomsSummary = "Mood: Calm • Recent: Fatigue, Cramps"
    )
}
