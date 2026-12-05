package com.lunara.tracker.model

import kotlinx.serialization.Serializable

@Serializable
enum class FlowLevel(val label: String) {
    NONE("None"),
    SPOTTING("Spotting"),
    LIGHT("Light"),
    MEDIUM("Medium"),
    HEAVY("Heavy");

    val isPeriodFlow: Boolean
        get() = this == LIGHT || this == MEDIUM || this == HEAVY
}

@Serializable
enum class Mood(val label: String) {
    CALM("Calm"),
    HAPPY("Happy"),
    ENERGIZED("Energized"),
    SENSITIVE("Sensitive"),
    LOW("Low"),
    ANXIOUS("Anxious")
}

@Serializable
enum class Symptom(val label: String) {
    CRAMPS("Cramps"),
    HEADACHE("Headache"),
    FATIGUE("Fatigue"),
    BLOATING("Bloating"),
    BACKACHE("Backache"),
    TENDER_BREASTS("Tender breasts"),
    MOOD_SWINGS("Mood swings"),
    CLEAR_SKIN("Clear skin")
}

@Serializable
data class DailyLog(
    val dateIso: String,
    val flow: FlowLevel = FlowLevel.NONE,
    val symptoms: List<Symptom> = emptyList(),
    val mood: Mood? = null,
    val note: String = ""
) {
    val isEmpty: Boolean
        get() = flow == FlowLevel.NONE && symptoms.isEmpty() && mood == null && note.isBlank()
}

@Serializable
data class CycleSettings(
    val defaultCycleLengthDays: Int = 28,
    val defaultPeriodLengthDays: Int = 5,
    val displayName: String = "My Cycle"
) {
    fun sanitized(): CycleSettings = copy(
        defaultCycleLengthDays = defaultCycleLengthDays.coerceIn(21, 45),
        defaultPeriodLengthDays = defaultPeriodLengthDays.coerceIn(2, 10),
        displayName = displayName.trim().ifBlank { "My Cycle" }.take(32)
    )
}

@Serializable
data class PartnerShareOptions(
    val shareNextPeriod: Boolean = true,
    val shareFertileWindow: Boolean = true,
    val shareSymptomsSummary: Boolean = false
)

@Serializable
data class PartnerSnapshot(
    val version: Int = 1,
    val senderName: String,
    val generatedDateIso: String,
    val phaseName: String,
    val cycleDay: Int? = null,
    val averageCycleLength: Int = 28,
    val nextPeriodStartIso: String? = null,
    val nextPeriodEndIso: String? = null,
    val fertileStartIso: String? = null,
    val fertileEndIso: String? = null,
    val recentSymptomsSummary: String? = null
)

@Serializable
data class PersistedTrackerState(
    val logs: Map<String, DailyLog> = emptyMap(),
    val settings: CycleSettings = CycleSettings(),
    val shareOptions: PartnerShareOptions = PartnerShareOptions(),
    val importedPartnerSnapshot: PartnerSnapshot? = null
)
