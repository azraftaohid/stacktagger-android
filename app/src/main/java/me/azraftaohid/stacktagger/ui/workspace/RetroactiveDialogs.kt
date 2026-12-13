package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.R
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.ui.countOf
import me.azraftaohid.stacktagger.ui.theme.MonoTypography

@Composable
fun RetroactiveStyleConfirmationDialog(
    onConfirmFutureOnly: (neverShowAgain: Boolean) -> Unit,
    onConfirmApplyToAll: (neverShowAgain: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var neverShowAgain by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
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
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CheckboxRow(
                    checked = neverShowAgain,
                    onCheckedChange = { neverShowAgain = it },
                    text = stringResource(R.string.never_show_again_on_stack),
                    modifier = Modifier.testTag("checkbox_never_show_again")
                )
            }
        },
        confirmButton = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { onConfirmFutureOnly(neverShowAgain) },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_future_tags_only")
                ) {
                    Text(stringResource(R.string.future_tags_only))
                }
                OutlinedButton(
                    onClick = { onConfirmApplyToAll(neverShowAgain) },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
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
    var neverShowAgain by rememberSaveable { mutableStateOf(false) }
    var selectedVariations by rememberSaveable(
        pending,
        stateSaver = variationSelectionSaver(pending)
    ) {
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
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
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
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (hasMultipleVariations) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            pending.variations.forEachIndexed { idx, (variation, count) ->
                                CheckboxRow(
                                    checked = variation in selectedVariations,
                                    onCheckedChange = { checked ->
                                        selectedVariations = if (checked) {
                                            selectedVariations + variation
                                        } else {
                                            selectedVariations - variation
                                        }
                                    },
                                    text = countOf(count, "tag"),
                                    badge = variation.samplePreview(),
                                    modifier = Modifier.testTag("checkbox_seq_variation_$idx")
                                )
                            }
                        }
                    }
                }

                CheckboxRow(
                    checked = neverShowAgain,
                    onCheckedChange = { neverShowAgain = it },
                    text = stringResource(R.string.never_show_again_on_stack),
                    modifier = Modifier.testTag("checkbox_seq_never_show_again")
                )
            }
        },
        confirmButton = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { onConfirmFutureOnly(neverShowAgain) },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_seq_future_tags_only")
                ) {
                    Text(stringResource(R.string.future_tags_only))
                }
                OutlinedButton(
                    onClick = { onConfirmApplyToSelected(selectedVariations, neverShowAgain) },
                    enabled = selectedVariations.isNotEmpty(),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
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

/** One checkbox option: the whole row is a single focus stop that TalkBack reads as a checkbox. */
@Composable
private fun CheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    text: String,
    modifier: Modifier = Modifier,
    badge: String? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            // The bare Checkbox (onCheckedChange = null) is 20 dp; the row keeps a 48 dp target.
            .heightIn(min = 48.dp)
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(modifier = Modifier.width(8.dp))
        if (badge != null) {
            Text(
                text = badge,
                style = MonoTypography.medium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (badge != null) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        )
    }
}

/** Saves the ticked variations as their indexes in [pending], so rotation keeps the selection. */
private fun variationSelectionSaver(pending: PendingSequenceChange) =
    listSaver<Set<SequenceFormatVariation>, Int>(
        save = { selected ->
            pending.variations.indices.filter { pending.variations[it].first in selected }
        },
        restore = { indexes -> indexes.map { pending.variations[it].first }.toSet() }
    )
