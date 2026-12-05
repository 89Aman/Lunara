package com.lunara.tracker.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lunara.tracker.data.TrackerRepository
import com.lunara.tracker.domain.CycleForecast
import com.lunara.tracker.domain.CycleForecastEngine
import com.lunara.tracker.domain.PartnerShareCodec
import com.lunara.tracker.model.CycleSettings
import com.lunara.tracker.model.DailyLog
import com.lunara.tracker.model.FlowLevel
import com.lunara.tracker.model.PartnerShareOptions
import com.lunara.tracker.model.PartnerSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TrackerUiState(
    val today: LocalDate = LocalDate.now(),
    val logs: Map<LocalDate, DailyLog> = emptyMap(),
    val settings: CycleSettings = CycleSettings(),
    val forecast: CycleForecast = CycleForecastEngine.compute(emptyMap(), CycleSettings(), LocalDate.now()),
    val shareOptions: PartnerShareOptions = PartnerShareOptions(),
    val generatedShareCode: String = "",
    val importedPartnerSnapshot: PartnerSnapshot? = null,
    val partnerImportError: String? = null
)

class TrackerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = TrackerRepository(application.applicationContext)
    private val partnerImportError = MutableStateFlow<String?>(null)

    val uiState: StateFlow<TrackerUiState> = combine(
        repository.stateFlow,
        partnerImportError
    ) { persisted, importError ->
        val today = LocalDate.now()
        val parsedLogs = buildMap<LocalDate, DailyLog> {
            persisted.logs.forEach { (dateIso, log) ->
                runCatching { LocalDate.parse(dateIso) }.getOrNull()?.let { date ->
                    put(date, log)
                }
            }
        }
        val forecast = CycleForecastEngine.compute(
            logs = parsedLogs,
            settings = persisted.settings,
            today = today
        )
        val outgoingSnapshot = PartnerShareCodec.createSnapshot(
            forecast = forecast,
            logs = parsedLogs,
            settings = persisted.settings,
            options = persisted.shareOptions,
            today = today
        )
        TrackerUiState(
            today = today,
            logs = parsedLogs,
            settings = persisted.settings,
            forecast = forecast,
            shareOptions = persisted.shareOptions,
            generatedShareCode = PartnerShareCodec.encode(outgoingSnapshot),
            importedPartnerSnapshot = persisted.importedPartnerSnapshot,
            partnerImportError = importError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TrackerUiState()
    )

    fun saveLog(log: DailyLog) {
        viewModelScope.launch {
            repository.saveLog(log)
        }
    }

    fun deleteLog(date: LocalDate) {
        viewModelScope.launch {
            repository.deleteLog(date.toString())
        }
    }

    fun togglePeriodToday() {
        val state = uiState.value
        val today = state.today
        val existing = state.logs[today]
        val nextFlow = if (existing?.flow?.isPeriodFlow == true) {
            FlowLevel.NONE
        } else {
            FlowLevel.MEDIUM
        }
        val updated = (existing ?: DailyLog(dateIso = today.toString())).copy(flow = nextFlow)
        saveLog(updated)
    }

    fun updateSettings(settings: CycleSettings) {
        viewModelScope.launch {
            repository.updateSettings(settings)
        }
    }

    fun updateShareOptions(options: PartnerShareOptions) {
        viewModelScope.launch {
            repository.updateShareOptions(options)
        }
    }

    fun importPartnerCode(rawCode: String) {
        PartnerShareCodec.decode(rawCode)
            .onSuccess { snapshot ->
                partnerImportError.value = null
                viewModelScope.launch {
                    repository.saveImportedPartnerSnapshot(snapshot)
                }
            }
            .onFailure { error ->
                partnerImportError.value = error.message ?: "Invalid share code."
            }
    }

    fun loadDemoPartnerSnapshot() {
        partnerImportError.value = null
        val demo = PartnerShareCodec.sampleSnapshot(LocalDate.now())
        viewModelScope.launch {
            repository.saveImportedPartnerSnapshot(demo)
        }
    }

    fun clearPartnerSnapshot() {
        partnerImportError.value = null
        viewModelScope.launch {
            repository.saveImportedPartnerSnapshot(null)
        }
    }

    fun dismissPartnerError() {
        partnerImportError.value = null
    }
}
