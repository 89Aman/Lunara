package com.lunara.tracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lunara.tracker.model.AppPreferences
import com.lunara.tracker.model.ExportInfo
import com.lunara.tracker.ui.theme.LunaraColors

private val SupportedLanguages = listOf("English", "Hindi", "Spanish")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
    email: String,
    usualCycleLength: Int?,
    exportLoading: Boolean,
    lastExport: ExportInfo?,
    requiresReauthForDeletion: Boolean,
    onDismiss: () -> Unit,
    onCreateExport: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    appPreferences: AppPreferences = AppPreferences(),
    onUpdatePreferences: (AppPreferences) -> Unit = {},
    onOpenCosmos: () -> Unit = {}
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LunaraColors.SurfaceWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Settings & Customization",
                style = MaterialTheme.typography.titleLarge,
                color = LunaraColors.InkPrimary
            )

            Surface(
                color = LunaraColors.IndigoTint,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Cosmic Profile & Horoscope",
                            style = MaterialTheme.typography.titleMedium,
                            color = LunaraColors.IndigoDeep
                        )
                        Text(
                            text = "View your personal type and daily reading",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LunaraColors.InkSecondary
                        )
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenCosmos()
                        },
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(16.dp)
                        )
                        Text("Open")
                    }
                }
            }

            Surface(
                color = LunaraColors.SurfaceSubtle,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Cycle & Calendar Preferences",
                        style = MaterialTheme.typography.titleMedium,
                        color = LunaraColors.InkPrimary
                    )

                    StepperRow(
                        label = "Usual cycle length",
                        valueText = "${appPreferences.preferredCycleLength} days",
                        canDecrement = appPreferences.preferredCycleLength > 15,
                        canIncrement = appPreferences.preferredCycleLength < 90,
                        onDecrement = {
                            onUpdatePreferences(
                                appPreferences.copy(
                                    preferredCycleLength = (appPreferences.preferredCycleLength - 1).coerceIn(15, 90)
                                )
                            )
                        },
                        onIncrement = {
                            onUpdatePreferences(
                                appPreferences.copy(
                                    preferredCycleLength = (appPreferences.preferredCycleLength + 1).coerceIn(15, 90)
                                )
                            )
                        }
                    )

                    StepperRow(
                        label = "Period duration",
                        valueText = "${appPreferences.periodDurationDays} days",
                        canDecrement = appPreferences.periodDurationDays > 1,
                        canIncrement = appPreferences.periodDurationDays < 14,
                        onDecrement = {
                            onUpdatePreferences(
                                appPreferences.copy(
                                    periodDurationDays = (appPreferences.periodDurationDays - 1).coerceIn(1, 14)
                                )
                            )
                        },
                        onIncrement = {
                            onUpdatePreferences(
                                appPreferences.copy(
                                    periodDurationDays = (appPreferences.periodDurationDays + 1).coerceIn(1, 14)
                                )
                            )
                        }
                    )

                    PreferenceToggleRow(
                        title = "Show fertility & ovulation phases",
                        subtitle = "Display high pregnancy chance days on Calendar",
                        checked = appPreferences.showFertilityPhases,
                        onCheckedChange = { checked ->
                            onUpdatePreferences(appPreferences.copy(showFertilityPhases = checked))
                        }
                    )

                    PreferenceToggleRow(
                        title = "Compact layout",
                        subtitle = "Tighter spacing on Calendar cards",
                        checked = appPreferences.compactMode,
                        onCheckedChange = { checked ->
                            onUpdatePreferences(appPreferences.copy(compactMode = checked))
                        }
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Language",
                            style = MaterialTheme.typography.labelLarge,
                            color = LunaraColors.InkPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SupportedLanguages.forEach { language ->
                                val selected = appPreferences.language.equals(language, ignoreCase = true)
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        onUpdatePreferences(appPreferences.copy(language = language))
                                    },
                                    label = { Text(language) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LunaraColors.IndigoNight,
                                        selectedLabelColor = Color.White,
                                        containerColor = LunaraColors.SurfaceWhite,
                                        labelColor = LunaraColors.InkPrimary
                                    )
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = LunaraColors.OutlineSoft)

            Text(
                text = "Account & Data Control",
                style = MaterialTheme.typography.titleMedium,
                color = LunaraColors.InkPrimary
            )

            Surface(
                color = LunaraColors.SurfaceSubtle,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Signed in as",
                        style = MaterialTheme.typography.labelMedium,
                        color = LunaraColors.InkSecondary
                    )
                    Text(
                        text = email,
                        style = MaterialTheme.typography.titleMedium,
                        color = LunaraColors.InkPrimary
                    )
                    if (usualCycleLength != null) {
                        Text(
                            text = "Stated usual cycle length: $usualCycleLength days",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LunaraColors.InkSecondary
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onCreateExport,
                enabled = !exportLoading,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, LunaraColors.IndigoNight)
            ) {
                Text(
                    text = if (exportLoading) "Creating JSON export..." else "Create 24-hour JSON export",
                    color = LunaraColors.IndigoNight
                )
            }

            if (lastExport != null) {
                Surface(
                    color = LunaraColors.CareSageTint,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Private export ready (${lastExport.bucket})",
                            style = MaterialTheme.typography.labelLarge,
                            color = LunaraColors.CareSage
                        )
                        Text(
                            text = "Path: ${lastExport.objectPath}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LunaraColors.InkPrimary
                        )
                        Text(
                            text = "Expires: ${lastExport.expiresAt}. Any downloaded copy stays under your control.",
                            style = MaterialTheme.typography.labelMedium,
                            color = LunaraColors.InkSecondary
                        )
                    }
                }
            }

            HorizontalDivider(color = LunaraColors.OutlineSoft)

            Button(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
            ) {
                Text("Sign Out")
            }

            if (requiresReauthForDeletion) {
                Text(
                    text = "Fresh verification is required to delete your account. Sign out and sign in with a new email code first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.PeriodRose
                )
            }

            OutlinedButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, LunaraColors.PeriodRose)
            ) {
                Text("Delete Account & Data", color = LunaraColors.PeriodRose)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete account permanently?") },
            text = {
                Text(
                    "This revokes all partner shares and permanently purges your period records, exports, and account. Fresh email verification is required."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.PeriodRose)
                ) {
                    Text("Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StepperRow(
    label: String,
    valueText: String,
    canDecrement: Boolean,
    canIncrement: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = LunaraColors.InkPrimary,
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onDecrement,
                enabled = canDecrement,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, LunaraColors.OutlineSoft),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("-", color = LunaraColors.IndigoDeep)
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium,
                color = LunaraColors.IndigoDeep
            )
            OutlinedButton(
                onClick = onIncrement,
                enabled = canIncrement,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, LunaraColors.OutlineSoft),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("+", color = LunaraColors.IndigoDeep)
            }
        }
    }
}

@Composable
private fun PreferenceToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = LunaraColors.InkPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = LunaraColors.InkSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = LunaraColors.IndigoNight,
                uncheckedThumbColor = LunaraColors.InkMuted,
                uncheckedTrackColor = LunaraColors.SurfaceWhite
            )
        )
    }
}
