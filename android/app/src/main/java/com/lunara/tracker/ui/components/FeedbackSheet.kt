package com.lunara.tracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lunara.tracker.ui.theme.LunaraColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackSheet(
    screenshot: CapturedScreenshot?,
    submitting: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmit: (
        category: String,
        message: String,
        name: String?,
        email: String?,
        includeScreenshot: Boolean
    ) -> Unit
) {
    var category by rememberSaveable { mutableStateOf("bug") }
    var message by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var includeScreenshot by rememberSaveable(screenshot) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = { if (!submitting) onDismiss() },
        containerColor = LunaraColors.SurfaceWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Send Feedback or Bug Report",
                style = MaterialTheme.typography.titleLarge,
                color = LunaraColors.InkPrimary
            )
            Text(
                text = "Sending feedback is optional. Your comments and any name, email, or screenshot you include below are sent to Sentry so we can fix issues. Cycle dates and private health notes are never attached.",
                style = MaterialTheme.typography.bodySmall,
                color = LunaraColors.InkSecondary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("bug" to "Bug", "error" to "Error", "suggestion" to "Suggestion").forEach { (key, label) ->
                    FilterChip(
                        selected = category == key,
                        onClick = { category = key },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LunaraColors.IndigoNight,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            OutlinedTextField(
                value = message,
                onValueChange = { message = it.take(2000) },
                label = { Text("Describe the issue (${message.length}/2000)") },
                placeholder = { Text("What were you doing when this happened?") },
                minLines = 3,
                maxLines = 6,
                enabled = !submitting,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(120) },
                label = { Text("Name (optional)") },
                placeholder = { Text("Leave blank to stay anonymous") },
                singleLine = true,
                enabled = !submitting,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = email,
                onValueChange = { email = it.take(200) },
                label = { Text("Email (optional)") },
                placeholder = { Text("Only if you want a follow-up") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                enabled = !submitting,
                modifier = Modifier.fillMaxWidth()
            )

            if (screenshot != null) {
                Surface(
                    color = LunaraColors.SurfaceSubtle,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, LunaraColors.OutlineSoft),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Include captured screenshot",
                                style = MaterialTheme.typography.labelLarge,
                                color = LunaraColors.InkPrimary
                            )
                            Switch(
                                checked = includeScreenshot,
                                onCheckedChange = { includeScreenshot = it },
                                enabled = !submitting
                            )
                        }
                        Image(
                            bitmap = screenshot.preview.asImageBitmap(),
                            contentDescription = "Captured screen preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                }
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaraColors.PeriodRose
                )
            }

            Button(
                onClick = {
                    onSubmit(
                        category,
                        message.trim(),
                        name.trim().ifBlank { null },
                        email.trim().ifBlank { null },
                        includeScreenshot
                    )
                },
                enabled = !submitting && message.trim().length >= 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
            ) {
                if (submitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Send Feedback")
                }
            }
        }
    }
}
