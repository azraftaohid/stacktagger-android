package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun QuickCounterDialog(
    currentCounterValue: Int,
    formattedPreview: String,
    onDismiss: () -> Unit,
    onConfirmCounter: (Int) -> Unit
) {
    var valueText by rememberSaveable(currentCounterValue) {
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
