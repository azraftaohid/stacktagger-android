package me.azraftaohid.stacktagger.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.util.Calendar
import java.util.Locale
import me.azraftaohid.stacktagger.domain.model.BackupProgress
import me.azraftaohid.stacktagger.domain.model.BackupSummary
import me.azraftaohid.stacktagger.ui.countOf
import me.azraftaohid.stacktagger.ui.theme.MonoTypography

/** Shown while a picked file is validated: no total yet, so the bar is indeterminate. */
val CHECKING_BACKUP_FILE = BackupProgress(label = "Reading backup file…", current = 0, total = 0)

/**
 * Progress of a backup transfer: determinate once [progress] has a total, indeterminate before.
 * Only [onCancel] closes it; a tap outside does not. Cancel is disabled while [progress] is not
 * [BackupProgress.cancellable].
 */
@Composable
fun BackupProgressDialog(title: String, progress: BackupProgress, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = { /* Non-dismissible while a transfer runs */ },
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(text = title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = progress.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val barModifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .testTag("backup_progress_bar")
                if (progress.total > 0) {
                    LinearProgressIndicator(
                        progress = {
                            (progress.current.toFloat() / progress.total).coerceIn(0f, 1f)
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                        modifier = barModifier
                    )
                    Text(
                        text = "${progress.current} / ${progress.total}",
                        style = MonoTypography.small,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LinearProgressIndicator(
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        modifier = barModifier
                    )
                }
            }
        },
        confirmButton = {
            // Disabled once the transfer is committing and can no longer stop.
            TextButton(
                onClick = onCancel,
                enabled = progress.cancellable,
                shape = CircleShape,
                modifier = Modifier.testTag("btn_cancel_backup")
            ) {
                Text("Cancel")
            }
        },
        modifier = Modifier.testTag("dialog_backup_progress")
    )
}

/** What the backup holds and the settings it brings: a hairline-bordered card, read as one. */
@Composable
fun BackupContentsCard(summary: BackupSummary) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .testTag("backup_summary")
    ) {
        Column {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Text(
                    text = "Backed up ${formatBackupDate(summary.exportedAtMillis)}",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "${countOf(summary.stackCount, "stack")} · " +
                        "${countOf(summary.photoCount, "photo")} · " +
                        countOf(summary.tagCount, "tag"),
                    style = MonoTypography.small,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                val keepExif = if (summary.settings.keepPhotoMetadata) "On" else "Off"
                SummaryLine("Keep EXIF on export: $keepExif")
                SummaryLine("Import cap: ${summary.settings.maxImportDimension} px")
                SummaryLine("App version ${summary.appVersion}")
            }
        }
    }
}

@Composable
private fun SummaryLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** `yyyy-MM-dd HH:mm` in the device's time zone, with ASCII digits in every locale. */
internal fun formatBackupDate(millis: Long): String {
    val calendar = Calendar.getInstance().apply { timeInMillis = millis }
    return String.format(Locale.ROOT, "%1\$tY-%1\$tm-%1\$td %1\$tH:%1\$tM", calendar)
}
