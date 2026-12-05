package com.lunara.tracker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lunara.tracker.ui.components.LunaraBrandHeader
import com.lunara.tracker.ui.theme.LunaraColors
import java.time.LocalDate

@Composable
fun OnboardingScreen(
    submitting: Boolean,
    errorMessage: String?,
    onComplete: (startDate: String?, usualCycleLength: Int?) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val today = LocalDate.now()
    var startDateInput by rememberSaveable { mutableStateOf("") }
    var cycleLengthInput by rememberSaveable { mutableStateOf("") }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }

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
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LunaraBrandHeader()
            TextButton(onClick = onSignOut, enabled = !submitting) {
                Text("Sign out", color = LunaraColors.InkSecondary)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Set up your tracker",
                style = MaterialTheme.typography.headlineLarge,
                color = LunaraColors.IndigoDeep
            )
            Text(
                text = "Both fields are optional. Leave either blank to start without fabricated dates.",
                style = MaterialTheme.typography.bodyLarge,
                color = LunaraColors.InkSecondary
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
            border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Last confirmed period start (optional)",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary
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
                    value = startDateInput,
                    onValueChange = { startDateInput = it; localError = null },
                    label = { Text("Start date (YYYY-MM-DD)") },
                    placeholder = { Text(today.toString()) },
                    singleLine = true,
                    enabled = !submitting,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "Usual cycle length in days (optional)",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.InkPrimary
                )
                Text(
                    text = "Used with a single confirmed start to show an initial planning estimate.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.InkSecondary
                )
                OutlinedTextField(
                    value = cycleLengthInput,
                    onValueChange = {
                        cycleLengthInput = it.filter { ch -> ch.isDigit() }.take(2)
                        localError = null
                    },
                    label = { Text("Days (15–90)") },
                    placeholder = { Text("e.g. 28") },
                    singleLine = true,
                    enabled = !submitting,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                val displayError = localError ?: errorMessage
                if (displayError != null) {
                    Text(
                        text = displayError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LunaraColors.PeriodRose
                    )
                }

                Button(
                    onClick = {
                        val trimmedDate = startDateInput.trim().takeIf { it.isNotEmpty() }
                        if (trimmedDate != null && runCatching { LocalDate.parse(trimmedDate) }.isFailure) {
                            localError = "Enter a valid YYYY-MM-DD date or leave it blank."
                            return@Button
                        }
                        val parsedLength = cycleLengthInput.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
                        if (cycleLengthInput.isNotBlank() && (parsedLength == null || parsedLength !in 15..90)) {
                            localError = "Cycle length must be between 15 and 90 days."
                            return@Button
                        }
                        onComplete(trimmedDate, parsedLength)
                    },
                    enabled = !submitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                ) {
                    if (submitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Continue to Today")
                    }
                }
            }
        }
    }
}
