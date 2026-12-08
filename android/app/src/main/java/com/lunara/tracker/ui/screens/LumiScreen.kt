package com.lunara.tracker.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lunara.tracker.model.LumiChatMessage
import com.lunara.tracker.ui.components.CycleVisualStage
import com.lunara.tracker.ui.components.LunaraMascot
import com.lunara.tracker.ui.components.MascotMood
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.ui.theme.LunaraMotion
import com.lunara.tracker.ui.theme.rememberLunaraLayout

private val LumiStarterPrompts = listOf(
    "Why might my period be late?",
    "Gentle ways to ease cramps",
    "What happens in each cycle phase?"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LumiScreen(
    messages: List<LumiChatMessage>,
    isLoading: Boolean,
    errorMessage: String?,
    shareCycleContext: Boolean,
    delayedPeriodDays: Int?,
    cycleStage: CycleVisualStage = CycleVisualStage.NEUTRAL,
    onSendMessage: (String) -> Unit,
    onRetry: () -> Unit,
    onNewChat: () -> Unit,
    onToggleShareCycleContext: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, isLoading) {
        val totalItems = messages.size + if (isLoading) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    val submitCurrentInput = {
        val trimmed = inputText.trim()
        if (trimmed.isNotEmpty() && !isLoading) {
            inputText = ""
            onSendMessage(trimmed)
        }
    }

    val layout = rememberLunaraLayout()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LunaraColors.MoonCream),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = layout.maxContentWidth)
        ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = layout.horizontalPadding, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LunaraMascot(
                    mood = MascotMood.CALM,
                    size = 38.dp,
                    showBadge = false,
                    cycleStage = cycleStage
                )
                Text(
                    text = "Lumi",
                    style = MaterialTheme.typography.titleLarge,
                    color = LunaraColors.InkPrimary
                )
            }

            Surface(
                onClick = onNewChat,
                enabled = !isLoading,
                shape = RoundedCornerShape(15.dp),
                color = LunaraColors.SurfaceWhite,
                border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddComment,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = LunaraColors.IndigoNight
                    )
                    Text(
                        text = "New chat",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = LunaraColors.IndigoNight
                    )
                }
            }
        }

        // Opt-in cycle context toggle
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = layout.horizontalPadding),
            shape = RoundedCornerShape(14.dp),
            color = LunaraColors.SurfaceWhite,
            border = LunaraMotion.CardBorder
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (shareCycleContext) "Using your cycle & check-in data" else "Private chat (cycle data off)",
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaraColors.InkPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                )
                Switch(
                    checked = shareCycleContext,
                    onCheckedChange = onToggleShareCycleContext,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = LunaraColors.IndigoNight,
                        uncheckedThumbColor = LunaraColors.InkSecondary,
                        uncheckedTrackColor = LunaraColors.SurfaceSubtle
                    )
                )
            }
        }

        // Subtle delayed-period contextual banner
        AnimatedVisibility(visible = delayedPeriodDays != null && delayedPeriodDays > 0) {
            val days = delayedPeriodDays ?: 0
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = layout.horizontalPadding)
                    .padding(top = 8.dp),
                shape = RoundedCornerShape(14.dp),
                color = LunaraColors.IndigoTint
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = LunaraColors.IndigoDeep,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Period is $days day${if (days == 1) "" else "s"} past estimate.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaraColors.IndigoDeep
                    )
                }
            }
        }

        // Conversation area or Empty state
        if (messages.isEmpty() && !isLoading) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = LunaraMotion.ScreenHorizontalPadding),
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(LunaraMotion.CardRadius),
                    color = LunaraColors.SurfaceWhite,
                    border = LunaraMotion.CardBorder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Hi, I'm Lumi",
                            style = MaterialTheme.typography.titleLarge,
                            color = LunaraColors.InkPrimary
                        )
                        Text(
                            text = "Ask me anything about your cycle, comfort tips, rest, or general women's health. Your conversations are temporary and never saved to your profile.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LunaraColors.InkSecondary
                        )
                        Text(
                            text = "Educational wellness support only — not medical advice or diagnosis.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LunaraColors.InkMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.size(16.dp))

                Text(
                    text = "Try asking",
                    style = MaterialTheme.typography.labelMedium,
                    color = LunaraColors.InkSecondary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LumiStarterPrompts.forEach { prompt ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = LunaraColors.SurfaceWhite,
                            border = BorderStroke(1.dp, LunaraColors.OutlineSoft),
                            modifier = Modifier.clickable { onSendMessage(prompt) }
                        ) {
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = LunaraColors.IndigoDeep,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    horizontal = LunaraMotion.ScreenHorizontalPadding,
                    vertical = 14.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    LumiMessageBubble(message = msg)
                }
                if (isLoading) {
                    item(key = "typing_indicator") {
                        LumiTypingBubble()
                    }
                } else if (messages.lastOrNull()?.role == "assistant") {
                    item(key = "follow_up_chips") {
                        val followUps = if (delayedPeriodDays != null && delayedPeriodDays > 0) {
                            listOf(
                                "Gentle next steps" to "What gentle next steps can I take today?",
                                "When to see a doctor" to "When should I check in with a doctor?"
                            )
                        } else {
                            listOf(
                                "Relief tips" to "What gentle relief tips can help right now?",
                                "Explain my phase" to "Can you explain what is typical in my current cycle phase?"
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            followUps.forEach { (label, prompt) ->
                                Surface(
                                    onClick = { onSendMessage(prompt) },
                                    shape = RoundedCornerShape(16.dp),
                                    color = LunaraColors.SurfaceWhite,
                                    border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LunaraColors.IndigoNight,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Error / Retry banner
        AnimatedVisibility(visible = errorMessage != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LunaraMotion.ScreenHorizontalPadding)
                    .padding(bottom = 8.dp),
                shape = RoundedCornerShape(14.dp),
                color = LunaraColors.PeriodRoseTint
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = errorMessage ?: "Unable to reach Lumi right now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaraColors.PeriodRose,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    TextButton(
                        onClick = onRetry,
                        enabled = !isLoading,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Retry",
                            style = MaterialTheme.typography.labelLarge,
                            color = LunaraColors.PeriodRose
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = LunaraColors.OutlineSoft)

        // Input bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(LunaraColors.MoonCream)
                .padding(horizontal = LunaraMotion.ScreenHorizontalPadding, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text(
                        text = "Ask Lumi anything...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LunaraColors.InkMuted
                    )
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(24.dp),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Send
                ),
                keyboardActions = KeyboardActions(onSend = { submitCurrentInput() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = LunaraColors.SurfaceWhite,
                    unfocusedContainerColor = LunaraColors.SurfaceWhite,
                    focusedBorderColor = LunaraColors.IndigoNight,
                    unfocusedBorderColor = LunaraColors.OutlineSoft
                )
            )

            IconButton(
                onClick = submitCurrentInput,
                enabled = inputText.isNotBlank() && !isLoading,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = LunaraColors.IndigoNight,
                    contentColor = Color.White,
                    disabledContainerColor = LunaraColors.SurfaceSubtle,
                    disabledContentColor = LunaraColors.InkMuted
                ),
                modifier = Modifier.size(46.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Send,
                    contentDescription = "Send message",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        }
    }
}

@Composable
private fun LumiMessageBubble(
    message: LumiChatMessage
) {
    val isUser = message.role.equals("user", ignoreCase = true)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        val containerColor = when {
            isUser -> LunaraColors.IndigoNight
            message.isSafetyAlert -> LunaraColors.PeriodRoseTint
            else -> LunaraColors.SurfaceWhite
        }
        val border = when {
            isUser -> null
            message.isSafetyAlert -> BorderStroke(1.dp, LunaraColors.PeriodRose.copy(alpha = 0.4f))
            else -> LunaraMotion.CardBorder
        }
        val textColor = when {
            isUser -> Color.White
            else -> LunaraColors.InkPrimary
        }

        Surface(
            modifier = Modifier.widthIn(max = 300.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = containerColor,
            border = border
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!isUser && message.isSafetyAlert) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            tint = LunaraColors.PeriodRose,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Care & Safety Guidance",
                            style = MaterialTheme.typography.labelSmall,
                            color = LunaraColors.PeriodRose
                        )
                    }
                }
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor
                )
            }
        }
    }
}

@Composable
private fun LumiTypingBubble() {
    val transition = rememberInfiniteTransition(label = "lumi_typing")
    val dot1 by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot1"
    )
    val dot2 by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, delayMillis = 150),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot2"
    )
    val dot3 by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, delayMillis = 300),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot3"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = 4.dp,
                bottomEnd = 18.dp
            ),
            color = LunaraColors.SurfaceWhite,
            border = LunaraMotion.CardBorder
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(dot1, dot2, dot3).forEach { alpha ->
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .alpha(alpha)
                            .background(LunaraColors.IndigoSoft, CircleShape)
                    )
                }
            }
        }
    }
}
