package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.ui.theme.MonoTypography

/**
 * Sheet that jumps the stack's counter to a typed value. With [incrementConfig] the header
 * badge previews the typed value as a formatted tag; without it, it shows [formattedPreview].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCounterDialog(
    currentCounterValue: Int,
    formattedPreview: String,
    onDismiss: () -> Unit,
    onConfirmCounter: (Int) -> Unit,
    incrementConfig: IncrementConfig? = null
) {
    var valueText by rememberSaveable(currentCounterValue) {
        mutableStateOf(currentCounterValue.toString())
    }
    val typedValue = valueText.toIntOrNull()
    val previewLabel = if (incrementConfig != null && typedValue != null) {
        SequenceFormatter.format(typedValue, incrementConfig)
    } else {
        formattedPreview
    }
    val jumpBy: (Int) -> Unit = { delta ->
        valueText = ((typedValue ?: currentCounterValue) + delta).coerceAtLeast(0).toString()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.testTag("sheet_quick_counter")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Jump Counter",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape
                ) {
                    Text(
                        text = previewLabel,
                        style = MonoTypography.large,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .testTag("quick_counter_preview")
                    )
                }
            }

            OutlinedTextField(
                value = valueText,
                onValueChange = { valueText = it.filter { ch -> ch.isDigit() }.take(MAX_DIGITS) },
                label = { Text("Sequence Number") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                textStyle = MonoTypography.large,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_quick_counter_value")
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                AssistChip(
                    onClick = { valueText = "1" },
                    label = { Text("Reset to 1") },
                    shape = CircleShape,
                    modifier = Modifier.testTag("chip_counter_reset")
                )
                listOf(-5, -1, 1, 5).forEach { delta ->
                    AssistChip(
                        onClick = { jumpBy(delta) },
                        label = {
                            Text(
                                text = if (delta < 0) "−${-delta}" else "+$delta",
                                style = MonoTypography.medium
                            )
                        },
                        shape = CircleShape,
                        modifier = Modifier.testTag("chip_counter_jump_$delta")
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onConfirmCounter(typedValue ?: currentCounterValue)
                        onDismiss()
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_confirm_quick_counter")
                ) {
                    Text("Set Counter")
                }
            }
        }
    }
}

/** Keeps a typed counter within [Int] range. */
private const val MAX_DIGITS = 9
