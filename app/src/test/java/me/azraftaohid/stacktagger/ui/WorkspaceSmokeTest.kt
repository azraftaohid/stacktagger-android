package me.azraftaohid.stacktagger.ui

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import java.io.File
import java.io.FileOutputStream
import me.azraftaohid.stacktagger.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * UI smoke test of the core flow on the real app: create a stack from two photos, tag, switch
 * photos (one shared counter), undo across photos, and delete the stack after confirming.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorkspaceSmokeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `create, tag, switch photo, undo across photos, delete`() {
        // Create a stack: the New Stack dialog opens the Photo Picker, which returns two photos.
        composeRule.onNodeWithTag("btn_empty_choose_photos").performClick()
        composeRule.onNodeWithTag("btn_pick_gallery_images").performClick()
        returnPickedPhotos(sourceJpeg("a.jpg"), sourceJpeg("b.jpg"))
        waitForTag("filmstrip_image_2")

        // Tap to tag photo 1.
        tapCanvasCenter()
        waitForTag("tag_item_bag-01")

        // Photo 2 continues the stack's one counter.
        clickTag("filmstrip_image_2")
        waitForTagGone("tag_item_bag-01")
        tapCanvasCenter()
        waitForTag("tag_item_bag-02")
        composeRule.onNodeWithTag("next_tag_preview_chip").assertTextEquals("bag-03")

        // Back on photo 1, undo removes bag-02 and shows photo 2, where it was.
        clickTag("filmstrip_image_1")
        waitForTag("tag_item_bag-01")
        composeRule.onNodeWithTag("undo_button").performClick()
        waitForNextTag("bag-02")
        waitForTagGone("tag_item_bag-01")
        clickTag("filmstrip_image_1")
        waitForTag("tag_item_bag-01")

        deleteStackFromHome()
    }

    /** Goes back to Home and deletes the stack through its card's menu, after confirming. */
    private fun deleteStackFromHome() {
        composeRule.onNodeWithTag("btn_workspace_back").performClick()
        val menuButton = SemanticsMatcher("stack menu button") { node ->
            node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("stack_menu_") == true
        }
        composeRule.waitUntil(TIMEOUT_MILLIS) {
            composeRule.onAllNodes(menuButton).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(menuButton).performClick()
        val deleteButton = SemanticsMatcher("delete stack item") { node ->
            node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("delete_stack_") == true
        }
        composeRule.waitUntil(TIMEOUT_MILLIS) {
            composeRule.onAllNodes(deleteButton).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(deleteButton).performClick()
        composeRule.onNodeWithTag("dialog_delete_stack").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_confirm_delete_stack").performClick()
        waitForTag("btn_empty_choose_photos")
    }

    /**
     * Pages with the photo pager's own page actions, which settle a page the way a swipe does.
     * A touch swipe is covered by StackWorkspaceScreenTest: under native graphics, Robolectric's
     * instant vsync keeps the pager's page prefetch after a swipe re-rendering for minutes, and
     * legacy graphics cannot import the photos.
     */
    @Test
    fun `paging between photos keeps one shared counter across tag and undo`() {
        composeRule.onNodeWithTag("btn_empty_choose_photos").performClick()
        composeRule.onNodeWithTag("btn_pick_gallery_images").performClick()
        returnPickedPhotos(sourceJpeg("a.jpg"), sourceJpeg("b.jpg"))
        waitForTag("filmstrip_image_2")
        waitForPhoto("1 / 2")

        // Paging lands on photo 2, which continues the one counter.
        tapCanvasCenter()
        waitForTag("tag_item_bag-01")
        pagePhotos(forward = true)
        waitForPhoto("2 / 2")
        waitForTagGone("tag_item_bag-01")
        tapCanvasCenter()
        waitForTag("tag_item_bag-02")
        waitForNextTag("bag-03")

        // Paging back shows photo 1 with its tag and leaves the counter alone.
        pagePhotos(forward = false)
        waitForPhoto("1 / 2")
        waitForTag("tag_item_bag-01")
        waitForTagGone("tag_item_bag-02")
        waitForNextTag("bag-03")

        // Undo removes bag-02 and pages to photo 2, where it was, which stays selected.
        composeRule.onNodeWithTag("undo_button").performClick()
        waitForNextTag("bag-02")
        waitForPhoto("2 / 2")
        waitForTagGone("tag_item_bag-01")
        tapCanvasCenter()
        waitForTag("tag_item_bag-02")
        waitForNextTag("bag-03")
        waitForPhoto("2 / 2")

        deleteStackFromHome()
    }

    private fun returnPickedPhotos(vararg uris: Uri) {
        val activity = shadowOf(composeRule.activity)
        val request = checkNotNull(activity.nextStartedActivityForResult) { "Picker not opened" }
        val clip = ClipData.newRawUri(null, uris.first())
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        val result = Intent().apply { clipData = clip }
        composeRule.runOnUiThread {
            activity.receiveResult(request.intent, Activity.RESULT_OK, result)
        }
    }

    private fun sourceJpeg(name: String): Uri {
        val dir = File(composeRule.activity.cacheDir, "picked").apply { mkdirs() }
        val file = File(dir, name)
        val bitmap = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.GRAY)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Uri.fromFile(file)
    }

    /**
     * Taps [tag] with a real touch, so a snackbar drawn over it (after stack creation or Undo)
     * would take the tap and fail the flow.
     */
    private fun clickTag(tag: String) {
        composeRule.onNodeWithTag(tag).performClick()
    }

    private fun tapCanvasCenter() {
        composeRule.onNodeWithTag("tagging_canvas_box").performTouchInput { click(center) }
    }

    private fun pagePhotos(forward: Boolean) {
        composeRule.onNodeWithTag("workspace_photo_pager").performSemanticsAction(
            if (forward) SemanticsActions.PageRight else SemanticsActions.PageLeft
        )
    }

    /** Waits until the canvas indicator shows the photo at [position], e.g. `2 / 3`. */
    private fun waitForPhoto(position: String) = composeRule.waitUntil(TIMEOUT_MILLIS) {
        composeRule.onAllNodes(
            SemanticsMatcher("photo $position") { node ->
                node.config.getOrNull(SemanticsProperties.TestTag) == "canvas_photo_indicator" &&
                    node.config.getOrNull(SemanticsProperties.Text)
                        ?.any { it.text.startsWith("$position · ") } == true
            }
        ).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForTag(tag: String) = composeRule.waitUntil(TIMEOUT_MILLIS) {
        composeRule.onAllNodesWithTagCount(tag) > 0
    }

    private fun waitForTagGone(tag: String) = composeRule.waitUntil(TIMEOUT_MILLIS) {
        composeRule.onAllNodesWithTagCount(tag) == 0
    }

    /** Waits until the dock's next-tag badge shows [label]. */
    private fun waitForNextTag(label: String) = composeRule.waitUntil(TIMEOUT_MILLIS) {
        composeRule.onAllNodes(
            SemanticsMatcher("next tag $label") { node ->
                node.config.getOrNull(SemanticsProperties.TestTag) == "next_tag_preview_chip" &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } ==
                    true
            }
        ).fetchSemanticsNodes().isNotEmpty()
    }

    private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onAllNodesWithTagCount(
        tag: String
    ): Int = onAllNodes(
        SemanticsMatcher("tag $tag") { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    ).fetchSemanticsNodes().size

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
    }
}
