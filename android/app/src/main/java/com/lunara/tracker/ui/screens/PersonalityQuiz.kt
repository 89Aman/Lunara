package com.lunara.tracker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lunara.tracker.domain.CosmicEngine
import com.lunara.tracker.domain.PersonalType
import com.lunara.tracker.ui.theme.LunaraColors

/**
 * Shared 22-question personal type quiz with progress bar and archetype reveal.
 * [onFinished] fires when the user confirms the reveal.
 */
@Composable
internal fun PersonalityQuiz(
    language: String,
    onFinished: (answers: List<Int>, type: PersonalType) -> Unit,
    modifier: Modifier = Modifier,
    finishLabel: String = "Continue",
    onCancel: (() -> Unit)? = null
) {
    val questions = CosmicEngine.personalityQuestions
    var index by rememberSaveable { mutableStateOf(0) }
    var answersCsv by rememberSaveable { mutableStateOf("") }
    val answers = answersCsv.split(',').mapNotNull { it.toIntOrNull() }
    val done = answers.size >= questions.size

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        LinearProgressIndicator(
            progress = { (if (done) questions.size else index).toFloat() / questions.size },
            modifier = Modifier.fillMaxWidth().height(4.dp),
            color = LunaraColors.IndigoNight,
            trackColor = LunaraColors.OutlineSoft
        )
        if (!done) {
            val q = questions[index.coerceIn(0, questions.lastIndex)]
            Text(
                text = "Question ${index + 1} of ${questions.size}",
                style = MaterialTheme.typography.labelMedium,
                color = LunaraColors.InkMuted
            )
            Text(q.prompt, style = MaterialTheme.typography.titleLarge, color = LunaraColors.InkPrimary)
            q.options.forEachIndexed { optionIndex, option ->
                Surface(
                    onClick = {
                        answersCsv = (answers.take(index) + optionIndex).joinToString(",")
                        index += 1
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = LunaraColors.SurfaceWhite,
                    border = BorderStroke(1.dp, LunaraColors.OutlineSoft),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = option,
                        style = MaterialTheme.typography.bodyLarge,
                        color = LunaraColors.InkPrimary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (index > 0) {
                    TextButton(onClick = {
                        index -= 1
                        answersCsv = answers.take(index).joinToString(",")
                    }) { Text("Back", color = LunaraColors.InkSecondary) }
                }
                if (onCancel != null) {
                    TextButton(onClick = onCancel) { Text("Cancel", color = LunaraColors.InkSecondary) }
                }
            }
        } else {
            val type = CosmicEngine.evaluatePersonalityQuiz(answers, language)
            Text(
                "YOUR PERSONAL TYPE",
                style = MaterialTheme.typography.labelMedium,
                color = LunaraColors.InkMuted
            )
            Text(type.title, style = MaterialTheme.typography.headlineMedium, color = LunaraColors.IndigoDeep)
            Text(type.summary, style = MaterialTheme.typography.bodyLarge, color = LunaraColors.InkSecondary)
            Button(
                onClick = { onFinished(answers, type) },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
            ) { Text(finishLabel) }
        }
    }
}
