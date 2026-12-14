package me.azraftaohid.stacktagger.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.domain.model.BackupImportMode
import me.azraftaohid.stacktagger.domain.model.BackupSummary
import me.azraftaohid.stacktagger.ui.components.BackupContentsCard
import me.azraftaohid.stacktagger.ui.components.BackupProgressDialog
import me.azraftaohid.stacktagger.ui.components.CHECKING_BACKUP_FILE

private const val SELECTED_MODE_ALPHA = 0.45f

/** Shows the dialog [state] calls for: progress while busy, the import choice once inspected. */
@Composable
fun BackupTransferDialogs(
    state: BackupTransferState,
    onConfirmImport: (BackupImportMode) -> Unit,
    onDismissImport: () -> Unit,
    onCancelTransfer: () -> Unit
) {
    when (state) {
        BackupTransferState.Idle -> Unit

        is BackupTransferState.Exporting ->
            BackupProgressDialog("Exporting Backup", state.progress, onCancelTransfer)

        BackupTransferState.Inspecting ->
            BackupProgressDialog("Checking Backup", CHECKING_BACKUP_FILE, onCancelTransfer)

        is BackupTransferState.ConfirmImport ->
            BackupImportConfirmDialog(state.summary, onConfirmImport, onDismissImport)

        is BackupTransferState.Importing ->
            BackupProgressDialog("Restoring Backup", state.progress, onCancelTransfer)
    }
}

/**
 * Asks how to import a validated backup, showing what it holds. Merge is preselected; choosing
 * Replace All reveals a warning and turns the confirm button destructive.
 */
@Composable
fun BackupImportConfirmDialog(
    summary: BackupSummary,
    onConfirm: (BackupImportMode) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedMode by rememberSaveable { mutableStateOf(BackupImportMode.MERGE) }
    val replacing = selectedMode == BackupImportMode.REPLACE_ALL
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import backup?", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                BackupContentsCard(summary)
                Column(modifier = Modifier.fillMaxWidth().selectableGroup()) {
                    ImportModeRow(
                        title = "Merge with existing data",
                        description = "Keep your current stacks and add backed-up stacks as " +
                            "new copies. App settings will be updated.",
                        selected = !replacing,
                        onClick = { selectedMode = BackupImportMode.MERGE },
                        tag = "radio_import_mode_merge"
                    )
                    ImportModeRow(
                        title = "Replace all app data",
                        description = "Permanently delete all current stacks and photos, then " +
                            "restore from this backup.",
                        selected = replacing,
                        onClick = { selectedMode = BackupImportMode.REPLACE_ALL },
                        tag = "radio_import_mode_replace"
                    )
                }
                if (replacing) ReplaceAllWarning()
            }
        },
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedMode) },
                shape = CircleShape,
                colors = if (replacing) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier.testTag("btn_confirm_backup_import")
            ) {
                Text(if (replacing) "Replace All" else "Merge Backup")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier.testTag("btn_cancel_backup_import")
            ) {
                Text("Cancel")
            }
        },
        modifier = Modifier.testTag("dialog_confirm_backup_import")
    )
}

@Composable
private fun ImportModeRow(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    val highlight = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = SELECTED_MODE_ALPHA)
    } else {
        Color.Transparent
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(highlight)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(tag)
    ) {
        Icon(
            imageVector = if (selected) {
                Icons.Filled.CheckCircle
            } else {
                Icons.Outlined.RadioButtonUnchecked
            },
            contentDescription = null,
            tint = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun ReplaceAllWarning() {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer, MaterialTheme.shapes.medium)
            .padding(12.dp)
            .semantics(mergeDescendants = true) {}
            .testTag("text_replace_all_warning")
    ) {
        Icon(
            imageVector = Icons.Outlined.WarningAmber,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "All current stacks and photos on this device will be permanently deleted. " +
                "This cannot be undone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer
        )
    }
}
