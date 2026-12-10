package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagInspectorDialog(
    tag: TagItem,
    hasSubsequentTagsInStack: Boolean,
    onDismiss: () -> Unit,
    onSaveEdits: (String, TagStyle) -> Unit,
    onDeleteTag: (renumberSubsequent: Boolean) -> Unit
) {
    var labelText by rememberSaveable(tag.id) { mutableStateOf(tag.label) }
    var shapeStyle by rememberSaveable(tag.id) { mutableStateOf(tag.style.shapeStyle) }
    var sizeScale by rememberSaveable(tag.id) { mutableFloatStateOf(tag.style.sizeScale) }
    var bgColorArgb by rememberSaveable(tag.id) {
        mutableLongStateOf(tag.style.backgroundColorArgb)
    }
    var showDeleteConfirmStep by rememberSaveable(tag.id) { mutableStateOf(false) }

    if (showDeleteConfirmStep && hasSubsequentTagsInStack) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmStep = false },
            title = { Text("Delete \"${tag.label}\"?") },
            text = {
                Text("Update sequence numbers for subsequent tags or keep their current labels?")
            },
            confirmButton = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { onDeleteTag(true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_delete_and_renumber")
                    ) {
                        Text("Re-number Subsequent")
                    }
                    OutlinedButton(
                        onClick = { onDeleteTag(false) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_delete_keep_labels")
                    ) {
                        Text("Keep Labels")
                    }
                    TextButton(
                        onClick = { showDeleteConfirmStep = false },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Cancel")
                    }
                }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Edit Tag")
                TextButton(
                    onClick = {
                        if (hasSubsequentTagsInStack) {
                            showDeleteConfirmStep = true
                        } else {
                            onDeleteTag(false)
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.testTag("btn_delete_tag")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete tag"
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete")
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = labelText,
                    onValueChange = { labelText = it },
                    label = { Text("Label") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_edit_tag_label")
                )

                Text(
                    text = "Shape",
                    style = MaterialTheme.typography.titleSmall
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TagShapeStyle.entries.forEach { shape ->
                        FilterChip(
                            selected = shapeStyle == shape,
                            onClick = { shapeStyle = shape },
                            label = { Text(shape.displayName) }
                        )
                    }
                }

                Text(
                    text = "Size",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = sizeScale,
                    onValueChange = { sizeScale = it },
                    valueRange = 0.6f..1.8f
                )

                ColorSwatchRow(
                    title = "Color",
                    selectedArgb = bgColorArgb,
                    onSelectArgb = { bgColorArgb = it },
                    tagPrefix = "inspector_bg"
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val updatedStyle = tag.style.copy(
                        shapeStyle = shapeStyle,
                        sizeScale = sizeScale,
                        backgroundColorArgb = bgColorArgb
                    )
                    onSaveEdits(labelText, updatedStyle)
                },
                modifier = Modifier.testTag("btn_save_tag_edits")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
