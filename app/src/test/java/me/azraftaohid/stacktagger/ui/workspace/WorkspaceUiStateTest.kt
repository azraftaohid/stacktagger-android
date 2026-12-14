package me.azraftaohid.stacktagger.ui.workspace

import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagStyle
import org.junit.Assert.assertEquals
import org.junit.Test

/** The per-photo tag views `buildUiState` derives once per stack emission. */
class WorkspaceUiStateTest {
    @Test
    fun `tags are grouped per photo in placement order whatever order the stack lists them`() {
        val tags = listOf(tag("b1", IMAGE_B, 3), tag("a2", IMAGE_A, 2), tag("a1", IMAGE_A, 1))
        val images = listOf(IMAGE_A, IMAGE_B).mapIndexed { index, id ->
            StackImage(id, STACK_ID, "/files/$id.jpg", index, 100, 100)
        }
        val stack = ImageStack(
            id = STACK_ID,
            name = "Shelf",
            createdAt = 0L,
            images = images,
            tags = tags,
            incrementConfig = IncrementConfig(),
            currentDefaultStyle = TagStyle(),
            currentCounterValue = 4
        )

        val state = buildUiState(StackSnapshot(stack), IMAGE_A, TransientState(), false)

        val idsByImage = state.tagsByImageId.mapValues { (_, list) -> list.map { it.id } }
        assertEquals(mapOf(IMAGE_B to listOf("b1"), IMAGE_A to listOf("a1", "a2")), idsByImage)
        assertEquals(state.tagsByImageId[IMAGE_A], state.activeImageTags)
        assertEquals(mapOf(IMAGE_A to 2, IMAGE_B to 1), state.tagCountsByImageId)
    }

    private companion object {
        const val STACK_ID = "s1"
        const val IMAGE_A = "imgA"
        const val IMAGE_B = "imgB"

        fun tag(id: String, imageId: String, order: Long) = TagItem(
            id = id,
            imageId = imageId,
            stackId = STACK_ID,
            label = "bag-$id",
            sequenceNumber = order.toInt(),
            normalizedX = 0.5f,
            normalizedY = 0.5f,
            style = TagStyle(),
            incrementConfigSnapshot = IncrementConfig(),
            placementOrder = order
        )
    }
}
