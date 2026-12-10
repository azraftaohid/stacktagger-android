package me.azraftaohid.stacktagger.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.R

/**
 * New-stack dialog. Choose Photos, Load Sample Stack and Cancel sit in one vertical Column
 * (with no dismissButton), so the buttons never overlap in M3's AlertDialog button row.
 */
@Composable
fun CreateStackDialog(
    demoAvailable: Boolean,
    onDismiss: () -> Unit,
    onPickFromGallery: (name: String, prefix: String, startValue: Int) -> Unit,
    onCreateWithDemoImages: () -> Unit
) {
    var stackName by rememberSaveable {
        mutableStateOf(StacksHomeViewModel.DEFAULT_STACK_NAME)
    }
    var prefix by rememberSaveable { mutableStateOf(StacksHomeViewModel.DEFAULT_PREFIX) }
    var startValText by rememberSaveable {
        mutableStateOf(StacksHomeViewModel.DEFAULT_START_VALUE.toString())
    }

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
                        val startNum = startValText.toIntOrNull()
                            ?: StacksHomeViewModel.DEFAULT_START_VALUE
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
