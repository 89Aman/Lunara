package com.lunara.tracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lunara.tracker.data.AppUpdateInfo
import com.lunara.tracker.ui.theme.LunaraColors

@Composable
fun AppUpdateDialog(
    updateInfo: AppUpdateInfo,
    downloading: Boolean,
    downloadProgress: Float,
    statusMessage: String?,
    onDownloadAndInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    val sizeMb = if (updateInfo.apkSizeBytes > 0L) {
        String.format("%.1f MB", updateInfo.apkSizeBytes / (1024f * 1024f))
    } else {
        null
    }

    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        containerColor = LunaraColors.SurfaceWhite,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "Update available (v${updateInfo.versionName})",
                style = MaterialTheme.typography.titleLarge,
                color = LunaraColors.IndigoDeep
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (sizeMb != null) {
                        "A newer version of Lunara ($sizeMb) is ready to install."
                    } else {
                        "A newer version of Lunara is ready to install."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.InkPrimary
                )
                if (updateInfo.releaseNotes.isNotBlank()) {
                    Text(
                        text = updateInfo.releaseNotes.take(400),
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaraColors.InkSecondary
                    )
                }
                if (downloading) {
                    LinearProgressIndicator(
                        progress = { downloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = LunaraColors.IndigoNight,
                        trackColor = LunaraColors.SurfaceSubtle
                    )
                    Text(
                        text = "Downloading… ${(downloadProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = LunaraColors.InkSecondary
                    )
                }
                statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaraColors.PeriodRose
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDownloadAndInstall,
                enabled = !downloading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = LunaraColors.IndigoNight,
                    contentColor = Color.White
                )
            ) {
                Text(if (downloading) "Downloading…" else "Update now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !downloading) {
                Text("Later", color = LunaraColors.InkSecondary)
            }
        }
    )
}
