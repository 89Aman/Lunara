package com.lunara.tracker.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lunara.tracker.ui.components.LunaraCrescentMark
import com.lunara.tracker.ui.components.LunaraWordmark
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.viewmodel.AuthStep

@Composable
fun AuthScreen(
    authStep: AuthStep,
    pendingEmail: String,
    loading: Boolean,
    errorMessage: String?,
    infoMessage: String?,
    hasPendingInvite: Boolean,
    onGoogleSignIn: () -> Unit,
    onSendOtp: (String) -> Unit,
    onVerifyOtp: (String) -> Unit,
    onChangeEmail: () -> Unit,
    modifier: Modifier = Modifier
) {
    var emailInput by rememberSaveable { mutableStateOf(pendingEmail) }
    var otpInput by rememberSaveable { mutableStateOf("") }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        LunaraColors.IndigoDeep,
                        LunaraColors.IndigoNight,
                        LunaraColors.IndigoMid
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stars = listOf(
                Triple(0.16f, 0.12f, 2.2f),
                Triple(0.82f, 0.16f, 2.8f),
                Triple(0.28f, 0.25f, 1.8f),
                Triple(0.74f, 0.30f, 2.0f)
            )
            stars.forEach { (xFrac, yFrac, radius) ->
                drawCircle(
                    color = LunaraColors.StarGlow.copy(alpha = 0.28f),
                    radius = radius.dp.toPx(),
                    center = Offset(size.width * xFrac, size.height * yFrac)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            LunaraCrescentMark(
                size = 96.dp,
                crescentColor = LunaraColors.LunarGold,
                starColor = LunaraColors.StarGlow,
                showGlow = true
            )
            Spacer(modifier = Modifier.height(16.dp))
            LunaraWordmark(color = Color.White, large = true)
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (hasPendingInvite) {
                    "Sign in with your verified email to accept this partner invite."
                } else {
                    "Private cycle tracking, transparent estimates, and consent-based partner sharing."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = LunaraColors.StarGlow.copy(alpha = 0.9f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(28.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (authStep == AuthStep.RESTORING) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = LunaraColors.IndigoNight)
                        }
                    } else if (authStep == AuthStep.ENTER_EMAIL) {
                        Text(
                            text = "Sign in to Lunara",
                            style = MaterialTheme.typography.titleLarge,
                            color = LunaraColors.InkPrimary
                        )
                        Text(
                            text = "Sign in with Google or an email verification code/link. An account is required for owners and partners.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LunaraColors.InkSecondary
                        )
                        OutlinedButton(
                            onClick = onGoogleSignIn,
                            enabled = !loading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(25.dp),
                            border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
                        ) {
                            Text("Continue with Google", color = LunaraColors.InkPrimary)
                        }
                        HorizontalDivider(color = LunaraColors.OutlineSoft)
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it },
                            label = { Text("Email address") },
                            placeholder = { Text("you@example.com") },
                            singleLine = true,
                            enabled = !loading,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (errorMessage != null) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LunaraColors.PeriodRose
                            )
                        }
                        Button(
                            onClick = { onSendOtp(emailInput) },
                            enabled = !loading && emailInput.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(25.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                        ) {
                            if (loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("Send sign-in link")
                            }
                        }
                    } else {
                        Text(
                            text = "Check your email",
                            style = MaterialTheme.typography.titleLarge,
                            color = LunaraColors.InkPrimary
                        )
                        Text(
                            text = infoMessage ?: "Tap the sign-in link sent to $pendingEmail. Lunara will open and sign you in automatically.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LunaraColors.InkSecondary
                        )
                        OutlinedTextField(
                            value = otpInput,
                            onValueChange = { otpInput = it.filter { ch -> ch.isDigit() }.take(8) },
                            label = { Text("Optional 6-digit code (if shown in email)") },
                            placeholder = { Text("123456") },
                            singleLine = true,
                            enabled = !loading,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (errorMessage != null) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LunaraColors.PeriodRose
                            )
                        }
                        Button(
                            onClick = { onVerifyOtp(otpInput) },
                            enabled = !loading && otpInput.length >= 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(25.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                        ) {
                            if (loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("Verify & continue")
                            }
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TextButton(
                                onClick = { onSendOtp(pendingEmail) },
                                enabled = !loading
                            ) {
                                Text("Resend code", color = LunaraColors.IndigoNight)
                            }
                            TextButton(
                                onClick = {
                                    otpInput = ""
                                    onChangeEmail()
                                },
                                enabled = !loading
                            ) {
                                Text("Use a different email", color = LunaraColors.InkSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}
