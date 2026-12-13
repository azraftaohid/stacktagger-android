package me.azraftaohid.stacktagger.ui.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.ui.components.SequencePreviewStrip
import me.azraftaohid.stacktagger.ui.components.StudioModalSheet
import me.azraftaohid.stacktagger.ui.components.StudioPillButton
import me.azraftaohid.stacktagger.ui.components.StudioSheetHeader
import me.azraftaohid.stacktagger.ui.theme.MonoTypography

private val QuickPrefixes = listOf("bag-", "box-", "item-", "#", "")
private const val PREVIEW_COUNT = 3

/** Keeps the start value inside `Int` so a long entry is cut, not silently reset to 1. */
private const val MAX_START_DIGITS = 9

/**
 * New-stack sheet: a live preview of the first tags, name/prefix/start fields with quick prefix
 * chips, and Choose Photos (plus Load Sample Stack when demo content is available). Opening it
 * focuses Stack Name and raises the keyboard.
 */
@Composable
fun CreateStackDialog(
    demoAvailable: Boolean,
    onDismiss: () -> Unit,
    onPickFromGallery: (name: String, prefix: String, startValue: Int) -> Unit,
    onCreateWithDemoImages: () -> Unit
) {
    var stackName by rememberSaveable { mutableStateOf("") }
    var prefix by rememberSaveable { mutableStateOf(StacksHomeViewModel.DEFAULT_PREFIX) }
    var startValText by rememberSaveable {
        mutableStateOf(StacksHomeViewModel.DEFAULT_START_VALUE.toString())
    }
    val parsedStart = startValText.toIntOrNull() ?: StacksHomeViewModel.DEFAULT_START_VALUE
    val nameFocusRequester = remember { FocusRequester() }

    StudioModalSheet(onDismissRequest = onDismiss) {
        val keyboard = LocalSoftwareKeyboardController.current
        val windowInfo = LocalWindowInfo.current
        LaunchedEffect(windowInfo) {
            // Focus requested before the sheet's window gains focus is dropped when it does.
            snapshotFlow { windowInfo.isWindowFocused }.first { it }
            nameFocusRequester.requestFocus()
            keyboard?.show()
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
        ) {
            StudioSheetHeader(
                title = "New Stack",
                onClose = onDismiss,
                closeTestTag = "btn_cancel_new_stack"
            )
            SequencePreviewStrip(
                title = "First tags",
                labels = SequenceFormatter.previewSequence(
                    IncrementConfig(prefix = prefix, startValue = parsedStart),
                    startAt = parsedStart,
                    count = PREVIEW_COUNT
                ),
                previewTestTag = "new_stack_preview"
            )

            LabeledField(label = "Stack Name") {
                OutlinedTextField(
                    value = stackName,
                    onValueChange = { stackName = it },
                    placeholder = { Text("e.g. Terminal B · Luggage Audit") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(nameFocusRequester)
                        .semantics { contentDescription = "Stack Name" }
                        .testTag("input_new_stack_name")
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LabeledField(label = "Prefix", modifier = Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = prefix,
                        onValueChange = { prefix = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Prefix" }
                            .testTag("input_new_stack_prefix")
                    )
                }
                LabeledField(label = "Start #", modifier = Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = startValText,
                        onValueChange = { input ->
                            startValText = input.filter(Char::isDigit).take(MAX_START_DIGITS)
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Start number" }
                            .testTag("input_new_stack_start")
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                QuickPrefixes.forEachIndexed { index, value ->
                    QuickPrefixChip(
                        value = value,
                        selected = prefix == value,
                        onClick = { prefix = value },
                        modifier = Modifier.testTag("prefix_chip_$index")
                    )
                }
            }

            StudioPillButton(
                text = "Choose Photos",
                onClick = { onPickFromGallery(stackName, prefix, parsedStart) },
                icon = Icons.Outlined.PhotoLibrary,
                modifier = Modifier.testTag("btn_pick_gallery_images")
            )
            if (demoAvailable) {
                DemoStackOutlinedButton(
                    onClick = onCreateWithDemoImages,
                    modifier = Modifier.testTag("btn_dialog_create_demo_stack")
                )
            }
        }
    }
}

/** Tonal quick-prefix chip; prefix values render in mono, `None` in the UI sans. */
@Composable
private fun QuickPrefixChip(
    value: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            if (value.isEmpty()) {
                Text("None")
            } else {
                Text(text = value, style = MonoTypography.medium)
            }
        },
        leadingIcon = if (selected) {
            {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            null
        },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.surfaceContainerHigh,
            labelColor = colors.onSurface,
            selectedContainerColor = colors.primary,
            selectedLabelColor = colors.onPrimary,
            selectedLeadingIconColor = colors.onPrimary
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colors.outlineVariant,
            selectedBorderColor = Color.Transparent,
            borderWidth = 1.dp
        ),
        modifier = modifier
    )
}

@Composable
private fun LabeledField(
    label: String,
    modifier: Modifier = Modifier,
    field: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        field()
    }
}
