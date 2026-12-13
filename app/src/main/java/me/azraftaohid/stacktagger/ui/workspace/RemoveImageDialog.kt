package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * Confirms removing a photo with its tags. When tags on other photos were placed after the
 * removed ones it asks, as tag deletion does, whether to re-number them or keep their labels.
 */
@Composable
fun RemoveImageDialog(
    prompt: RemoveImagePrompt,
    onRemove: (renumberSubsequent: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val tagText = when (prompt.tagCount) {
        0 -> "It has no tags."
        1 -> "Its 1 tag will be deleted with it."
        else -> "Its ${prompt.tagCount} tags will be deleted with it."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                text = "Remove “${prompt.image.title}”?",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = tagText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (prompt.offersRenumber) {
                    Text(
                        text = "Update sequence numbers for higher-numbered tags on other " +
                            "photos or keep their current labels?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (prompt.offersRenumber) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { onRemove(true) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_remove_image_renumber")
                    ) {
                        Text("Re-number Subsequent")
                    }
                    OutlinedButton(
                        onClick = { onRemove(false) },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_remove_image_keep_labels")
                    ) {
                        Text("Keep Labels")
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                        Text("Cancel")
                    }
                }
            } else {
                Button(
                    onClick = { onRemove(false) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("btn_remove_image_confirm")
                ) {
                    Text("Remove")
                }
            }
        },
        dismissButton = if (prompt.offersRenumber) {
            null
        } else {
            {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}
