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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
    onEditDate: (LocalDate) -> Unit,
    onDeleteDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    var displayedMonth by remember { mutableStateOf(YearMonth.from(uiState.today)) }
    var selectedDate by remember { mutableStateOf(uiState.today) }

    val daysInMonth = displayedMonth.lengthOfMonth()
    val firstDayOffset = displayedMonth.atDay(1).dayOfWeek.value % 7
    val totalCells = ((firstDayOffset + daysInMonth + 6) / 7) * 7
    val selectedLog = uiState.logs[selectedDate]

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

                    for (weekStart in 0 until totalCells step 7) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (dayOffset in 0 until 7) {
                                val cellIndex = weekStart + dayOffset
                                val dayNumber = cellIndex - firstDayOffset + 1
                                if (dayNumber in 1..daysInMonth) {
                                    val date = displayedMonth.atDay(dayNumber)
                                    val log = uiState.logs[date]
                                    val isLoggedPeriod = log?.flow?.isPeriodFlow == true
                                    val isPredictedPeriod = uiState.forecast.predictedPeriods.any {
                                        it.contains(date)
                                    }
                                    val isFertile = uiState.forecast.fertileWindow?.contains(date) == true
                                    val isOvulation = uiState.forecast.ovulationDate == date
                                    val hasOtherLog = log != null && !isLoggedPeriod
                                    val isToday = date == uiState.today
                                    val isSelected = date == selectedDate

                                    CalendarDayCell(
                                        dayNumber = dayNumber,
                                        isLoggedPeriod = isLoggedPeriod,
                                        isPredictedPeriod = isPredictedPeriod,
                                        isFertile = isFertile,
                                        isOvulation = isOvulation,
                                        hasOtherLog = hasOtherLog,
                                        isToday = isToday,
                                        isSelected = isSelected,
                                        onClick = { selectedDate = date },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        LegendItem(color = LunaraColors.PeriodRose, label = "Period")
                        LegendItem(color = LunaraColors.PredictedRoseTint, label = "Predicted", border = LunaraColors.PredictedRose)
                        LegendItem(color = LunaraColors.FertileTealTint, label = "Fertile", border = LunaraColors.FertileTeal)
                        LegendItem(color = LunaraColors.IndigoSoft, label = "Logged")
                    }
                }
            }
        }

        item {
            SelectedDateCard(
                date = selectedDate,
                uiState = uiState,
                hasLog = selectedLog != null,
                onEdit = { onEditDate(selectedDate) },
                onDelete = { onDeleteDate(selectedDate) }
            )
        }
    }
}

@Composable
private fun CalendarDayCell(
    dayNumber: Int,
    isLoggedPeriod: Boolean,
    isPredictedPeriod: Boolean,
    isFertile: Boolean,
    isOvulation: Boolean,
    hasOtherLog: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor = when {
        isLoggedPeriod -> LunaraColors.PeriodRose
        isPredictedPeriod -> LunaraColors.PredictedRoseTint
        isFertile -> LunaraColors.FertileTealTint
        else -> Color.Transparent
    }
    val textColor = when {
        isLoggedPeriod -> Color.White
        isPredictedPeriod -> LunaraColors.PeriodRose
        isFertile -> LunaraColors.FertileTeal
        else -> LunaraColors.InkPrimary
    }
    val borderColor = when {
        isSelected -> LunaraColors.IndigoDeep
        isToday -> LunaraColors.IndigoSoft
        isPredictedPeriod && !isLoggedPeriod -> LunaraColors.PredictedRose
        else -> Color.Transparent
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(backgroundColor)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = borderColor,
                        shape = CircleShape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = dayNumber.toString(),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (isSelected || isToday || isLoggedPeriod) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Normal
                    }
                ),
                color = textColor
            )
            if (hasOtherLog || isOvulation) {
                Spacer(modifier = Modifier.height(1.dp))
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(
                            if (isOvulation) LunaraColors.FertileTeal else LunaraColors.IndigoSoft
                        )
                )
            }
        }
    }
}

@Composable
private fun LegendItem(
    color: Color,
    label: String,
    border: Color? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
                .then(
                    if (border != null) {
                        Modifier.border(1.dp, border, CircleShape)
                    } else {
                        Modifier
                    }
                )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LunaraColors.InkSecondary
        )
    }
}

@Composable
private fun SelectedDateCard(
    date: LocalDate,
    uiState: TrackerUiState,
    hasLog: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val log = uiState.logs[date]
    val tags = buildList {
        if (log?.flow?.isPeriodFlow == true) add("Logged Period (${log.flow.label})")
        if (uiState.forecast.predictedPeriods.any { it.contains(date) }) add("Predicted Period")
        if (uiState.forecast.ovulationDate == date) {
            add("Estimated Ovulation")
        } else if (uiState.forecast.fertileWindow?.contains(date) == true) {
            add("Fertile Window")
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
        border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = date.format(SelectedDateFormatter),
                style = MaterialTheme.typography.titleMedium,
                color = LunaraColors.InkPrimary
            )

            if (tags.isNotEmpty()) {
                Text(
                    text = tags.joinToString(" • "),
                    style = MaterialTheme.typography.labelMedium,
                    color = LunaraColors.IndigoSoft
                )
            }

            if (log != null) {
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
            } else {
                Text(
                    text = "No log recorded for this date.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.InkSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LunaraColors.IndigoNight
                    )
                ) {
                    Text(if (hasLog) "Edit Log" else "Log Date")
                }
                if (hasLog) {
                    OutlinedButton(
                        onClick = onDelete,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, LunaraColors.PeriodRose),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = LunaraColors.PeriodRose
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete log",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Delete")
                    }
                }
            }
        }
    }
}
