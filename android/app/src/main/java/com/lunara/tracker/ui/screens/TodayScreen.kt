package com.lunara.tracker.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lunara.tracker.model.DailyLogRecord
import com.lunara.tracker.model.FlowLevel
import com.lunara.tracker.model.OwnerForecast
import com.lunara.tracker.model.PainLevel
import com.lunara.tracker.model.PeriodRecord
import com.lunara.tracker.ui.components.LunaraBrandHeader
import com.lunara.tracker.ui.components.LunaraMascot
import com.lunara.tracker.ui.components.MascotMood
import com.lunara.tracker.ui.components.TodaySkeletonView
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.ui.theme.LunaraMotion
import com.lunara.tracker.viewmodel.TrackerUiState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val TodayHeaderFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())
private val ShortDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    uiState: TrackerUiState,
    onLogStartToday: () -> Unit,
    onEndActivePeriodToday: () -> Unit,
    onAddPeriod: () -> Unit,
    onEditPeriod: (PeriodRecord) -> Unit,
    onDeletePeriod: (PeriodRecord) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDailyCheckIn: (LocalDate) -> Unit = {},
    onOpenInsights: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier,
    isLoadingSkeleton: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    Crossfade(
        targetState = isLoadingSkeleton,
        animationSpec = LunaraMotion.standardTween(LunaraMotion.GentleMs),
        modifier = modifier,
        label = "today_skeleton_crossfade"
    ) { showSkeleton ->
        if (showSkeleton) {
            TodaySkeletonView()
        } else {
            val openPeriod = uiState.openPeriod
            val recentPeriods = uiState.activePeriods.take(3)
            val todayLog = uiState.activeDailyLogsByDate[uiState.today.toString()]

            PullToRefreshBox(
                isRefreshing = uiState.syncLoading,
                onRefresh = onRefresh,
                modifier = Modifier
                    .fillMaxSize()
                    .background(LunaraColors.MoonCream)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = LunaraMotion.ScreenHorizontalPadding,
                        vertical = 18.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(LunaraMotion.SectionSpacing)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                LunaraMascot(
                                    mood = if (openPeriod != null) MascotMood.PERIOD_CARE else MascotMood.CALM,
                                    size = 48.dp
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LunaraBrandHeader()
                                    Text(
                                        text = uiState.today.format(TodayHeaderFormatter),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LunaraColors.InkSecondary
                                    )
                                }
                            }
                            IconButton(onClick = onOpenSettings) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = "Account and settings",
                                    tint = LunaraColors.IndigoDeep
                                )
                            }
                        }
                    }

                    if (uiState.syncError != null) {
                        item {
                            Surface(
                                color = LunaraColors.PeriodRoseTint,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = uiState.syncError,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LunaraColors.PeriodRose,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }

                    if (uiState.conflictNotice != null) {
                        item {
                            Surface(
                                color = LunaraColors.IndigoTint,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = uiState.conflictNotice.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LunaraColors.IndigoDeep,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }

                    item {
                        ForecastHeroCard(
                            forecast = uiState.forecast,
                            today = uiState.today,
                            openPeriod = openPeriod,
                            irregularMode = uiState.effectiveIrregularMode
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (openPeriod != null) {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onEndActivePeriodToday()
                                    },
                                    enabled = !uiState.syncLoading,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    shape = RoundedCornerShape(24.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircleOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(
                                        text = "End Period Today",
                                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onLogStartToday()
                                    },
                                    enabled = !uiState.syncLoading,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    shape = RoundedCornerShape(24.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.PeriodRose)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WaterDrop,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(
                                        text = "Log Period Start",
                                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenDailyCheckIn(uiState.today)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                border = BorderStroke(1.dp, LunaraColors.IndigoNight.copy(alpha = 0.35f))
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EditNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = LunaraColors.IndigoNight
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = if (todayLog != null) "Edit Check-in" else "Check in Today",
                                    color = LunaraColors.IndigoNight,
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (todayLog != null) {
                        item {
                            TodayCheckInStrip(
                                todayLog = todayLog,
                                onOpenCheckIn = { onOpenDailyCheckIn(uiState.today) }
                            )
                        }
                    }

                    item {
                        InsightsEntryRow(onOpenInsights = onOpenInsights)
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Recent Cycles",
                                style = MaterialTheme.typography.titleLarge,
                                color = LunaraColors.InkPrimary
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = onAddPeriod,
                                    enabled = !uiState.syncLoading,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Log past date",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = LunaraColors.IndigoNight
                                    )
                                }
                                if (uiState.activePeriods.size > 3) {
                                    TextButton(
                                        onClick = onOpenCalendar,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "View all",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = LunaraColors.InkSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (recentPeriods.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(LunaraMotion.CardRadius),
                                border = LunaraMotion.CardBorder,
                                colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                            ) {
                                Text(
                                    text = "No confirmed periods logged yet. Tap Log Period Start or Log past date to begin.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LunaraColors.InkSecondary,
                                    modifier = Modifier.padding(18.dp)
                                )
                            }
                        }
                    } else {
                        items(recentPeriods, key = { it.id }) { period ->
                            PeriodRowCard(
                                period = period,
                                onClick = { onEditPeriod(period) },
                                onDelete = { onDeletePeriod(period) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayCheckInStrip(
    todayLog: DailyLogRecord,
    onOpenCheckIn: () -> Unit
) {
    val parts = buildList {
        if (todayLog.flow > 0) add("Flow: ${FlowLevel.fromCode(todayLog.flow).label}")
        if (todayLog.pain > 0) add("Pain: ${PainLevel.fromCode(todayLog.pain).label}")
        if (todayLog.moods.isNotEmpty()) add(todayLog.moods.take(2).joinToString(", ") { it.label })
        if (todayLog.symptoms.isNotEmpty()) add(todayLog.symptoms.take(2).joinToString(", ") { it.label })
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenCheckIn),
        shape = RoundedCornerShape(LunaraMotion.CardRadius),
        border = LunaraMotion.CardBorder,
        colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Today's Check-in",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary
                )
                Text(
                    text = parts.joinToString(" · ").ifBlank { "Private note saved for today." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.InkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = "Edit today's check-in",
                tint = LunaraColors.InkMuted
            )
        }
    }
}

@Composable
private fun InsightsEntryRow(
    onOpenInsights: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenInsights),
        shape = RoundedCornerShape(LunaraMotion.CardRadius),
        border = LunaraMotion.CardBorder,
        colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Insights,
                    contentDescription = null,
                    tint = LunaraColors.IndigoDeep,
                    modifier = Modifier.size(20.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Insights & Doctor Visit PDF",
                        style = MaterialTheme.typography.titleMedium,
                        color = LunaraColors.InkPrimary
                    )
                    Text(
                        text = "On-device cycle patterns and 1-page summary",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LunaraColors.InkSecondary
                    )
                }
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = "Open insights",
                tint = LunaraColors.InkMuted
            )
        }
    }
}

@Composable
private fun ForecastHeroCard(
    forecast: OwnerForecast,
    today: LocalDate,
    openPeriod: PeriodRecord?,
    irregularMode: Boolean = false
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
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
            if (openPeriod != null) {
                Surface(
                    color = LunaraColors.PeriodRose.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "Active period started ${formatIsoDate(openPeriod.startsOn)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = LunaraColors.LunarGold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            if (irregularMode) {
                Surface(
                    color = LunaraColors.LunarGold.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "Irregular / PCOS Mode",
                        style = MaterialTheme.typography.labelMedium,
                        color = LunaraColors.LunarGold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "Track at your own pace",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                val rangeCopy = if (forecast.shortestIntervalDays != null && forecast.longestIntervalDays != null) {
                    "Observed cycle range: ${forecast.shortestIntervalDays}–${forecast.longestIntervalDays} days (${forecast.observedIntervals} completed cycles)."
                } else if (forecast.medianIntervalDays != null && forecast.observedIntervals > 0) {
                    "Recent cycle length: ~${forecast.medianIntervalDays} days across ${forecast.observedIntervals} cycle${if (forecast.observedIntervals == 1) "" else "s"}."
                } else {
                    "Log symptoms, spotting, and flow whenever they happen — countdown alerts are paused."
                }
                Text(
                    text = rangeCopy,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.StarGlow
                )
                Text(
                    text = "Late-period countdowns and 2-day reminders are hidden while Irregular / PCOS mode is on.",
                    style = MaterialTheme.typography.labelMedium,
                    color = LunaraColors.StarGlow.copy(alpha = 0.85f)
                )
            } else if (!forecast.isReady || forecast.predictedStartOn == null) {
                Text(
                    text = "Need more history",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                val needed = forecast.startsNeeded ?: 2
                val prompt = if (forecast.observedStarts == 0) {
                    "Log $needed confirmed period start(s) to compute your next-start planning estimate. No dates are fabricated."
                } else {
                    "1 confirmed start logged. Log 1 more confirmed start to compute a historical estimate."
                }
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.StarGlow
                )
            } else {
                val predictedDate = runCatching { LocalDate.parse(forecast.predictedStartOn) }.getOrNull()
                val daysUntil = predictedDate?.let { ChronoUnit.DAYS.between(today, it) }
                val windowEnd = forecast.windowEndOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                val isPastDue = (windowEnd != null && today.isAfter(windowEnd)) ||
                    (windowEnd == null && predictedDate != null && today.isAfter(predictedDate))

                Text(
                    text = "Next estimated start",
                    style = MaterialTheme.typography.labelMedium,
                    color = LunaraColors.StarGlow
                )
                Text(
                    text = formatIsoDate(forecast.predictedStartOn),
                    style = MaterialTheme.typography.headlineLarge,
                    color = LunaraColors.LunarGold
                )

                val countdownText = when {
                    isPastDue -> "Past estimated date — log a confirmed start when it begins."
                    daysUntil == 0L -> "Estimated today"
                    daysUntil != null && daysUntil > 0L -> "In $daysUntil day${if (daysUntil == 1L) "" else "s"}"
                    else -> ""
                }
                if (countdownText.isNotEmpty()) {
                    Text(
                        text = countdownText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                }

                if (forecast.windowStartOn != null && forecast.windowEndOn != null) {
                    Text(
                        text = "Observed range: ${formatIsoDate(forecast.windowStartOn)} – ${formatIsoDate(forecast.windowEndOn)} (${forecast.shortestIntervalDays}–${forecast.longestIntervalDays} days)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LunaraColors.StarGlow
                    )
                }

                val basisText = when {
                    forecast.observedIntervals == 0 ->
                        "Basis: 1 confirmed start + ${forecast.medianIntervalDays}-day usual cycle length (no range yet)."
                    forecast.observedIntervals in 1..2 ->
                        "Basis: early estimate from ${forecast.observedIntervals} completed interval${if (forecast.observedIntervals == 1) "" else "s"} (${forecast.medianIntervalDays}-day median, no range yet)."
                    else ->
                        "Basis: ${forecast.medianIntervalDays}-day median across ${forecast.observedIntervals} completed intervals."
                }
                Text(
                    text = "$basisText Planning estimate only.",
                    style = MaterialTheme.typography.labelMedium,
                    color = LunaraColors.StarGlow.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun PeriodRowCard(
    period: PeriodRecord,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(LunaraMotion.CardRadius),
        border = LunaraMotion.CardBorder,
        colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = formatIsoDate(period.startsOn),
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary
                )
                Text(
                    text = if (period.endsOn != null) {
                        "Ended ${formatIsoDate(period.endsOn)}"
                    } else {
                        "Ongoing — tap to set end date"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.InkSecondary
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete period starting ${period.startsOn}",
                    tint = LunaraColors.InkMuted
                )
            }
        }
    }
}

private fun formatIsoDate(iso: String): String {
    return runCatching { LocalDate.parse(iso).format(ShortDateFormatter) }.getOrDefault(iso)
}
