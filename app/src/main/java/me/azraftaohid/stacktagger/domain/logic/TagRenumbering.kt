package me.azraftaohid.stacktagger.domain.logic

import kotlin.math.max
import kotlin.math.min
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.domain.model.TagItem

/**
 * Pure renumbering math for deleting one tag or removing several (e.g. all tags of a photo).
 *
 * The same number may be placed on several photos (multi-angle tagging), so renumbering works on
 * **slots**: a `(formatVariation, sequenceNumber)` pair. Removing tags vacates a slot only when no
 * surviving non-custom tag in that format variation keeps its number. Every surviving tag drops by
 * the sum of the steps of the vacated slots below it in its own format variation, ordered by
 * `sequenceNumber`, never by `placementOrder`. A vacated slot's step is the snapshot step of its
 * earliest removed tag, never the surviving tag's step.
 */
object TagRenumbering {
    data class Result(
        /** Remaining tags whose sequence number changed, in the order they were given. */
        val updatedTags: List<TagItem>,
        val newCounterValue: Int
    )

    private data class Slot(val variation: SequenceFormatVariation, val sequenceNumber: Int)

    /**
     * Tags that represent the same item as [target]: non-custom tags with the same sequence number
     * and format variation. A custom-labeled [target] matches only itself.
     */
    fun matchingTags(allTags: List<TagItem>, target: TagItem): List<TagItem> =
        if (target.isCustomLabel) {
            allTags.filter { it.id == target.id }
        } else {
            allTags.filter {
                !it.isCustomLabel &&
                    it.sequenceNumber == target.sequenceNumber &&
                    it.formatVariation == target.formatVariation
            }
        }

    /**
     * True when removing [removedTagIds] vacates a slot that a surviving tag in the same format
     * variation sits above, i.e. when renumbering would change at least one surviving tag.
     */
    fun hasRenumberableTagsAfterRemoval(
        allTags: List<TagItem>,
        removedTagIds: Set<String>
    ): Boolean {
        val vacated = vacatedSlots(allTags, removedTagIds).keys
        return allTags.any { tag ->
            tag.id !in removedTagIds &&
                vacated.any {
                    it.variation == tag.formatVariation && it.sequenceNumber < tag.sequenceNumber
                }
        }
    }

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
        val vacated = vacatedSlots(orderedTags, removedTagIds)
        val stackVariation = SequenceFormatVariation(
            prefix = stackConfig.prefix,
            suffix = stackConfig.suffix,
            strategy = stackConfig.strategy
        )
        val updated = orderedTags
            .filter { it.id !in removedTagIds }
            .mapNotNull { tag ->
                val shift = shiftBelow(vacated, tag.formatVariation, tag.sequenceNumber)
                shifted(tag, shift, stackConfig, stackVariation)
            }
        val counterShift = shiftBelow(vacated, stackVariation, currentCounterValue)
        val counterFloor = max(
            stackConfig.startValue,
            SequenceFormatter.counterFloor(stackConfig.strategy)
        )
        val newCounter = if (counterShift == 0) {
            currentCounterValue
        } else {
            min(currentCounterValue, max(counterFloor, currentCounterValue - counterShift))
        }
        return Result(updatedTags = updated, newCounterValue = newCounter)
    }

    /** Vacated slots mapped to their step, taken from each slot's earliest removed tag. */
    private fun vacatedSlots(tags: List<TagItem>, removedTagIds: Set<String>): Map<Slot, Int> {
        val (removed, surviving) = tags.partition { it.id in removedTagIds }
        val occupied = surviving
            .filter { !it.isCustomLabel }
            .mapTo(HashSet()) { Slot(it.formatVariation, it.sequenceNumber) }
        val vacated = LinkedHashMap<Slot, Int>()
        for (tag in removed) {
            val slot = Slot(tag.formatVariation, tag.sequenceNumber)
            if (slot !in occupied && slot !in vacated) vacated[slot] = stepOf(tag)
        }
        return vacated
    }

    /** Sum of the steps of vacated slots in [variation] strictly below [sequenceNumber]. */
    private fun shiftBelow(
        vacated: Map<Slot, Int>,
        variation: SequenceFormatVariation,
        sequenceNumber: Int
    ): Int = vacated.entries.sumOf { (slot, step) ->
        if (slot.variation == variation && slot.sequenceNumber < sequenceNumber) step else 0
    }

    /** [tag] moved down by [shift] (not below its floor), or null when its number is unchanged. */
    private fun shifted(
        tag: TagItem,
        shift: Int,
        stackConfig: IncrementConfig,
        stackVariation: SequenceFormatVariation
    ): TagItem? {
        val snapshot = tag.incrementConfigSnapshot
        val startFloor = if (tag.formatVariation == stackVariation) {
            stackConfig.startValue
        } else {
            snapshot.startValue
        }
        val floor = max(startFloor, SequenceFormatter.counterFloor(snapshot.strategy))
        val newSequence = min(tag.sequenceNumber, max(floor, tag.sequenceNumber - shift))
        return when {
            shift == 0 || newSequence == tag.sequenceNumber -> null

            tag.isCustomLabel -> tag.copy(sequenceNumber = newSequence)

            else -> tag.copy(
                sequenceNumber = newSequence,
                label = SequenceFormatter.format(newSequence, snapshot)
            )
        }
    }

    private fun stepOf(tag: TagItem): Int = max(1, tag.incrementConfigSnapshot.stepValue)
}
