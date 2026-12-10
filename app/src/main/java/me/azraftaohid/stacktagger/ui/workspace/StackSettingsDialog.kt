package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference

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
    var confirmClear by rememberSaveable { mutableStateOf(false) }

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

                Column(modifier = Modifier.selectableGroup()) {
                    RetroactiveStylePreference.entries.forEach { pref ->
                        PreferenceRadioRow(
                            pref = pref,
                            selected = selectedStylePref == pref,
                            onSelect = { selectedStylePref = pref },
                            modifier = Modifier.testTag("radio_retro_pref_${pref.name}")
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    text = "On Sequence Change",
                    style = MaterialTheme.typography.titleSmall
                )

                Column(modifier = Modifier.selectableGroup()) {
                    RetroactiveStylePreference.entries.forEach { pref ->
                        PreferenceRadioRow(
                            pref = pref,
                            selected = selectedSequencePref == pref,
                            onSelect = { selectedSequencePref = pref },
                            modifier = Modifier.testTag("radio_retro_seq_pref_${pref.name}")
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
                                contentDescription = null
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

/** One radio option: the whole row is a single focus stop that TalkBack reads as a radio button. */
@Composable
private fun PreferenceRadioRow(
    pref: RetroactiveStylePreference,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            // The bare RadioButton (onClick = null) is 20 dp; the row keeps a 48 dp target.
            .heightIn(min = 48.dp)
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = pref.displayName,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
