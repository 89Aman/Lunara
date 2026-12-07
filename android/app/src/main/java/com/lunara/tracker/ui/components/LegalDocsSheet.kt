package com.lunara.tracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lunara.tracker.ui.theme.LunaraColors

enum class LegalDocTab(val label: String) {
    TERMS("Terms"),
    PRIVACY("Privacy"),
    MEDICAL("Medical")
}

private data class LegalSectionData(
    val heading: String,
    val paragraphs: List<String>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalDocsSheet(
    initialTab: LegalDocTab = LegalDocTab.TERMS,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LunaraColors.SurfaceWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Legal & Policies",
                        style = MaterialTheme.typography.titleLarge,
                        color = LunaraColors.InkPrimary
                    )
                    Text(
                        text = "Effective December 7, 2026",
                        style = MaterialTheme.typography.labelMedium,
                        color = LunaraColors.InkMuted
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = LunaraColors.IndigoNight)
                }
            }

            val tabs = LegalDocTab.entries
            val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
            PrimaryTabRow(
                selectedTabIndex = selectedIndex,
                containerColor = LunaraColors.SurfaceWhite,
                contentColor = LunaraColors.IndigoNight,
                indicator = {
                    TabRowDefaults.PrimaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(selectedIndex),
                        color = LunaraColors.IndigoNight
                    )
                },
                divider = { HorizontalDivider(color = LunaraColors.OutlineSoft) }
            ) {
                tabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    Tab(
                        selected = isSelected,
                        onClick = { selectedTab = tab },
                        text = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) LunaraColors.IndigoNight else LunaraColors.InkSecondary
                            )
                        }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val sections = when (selectedTab) {
                    LegalDocTab.TERMS -> termsSections
                    LegalDocTab.PRIVACY -> privacySections
                    LegalDocTab.MEDICAL -> medicalSections
                }
                sections.forEach { section ->
                    LegalSectionCard(
                        heading = section.heading,
                        paragraphs = section.paragraphs
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun LegalSectionCard(
    heading: String,
    paragraphs: List<String>
) {
    Surface(
        color = LunaraColors.SurfaceSubtle,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = heading,
                style = MaterialTheme.typography.titleMedium,
                color = LunaraColors.InkPrimary
            )
            paragraphs.forEach { paragraph ->
                Text(
                    text = paragraph,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.InkSecondary
                )
            }
        }
    }
}

private val termsSections = listOf(
    LegalSectionData(
        heading = "1. Account & Usage Rules",
        paragraphs = listOf(
            "You need a valid email address to verify your account. You may use Lunara as an Owner (tracking your own cycle) or as a Partner (viewing a read-only summary shared by an Owner).",
            "Do not misuse Lunara, bypass authentication or rate limits, or access another user's data without an active share invitation."
        )
    ),
    LegalSectionData(
        heading = "2. Wellness Purpose & AI Limitations",
        paragraphs = listOf(
            "Lunara is a personal cycle-tracking and wellness companion. It is not a medical device and does not provide medical advice, diagnosis, treatment, or contraception.",
            "Lumi is an informational AI companion powered by configured AI providers. Its replies may be inaccurate or incomplete and never replace a qualified healthcare professional."
        )
    ),
    LegalSectionData(
        heading = "3. Third-Party Services",
        paragraphs = listOf(
            "Supabase: handles email sign-in, secure database storage, and private storage for temporary data exports and optional feedback reports.",
            "Google Cloud Platform (GCP): hosts the Lunara cloud service.",
            "Configured AI Providers: when you chat with Lumi, your prompt (and, only if you opt in, your current cycle phase summary) is sent to the active configured AI provider (such as Google Gemini, OpenRouter, Groq, or Ollama).",
            "Blinkit Links: care suggestions may link to external products on blinkit.com. Lunara does not process orders or guarantee pricing or availability."
        )
    ),
    LegalSectionData(
        heading = "4. Exports, Deletion & Availability",
        paragraphs = listOf(
            "You can generate a 1-page Doctor Visit PDF on your device, request a 24-hour data export, or permanently delete your account after fresh email verification.",
            "Lunara is provided \"as is\" and \"as available\" without warranties of uninterrupted availability."
        )
    )
)

private val privacySections = listOf(
    LegalSectionData(
        heading = "1. Synced Account & Cycle Data",
        paragraphs = listOf(
            "Stored in Supabase's secure database with strict per-user access controls: your email address, period start/end dates, daily logs (flow, pain, mood, symptoms, custom tags, optional notes), cycle preferences (usual cycle length, Irregular/PCOS Mode, timezone), and optional partner share settings.",
            "Optional feedback reports and screenshots (when you choose to attach one) are stored in a private Supabase Storage feedback bucket."
        )
    ),
    LegalSectionData(
        heading = "2. Local-Only Encrypted Profile & App Lock",
        paragraphs = listOf(
            "Your personal profile (name, birthday, birth location, language, Cosmos quiz results) and daily horoscope cache are stored locally on your device using Android DataStore encrypted with an Android Keystore AES-256-GCM key.",
            "If you set an App Lock PIN, it is never stored in plain text. It is scrambled locally on your device using strong one-way protection so it cannot be read back. Biometric unlock uses your device's built-in fingerprint or face unlock."
        )
    ),
    LegalSectionData(
        heading = "3. Lumi AI & Opt-In Cycle Sharing",
        paragraphs = listOf(
            "Opt-in cycle-phase sharing is OFF by default. Only when you enable \"Share cycle phase\" does Lunara include a minimal summary (current phase, cycle day, Irregular/PCOS Mode flag, and delayed-period day count). Full period history, daily notes, and your profile are never sent.",
            "Server chat sessions are temporary in memory (up to 10 messages, expiring automatically after 30 minutes of inactivity), cleared on sign-out or New Chat, and chat message contents are not logged by our servers."
        )
    ),
    LegalSectionData(
        heading = "4. Exports, Deletion & Security",
        paragraphs = listOf(
            "1-page Doctor Visit PDFs are generated on your device. 24-hour data exports are stored in private Supabase Storage and expire automatically.",
            "Account deletion requires fresh email verification and permanently revokes all partner shares and purges your period records, daily logs, exports, and account.",
            "All data sent over the network is encrypted in transit, and sensitive responses are marked so they are not saved in temporary network caches. Lunara is a personal wellness app, not HIPAA-covered, and does not claim end-to-end server encryption."
        )
    )
)

private val medicalSections = listOf(
    LegalSectionData(
        heading = "1. Educational & Wellness Support Only",
        paragraphs = listOf(
            "Lunara, including its cycle tracker, fertility/ovulation indicators, wellness articles, Cosmos insights, and Lumi AI companion, is intended strictly for educational and personal wellness support."
        )
    ),
    LegalSectionData(
        heading = "2. Not Diagnosis, Treatment, or Contraception",
        paragraphs = listOf(
            "Lunara is not a medical device and does not diagnose, treat, cure, or prevent any disease or hormonal condition. Lumi does not diagnose or prescribe.",
            "Cycle forecasts and fertility phase indicators are estimates based on your logged dates. Do not use Lunara as contraception (birth control) or to prevent or achieve pregnancy."
        )
    ),
    LegalSectionData(
        heading = "3. When to Seek Urgent Medical Care",
        paragraphs = listOf(
            "Do not rely on Lunara or Lumi in an emergency. Seek prompt medical attention if you experience severe pelvic pain, heavy soaking bleeding, fainting or dizziness, or a high fever."
        )
    )
)
