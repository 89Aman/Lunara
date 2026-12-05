package com.lunara.tracker.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lunara.tracker.model.PartnerShareOptions
import com.lunara.tracker.model.PartnerSnapshot
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.viewmodel.TrackerUiState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SnapshotDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

@Composable
fun PartnerScreen(
    uiState: TrackerUiState,
    onUpdateShareOptions: (PartnerShareOptions) -> Unit,
    onImportCode: (String) -> Unit,
    onLoadDemoSnapshot: () -> Unit,
    onClearPartnerSnapshot: () -> Unit,
    onDismissError: () -> Unit,
    onCodeCopied: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var codeInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LunaraColors.MoonCream),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Partner Sharing",
                    style = MaterialTheme.typography.headlineMedium,
                    color = LunaraColors.IndigoDeep
                )
                Text(
                    text = "Share a read-only offline snapshot code or import one from your partner.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.InkSecondary
                )
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
                border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Your Outgoing Snapshot",
                        style = MaterialTheme.typography.titleLarge,
                        color = LunaraColors.InkPrimary
                    )

                    ShareOptionRow(
                        title = "Share next predicted period",
                        checked = uiState.shareOptions.shareNextPeriod,
                        onCheckedChange = {
                            onUpdateShareOptions(uiState.shareOptions.copy(shareNextPeriod = it))
                        }
                    )
                    ShareOptionRow(
                        title = "Share fertile window",
                        checked = uiState.shareOptions.shareFertileWindow,
                        onCheckedChange = {
                            onUpdateShareOptions(uiState.shareOptions.copy(shareFertileWindow = it))
                        }
                    )
                    ShareOptionRow(
                        title = "Share 7-day mood & symptom summary",
                        checked = uiState.shareOptions.shareSymptomsSummary,
                        onCheckedChange = {
                            onUpdateShareOptions(uiState.shareOptions.copy(shareSymptomsSummary = it))
                        }
                    )

                    Surface(
                        color = LunaraColors.SurfaceSubtle,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.generatedShareCode.ifBlank { "Generating snapshot code..." },
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            color = LunaraColors.IndigoDeep,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(
                                    ClipData.newPlainText("Lunara Share Code", uiState.generatedShareCode)
                                )
                                onCodeCopied()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LunaraColors.IndigoNight
                            ),
                            enabled = uiState.generatedShareCode.isNotBlank()
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Copy Code")
                        }
                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Lunara Cycle Snapshot")
                                    putExtra(Intent.EXTRA_TEXT, uiState.generatedShareCode)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Lunara Snapshot"))
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(24.dp),
                            enabled = uiState.generatedShareCode.isNotBlank()
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
                border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Import Partner Snapshot",
                        style = MaterialTheme.typography.titleLarge,
                        color = LunaraColors.InkPrimary
                    )

                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = {
                            codeInput = it
                            if (uiState.partnerImportError != null) onDismissError()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Paste LUNARA1:... code") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        isError = uiState.partnerImportError != null
                    )

                    if (uiState.partnerImportError != null) {
                        Text(
                            text = uiState.partnerImportError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LunaraColors.PeriodRose
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onImportCode(codeInput) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LunaraColors.IndigoNight
                            )
                        ) {
                            Text("Import")
                        }
                        OutlinedButton(
                            onClick = onLoadDemoSnapshot,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Text("Load Demo")
                        }
                    }
                }
            }
        }

        uiState.importedPartnerSnapshot?.let { snapshot ->
            item {
                ImportedPartnerCard(
                    snapshot = snapshot,
                    onClear = onClearPartnerSnapshot
                )
            }
        }
    }
}

@Composable
private fun ShareOptionRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = LunaraColors.InkPrimary,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun ImportedPartnerCard(
    snapshot: PartnerSnapshot,
    onClear: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = LunaraColors.IndigoTint),
        border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = snapshot.senderName,
                        style = MaterialTheme.typography.titleLarge,
                        color = LunaraColors.IndigoDeep
                    )
                    Text(
                        text = "Snapshot from ${formatIsoDate(snapshot.generatedDateIso)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = LunaraColors.InkSecondary
                    )
                }
                TextButton(onClick = onClear) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = LunaraColors.PeriodRose
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Clear", color = LunaraColors.PeriodRose)
                }
            }

            HorizontalDivider(color = LunaraColors.OutlineSoft)

            SnapshotInfoRow(label = "Current Phase", value = snapshot.phaseName)
            snapshot.cycleDay?.let { day ->
                SnapshotInfoRow(
                    label = "Cycle Day",
                    value = "Day $day of ~${snapshot.averageCycleLength}"
                )
            }
            if (snapshot.nextPeriodStartIso != null && snapshot.nextPeriodEndIso != null) {
                SnapshotInfoRow(
                    label = "Next Period",
                    value = "${formatIsoDate(snapshot.nextPeriodStartIso)} – ${formatIsoDate(snapshot.nextPeriodEndIso)}"
                )
            }
            if (snapshot.fertileStartIso != null && snapshot.fertileEndIso != null) {
                SnapshotInfoRow(
                    label = "Fertile Window",
                    value = "${formatIsoDate(snapshot.fertileStartIso)} – ${formatIsoDate(snapshot.fertileEndIso)}"
                )
            }
            snapshot.recentSymptomsSummary?.let { summary ->
                SnapshotInfoRow(label = "Recent Summary", value = summary)
            }
        }
    }
}

@Composable
private fun SnapshotInfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = LunaraColors.InkSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = LunaraColors.IndigoDeep
        )
    }
}

private fun formatIsoDate(iso: String): String {
    return runCatching { LocalDate.parse(iso).format(SnapshotDateFormatter) }.getOrDefault(iso)
}
