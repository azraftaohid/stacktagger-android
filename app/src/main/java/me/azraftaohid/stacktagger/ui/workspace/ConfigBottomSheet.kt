package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.logic.TagMetricsCalculator
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle
import me.azraftaohid.stacktagger.ui.components.TagBadgeVisual
import me.azraftaohid.stacktagger.ui.theme.TagPresetColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigBottomSheet(
    stack: ImageStack,
    initialTab: Int,
    onDismiss: () -> Unit,
    onSaveIncrementConfig: (IncrementConfig, Int) -> Unit,
    onApplyTagStyle: (TagStyle) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by rememberSaveable(initialTab) {
        mutableIntStateOf(initialTab.coerceIn(0, 1))
    }

    var prefix by rememberSaveable(stack.id) { mutableStateOf(stack.incrementConfig.prefix) }
    var suffix by rememberSaveable(stack.id) { mutableStateOf(stack.incrementConfig.suffix) }
    var strategy by rememberSaveable(stack.id) { mutableStateOf(stack.incrementConfig.strategy) }
    var currentValText by rememberSaveable(stack.id, stack.currentCounterValue) {
        mutableStateOf(stack.currentCounterValue.toString())
    }
    var stepValText by rememberSaveable(stack.id) {
        mutableStateOf(stack.incrementConfig.stepValue.toString())
    }

    val initialStyle = stack.currentDefaultStyle
    var sizeScale by rememberSaveable(stack.id) { mutableFloatStateOf(initialStyle.sizeScale) }
    var shapeStyle by rememberSaveable(stack.id) { mutableStateOf(initialStyle.shapeStyle) }
    var bgColorArgb by rememberSaveable(stack.id) {
        mutableLongStateOf(initialStyle.backgroundColorArgb)
    }
    var bgAlpha by rememberSaveable(stack.id) {
        mutableFloatStateOf(initialStyle.backgroundAlpha)
    }
    var textColorArgb by rememberSaveable(stack.id) {
        mutableLongStateOf(initialStyle.textColorArgb)
    }
    var borderColorArgb by rememberSaveable(stack.id) {
        mutableLongStateOf(initialStyle.borderColorArgb)
    }

    val draftConfig = IncrementConfig(
        prefix = prefix,
        suffix = suffix,
        startValue = stack.incrementConfig.startValue,
        stepValue = max(1, stepValText.toIntOrNull() ?: 1),
        strategy = strategy
    )
    // Alphabetic strategies floor the counter at 1, so "0" and "1" never both preview as "A".
    val parsedCounter = SequenceFormatter.clampCounter(
        currentValText.toIntOrNull() ?: stack.currentCounterValue,
        strategy
    )
    val previewSequence = SequenceFormatter.previewSequence(draftConfig, parsedCounter, count = 4)

    val draftStyle = TagStyle(
        sizeScale = sizeScale,
        backgroundColorArgb = bgColorArgb,
        backgroundAlpha = bgAlpha,
        textColorArgb = textColorArgb,
        borderColorArgb = borderColorArgb,
        shapeStyle = shapeStyle
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Sequence") },
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.Numbers,
                            contentDescription = "Sequence Settings"
                        )
                    },
                    modifier = Modifier.testTag("tab_increment_settings")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Style") },
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.Palette,
                            contentDescription = "Tag Style"
                        )
                    },
                    modifier = Modifier.testTag("tab_style_customizer")
                )
            }

            if (selectedTab == 0) {
                IncrementSettingsTabContent(
                    prefix = prefix,
                    onPrefixChange = { prefix = it },
                    suffix = suffix,
                    onSuffixChange = { suffix = it },
                    strategy = strategy,
                    onStrategyChange = { strategy = it },
                    currentValText = currentValText,
                    onCurrentValChange = { currentValText = it.filter { ch -> ch.isDigit() } },
                    stepValText = stepValText,
                    onStepValChange = { stepValText = it.filter { ch -> ch.isDigit() } },
                    previewSequence = previewSequence,
                    onSave = {
                        onSaveIncrementConfig(draftConfig, parsedCounter)
                    }
                )
            } else {
                TagStyleCustomizerTabContent(
                    previewLabel = previewSequence.firstOrNull() ?: "bag-01",
                    draftStyle = draftStyle,
                    onSizeScaleChange = { sizeScale = it },
                    onShapeStyleChange = { shapeStyle = it },
                    onBgColorChange = { bgColorArgb = it },
                    onBgAlphaChange = { bgAlpha = it },
                    onTextColorChange = { textColorArgb = it },
                    onBorderColorChange = { borderColorArgb = it },
                    onApplyStyle = {
                        onApplyTagStyle(draftStyle)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IncrementSettingsTabContent(
    prefix: String,
    onPrefixChange: (String) -> Unit,
    suffix: String,
    onSuffixChange: (String) -> Unit,
    strategy: IncrementStrategy,
    onStrategyChange: (IncrementStrategy) -> Unit,
    currentValText: String,
    onCurrentValChange: (String) -> Unit,
    stepValText: String,
    onStepValChange: (String) -> Unit,
    previewSequence: List<String>,
    onSave: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Preview",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = previewSequence.joinToString(" → "),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("sequence_live_preview_text")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = prefix,
                onValueChange = onPrefixChange,
                label = { Text("Prefix") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_prefix")
            )
            OutlinedTextField(
                value = suffix,
                onValueChange = onSuffixChange,
                label = { Text("Suffix") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_suffix")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = currentValText,
                onValueChange = onCurrentValChange,
                label = { Text("Next Value") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_next_counter")
            )
            OutlinedTextField(
                value = stepValText,
                onValueChange = onStepValChange,
                label = { Text("Step") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_step_size")
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Step:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            listOf(1, 2, 5, 10).forEach { preset ->
                FilterChip(
                    selected = stepValText == preset.toString(),
                    onClick = { onStepValChange(preset.toString()) },
                    label = { Text("+$preset") },
                    modifier = Modifier.testTag("step_preset_$preset")
                )
            }
        }

        Text(
            text = "Format",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            IncrementStrategy.entries.forEach { item ->
                FilterChip(
                    selected = (strategy == item),
                    onClick = { onStrategyChange(item) },
                    label = { Text(item.displayName) },
                    modifier = Modifier.testTag("strategy_chip_${item.name}")
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
        Button(
            onClick = onSave,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("save_increment_config_button")
        ) {
            Text("Save")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagStyleCustomizerTabContent(
    previewLabel: String,
    draftStyle: TagStyle,
    onSizeScaleChange: (Float) -> Unit,
    onShapeStyleChange: (TagShapeStyle) -> Unit,
    onBgColorChange: (Long) -> Unit,
    onBgAlphaChange: (Float) -> Unit,
    onTextColorChange: (Long) -> Unit,
    onBorderColorChange: (Long) -> Unit,
    onApplyStyle: () -> Unit
) {
    val previewMetrics = remember(draftStyle) {
        TagMetricsCalculator.compute(
            imageWidthPx = 560f,
            imageHeightPx = 560f,
            style = draftStyle
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF141820))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
        ) {
            TagBadgeVisual(
                label = previewLabel,
                style = draftStyle,
                metrics = previewMetrics
            )
        }

        Text(
            text = "Shape",
            style = MaterialTheme.typography.titleSmall
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TagShapeStyle.entries.forEach { item ->
                FilterChip(
                    selected = draftStyle.shapeStyle == item,
                    onClick = { onShapeStyleChange(item) },
                    label = { Text(item.displayName) },
                    modifier = Modifier.testTag("shape_chip_${item.name}")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Size",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = "${(draftStyle.sizeScale * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = draftStyle.sizeScale,
            onValueChange = onSizeScaleChange,
            valueRange = 0.6f..1.8f,
            modifier = Modifier.testTag("slider_tag_size")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Opacity",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = "${(draftStyle.backgroundAlpha * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = draftStyle.backgroundAlpha,
            onValueChange = onBgAlphaChange,
            valueRange = 0.2f..1.0f,
            modifier = Modifier.testTag("slider_tag_opacity")
        )

        ColorSwatchRow(
            title = "Background",
            selectedArgb = draftStyle.backgroundColorArgb,
            onSelectArgb = onBgColorChange,
            tagPrefix = "bg_color"
        )

        ColorSwatchRow(
            title = "Text",
            selectedArgb = draftStyle.textColorArgb,
            onSelectArgb = onTextColorChange,
            tagPrefix = "text_color"
        )

        ColorSwatchRow(
            title = "Border",
            selectedArgb = draftStyle.borderColorArgb,
            onSelectArgb = onBorderColorChange,
            tagPrefix = "border_color"
        )

        Spacer(modifier = Modifier.height(4.dp))
        Button(
            onClick = onApplyStyle,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("save_apply_style_button")
        ) {
            Text("Apply Style")
        }
    }
}

@Composable
fun ColorSwatchRow(
    title: String,
    selectedArgb: Long,
    onSelectArgb: (Long) -> Unit,
    tagPrefix: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 2.dp)
        ) {
            TagPresetColors.forEachIndexed { index, argb ->
                val isSelected = selectedArgb == argb
                val swatchColor = Color(argb)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                Color(
                                    0x66FFFFFF
                                )
                            },
                            shape = CircleShape
                        )
                        .clickable { onSelectArgb(argb) }
                        .testTag("${tagPrefix}_swatch_$index")
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected color",
                            tint = if (argb == 0xFFFFFFFFL ||
                                argb == 0xFFF59E0BL
                            ) {
                                Color.Black
                            } else {
                                Color.White
                            },
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
