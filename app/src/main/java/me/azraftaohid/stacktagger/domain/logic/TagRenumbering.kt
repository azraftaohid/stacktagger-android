package me.azraftaohid.stacktagger.domain.logic

import kotlin.math.max
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.TagItem

/**
 * Pure renumbering math for deleting one tag or removing several (e.g. all tags of a photo).
 *
 * Removing tags with renumbering gives the same result as deleting each removed tag one by one,
 * newest first: every remaining tag drops by the sum of the steps of the removed tags placed
 * before it, and the counter drops by the sum of all removed tags' steps. A removed tag's step is
 * its own snapshot step (the **deleted** tag's step), never the remaining tag's step.
 */
object TagRenumbering {
    data class Result(
        /** Remaining tags whose sequence number changed, in placement order. */
        val updatedTags: List<TagItem>,
        val newCounterValue: Int
    )

    /**
     * @param orderedTags every tag of the stack in placement order, including the removed ones.
     * @param removedTagIds ids of the tags being removed.
     * @param currentCounterValue the stack's counter before removal.
     * @param stackConfig the stack's current increment config (start value and strategy floor).
     */
    fun renumberAfterRemoval(
        orderedTags: List<TagItem>,
        removedTagIds: Set<String>,
        currentCounterValue: Int,
        stackConfig: IncrementConfig
    ): Result {
        val floor = max(
            stackConfig.startValue,
            SequenceFormatter.counterFloor(stackConfig.strategy)
        )
        var removedStepSum = 0
        val updated = mutableListOf<TagItem>()
        for (tag in orderedTags) {
            if (tag.id in removedTagIds) {
                removedStepSum += stepOf(tag)
            } else {
                shifted(tag, removedStepSum, floor)?.let { updated += it }
            }
        }
        val newCounter = max(floor, currentCounterValue - removedStepSum)
        return Result(updatedTags = updated, newCounterValue = newCounter)
    }

    /** [tag] moved down by [shift] (not below [floor]), or null when its number is unchanged. */
    private fun shifted(tag: TagItem, shift: Int, floor: Int): TagItem? {
        val newSequence = max(floor, tag.sequenceNumber - shift)
        if (shift == 0 || newSequence == tag.sequenceNumber) return null
        val newLabel = if (tag.isCustomLabel) {
            tag.label
        } else {
            SequenceFormatter.format(newSequence, tag.incrementConfigSnapshot)
        }
        return tag.copy(sequenceNumber = newSequence, label = newLabel)
    }

    private fun stepOf(tag: TagItem): Int = max(1, tag.incrementConfigSnapshot.stepValue)
}
