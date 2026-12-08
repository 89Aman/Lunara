package com.lunara.tracker.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lunara.tracker.domain.CycleForecastEngine
import com.lunara.tracker.domain.CyclePhase
import com.lunara.tracker.model.AppPreferences
import com.lunara.tracker.model.DailyLogRecord
import com.lunara.tracker.model.FlowLevel
import com.lunara.tracker.model.PainLevel
import com.lunara.tracker.model.PeriodRecord
import com.lunara.tracker.ui.components.CalendarSkeletonView
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.ui.theme.LunaraMotion
import com.lunara.tracker.ui.theme.rememberLunaraLayout
import com.lunara.tracker.viewmodel.TrackerUiState
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MonthYearFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
private val SelectedDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.getDefault())
private val DayHeaders = listOf("S", "M", "T", "W", "T", "F", "S")

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    uiState: TrackerUiState,
    onCreatePeriodOnDate: (LocalDate) -> Unit,
    onEditPeriod: (PeriodRecord) -> Unit,
    onDeletePeriod: (PeriodRecord) -> Unit,
    onOpenDailyCheckIn: (LocalDate) -> Unit = {},
    onOpenInsights: () -> Unit = {},
    onRefresh: () -> Unit = {},
    modifier: Modifier = Modifier,
    appPreferences: AppPreferences = AppPreferences(),
    listState: LazyListState = rememberLazyListState(),
    isLoadingSkeleton: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    val swipeThresholdPx = with(LocalDensity.current) { 56.dp.toPx() }
    val monthShiftPx = with(LocalDensity.current) { 20.dp.roundToPx() }

    Crossfade(
        targetState = isLoadingSkeleton,
        animationSpec = LunaraMotion.standardTween(LunaraMotion.GentleMs),
        modifier = modifier,
        label = "calendar_skeleton_crossfade"
    ) { showSkeleton ->
        if (showSkeleton) {
            CalendarSkeletonView()
        } else {
            var displayedMonth by remember { mutableStateOf(YearMonth.from(uiState.today)) }
            var selectedDate by remember { mutableStateOf(uiState.today) }
            var showLegendDialog by remember { mutableStateOf(false) }

            val confirmedPeriods = uiState.activePeriods
            val dailyLogsByDate = uiState.activeDailyLogsByDate
            val irregularMode = uiState.effectiveIrregularMode
            val effectiveCycleLength = uiState.onboarding.usualCycleLength ?: appPreferences.preferredCycleLength
            val effectiveDuration = appPreferences.periodDurationDays

            val periodForDate = remember(confirmedPeriods, selectedDate) {
                findPeriodContaining(confirmedPeriods, selectedDate)
            }
            val selectedDayLog = dailyLogsByDate[selectedDate.toString()]

            val selectedRawPhase = remember(
                selectedDate,
                confirmedPeriods,
                uiState.forecast,
                effectiveCycleLength,
                effectiveDuration
            ) {
                CycleForecastEngine.phaseForDate(
                    date = selectedDate,
                    periods = confirmedPeriods,
                    forecast = uiState.forecast,
                    usualCycleLength = effectiveCycleLength,
                    periodDurationDays = effectiveDuration
                )
            }
            val selectedPhase = maskFertilityIfDisabled(selectedRawPhase, appPreferences.showFertilityPhases)
            val monthPhases = remember(
                displayedMonth,
                confirmedPeriods,
                uiState.forecast,
                effectiveCycleLength,
                effectiveDuration
            ) {
                val days = displayedMonth.lengthOfMonth()
                buildMap(days) {
                    for (day in 1..days) {
                        val date = displayedMonth.atDay(day)
                        put(
                            date,
                            CycleForecastEngine.phaseForDate(
                                date = date,
                                periods = confirmedPeriods,
                                forecast = uiState.forecast,
                                usualCycleLength = effectiveCycleLength,
                                periodDurationDays = effectiveDuration
                            )
                        )
                    }
                }
            }

            val layout = rememberLunaraLayout()
            val horizontalPad = if (appPreferences.compactMode || layout.isCompact) 14.dp else layout.horizontalPadding
            val verticalGap = if (appPreferences.compactMode || layout.isCompact) 12.dp else layout.sectionSpacing

            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier
                    .fillMaxSize()
                    .background(LunaraColors.MoonCream),
                contentAlignment = Alignment.TopCenter
            ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = layout.maxContentWidth),
                contentPadding = PaddingValues(
                    start = horizontalPad,
                    end = horizontalPad,
                    top = verticalGap,
                    bottom = 84.dp
                ),
                verticalArrangement = Arrangement.spacedBy(verticalGap)
            ) {
        item(key = "calendar_header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Calendar",
                    style = MaterialTheme.typography.headlineMedium,
                    color = LunaraColors.IndigoDeep
                )
                TextButton(
                    onClick = {
                        displayedMonth = YearMonth.from(uiState.today)
                        selectedDate = uiState.today
                    }
                ) {
                    Text("Today", color = LunaraColors.IndigoNight)
                }
            }
        }

        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(displayedMonth) {
                        var totalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onHorizontalDrag = { _, dragAmount -> totalDrag += dragAmount },
                            onDragEnd = {
                                if (totalDrag <= -swipeThresholdPx) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    displayedMonth = displayedMonth.plusMonths(1)
                                } else if (totalDrag >= swipeThresholdPx) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    displayedMonth = displayedMonth.minusMonths(1)
                                }
                            }
                        )
                    },
                shape = RoundedCornerShape(LunaraMotion.HeroRadius),
                border = LunaraMotion.CardBorder,
                colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.padding(if (appPreferences.compactMode) 14.dp else 18.dp),
                    verticalArrangement = Arrangement.spacedBy(if (appPreferences.compactMode) 8.dp else 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                displayedMonth = displayedMonth.minusMonths(1)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChevronLeft,
                                contentDescription = "Previous month",
                                tint = LunaraColors.IndigoDeep
                            )
                        }
                        Text(
                            text = displayedMonth.format(MonthYearFormatter),
                            style = MaterialTheme.typography.titleLarge,
                            color = LunaraColors.InkPrimary
                        )
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                displayedMonth = displayedMonth.plusMonths(1)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = "Next month",
                                tint = LunaraColors.IndigoDeep
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        DayHeaders.forEach { label ->
                            Text(
                                text = label,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelMedium,
                                color = LunaraColors.InkMuted
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = displayedMonth,
                        transitionSpec = {
                            val forward = targetState.isAfter(initialState)
                            val enterOffset: (Int) -> Int = { if (forward) monthShiftPx else -monthShiftPx }
                            val exitOffset: (Int) -> Int = { if (forward) -monthShiftPx else monthShiftPx }
                            (slideInHorizontally(
                                animationSpec = LunaraMotion.offsetTween(LunaraMotion.StandardMs),
                                initialOffsetX = enterOffset
                            ) + fadeIn(animationSpec = LunaraMotion.standardTween(LunaraMotion.StandardMs)))
                                .togetherWith(
                                    slideOutHorizontally(
                                        animationSpec = LunaraMotion.offsetTween(LunaraMotion.QuickMs),
                                        targetOffsetX = exitOffset
                                    ) + fadeOut(animationSpec = LunaraMotion.standardTween(LunaraMotion.QuickMs))
                                )
                                .using(SizeTransform(clip = false))
                        },
                        label = "calendar_month_transition"
                    ) { month ->
                        val daysInMonth = month.lengthOfMonth()
                        val firstDayOffset = month.atDay(1).dayOfWeek.value % 7
                        val totalCells = ((firstDayOffset + daysInMonth + 6) / 7) * 7
                        val weeks = totalCells / 7
                        Column(verticalArrangement = Arrangement.spacedBy(if (appPreferences.compactMode) 6.dp else 8.dp)) {
                            for (week in 0 until weeks) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    for (dayOfWeek in 0 until 7) {
                                        val cellIndex = week * 7 + dayOfWeek
                                        val dayNumber = cellIndex - firstDayOffset + 1
                                        if (dayNumber < 1 || dayNumber > daysInMonth) {
                                            Spacer(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                            )
                                        } else {
                                            val date = month.atDay(dayNumber)
                                            val rawPhase = monthPhases[date] ?: CycleForecastEngine.phaseForDate(
                                                date = date,
                                                periods = confirmedPeriods,
                                                forecast = uiState.forecast,
                                                usualCycleLength = effectiveCycleLength,
                                                periodDurationDays = effectiveDuration
                                            )
                                            val phase = maskFertilityIfDisabled(rawPhase, appPreferences.showFertilityPhases)
                                            val isSelected = date == selectedDate
                                            val isToday = date == uiState.today
                                            val dayLog = dailyLogsByDate[date.toString()]

                                            CalendarDayCell(
                                                date = date,
                                                phase = phase,
                                                flowCode = dayLog?.flow ?: 0,
                                                isSelected = isSelected,
                                                isToday = isToday,
                                                hasSpotting = dayLog?.flow == FlowLevel.SPOTTING.code,
                                                hasDailyLog = dayLog != null && dayLog.hasAnyData,
                                                onClick = {
                                                    if (selectedDate != date) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        selectedDate = date
                                                    }
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LegendItem(label = "Period", fillColor = LunaraColors.PeriodRose)
                            LegendItem(
                                label = "Predicted",
                                fillColor = LunaraColors.PredictedRoseTint,
                                dashedBorderColor = LunaraColors.PredictedRose
                            )
                            LegendItem(label = "Check-in", fillColor = LunaraColors.IndigoDeep)
                        }
                        IconButton(
                            onClick = { showLegendDialog = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                                contentDescription = "Calendar color key",
                                tint = LunaraColors.InkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (showLegendDialog) {
                        AlertDialog(
                            onDismissRequest = { showLegendDialog = false },
                            containerColor = LunaraColors.SurfaceWhite,
                            title = { Text("Calendar Colors", style = MaterialTheme.typography.titleLarge) },
                            text = {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    LegendItem(label = "Light flow", fillColor = Color(0xFFF09BB0))
                                    LegendItem(label = "Medium / Period", fillColor = LunaraColors.PeriodRose)
                                    LegendItem(label = "Heavy flow", fillColor = Color(0xFF821432))
                                    LegendItem(
                                        label = "Predicted",
                                        fillColor = LunaraColors.PredictedRoseTint,
                                        dashedBorderColor = LunaraColors.PredictedRose
                                    )
                                    if (appPreferences.showFertilityPhases) {
                                        LegendItem(
                                            label = "Fertile window",
                                            fillColor = LunaraColors.CareSageTint,
                                            solidBorderColor = LunaraColors.CareSage
                                        )
                                    }
                                    LegendItem(
                                        label = "Follicular",
                                        fillColor = LunaraColors.IndigoTint,
                                        solidBorderColor = LunaraColors.IndigoSoft
                                    )
                                    LegendItem(
                                        label = "Luteal",
                                        fillColor = LunaraColors.LunarGold.copy(alpha = 0.55f),
                                        solidBorderColor = LunaraColors.LunarGold
                                    )
                                    LegendItem(label = "Spotting", fillColor = LunaraColors.PredictedRose)
                                    LegendItem(label = "Check-in", fillColor = LunaraColors.IndigoDeep)
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = { showLegendDialog = false }) {
                                    Text("Done", color = LunaraColors.IndigoNight)
                                }
                            }
                        )
                    }

                    HorizontalDivider(color = LunaraColors.OutlineSoft)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (periodForDate != null) {
                                    onEditPeriod(periodForDate)
                                } else {
                                    onCreatePeriodOnDate(selectedDate)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, LunaraColors.PeriodRose.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = if (periodForDate != null) "Edit period" else "Log period",
                                color = LunaraColors.PeriodRose,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = { onOpenDailyCheckIn(selectedDate) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
                        ) {
                            Text(
                                text = if (selectedDayLog != null) "Edit check-in" else "Check-in",
                                color = LunaraColors.IndigoNight,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        item {
            SelectedDayInsightCard(
                selectedDate = selectedDate,
                phase = selectedPhase,
                periodForDate = periodForDate,
                dailyLog = selectedDayLog,
                irregularMode = irregularMode,
                compactMode = appPreferences.compactMode,
                onCreatePeriodOnDate = onCreatePeriodOnDate,
                onEditPeriod = onEditPeriod,
                onDeletePeriod = onDeletePeriod,
                onOpenDailyCheckIn = onOpenDailyCheckIn
            )
        }
            }
            }
        }
    }
}

@Composable
private fun SelectedDayInsightCard(
    selectedDate: LocalDate,
    phase: CyclePhase,
    periodForDate: PeriodRecord?,
    dailyLog: DailyLogRecord?,
    irregularMode: Boolean,
    compactMode: Boolean,
    onCreatePeriodOnDate: (LocalDate) -> Unit,
    onEditPeriod: (PeriodRecord) -> Unit,
    onDeletePeriod: (PeriodRecord) -> Unit,
    onOpenDailyCheckIn: (LocalDate) -> Unit
) {
    val phaseBadge = phaseVisuals(phase, irregularMode)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(if (compactMode) 16.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selectedDate.format(SelectedDateFormatter),
                    style = MaterialTheme.typography.titleLarge,
                    color = LunaraColors.InkPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (phase != CyclePhase.NONE) {
                    Surface(
                        color = phaseBadge.pillBg,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, phaseBadge.pillBorder)
                    ) {
                        Text(
                            text = phaseBadge.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = phaseBadge.pillText,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (dailyLog != null && dailyLog.hasAnyData) {
                Surface(
                    color = LunaraColors.SurfaceWhite,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val summaryParts = buildList {
                            if (dailyLog.flow > 0) add("Flow: ${FlowLevel.fromCode(dailyLog.flow).label}")
                            if (dailyLog.pain > 0) add("Pain: ${PainLevel.fromCode(dailyLog.pain).label} (${dailyLog.pain}/4)")
                        }
                        if (summaryParts.isNotEmpty()) {
                            Text(
                                text = summaryParts.joinToString("  •  "),
                                style = MaterialTheme.typography.labelLarge,
                                color = LunaraColors.IndigoDeep
                            )
                        }
                        if (dailyLog.moods.isNotEmpty()) {
                            Text(
                                text = "Mood: ${dailyLog.moods.joinToString(", ") { it.label }}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LunaraColors.InkPrimary
                            )
                        }
                        if (dailyLog.symptoms.isNotEmpty()) {
                            Text(
                                text = "Symptoms: ${dailyLog.symptoms.joinToString(", ") { it.label }}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LunaraColors.InkPrimary
                            )
                        }
                        if (dailyLog.customTags.isNotEmpty()) {
                            Text(
                                text = "Tags: ${dailyLog.customTags.joinToString(", ")}",
                                style = MaterialTheme.typography.labelMedium,
                                color = LunaraColors.InkSecondary
                            )
                        }
                        if (!dailyLog.note.isNullOrBlank()) {
                            Text(
                                text = "Private note saved",
                                style = MaterialTheme.typography.labelMedium,
                                color = LunaraColors.InkMuted
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { onOpenDailyCheckIn(selectedDate) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, LunaraColors.IndigoNight)
            ) {
                Icon(
                    imageVector = Icons.Outlined.EditNote,
                    contentDescription = null,
                    tint = LunaraColors.IndigoNight,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(18.dp)
                )
                Text(
                    text = if (dailyLog != null && dailyLog.hasAnyData) "Edit Daily Check-in" else "Daily Check-in",
                    color = LunaraColors.IndigoNight
                )
            }

            if (periodForDate != null) {
                Text(
                    text = if (periodForDate.endsOn != null) {
                        "Confirmed period: ${periodForDate.startsOn} to ${periodForDate.endsOn}"
                    } else {
                        "Confirmed period started ${periodForDate.startsOn} (ongoing)"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.InkSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = { onEditPeriod(periodForDate) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                    ) {
                        Text("Edit Period")
                    }
                    OutlinedButton(
                        onClick = { onDeletePeriod(periodForDate) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, LunaraColors.PeriodRose)
                    ) {
                        Text("Delete", color = LunaraColors.PeriodRose)
                    }
                }
            } else {
                Text(
                    text = phaseBadge.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.InkSecondary
                )
                Button(
                    onClick = { onCreatePeriodOnDate(selectedDate) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.PeriodRose)
                ) {
                    Text("Log Confirmed Period Here")
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    phase: CyclePhase,
    flowCode: Int = 0,
    isSelected: Boolean,
    isToday: Boolean,
    hasSpotting: Boolean = false,
    hasDailyLog: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = buildString {
        append(date.format(SelectedDateFormatter))
        if (isToday) append(", today")
        when (phase) {
            CyclePhase.CONFIRMED_PERIOD -> append(", confirmed period")
            CyclePhase.PREDICTED_PERIOD -> append(", predicted period")
            CyclePhase.HIGH_PREGNANCY_CHANCE -> append(", high chance of pregnancy")
            CyclePhase.FOLLICULAR -> append(", follicular phase")
            CyclePhase.LUTEAL -> append(", luteal phase")
            CyclePhase.NONE -> Unit
        }
        if (flowCode > 0) {
            append(", ${FlowLevel.fromCode(flowCode).label.lowercase(Locale.getDefault())} flow")
        }
    }

    val hasFlowBleed = flowCode >= FlowLevel.LIGHT.code
    val isRedPeriodCell = phase == CyclePhase.CONFIRMED_PERIOD || hasFlowBleed

    val targetBgColor = when {
        isRedPeriodCell -> when (flowCode) {
            FlowLevel.HEAVY.code -> Color(0xFF821432)
            FlowLevel.MEDIUM.code -> LunaraColors.PeriodRose
            FlowLevel.LIGHT.code -> Color(0xFFF09BB0)
            FlowLevel.SPOTTING.code -> Color(0xFFFAD4DE)
            else -> LunaraColors.PeriodRose
        }
        phase == CyclePhase.PREDICTED_PERIOD -> LunaraColors.PredictedRoseTint
        phase == CyclePhase.HIGH_PREGNANCY_CHANCE -> LunaraColors.CareSageTint
        phase == CyclePhase.FOLLICULAR -> LunaraColors.IndigoTint
        phase == CyclePhase.LUTEAL -> LunaraColors.LunarGold.copy(alpha = 0.55f)
        else -> if (isSelected) LunaraColors.IndigoTint else Color.Transparent
    }
    val targetTextColor = when {
        isRedPeriodCell -> when (flowCode) {
            FlowLevel.LIGHT.code, FlowLevel.SPOTTING.code -> Color(0xFF4A1020)
            else -> Color.White
        }
        phase == CyclePhase.HIGH_PREGNANCY_CHANCE -> LunaraColors.CareSage
        isSelected -> LunaraColors.IndigoDeep
        else -> LunaraColors.InkPrimary
    }
    val bgColor by animateColorAsState(
        targetValue = targetBgColor,
        animationSpec = tween(durationMillis = 180),
        label = "day_cell_bg"
    )
    val textColor by animateColorAsState(
        targetValue = targetTextColor,
        animationSpec = tween(durationMillis = 180),
        label = "day_cell_text"
    )

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(bgColor)
            .then(
                if (phase == CyclePhase.PREDICTED_PERIOD) {
                    Modifier.drawBehind {
                        drawCircle(
                            color = LunaraColors.PredictedRose,
                            style = Stroke(
                                width = 1.8.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                            )
                        )
                    }
                } else {
                    Modifier
                }
            )
            .then(
                when {
                    isSelected -> Modifier.border(2.dp, LunaraColors.IndigoDeep, CircleShape)
                    phase == CyclePhase.HIGH_PREGNANCY_CHANCE ->
                        Modifier.border(1.2.dp, LunaraColors.CareSage, CircleShape)
                    isToday && phase != CyclePhase.CONFIRMED_PERIOD ->
                        Modifier.border(1.dp, LunaraColors.IndigoSoft, CircleShape)
                    else -> Modifier
                }
            )
            .semantics { contentDescription = label }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isSelected || isToday || phase == CyclePhase.CONFIRMED_PERIOD || phase == CyclePhase.HIGH_PREGNANCY_CHANCE) {
                    FontWeight.SemiBold
                } else {
                    FontWeight.Normal
                }
            ),
            color = textColor
        )
        if (hasSpotting || hasDailyLog) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (hasSpotting) {
                    Box(
                        modifier = Modifier
                            .size(4.5.dp)
                            .clip(CircleShape)
                            .background(if (phase == CyclePhase.CONFIRMED_PERIOD) Color.White else LunaraColors.PredictedRose)
                    )
                }
                if (hasDailyLog && !hasSpotting) {
                    Box(
                        modifier = Modifier
                            .size(4.5.dp)
                            .clip(CircleShape)
                            .background(if (phase == CyclePhase.CONFIRMED_PERIOD) Color.White else LunaraColors.IndigoDeep)
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendItem(
    label: String,
    fillColor: Color,
    solidBorderColor: Color? = null,
    dashedBorderColor: Color? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(11.dp)
                .clip(CircleShape)
                .background(fillColor)
                .then(
                    when {
                        dashedBorderColor != null -> Modifier.drawBehind {
                            drawCircle(
                                color = dashedBorderColor,
                                style = Stroke(
                                    width = 1.4.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f)
                                )
                            )
                        }
                        solidBorderColor != null -> Modifier.border(1.dp, solidBorderColor, CircleShape)
                        else -> Modifier
                    }
                )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = LunaraColors.InkSecondary
        )
    }
}

private data class PhaseVisualMeta(
    val title: String,
    val description: String,
    val pillBg: Color,
    val pillBorder: Color,
    val pillText: Color
)

private fun phaseVisuals(phase: CyclePhase, irregularMode: Boolean = false): PhaseVisualMeta {
    return when (phase) {
        CyclePhase.CONFIRMED_PERIOD -> PhaseVisualMeta(
            title = "Confirmed Period",
            description = "Logged menstrual flow day.",
            pillBg = LunaraColors.PeriodRoseTint,
            pillBorder = LunaraColors.PeriodRose,
            pillText = LunaraColors.PeriodRose
        )
        CyclePhase.PREDICTED_PERIOD -> PhaseVisualMeta(
            title = if (irregularMode) "Optional Estimate" else "Predicted Period",
            description = if (irregularMode) {
                "Optional rhythm estimate — Irregular / PCOS mode is active, so countdown reminders are paused."
            } else {
                "Estimated menstrual window based on your cycle history (planning estimate only)."
            },
            pillBg = LunaraColors.PredictedRoseTint,
            pillBorder = LunaraColors.PredictedRose,
            pillText = LunaraColors.PeriodRose
        )
        CyclePhase.HIGH_PREGNANCY_CHANCE -> PhaseVisualMeta(
            title = "High Pregnancy Chance",
            description = "Estimated ovulation and fertile window around 14 days before your next predicted period.",
            pillBg = LunaraColors.CareSageTint,
            pillBorder = LunaraColors.CareSage,
            pillText = LunaraColors.CareSage
        )
        CyclePhase.FOLLICULAR -> PhaseVisualMeta(
            title = "Follicular Phase",
            description = "Pre-ovulation phase as your body prepares for the fertile window.",
            pillBg = LunaraColors.IndigoTint,
            pillBorder = LunaraColors.IndigoSoft,
            pillText = LunaraColors.IndigoDeep
        )
        CyclePhase.LUTEAL -> PhaseVisualMeta(
            title = "Luteal Phase",
            description = "Post-ovulation phase leading up to your next estimated cycle start.",
            pillBg = LunaraColors.LunarGold.copy(alpha = 0.55f),
            pillBorder = LunaraColors.LunarGold,
            pillText = LunaraColors.IndigoDeep
        )
        CyclePhase.NONE -> PhaseVisualMeta(
            title = "No Phase Data",
            description = "No confirmed period or cycle phase forecast for this date.",
            pillBg = LunaraColors.SurfaceSubtle,
            pillBorder = LunaraColors.OutlineSoft,
            pillText = LunaraColors.InkSecondary
        )
    }
}

private fun maskFertilityIfDisabled(phase: CyclePhase, showFertilityPhases: Boolean): CyclePhase {
    return if (!showFertilityPhases && phase == CyclePhase.HIGH_PREGNANCY_CHANCE) {
        CyclePhase.NONE
    } else {
        phase
    }
}

private fun findPeriodContaining(periods: List<PeriodRecord>, date: LocalDate): PeriodRecord? {
    return periods.firstOrNull { period ->
        val start = runCatching { LocalDate.parse(period.startsOn) }.getOrNull() ?: return@firstOrNull false
        val end = period.endsOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: start
        !date.isBefore(start) && !date.isAfter(end)
    }
}
