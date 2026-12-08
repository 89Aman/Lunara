package com.lunara.tracker.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.ui.platform.LocalContext
import com.lunara.tracker.domain.CyclePhase
import com.lunara.tracker.domain.WellnessEngine
import com.lunara.tracker.model.WellnessArticle
import com.lunara.tracker.model.WellnessFeed
import com.lunara.tracker.model.WellnessTip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.OutlinedButton
import com.lunara.tracker.ui.components.HoroscopeSkeletonCard
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lunara.tracker.domain.CosmicReading
import com.lunara.tracker.model.UserProfile
import com.lunara.tracker.ui.components.LunaraMascot
import com.lunara.tracker.ui.components.MascotMood
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.ui.theme.rememberLunaraLayout
import java.time.LocalDate

private val CosmosLanguages = listOf("English", "Hindi", "Spanish")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CosmosScreen(
    userProfile: UserProfile,
    cosmicReading: CosmicReading,
    onSaveProfile: (UserProfile) -> Unit,
    modifier: Modifier = Modifier,
    horoscopeLoading: Boolean = false,
    wellnessFeed: WellnessFeed = WellnessEngine.defaultFeed,
    currentPhase: CyclePhase = CyclePhase.NONE,
    onOpenArticle: ((title: String, url: String) -> Unit)? = null
) {
    val context = LocalContext.current
    var quizOpen by rememberSaveable { mutableStateOf(false) }
    var profileExpanded by rememberSaveable { mutableStateOf(false) }
    var name by remember(userProfile) { mutableStateOf(userProfile.name) }
    var birthdayIso by remember(userProfile) { mutableStateOf(userProfile.birthdayIso) }
    var birthLocation by remember(userProfile) { mutableStateOf(userProfile.birthLocation) }
    var email by remember(userProfile) { mutableStateOf(userProfile.email) }
    var language by remember(userProfile) { mutableStateOf(userProfile.language.ifBlank { "English" }) }
    var savedNotice by remember(userProfile) { mutableStateOf(false) }

    val trimmedBirthday = birthdayIso.trim()
    val birthdayValid = trimmedBirthday.isEmpty() ||
        runCatching { LocalDate.parse(trimmedBirthday) }.isSuccess

    val hasChanges = name.trim() != userProfile.name ||
        trimmedBirthday != userProfile.birthdayIso ||
        birthLocation.trim() != userProfile.birthLocation ||
        email.trim() != userProfile.email ||
        language != userProfile.language

    val layout = rememberLunaraLayout()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LunaraColors.MoonCream),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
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
                    Text(
                        text = "Cosmos",
                        style = MaterialTheme.typography.headlineMedium,
                        color = LunaraColors.IndigoDeep
                    )
                    LunaraMascot(
                        mood = if (currentPhase == CyclePhase.CONFIRMED_PERIOD) MascotMood.PERIOD_CARE else MascotMood.HAPPY,
                        size = 46.dp,
                        animated = false
                    )
                }
            }

        item {
            if (horoscopeLoading) {
                HoroscopeSkeletonCard()
            } else {
                UnifiedCosmosHeroCard(cosmicReading = cosmicReading)
            }
        }

        item {
            CaringTipsCard(
                tips = WellnessEngine.prioritizedTips(wellnessFeed, currentPhase).take(3),
                suggestions = wellnessFeed.suggestions.take(3)
            )
        }

        item {
            WomensHealthNewsCard(
                articles = wellnessFeed.articles,
                onOpenArticle = { title, url ->
                    if (onOpenArticle != null) {
                        onOpenArticle(title, url)
                    } else {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    }
                }
            )
        }

        item {
            if (quizOpen) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite)
                ) {
                    PersonalityQuiz(
                        language = userProfile.language,
                        modifier = Modifier.padding(18.dp),
                        finishLabel = "Save my type",
                        onCancel = { quizOpen = false },
                        onFinished = { answers, type ->
                            onSaveProfile(
                                userProfile.copy(personalTypeTitle = type.title, quizAnswers = answers)
                            )
                            quizOpen = false
                        }
                    )
                }
            } else {
                OutlinedButton(
                    onClick = { quizOpen = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Text(
                        if (userProfile.quizAnswers.isEmpty()) "Take the personal type quiz" else "Retake the personal type quiz",
                        color = LunaraColors.IndigoNight
                    )
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
                border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { profileExpanded = !profileExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PersonOutline,
                                contentDescription = null,
                                tint = LunaraColors.IndigoDeep
                            )
                            Column {
                                Text(
                                    text = "Edit profile",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = LunaraColors.InkPrimary
                                )
                                if (!profileExpanded && userProfile.name.isNotBlank()) {
                                    Text(
                                        text = "${userProfile.name} • $language",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LunaraColors.InkSecondary
                                    )
                                }
                            }
                        }
                        Icon(
                            imageVector = if (profileExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (profileExpanded) "Collapse profile" else "Expand profile",
                            tint = LunaraColors.InkSecondary
                        )
                    }

                    AnimatedVisibility(visible = profileExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {

                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LunaraColors.IndigoNight,
                        unfocusedBorderColor = LunaraColors.OutlineSoft,
                        focusedLabelColor = LunaraColors.IndigoNight,
                        cursorColor = LunaraColors.IndigoNight
                    )

                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            savedNotice = false
                        },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors
                    )

                    OutlinedTextField(
                        value = birthdayIso,
                        onValueChange = {
                            birthdayIso = it
                            savedNotice = false
                        },
                        label = { Text("Birthday (YYYY-MM-DD)") },
                        placeholder = { Text("1996-05-14") },
                        singleLine = true,
                        isError = !birthdayValid,
                        supportingText = if (!birthdayValid) {
                            { Text("Use YYYY-MM-DD format, e.g. 1996-05-14") }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors
                    )

                    OutlinedTextField(
                        value = birthLocation,
                        onValueChange = {
                            birthLocation = it
                            savedNotice = false
                        },
                        label = { Text("Birth Location") },
                        placeholder = { Text("City, Country") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors
                    )

                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            savedNotice = false
                        },
                        label = { Text("Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Reading Language",
                            style = MaterialTheme.typography.labelLarge,
                            color = LunaraColors.InkPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CosmosLanguages.forEach { lang ->
                                val selected = language.equals(lang, ignoreCase = true)
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        language = lang
                                        savedNotice = false
                                    },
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
                    }

                    Button(
                        onClick = {
                            onSaveProfile(
                                userProfile.copy(
                                    name = name.trim(),
                                    birthdayIso = trimmedBirthday,
                                    birthLocation = birthLocation.trim(),
                                    email = email.trim(),
                                    language = language
                                )
                            )
                            savedNotice = true
                        },
                        enabled = birthdayValid && (hasChanges || !savedNotice),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                    ) {
                        Text(if (savedNotice && !hasChanges) "Profile Saved" else "Save Cosmic Profile")
                    }
                        }
                    }
                }
            }
        }
    }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonalTypeCard(cosmicReading: CosmicReading) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = LunaraColors.IndigoDeep)
    ) {
        Box(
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
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = LunaraColors.LunarGold.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, LunaraColors.LunarGold.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = cosmicReading.zodiacLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = LunaraColors.LunarGold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                    cosmicReading.zodiac?.let { sign ->
                        Surface(
                            color = LunaraColors.StarGlow.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, LunaraColors.StarGlow.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "${sign.element} Element",
                                style = MaterialTheme.typography.labelMedium,
                                color = LunaraColors.StarGlow,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                Text(
                    text = cosmicReading.personalType.title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = LunaraColors.LunarGold
                )
                Text(
                    text = cosmicReading.personalType.summary,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
        }
    }
}

@Composable
private fun UnifiedCosmosHeroCard(cosmicReading: CosmicReading) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = LunaraColors.IndigoDeep)
    ) {
        Box(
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
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = cosmicReading.zodiacLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = LunaraColors.LunarGold
                    )
                    cosmicReading.zodiac?.let { sign ->
                        Text(
                            text = "${sign.element} • ${cosmicReading.luckyColor}",
                            style = MaterialTheme.typography.labelMedium,
                            color = LunaraColors.StarGlow
                        )
                    }
                }
                Text(
                    text = cosmicReading.personalType.title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = LunaraColors.LunarGold
                )
                Text(
                    text = cosmicReading.personalType.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f)
                )
                androidx.compose.material3.HorizontalDivider(color = LunaraColors.StarGlow.copy(alpha = 0.18f))
                Text(
                    text = cosmicReading.dailyHoroscope,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White
                )
                Text(
                    text = "Focus: ${cosmicReading.energyFocus}",
                    style = MaterialTheme.typography.labelMedium,
                    color = LunaraColors.LunarGold.copy(alpha = 0.9f)
                )
            }
        }
    }
}

@Composable
private fun CaringTipsCard(
    tips: List<WellnessTip>,
    suggestions: List<String>
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
        border = BorderStroke(1.dp, LunaraColors.OutlineSoft),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Caring Tips & Suggestions",
                style = MaterialTheme.typography.titleLarge,
                color = LunaraColors.InkPrimary
            )
            tips.forEachIndexed { index, tip ->
                if (index > 0) {
                    HorizontalDivider(color = LunaraColors.OutlineSoft)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(LunaraColors.CareSage)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tip.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = LunaraColors.IndigoDeep,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = tip.tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = LunaraColors.CareSage
                            )
                        }
                        Text(
                            text = tip.body,
                            style = MaterialTheme.typography.bodySmall,
                            color = LunaraColors.InkSecondary
                        )
                    }
                }
            }
            if (suggestions.isNotEmpty()) {
                if (tips.isNotEmpty()) {
                    HorizontalDivider(color = LunaraColors.OutlineSoft)
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Gentle suggestions",
                        style = MaterialTheme.typography.labelLarge,
                        color = LunaraColors.IndigoDeep
                    )
                    suggestions.forEach { suggestion ->
                        Text(
                            text = "• $suggestion",
                            style = MaterialTheme.typography.bodySmall,
                            color = LunaraColors.InkSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WomensHealthNewsCard(
    articles: List<WellnessArticle>,
    onOpenArticle: (title: String, url: String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
        border = BorderStroke(1.dp, LunaraColors.OutlineSoft)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Women's Health & Guides",
                style = MaterialTheme.typography.titleLarge,
                color = LunaraColors.InkPrimary
            )
            articles.forEach { article ->
                Surface(
                    color = LunaraColors.SurfaceSubtle,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenArticle(article.title, article.url) }
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = article.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = LunaraColors.IndigoNight
                            )
                            Text(
                                text = article.source,
                                style = MaterialTheme.typography.labelSmall,
                                color = LunaraColors.InkMuted
                            )
                        }
                        Text(
                            text = article.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = LunaraColors.InkPrimary
                        )
                        Text(
                            text = article.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = LunaraColors.InkSecondary
                        )
                    }
                }
            }
        }
    }
}
