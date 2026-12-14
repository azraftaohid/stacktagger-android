package me.azraftaohid.stacktagger.ui.workspace

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.core.view.WindowCompat
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy
import me.azraftaohid.stacktagger.domain.model.StackImage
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

    /** The snackbar [setScreen] gives the screen, if any. */
    private var snackbar: TestSnackbar? = null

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
            tags = emptyList(),
            incrementConfig = IncrementConfig(),
            currentDefaultStyle = TagStyle(),
            currentCounterValue = 4
        )
        composeRule.setContent {
            hostActivity = LocalActivity.current
            if (!shown()) return@setContent
            snackbar?.ShowMessageEffect()
            StackWorkspaceScreen(
                stack = stack,
                activeImage = images.first(),
                activeImageTags = emptyList(),
                tagCountsByImageId = emptyMap(),
                demoAvailable = demoAvailable,
                onBack = {},
                onSelectImage = { selectedImageIds += it },
                onAddGalleryImages = onAddGalleryImages,
                onAddDemoAngle = {},
                onRemoveImage = onRemoveImage,
                onPlaceTagAtNormalized = { _, _ -> },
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

    /** Whether [tag] is composed and at least partly inside the viewport. */
    private fun isDisplayed(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() &&
            composeRule.onNodeWithTag(tag).isDisplayed()
}
