package me.azraftaohid.stacktagger.domain.model

import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter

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
    /** Absolute path of the app-private copy, resolved by the data layer; never persisted. */
    val localPath: String,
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
    /** Display metadata only; never used for ordering. */
    val createdAt: Long = System.currentTimeMillis(),
    /** Per-stack monotonic placement position; the only ordering key for tags. */
    val placementOrder: Long = 0L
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
        tags.filter { it.imageId == imageId }.sortedBy { it.placementOrder }

    fun distinctSequenceVariations(): List<Pair<SequenceFormatVariation, Int>> =
        tags.filter { !it.isCustomLabel }
            .groupBy { it.formatVariation }
            .map { (variation, items) -> variation to items.size }
}
