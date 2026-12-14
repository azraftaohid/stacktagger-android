package me.azraftaohid.stacktagger.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.domain.model.BackupSummary
import me.azraftaohid.stacktagger.ui.components.BackupContentsCard
import me.azraftaohid.stacktagger.ui.components.BackupProgressDialog
import me.azraftaohid.stacktagger.ui.components.CHECKING_BACKUP_FILE

/** Shows the dialog [state] calls for: progress while busy, the confirmation once inspected. */
@Composable
fun HomeRestoreDialogs(
    state: HomeRestoreState,
    onConfirmRestore: () -> Unit,
    onDismissRestore: () -> Unit,
    onCancelTransfer: () -> Unit
) {
    when (state) {
        HomeRestoreState.Idle -> Unit

        HomeRestoreState.Inspecting ->
            BackupProgressDialog("Checking Backup", CHECKING_BACKUP_FILE, onCancelTransfer)

        is HomeRestoreState.AwaitingConfirmation ->
            HomeRestoreConfirmDialog(state.summary, onConfirmRestore, onDismissRestore)

        is HomeRestoreState.Restoring ->
            BackupProgressDialog("Restoring Backup", state.progress, onCancelTransfer)
    }
}

/**
 * Confirms restoring a validated backup into the empty library, showing what it holds. There is
 * no Merge or Replace All choice: Home restores by merging, which deletes nothing.
 */
@Composable
fun HomeRestoreConfirmDialog(summary: BackupSummary, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restore backup?", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                BackupContentsCard(summary)
            }
        },
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = CircleShape,
                modifier = Modifier.testTag("btn_confirm_home_restore")
            ) {
                Text("Restore")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier.testTag("btn_cancel_home_restore")
            ) {
                Text("Cancel")
            }
        },
        modifier = Modifier.testTag("dialog_confirm_home_restore")
    )
}
