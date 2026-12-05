package com.lunara.tracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lunara.tracker.model.DailyLog
import com.lunara.tracker.model.FlowLevel
import com.lunara.tracker.model.Mood
import com.lunara.tracker.model.Symptom
import com.lunara.tracker.ui.theme.LunaraColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SheetDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DayLogSheet(
    date: LocalDate,
    existingLog: DailyLog?,
    onDismiss: () -> Unit,
    onSave: (DailyLog) -> Unit,
    onDelete: (LocalDate) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedFlow by remember(date, existingLog) {
        mutableStateOf(existingLog?.flow ?: FlowLevel.NONE)
    }
    var selectedMood by remember(date, existingLog) {
        mutableStateOf(existingLog?.mood)
    }
    var selectedSymptoms by remember(date, existingLog) {
        mutableStateOf(existingLog?.symptoms?.toSet() ?: emptySet())
    }
    var note by remember(date, existingLog) {
        mutableStateOf(existingLog?.note ?: "")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LunaraColors.SurfaceWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (existingLog != null) "Edit Daily Log" else "Log Date",
                        style = MaterialTheme.typography.titleLarge,
                        color = LunaraColors.InkPrimary
                    )
                    Text(
                        text = date.format(SheetDateFormatter),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LunaraColors.InkSecondary
                    )
                }
                if (existingLog != null) {
                    TextButton(
                        onClick = { onDelete(date) },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = LunaraColors.PeriodRose
                        )
                    ) {
                        Text("Delete")
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Period Flow",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FlowLevel.entries.forEach { flow ->
                        val selected = selectedFlow == flow
                        FilterChip(
                            selected = selected,
                            onClick = { selectedFlow = flow },
                            label = { Text(flow.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (flow.isPeriodFlow) {
                                    LunaraColors.PeriodRoseTint
                                } else {
                                    LunaraColors.IndigoTint
                                },
                                selectedLabelColor = if (flow.isPeriodFlow) {
                                    LunaraColors.PeriodRose
                                } else {
                                    LunaraColors.IndigoDeep
                                }
                            )
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Mood",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Mood.entries.forEach { mood ->
                        val selected = selectedMood == mood
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedMood = if (selected) null else mood
                            },
                            label = { Text(mood.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LunaraColors.IndigoTint,
                                selectedLabelColor = LunaraColors.IndigoDeep
                            )
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Symptoms",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Symptom.entries.forEach { symptom ->
                        val selected = symptom in selectedSymptoms
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedSymptoms = if (selected) {
                                    selectedSymptoms - symptom
                                } else {
                                    selectedSymptoms + symptom
                                }
                            },
                            label = { Text(symptom.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LunaraColors.FertileTealTint,
                                selectedLabelColor = LunaraColors.FertileTeal
                            )
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Note",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(300) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Add a private note for this day") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSave(
                            DailyLog(
                                dateIso = date.toString(),
                                flow = selectedFlow,
                                symptoms = Symptom.entries.filter { it in selectedSymptoms },
                                mood = selectedMood,
                                note = note.trim()
                            )
                        )
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LunaraColors.IndigoNight
                    )
                ) {
                    Text("Save Log")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
