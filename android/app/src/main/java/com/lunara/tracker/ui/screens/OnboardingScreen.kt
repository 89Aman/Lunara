package com.lunara.tracker.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lunara.tracker.model.UserProfile
import com.lunara.tracker.ui.components.LunaraBrandHeader
import com.lunara.tracker.ui.components.LunaraMascot
import com.lunara.tracker.ui.components.MascotMood
import com.lunara.tracker.ui.theme.LunaraColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private val OnboardingLanguages = listOf("English", "Hindi", "Spanish")

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    submitting: Boolean,
    errorMessage: String?,
    onCompleteOwner: (profile: UserProfile, startDate: String?, usualCycleLength: Int?) -> Unit,
    onCompletePartner: (profile: UserProfile, inviteCodeOrLink: String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    initialEmail: String = ""
) {
    val today = LocalDate.now()
    var step by rememberSaveable { mutableStateOf(0) }
    var name by rememberSaveable { mutableStateOf("") }
    var birthdayIso by rememberSaveable { mutableStateOf("") }
    var birthLocation by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf(initialEmail) }
    var language by rememberSaveable { mutableStateOf("English") }
    var quizTitle by rememberSaveable { mutableStateOf("") }
    var quizAnswersCsv by rememberSaveable { mutableStateOf("") }
    var isPartner by rememberSaveable { mutableStateOf(false) }
    var startDateInput by rememberSaveable { mutableStateOf("") }
    var cycleLengthInput by rememberSaveable { mutableStateOf("") }
    var inviteInput by rememberSaveable { mutableStateOf("") }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }
    var showBirthdayPicker by rememberSaveable { mutableStateOf(false) }

    fun buildProfile() = UserProfile(
        name = name.trim(),
        birthdayIso = birthdayIso.trim(),
        birthLocation = birthLocation.trim(),
        email = email.trim(),
        language = language,
        personalTypeTitle = quizTitle,
        quizAnswers = quizAnswersCsv.split(',').mapNotNull { it.toIntOrNull() },
        role = if (isPartner) "partner" else "owner"
    )

    val fieldColors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LunaraColors.IndigoNight,
        unfocusedBorderColor = LunaraColors.OutlineSoft,
        focusedLabelColor = LunaraColors.IndigoNight,
        cursorColor = LunaraColors.IndigoNight
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LunaraColors.MoonCream)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LunaraMascot(mood = MascotMood.CALM, size = 44.dp)
                LunaraBrandHeader()
            }
            TextButton(onClick = onSignOut, enabled = !submitting) {
                Text("Sign out", color = LunaraColors.InkSecondary)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            repeat(3) { i ->
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .background(
                            if (i <= step) LunaraColors.IndigoNight else LunaraColors.OutlineSoft,
                            RoundedCornerShape(2.dp)
                        )
                )
            }
        }

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val forward = targetState > initialState
                (slideInHorizontally { if (forward) it / 4 else -it / 4 } + fadeIn()) togetherWith
                    (slideOutHorizontally { if (forward) -it / 4 else it / 4 } + fadeOut())
            },
            label = "onboardingStep"
        ) { current ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (current) {
                    0 -> {
                        Text("About you", style = MaterialTheme.typography.headlineLarge, color = LunaraColors.IndigoDeep)
                        Text(
                            "Used for your zodiac and daily horoscope. Everything except your name is optional.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = LunaraColors.InkSecondary
                        )
                        OutlinedTextField(
                            value = name, onValueChange = { name = it; localError = null },
                            label = { Text("Name") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = fieldColors
                        )
                        OutlinedTextField(
                            value = birthdayIso, onValueChange = { birthdayIso = it; localError = null },
                            label = { Text("Birthday (YYYY-MM-DD)") }, placeholder = { Text("1996-05-14") },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(onClick = { showBirthdayPicker = true }) {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = "Pick birthday from calendar",
                                        tint = LunaraColors.IndigoNight
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = fieldColors
                        )
                        OutlinedTextField(
                            value = birthLocation, onValueChange = { birthLocation = it },
                            label = { Text("Birth location") }, placeholder = { Text("City, Country") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = fieldColors
                        )
                        OutlinedTextField(
                            value = email, onValueChange = { email = it },
                            label = { Text("Email") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = fieldColors
                        )
                        Text("Language", style = MaterialTheme.typography.labelLarge, color = LunaraColors.InkPrimary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OnboardingLanguages.forEach { lang ->
                                FilterChip(
                                    selected = language == lang,
                                    onClick = { language = lang },
                                    label = { Text(lang) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LunaraColors.IndigoNight,
                                        selectedLabelColor = Color.White,
                                        containerColor = LunaraColors.SurfaceSubtle,
                                        labelColor = LunaraColors.InkPrimary
                                    )
                                )
                            }
                        }
                        localError?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = LunaraColors.PeriodRose) }
                        PrimaryAction("Continue") {
                            val b = birthdayIso.trim()
                            if (b.isNotEmpty() && runCatching { LocalDate.parse(b) }.isFailure) {
                                localError = "Use YYYY-MM-DD, e.g. 1996-05-14, or leave it blank."
                            } else {
                                localError = null
                                step = 1
                            }
                        }
                    }

                    1 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Text(
                                "Your personal type",
                                style = MaterialTheme.typography.headlineLarge,
                                color = LunaraColors.IndigoDeep,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    quizTitle = ""
                                    quizAnswersCsv = ""
                                    step = 2
                                }
                            ) {
                                Text("Skip", color = LunaraColors.IndigoNight)
                            }
                        }
                        PersonalityQuiz(
                            language = language,
                            finishLabel = "Continue",
                            onFinished = { answers, type ->
                                quizTitle = type.title
                                quizAnswersCsv = answers.joinToString(",")
                                step = 2
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = { step = 0 }) { Text("Back", color = LunaraColors.InkSecondary) }
                            TextButton(
                                onClick = {
                                    quizTitle = ""
                                    quizAnswersCsv = ""
                                    step = 2
                                }
                            ) {
                                Text("Skip for now", color = LunaraColors.IndigoNight)
                            }
                        }
                    }

                    else -> {
                        Text("How will you use Lunara?", style = MaterialTheme.typography.headlineLarge, color = LunaraColors.IndigoDeep)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !isPartner,
                                onClick = { isPartner = false; localError = null },
                                label = { Text("Track my cycle") }
                            )
                            FilterChip(
                                selected = isPartner,
                                onClick = { isPartner = true; localError = null },
                                label = { Text("Join as Partner") }
                            )
                        }
                        if (!isPartner) {
                            Text(
                                "Optional. Leave blank to start without fabricated dates.",
                                style = MaterialTheme.typography.bodyMedium, color = LunaraColors.InkSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = startDateInput == today.toString(),
                                    onClick = { startDateInput = today.toString(); localError = null },
                                    label = { Text("Today") }
                                )
                                FilterChip(
                                    selected = startDateInput == today.minusDays(1).toString(),
                                    onClick = { startDateInput = today.minusDays(1).toString(); localError = null },
                                    label = { Text("Yesterday") }
                                )
                                FilterChip(
                                    selected = startDateInput.isEmpty(),
                                    onClick = { startDateInput = ""; localError = null },
                                    label = { Text("Skip") }
                                )
                            }
                            OutlinedTextField(
                                value = startDateInput, onValueChange = { startDateInput = it; localError = null },
                                label = { Text("Last period start (YYYY-MM-DD)") }, singleLine = true,
                                enabled = !submitting,
                                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = fieldColors
                            )
                            OutlinedTextField(
                                value = cycleLengthInput,
                                onValueChange = { cycleLengthInput = it.filter(Char::isDigit).take(2); localError = null },
                                label = { Text("Usual cycle length (15–90 days)") }, singleLine = true,
                                enabled = !submitting,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = fieldColors
                            )
                        } else {
                            Text(
                                "Enter the invite code or link your partner shared. Invites expire after 24 hours.",
                                style = MaterialTheme.typography.bodyMedium, color = LunaraColors.InkSecondary
                            )
                            OutlinedTextField(
                                value = inviteInput, onValueChange = { inviteInput = it; localError = null },
                                label = { Text("Invite code or link") }, singleLine = true,
                                enabled = !submitting,
                                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = fieldColors
                            )
                        }

                        val displayError = localError ?: errorMessage
                        displayError?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = LunaraColors.PeriodRose)
                        }

                        PrimaryAction(
                            label = if (isPartner) "Join as Partner" else "Continue to Today",
                            enabled = !submitting,
                            loading = submitting
                        ) {
                            if (isPartner) {
                                val code = inviteInput.trim()
                                if (code.isEmpty()) {
                                    localError = "Enter the invite code or link."
                                } else {
                                    onCompletePartner(buildProfile(), code)
                                }
                            } else {
                                val date = startDateInput.trim().takeIf { it.isNotEmpty() }
                                if (date != null && runCatching { LocalDate.parse(date) }.isFailure) {
                                    localError = "Enter a valid YYYY-MM-DD date or leave it blank."
                                    return@PrimaryAction
                                }
                                val len = cycleLengthInput.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
                                if (cycleLengthInput.isNotBlank() && (len == null || len !in 15..90)) {
                                    localError = "Cycle length must be between 15 and 90 days."
                                    return@PrimaryAction
                                }
                                onCompleteOwner(buildProfile(), date, len)
                            }
                        }
                        TextButton(onClick = { step = 1 }, enabled = !submitting) {
                            Text("Back", color = LunaraColors.InkSecondary)
                        }
                    }
                }
            }
        }
    }

    if (showBirthdayPicker) {
        val todayUtcMillis = remember(today) {
            today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val initialSelectedMillis = remember(birthdayIso, showBirthdayPicker) {
            runCatching { LocalDate.parse(birthdayIso.trim()) }
                .getOrNull()
                ?.takeIf { !it.isAfter(today) }
                ?.atStartOfDay(ZoneOffset.UTC)
                ?.toInstant()
                ?.toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialSelectedMillis,
            yearRange = 1920..today.year,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayUtcMillis
                override fun isSelectableYear(year: Int): Boolean = year in 1920..today.year
            }
        )
        DatePickerDialog(
            onDismissRequest = { showBirthdayPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            birthdayIso = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toString()
                            localError = null
                        }
                        showBirthdayPicker = false
                    }
                ) {
                    Text("OK", color = LunaraColors.IndigoNight)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBirthdayPicker = false }) {
                    Text("Cancel", color = LunaraColors.InkSecondary)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun PrimaryAction(
    label: String,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(26.dp),
        colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
        } else {
            Text(label)
        }
    }
}
