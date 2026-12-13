package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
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
import me.azraftaohid.stacktagger.ui.components.SequencePreviewStrip
import me.azraftaohid.stacktagger.ui.components.StudioModalSheet
import me.azraftaohid.stacktagger.ui.components.StudioPillButton
import me.azraftaohid.stacktagger.ui.components.StudioSegmentedToggle
import me.azraftaohid.stacktagger.ui.theme.MonoTypography
import me.azraftaohid.stacktagger.ui.theme.TagPresetColors

private const val COLOR_TARGET_FILL = 0
private const val COLOR_TARGET_TEXT = 1

@Composable
fun ConfigBottomSheet(
    stack: ImageStack,
    initialTab: Int,
    onDismiss: () -> Unit,
    onSaveIncrementConfig: (IncrementConfig, Int) -> Unit,
    onApplyTagStyle: (TagStyle) -> Unit
) {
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

    StudioModalSheet(onDismissRequest = onDismiss) {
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
                    // Capped so a typed value always fits in an Int instead of reverting.
                    onCurrentValChange = {
                        currentValText = it.filter(Char::isDigit).take(MAX_COUNTER_DIGITS)
                    },
                    stepValText = stepValText,
                    onStepValChange = {
                        stepValText = it.filter(Char::isDigit).take(MAX_COUNTER_DIGITS)
                    },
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
    Column(modifier = Modifier.fillMaxWidth()) {
        // Pinned above the scrolling fields so edits to Format or Step stay visible.
        SequencePreviewStrip(
            title = "Upcoming sequence",
            labels = previewSequence,
            previewTestTag = "sequence_live_preview_text",
            useFlowLayout = true,
            mergedSemantics = true,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)
        )
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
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

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.selectableGroup()
            ) {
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
            // Chips keep 48 dp touch targets, which already space the rows apart.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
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

            StudioPillButton(
                text = "Save Sequence",
                onClick = onSave,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .testTag("save_increment_config_button")
            )
        }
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

    Column(modifier = Modifier.fillMaxWidth()) {
        // Pinned above the scrolling controls so size, opacity and color edits stay visible.
        StylePreviewStage(
            label = previewLabel,
            style = draftStyle,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)
        )
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                optionTestTags = listOf(
                    "color_target_fill",
                    "color_target_text",
                    "color_target_border"
                )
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

            StudioPillButton(
                text = "Apply Style",
                onClick = onApplyStyle,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .testTag("save_apply_style_button")
            )
        }
    }
}

/**
 * The 96 dp live preview of [style]. The badge is measured against a density-aware reference
 * (so it reads at a real tag size on every screen) and scaled down, never up, when a large
 * size, a circle or a pin would not fit above the caption.
 */
@Composable
private fun StylePreviewStage(label: String, style: TagStyle, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val stageShape = MaterialTheme.shapes.medium
    val previewRefPx = with(LocalDensity.current) { PREVIEW_REFERENCE_SIZE.toPx() }
    val metrics = remember(style, previewRefPx) {
        TagMetricsCalculator.compute(
            imageWidthPx = previewRefPx,
            imageHeightPx = previewRefPx,
            style = style
        )
    }
    val measured = rememberMeasuredTag(label, style, metrics)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .height(96.dp)
            .clip(stageShape)
            .background(colors.surfaceContainerLowest)
            .border(1.dp, colors.outlineVariant, stageShape)
            .padding(top = 8.dp, bottom = 6.dp)
    ) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
        ) {
            val fit = minOf(
                1f,
                constraints.maxWidth * PREVIEW_MAX_WIDTH_FRACTION / measured.badgeWidthPx,
                constraints.maxHeight / measured.totalHeightPx
            )
            TagBadgeVisual(
                measured = measured,
                style = style,
                metrics = metrics,
                modifier = Modifier
                    .wrapContentSize(unbounded = true)
                    .graphicsLayer {
                        scaleX = fit
                        scaleY = fit
                    }
            )
        }
        Text(
            text = "Live preview",
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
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

/**
 * A compact rounded tonal chip with mono text; selected chips get a vermilion outline. The 40 dp
 * visual sits inside a 48 dp touch target.
 */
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
            .minimumInteractiveComponentSize()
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
    val density = LocalDensity.current
    val outlineDash = remember(density) {
        with(density) { PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())) }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup(),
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
                    .heightIn(min = if (showLabels) 64.dp else 48.dp)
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
                    .padding(vertical = 6.dp)
            ) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    drawShapeGlyph(shape, ink, outlineDash)
                }
                if (showLabels) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = labelInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Draws a minimal outline glyph of [shape] filling this draw scope; [outlineDash] dashes the
 * text-only outline glyph.
 */
private fun DrawScope.drawShapeGlyph(shape: TagShapeStyle, color: Color, outlineDash: PathEffect) {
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
            style = Stroke(width = stroke.width, pathEffect = outlineDash)
        )
    }
}

/**
 * One horizontal row of [TagPresetColors], tagged `${tagPrefix}_swatches`; each swatch is tagged
 * `${tagPrefix}_swatch_$index`. Each swatch is a 48 dp radio target around a 32 dp color circle,
 * announced by its color name.
 */
@Composable
fun ColorSwatchRow(
    selectedArgb: Long,
    onSelectArgb: (Long) -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup()
            .horizontalScroll(rememberScrollState())
            .testTag("${tagPrefix}_swatches")
    ) {
        TagPresetColors.forEachIndexed { index, argb ->
            val isSelected = selectedArgb == argb
            val name = TagPresetColorNames.getOrElse(index) { "Color ${index + 1}" }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .selectable(
                        selected = isSelected,
                        onClick = { onSelectArgb(argb) },
                        role = Role.RadioButton
                    )
                    .semantics { contentDescription = name }
                    .testTag("${tagPrefix}_swatch_$index")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) Color.White else UnselectedSwatchRim,
                            shape = CircleShape
                        )
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = if (argb == 0xFFFFFFFFL || argb == 0xFFF59E0BL) {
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

/** Digits a counter or step field keeps, so its value always fits in an [Int]. */
private const val MAX_COUNTER_DIGITS = 9

/** Reference image size of the Style tab preview badge. */
private val PREVIEW_REFERENCE_SIZE = 360.dp

/** Share of the preview stage width the badge may span. */
private const val PREVIEW_MAX_WIDTH_FRACTION = 0.9f

/** Faint rim that keeps dark swatches (Studio Carbon) visible on the dark sheet. */
private val UnselectedSwatchRim = Color.White.copy(alpha = 0.25f)

/** TalkBack names of [TagPresetColors], in the same order. */
private val TagPresetColorNames = listOf(
    "Safety Amber",
    "Precision Cyan",
    "Emerald Signal",
    "Industrial Gold",
    "Alert Crimson",
    "Electric Violet",
    "Cobalt Blue",
    "Neon Magenta",
    "Studio Carbon",
    "Pure White"
)
