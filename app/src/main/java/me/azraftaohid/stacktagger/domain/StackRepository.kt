package me.azraftaohid.stacktagger.domain

import kotlinx.coroutines.flow.Flow
import me.azraftaohid.stacktagger.domain.model.CreatedStack
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.ImportResult
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.StackSummary
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagStyle

/**
 * Stacks, photos and tags. The database is the authority on every stack's counter: counter
 * changes are expressed as operations, never as absolute values computed from UI state
 * (except [applySequenceChanges] and [setCounter], whose value the user typed).
 */
interface StackRepository {
    fun observeStackSummaries(): Flow<List<StackSummary>>

    fun observeStack(stackId: String): Flow<ImageStack?>

    /** Imports [sourceUris] (content URI strings) and creates the stack only if any succeed. */
    suspend fun createStack(
        name: String,
        incrementConfig: IncrementConfig,
        defaultStyle: TagStyle,
        sourceUris: List<String>,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): CreatedStack

    suspend fun appendImages(
        stackId: String,
        sourceUris: List<String>,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): ImportResult

    /** Debug builds only; returns null when demo content is unavailable. */
    suspend fun loadDemoStack(name: String?): String?

    /** Debug builds only; returns null when demo content is unavailable. */
    suspend fun appendSamplePhoto(stackId: String): StackImage?

    suspend fun deleteStack(stackId: String)

    /** Removes a photo with its tags; fails (returns false) for the stack's last photo. */
    suspend fun removeImage(stackId: String, imageId: String, renumberSubsequent: Boolean): Boolean

    /** Places a tag labelled from the stored counter and advances the counter by one step. */
    suspend fun placeTag(
        stackId: String,
        imageId: String,
        normalizedX: Float,
        normalizedY: Float
    ): TagItem?

    /** Removes the most recently placed tag in the stack and rewinds the counter to it. */
    suspend fun undoLastTag(stackId: String): TagItem?

    suspend fun adjustCounterByStep(stackId: String, deltaSteps: Int)

    suspend fun setCounter(stackId: String, value: Int)

    suspend fun clearAllTags(stackId: String, resetCounterToStart: Boolean)

    /**
     * Deletes one tag, or with [deleteAllMatching] every tag with the same sequence number and
     * format variation (a custom-labeled tag matches only itself). With [renumberSubsequent],
     * tags above each vacated number and the counter shift down. Returns the deleted count.
     */
    suspend fun deleteTag(
        stackId: String,
        tagId: String,
        renumberSubsequent: Boolean,
        deleteAllMatching: Boolean = false
    ): Int

    /** Moves one tag; writes only its position (each coordinate clamped to 0..1). */
    suspend fun moveTag(tagId: String, normalizedX: Float, normalizedY: Float)

    /**
     * Saves one tag's label and style. A blank [label] keeps the stored label; a changed label
     * marks the tag custom. Never changes its sequence number, order or the counter.
     */
    suspend fun editTag(tagId: String, label: String, style: TagStyle)

    suspend fun applyStyleChanges(
        stackId: String,
        newStyle: TagStyle,
        applyToAllExisting: Boolean,
        newPreference: RetroactiveStylePreference?
    )

    /** Returns how many existing tags were re-labelled. */
    suspend fun applySequenceChanges(
        stackId: String,
        newConfig: IncrementConfig,
        newCounterValue: Int,
        selectedVariationsToUpdate: Set<SequenceFormatVariation>,
        newPreference: RetroactiveStylePreference?
    ): Int

    /**
     * Deletes photo files no stack or photo row refers to (left behind when the process died
     * mid-import). Runs once per process; later calls do nothing. Files written since the
     * process started are kept.
     */
    suspend fun pruneOrphanedFiles()

    /** Renames the stack (a blank name keeps it) and saves its preferences; never the counter. */
    suspend fun updateStackSettings(
        stackId: String,
        newName: String,
        retroactiveStylePreference: RetroactiveStylePreference,
        retroactiveSequencePreference: RetroactiveStylePreference
    )
}
