package com.lunara.tracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lunara.tracker.model.CycleSettings
import com.lunara.tracker.ui.theme.LunaraColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CycleSettingsSheet(
    settings: CycleSettings,
    onDismiss: () -> Unit,
    onSave: (CycleSettings) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var displayName by remember(settings) { mutableStateOf(settings.displayName) }
    var cycleLength by remember(settings) { mutableIntStateOf(settings.defaultCycleLengthDays) }
    var periodLength by remember(settings) { mutableIntStateOf(settings.defaultPeriodLengthDays) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LunaraColors.SurfaceWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Cycle Defaults",
                style = MaterialTheme.typography.titleLarge,
                color = LunaraColors.InkPrimary
            )

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(32) },
                label = { Text("Display Name (for Partner Snapshot)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Default Cycle Length",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "$cycleLength days",
                        style = MaterialTheme.typography.titleMedium,
                        color = LunaraColors.IndigoNight
                    )
                }
                Slider(
                    value = cycleLength.toFloat(),
                    onValueChange = { cycleLength = it.roundToInt().coerceIn(21, 45) },
                    valueRange = 21f..45f
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Default Period Length",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "$periodLength days",
                        style = MaterialTheme.typography.titleMedium,
                        color = LunaraColors.PeriodRose
                    )
                }
                Slider(
                    value = periodLength.toFloat(),
                    onValueChange = { periodLength = it.roundToInt().coerceIn(2, 10) },
                    valueRange = 2f..10f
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
                            CycleSettings(
                                defaultCycleLengthDays = cycleLength,
                                defaultPeriodLengthDays = periodLength,
                                displayName = displayName
                            ).sanitized()
                        )
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LunaraColors.IndigoNight
                    )
                ) {
                    Text("Save")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
