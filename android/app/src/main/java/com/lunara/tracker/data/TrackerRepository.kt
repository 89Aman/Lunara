package com.lunara.tracker.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lunara.tracker.model.CycleSettings
import com.lunara.tracker.model.DailyLog
import com.lunara.tracker.model.PartnerShareOptions
import com.lunara.tracker.model.PartnerSnapshot
import com.lunara.tracker.model.PersistedTrackerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.trackerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lunara_tracker_store"
)

class TrackerRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val stateKey = stringPreferencesKey("tracker_state_json_v1")

    val stateFlow: Flow<PersistedTrackerState> = context.trackerDataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            val raw = prefs[stateKey] ?: return@map PersistedTrackerState()
            runCatching { json.decodeFromString<PersistedTrackerState>(raw) }
                .getOrElse { PersistedTrackerState() }
        }

    suspend fun saveLog(log: DailyLog) {
        updateState { current ->
            val updatedLogs = current.logs.toMutableMap()
            if (log.isEmpty) {
                updatedLogs.remove(log.dateIso)
            } else {
                updatedLogs[log.dateIso] = log.copy(note = log.note.trim())
            }
            current.copy(logs = updatedLogs)
        }
    }

    suspend fun deleteLog(dateIso: String) {
        updateState { current ->
            if (!current.logs.containsKey(dateIso)) return@updateState current
            val updatedLogs = current.logs.toMutableMap()
            updatedLogs.remove(dateIso)
            current.copy(logs = updatedLogs)
        }
    }

    suspend fun updateSettings(settings: CycleSettings) {
        val sanitized = settings.sanitized()
        updateState { current ->
            current.copy(settings = sanitized)
        }
    }

    suspend fun updateShareOptions(options: PartnerShareOptions) {
        updateState { current ->
            current.copy(shareOptions = options)
        }
    }

    suspend fun saveImportedPartnerSnapshot(snapshot: PartnerSnapshot?) {
        updateState { current ->
            current.copy(importedPartnerSnapshot = snapshot)
        }
    }

    private suspend fun updateState(
        transform: (PersistedTrackerState) -> PersistedTrackerState
    ) {
        context.trackerDataStore.edit { prefs ->
            val current = prefs[stateKey]?.let { raw ->
                runCatching { json.decodeFromString<PersistedTrackerState>(raw) }.getOrNull()
            } ?: PersistedTrackerState()
            val updated = transform(current)
            prefs[stateKey] = json.encodeToString(updated)
        }
    }
}
