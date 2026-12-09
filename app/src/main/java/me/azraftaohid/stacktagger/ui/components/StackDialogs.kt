package me.azraftaohid.stacktagger.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.R
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle
import me.azraftaohid.stacktagger.viewmodel.ImportProgressState
import me.azraftaohid.stacktagger.viewmodel.PendingSequenceChange

@Composable
fun RetroactiveStyleConfirmationDialog(
    onConfirmFutureOnly: (neverShowAgain: Boolean) -> Unit,
    onConfirmApplyToAll: (neverShowAgain: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var neverShowAgain by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.apply_style_changes_title),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.apply_style_changes_message),
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { neverShowAgain = !neverShowAgain }
                        .padding(vertical = 2.dp)
                        .testTag("checkbox_never_show_again")
                ) {
                    Checkbox(
                        checked = neverShowAgain,
                        onCheckedChange = { neverShowAgain = it }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.never_show_again_on_stack),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { onConfirmFutureOnly(neverShowAgain) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_future_tags_only")
                ) {
                    Text(stringResource(R.string.future_tags_only))
                }
                OutlinedButton(
                    onClick = { onConfirmApplyToAll(neverShowAgain) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_apply_to_all_tags")
                ) {
                    Text(stringResource(R.string.apply_to_all_tags))
                }
            }
        }
    )
}

/**
 * Retroactive Sequence Format Confirmation Dialog:
 * Asks whether to apply the new prefix/suffix/strategy to future tags only or existing tags.
 * When multiple format variations exist among existing tags, displays each variation with a checkbox
 * so only checked variations are updated.
 */
@Composable
fun RetroactiveSequenceConfirmationDialog(
    pending: PendingSequenceChange,
    onConfirmFutureOnly: (neverShowAgain: Boolean) -> Unit,
    onConfirmApplyToSelected: (
        selectedVariations: Set<SequenceFormatVariation>,
        neverShowAgain: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var neverShowAgain by remember { mutableStateOf(false) }
    var selectedVariations by remember(pending) {
        mutableStateOf(pending.variations.map { it.first }.toSet())
    }

    val newSample = remember(pending.newConfig) {
        SequenceFormatter.previewSequence(pending.newConfig, startAt = 1, count = 2)
            .joinToString(", ")
    }
    val hasMultipleVariations = pending.variations.size > 1
    val selectedTagCount = pending.variations
        .filter { it.first in selectedVariations }
        .sumOf { it.second }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Apply Sequence Format",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = if (hasMultipleVariations) {
                        "Apply new format ($newSample) to future tags only, or update selected existing tag formats?"
                    } else {
                        "Apply new format ($newSample) to future tags only, or update all existing tags in this stack?"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )

                if (hasMultipleVariations) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            pending.variations.forEachIndexed { idx, (variation, count) ->
                                val isChecked = variation in selectedVariations
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedVariations = if (isChecked) {
                                                selectedVariations - variation
                                            } else {
                                                selectedVariations + variation
                                            }
                                        }
                                        .padding(vertical = 2.dp)
                                        .testTag("checkbox_seq_variation_$idx")
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedVariations = if (checked) {
                                                selectedVariations + variation
                                            } else {
                                                selectedVariations - variation
                                            }
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${variation.samplePreview()} ($count tags)",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { neverShowAgain = !neverShowAgain }
                        .padding(vertical = 2.dp)
                        .testTag("checkbox_seq_never_show_again")
                ) {
                    Checkbox(
                        checked = neverShowAgain,
                        onCheckedChange = { neverShowAgain = it }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.never_show_again_on_stack),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { onConfirmFutureOnly(neverShowAgain) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_seq_future_tags_only")
                ) {
                    Text(stringResource(R.string.future_tags_only))
                }
                OutlinedButton(
                    onClick = { onConfirmApplyToSelected(selectedVariations, neverShowAgain) },
                    enabled = selectedVariations.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_seq_apply_to_existing")
                ) {
                    val btnLabel = if (hasMultipleVariations) {
                        "Update Selected Tags ($selectedTagCount)"
                    } else {
                        stringResource(R.string.apply_to_all_tags)
                    }
                    Text(btnLabel)
                }
            }
        }
    )
}

@Composable
fun PhotoImportProgressDialog(progress: ImportProgressState) {
    val fraction = if (progress.total > 0) {
        (progress.current.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    AlertDialog(
        onDismissRequest = { /* Non-dismissible while importing */ },
        title = {
            Text(
                text = "Loading Photos",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = progress.label,
                    style = MaterialTheme.typography.bodyMedium
                )
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .testTag("import_photos_progress_bar")
                )
            }
        },
        confirmButton = {}
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagInspectorDialog(
    tag: TagItem,
    hasSubsequentTagsInStack: Boolean,
    onDismiss: () -> Unit,
    onSaveEdits: (String, TagStyle) -> Unit,
    onDeleteTag: (renumberSubsequent: Boolean) -> Unit
) {
    var labelText by remember(tag.id) { mutableStateOf(tag.label) }
    var shapeStyle by remember(tag.id) { mutableStateOf(tag.style.shapeStyle) }
    var sizeScale by remember(tag.id) { mutableFloatStateOf(tag.style.sizeScale) }
    var bgColorArgb by remember(tag.id) { mutableLongStateOf(tag.style.backgroundColorArgb) }
    var showDeleteConfirmStep by remember(tag.id) { mutableStateOf(false) }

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

@Composable
fun StackSettingsDialog(
    stack: ImageStack,
    onDismiss: () -> Unit,
    onSaveSettings: (String, RetroactiveStylePreference, RetroactiveStylePreference) -> Unit,
    onClearAllTags: (resetCounterToStart: Boolean) -> Unit
) {
    var stackName by remember(stack.id) { mutableStateOf(stack.name) }
    var selectedStylePref by remember(stack.id) { mutableStateOf(stack.retroactiveStylePreference) }
    var selectedSequencePref by remember(stack.id) {
        mutableStateOf(stack.retroactiveSequencePreference)
    }
    var confirmClear by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Stack Settings") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = stackName,
                    onValueChange = { stackName = it },
                    label = { Text("Stack Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_stack_settings_name")
                )

                HorizontalDivider()

                Text(
                    text = "On Style Change",
                    style = MaterialTheme.typography.titleSmall
                )

                RetroactiveStylePreference.entries.forEach { pref ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedStylePref = pref }
                            .padding(vertical = 1.dp)
                            .testTag("radio_retro_pref_${pref.name}")
                    ) {
                        RadioButton(
                            selected = selectedStylePref == pref,
                            onClick = { selectedStylePref = pref }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = pref.displayName,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    text = "On Sequence Change",
                    style = MaterialTheme.typography.titleSmall
                )

                RetroactiveStylePreference.entries.forEach { pref ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedSequencePref = pref }
                            .padding(vertical = 1.dp)
                            .testTag("radio_retro_seq_pref_${pref.name}")
                    ) {
                        RadioButton(
                            selected = selectedSequencePref == pref,
                            onClick = { selectedSequencePref = pref }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = pref.displayName,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                if (stack.tags.isNotEmpty()) {
                    HorizontalDivider()
                    if (!confirmClear) {
                        OutlinedButton(
                            onClick = { confirmClear = true },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("btn_prompt_clear_tags")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Clear all tags"
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clear All Tags")
                        }
                    } else {
                        Button(
                            onClick = { onClearAllTags(true) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("btn_confirm_clear_tags")
                        ) {
                            Text("Confirm Clear & Reset")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveSettings(stackName, selectedStylePref, selectedSequencePref)
                },
                modifier = Modifier.testTag("btn_save_stack_settings")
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

@Composable
fun QuickCounterAdjustDialog(
    currentCounterValue: Int,
    formattedPreview: String,
    onDismiss: () -> Unit,
    onConfirmCounter: (Int) -> Unit
) {
    var valueText by remember(currentCounterValue) {
        mutableStateOf(currentCounterValue.toString())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Next Counter ($formattedPreview)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = valueText,
                    onValueChange = { valueText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Sequence Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_quick_counter_value")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { valueText = "1" }) {
                        Text("Reset to 1")
                    }
                    OutlinedButton(
                        onClick = {
                            val v = (valueText.toIntOrNull() ?: currentCounterValue) + 1
                            valueText = v.toString()
                        }
                    ) {
                        Text("+1")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = valueText.toIntOrNull() ?: currentCounterValue
                    onConfirmCounter(parsed)
                    onDismiss()
                },
                modifier = Modifier.testTag("btn_confirm_quick_counter")
            ) {
                Text("Set")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportBottomSheet(
    stack: ImageStack,
    activeImageTitle: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSaveCurrentImageToGallery: () -> Unit,
    onSaveEntireStackToGallery: () -> Unit,
    onShareCurrentImage: () -> Unit,
    onShareEntireStack: () -> Unit,
    onExportCsvSummary: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Export",
                style = MaterialTheme.typography.headlineSmall
            )

            if (isBusy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(vertical = 16.dp)
                ) {
                    CircularProgressIndicator()
                    Text("Rendering...")
                }
            } else {
                Button(
                    onClick = onSaveCurrentImageToGallery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_export_gallery_current")
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save Current Photo")
                }
                OutlinedButton(
                    onClick = onSaveEntireStackToGallery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_export_gallery_all")
                ) {
                    Icon(Icons.Outlined.Collections, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save All Photos (${stack.images.size})")
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                OutlinedButton(
                    onClick = onShareCurrentImage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_share_current_image")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Share Current Photo")
                }
                OutlinedButton(
                    onClick = onShareEntireStack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_share_entire_stack")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Share All Photos")
                }
                OutlinedButton(
                    onClick = onExportCsvSummary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_export_csv_report")
                ) {
                    Icon(Icons.Outlined.Description, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Export CSV (${stack.tags.size})")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

/**
 * Fixed CreateNewStackDialog: Places Choose Photos, Load Sample Stack, and Cancel inside
 * a single vertical Column (with dismissButton = null) so buttons never overlap in M3 AlertDialogFlowRow.
 */
@Composable
fun CreateNewStackDialog(
    demoAvailable: Boolean,
    onDismiss: () -> Unit,
    onPickFromGallery: (name: String, prefix: String, startValue: Int) -> Unit,
    onCreateWithDemoImages: () -> Unit
) {
    var stackName by remember { mutableStateOf("Inventory") }
    var prefix by remember { mutableStateOf("bag-") }
    var startValText by remember { mutableStateOf("1") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "New Stack",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = stackName,
                    onValueChange = { stackName = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_new_stack_name")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = prefix,
                        onValueChange = { prefix = it },
                        label = { Text("Prefix") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_new_stack_prefix")
                    )
                    OutlinedTextField(
                        value = startValText,
                        onValueChange = { startValText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Start #") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.8f)
                            .testTag("input_new_stack_start")
                    )
                }
            }
        },
        confirmButton = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        val startNum = startValText.toIntOrNull() ?: 1
                        onPickFromGallery(stackName, prefix, startNum)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_pick_gallery_images")
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Choose Photos")
                }
                if (demoAvailable) {
                    OutlinedButton(
                        onClick = onCreateWithDemoImages,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_dialog_create_demo_stack")
                    ) {
                        Text(
                            text = stringResource(R.string.create_demo_stack),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .testTag("btn_cancel_new_stack")
                ) {
                    Text("Cancel")
                }
            }
        }
    )
}
