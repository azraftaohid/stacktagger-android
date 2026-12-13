package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagStyle
import me.azraftaohid.stacktagger.ui.components.StudioModalSheet
import me.azraftaohid.stacktagger.ui.countOf
import me.azraftaohid.stacktagger.ui.theme.MonoTypography

/**
 * Edits one tag in a compact bottom sheet with a light scrim, so the photo and the tag being
 * edited stay visible above it.
 */
@Composable
fun TagInspectorDialog(
    tag: TagItem,
    deletePrompt: TagDeletePrompt,
    onDismiss: () -> Unit,
    onSaveEdits: (String, TagStyle) -> Unit,
    onDeleteTag: (deleteAllMatching: Boolean, renumberSubsequent: Boolean) -> Unit
) {
    var labelText by rememberSaveable(tag.id) { mutableStateOf(tag.label) }
    var shapeStyle by rememberSaveable(tag.id) { mutableStateOf(tag.style.shapeStyle) }
    var sizeScale by rememberSaveable(tag.id) { mutableFloatStateOf(tag.style.sizeScale) }
    var bgColorArgb by rememberSaveable(tag.id) {
        mutableLongStateOf(tag.style.backgroundColorArgb)
    }
    var showDeleteConfirmStep by rememberSaveable(tag.id) { mutableStateOf(false) }
    val needsConfirmation =
        deletePrompt.hasDuplicates || deletePrompt.offersRenumberWhenAllDeleted

    if (showDeleteConfirmStep && needsConfirmation) {
        DeleteTagConfirmationDialog(
            label = tag.label,
            prompt = deletePrompt,
            onDeleteTag = onDeleteTag,
            onCancel = { showDeleteConfirmStep = false }
        )
        return
    }

    val draftStyle = tag.style.copy(
        shapeStyle = shapeStyle,
        sizeScale = sizeScale,
        backgroundColorArgb = bgColorArgb
    )

    StudioModalSheet(
        onDismissRequest = onDismiss,
        scrimColor = Color.Black.copy(alpha = 0.35f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InspectorHeader(
                label = labelText.ifBlank { tag.label },
                // The miniature ignores the size slider, so dragging it never shifts the header.
                style = draftStyle,
                deletePrompt = deletePrompt,
                onDelete = {
                    if (needsConfirmation) {
                        showDeleteConfirmStep = true
                    } else {
                        onDeleteTag(false, false)
                    }
                }
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = labelText,
                    onValueChange = { labelText = it },
                    label = { Text("Tag Label") },
                    singleLine = true,
                    textStyle = MonoTypography.large,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_edit_tag_label")
                )

                SectionLabel("Shape")
                ShapeTileRow(
                    selected = shapeStyle,
                    onSelect = { shapeStyle = it },
                    showLabels = false,
                    testTagPrefix = "inspector_shape"
                )

                PercentSlider(
                    title = "Size",
                    value = sizeScale,
                    onValueChange = { sizeScale = it },
                    valueRange = 0.6f..1.8f
                )

                SectionLabel("Colors")
                ColorSwatchRow(
                    selectedArgb = bgColorArgb,
                    onSelectArgb = { bgColorArgb = it },
                    tagPrefix = "inspector_bg"
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                Button(
                    onClick = { onSaveEdits(labelText, draftStyle) },
                    shape = CircleShape,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_save_tag_edits")
                ) {
                    Text("Save Changes")
                }
            }
        }
    }
}

/**
 * The edited tag as a dock-sized miniature, its duplicate count and the delete button. The badge
 * and chip share the space left of the 48 dp delete button and shrink or ellipsize, so a long
 * label never pushes the button off screen.
 */
@Composable
private fun InspectorHeader(
    label: String,
    style: TagStyle,
    deletePrompt: TagDeletePrompt,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            NextTagMiniBadge(
                label = label,
                style = style,
                modifier = Modifier.heightIn(max = HEADER_BADGE_MAX_HEIGHT)
            )
            if (deletePrompt.hasDuplicates) {
                val where = if (deletePrompt.matchingPhotoCount == 1) {
                    "on this photo"
                } else {
                    "across ${countOf(deletePrompt.matchingPhotoCount, "photo")}"
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = "${deletePrompt.matchingTagCount}× $where",
                        style = MonoTypography.small,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
        FilledIconButton(
            onClick = onDelete,
            shape = RoundedCornerShape(12.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.error
            ),
            modifier = Modifier
                .size(48.dp)
                .testTag("btn_delete_tag")
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "Delete tag"
            )
        }
    }
}

/** Tallest the header miniature may render, even at large font scales. */
private val HEADER_BADGE_MAX_HEIGHT = 34.dp

/** One way to delete a tag, offered as a button in the confirmation dialog. */
private data class DeleteOption(
    val text: String,
    val testTag: String,
    val deleteAllMatching: Boolean,
    val renumberSubsequent: Boolean
)

/** The choices for deleting a tag; the first one is the primary action. */
private fun deleteOptionsOf(prompt: TagDeletePrompt): List<DeleteOption> {
    val count = prompt.matchingTagCount
    val single = DeleteOption("Delete Only This Tag", "btn_delete_single_tag", false, false)
    return when {
        !prompt.hasDuplicates -> listOf(
            DeleteOption("Re-number Subsequent", "btn_delete_and_renumber", false, true),
            DeleteOption("Keep Labels", "btn_delete_keep_labels", false, false)
        )

        prompt.offersRenumberWhenAllDeleted -> listOf(
            DeleteOption(
                "Delete All $count & Re-number",
                "btn_delete_all_and_renumber",
                true,
                true
            ),
            DeleteOption(
                "Delete All $count & Keep Labels",
                "btn_delete_all_keep_labels",
                true,
                false
            ),
            single
        )

        else -> listOf(
            DeleteOption("Delete All $count Tags", "btn_delete_all_keep_labels", true, false),
            single
        )
    }
}

private fun deleteMessageOf(label: String, prompt: TagDeletePrompt): String {
    if (!prompt.hasDuplicates) {
        return "Update sequence numbers for subsequent tags or keep their current labels?"
    }
    val where = if (prompt.matchingPhotoCount > 1) {
        "across ${prompt.matchingPhotoCount} photos"
    } else {
        "on this photo"
    }
    val appears = "“$label” appears ${prompt.matchingTagCount} times $where."
    return if (prompt.offersRenumberWhenAllDeleted) {
        "$appears Deleting only this tag leaves the numbering unchanged."
    } else {
        appears
    }
}

@Composable
private fun DeleteTagConfirmationDialog(
    label: String,
    prompt: TagDeletePrompt,
    onDeleteTag: (deleteAllMatching: Boolean, renumberSubsequent: Boolean) -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        icon = {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(
                text = "Delete “$label”?",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Text(
                text = deleteMessageOf(label, prompt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                deleteOptionsOf(prompt).forEachIndexed { index, option ->
                    val onClick = {
                        onDeleteTag(option.deleteAllMatching, option.renumberSubsequent)
                    }
                    val modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(option.testTag)
                    if (index == 0) {
                        Button(
                            onClick = onClick,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = modifier
                        ) {
                            Text(option.text)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onClick,
                            shape = CircleShape,
                            modifier = modifier
                        ) {
                            Text(option.text)
                        }
                    }
                }
                TextButton(
                    onClick = onCancel,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cancel")
                }
            }
        }
    )
}
