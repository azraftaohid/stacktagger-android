package me.azraftaohid.stacktagger.data.db

import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.StackSummary
import me.azraftaohid.stacktagger.domain.model.TagItem

/** Turns a stored relative path into an absolute local path. */
typealias PathResolver = (relativePath: String) -> String

fun StackWithDetails.toDomain(resolvePath: PathResolver): ImageStack = ImageStack(
    id = stack.id,
    name = stack.name,
    createdAt = stack.createdAt,
    images = images.sortedBy { it.displayOrder }.map { it.toDomain(resolvePath) },
    tags = tags.sortedBy { it.placementOrder }.map { it.toDomain() },
    incrementConfig = stack.incrementConfig,
    currentDefaultStyle = stack.currentDefaultStyle,
    currentCounterValue = stack.currentCounterValue,
    retroactiveStylePreference = stack.retroactiveStylePreference,
    retroactiveSequencePreference = stack.retroactiveSequencePreference
)

fun StackImageEntity.toDomain(resolvePath: PathResolver): StackImage = StackImage(
    id = id,
    stackId = stackId,
    localPath = resolvePath(relativePath),
    displayOrder = displayOrder,
    intrinsicWidth = intrinsicWidth,
    intrinsicHeight = intrinsicHeight,
    title = title
)

fun TagItemEntity.toDomain(): TagItem = TagItem(
    id = id,
    imageId = imageId,
    stackId = stackId,
    label = label,
    sequenceNumber = sequenceNumber,
    normalizedX = normalizedX,
    normalizedY = normalizedY,
    style = style,
    incrementConfigSnapshot = incrementConfigSnapshot,
    isCustomLabel = isCustomLabel,
    createdAt = createdAt,
    placementOrder = placementOrder
)

fun TagItem.toEntity(): TagItemEntity = TagItemEntity(
    id = id,
    imageId = imageId,
    stackId = stackId,
    label = label,
    sequenceNumber = sequenceNumber,
    normalizedX = normalizedX,
    normalizedY = normalizedY,
    style = style,
    incrementConfigSnapshot = incrementConfigSnapshot,
    isCustomLabel = isCustomLabel,
    createdAt = createdAt,
    placementOrder = placementOrder
)

fun StackSummaryRow.toDomain(resolvePath: PathResolver): StackSummary = StackSummary(
    id = id,
    name = name,
    createdAt = createdAt,
    imageCount = imageCount,
    tagCount = tagCount,
    coverImagePaths = coverPaths
        ?.split(StackSummaryRow.COVER_SEPARATOR)
        ?.filter { it.isNotEmpty() }
        ?.take(StackSummary.MAX_COVER_IMAGES)
        ?.map(resolvePath)
        .orEmpty()
)
