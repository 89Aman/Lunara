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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lunara.tracker.BuildConfig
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
    irregularMode: Boolean = appPreferences.irregularMode,
    onToggleIrregularMode: (Boolean) -> Unit = {},
    hasPinConfigured: Boolean = false,
    biometricsAvailable: Boolean = false,
    onSetPin: (String) -> Boolean = { false },
    onToggleAppLock: (Boolean) -> Unit = {},
    onToggleBiometrics: (Boolean) -> Unit = {},
    onClearPin: () -> Unit = {},
    onExportDoctorPdf: () -> Unit = {},
    onOpenCosmos: () -> Unit = {},
    onOpenFeedback: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    checkingForUpdates: Boolean = false,
    onOpenLegal: () -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var showPinDialog by rememberSaveable { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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
                text = "Settings",
                style = MaterialTheme.typography.titleLarge,
                color = LunaraColors.InkPrimary
            )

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
                        title = "Irregular / PCOS Mode",
                        subtitle = "Hide late-period countdown pressure and reminders; focus on cycle range and symptoms",
                        checked = irregularMode,
                        onCheckedChange = onToggleIrregularMode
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

                    PreferenceToggleRow(
                        title = "Daily greetings & period wishes",
                        subtitle = "Warm daily messages and gentle wishes during periods",
                        checked = appPreferences.notificationsEnabled,
                        onCheckedChange = { checked ->
                            onUpdatePreferences(appPreferences.copy(notificationsEnabled = checked))
                        }
                    )

                    if (appPreferences.notificationsEnabled) {
                        if (!irregularMode) {
                            PreferenceToggleRow(
                                title = "2-day period reminder",
                                subtitle = "Notify 2 days before your predicted period starts",
                                checked = appPreferences.periodReminderEnabled,
                                onCheckedChange = { checked ->
                                    onUpdatePreferences(appPreferences.copy(periodReminderEnabled = checked))
                                }
                            )
                        } else {
                            Text(
                                text = "2-day period countdown reminders are paused while Irregular / PCOS Mode is active.",
                                style = MaterialTheme.typography.labelMedium,
                                color = LunaraColors.InkSecondary
                            )
                        }

                        StepperRow(
                            label = "Daily notification time",
                            valueText = formatHourLabel(appPreferences.dailyGreetingHour),
                            canDecrement = appPreferences.dailyGreetingHour > 6,
                            canIncrement = appPreferences.dailyGreetingHour < 22,
                            onDecrement = {
                                onUpdatePreferences(
                                    appPreferences.copy(
                                        dailyGreetingHour = (appPreferences.dailyGreetingHour - 1).coerceIn(6, 22)
                                    )
                                )
                            },
                            onIncrement = {
                                onUpdatePreferences(
                                    appPreferences.copy(
                                        dailyGreetingHour = (appPreferences.dailyGreetingHour + 1).coerceIn(6, 22)
                                    )
                                )
                            }
                        )
                    }

                    PreferenceToggleRow(
                        title = "Warm launch sound",
                        subtitle = "Play a soft chime when Lunara opens",
                        checked = appPreferences.launchChimeEnabled,
                        onCheckedChange = { checked ->
                            onUpdatePreferences(appPreferences.copy(launchChimeEnabled = checked))
                        }
                    )

                    PreferenceToggleRow(
                        title = "Shake to send feedback",
                        subtitle = "Shake your phone to attach a screenshot and report a bug",
                        checked = appPreferences.shakeToFeedbackEnabled,
                        onCheckedChange = { checked ->
                            onUpdatePreferences(appPreferences.copy(shakeToFeedbackEnabled = checked))
                        }
                    )

                    PreferenceToggleRow(
                        title = "Experimental mode (Beta)",
                        subtitle = "Opt in to test upcoming Lunara beta features early",
                        checked = appPreferences.experimentalMode,
                        onCheckedChange = { checked ->
                            onUpdatePreferences(appPreferences.copy(experimentalMode = checked))
                        }
                    )

                    OutlinedButton(
                        onClick = onOpenFeedback,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
                    ) {
                        Text("Report a Bug or Send Feedback", color = LunaraColors.IndigoDeep)
                    }

                    OutlinedButton(
                        onClick = onCheckForUpdates,
                        enabled = !checkingForUpdates,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
                    ) {
                        Text(
                            text = if (checkingForUpdates) {
                                "Checking for updates…"
                            } else {
                                "Check for updates (v${BuildConfig.VERSION_NAME})"
                            },
                            color = LunaraColors.IndigoDeep
                        )
                    }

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
                        text = "App Lock & Privacy",
                        style = MaterialTheme.typography.titleMedium,
                        color = LunaraColors.InkPrimary
                    )

                    PreferenceToggleRow(
                        title = "Lumi cycle & check-in access",
                        subtitle = "Let Lumi use your cycle stage and recent check-ins for personal answers",
                        checked = appPreferences.lumiShareCycleData,
                        onCheckedChange = { checked ->
                            onUpdatePreferences(appPreferences.copy(lumiShareCycleData = checked))
                        }
                    )

                    PreferenceToggleRow(
                        title = "Require PIN on launch & resume",
                        subtitle = if (hasPinConfigured) {
                            "Lock Lunara with your 4–6 digit PIN"
                        } else {
                            "Set a 4–6 digit PIN to lock Lunara"
                        },
                        checked = appPreferences.appLockEnabled && hasPinConfigured,
                        onCheckedChange = { checked ->
                            if (checked && !hasPinConfigured) {
                                showPinDialog = true
                            } else {
                                onToggleAppLock(checked)
                            }
                        }
                    )

                    if (appPreferences.appLockEnabled && hasPinConfigured && biometricsAvailable) {
                        PreferenceToggleRow(
                            title = "Unlock with fingerprint or face",
                            subtitle = "Use fingerprint, face, or screen lock when available",
                            checked = appPreferences.biometricsEnabled,
                            onCheckedChange = onToggleBiometrics
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showPinDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, LunaraColors.IndigoNight)
                        ) {
                            Text(
                                text = if (hasPinConfigured) "Change PIN" else "Set PIN",
                                color = LunaraColors.IndigoNight
                            )
                        }
                        if (hasPinConfigured) {
                            OutlinedButton(
                                onClick = onClearPin,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
                            ) {
                                Text("Remove PIN", color = LunaraColors.PeriodRose)
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenLegal,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
            ) {
                Text("Terms, Privacy & Medical Policy", color = LunaraColors.IndigoDeep)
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
                onClick = onExportDoctorPdf,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, LunaraColors.CareSage)
            ) {
                Text(
                    text = "Export 1-Page Doctor Visit PDF",
                    color = LunaraColors.CareSage
                )
            }

            OutlinedButton(
                onClick = onCreateExport,
                enabled = !exportLoading,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, LunaraColors.IndigoNight)
            ) {
                Text(
                    text = if (exportLoading) "Preparing your data..." else "Download my data",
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
                            text = "Your data file is ready for 24 hours.",
                            style = MaterialTheme.typography.labelLarge,
                            color = LunaraColors.CareSage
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

    if (showPinDialog) {
        SetPinDialog(
            hasExistingPin = hasPinConfigured,
            onDismiss = { showPinDialog = false },
            onConfirmPin = { newPin ->
                if (onSetPin(newPin)) {
                    showPinDialog = false
                }
            }
        )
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
private fun SetPinDialog(
    hasExistingPin: Boolean,
    onDismiss: () -> Unit,
    onConfirmPin: (String) -> Unit
) {
    var pin by rememberSaveable { mutableStateOf("") }
    var confirmPin by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (hasExistingPin) "Change App Lock PIN" else "Set App Lock PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Choose a 4 to 6 digit PIN. Your PIN is hashed with PBKDF2 and stored encrypted on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.InkSecondary
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { next ->
                        if (next.length <= 6 && next.all { it.isDigit() }) {
                            pin = next
                            error = null
                        }
                    },
                    label = { Text("Enter 4–6 digit PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { next ->
                        if (next.length <= 6 && next.all { it.isDigit() }) {
                            confirmPin = next
                            error = null
                        }
                    },
                    label = { Text("Confirm PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = LunaraColors.PeriodRose
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        pin.length !in 4..6 -> error = "PIN must be 4 to 6 digits."
                        pin != confirmPin -> error = "PINs do not match."
                        else -> onConfirmPin(pin)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
            ) {
                Text("Save PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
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

private fun formatHourLabel(hour24: Int): String {
    val h = hour24.coerceIn(0, 23)
    val suffix = if (h < 12) "AM" else "PM"
    val hour12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return "$hour12:00 $suffix"
}
