package me.azraftaohid.stacktagger.ui.home

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.domain.model.StackSummary
import me.azraftaohid.stacktagger.ui.countOf

/** Confirms deleting [stack], naming it with the photos and tags that go with it. */
@Composable
fun DeleteStackDialog(stack: StackSummary, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Delete “${stack.name}”?",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Text(
                text = deleteStackMessage(stack),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("btn_confirm_delete_stack")
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier.testTag("btn_cancel_delete_stack")
            ) {
                Text("Cancel")
            }
        },
        modifier = Modifier.testTag("dialog_delete_stack")
    )
}

/** The dialog body, e.g. `“Inventory”, its 2 photos and 17 tags will be deleted. ...`. */
fun deleteStackMessage(stack: StackSummary): String {
    val photos = countOf(stack.imageCount, "photo")
    val tags = countOf(stack.tagCount, "tag")
    return "“${stack.name}”, its $photos and $tags will be deleted. This cannot be undone."
}
