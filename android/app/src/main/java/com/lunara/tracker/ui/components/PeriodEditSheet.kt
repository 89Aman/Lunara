package com.lunara.tracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lunara.tracker.model.PeriodRecord
import com.lunara.tracker.ui.theme.LunaraColors
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeriodEditSheet(
    existingPeriod: PeriodRecord?,
    initialStartDate: LocalDate,
    onDismiss: () -> Unit,
    onSave: (id: String, startsOn: String, endsOn: String?, expectedRevision: Int) -> Unit,
    onDelete: ((PeriodRecord) -> Unit)? = null
) {
    var startInput by rememberSaveable {
        mutableStateOf(existingPeriod?.startsOn ?: initialStartDate.toString())
    }
    var endInput by rememberSaveable {
        mutableStateOf(existingPeriod?.endsOn ?: "")
    }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LunaraColors.SurfaceWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (existingPeriod == null) "Log confirmed period" else "Edit confirmed period",
                style = MaterialTheme.typography.titleLarge,
                color = LunaraColors.InkPrimary
            )

            OutlinedTextField(
                value = startInput,
                onValueChange = { startInput = it; validationError = null },
                label = { Text("Start date (YYYY-MM-DD)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = endInput,
                onValueChange = { endInput = it; validationError = null },
                label = { Text("End date (optional, YYYY-MM-DD)") },
                placeholder = { Text("Leave blank if ongoing") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (validationError != null) {
                Text(
                    text = validationError!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.PeriodRose
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (existingPeriod != null && onDelete != null) {
                    OutlinedButton(
                        onClick = { onDelete(existingPeriod) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, LunaraColors.PeriodRose)
                    ) {
                        Text("Delete", color = LunaraColors.PeriodRose)
                    }
                }
                Button(
                    onClick = {
                        val trimmedStart = startInput.trim()
                        val parsedStart = runCatching { LocalDate.parse(trimmedStart) }.getOrNull()
                        if (parsedStart == null) {
                            validationError = "Enter a valid start date in YYYY-MM-DD format."
                            return@Button
                        }
                        val trimmedEnd = endInput.trim().takeIf { it.isNotEmpty() }
                        if (trimmedEnd != null) {
                            val parsedEnd = runCatching { LocalDate.parse(trimmedEnd) }.getOrNull()
                            if (parsedEnd == null) {
                                validationError = "Enter a valid end date in YYYY-MM-DD format."
                                return@Button
                            }
                            if (parsedEnd.isBefore(parsedStart)) {
                                validationError = "End date must be on or after the start date."
                                return@Button
                            }
                        }
                        onSave(
                            existingPeriod?.id ?: UUID.randomUUID().toString(),
                            trimmedStart,
                            trimmedEnd,
                            existingPeriod?.revision ?: 0
                        )
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(22.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                ) {
                    Text("Save")
                }
            }
        }
    }
}
