package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TagInspectorDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** Each `onDeleteTag(deleteAllMatching, renumberSubsequent)` call, in order. */
    private val deletes = mutableListOf<Pair<Boolean, Boolean>>()

    private fun show(prompt: TagDeletePrompt) {
        composeRule.setContent {
            TagInspectorDialog(
                tag = TAG,
                deletePrompt = prompt,
                onDismiss = {},
                onSaveEdits = { _, _ -> },
                onDeleteTag = { all, renumber -> deletes += all to renumber }
            )
        }
    }

    private fun openConfirmation() {
        composeRule.onNodeWithTag("btn_delete_tag").performClick()
        composeRule.onNodeWithText("Delete “bag-06”?").assertIsDisplayed()
    }

    /** Asserts exactly [tags] of the known delete buttons are shown. */
    private fun assertOnlyButtons(vararg tags: String) {
        ALL_DELETE_BUTTONS.forEach { tag ->
            composeRule.onAllNodesWithTag(tag).assertCountEquals(if (tag in tags) 1 else 0)
        }
        composeRule.onNodeWithText("Cancel").assertIsDisplayed()
    }

    @Test
    fun `a unique tag with no higher tags is deleted without confirmation`() {
        show(TagDeletePrompt(1, 1, offersRenumberWhenAllDeleted = false))

        composeRule.onNodeWithTag("btn_delete_tag").performClick()

        assertEquals(listOf(false to false), deletes)
        composeRule.onAllNodesWithText("Delete “bag-06”?").assertCountEquals(0)
        assertOnlyButtons()
    }

    @Test
    fun `a unique tag with higher tags asks to renumber or keep labels`() {
        show(TagDeletePrompt(1, 1, offersRenumberWhenAllDeleted = true))
        openConfirmation()
        assertOnlyButtons("btn_delete_and_renumber", "btn_delete_keep_labels")
        composeRule.onNodeWithTag("btn_delete_and_renumber")
            .assertTextEquals("Re-number Subsequent")
        composeRule.onNodeWithTag("btn_delete_keep_labels").assertTextEquals("Keep Labels")

        composeRule.onNodeWithTag("btn_delete_and_renumber").performClick()
        composeRule.onNodeWithTag("btn_delete_keep_labels").performClick()

        assertEquals(listOf(false to true, false to false), deletes)
    }

    @Test
    fun `a duplicated highest tag offers delete all or only this one`() {
        show(TagDeletePrompt(2, 2, offersRenumberWhenAllDeleted = false))
        openConfirmation()
        composeRule.onNodeWithText("“bag-06” appears 2 times across 2 photos.")
            .assertIsDisplayed()
        assertOnlyButtons("btn_delete_all_keep_labels", "btn_delete_single_tag")
        composeRule.onNodeWithTag("btn_delete_all_keep_labels")
            .assertTextEquals("Delete All 2 Tags")
        composeRule.onNodeWithTag("btn_delete_single_tag").assertTextEquals("Delete Only This Tag")

        composeRule.onNodeWithTag("btn_delete_all_keep_labels").performClick()
        composeRule.onNodeWithTag("btn_delete_single_tag").performClick()

        assertEquals(listOf(true to false, false to false), deletes)
    }

    @Test
    fun `a duplicated tag with higher tags offers renumbering only for delete all`() {
        show(TagDeletePrompt(3, 1, offersRenumberWhenAllDeleted = true))
        openConfirmation()
        composeRule.onNodeWithText(
            "“bag-06” appears 3 times on this photo. " +
                "Deleting only this tag leaves the numbering unchanged."
        ).assertIsDisplayed()
        assertOnlyButtons(
            "btn_delete_all_and_renumber",
            "btn_delete_all_keep_labels",
            "btn_delete_single_tag"
        )
        composeRule.onNodeWithTag("btn_delete_all_and_renumber")
            .assertTextEquals("Delete All 3 & Re-number")
        composeRule.onNodeWithTag("btn_delete_all_keep_labels")
            .assertTextEquals("Delete All 3 & Keep Labels")

        composeRule.onNodeWithTag("btn_delete_all_and_renumber").performClick()
        composeRule.onNodeWithTag("btn_delete_all_keep_labels").performClick()
        composeRule.onNodeWithTag("btn_delete_single_tag").performClick()

        assertEquals(listOf(true to true, true to false, false to false), deletes)
    }

    @Test
    fun `a long circle label with duplicates keeps the delete button on screen`() {
        var screenWidth = 0.dp
        composeRule.setContent {
            screenWidth = LocalConfiguration.current.screenWidthDp.dp
            TagInspectorDialog(
                tag = TAG.copy(
                    label = "Overhead-bin-left-aisle-row-42-carry-on-suitcase",
                    style = TagStyle(shapeStyle = TagShapeStyle.CIRCLE)
                ),
                deletePrompt = TagDeletePrompt(5, 4, offersRenumberWhenAllDeleted = true),
                onDismiss = {},
                onSaveEdits = { _, _ -> },
                onDeleteTag = { _, _ -> }
            )
        }

        val button = composeRule.onNodeWithTag("btn_delete_tag").assertIsDisplayed()
        assertTrue(button.getBoundsInRoot().right <= screenWidth)
        button.assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `cancel returns to the editor without deleting`() {
        show(TagDeletePrompt(2, 2, offersRenumberWhenAllDeleted = true))
        openConfirmation()

        composeRule.onNodeWithText("Cancel").performClick()

        composeRule.onNodeWithTag("btn_save_tag_edits").assertIsDisplayed()
        assertEquals(emptyList<Pair<Boolean, Boolean>>(), deletes)
    }

    private companion object {
        val TAG = TagItem(
            id = "t6",
            imageId = "a",
            stackId = "s",
            label = "bag-06",
            sequenceNumber = 6,
            normalizedX = 0.5f,
            normalizedY = 0.5f,
            style = TagStyle(),
            incrementConfigSnapshot = IncrementConfig()
        )

        val ALL_DELETE_BUTTONS = listOf(
            "btn_delete_and_renumber",
            "btn_delete_keep_labels",
            "btn_delete_all_and_renumber",
            "btn_delete_all_keep_labels",
            "btn_delete_single_tag"
        )
    }
}
