package me.azraftaohid.stacktagger.ui.home

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import me.azraftaohid.stacktagger.domain.model.StackSummary

/** Confirms deleting [stack], naming it with the photos and tags that go with it. */
@Composable
fun DeleteStackDialog(stack: StackSummary, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Delete \"${stack.name}\"?",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Text(
                text = deleteStackMessage(stack),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.testTag("btn_confirm_delete_stack")
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("btn_cancel_delete_stack")
            ) {
                Text("Cancel")
            }
        },
        modifier = Modifier.testTag("dialog_delete_stack")
    )
}

/** The dialog body, e.g. `"Inventory", its 2 photos and 17 tags will be deleted. ...`. */
fun deleteStackMessage(stack: StackSummary): String {
    val photos = if (stack.imageCount == 1) "1 photo" else "${stack.imageCount} photos"
    val tags = if (stack.tagCount == 1) "1 tag" else "${stack.tagCount} tags"
    return "\"${stack.name}\", its $photos and $tags will be deleted. This cannot be undone."
}
