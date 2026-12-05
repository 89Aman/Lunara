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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lunara.tracker.ui.components.LunaraCrescentMark
import com.lunara.tracker.ui.components.LunaraWordmark
import com.lunara.tracker.ui.theme.LunaraColors

@Composable
fun WelcomeScreen(
    hasExistingLogs: Boolean,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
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
                Triple(0.16f, 0.14f, 2.2f),
                Triple(0.82f, 0.18f, 2.8f),
                Triple(0.28f, 0.29f, 1.8f),
                Triple(0.74f, 0.34f, 2.0f),
                Triple(0.14f, 0.52f, 1.6f),
                Triple(0.88f, 0.56f, 2.4f),
                Triple(0.22f, 0.72f, 2.0f),
                Triple(0.79f, 0.70f, 1.7f)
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
                .padding(horizontal = 28.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                LunaraCrescentMark(
                    size = 132.dp,
                    crescentColor = LunaraColors.LunarGold,
                    starColor = LunaraColors.StarGlow,
                    showGlow = true
                )
                Spacer(modifier = Modifier.height(24.dp))
                LunaraWordmark(
                    color = Color.White,
                    large = true
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Calm cycle rhythm, forecasts, and private partner snapshots.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = LunaraColors.StarGlow.copy(alpha = 0.88f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onContinue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LunaraColors.LunarGold,
                        contentColor = LunaraColors.IndigoDeep
                    )
                ) {
                    Text(
                        text = if (hasExistingLogs) "Continue to Cycle" else "Begin Tracking",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
                Text(
                    text = "Stored locally on your device. No account required.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.StarGlow.copy(alpha = 0.65f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
