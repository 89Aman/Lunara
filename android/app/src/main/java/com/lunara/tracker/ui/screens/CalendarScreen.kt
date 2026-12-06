package com.lunara.tracker.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lunara.tracker.domain.CycleForecastEngine
import com.lunara.tracker.domain.CyclePhase
import com.lunara.tracker.model.AppPreferences
import com.lunara.tracker.model.PeriodRecord
import com.lunara.tracker.ui.components.CalendarSkeletonView
import com.lunara.tracker.ui.theme.LunaraColors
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarScreen(
    uiState: TrackerUiState,
    onCreatePeriodOnDate: (LocalDate) -> Unit,
    onEditPeriod: (PeriodRecord) -> Unit,
    onDeletePeriod: (PeriodRecord) -> Unit,
    modifier: Modifier = Modifier,
    appPreferences: AppPreferences = AppPreferences(),
    isLoadingSkeleton: Boolean = false
) {
    Crossfade(
        targetState = isLoadingSkeleton,
        animationSpec = tween(durationMillis = 260),
        modifier = modifier,
        label = "calendar_skeleton_crossfade"
    ) { showSkeleton ->
        if (showSkeleton) {
            CalendarSkeletonView()
        } else {
            var displayedMonth by remember { mutableStateOf(YearMonth.from(uiState.today)) }
            var selectedDate by remember { mutableStateOf(uiState.today) }

            val confirmedPeriods = uiState.activePeriods
            val effectiveCycleLength = uiState.onboarding.usualCycleLength ?: appPreferences.preferredCycleLength
            val effectiveDuration = appPreferences.periodDurationDays

            val periodForDate = remember(confirmedPeriods, selectedDate) {
                findPeriodContaining(confirmedPeriods, selectedDate)
            }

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

            val daysInMonth = displayedMonth.lengthOfMonth()
            val firstDayOffset = displayedMonth.atDay(1).dayOfWeek.value % 7
            val totalCells = ((firstDayOffset + daysInMonth + 6) / 7) * 7
            val horizontalPad = if (appPreferences.compactMode) 14.dp else 20.dp
            val verticalGap = if (appPreferences.compactMode) 12.dp else 18.dp

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(LunaraColors.MoonCream),
                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = verticalGap),
                verticalArrangement = Arrangement.spacedBy(verticalGap)
            ) {
        item {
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
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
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
                        IconButton(onClick = { displayedMonth = displayedMonth.minusMonths(1) }) {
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
                        IconButton(onClick = { displayedMonth = displayedMonth.plusMonths(1) }) {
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

                    val weeks = totalCells / 7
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
                                    val date = displayedMonth.atDay(dayNumber)
                                    val rawPhase = CycleForecastEngine.phaseForDate(
                                        date = date,
                                        periods = confirmedPeriods,
                                        forecast = uiState.forecast,
                                        usualCycleLength = effectiveCycleLength,
                                        periodDurationDays = effectiveDuration
                                    )
                                    val phase = maskFertilityIfDisabled(rawPhase, appPreferences.showFertilityPhases)
                                    val isSelected = date == selectedDate
                                    val isToday = date == uiState.today

                                    CalendarDayCell(
                                        date = date,
                                        phase = phase,
                                        isSelected = isSelected,
                                        isToday = isToday,
                                        onClick = { selectedDate = date },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LegendItem(
                            label = "Confirmed period",
                            fillColor = LunaraColors.PeriodRose
                        )
                        LegendItem(
                            label = "Predicted period",
                            fillColor = LunaraColors.PredictedRoseTint,
                            dashedBorderColor = LunaraColors.PredictedRose
                        )
                        if (appPreferences.showFertilityPhases) {
                            LegendItem(
                                label = "High pregnancy chance",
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
                    }
                }
            }
        }

        item {
            SelectedDayInsightCard(
                selectedDate = selectedDate,
                phase = selectedPhase,
                periodForDate = periodForDate,
                compactMode = appPreferences.compactMode,
                onCreatePeriodOnDate = onCreatePeriodOnDate,
                onEditPeriod = onEditPeriod,
                onDeletePeriod = onDeletePeriod
            )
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
    compactMode: Boolean,
    onCreatePeriodOnDate: (LocalDate) -> Unit,
    onEditPeriod: (PeriodRecord) -> Unit,
    onDeletePeriod: (PeriodRecord) -> Unit
) {
    val phaseBadge = phaseVisuals(phase)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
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
    isSelected: Boolean,
    isToday: Boolean,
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
    }

    val targetBgColor = when (phase) {
        CyclePhase.CONFIRMED_PERIOD -> LunaraColors.PeriodRose
        CyclePhase.PREDICTED_PERIOD -> LunaraColors.PredictedRoseTint
        CyclePhase.HIGH_PREGNANCY_CHANCE -> LunaraColors.CareSageTint
        CyclePhase.FOLLICULAR -> LunaraColors.IndigoTint
        CyclePhase.LUTEAL -> LunaraColors.LunarGold.copy(alpha = 0.55f)
        CyclePhase.NONE -> if (isSelected) LunaraColors.IndigoTint else Color.Transparent
    }
    val targetTextColor = when {
        phase == CyclePhase.CONFIRMED_PERIOD -> Color.White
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

private fun phaseVisuals(phase: CyclePhase): PhaseVisualMeta {
    return when (phase) {
        CyclePhase.CONFIRMED_PERIOD -> PhaseVisualMeta(
            title = "Confirmed Period",
            description = "Logged menstrual flow day.",
            pillBg = LunaraColors.PeriodRoseTint,
            pillBorder = LunaraColors.PeriodRose,
            pillText = LunaraColors.PeriodRose
        )
        CyclePhase.PREDICTED_PERIOD -> PhaseVisualMeta(
            title = "Predicted Period",
            description = "Estimated menstrual window based on your cycle history (planning estimate only).",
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
