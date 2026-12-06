package com.lunara.tracker.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lunara.tracker.ui.components.LunaraRoundLogo
import com.lunara.tracker.ui.components.LunaraWordmark
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.viewmodel.AuthStep
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun AuthScreen(
    authStep: AuthStep,
    loading: Boolean,
    errorMessage: String?,
    hasPendingInvite: Boolean,
    onGoogleSignIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    var cardVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        cardVisible = true
    }

    val infiniteTransition = rememberInfiniteTransition(label = "auth_celestial_stars")
    val starPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "star_phase"
    )
    val driftPhase by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift_phase"
    )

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
                Triple(0.14f, 0.11f, 2.4f),
                Triple(0.84f, 0.14f, 3.0f),
                Triple(0.26f, 0.23f, 1.8f),
                Triple(0.74f, 0.27f, 2.2f),
                Triple(0.10f, 0.36f, 1.6f),
                Triple(0.90f, 0.38f, 1.9f),
                Triple(0.52f, 0.08f, 2.1f)
            )
            stars.forEachIndexed { index, (xFrac, yFrac, radius) ->
                val twinkle = 0.16f + 0.24f * ((sin(starPhase + index * 0.9f) + 1f) * 0.5f)
                val yOffset = driftPhase * (if (index % 2 == 0) 3.dp.toPx() else -2.5.dp.toPx())
                val center = Offset(size.width * xFrac, size.height * yFrac + yOffset)
                val color = if (index % 3 == 0) LunaraColors.LunarGold else LunaraColors.OutlineSoft

                drawCircle(
                    color = color.copy(alpha = twinkle),
                    radius = radius.dp.toPx(),
                    center = center
                )

                if (index % 2 == 1) {
                    val outer = radius.dp.toPx() * 2.1f
                    val inner = outer * 0.28f
                    val sparkle = Path().apply {
                        moveTo(center.x, center.y - outer)
                        lineTo(center.x + inner, center.y - inner)
                        lineTo(center.x + outer, center.y)
                        lineTo(center.x + inner, center.y + inner)
                        lineTo(center.x, center.y + outer)
                        lineTo(center.x - inner, center.y + inner)
                        lineTo(center.x - outer, center.y)
                        lineTo(center.x - inner, center.y - inner)
                        close()
                    }
                    drawPath(path = sparkle, color = color.copy(alpha = twinkle * 0.85f))
                }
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
            LunaraRoundLogo(
                size = 104.dp,
                crescentColor = LunaraColors.LunarGold,
                starColor = LunaraColors.OutlineSoft,
                borderColor = LunaraColors.LunarGold,
                animateGlow = true
            )
            Spacer(modifier = Modifier.height(20.dp))
            LunaraWordmark(color = Color.White, large = true)
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (hasPendingInvite) {
                    "Sign in with your verified email to accept this partner invite."
                } else {
                    "Private cycle tracking, transparent estimates, and consent-based partner sharing."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = LunaraColors.OutlineSoft.copy(alpha = 0.85f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(32.dp))

            AnimatedVisibility(
                visible = cardVisible,
                enter = fadeIn(animationSpec = tween(durationMillis = 480)) +
                    slideInVertically(
                        initialOffsetY = { it / 8 },
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    border = BorderStroke(0.5.dp, LunaraColors.OutlineSoft.copy(alpha = 0.6f))
                ) {
                    Crossfade(
                        targetState = authStep == AuthStep.RESTORING,
                        animationSpec = tween(durationMillis = 240),
                        label = "auth_card_step"
                    ) { restoring ->
                        Column(
                            modifier = Modifier.padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            if (restoring) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = LunaraColors.IndigoNight,
                                        strokeWidth = 2.5.dp
                                    )
                                }
                            } else {
                                Text(
                                    text = "Sign in to Lunara",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = LunaraColors.InkPrimary
                                )
                                Text(
                                    text = "Sign in with your Google account. An account is required for owners and partners.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LunaraColors.InkSecondary
                                )
                                if (errorMessage != null) {
                                    Surface(
                                        color = LunaraColors.PeriodRoseTint,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = errorMessage,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = LunaraColors.PeriodRose,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                }
                                Button(
                                    onClick = onGoogleSignIn,
                                    enabled = !loading,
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
                                        Text("Continue with Google")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
