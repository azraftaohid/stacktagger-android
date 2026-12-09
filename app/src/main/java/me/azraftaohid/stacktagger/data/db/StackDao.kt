package me.azraftaohid.stacktagger.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.logic.TagRenumbering
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.domain.model.TagStyle

@Dao
interface StackDao {
    @Transaction
    @Query("SELECT * FROM image_stacks ORDER BY createdAt DESC")
    fun observeAllStacks(): Flow<List<StackWithDetails>>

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

    @Update
    suspend fun updateTag(tag: TagItemEntity)

    @Update
    suspend fun updateTags(tags: List<TagItemEntity>)

    @Query("DELETE FROM tag_items WHERE id = :tagId")
    suspend fun deleteTagById(tagId: String)

    @Query("SELECT * FROM tag_items WHERE stackId = :stackId ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLastPlacedTagInStack(stackId: String): TagItemEntity?

    @Query("SELECT * FROM tag_items WHERE stackId = :stackId ORDER BY createdAt ASC")
    suspend fun getTagsForStackOrdered(stackId: String): List<TagItemEntity>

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

    @Transaction
    suspend fun placeTagAndIncrement(tag: TagItemEntity, nextCounterValue: Int) {
        insertTag(tag.copy(placementOrder = nextPlacementOrder(tag.stackId)))
        val details = getStackWithDetails(tag.stackId) ?: return
        updateStack(details.stack.copy(currentCounterValue = nextCounterValue))
    }

    @Transaction
    suspend fun undoLastTagInStack(stackId: String): TagItemEntity? {
        val lastTag = getLastPlacedTagInStack(stackId) ?: return null
        deleteTagById(lastTag.id)
        val details = getStackWithDetails(stackId)
        if (details != null) {
            updateStack(details.stack.copy(currentCounterValue = lastTag.sequenceNumber))
        }
        return lastTag
    }

    @Transaction
    suspend fun deleteTagWithOptionalRenumber(
        stackId: String,
        tagId: String,
        renumberSubsequent: Boolean
    ) {
        val allTags = getTagsForStackOrdered(stackId)
        if (allTags.none { it.id == tagId }) return
        deleteTagById(tagId)
        val details = if (renumberSubsequent) getStackWithDetails(stackId) else null
        if (details != null) {
            val result = TagRenumbering.renumberAfterRemoval(
                orderedTags = allTags.map { it.toDomain() },
                removedTagIds = setOf(tagId),
                currentCounterValue = details.stack.currentCounterValue,
                stackConfig = details.stack.incrementConfig
            )
            if (result.updatedTags.isNotEmpty()) {
                updateTags(result.updatedTags.map { it.toEntity() })
            }
            updateStack(details.stack.copy(currentCounterValue = result.newCounterValue))
        }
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
            currentCounterValue = newCounterValue,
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
