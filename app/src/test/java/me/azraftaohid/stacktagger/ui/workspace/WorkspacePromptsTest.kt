package me.azraftaohid.stacktagger.ui.workspace

import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The delete-tag and remove-photo prompt matrix that `buildUiState` derives from one stack
 * emission; the ViewModel wiring is covered in [WorkspaceViewModelTest].
 */
class WorkspacePromptsTest {
    private fun promptFor(tags: List<TagItem>, tagId: String) =
        tagDeletePromptOf(tags, tags.single { it.id == tagId })

    @Test
    fun `the highest duplicated number offers no renumbering`() {
        val tags = photoTags(IMAGE_A, 1..6) + photoTags(IMAGE_B, 5..6, firstOrder = 7)
        val prompt = promptFor(tags, "$IMAGE_A-6")
        assertEquals(TagDeletePrompt(2, 2, false), prompt)
        assertTrue(prompt.hasDuplicates)
    }

    @Test
    fun `duplicates on the same photo count one photo`() {
        val tags = listOf(
            numbered("x1", IMAGE_A, 1, order = 1),
            numbered("x2", IMAGE_A, 2, order = 2),
            numbered("y2", IMAGE_A, 2, order = 3),
            numbered("x3", IMAGE_B, 3, order = 4)
        )
        assertEquals(TagDeletePrompt(2, 1, true), promptFor(tags, "y2"))
    }

    @Test
    fun `a lower number placed last offers renumbering by sequence number`() {
        val tags = listOf(
            numbered("n4", IMAGE_A, 4, order = 1),
            numbered("n5", IMAGE_A, 5, order = 2),
            numbered("n6", IMAGE_A, 6, order = 3),
            numbered("n2", IMAGE_B, 2, order = 4)
        )
        assertEquals(TagDeletePrompt(1, 1, true), promptFor(tags, "n2"))
        assertEquals(TagDeletePrompt(1, 1, false), promptFor(tags, "n6"))
    }

    @Test
    fun `other formats and custom labels are neither duplicates nor higher tags`() {
        val bag = IncrementConfig(prefix = "bag-")
        val box = IncrementConfig(prefix = "box-")
        val tags = listOf(
            numbered("bag1", IMAGE_A, 1, order = 1, config = bag),
            numbered("bag2", IMAGE_A, 2, order = 2, config = bag),
            numbered("box2", IMAGE_B, 2, order = 3, config = box),
            numbered("box3", IMAGE_B, 3, order = 4, config = box),
            numbered("fragile", IMAGE_B, 2, order = 5, config = bag)
                .copy(label = "FRAGILE", isCustomLabel = true)
        )
        assertEquals(TagDeletePrompt(1, 1, false), promptFor(tags, "bag2"))
        assertEquals(TagDeletePrompt(1, 1, false), promptFor(tags, "fragile"))
        assertEquals(TagDeletePrompt(1, 1, true), promptFor(tags, "box2"))
    }

    @Test
    fun `removing a photo whose numbers all exist on another photo offers no renumbering`() {
        val tags = photoTags(IMAGE_A, 4..6) + photoTags(IMAGE_B, 4..9, firstOrder = 4)
        val prompt = removeImagePromptOf(stack(tags), IMAGE_A)!!
        assertEquals(3, prompt.tagCount)
        assertFalse(prompt.offersRenumber)
        assertFalse(removeImagePromptOf(stack(tags), IMAGE_B)!!.offersRenumber)
    }

    @Test
    fun `removing a photo with only duplicated numbers above a freed one offers renumbering`() {
        val tags = photoTags(IMAGE_A, 1..3) + photoTags(IMAGE_B, 3..5, firstOrder = 4)
        assertTrue(removeImagePromptOf(stack(tags), IMAGE_A)!!.offersRenumber)
    }

    private companion object {
        const val STACK_ID = "s1"
        const val IMAGE_A = "imgA"
        const val IMAGE_B = "imgB"

        fun numbered(
            id: String,
            imageId: String,
            seq: Int,
            order: Long,
            config: IncrementConfig = IncrementConfig()
        ) = TagItem(
            id = id,
            imageId = imageId,
            stackId = STACK_ID,
            label = SequenceFormatter.format(seq, config),
            sequenceNumber = seq,
            normalizedX = 0.5f,
            normalizedY = 0.5f,
            style = TagStyle(),
            incrementConfigSnapshot = config,
            placementOrder = order
        )

        fun photoTags(imageId: String, numbers: IntRange, firstOrder: Long = 1L) =
            numbers.mapIndexed { i, n -> numbered("$imageId-$n", imageId, n, firstOrder + i) }

        fun stack(tags: List<TagItem>) = ImageStack(
            id = STACK_ID,
            name = "Shelf",
            createdAt = 0L,
            images = listOf(IMAGE_A, IMAGE_B).mapIndexed { index, id ->
                StackImage(id, STACK_ID, "/files/$id.jpg", index, 100, 100)
            },
            tags = tags,
            incrementConfig = IncrementConfig(),
            currentDefaultStyle = TagStyle(),
            currentCounterValue = tags.maxOf { it.sequenceNumber } + 1
        )
    }
}
