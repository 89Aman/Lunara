package com.lunara.tracker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lunara.tracker.domain.CyclePhase
import com.lunara.tracker.domain.PeriodWindow
import com.lunara.tracker.model.DailyLog
import com.lunara.tracker.ui.components.LunaraBrandHeader
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.viewmodel.TrackerUiState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TodayHeaderFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())
private val ShortDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
private val RecentLogFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())

@Composable
fun TodayScreen(
    uiState: TrackerUiState,
    onTogglePeriodToday: () -> Unit,
    onEditDate: (LocalDate) -> Unit,
    onDeleteDate: (LocalDate) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val todayLog = uiState.logs[uiState.today]
    val isPeriodToday = todayLog?.flow?.isPeriodFlow == true
    val recentLogs = uiState.logs.entries
        .sortedByDescending { it.key }
        .take(5)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LunaraColors.MoonCream),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LunaraBrandHeader()
                    Text(
                        text = uiState.today.format(TodayHeaderFormatter),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LunaraColors.InkSecondary
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Cycle settings",
                        tint = LunaraColors.IndigoDeep
                    )
                }
            }
        }

        item {
            CycleHeroCard(uiState = uiState)
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onTogglePeriodToday,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPeriodToday) {
                            LunaraColors.IndigoNight
                        } else {
                            LunaraColors.PeriodRose
                        }
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WaterDrop,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = if (isPeriodToday) "Clear Period" else "Log Period",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                OutlinedButton(
                    onClick = { onEditDate(uiState.today) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, LunaraColors.IndigoNight)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = LunaraColors.IndigoNight
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = if (todayLog != null) "Edit Today" else "Log Details",
                        style = MaterialTheme.typography.labelLarge,
                        color = LunaraColors.IndigoNight
                    )
                }
            }
        }

        item {
            TodayLogCard(
                today = uiState.today,
                log = todayLog,
                onEdit = { onEditDate(uiState.today) },
                onDelete = { onDeleteDate(uiState.today) }
            )
        }

        item {
            ForecastHighlightsRow(uiState = uiState)
        }

        if (recentLogs.isNotEmpty()) {
            item {
                Text(
                    text = "Recent Logs",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(recentLogs, key = { it.key.toString() }) { (date, log) ->
                RecentLogItem(
                    date = date,
                    log = log,
                    onClick = { onEditDate(date) },
                    onDelete = { onDeleteDate(date) }
                )
            }
        }
    }
}

@Composable
private fun CycleHeroCard(uiState: TrackerUiState) {
    val forecast = uiState.forecast
    val countdownText = when (val days = forecast.daysUntilNextPeriod) {
        null -> "Log a period day to start cycle predictions"
        0L -> "Next period expected today"
        1L -> "1 day until next predicted period"
        else -> "$days days until next predicted period"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            LunaraColors.IndigoDeep,
                            LunaraColors.IndigoNight,
                            LunaraColors.IndigoMid
                        )
                    )
                )
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(20.dp)
            ) {
                Text(
                    text = forecast.currentPhase.label.uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    color = LunaraColors.LunarGold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }

            Text(
                text = when {
                    forecast.currentCycleDay != null -> "Cycle Day ${forecast.currentCycleDay}"
                    forecast.currentPhase == CyclePhase.UNKNOWN -> "Ready to Track"
                    else -> forecast.currentPhase.label
                },
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White
            )

            Text(
                text = countdownText,
                style = MaterialTheme.typography.titleMedium,
                color = LunaraColors.StarGlow
            )

            Text(
                text = forecast.currentPhase.guidance,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.80f)
            )
        }
    }
}

@Composable
private fun TodayLogCard(
    today: LocalDate,
    log: DailyLog?,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
        border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Today's Entry",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary
                )
                if (log != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete today's log",
                            tint = LunaraColors.InkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (log == null) {
                Text(
                    text = "Nothing logged for ${today.format(ShortDateFormatter)} yet. Tap to record flow, mood, symptoms, or a note.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.InkSecondary
                )
            } else {
                Text(
                    text = buildLogSummary(log),
                    style = MaterialTheme.typography.bodyLarge,
                    color = LunaraColors.InkPrimary
                )
                if (log.note.isNotBlank()) {
                    Text(
                        text = log.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LunaraColors.InkSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun ForecastHighlightsRow(uiState: TrackerUiState) {
    val forecast = uiState.forecast
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MetricCard(
            title = "Next Period",
            value = formatWindow(forecast.nextPeriodWindow),
            subtitle = "Avg ${forecast.averagePeriodLength}d period",
            accent = LunaraColors.PeriodRose,
            modifier = Modifier.weight(1f)
        )
        MetricCard(
            title = "Fertile Window",
            value = formatWindow(forecast.fertileWindow),
            subtitle = "Avg ${forecast.averageCycleLength}d cycle",
            accent = LunaraColors.FertileTeal,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MetricCard(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
        border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = LunaraColors.InkSecondary
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = LunaraColors.InkPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = LunaraColors.InkMuted
            )
        }
    }
}

@Composable
private fun RecentLogItem(
    date: LocalDate,
    log: DailyLog,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
        border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = date.format(RecentLogFormatter),
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary
                )
                Text(
                    text = buildLogSummary(log),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.InkSecondary
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete log for ${date.format(ShortDateFormatter)}",
                    tint = LunaraColors.InkMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

internal fun formatWindow(window: PeriodWindow?): String {
    if (window == null) return "—"
    return "${window.start.format(ShortDateFormatter)} – ${window.end.format(ShortDateFormatter)}"
}

internal fun buildLogSummary(log: DailyLog): String {
    val parts = buildList {
        if (log.flow.name != "NONE") add("Flow: ${log.flow.label}")
        log.mood?.let { add("Mood: ${it.label}") }
        if (log.symptoms.isNotEmpty()) {
            add(log.symptoms.joinToString(", ") { it.label })
        }
        if (isEmpty() && log.note.isNotBlank()) {
            add("Note recorded")
        }
    }
    return parts.joinToString(" • ").ifBlank { "Logged" }
}
