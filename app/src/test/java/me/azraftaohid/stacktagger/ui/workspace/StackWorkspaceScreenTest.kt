package me.azraftaohid.stacktagger.ui.workspace

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.core.view.WindowCompat
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagStyle
import me.azraftaohid.stacktagger.testing.ShowMessageEffect
import me.azraftaohid.stacktagger.testing.TestSnackbar
import me.azraftaohid.stacktagger.ui.components.SNACKBAR_TEST_TAG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class StackWorkspaceScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var hostActivity: Activity? = null
    private var openedConfigTab: Int? = null
    private val selectedImageIds = mutableListOf<String>()

    private var placedTags = 0

    /** The snackbar [setScreen] gives the screen, if any. */
    private var snackbar: TestSnackbar? = null

    /** The stack [setScreen] shows; tests change it to add or remove photos. */
    private val shownStack = mutableStateOf<ImageStack?>(null)

    /** The selected photo; [setScreen] starts at photo 1. */
    private val activeImageId = mutableStateOf("img-1")

    /** Whether selecting a photo moves [activeImageId], as the ViewModel would. */
    private var followsSelection = false

    /** Whether [setScreen] puts tag `bag-01` at the center of photo 1. */
    private var tagFirstPhoto = false

    @Test
    fun `swiping the canvas pages to the next photo and back`() {
        followsSelection = true
        setScreen(photoCount = 3)
        assertPhotoIndicator("1 / 3 · Photo 1")

        swipeCanvas(left = true)

        assertEquals(listOf("img-2"), selectedImageIds)
        assertPhotoIndicator("2 / 3 · Photo 2")
        composeRule.onNodeWithTag("filmstrip_image_2").assertIsSelected()

        swipeCanvas(left = false)

        assertEquals(listOf("img-2", "img-1"), selectedImageIds)
        assertPhotoIndicator("1 / 3 · Photo 1")
        composeRule.onNodeWithTag("filmstrip_image_1").assertIsSelected()
        assertEquals(0, placedTags)
    }

    @Test
    fun `accessibility page actions select the photo paged to`() {
        followsSelection = true
        setScreen(photoCount = 3)

        composeRule.onNodeWithTag("workspace_photo_pager")
            .performSemanticsAction(SemanticsActions.PageRight)
        composeRule.waitForIdle()

        assertEquals(listOf("img-2"), selectedImageIds)
        assertPhotoIndicator("2 / 3 · Photo 2")

        composeRule.onNodeWithTag("workspace_photo_pager")
            .performSemanticsAction(SemanticsActions.PageLeft)
        composeRule.waitForIdle()

        assertEquals(listOf("img-2", "img-1"), selectedImageIds)
        assertPhotoIndicator("1 / 3 · Photo 1")
    }

    @Test
    fun `swiping reports the next photo even before the selection comes back`() {
        setScreen(photoCount = 3)

        swipeCanvas(left = true)

        assertEquals(listOf("img-2"), selectedImageIds)
    }

    @Test
    fun `a one-photo stack neither pages nor places a tag on a swipe`() {
        followsSelection = true
        setScreen(photoCount = 1)

        swipeCanvas(left = true)

        assertEquals(emptyList<String>(), selectedImageIds)
        assertEquals(0, placedTags)
        assertPhotoIndicator("1 / 1 · Photo 1")
    }

    @Test
    fun `a zoomed photo pans instead of paging until the zoom is reset`() {
        followsSelection = true
        setScreen(photoCount = 3)
        composeRule.onNodeWithTag("tagging_canvas_box").performTouchInput {
            pinch(
                start0 = center - Offset(20f, 0f),
                end0 = center - Offset(180f, 0f),
                start1 = center + Offset(20f, 0f),
                end1 = center + Offset(180f, 0f)
            )
        }
        composeRule.onNodeWithTag("reset_zoom_button").assertIsDisplayed()

        swipeCanvas(left = true)

        assertEquals(emptyList<String>(), selectedImageIds)
        composeRule.onNodeWithTag("reset_zoom_button").assertIsDisplayed()

        composeRule.onNodeWithTag("reset_zoom_button").performClick()
        swipeCanvas(left = true)

        assertEquals(listOf("img-2"), selectedImageIds)
        assertPhotoIndicator("2 / 3 · Photo 2")
        assertEquals(0, placedTags)
    }

    @Test
    fun `a quick swipe starting on a tag badge still pages`() {
        followsSelection = true
        tagFirstPhoto = true
        setScreen(photoCount = 3)

        composeRule.onNodeWithTag("tag_item_bag-01").performTouchInput {
            swipeLeft(startX = centerX, endX = centerX - 300f)
        }
        composeRule.waitForIdle()

        assertEquals(listOf("img-2"), selectedImageIds)
        assertPhotoIndicator("2 / 3 · Photo 2")
        assertEquals(0, placedTags)
    }

    @Test
    fun `a swipe starting on a tag badge of a zoomed photo does not page`() {
        followsSelection = true
        tagFirstPhoto = true
        setScreen(photoCount = 3)
        // Pinch to 2x below the badge, which sits at the center and stays on screen.
        composeRule.onNodeWithTag("tagging_canvas_box").performTouchInput {
            val below = center + Offset(0f, 80f)
            pinch(
                start0 = below - Offset(40f, 0f),
                end0 = below - Offset(80f, 0f),
                start1 = below + Offset(40f, 0f),
                end1 = below + Offset(80f, 0f)
            )
        }
        composeRule.onNodeWithTag("reset_zoom_button").assertIsDisplayed()

        composeRule.onNodeWithTag("tag_item_bag-01").performTouchInput {
            swipeLeft(startX = centerX, endX = centerX - 300f)
        }
        composeRule.waitForIdle()

        assertEquals(emptyList<String>(), selectedImageIds)
        composeRule.onNodeWithTag("reset_zoom_button").assertIsDisplayed()
    }

    @Test
    fun `selecting a distant photo pages to it and scrolls its thumbnail into view`() {
        followsSelection = true
        setScreen(photoCount = 10)
        assertFalse(isDisplayed("filmstrip_image_8"))

        activeImageId.value = "img-8"
        composeRule.waitForIdle()

        assertTrue(isDisplayed("filmstrip_image_8"))
        assertPhotoIndicator("8 / 10 · Photo 8")
        // The pager followed the selection without reporting a page of its own.
        assertEquals(emptyList<String>(), selectedImageIds)
    }

    @Test
    fun `removing an earlier photo keeps the viewed photo on screen`() {
        followsSelection = true
        setScreen(photoCount = 3)
        activeImageId.value = "img-3"
        composeRule.waitForIdle()
        assertPhotoIndicator("3 / 3 · Photo 3")

        val stack = checkNotNull(shownStack.value)
        shownStack.value = stack.copy(images = stack.images.drop(1))
        composeRule.waitForIdle()

        assertPhotoIndicator("2 / 2 · Photo 3")
        assertEquals(emptyList<String>(), selectedImageIds)
    }

    @Test
    fun `gesture guide lists the swipe between photos`() {
        setScreen(photoCount = 2)

        composeRule.onNodeWithTag("workspace_overflow_button").performClick()
        composeRule.onNodeWithTag("menu_gesture_guide").performClick()

        composeRule.onNodeWithTag("dialog_gesture_guide").assertIsDisplayed()
        composeRule.onNodeWithText("Swipe").assertIsDisplayed()
        composeRule.onNodeWithText("Switch between photos").assertIsDisplayed()
    }

    @Test
    fun `without demo content the add tile opens the gallery directly`() {
        var galleryLaunches = 0
        setScreen(photoCount = 1, demoAvailable = false, onAddGalleryImages = { galleryLaunches++ })

        composeRule.onNodeWithTag("workspace_topbar_divider").assertExists()
        composeRule.onNodeWithTag("btn_filmstrip_add_images").performClick()

        assertEquals(1, galleryLaunches)
        composeRule.onNodeWithTag("menu_add_gallery_images").assertDoesNotExist()
    }

    @Test
    fun `with demo content the add tile offers both sources`() {
        var galleryLaunches = 0
        setScreen(photoCount = 1, demoAvailable = true, onAddGalleryImages = { galleryLaunches++ })

        composeRule.onNodeWithTag("workspace_topbar_divider").assertExists()
        composeRule.onNodeWithTag("btn_filmstrip_add_images").performClick()

        assertEquals(0, galleryLaunches)
        composeRule.onNodeWithTag("menu_add_demo_angle").assertExists()
        composeRule.onNodeWithTag("menu_add_gallery_images").performClick()
        assertEquals(1, galleryLaunches)
    }

    @Test
    fun `active photo menu cannot remove the only photo`() {
        setScreen(photoCount = 1)

        composeRule.onNodeWithTag("btn_active_image_menu").performClick()

        composeRule.onNodeWithTag("menu_remove_image").assertIsNotEnabled()
    }

    @Test
    fun `active photo menu removes the active photo of a two-photo stack`() {
        var removed: String? = null
        setScreen(photoCount = 2, onRemoveImage = { removed = it })

        composeRule.onNodeWithTag("btn_active_image_menu").performClick()
        composeRule.onNodeWithTag("menu_remove_image").assertIsEnabled().performClick()

        assertEquals("img-1", removed)
    }

    @Test
    fun `dock badge shows the next tag and opens the counter sheet`() {
        setScreen(photoCount = 1)

        composeRule.onNodeWithTag("next_tag_preview_chip")
            .assertTextEquals("bag-04")
            .performClick()

        composeRule.onNodeWithTag("input_quick_counter_value").assertTextContains("4")
    }

    @Test
    fun `dock next tag badge keeps a 48dp touch target`() {
        setScreen(photoCount = 1)

        composeRule.onNodeWithTag("next_tag_preview_chip").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `dock style shortcut is an icon button matching undo so the counter stays centered`() {
        setScreen(photoCount = 1)

        composeRule.onNodeWithText("Style").assertDoesNotExist()
        val style = composeRule.onNodeWithTag("btn_quick_style_customizer")
            .assertContentDescriptionEquals("Edit tag style")
        val undoBounds = composeRule.onNodeWithTag("undo_button").getUnclippedBoundsInRoot()
        val styleBounds = style.getUnclippedBoundsInRoot()
        assertEquals(undoBounds.width, styleBounds.width)
        assertEquals(undoBounds.height, styleBounds.height)

        val rootBounds = composeRule.onRoot().getUnclippedBoundsInRoot()
        val chipBounds = composeRule.onNodeWithTag("next_tag_preview_chip")
            .getUnclippedBoundsInRoot()
        val rootCenter = (rootBounds.left + rootBounds.right) / 2
        val chipCenter = (chipBounds.left + chipBounds.right) / 2
        assertEquals(rootCenter.value, chipCenter.value, 0.5f)

        style.performClick()
        assertEquals(1, openedConfigTab)
    }

    @Test
    fun `snackbar sits above the whole bottom dock`() {
        snackbar = TestSnackbar(message = { "Undid bag-03" })
        setScreen(photoCount = 3)

        val snackbarBounds = composeRule.onNodeWithTag(SNACKBAR_TEST_TAG)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val dock = composeRule.onNodeWithTag("workspace_bottom_dock").getUnclippedBoundsInRoot()
        val filmstrip = composeRule.onNodeWithTag("bottom_image_filmstrip")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "snackbar $snackbarBounds overlaps dock $dock",
            snackbarBounds.bottom <= dock.top
        )
        assertTrue(
            "snackbar $snackbarBounds overlaps filmstrip",
            snackbarBounds.bottom <= filmstrip.top
        )
    }

    @Test
    fun `filmstrip takes swipes and taps while a snackbar shows`() {
        snackbar = TestSnackbar(message = { "Created North Rack" })
        setScreen(photoCount = 10)
        composeRule.onNodeWithTag(SNACKBAR_TEST_TAG).assertIsDisplayed()

        composeRule.onNodeWithTag("filmstrip_image_2").performClick()
        assertEquals(listOf("img-2"), selectedImageIds)

        assertFalse(isDisplayed("filmstrip_image_10"))
        composeRule.onNodeWithTag("bottom_image_filmstrip").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        assertTrue(isDisplayed("filmstrip_image_10"))
        assertFalse(isDisplayed("filmstrip_image_1"))

        composeRule.onNodeWithTag("filmstrip_image_10").performClick()
        assertEquals(listOf("img-2", "img-10"), selectedImageIds)
    }

    @Test
    fun `empty photo whisper gives way to a snackbar`() {
        var message by mutableStateOf<String?>(null)
        val hostState = TestSnackbar(message = { message }).also { snackbar = it }.hostState
        setScreen(photoCount = 1)
        composeRule.onNodeWithTag("canvas_empty_whisper").assertIsDisplayed()

        message = "Undid bag-03"
        composeRule.onNodeWithTag(SNACKBAR_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithTag("canvas_empty_whisper").assertDoesNotExist()

        composeRule.runOnIdle { hostState.currentSnackbarData?.dismiss() }
        composeRule.onNodeWithTag(SNACKBAR_TEST_TAG).assertDoesNotExist()
        composeRule.onNodeWithTag("canvas_empty_whisper").assertIsDisplayed()
    }

    @Test
    fun `quick counter jumps of an alphabetic stack stop at A`() {
        composeRule.setContent {
            QuickCounterDialog(
                currentCounterValue = 3,
                formattedPreview = "bag-C",
                onDismiss = {},
                onConfirmCounter = {},
                incrementConfig = IncrementConfig(strategy = IncrementStrategy.ALPHABETIC_UPPER)
            )
        }

        composeRule.onNodeWithTag("chip_counter_jump_-5").performClick()

        composeRule.onNodeWithTag("input_quick_counter_value").assertTextContains("1")
        composeRule.onNodeWithTag("quick_counter_preview").assertTextEquals("bag-A")
    }

    @Test
    fun `system bar icons stay light over the studio chrome and reset on exit`() {
        var shown by mutableStateOf(true)
        setScreen(photoCount = 1, shown = { shown })
        val window = requireNotNull(hostActivity).window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        assertFalse(controller.isAppearanceLightStatusBars)
        assertFalse(controller.isAppearanceLightNavigationBars)

        shown = false
        composeRule.waitForIdle()
        assertTrue(controller.isAppearanceLightStatusBars)
        assertTrue(controller.isAppearanceLightNavigationBars)
    }

    private fun setScreen(
        photoCount: Int,
        demoAvailable: Boolean = false,
        onAddGalleryImages: () -> Unit = {},
        onRemoveImage: (String) -> Unit = {},
        shown: () -> Boolean = { true }
    ) {
        val snackbar = snackbar
        val images = (1..photoCount).map { n ->
            StackImage(
                id = "img-$n",
                stackId = "s1",
                localPath = "/nonexistent/img-$n.jpg",
                displayOrder = n - 1,
                intrinsicWidth = 1000,
                intrinsicHeight = 750
            )
        }
        val stack = ImageStack(
            id = "s1",
            name = "North Rack",
            createdAt = 0L,
            images = images,
            tags = if (tagFirstPhoto) listOf(tagOn(images.first(), "bag-01")) else emptyList(),
            incrementConfig = IncrementConfig(),
            currentDefaultStyle = TagStyle(),
            currentCounterValue = 4
        )
        shownStack.value = stack
        activeImageId.value = images.first().id
        composeRule.setContent {
            hostActivity = LocalActivity.current
            if (!shown()) return@setContent
            snackbar?.ShowMessageEffect()
            val currentStack = checkNotNull(shownStack.value)
            StackWorkspaceScreen(
                stack = currentStack,
                activeImage = currentStack.images.find { it.id == activeImageId.value }
                    ?: currentStack.images.first(),
                // Only the active photo's tags, so the pager's fallback to them is covered too.
                activeImageTags = currentStack.tags.filter { it.imageId == activeImageId.value },
                tagCountsByImageId = emptyMap(),
                demoAvailable = demoAvailable,
                onBack = {},
                onSelectImage = {
                    selectedImageIds += it
                    if (followsSelection) activeImageId.value = it
                },
                onAddGalleryImages = onAddGalleryImages,
                onAddDemoAngle = {},
                onRemoveImage = onRemoveImage,
                onPlaceTagAtNormalized = { _, _ -> placedTags++ },
                onUndoLastTag = {},
                onTagClicked = {},
                onTagMoved = { _, _, _ -> },
                onOpenConfigSheet = { tab -> openedConfigTab = tab },
                onOpenStackSettings = {},
                onOpenExportSheet = {},
                onAdjustCounterStep = {},
                onSetCounterDirect = {},
                snackbarHostState = snackbar?.hostState
            )
        }
    }

    private fun tagOn(image: StackImage, label: String) = TagItem(
        id = "t-$label",
        imageId = image.id,
        stackId = image.stackId,
        label = label,
        sequenceNumber = 1,
        normalizedX = 0.5f,
        normalizedY = 0.5f,
        style = TagStyle(),
        incrementConfigSnapshot = IncrementConfig()
    )

    private fun swipeCanvas(left: Boolean) {
        composeRule.onNodeWithTag("tagging_canvas_box").performTouchInput {
            if (left) swipeLeft() else swipeRight()
        }
        composeRule.waitForIdle()
    }

    private fun assertPhotoIndicator(text: String) {
        composeRule.onNodeWithTag(
            "canvas_photo_indicator"
        ).assertIsDisplayed().assertTextEquals(text)
    }

    /** Whether [tag] is composed and at least partly inside the viewport. */
    private fun isDisplayed(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() &&
            composeRule.onNodeWithTag(tag).isDisplayed()
}
