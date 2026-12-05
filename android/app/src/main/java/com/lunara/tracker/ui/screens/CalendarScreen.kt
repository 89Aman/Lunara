package com.lunara.tracker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import com.lunara.tracker.model.PeriodRecord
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

@Composable
fun CalendarScreen(
    uiState: TrackerUiState,
    onCreatePeriodOnDate: (LocalDate) -> Unit,
    onEditPeriod: (PeriodRecord) -> Unit,
    onDeletePeriod: (PeriodRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    var displayedMonth by remember { mutableStateOf(YearMonth.from(uiState.today)) }
    var selectedDate by remember { mutableStateOf(uiState.today) }

    val confirmedPeriods = uiState.activePeriods
    val predictedStart = uiState.forecast.predictedStartOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val windowStart = uiState.forecast.windowStartOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val windowEnd = uiState.forecast.windowEndOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    val periodForDate = remember(confirmedPeriods, selectedDate) {
        findPeriodContaining(confirmedPeriods, selectedDate)
    }

    val daysInMonth = displayedMonth.lengthOfMonth()
    val firstDayOffset = displayedMonth.atDay(1).dayOfWeek.value % 7
    val totalCells = ((firstDayOffset + daysInMonth + 6) / 7) * 7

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
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
                border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                    val isConfirmed = findPeriodContaining(confirmedPeriods, date) != null
                                    val isPredicted = !isConfirmed && isDateInPredicted(date, predictedStart, windowStart, windowEnd)
                                    val isSelected = date == selectedDate
                                    val isToday = date == uiState.today

                                    CalendarDayCell(
                                        date = date,
                                        isConfirmed = isConfirmed,
                                        isPredicted = isPredicted,
                                        isSelected = isSelected,
                                        isToday = isToday,
                                        onClick = { selectedDate = date },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendItem(
                            label = "Confirmed period (solid)",
                            solid = true
                        )
                        LegendItem(
                            label = "Estimated next start (dotted)",
                            solid = false
                        )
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
                        text = selectedDate.format(SelectedDateFormatter),
                        style = MaterialTheme.typography.titleLarge,
                        color = LunaraColors.InkPrimary
                    )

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
                        val isPredicted = isDateInPredicted(selectedDate, predictedStart, windowStart, windowEnd)
                        Text(
                            text = if (isPredicted) {
                                "Estimated next-start window (planning estimate only)."
                            } else {
                                "No confirmed period on this date."
                            },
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
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    isConfirmed: Boolean,
    isPredicted: Boolean,
    isSelected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = buildString {
        append(date.format(SelectedDateFormatter))
        if (isToday) append(", today")
        if (isConfirmed) append(", confirmed period")
        else if (isPredicted) append(", estimated next start")
    }

    val bgColor = when {
        isConfirmed -> LunaraColors.PeriodRose
        isPredicted -> LunaraColors.PredictedRoseTint
        isSelected -> LunaraColors.IndigoTint
        else -> Color.Transparent
    }
    val textColor = when {
        isConfirmed -> Color.White
        isSelected -> LunaraColors.IndigoDeep
        else -> LunaraColors.InkPrimary
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(bgColor)
            .then(
                if (isPredicted) {
                    Modifier.drawBehind {
                        drawCircle(
                            color = LunaraColors.PredictedRose,
                            style = Stroke(
                                width = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                            )
                        )
                    }
                } else {
                    Modifier
                }
            )
            .then(
                if (isSelected) {
                    Modifier.border(2.dp, LunaraColors.IndigoDeep, CircleShape)
                } else if (isToday && !isConfirmed) {
                    Modifier.border(1.dp, LunaraColors.IndigoSoft, CircleShape)
                } else {
                    Modifier
                }
            )
            .semantics { contentDescription = label }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isSelected || isToday || isConfirmed) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = textColor
        )
    }
}

@Composable
private fun LegendItem(label: String, solid: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(if (solid) LunaraColors.PeriodRose else LunaraColors.PredictedRoseTint)
                .then(
                    if (!solid) {
                        Modifier.drawBehind {
                            drawCircle(
                                color = LunaraColors.PredictedRose,
                                style = Stroke(
                                    width = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f)
                                )
                            )
                        }
                    } else {
                        Modifier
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

private fun findPeriodContaining(periods: List<PeriodRecord>, date: LocalDate): PeriodRecord? {
    return periods.firstOrNull { period ->
        val start = runCatching { LocalDate.parse(period.startsOn) }.getOrNull() ?: return@firstOrNull false
        val end = period.endsOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: start
        !date.isBefore(start) && !date.isAfter(end)
    }
}

private fun isDateInPredicted(
    date: LocalDate,
    predictedStart: LocalDate?,
    windowStart: LocalDate?,
    windowEnd: LocalDate?
): Boolean {
    if (windowStart != null && windowEnd != null) {
        return !date.isBefore(windowStart) && !date.isAfter(windowEnd)
    }
    return predictedStart != null && date == predictedStart
}
