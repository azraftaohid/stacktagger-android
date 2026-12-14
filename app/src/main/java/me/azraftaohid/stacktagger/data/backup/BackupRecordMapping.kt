package me.azraftaohid.stacktagger.data.backup

import java.io.File
import java.util.UUID
import me.azraftaohid.stacktagger.data.db.ImageStackEntity
import me.azraftaohid.stacktagger.data.db.StackImageEntity
import me.azraftaohid.stacktagger.data.db.StackWithDetails
import me.azraftaohid.stacktagger.data.db.TagItemEntity

/** The archive entry of a stored photo: `photos/<stackId>/<file name>`. */
internal fun StackImageEntity.archivePath(): String = "photos/$stackId/${File(relativePath).name}"

/** One stored stack as a backup record: photos by display order, tags by placement order. */
internal fun StackWithDetails.toBackupRecord(): BackupStackRecord = BackupStackRecord(
    id = stack.id,
    name = stack.name,
    createdAt = stack.createdAt,
    incrementConfig = stack.incrementConfig,
    currentDefaultStyle = stack.currentDefaultStyle,
    currentCounterValue = stack.currentCounterValue,
    retroactiveStylePreference = stack.retroactiveStylePreference,
    retroactiveSequencePreference = stack.retroactiveSequencePreference,
    images = images.sortedBy { it.displayOrder }.map { image ->
        BackupImageRecord(
            id = image.id,
            archivePath = image.archivePath(),
            displayOrder = image.displayOrder,
            intrinsicWidth = image.intrinsicWidth,
            intrinsicHeight = image.intrinsicHeight,
            title = image.title
        )
    },
    tags = tags.sortedBy { it.placementOrder }.map { tag ->
        BackupTagRecord(
            id = tag.id,
            imageId = tag.imageId,
            label = tag.label,
            sequenceNumber = tag.sequenceNumber,
            normalizedX = tag.normalizedX,
            normalizedY = tag.normalizedY,
            style = tag.style,
            incrementConfigSnapshot = tag.incrementConfigSnapshot,
            isCustomLabel = tag.isCustomLabel,
            createdAt = tag.createdAt,
            placementOrder = tag.placementOrder
        )
    }
)

/** One photo to extract: its archive entry, the new IDs it is stored under, and its record. */
internal class PlannedPhoto(
    val archivePath: String,
    val stackId: String,
    val imageId: String,
    val record: BackupImageRecord
)

/**
 * A manifest with every stack, photo and tag given a fresh ID, so a restore never collides with
 * the stacks already stored, nor with an earlier restore of the same backup. Every other field
 * is kept as it was backed up.
 */
internal class RestorePlan(
    val stacks: List<ImageStackEntity>,
    val photos: List<PlannedPhoto>,
    val tags: List<TagItemEntity>
) {
    /** The photo rows, once [relativePaths] (new image ID to stored path) holds every photo. */
    fun imageEntities(relativePaths: Map<String, String>): List<StackImageEntity> =
        photos.map { photo ->
            StackImageEntity(
                id = photo.imageId,
                stackId = photo.stackId,
                relativePath = relativePaths.getValue(photo.imageId),
                displayOrder = photo.record.displayOrder,
                intrinsicWidth = photo.record.intrinsicWidth,
                intrinsicHeight = photo.record.intrinsicHeight,
                title = photo.record.title
            )
        }
}

internal fun BackupManifest.toRestorePlan(
    newId: () -> String = { UUID.randomUUID().toString() }
): RestorePlan {
    val stackEntities = mutableListOf<ImageStackEntity>()
    val photos = mutableListOf<PlannedPhoto>()
    val tagEntities = mutableListOf<TagItemEntity>()
    stacks.forEach { stack ->
        val stackId = newId()
        stackEntities += stack.toEntity(stackId)
        val imageIdMap = stack.images.associate { it.id to newId() }
        stack.images.forEach { image ->
            photos += PlannedPhoto(image.archivePath, stackId, imageIdMap.getValue(image.id), image)
        }
        stack.tags.forEach { tag ->
            tagEntities += tag.toEntity(newId(), stackId, imageIdMap.getValue(tag.imageId))
        }
    }
    return RestorePlan(stackEntities, photos, tagEntities)
}

private fun BackupStackRecord.toEntity(newStackId: String) = ImageStackEntity(
    id = newStackId,
    name = name,
    createdAt = createdAt,
    incrementConfig = incrementConfig,
    currentDefaultStyle = currentDefaultStyle,
    currentCounterValue = currentCounterValue,
    retroactiveStylePreference = retroactiveStylePreference,
    retroactiveSequencePreference = retroactiveSequencePreference
)

private fun BackupTagRecord.toEntity(newTagId: String, newStackId: String, newImageId: String) =
    TagItemEntity(
        id = newTagId,
        imageId = newImageId,
        stackId = newStackId,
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
