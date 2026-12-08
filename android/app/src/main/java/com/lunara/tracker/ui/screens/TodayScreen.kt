package com.lunara.tracker.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lunara.tracker.domain.CycleForecastEngine
import com.lunara.tracker.domain.WellnessEngine
import com.lunara.tracker.model.OwnerForecast
import com.lunara.tracker.model.PeriodRecord
import com.lunara.tracker.model.WellnessArticle
import com.lunara.tracker.ui.components.CycleVisualStage
import com.lunara.tracker.ui.components.LunaraBrandHeader
import com.lunara.tracker.ui.components.LunaraMascot
import com.lunara.tracker.ui.components.MascotMood
import com.lunara.tracker.ui.components.TodaySkeletonView
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.ui.theme.LunaraMotion
import com.lunara.tracker.ui.theme.rememberLunaraLayout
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
    onQuickLogToday: (flowCode: Int?, toggleCramps: Boolean) -> Unit = { _, _ -> },
    onOpenInsights: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    onTalkWithLumi: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier,
    isLoadingSkeleton: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    var selectedArticle by remember { mutableStateOf<WellnessArticle?>(null) }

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
            val usualLength = uiState.onboarding.usualCycleLength
                ?: uiState.appPreferences.preferredCycleLength
            val currentPhase = remember(
                uiState.today,
                uiState.periods,
                uiState.forecast,
                usualLength,
                uiState.appPreferences.periodDurationDays
            ) {
                CycleForecastEngine.phaseForDate(
                    date = uiState.today,
                    periods = uiState.periods,
                    forecast = uiState.forecast,
                    usualCycleLength = usualLength,
                    periodDurationDays = uiState.appPreferences.periodDurationDays
                )
            }
            val cycleDay = remember(uiState.today, uiState.activePeriods) {
                val latestStart = uiState.activePeriods
                    .mapNotNull { runCatching { LocalDate.parse(it.startsOn) }.getOrNull() }
                    .filter { !it.isAfter(uiState.today) }
                    .maxOrNull()
                latestStart?.let { ChronoUnit.DAYS.between(it, uiState.today).toInt() + 1 }
                    ?.takeIf { it in 1..120 }
            }
            val effectiveCycleLength = uiState.forecast.medianIntervalDays ?: usualLength
            val cycleStage = remember(currentPhase) { CycleVisualStage.fromPhase(currentPhase) }
            val delayedDays = remember(
                uiState.effectiveIrregularMode,
                uiState.today,
                uiState.forecast,
                uiState.periods
            ) {
                if (!uiState.effectiveIrregularMode) {
                    WellnessEngine.delayedPeriodDays(
                        today = uiState.today,
                        forecast = uiState.forecast,
                        periods = uiState.periods
                    )
                } else {
                    null
                }
            }

            val layout = rememberLunaraLayout()

            PullToRefreshBox(
                isRefreshing = uiState.syncLoading,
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
                        horizontal = layout.horizontalPadding,
                        vertical = layout.sectionSpacing
                    ),
                    verticalArrangement = Arrangement.spacedBy(layout.sectionSpacing)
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
                                    size = 48.dp,
                                    cycleStage = cycleStage,
                                    animated = false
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
                            irregularMode = uiState.effectiveIrregularMode,
                            cycleDay = cycleDay,
                            cycleLength = effectiveCycleLength
                        )
                    }

                    if (delayedDays != null && openPeriod == null) {
                        item {
                            DelayedPeriodCheckInCard(
                                delayedDays = delayedDays,
                                syncLoading = uiState.syncLoading,
                                onLogPeriodStart = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onLogStartToday()
                                },
                                onTalkWithLumi = onTalkWithLumi
                            )
                        }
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
                                        text = "Log Period",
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

                        // 1-tap quick check-in chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val currentFlow = todayLog?.flow ?: 0
                            val hasCramps = ((todayLog?.symptomMask ?: 0) and com.lunara.tracker.model.SymptomBit.CRAMPS.mask) != 0
                            val quickChips = listOf(
                                Triple("Light", currentFlow == com.lunara.tracker.model.FlowLevel.LIGHT.code) {
                                    onQuickLogToday(com.lunara.tracker.model.FlowLevel.LIGHT.code, false)
                                },
                                Triple("Medium", currentFlow == com.lunara.tracker.model.FlowLevel.MEDIUM.code) {
                                    onQuickLogToday(com.lunara.tracker.model.FlowLevel.MEDIUM.code, false)
                                },
                                Triple("Heavy", currentFlow == com.lunara.tracker.model.FlowLevel.HEAVY.code) {
                                    onQuickLogToday(com.lunara.tracker.model.FlowLevel.HEAVY.code, false)
                                },
                                Triple("Cramps", hasCramps) {
                                    onQuickLogToday(null, true)
                                }
                            )
                            quickChips.forEach { (label, active, action) ->
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        action()
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (active) LunaraColors.PeriodRoseTint else LunaraColors.SurfaceSubtle,
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) LunaraColors.PeriodRose.copy(alpha = 0.55f) else LunaraColors.OutlineSoft
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (active) LunaraColors.PeriodRose else LunaraColors.InkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        InsightsEntryRow(onOpenInsights = onOpenInsights)
                    }

                    if (uiState.wellnessFeed.articles.isNotEmpty()) {
                        item {
                            WomensHealthArticleStrip(
                                articles = uiState.wellnessFeed.articles,
                                onSelectArticle = { selectedArticle = it }
                            )
                        }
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
                                    text = "No confirmed periods logged yet. Tap Log Period or Log past date to begin.",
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

    val articleToRead = selectedArticle
    if (articleToRead != null) {
        ArticleReaderSheet(
            article = articleToRead,
            onDismiss = { selectedArticle = null }
        )
    }
}

@Composable
private fun DelayedPeriodCheckInCard(
    delayedDays: Int,
    syncLoading: Boolean,
    onLogPeriodStart: () -> Unit,
    onTalkWithLumi: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(LunaraMotion.CardRadius),
        border = LunaraMotion.CardBorder,
        colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Has your period started yet?",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary
                )
                Text(
                    text = "It's been $delayedDays day${if (delayedDays == 1) "" else "s"} since your estimated start date.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.InkSecondary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onLogPeriodStart,
                    enabled = !syncLoading,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    border = BorderStroke(1.dp, LunaraColors.PeriodRose.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "Log period",
                        style = MaterialTheme.typography.labelMedium,
                        color = LunaraColors.PeriodRose,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = onTalkWithLumi,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LunaraColors.IndigoTint,
                        contentColor = LunaraColors.IndigoDeep
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.size(5.dp))
                    Text(
                        text = "Talk with Lumi",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun WomensHealthArticleStrip(
    articles: List<WellnessArticle>,
    onSelectArticle: (WellnessArticle) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Women's Health",
            style = MaterialTheme.typography.titleLarge,
            color = LunaraColors.InkPrimary
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(end = 4.dp)
        ) {
            items(articles, key = { it.id }) { article ->
                Card(
                    modifier = Modifier
                        .width(248.dp)
                        .clickable { onSelectArticle(article) },
                    shape = RoundedCornerShape(LunaraMotion.CardRadius),
                    border = LunaraMotion.CardBorder,
                    colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 10f)
                                .clip(
                                    RoundedCornerShape(
                                        topStart = LunaraMotion.CardRadius,
                                        topEnd = LunaraMotion.CardRadius
                                    )
                                )
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            LunaraColors.IndigoTint,
                                            LunaraColors.PeriodRoseTint
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                                contentDescription = null,
                                tint = LunaraColors.IndigoSoft.copy(alpha = 0.55f),
                                modifier = Modifier.size(28.dp)
                            )
                            if (article.imageUrl.isNotBlank()) {
                                AsyncImage(
                                    model = article.imageUrl,
                                    contentDescription = article.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = LunaraColors.IndigoTint,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = article.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LunaraColors.IndigoDeep,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = "${article.readTimeMinutes} min read",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LunaraColors.InkMuted
                                )
                            }
                            Text(
                                text = article.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = LunaraColors.InkPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = article.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = LunaraColors.InkSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArticleReaderSheet(
    article: WellnessArticle,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LunaraColors.MoonCream
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = LunaraColors.IndigoTint,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = article.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = LunaraColors.IndigoDeep,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "${article.readTimeMinutes} min read · ${article.source}",
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaraColors.InkSecondary
                )
            }
            Text(
                text = article.title,
                style = MaterialTheme.typography.titleLarge,
                color = LunaraColors.InkPrimary
            )
            Text(
                text = article.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = LunaraColors.InkSecondary
            )
            if (article.url.isNotBlank()) {
                Button(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(article.url))
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                ) {
                    Text(
                        text = "Read full article at ${article.source}",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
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
                        text = "Your cycle patterns and doctor summary",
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
    irregularMode: Boolean = false,
    cycleDay: Int? = null,
    cycleLength: Int = 28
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

            if (cycleDay != null && cycleLength > 0) {
                val progress = (cycleDay.toFloat() / cycleLength.toFloat()).coerceIn(0.04f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "Day $cycleDay of $cycleLength",
                        style = MaterialTheme.typography.labelMedium,
                        color = LunaraColors.LunarGold
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(LunaraColors.StarGlow.copy(alpha = 0.22f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (openPeriod != null) LunaraColors.PeriodRose else LunaraColors.LunarGold)
                        )
                    }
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

                Text(
                    text = "Based on your logged cycles. Planning estimate only.",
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
