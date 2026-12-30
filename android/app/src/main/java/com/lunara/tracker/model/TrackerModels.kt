package com.lunara.tracker.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSeconds: Long,
    val userId: String,
    val email: String
) {
    fun isExpired(nowEpochSeconds: Long, skewSeconds: Long = 30L): Boolean =
        nowEpochSeconds + skewSeconds >= expiresAtEpochSeconds
}

@Immutable
@Serializable
data class OnboardingState(
    val completed: Boolean = false,
    val usualCycleLength: Int? = null,
    val irregularMode: Boolean = false
)

enum class FlowLevel(val code: Int, val label: String) {
    NONE(0, "None"),
    SPOTTING(1, "Spotting"),
    LIGHT(2, "Light"),
    MEDIUM(3, "Medium"),
    HEAVY(4, "Heavy");

    companion object {
        fun fromCode(code: Int): FlowLevel = entries.firstOrNull { it.code == code } ?: NONE
    }
}

enum class PainLevel(val code: Int, val label: String) {
    NONE(0, "None"),
    MILD(1, "Mild"),
    MODERATE(2, "Moderate"),
    STRONG(3, "Strong"),
    SEVERE(4, "Severe");

    companion object {
        fun fromCode(code: Int): PainLevel = entries.firstOrNull { it.code == code } ?: NONE
    }
}

enum class MoodBit(val bit: Int, val label: String) {
    CALM(0, "Calm"),
    HAPPY(1, "Happy"),
    SENSITIVE(2, "Sensitive"),
    ANXIOUS(3, "Anxious"),
    IRRITABLE(4, "Irritable"),
    LOW_ENERGY(5, "Low Energy"),
    SAD(6, "Sad"),
    FOCUSED(7, "Focused");

    val mask: Int get() = 1 shl bit

    companion object {
        fun encode(selected: Collection<MoodBit>): Int =
            selected.fold(0) { acc, item -> acc or item.mask }

        fun decode(mask: Int): List<MoodBit> =
            entries.filter { (mask and it.mask) != 0 }
    }
}

enum class SymptomBit(val bit: Int, val label: String) {
    CRAMPS(0, "Cramps"),
    HEADACHE(1, "Headache"),
    BLOATING(2, "Bloating"),
    FATIGUE(3, "Fatigue"),
    BACK_PAIN(4, "Back Pain"),
    BREAST_TENDERNESS(5, "Breast Tenderness"),
    ACNE(6, "Acne"),
    NAUSEA(7, "Nausea"),
    CRAVINGS(8, "Cravings"),
    INSOMNIA(9, "Insomnia"),
    BRAIN_FOG(10, "Brain Fog"),
    HOT_FLASHES(11, "Hot Flashes");

    val mask: Int get() = 1 shl bit

    companion object {
        fun encode(selected: Collection<SymptomBit>): Int =
            selected.fold(0) { acc, item -> acc or item.mask }

        fun decode(mask: Int): List<SymptomBit> =
            entries.filter { (mask and it.mask) != 0 }
    }
}

@Immutable
@Serializable
data class DailyLogRecord(
    val logDate: String,
    val flow: Int = 0,
    val pain: Int = 0,
    val moodMask: Int = 0,
    val symptomMask: Int = 0,
    val customTags: List<String> = emptyList(),
    val note: String? = null,
    val revision: Int = 0,
    val deleted: Boolean = false,
    val updatedAt: String? = null
) {
    val flowLevel: FlowLevel get() = FlowLevel.fromCode(flow)
    val painLevel: PainLevel get() = PainLevel.fromCode(pain)
    val moods: List<MoodBit> get() = MoodBit.decode(moodMask)
    val symptoms: List<SymptomBit> get() = SymptomBit.decode(symptomMask)
    val hasAnyData: Boolean
        get() = !deleted && (
            flow > 0 ||
                pain > 0 ||
                moodMask != 0 ||
                symptomMask != 0 ||
                customTags.isNotEmpty() ||
                !note.isNullOrBlank()
            )
}

@Serializable
data class AppLockConfig(
    val pinHash: String = "",
    val saltBase64: String = "",
    val iterations: Int = 120_000
) {
    val isConfigured: Boolean
        get() = pinHash.isNotBlank() && saltBase64.isNotBlank()
}

@Immutable
@Serializable
data class PeriodRecord(
    val id: String,
    val ownerId: String = "",
    val startsOn: String,
    val endsOn: String? = null,
    val revision: Int = 0,
    val deleted: Boolean = false
)

@Immutable
@Serializable
data class OwnerForecast(
    val status: String,
    val requiredStarts: Int? = null,
    val observedStarts: Int = 0,
    val startsNeeded: Int? = null,
    val observedIntervals: Int = 0,
    val latestStartOn: String? = null,
    val predictedStartOn: String? = null,
    val windowStartOn: String? = null,
    val windowEndOn: String? = null,
    val medianIntervalDays: Int? = null,
    val shortestIntervalDays: Int? = null,
    val longestIntervalDays: Int? = null
) {
    val isReady: Boolean get() = status == "ready" && predictedStartOn != null
}

@Immutable
@Serializable
data class PartnerForecast(
    val status: String,
    val requiredStarts: Int? = null,
    val observedStarts: Int? = null,
    val startsNeeded: Int? = null,
    val observedIntervals: Int = 0,
    val predictedStartOn: String? = null,
    val windowStartOn: String? = null,
    val windowEndOn: String? = null,
    val medianIntervalDays: Int? = null,
    val shortestIntervalDays: Int? = null,
    val longestIntervalDays: Int? = null
) {
    val isReady: Boolean get() = status == "ready" && predictedStartOn != null
}

@Immutable
@Serializable
data class ShareRecord(
    val id: String,
    val ownerId: String = "",
    val partnerId: String? = null,
    val expiresAt: String = "",
    val showWindow: Boolean = false,
    val showCare: Boolean = false,
    val supportRequest: String? = null,
    val revokedAt: String? = null
) {
    val isPending: Boolean get() = partnerId == null && revokedAt == null
    val isActive: Boolean get() = partnerId != null && revokedAt == null
}

@Immutable
@Serializable
data class CareProduct(
    val id: String,
    val name: String,
    val packSize: String,
    val category: String,
    val url: String
)

@Serializable
data class CarePreferences(
    val hiddenCategories: List<String> = emptyList()
)

@Immutable
@Serializable
data class SharedPeriodRange(
    val startsOn: String,
    val endsOn: String? = null
)

@Serializable
data class SharedView(
    val id: String,
    val forecast: PartnerForecast? = null,
    val supportRequest: String? = null,
    val periods: List<SharedPeriodRange> = emptyList(),
    val usualCycleLength: Int? = null,
    val medianCycleLength: Int? = null,
    val irregularMode: Boolean = false
)

@Serializable
data class SharedCare(
    val active: Boolean = false,
    val products: List<CareProduct> = emptyList()
)

@Serializable
data class ExportInfo(
    val bucket: String,
    val objectPath: String,
    val expiresAt: String
)

/**
 * Account-scoped owner cache persisted locally. Never stores partner data.
 */
@Serializable
data class OwnerCacheState(
    val userId: String = "",
    val syncVersion: Long = 0L,
    val onboarding: OnboardingState = OnboardingState(),
    val periods: List<PeriodRecord> = emptyList(),
    val dailyLogs: List<DailyLogRecord> = emptyList(),
    val forecast: OwnerForecast? = null,
    val carePreferences: CarePreferences = CarePreferences()
)

@Serializable
data class OwnerBootstrap(
    val syncVersion: Long = 0L,
    val onboarding: OnboardingState,
    val periods: List<PeriodRecord> = emptyList(),
    val dailyLogs: List<DailyLogRecord> = emptyList(),
    val forecast: OwnerForecast,
    val carePreferences: CarePreferences = CarePreferences(),
    val shares: List<ShareRecord> = emptyList()
)

@Immutable
@Serializable
data class AppPreferences(
    val preferredCycleLength: Int = 28,
    val periodDurationDays: Int = 5,
    val showFertilityPhases: Boolean = true,
    val compactMode: Boolean = false,
    val language: String = "English",
    val notificationsEnabled: Boolean = true,
    val periodReminderEnabled: Boolean = true,
    val dailyGreetingHour: Int = 9,
    val launchChimeEnabled: Boolean = true,
    val shakeToFeedbackEnabled: Boolean = true,
    val irregularMode: Boolean = false,
    val appLockEnabled: Boolean = false,
    val biometricsEnabled: Boolean = false,
    val experimentalMode: Boolean = false,
    val lumiShareCycleData: Boolean = true
)

@Immutable
@Serializable
data class WellnessTip(
    val id: String,
    val phase: String,
    val title: String,
    val body: String,
    val tag: String
)

@Immutable
@Serializable
data class WellnessArticle(
    val id: String,
    val title: String,
    val summary: String,
    val source: String,
    val category: String,
    val url: String,
    val imageUrl: String = "",
    val readTimeMinutes: Int = 3
)

@Immutable
@Serializable
data class LumiChatMessage(
    val id: String,
    val role: String,
    val content: String,
    val createdAt: String = "",
    val isSafetyAlert: Boolean = false
)

@Serializable
data class LumiCycleContext(
    val phase: String? = null,
    val cycleDay: Int? = null,
    val delayedDays: Int? = null,
    val usualCycleLength: Int? = null,
    val irregularMode: Boolean? = null,
    val personalType: String? = null,
    val zodiacSign: String? = null
)

@Serializable
data class LumiChatSession(
    val sessionId: String,
    val expiresAt: String = "",
    val createdAt: String = "",
    val maxTurns: Int = 10
)

@Serializable
data class LumiRedFlag(
    val triggered: Boolean = false,
    val categories: List<String> = emptyList(),
    val guidance: String? = null
)

@Serializable
data class LumiChatResponse(
    val sessionId: String,
    val reply: String,
    val provider: String = "",
    val model: String = "",
    val turnCount: Int = 0,
    val redFlag: LumiRedFlag? = null,
    val safetyAlert: Boolean = redFlag?.triggered == true,
    val disclaimer: String? = null
)

@Serializable
data class LumiChatHealth(
    val available: Boolean = false,
    val activeProvider: String? = null,
    val status: String = "unavailable",
    val configuredProviders: List<String> = emptyList()
)

@Serializable
data class WellnessFeed(
    val tips: List<WellnessTip> = emptyList(),
    val articles: List<WellnessArticle> = emptyList(),
    val suggestions: List<String> = emptyList()
)

@Serializable
data class FeedbackReceipt(
    val id: String,
    val bucket: String = "feedback",
    val receivedAt: String = "",
    val hasScreenshot: Boolean = false
)

@Immutable
@Serializable
data class UserProfile(
    val name: String = "",
    val birthdayIso: String = "",
    val birthLocation: String = "",
    val email: String = "",
    val language: String = "English",
    val personalTypeTitle: String = "",
    val quizAnswers: List<Int> = emptyList(),
    val role: String = "owner"
)

@Serializable
data class CachedHoroscope(
    val dateIso: String,
    val sign: String,
    val text: String
)
