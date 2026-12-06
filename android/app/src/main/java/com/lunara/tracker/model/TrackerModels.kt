package com.lunara.tracker.model

import kotlinx.serialization.Serializable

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

@Serializable
data class OnboardingState(
    val completed: Boolean = false,
    val usualCycleLength: Int? = null
)

@Serializable
data class PeriodRecord(
    val id: String,
    val ownerId: String = "",
    val startsOn: String,
    val endsOn: String? = null,
    val revision: Int = 0,
    val deleted: Boolean = false
)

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

@Serializable
data class SharedView(
    val id: String,
    val forecast: PartnerForecast? = null,
    val supportRequest: String? = null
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
    val onboarding: OnboardingState = OnboardingState(),
    val periods: List<PeriodRecord> = emptyList(),
    val forecast: OwnerForecast? = null,
    val carePreferences: CarePreferences = CarePreferences()
)

@Serializable
data class OwnerBootstrap(
    val onboarding: OnboardingState,
    val periods: List<PeriodRecord> = emptyList(),
    val forecast: OwnerForecast,
    val carePreferences: CarePreferences = CarePreferences(),
    val shares: List<ShareRecord> = emptyList()
)

@Serializable
data class AppPreferences(
    val preferredCycleLength: Int = 28,
    val periodDurationDays: Int = 5,
    val showFertilityPhases: Boolean = true,
    val compactMode: Boolean = false,
    val language: String = "English"
)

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
