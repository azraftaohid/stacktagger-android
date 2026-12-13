package me.azraftaohid.stacktagger.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.R
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.ui.components.StudioSheetHeader
import me.azraftaohid.stacktagger.ui.theme.MonoTypography

private val QuickPrefixes = listOf("bag-", "box-", "item-", "#", "")
private const val PREVIEW_COUNT = 3

/**
 * New-stack sheet: a live preview of the first tags, name/prefix/start fields with quick prefix
 * chips, and Choose Photos (plus Load Sample Stack when demo content is available).
 */
@OptIn(ExperimentalMaterial3Api::class)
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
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
            FirstTagsPreview(prefix = prefix, start = parsedStart)

            LabeledField(label = "Stack Name") {
                OutlinedTextField(
                    value = stackName,
                    onValueChange = { stackName = it },
                    placeholder = { Text("e.g. Terminal B · Luggage Audit") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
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
                        onValueChange = { startValText = it.filter { ch -> ch.isDigit() } },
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
                    val selected = prefix == value
                    FilterChip(
                        selected = selected,
                        onClick = { prefix = value },
                        label = { Text(if (value.isEmpty()) "None" else value) },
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
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("prefix_chip_$index")
                    )
                }
            }

            Button(
                onClick = { onPickFromGallery(stackName, prefix, parsedStart) },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("btn_pick_gallery_images")
            ) {
                Icon(
                    Icons.Outlined.PhotoLibrary,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Choose Photos")
            }
            if (demoAvailable) {
                OutlinedButton(
                    onClick = onCreateWithDemoImages,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_dialog_create_demo_stack")
                ) {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.create_demo_stack))
                }
            }
        }
    }
}

@Composable
private fun FirstTagsPreview(prefix: String, start: Int) {
    val labels = SequenceFormatter.previewSequence(
        IncrementConfig(prefix = prefix, startValue = start),
        startAt = start,
        count = PREVIEW_COUNT
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = "FIRST TAGS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .testTag("new_stack_preview")
        ) {
            labels.forEachIndexed { index, label ->
                if (index > 0) {
                    Text(text = "→", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    text = label,
                    style = MonoTypography.medium,
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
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
