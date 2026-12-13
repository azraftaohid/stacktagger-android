package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.ui.components.StudioSegmentedToggle
import me.azraftaohid.stacktagger.ui.components.StudioSheetHeader
import me.azraftaohid.stacktagger.ui.countOf

private const val DANGER_BORDER_ALPHA = 0.4f

/** Short segment labels, in [RetroactiveStylePreference.entries] order. */
private val PREFERENCE_LABELS = listOf("Ask", "Future", "All")

/**
 * The stack's name, its retroactive defaults for style and sequence changes, and clearing all
 * tags behind an inline two-step confirmation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StackSettingsDialog(
    stack: ImageStack,
    onDismiss: () -> Unit,
    onSaveSettings: (String, RetroactiveStylePreference, RetroactiveStylePreference) -> Unit,
    onClearAllTags: (resetCounterToStart: Boolean) -> Unit
) {
    var stackName by rememberSaveable(stack.id) { mutableStateOf(stack.name) }
    var selectedStylePref by rememberSaveable(stack.id) {
        mutableStateOf(stack.retroactiveStylePreference)
    }
    var selectedSequencePref by rememberSaveable(stack.id) {
        mutableStateOf(stack.retroactiveSequencePreference)
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StudioSheetHeader(title = "Stack Settings", onClose = onDismiss)

            OutlinedTextField(
                value = stackName,
                onValueChange = { stackName = it },
                label = { Text("Stack Name") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_stack_settings_name")
            )

            RetroactiveDefaultsCard(
                stylePref = selectedStylePref,
                onStylePrefChange = { selectedStylePref = it },
                sequencePref = selectedSequencePref,
                onSequencePrefChange = { selectedSequencePref = it }
            )

            if (stack.tags.isNotEmpty()) {
                DangerZoneCard(
                    stackId = stack.id,
                    tagCount = stack.tags.size,
                    onConfirmClear = { onClearAllTags(true) }
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSaveSettings(stackName, selectedStylePref, selectedSequencePref)
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 24.dp),
                    modifier = Modifier.testTag("btn_save_stack_settings")
                ) {
                    Text("Save")
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun RetroactiveDefaultsCard(
    stylePref: RetroactiveStylePreference,
    onStylePrefChange: (RetroactiveStylePreference) -> Unit,
    sequencePref: RetroactiveStylePreference,
    onSequencePrefChange: (RetroactiveStylePreference) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "RETROACTIVE DEFAULTS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            PreferenceToggle(
                title = "When changing style",
                selected = stylePref,
                onSelect = onStylePrefChange,
                tagPrefix = "radio_retro_pref_"
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PreferenceToggle(
                title = "When changing sequence",
                selected = sequencePref,
                onSelect = onSequencePrefChange,
                tagPrefix = "radio_retro_seq_pref_"
            )
        }
    }
}

@Composable
private fun PreferenceToggle(
    title: String,
    selected: RetroactiveStylePreference,
    onSelect: (RetroactiveStylePreference) -> Unit,
    tagPrefix: String
) {
    val entries = RetroactiveStylePreference.entries
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        StudioSegmentedToggle(
            options = PREFERENCE_LABELS,
            selectedIndex = entries.indexOf(selected),
            onSelect = { index -> onSelect(entries[index]) },
            optionTestTags = entries.map { "$tagPrefix${it.name}" },
            // The control shares the card's fill, so an outline keeps its pill shape visible.
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
        )
    }
}

@Composable
private fun DangerZoneCard(stackId: String, tagCount: Int, onConfirmClear: () -> Unit) {
    var confirmClear by rememberSaveable(stackId) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.errorContainer,
        border = BorderStroke(1.dp, colors.error.copy(alpha = DANGER_BORDER_ALPHA)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Clear All Tags",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onErrorContainer
                )
                Text(
                    text = "Removes ${countOf(tagCount, "tag")} and resets counter",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            if (!confirmClear) {
                OutlinedButton(
                    onClick = { confirmClear = true },
                    shape = CircleShape,
                    border = BorderStroke(1.dp, colors.error),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier.testTag("btn_prompt_clear_tags")
                ) {
                    Text("Clear")
                }
            } else {
                Button(
                    onClick = onConfirmClear,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.error,
                        contentColor = colors.onError
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier.testTag("btn_confirm_clear_tags")
                ) {
                    Text("Confirm")
                }
            }
        }
    }
}
