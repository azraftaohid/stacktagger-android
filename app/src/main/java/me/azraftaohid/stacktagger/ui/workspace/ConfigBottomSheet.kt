package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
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
import me.azraftaohid.stacktagger.ui.components.StudioSegmentedToggle
import me.azraftaohid.stacktagger.ui.theme.MonoTypography
import me.azraftaohid.stacktagger.ui.theme.TagPresetColors

private const val COLOR_TARGET_FILL = 0
private const val COLOR_TARGET_TEXT = 1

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
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            StudioSegmentedToggle(
                options = listOf("Sequence", "Style"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                optionTestTags = listOf("tab_increment_settings", "tab_style_customizer"),
                modifier = Modifier.padding(horizontal = 20.dp)
            )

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
    val fieldShape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // The next tags as miniature pills joined by arrows; TalkBack reads one string.
        val colors = MaterialTheme.colorScheme
        val stageShape = RoundedCornerShape(14.dp)
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(stageShape)
                .background(colors.surfaceContainerLowest)
                .border(1.dp, colors.outlineVariant, stageShape)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Text(
                text = "UPCOMING SEQUENCE",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sequence_live_preview_text")
                    .clearAndSetSemantics {
                        text = AnnotatedString(previewSequence.joinToString(" → "))
                    }
            ) {
                previewSequence.forEachIndexed { index, label ->
                    if (index > 0) {
                        Text(
                            text = "→",
                            style = MonoTypography.small,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                    }
                    Text(
                        text = label,
                        style = MonoTypography.small.copy(fontWeight = FontWeight.Bold),
                        color = colors.onPrimary,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.primary)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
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
                textStyle = MonoTypography.large.copy(fontWeight = FontWeight.Medium),
                shape = fieldShape,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_prefix")
            )
            OutlinedTextField(
                value = suffix,
                onValueChange = onSuffixChange,
                label = { Text("Suffix") },
                placeholder = { Text("Optional") },
                singleLine = true,
                textStyle = MonoTypography.large.copy(fontWeight = FontWeight.Medium),
                shape = fieldShape,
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
                textStyle = MonoTypography.large.copy(fontWeight = FontWeight.Medium),
                shape = fieldShape,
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
                textStyle = MonoTypography.large.copy(fontWeight = FontWeight.Medium),
                shape = fieldShape,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_step_size")
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 2, 5, 10).forEach { preset ->
                StudioChip(
                    text = "+$preset",
                    selected = stepValText == preset.toString(),
                    onClick = { onStepValChange(preset.toString()) },
                    modifier = Modifier.testTag("step_preset_$preset")
                )
            }
        }

        SectionLabel("Format")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            IncrementStrategy.entries.forEach { item ->
                StudioChip(
                    text = item.displayName,
                    selected = strategy == item,
                    onClick = { onStrategyChange(item) },
                    modifier = Modifier.testTag("strategy_chip_${item.name}")
                )
            }
        }

        PillCta(
            text = "Save Sequence",
            onClick = onSave,
            modifier = Modifier
                .padding(top = 6.dp)
                .testTag("save_increment_config_button")
        )
    }
}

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
    var colorTarget by rememberSaveable { mutableIntStateOf(COLOR_TARGET_FILL) }
    val previewMetrics = remember(draftStyle) {
        TagMetricsCalculator.compute(
            imageWidthPx = 560f,
            imageHeightPx = 560f,
            style = draftStyle
        )
    }
    val colors = MaterialTheme.colorScheme
    val stageShape = RoundedCornerShape(16.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(stageShape)
                .background(colors.surfaceContainerLowest)
                .border(1.dp, colors.outlineVariant, stageShape)
        ) {
            TagBadgeVisual(
                measured = rememberMeasuredTag(previewLabel, draftStyle, previewMetrics),
                style = draftStyle,
                metrics = previewMetrics
            )
            Text(
                text = "Live preview",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        SectionLabel("Shape")
        ShapeTileRow(
            selected = draftStyle.shapeStyle,
            onSelect = onShapeStyleChange,
            showLabels = true,
            testTagPrefix = "shape_chip"
        )

        PercentSlider(
            title = "Size",
            value = draftStyle.sizeScale,
            onValueChange = onSizeScaleChange,
            valueRange = 0.6f..1.8f,
            testTag = "slider_tag_size"
        )
        PercentSlider(
            title = "Opacity",
            value = draftStyle.backgroundAlpha,
            onValueChange = onBgAlphaChange,
            valueRange = 0.2f..1.0f,
            testTag = "slider_tag_opacity"
        )

        SectionLabel("Colors")
        StudioSegmentedToggle(
            options = listOf("Fill", "Text", "Border"),
            selectedIndex = colorTarget,
            onSelect = { colorTarget = it },
            optionTestTags = listOf("color_target_fill", "color_target_text", "color_target_border")
        )
        ColorSwatchRow(
            selectedArgb = when (colorTarget) {
                COLOR_TARGET_FILL -> draftStyle.backgroundColorArgb
                COLOR_TARGET_TEXT -> draftStyle.textColorArgb
                else -> draftStyle.borderColorArgb
            },
            onSelectArgb = when (colorTarget) {
                COLOR_TARGET_FILL -> onBgColorChange
                COLOR_TARGET_TEXT -> onTextColorChange
                else -> onBorderColorChange
            },
            tagPrefix = when (colorTarget) {
                COLOR_TARGET_FILL -> "bg_color"
                COLOR_TARGET_TEXT -> "text_color"
                else -> "border_color"
            }
        )

        PillCta(
            text = "Apply Style",
            onClick = onApplyStyle,
            modifier = Modifier
                .padding(top = 6.dp)
                .testTag("save_apply_style_button")
        )
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface
    )
}

/** A full-width 52 dp pill primary button. */
@Composable
internal fun PillCta(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        shape = CircleShape,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

/** A titled slider with its value as a mono percentage on the right. */
@Composable
internal fun PercentSlider(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${(value * 100).roundToInt()}%",
                style = MonoTypography.medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}

/** A compact rounded tonal chip with mono text; selected chips get a vermilion outline. */
@Composable
private fun StudioChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val chipShape = RoundedCornerShape(10.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(chipShape)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainerHigh)
            .border(
                width = 1.dp,
                color = if (selected) colors.primary else colors.outlineVariant,
                shape = chipShape
            )
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 14.dp)
    ) {
        Text(
            text = text,
            style = MonoTypography.medium,
            color = if (selected) colors.onPrimaryContainer else colors.onSurface
        )
    }
}

/** Five equal-width tiles, one per [TagShapeStyle], each drawing a miniature glyph. */
@Composable
internal fun ShapeTileRow(
    selected: TagShapeStyle,
    onSelect: (TagShapeStyle) -> Unit,
    showLabels: Boolean,
    modifier: Modifier = Modifier,
    testTagPrefix: String? = null
) {
    val colors = MaterialTheme.colorScheme
    val tileShape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TagShapeStyle.entries.forEach { shape ->
            val isSelected = shape == selected
            val label = if (shape == TagShapeStyle.RECTANGLE) "Rect" else shape.displayName
            val ink = if (isSelected) colors.primary else colors.onSurfaceVariant
            val tileFill = if (isSelected) colors.primaryContainer else colors.surfaceContainerHigh
            val labelInk = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant
            val a11yLabel = if (showLabels) {
                Modifier
            } else {
                Modifier.semantics { contentDescription = label }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                modifier = Modifier
                    .weight(1f)
                    .height(if (showLabels) 64.dp else 48.dp)
                    .clip(tileShape)
                    .background(tileFill)
                    .border(
                        width = 1.dp,
                        color = if (isSelected) colors.primary else colors.outlineVariant,
                        shape = tileShape
                    )
                    .selectable(
                        selected = isSelected,
                        onClick = { onSelect(shape) },
                        role = Role.RadioButton
                    )
                    .then(a11yLabel)
                    .then(
                        if (testTagPrefix != null) {
                            Modifier.testTag("${testTagPrefix}_${shape.name}")
                        } else {
                            Modifier
                        }
                    )
            ) {
                Canvas(modifier = Modifier.size(20.dp)) { drawShapeGlyph(shape, ink) }
                if (showLabels) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = labelInk,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** Draws a minimal outline glyph of [shape] filling this draw scope. */
private fun DrawScope.drawShapeGlyph(shape: TagShapeStyle, color: Color) {
    val stroke = Stroke(width = 1.6.dp.toPx())
    val w = size.width
    val h = size.height
    when (shape) {
        TagShapeStyle.PILL_BADGE -> drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.05f, h * 0.25f),
            size = Size(w * 0.9f, h * 0.5f),
            cornerRadius = CornerRadius(h * 0.25f, h * 0.25f),
            style = stroke
        )

        TagShapeStyle.CIRCLE -> drawCircle(color = color, radius = w * 0.42f, style = stroke)

        TagShapeStyle.RECTANGLE -> drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.05f, h * 0.2f),
            size = Size(w * 0.9f, h * 0.6f),
            cornerRadius = CornerRadius(h * 0.05f, h * 0.05f),
            style = stroke
        )

        TagShapeStyle.PIN_MARKER -> {
            val radius = w * 0.24f
            val center = Offset(w / 2f, h * 0.34f)
            drawCircle(color = color, radius = radius, center = center, style = stroke)
            drawLine(
                color = color,
                start = Offset(center.x, center.y + radius),
                end = Offset(center.x, h * 0.95f),
                strokeWidth = stroke.width
            )
        }

        TagShapeStyle.TEXT_ONLY_OUTLINE -> drawRect(
            color = color,
            topLeft = Offset(w * 0.1f, h * 0.2f),
            size = Size(w * 0.8f, h * 0.6f),
            style = Stroke(
                width = stroke.width,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))
            )
        )
    }
}

/**
 * One horizontal row of [TagPresetColors], tagged `${tagPrefix}_swatches`; each swatch is tagged
 * `${tagPrefix}_swatch_$index`.
 */
@Composable
fun ColorSwatchRow(
    selectedArgb: Long,
    onSelectArgb: (Long) -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    val ring = MaterialTheme.colorScheme.primary
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 2.dp)
            .testTag("${tagPrefix}_swatches")
    ) {
        TagPresetColors.forEachIndexed { index, argb ->
            val isSelected = selectedArgb == argb
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable { onSelectArgb(argb) }
                    .testTag("${tagPrefix}_swatch_$index")
                    .then(
                        if (isSelected) {
                            Modifier
                                .border(2.dp, ring, CircleShape)
                                .padding(2.dp)
                                .border(2.dp, Color.White, CircleShape)
                                .padding(2.dp)
                        } else {
                            Modifier.padding(3.dp)
                        }
                    )
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected color",
                        tint = if (argb == 0xFFFFFFFFL || argb == 0xFFF59E0BL) {
                            Color.Black
                        } else {
                            Color.White
                        },
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}
