package com.lunara.tracker.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lunara.tracker.domain.CycleInsightsReport
import com.lunara.tracker.ui.theme.LunaraColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InsightsSheet(
    report: CycleInsightsReport,
    irregularMode: Boolean,
    onExportDoctorPdf: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LunaraColors.SurfaceWhite
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Insights,
                    contentDescription = null,
                    tint = LunaraColors.IndigoDeep,
                    modifier = Modifier.size(24.dp)
                )
                Column {
                    Text(
                        text = "Personal Pattern Insights",
                        style = MaterialTheme.typography.titleLarge,
                        color = LunaraColors.IndigoDeep
                    )
                    Text(
                        text = "Computed 100% on-device • Last ${report.windowMonths} months",
                        style = MaterialTheme.typography.labelMedium,
                        color = LunaraColors.InkSecondary
                    )
                }
            }

            if (irregularMode) {
                Surface(
                    color = LunaraColors.IndigoTint,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Irregular / PCOS mode active — focus on your observed cycle range and symptom patterns rather than fixed countdowns.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LunaraColors.IndigoDeep,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Summary stat grid
            Surface(
                color = LunaraColors.SurfaceSubtle,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Cycle Summary",
                        style = MaterialTheme.typography.titleMedium,
                        color = LunaraColors.InkPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        InsightStatPill(
                            label = "Average",
                            value = report.averageCycleLengthDays?.let {
                                String.format(Locale.US, "%.1f d", it)
                            } ?: "—",
                            modifier = Modifier.weight(1f)
                        )
                        InsightStatPill(
                            label = "Median",
                            value = report.medianCycleLengthDays?.let { "$it d" } ?: "—",
                            modifier = Modifier.weight(1f)
                        )
                        InsightStatPill(
                            label = "Range",
                            value = if (report.shortestCycleLengthDays != null && report.longestCycleLengthDays != null) {
                                "${report.shortestCycleLengthDays}–${report.longestCycleLengthDays} d"
                            } else {
                                "—"
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        InsightStatPill(
                            label = "Spotting Days",
                            value = "${report.spottingDaysInWindow}",
                            modifier = Modifier.weight(1f)
                        )
                        InsightStatPill(
                            label = "Avg Pain",
                            value = report.averagePainOnPainDays?.let {
                                String.format(Locale.US, "%.1f / 4", it)
                            } ?: "—",
                            modifier = Modifier.weight(1f)
                        )
                        InsightStatPill(
                            label = "Check-ins",
                            value = "${report.totalDailyLogsInWindow}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Symptom-by-phase correlations
            Text(
                text = "Symptoms by Cycle Phase",
                style = MaterialTheme.typography.titleMedium,
                color = LunaraColors.InkPrimary
            )

            if (report.phasePatterns.isEmpty()) {
                Surface(
                    color = LunaraColors.SurfaceSubtle,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Log a few daily check-ins alongside your periods to reveal which symptoms appear most in your Menstrual, Follicular, Ovulatory, and Luteal phases.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LunaraColors.InkSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                report.phasePatterns.forEach { pattern ->
                    Surface(
                        color = LunaraColors.SurfaceWhite,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, LunaraColors.OutlineSoft),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = pattern.phase.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LunaraColors.IndigoDeep
                                )
                                Text(
                                    text = "${pattern.loggedDays} day${if (pattern.loggedDays == 1) "" else "s"} logged",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LunaraColors.InkMuted
                                )
                            }
                            if (pattern.topSymptoms.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    pattern.topSymptoms.forEach { sf ->
                                        Surface(
                                            color = LunaraColors.CareSageTint,
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = "${sf.symptom.label} (${sf.count})",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = LunaraColors.CareSage,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (pattern.topMoods.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    pattern.topMoods.forEach { mf ->
                                        Surface(
                                            color = LunaraColors.IndigoTint,
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = "${mf.mood.label} (${mf.count})",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = LunaraColors.IndigoDeep,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            pattern.averagePain?.let { pain ->
                                Text(
                                    text = String.format(Locale.US, "Average pain intensity: %.1f / 4", pain),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LunaraColors.PeriodRose
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            }

            Surface(
                color = LunaraColors.SurfaceWhite,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    HorizontalDivider(color = LunaraColors.OutlineSoft)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onExportDoctorPdf,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(18.dp)
                            )
                            Text("Export 1-Page Doctor Visit PDF")
                        }
                        Text(
                            text = "Rendered locally on your device. Informational summary only — not medical advice.",
                            style = MaterialTheme.typography.labelMedium,
                            color = LunaraColors.InkMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = LunaraColors.InkMuted
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = LunaraColors.IndigoDeep
            )
        }
    }
}
