package com.lunara.tracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lunara.tracker.model.ExportInfo
import com.lunara.tracker.ui.theme.LunaraColors

@OptIn(ExperimentalMaterial3Api::class)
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
    onDeleteAccount: () -> Unit
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                text = "Account & Data Control",
                style = MaterialTheme.typography.titleLarge,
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
