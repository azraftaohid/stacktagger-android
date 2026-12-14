package me.azraftaohid.stacktagger.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.flow.Flow
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.logic.TagRenumbering
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.domain.model.TagStyle

/** Keeps `IN (...)` deletes under SQLite's bound-parameter limit. */
private const val DELETE_CHUNK_SIZE = 500

@Dao
interface StackDao {
    @Query(
        """
        SELECT s.id, s.name, s.createdAt,
            (SELECT COUNT(*) FROM stack_images i WHERE i.stackId = s.id) AS imageCount,
            (SELECT COUNT(*) FROM tag_items t WHERE t.stackId = s.id) AS tagCount,
            (SELECT GROUP_CONCAT(c.relativePath, '|') FROM (
                SELECT relativePath FROM stack_images
                WHERE stackId = s.id ORDER BY displayOrder LIMIT 4
            ) c) AS coverPaths
        FROM image_stacks s
        ORDER BY s.createdAt DESC
        """
    )
    fun observeStackSummaries(): Flow<List<StackSummaryRow>>

    @Transaction
    @Query("SELECT * FROM image_stacks WHERE id = :stackId LIMIT 1")
    fun observeStack(stackId: String): Flow<StackWithDetails?>

    @Transaction
    @Query("SELECT * FROM image_stacks WHERE id = :stackId LIMIT 1")
    suspend fun getStackWithDetails(stackId: String): StackWithDetails?

    @Insert
    suspend fun insertStack(stack: ImageStackEntity)

    @Update
    suspend fun updateStack(stack: ImageStackEntity)

    @Query("DELETE FROM image_stacks WHERE id = :stackId")
    suspend fun deleteStackById(stackId: String)

    @Insert
    suspend fun insertImages(images: List<StackImageEntity>)

    @Insert
    suspend fun insertTag(tag: TagItemEntity)

    @Insert
    suspend fun insertTags(tags: List<TagItemEntity>)

    /** Moves one tag; writes only its position, never its label, sequence or order. */
    @Query(
        "UPDATE tag_items SET normalizedX = :normalizedX, normalizedY = :normalizedY WHERE id = :tagId"
    )
    suspend fun moveTag(tagId: String, normalizedX: Float, normalizedY: Float)

    /**
     * Sets one tag's label; it becomes a custom label once it differs from the stored one.
     * Writes only `label` and `isCustomLabel`.
     */
    @Query(
        """
        UPDATE tag_items
        SET isCustomLabel = (isCustomLabel OR label != :label), label = :label
        WHERE id = :tagId
        """
    )
    suspend fun updateTagLabel(tagId: String, label: String)

    /** Writes only the style columns of one tag (a partial-entity update). */
    @Update(entity = TagItemEntity::class)
    suspend fun updateTagStyle(row: TagStyleRow)

    /** Saves a tag's label (null keeps the stored one) and style; nothing else changes. */
    @Transaction
    suspend fun editTag(tagId: String, label: String?, style: TagStyle) {
        if (label != null) updateTagLabel(tagId, label)
        updateTagStyle(TagStyleRow(id = tagId, style = style))
    }

    @Update
    suspend fun updateTags(tags: List<TagItemEntity>)

    @Query("DELETE FROM tag_items WHERE id = :tagId")
    suspend fun deleteTagById(tagId: String)

    @Query("DELETE FROM tag_items WHERE id IN (:tagIds)")
    suspend fun deleteTagsByIds(tagIds: List<String>)

    @Query("SELECT * FROM image_stacks WHERE id = :stackId LIMIT 1")
    suspend fun getStack(stackId: String): ImageStackEntity?

    /**
     * Renames a stack ([name] null keeps the stored name) and saves its retroactive preferences.
     * Writes only those columns, so the counter, sequence and style are never touched.
     */
    @Query(
        """
        UPDATE image_stacks
        SET name = COALESCE(:name, name),
            retroactiveStylePreference = :stylePreference,
            retroactiveSequencePreference = :sequencePreference
        WHERE id = :stackId
        """
    )
    suspend fun updateStackSettings(
        stackId: String,
        name: String?,
        stylePreference: RetroactiveStylePreference,
        sequencePreference: RetroactiveStylePreference
    )

    /** Every stack with its photos and tags, oldest first: the full contents of a backup. */
    @Transaction
    @Query("SELECT * FROM image_stacks ORDER BY createdAt ASC")
    suspend fun getAllStacksWithDetails(): List<StackWithDetails>

    @Insert
    suspend fun insertStacks(stacks: List<ImageStackEntity>)

    /** Deletes every stack; their photos and tags go with them (`ON DELETE CASCADE`). */
    @Query("DELETE FROM image_stacks")
    suspend fun deleteAllStacks()

    /**
     * Restores a backup in one transaction. With [replaceExisting], every existing stack is
     * deleted first. Returns the IDs of the deleted stacks (empty when nothing was replaced) so
     * the caller deletes their photo folders only after this transaction commits.
     */
    @Transaction
    suspend fun importStacks(
        stacks: List<ImageStackEntity>,
        images: List<StackImageEntity>,
        tags: List<TagItemEntity>,
        replaceExisting: Boolean
    ): List<String> {
        val oldStackIds = if (replaceExisting) getAllStackIds() else emptyList()
        if (replaceExisting) deleteAllStacks()
        if (stacks.isNotEmpty()) insertStacks(stacks)
        if (images.isNotEmpty()) insertImages(images)
        if (tags.isNotEmpty()) insertTags(tags)
        return oldStackIds
    }

    @Query("SELECT id FROM image_stacks")
    suspend fun getAllStackIds(): List<String>

    @Query("SELECT relativePath FROM stack_images")
    suspend fun getAllImagePaths(): List<String>

    @Query("UPDATE image_stacks SET currentCounterValue = :value WHERE id = :stackId")
    suspend fun writeCounter(stackId: String, value: Int)

    @Query(
        "SELECT * FROM tag_items WHERE stackId = :stackId ORDER BY placementOrder DESC LIMIT 1"
    )
    suspend fun getLastPlacedTagInStack(stackId: String): TagItemEntity?

    @Query("SELECT * FROM tag_items WHERE stackId = :stackId ORDER BY placementOrder ASC")
    suspend fun getTagsForStackOrdered(stackId: String): List<TagItemEntity>

    @Query("DELETE FROM tag_items WHERE stackId = :stackId")
    suspend fun deleteTagsInStack(stackId: String)

    @Query("SELECT COUNT(*) FROM stack_images WHERE id = :imageId AND stackId = :stackId")
    suspend fun countImageInStack(stackId: String, imageId: String): Int

    @Query("SELECT * FROM stack_images WHERE stackId = :stackId")
    suspend fun getImagesInStack(stackId: String): List<StackImageEntity>

    @Query("DELETE FROM tag_items WHERE imageId = :imageId")
    suspend fun deleteTagsOfImage(imageId: String)

    @Query("DELETE FROM stack_images WHERE id = :imageId")
    suspend fun deleteImageById(imageId: String)

    @Transaction
    suspend fun insertStackWithImagesAndTags(
        stack: ImageStackEntity,
        images: List<StackImageEntity>,
        tags: List<TagItemEntity> = emptyList()
    ) {
        insertStack(stack)
        if (images.isNotEmpty()) {
            insertImages(images)
        }
        if (tags.isNotEmpty()) {
            insertTags(tags)
        }
    }

    @Query(
        "SELECT COALESCE(MAX(placementOrder), 0) + 1 FROM tag_items WHERE stackId = :stackId"
    )
    suspend fun nextPlacementOrder(stackId: String): Long

    /**
     * Places one tag labelled from the stored counter and advances the counter by one step,
     * all in one transaction. Returns null, writing nothing, when the stack does not exist or
     * [imageId] is not a photo of that stack.
     */
    @Transaction
    suspend fun placeTag(
        stackId: String,
        imageId: String,
        normalizedX: Float,
        normalizedY: Float,
        now: Long
    ): TagItemEntity? {
        val stack = getStack(stackId)
        if (stack == null || countImageInStack(stackId, imageId) == 0) return null
        val config = stack.incrementConfig
        val sequence = SequenceFormatter.clampCounter(stack.currentCounterValue, config.strategy)
        val tag = TagItemEntity(
            id = UUID.randomUUID().toString(),
            imageId = imageId,
            stackId = stackId,
            label = SequenceFormatter.format(sequence, config),
            sequenceNumber = sequence,
            normalizedX = normalizedX.coerceIn(0f, 1f),
            normalizedY = normalizedY.coerceIn(0f, 1f),
            style = stack.currentDefaultStyle,
            incrementConfigSnapshot = config,
            isCustomLabel = false,
            createdAt = now,
            placementOrder = nextPlacementOrder(stackId)
        )
        insertTag(tag)
        writeCounter(stackId, sequence + max(1, config.stepValue))
        return tag
    }

    /** Moves the stored counter by [deltaSteps] steps, never below the strategy floor. */
    @Transaction
    suspend fun adjustCounterByStep(stackId: String, deltaSteps: Int) {
        val stack = getStack(stackId) ?: return
        val config = stack.incrementConfig
        val target = stack.currentCounterValue + deltaSteps * max(1, config.stepValue)
        writeCounter(stackId, SequenceFormatter.clampCounter(target, config.strategy))
    }

    /** Sets the counter to a user-entered [value], clamped to the strategy floor. */
    @Transaction
    suspend fun setCounter(stackId: String, value: Int) {
        val stack = getStack(stackId) ?: return
        writeCounter(
            stackId,
            SequenceFormatter.clampCounter(value, stack.incrementConfig.strategy)
        )
    }

    /** Removes the most recently placed tag (by placementOrder) and rewinds the counter to it. */
    @Transaction
    suspend fun undoLastTag(stackId: String): TagItemEntity? {
        val lastTag = getLastPlacedTagInStack(stackId)
        val stack = getStack(stackId)
        if (lastTag != null && stack != null) {
            deleteTagById(lastTag.id)
            writeCounter(
                stackId,
                SequenceFormatter.clampCounter(
                    lastTag.sequenceNumber,
                    stack.incrementConfig.strategy
                )
            )
        }
        return lastTag
    }

    /** Deletes every tag of the stack in one statement, optionally resetting the counter. */
    @Transaction
    suspend fun clearAllTags(stackId: String, resetCounterToStart: Boolean) {
        val stack = getStack(stackId) ?: return
        deleteTagsInStack(stackId)
        if (resetCounterToStart) {
            val config = stack.incrementConfig
            writeCounter(
                stackId,
                SequenceFormatter.clampCounter(config.startValue, config.strategy)
            )
        }
    }

    /**
     * Deletes one tag, or with [deleteAllMatching] every tag representing the same item (same
     * sequence number and format variation; a custom-labeled tag matches only itself), in one
     * transaction. With [renumberSubsequent], surviving tags above each vacated number in its
     * format variation, and the counter, shift down. Returns how many tags were deleted, or 0
     * when the stack or tag does not exist.
     */
    @Transaction
    suspend fun deleteTag(
        stackId: String,
        tagId: String,
        renumberSubsequent: Boolean,
        deleteAllMatching: Boolean = false
    ): Int {
        val allTags = getTagsForStackOrdered(stackId)
        val stack = getStack(stackId)
        val target = allTags.find { it.id == tagId }
        if (stack == null || target == null) return 0
        val domainTags = allTags.map { it.toDomain() }
        val removedIds = if (deleteAllMatching) {
            TagRenumbering.matchingTags(domainTags, target.toDomain()).map { it.id }.toSet()
        } else {
            setOf(tagId)
        }
        removedIds.chunked(DELETE_CHUNK_SIZE).forEach { deleteTagsByIds(it) }
        if (renumberSubsequent) {
            val result = TagRenumbering.renumberAfterRemoval(
                orderedTags = domainTags,
                removedTagIds = removedIds,
                currentCounterValue = stack.currentCounterValue,
                stackConfig = stack.incrementConfig
            )
            if (result.updatedTags.isNotEmpty()) {
                updateTags(result.updatedTags.map { it.toEntity() })
            }
            writeCounter(stackId, result.newCounterValue)
        }
        return removedIds.size
    }

    /**
     * Removes one photo and its tags in one transaction. With [renumberSubsequent], only numbers
     * the photo's tags vacate (no surviving non-custom tag in the same format variation keeps
     * them) count: surviving tags above a vacated number, and the counter, shift down. Returns
     * the removed photo's relative path so the caller can delete the file after commit, or null
     * when the photo is not in the stack or is its last photo.
     */
    @Transaction
    suspend fun removeImage(
        stackId: String,
        imageId: String,
        renumberSubsequent: Boolean
    ): String? {
        val images = getImagesInStack(stackId)
        val target = images.find { it.id == imageId }?.takeIf { images.size > 1 }
        val stack = getStack(stackId)
        if (target == null || stack == null) return null
        val allTags = getTagsForStackOrdered(stackId)
        val removedTagIds = allTags.filter { it.imageId == imageId }.map { it.id }.toSet()
        deleteTagsOfImage(imageId)
        deleteImageById(imageId)
        if (renumberSubsequent && removedTagIds.isNotEmpty()) {
            val result = TagRenumbering.renumberAfterRemoval(
                orderedTags = allTags.map { it.toDomain() },
                removedTagIds = removedTagIds,
                currentCounterValue = stack.currentCounterValue,
                stackConfig = stack.incrementConfig
            )
            if (result.updatedTags.isNotEmpty()) {
                updateTags(result.updatedTags.map { it.toEntity() })
            }
            writeCounter(stackId, result.newCounterValue)
        }
        return target.relativePath
    }

    @Transaction
    suspend fun applyStyleChanges(
        stackId: String,
        newStyle: TagStyle,
        applyToAllExisting: Boolean,
        newPreference: RetroactiveStylePreference?
    ) {
        val details = getStackWithDetails(stackId) ?: return
        val updatedStack = details.stack.copy(
            currentDefaultStyle = newStyle,
            retroactiveStylePreference = newPreference ?: details.stack.retroactiveStylePreference
        )
        updateStack(updatedStack)
        if (applyToAllExisting && details.tags.isNotEmpty()) {
            val updatedTags = details.tags.map { it.copy(style = newStyle) }
            updateTags(updatedTags)
        }
    }

    @Transaction
    suspend fun applySequenceChanges(
        stackId: String,
        newConfig: IncrementConfig,
        newCounterValue: Int,
        selectedVariationsToUpdate: Set<SequenceFormatVariation>,
        newPreference: RetroactiveStylePreference?
    ): Int {
        val details = getStackWithDetails(stackId) ?: return 0
        val updatedStack = details.stack.copy(
            incrementConfig = newConfig,
            currentCounterValue = SequenceFormatter.clampCounter(
                newCounterValue,
                newConfig.strategy
            ),
            retroactiveSequencePreference =
                newPreference ?: details.stack.retroactiveSequencePreference
        )
        updateStack(updatedStack)

        val matchingTags = details.tags.filter { tag ->
            !tag.isCustomLabel && SequenceFormatVariation(
                prefix = tag.incrementConfigSnapshot.prefix,
                suffix = tag.incrementConfigSnapshot.suffix,
                strategy = tag.incrementConfigSnapshot.strategy
            ) in selectedVariationsToUpdate
        }

        if (matchingTags.isNotEmpty()) {
            val updatedTags = matchingTags.map { tag ->
                val updatedSnapshot = tag.incrementConfigSnapshot.copy(
                    prefix = newConfig.prefix,
                    suffix = newConfig.suffix,
                    strategy = newConfig.strategy
                )
                val newLabel = SequenceFormatter.format(tag.sequenceNumber, updatedSnapshot)
                tag.copy(
                    label = newLabel,
                    incrementConfigSnapshot = updatedSnapshot
                )
            }
            updateTags(updatedTags)
        }
        return matchingTags.size
    }
}
