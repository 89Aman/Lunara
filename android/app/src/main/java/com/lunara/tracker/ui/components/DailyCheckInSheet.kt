package com.lunara.tracker.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.lunara.tracker.model.DailyLogRecord
import com.lunara.tracker.model.FlowLevel
import com.lunara.tracker.model.MoodBit
import com.lunara.tracker.model.PainLevel
import com.lunara.tracker.model.SymptomBit
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.ui.theme.LunaraMotion
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SheetDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DailyCheckInSheet(
    date: LocalDate,
    existingLog: DailyLogRecord?,
    onDismiss: () -> Unit,
    onSave: (
        flow: Int,
        pain: Int,
        moodMask: Int,
        symptomMask: Int,
        customTags: List<String>,
        note: String?
    ) -> Unit,
    onClear: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current

    var selectedFlow by remember(date, existingLog) { mutableIntStateOf(existingLog?.flow ?: 0) }
    var selectedPain by remember(date, existingLog) { mutableIntStateOf(existingLog?.pain ?: 0) }
    var moodMask by remember(date, existingLog) { mutableIntStateOf(existingLog?.moodMask ?: 0) }
    var symptomMask by remember(date, existingLog) { mutableIntStateOf(existingLog?.symptomMask ?: 0) }
    val customTags = remember(date, existingLog) {
        mutableStateListOf<String>().apply {
            addAll(existingLog?.customTags.orEmpty())
        }
    }
    var tagInput by remember { mutableStateOf("") }
    var note by remember(date, existingLog) { mutableStateOf(existingLog?.note.orEmpty()) }

    var showAllMoods by remember(date, existingLog) {
        mutableStateOf(MoodBit.entries.drop(6).any { ((existingLog?.moodMask ?: 0) and it.mask) != 0 })
    }
    var showAllSymptoms by remember(date, existingLog) {
        mutableStateOf(SymptomBit.entries.drop(6).any { ((existingLog?.symptomMask ?: 0) and it.mask) != 0 })
    }
    var showTagsAndNote by remember(date, existingLog) {
        mutableStateOf(!existingLog?.customTags.isNullOrEmpty() || !existingLog?.note.isNullOrBlank())
    }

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
                    .animateContentSize(animationSpec = LunaraMotion.standardTween())
                    .padding(horizontal = 22.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Daily Check-in",
                        style = MaterialTheme.typography.titleLarge,
                        color = LunaraColors.IndigoDeep
                    )
                    Text(
                        text = date.format(SheetDateFormatter),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LunaraColors.InkSecondary
                    )
                }
                if (existingLog != null && existingLog.hasAnyData && onClear != null) {
                    TextButton(onClick = onClear) {
                        Text("Clear Day", color = LunaraColors.PeriodRose)
                    }
                }
            }

            // Flow selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Flow",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FlowLevel.entries.forEach { level ->
                        val selected = selectedFlow == level.code
                        FilterChip(
                            selected = selected,
                            onClick = { selectedFlow = level.code },
                            label = { Text(level.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (level == FlowLevel.SPOTTING) {
                                    LunaraColors.PredictedRose
                                } else {
                                    LunaraColors.PeriodRose
                                },
                                selectedLabelColor = Color.White,
                                containerColor = LunaraColors.SurfaceSubtle,
                                labelColor = LunaraColors.InkPrimary
                            )
                        )
                    }
                }
                if (selectedFlow == FlowLevel.SPOTTING.code) {
                    Text(
                        text = "Spotting is tracked separately from a full confirmed period.",
                        style = MaterialTheme.typography.labelMedium,
                        color = LunaraColors.PeriodRose
                    )
                }
            }

            // Pain selector (0-4)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Pain Intensity",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PainLevel.entries.forEach { level ->
                        val selected = selectedPain == level.code
                        FilterChip(
                            selected = selected,
                            onClick = { selectedPain = level.code },
                            label = { Text("${level.code} · ${level.label}") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LunaraColors.IndigoNight,
                                selectedLabelColor = Color.White,
                                containerColor = LunaraColors.SurfaceSubtle,
                                labelColor = LunaraColors.InkPrimary
                            )
                        )
                    }
                }
            }

            // Mood chips (progressive disclosure)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Mood",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary
                )
                val visibleMoods = if (showAllMoods) MoodBit.entries else MoodBit.entries.take(6)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    visibleMoods.forEach { mood ->
                        val selected = (moodMask and mood.mask) != 0
                        FilterChip(
                            selected = selected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                moodMask = if (selected) moodMask and mood.mask.inv() else moodMask or mood.mask
                            },
                            label = { Text(mood.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LunaraColors.IndigoMid,
                                selectedLabelColor = Color.White,
                                containerColor = LunaraColors.SurfaceSubtle,
                                labelColor = LunaraColors.InkPrimary
                            )
                        )
                    }
                    if (MoodBit.entries.size > 6) {
                        FilterChip(
                            selected = false,
                            onClick = { showAllMoods = !showAllMoods },
                            label = { Text(if (showAllMoods) "Less" else "+${MoodBit.entries.size - 6} more") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.Transparent,
                                labelColor = LunaraColors.IndigoNight
                            )
                        )
                    }
                }
            }

            // Symptom chips (progressive disclosure)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Symptoms",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary
                )
                val visibleSymptoms = if (showAllSymptoms) SymptomBit.entries else SymptomBit.entries.take(6)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    visibleSymptoms.forEach { symptom ->
                        val selected = (symptomMask and symptom.mask) != 0
                        FilterChip(
                            selected = selected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                symptomMask = if (selected) symptomMask and symptom.mask.inv() else symptomMask or symptom.mask
                            },
                            label = { Text(symptom.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LunaraColors.CareSage,
                                selectedLabelColor = Color.White,
                                containerColor = LunaraColors.SurfaceSubtle,
                                labelColor = LunaraColors.InkPrimary
                            )
                        )
                    }
                    if (SymptomBit.entries.size > 6) {
                        FilterChip(
                            selected = false,
                            onClick = { showAllSymptoms = !showAllSymptoms },
                            label = { Text(if (showAllSymptoms) "Less" else "+${SymptomBit.entries.size - 6} more") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.Transparent,
                                labelColor = LunaraColors.IndigoNight
                            )
                        )
                    }
                }
            }

            // Collapsible Custom Tags & Private Note
            Surface(
                color = LunaraColors.SurfaceSubtle,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showTagsAndNote = !showTagsAndNote }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = LunaraColors.InkSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (customTags.isEmpty() && note.isBlank()) {
                                "Add tag or private note"
                            } else {
                                "Tags (${customTags.size}) & Private Note"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = LunaraColors.InkPrimary
                        )
                    }
                    Icon(
                        imageVector = if (showTagsAndNote) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = LunaraColors.InkSecondary
                    )
                }
            }

            AnimatedVisibility(visible = showTagsAndNote) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Custom tags (up to 10, max 32 chars)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Custom Tags (${customTags.size}/10)",
                            style = MaterialTheme.typography.labelLarge,
                            color = LunaraColors.InkPrimary
                        )
                        if (customTags.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                customTags.forEach { tag ->
                                    InputChip(
                                        selected = true,
                                        onClick = { customTags.remove(tag) },
                                        label = { Text(tag) },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "Remove $tag",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        colors = InputChipDefaults.inputChipColors(
                                            selectedContainerColor = LunaraColors.IndigoTint,
                                            selectedLabelColor = LunaraColors.IndigoDeep,
                                            selectedTrailingIconColor = LunaraColors.IndigoDeep
                                        )
                                    )
                                }
                            }
                        }
                        if (customTags.size < 10) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = tagInput,
                                    onValueChange = { if (it.length <= 32) tagInput = it },
                                    placeholder = { Text("Add tag (e.g. Pilates, Tea)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                OutlinedButton(
                                    onClick = {
                                        val cleaned = tagInput.trim().take(32)
                                        if (cleaned.isNotEmpty() && !customTags.any { it.equals(cleaned, ignoreCase = true) }) {
                                            customTags.add(cleaned)
                                            tagInput = ""
                                        }
                                    },
                                    enabled = tagInput.trim().isNotEmpty(),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, LunaraColors.IndigoNight)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = "Add tag",
                                        tint = LunaraColors.IndigoNight,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Private note
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Private Note",
                                style = MaterialTheme.typography.labelLarge,
                                color = LunaraColors.InkPrimary
                            )
                            Text(
                                text = "${note.length}/500",
                                style = MaterialTheme.typography.labelMedium,
                                color = LunaraColors.InkMuted
                            )
                        }
                        OutlinedTextField(
                            value = note,
                            onValueChange = { if (it.length <= 500) note = it },
                            placeholder = { Text("Encrypted on device. Never shared with partners.") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            }

            // Sticky bottom Save bar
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
                        ) {
                            Text("Cancel", color = LunaraColors.InkSecondary)
                        }
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSave(
                                    selectedFlow,
                                    selectedPain,
                                    moodMask,
                                    symptomMask,
                                    customTags.toList(),
                                    note.trim().takeIf { it.isNotEmpty() }
                                )
                            },
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                        ) {
                            Text("Save Check-in")
                        }
                    }
                }
            }
        }
    }
}
