package com.lunara.tracker.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lunara.tracker.model.LumiChatMessage
import com.lunara.tracker.ui.components.CycleVisualStage
import com.lunara.tracker.ui.components.FullMoonLumiMascot
import com.lunara.tracker.ui.components.MascotMood
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.ui.theme.rememberLunaraLayout

// Eye-friendly nocturnal twilight palette for Lumi sanctuary chat.
internal object LumiSanctuaryColors {
    val Canvas = Color(0xFF10122E)
    val Surface = Color(0xFF1A1D42)
    val UserBubble = Color(0xFF2B3066)
    val Border = Color(0xFF2D3263)
    val TextPrimary = Color(0xFFF2EFE9)
    val TextSecondary = Color(0xFFB7BCDC)
    val TextMuted = Color(0xFF8A90B8)
    val RoseSurface = Color(0xFF341B2D)
    val RoseText = Color(0xFFF5A7BC)
    val SageText = Color(0xFF9AD9C6)
}

private val LumiStarterPrompts = listOf(
    "Why might my period be late?",
    "Gentle ways to ease cramps",
    "What happens in each cycle phase?"
)

private val ConcernedKeywordRegex = Regex(
    "\\b(cramps?|pain\\w*|late|anxious|worried|sad\\w*|tired|bleed\\w*|stress\\w*)\\b",
    RegexOption.IGNORE_CASE
)

private val HappyKeywordRegex = Regex(
    "\\b(thanks?|better|great|good|happy|hi|hello)\\b",
    RegexOption.IGNORE_CASE
)

private fun deriveLumiMood(
    messages: List<LumiChatMessage>,
    isLoading: Boolean
): MascotMood {
    if (isLoading) return MascotMood.THINKING
    if (messages.lastOrNull()?.isSafetyAlert == true) return MascotMood.CONCERNED
    val latestUserText = messages
        .lastOrNull { it.role.equals("user", ignoreCase = true) }
        ?.content
        .orEmpty()
    return when {
        ConcernedKeywordRegex.containsMatchIn(latestUserText) -> MascotMood.CONCERNED
        HappyKeywordRegex.containsMatchIn(latestUserText) -> MascotMood.HAPPY
        else -> MascotMood.CALM
    }
}

@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LumiScreen(
    messages: List<LumiChatMessage>,
    isLoading: Boolean,
    errorMessage: String?,
    shareCycleContext: Boolean = true,
    delayedPeriodDays: Int?,
    cycleStage: CycleVisualStage = CycleVisualStage.NEUTRAL,
    onSendMessage: (String) -> Unit,
    onRetry: () -> Unit,
    onNewChat: () -> Unit,
    onToggleShareCycleContext: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val lumiMood = remember(messages, isLoading) { deriveLumiMood(messages, isLoading) }
    val lumiStatusText = when (lumiMood) {
        MascotMood.THINKING -> "Thinking..."
        MascotMood.CONCERNED, MascotMood.PERIOD_CARE -> "Here with you"
        MascotMood.HAPPY -> "Glad to help"
        MascotMood.CALM, MascotMood.SLEEPY -> "Listening"
    }
    val lumiStatusColor = when (lumiMood) {
        MascotMood.THINKING -> LunaraColors.LunarGold
        MascotMood.CONCERNED, MascotMood.PERIOD_CARE -> LumiSanctuaryColors.RoseText
        MascotMood.HAPPY -> LumiSanctuaryColors.SageText
        MascotMood.CALM, MascotMood.SLEEPY -> LumiSanctuaryColors.TextSecondary
    }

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
            .background(LumiSanctuaryColors.Canvas),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = layout.maxContentWidth)
        ) {
            // Minimal nocturnal header with glowing Full-Moon Lumi
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = layout.horizontalPadding, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FullMoonLumiMascot(
                        mood = lumiMood,
                        cycleStage = cycleStage,
                        size = 56.dp
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Lumi",
                            style = MaterialTheme.typography.titleLarge,
                            color = LumiSanctuaryColors.TextPrimary
                        )
                        Text(
                            text = lumiStatusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = lumiStatusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    onClick = onNewChat,
                    enabled = !isLoading,
                    shape = RoundedCornerShape(15.dp),
                    color = LumiSanctuaryColors.Surface,
                    border = BorderStroke(1.dp, LumiSanctuaryColors.Border)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddComment,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = LunaraColors.LunarGold
                        )
                        Text(
                            text = "New chat",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = LumiSanctuaryColors.TextPrimary
                        )
                    }
                }
            }

            HorizontalDivider(color = LumiSanctuaryColors.Border.copy(alpha = 0.65f))

            // Subtle delayed-period banner
            AnimatedVisibility(visible = delayedPeriodDays != null && delayedPeriodDays > 0) {
                val days = delayedPeriodDays ?: 0
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = layout.horizontalPadding)
                        .padding(top = 10.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = LumiSanctuaryColors.Surface,
                    border = BorderStroke(1.dp, LumiSanctuaryColors.Border)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = LunaraColors.LunarGold,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Period is $days day${if (days == 1) "" else "s"} past estimate.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LumiSanctuaryColors.TextSecondary
                        )
                    }
                }
            }

            // Empty sanctuary or conversation stream
            if (messages.isEmpty() && !isLoading) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = layout.horizontalPadding),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = "How are you feeling?",
                        style = MaterialTheme.typography.headlineMedium,
                        color = LunaraColors.LunarGold
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = "Private wellness space. Chats are temporary and never saved.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LumiSanctuaryColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.size(20.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LumiStarterPrompts.forEach { prompt ->
                            Surface(
                                onClick = { onSendMessage(prompt) },
                                shape = RoundedCornerShape(18.dp),
                                color = LumiSanctuaryColors.Surface,
                                border = BorderStroke(1.dp, LumiSanctuaryColors.Border)
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LumiSanctuaryColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.size(18.dp))
                    Text(
                        text = "Wellness guidance only — not medical advice.",
                        style = MaterialTheme.typography.labelSmall,
                        color = LumiSanctuaryColors.TextMuted
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        horizontal = layout.horizontalPadding,
                        vertical = 14.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                        color = LumiSanctuaryColors.Surface,
                                        border = BorderStroke(1.dp, LumiSanctuaryColors.Border)
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LunaraColors.LunarGold,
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
                        .padding(horizontal = layout.horizontalPadding)
                        .padding(bottom = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = LumiSanctuaryColors.RoseSurface,
                    border = BorderStroke(1.dp, LumiSanctuaryColors.RoseText.copy(alpha = 0.3f))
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
                            color = LumiSanctuaryColors.RoseText,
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
                                color = LunaraColors.LunarGold
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = LumiSanctuaryColors.Border.copy(alpha = 0.65f))

            // Eye-friendly dark input bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LumiSanctuaryColors.Canvas)
                    .padding(horizontal = layout.horizontalPadding, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = "Ask Lumi...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LumiSanctuaryColors.TextMuted
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = LumiSanctuaryColors.TextPrimary),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(onSend = { submitCurrentInput() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = LumiSanctuaryColors.Surface,
                        unfocusedContainerColor = LumiSanctuaryColors.Surface,
                        focusedBorderColor = LunaraColors.LunarGold.copy(alpha = 0.7f),
                        unfocusedBorderColor = LumiSanctuaryColors.Border,
                        focusedTextColor = LumiSanctuaryColors.TextPrimary,
                        unfocusedTextColor = LumiSanctuaryColors.TextPrimary,
                        cursorColor = LunaraColors.LunarGold
                    )
                )

                IconButton(
                    onClick = submitCurrentInput,
                    enabled = inputText.isNotBlank() && !isLoading,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = LunaraColors.LunarGold,
                        contentColor = LunaraColors.IndigoDeep,
                        disabledContainerColor = LumiSanctuaryColors.Surface,
                        disabledContentColor = LumiSanctuaryColors.TextMuted
                    ),
                    modifier = Modifier.size(46.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Send,
                        contentDescription = "Send message",
                        modifier = Modifier.size(19.dp)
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
            isUser -> LumiSanctuaryColors.UserBubble
            message.isSafetyAlert -> LumiSanctuaryColors.RoseSurface
            else -> LumiSanctuaryColors.Surface
        }
        val border = when {
            isUser -> null
            message.isSafetyAlert -> BorderStroke(1.dp, LumiSanctuaryColors.RoseText.copy(alpha = 0.4f))
            else -> BorderStroke(1.dp, LumiSanctuaryColors.Border)
        }

        Surface(
            modifier = Modifier.widthIn(max = 304.dp),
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
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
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
                            tint = LumiSanctuaryColors.RoseText,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Care & Safety Guidance",
                            style = MaterialTheme.typography.labelSmall,
                            color = LumiSanctuaryColors.RoseText
                        )
                    }
                }
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                    color = LumiSanctuaryColors.TextPrimary
                )
            }
        }
    }
}

@Composable
private fun LumiTypingBubble() {
    val transition = rememberInfiniteTransition(label = "lumi_typing")
    val dot1 = transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot1"
    )
    val dot2 = transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, delayMillis = 150),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot2"
    )
    val dot3 = transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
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
            color = LumiSanctuaryColors.Surface,
            border = BorderStroke(1.dp, LumiSanctuaryColors.Border)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(dot1, dot2, dot3).forEach { alphaState ->
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .graphicsLayer { alpha = alphaState.value }
                            .background(LunaraColors.LunarGold, CircleShape)
                    )
                }
            }
        }
    }
}
