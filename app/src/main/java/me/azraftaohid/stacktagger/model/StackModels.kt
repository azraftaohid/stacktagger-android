package me.azraftaohid.stacktagger.model

import java.util.Locale
import kotlin.math.max
import kotlin.math.min

enum class IncrementStrategy(val displayName: String, val examplePreview: String) {
    NUMERIC_PADDED_2("01, 02", "01, 02, 03"),
    NUMERIC_PADDED_3("001, 002", "001, 002, 003"),
    NUMERIC_PLAIN("1, 2", "1, 2, 3"),
    ALPHABETIC_UPPER("A, B, C", "A, B, C"),
    ALPHABETIC_LOWER("a, b, c", "a, b, c")
}

enum class TagShapeStyle(val displayName: String) {
    PILL_BADGE("Pill"),
    CIRCLE("Circle"),
    RECTANGLE("Rectangle"),
    PIN_MARKER("Pin"),
    TEXT_ONLY_OUTLINE("Outline")
}

enum class RetroactiveStylePreference(val displayName: String) {
    ASK_ALWAYS("Always ask"),
    APPLY_TO_NEW_ONLY("Future tags only"),
    APPLY_TO_ALL_EXISTING("All tags in stack")
}

data class IncrementConfig(
    val prefix: String = "bag-",
    val suffix: String = "",
    val startValue: Int = 1,
    val stepValue: Int = 1,
    val strategy: IncrementStrategy = IncrementStrategy.NUMERIC_PADDED_2
)

data class SequenceFormatVariation(
    val prefix: String,
    val suffix: String,
    val strategy: IncrementStrategy
) {
    fun samplePreview(): String {
        val tempConfig = IncrementConfig(
            prefix = prefix,
            suffix = suffix,
            startValue = 1,
            stepValue = 1,
            strategy = strategy
        )
        return SequenceFormatter.previewSequence(tempConfig, startAt = 1, count = 2)
            .joinToString(", ")
    }
}

data class TagStyle(
    val sizeScale: Float = 1.0f, // 0.6f (Small) to 1.8f (Extra Large)
    val backgroundColorArgb: Long = 0xFFFF6B2CL,
    val backgroundAlpha: Float = 0.92f,
    val textColorArgb: Long = 0xFFFFFFFFL,
    val borderColorArgb: Long = 0xFFFFFFFFL,
    val shapeStyle: TagShapeStyle = TagShapeStyle.PILL_BADGE
)

data class StackImage(
    val id: String,
    val stackId: String,
    val imageUri: String,
    val displayOrder: Int,
    val intrinsicWidth: Int,
    val intrinsicHeight: Int,
    val title: String = "Image ${displayOrder + 1}"
)

data class TagItem(
    val id: String,
    val imageId: String,
    val stackId: String,
    val label: String,
    val sequenceNumber: Int,
    val normalizedX: Float,
    val normalizedY: Float,
    val style: TagStyle,
    val incrementConfigSnapshot: IncrementConfig,
    val isCustomLabel: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    val formatVariation: SequenceFormatVariation
        get() = SequenceFormatVariation(
            prefix = incrementConfigSnapshot.prefix,
            suffix = incrementConfigSnapshot.suffix,
            strategy = incrementConfigSnapshot.strategy
        )
}

data class ImageStack(
    val id: String,
    val name: String,
    val createdAt: Long,
    val images: List<StackImage>,
    val tags: List<TagItem>,
    val incrementConfig: IncrementConfig,
    val currentDefaultStyle: TagStyle,
    val currentCounterValue: Int,
    val retroactiveStylePreference: RetroactiveStylePreference =
        RetroactiveStylePreference.ASK_ALWAYS,
    val retroactiveSequencePreference: RetroactiveStylePreference =
        RetroactiveStylePreference.ASK_ALWAYS
) {
    val nextFormattedLabel: String
        get() = SequenceFormatter.format(currentCounterValue, incrementConfig)

    fun tagsForImage(imageId: String): List<TagItem> =
        tags.filter { it.imageId == imageId }.sortedBy { it.createdAt }

    fun distinctSequenceVariations(): List<Pair<SequenceFormatVariation, Int>> =
        tags.filter { !it.isCustomLabel }
            .groupBy { it.formatVariation }
            .map { (variation, items) -> variation to items.size }
}

object SequenceFormatter {
    fun format(value: Int, config: IncrementConfig): String {
        val core = formatCoreValue(value, config.strategy)
        return "${config.prefix}${core}${config.suffix}"
    }

    fun formatCoreValue(value: Int, strategy: IncrementStrategy): String {
        val safeVal = max(0, value)
        return when (strategy) {
            IncrementStrategy.NUMERIC_PADDED_2 -> String.format(Locale.ROOT, "%02d", safeVal)
            IncrementStrategy.NUMERIC_PADDED_3 -> String.format(Locale.ROOT, "%03d", safeVal)
            IncrementStrategy.NUMERIC_PLAIN -> safeVal.toString()
            IncrementStrategy.ALPHABETIC_UPPER -> toAlphabetic(max(1, safeVal), uppercase = true)
            IncrementStrategy.ALPHABETIC_LOWER -> toAlphabetic(max(1, safeVal), uppercase = false)
        }
    }

    fun previewSequence(config: IncrementConfig, startAt: Int, count: Int = 3): List<String> {
        val step = max(1, config.stepValue)
        return (0 until count).map { index ->
            format(startAt + index * step, config)
        }
    }

    private fun toAlphabetic(number: Int, uppercase: Boolean): String {
        var n = max(1, number)
        val sb = StringBuilder()
        val baseChar = if (uppercase) 'A' else 'a'
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.insert(0, (baseChar.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.toString()
    }
}

/**
 * Shared WYSIWYG metrics calculator used by both Compose canvas and Android Bitmap Canvas exporter.
 * Dimensions scale proportionally to min(imageWidthPx, imageHeightPx) * style.sizeScale.
 */
data class TagRenderMetrics(
    val fontSizePx: Float,
    val horizontalPaddingPx: Float,
    val verticalPaddingPx: Float,
    val borderWidthPx: Float,
    val cornerRadiusPx: Float,
    val pinPointerHeightPx: Float,
    val pinPointerHalfWidthPx: Float
)

object TagMetricsCalculator {
    fun compute(imageWidthPx: Float, imageHeightPx: Float, style: TagStyle): TagRenderMetrics {
        val minDim = max(160f, min(imageWidthPx, imageHeightPx))
        val clampedScale = style.sizeScale.coerceIn(0.6f, 2.0f)
        val fontSizePx = (minDim * 0.034f * clampedScale).coerceAtLeast(11f)
        val horizontalPaddingPx = fontSizePx * 0.68f
        val verticalPaddingPx = fontSizePx * 0.38f
        val borderWidthPx = (fontSizePx * 0.13f).coerceAtLeast(1.5f)
        val cornerRadiusPx = when (style.shapeStyle) {
            TagShapeStyle.PILL_BADGE -> fontSizePx * 1.5f
            TagShapeStyle.CIRCLE -> fontSizePx * 2.0f
            TagShapeStyle.RECTANGLE -> fontSizePx * 0.28f
            TagShapeStyle.PIN_MARKER -> fontSizePx * 0.45f
            TagShapeStyle.TEXT_ONLY_OUTLINE -> fontSizePx * 0.25f
        }
        val pinPointerHeightPx = if (style.shapeStyle == TagShapeStyle.PIN_MARKER) {
            fontSizePx * 0.62f
        } else {
            0f
        }
        val pinPointerHalfWidthPx = fontSizePx * 0.42f
        return TagRenderMetrics(
            fontSizePx = fontSizePx,
            horizontalPaddingPx = horizontalPaddingPx,
            verticalPaddingPx = verticalPaddingPx,
            borderWidthPx = borderWidthPx,
            cornerRadiusPx = cornerRadiusPx,
            pinPointerHeightPx = pinPointerHeightPx,
            pinPointerHalfWidthPx = pinPointerHalfWidthPx
        )
    }
}
