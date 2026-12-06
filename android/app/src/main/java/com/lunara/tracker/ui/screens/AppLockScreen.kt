package com.lunara.tracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lunara.tracker.ui.theme.LunaraColors

@Composable
fun AppLockScreen(
    biometricsAvailable: Boolean,
    biometricsEnabled: Boolean,
    onVerifyPin: (String) -> Boolean,
    onRequestBiometrics: () -> Unit,
    biometricError: String? = null
) {
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(biometricsAvailable, biometricsEnabled) {
        if (biometricsAvailable && biometricsEnabled) {
            onRequestBiometrics()
        }
    }

    val activeError = errorMessage ?: biometricError

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(LunaraColors.IndigoDeep, LunaraColors.IndigoNight)
                )
            )
            .padding(horizontal = 28.dp, vertical = 36.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Surface(
                color = LunaraColors.IndigoMid.copy(alpha = 0.65f),
                shape = CircleShape,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = LunaraColors.LunarGold,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Lunara is Locked",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = "Enter your 4–6 digit PIN to continue",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.StarGlow
                )
            }

            // PIN dot indicator (up to 6 dots)
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until 6) {
                    val filled = i < enteredPin.length
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(if (filled) LunaraColors.LunarGold else Color.Transparent)
                            .border(
                                width = 1.5.dp,
                                color = if (filled) LunaraColors.LunarGold else LunaraColors.StarGlow.copy(alpha = 0.5f),
                                shape = CircleShape
                            )
                    )
                }
            }

            if (activeError != null) {
                Text(
                    text = activeError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.PredictedRose
                )
            } else {
                Spacer(modifier = Modifier.height(19.dp))
            }

            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9")
            )

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                rows.forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        row.forEach { digit ->
                            KeypadCircleButton(
                                label = digit,
                                onClick = {
                                    if (enteredPin.length < 6) {
                                        enteredPin += digit
                                        errorMessage = null
                                    }
                                }
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (biometricsAvailable && biometricsEnabled) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(LunaraColors.IndigoMid.copy(alpha = 0.45f))
                                .clickable(onClick = onRequestBiometrics),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Fingerprint,
                                contentDescription = "Unlock with biometrics",
                                tint = LunaraColors.LunarGold,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(68.dp))
                    }

                    KeypadCircleButton(
                        label = "0",
                        onClick = {
                            if (enteredPin.length < 6) {
                                enteredPin += "0"
                                errorMessage = null
                            }
                        }
                    )

                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .clickable(enabled = enteredPin.isNotEmpty()) {
                                enteredPin = enteredPin.dropLast(1)
                                errorMessage = null
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Backspace,
                            contentDescription = "Delete digit",
                            tint = LunaraColors.StarGlow,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val ok = onVerifyPin(enteredPin)
                    if (!ok) {
                        errorMessage = "Incorrect PIN. Please try again."
                        enteredPin = ""
                    }
                },
                enabled = enteredPin.length in 4..6,
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LunaraColors.LunarGold,
                    contentColor = LunaraColors.IndigoDeep
                )
            ) {
                Text("Unlock", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun KeypadCircleButton(
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(68.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 24.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White
        )
    }
}
