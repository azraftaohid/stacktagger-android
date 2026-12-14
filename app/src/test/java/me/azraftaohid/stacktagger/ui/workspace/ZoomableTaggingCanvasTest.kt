package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZoomableTaggingCanvasTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val image = StackImage(
        id = "img",
        stackId = "s1",
        localPath = "/nonexistent/img.jpg",
        displayOrder = 0,
        intrinsicWidth = 1000,
        intrinsicHeight = 1000
    )

    @Test
    fun `zoom survives activity recreation`() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            Box(Modifier.size(400.dp)) {
                ZoomableTaggingCanvas(
                    activeImage = image,
                    tags = emptyList(),
                    onPlaceTagAtNormalized = { _, _ -> },
                    onTagClicked = {},
                    onTagMoved = { _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("tagging_canvas_box").performTouchInput {
            pinch(
                start0 = center - Offset(20f, 0f),
                end0 = center - Offset(300f, 0f),
                start1 = center + Offset(20f, 0f),
                end1 = center + Offset(300f, 0f)
            )
        }
        composeRule.onNodeWithTag("reset_zoom_button").assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithTag("reset_zoom_button").assertIsDisplayed()
    }

    @Test
    fun `reset zoom chip keeps a 48dp touch target`() {
        composeRule.setContent {
            Box(Modifier.size(400.dp)) {
                ZoomableTaggingCanvas(
                    activeImage = image,
                    tags = emptyList(),
                    onPlaceTagAtNormalized = { _, _ -> },
                    onTagClicked = {},
                    onTagMoved = { _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("tagging_canvas_box").performTouchInput {
            pinch(
                start0 = center - Offset(20f, 0f),
                end0 = center - Offset(300f, 0f),
                start1 = center + Offset(20f, 0f),
                end1 = center + Offset(300f, 0f)
            )
        }

        composeRule.onNodeWithTag("reset_zoom_button").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `zoom chip follows the active photo after switching photos`() {
        val other = image.copy(id = "img2", displayOrder = 1)
        var active by mutableStateOf(image)
        composeRule.setContent {
            Box(Modifier.size(400.dp)) {
                ZoomableTaggingCanvas(
                    activeImage = active,
                    tags = emptyList(),
                    onPlaceTagAtNormalized = { _, _ -> },
                    onTagClicked = {},
                    onTagMoved = { _, _, _ -> }
                )
            }
        }

        active = other
        composeRule.onNodeWithTag("tagging_canvas_box").performTouchInput {
            pinch(
                start0 = center - Offset(20f, 0f),
                end0 = center - Offset(300f, 0f),
                start1 = center + Offset(20f, 0f),
                end1 = center + Offset(300f, 0f)
            )
        }
        composeRule.onNodeWithTag("reset_zoom_button").assertIsDisplayed()

        active = image
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reset_zoom_button").assertDoesNotExist()
    }

    @Test
    fun `tap at the center places a tag at the image center`() {
        var placed: Pair<Float, Float>? = null
        composeRule.setContent {
            Box(Modifier.size(400.dp)) {
                ZoomableTaggingCanvas(
                    activeImage = image,
                    tags = emptyList(),
                    onPlaceTagAtNormalized = { x, y -> placed = x to y },
                    onTagClicked = {},
                    onTagMoved = { _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("tagging_canvas_box").performTouchInput { click(center) }

        val (x, y) = checkNotNull(placed)
        assertEquals(0.5f, x, 0.01f)
        assertEquals(0.5f, y, 0.01f)
    }

    @Test
    fun `empty photo whisper offers the next tag until a tag is placed`() {
        var tags by mutableStateOf(emptyList<TagItem>())
        composeRule.setContent {
            Box(Modifier.size(400.dp)) {
                ZoomableTaggingCanvas(
                    activeImage = image,
                    tags = tags,
                    onPlaceTagAtNormalized = { _, _ -> },
                    onTagClicked = {},
                    onTagMoved = { _, _, _ -> },
                    nextTagLabel = "bag-01"
                )
            }
        }

        composeRule.onNodeWithTag("canvas_empty_whisper")
            .assertIsDisplayed()
            .assertTextEquals("Tap anywhere to place bag-01")

        tags = listOf(tagOn(image, "bag-01"))

        composeRule.onNodeWithTag("canvas_empty_whisper").assertDoesNotExist()
    }

    @Test
    fun `no whisper without a next tag label`() {
        composeRule.setContent {
            Box(Modifier.size(400.dp)) {
                ZoomableTaggingCanvas(
                    activeImage = image,
                    tags = emptyList(),
                    onPlaceTagAtNormalized = { _, _ -> },
                    onTagClicked = {},
                    onTagMoved = { _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("canvas_empty_whisper").assertDoesNotExist()
    }

    @Test
    fun `pager lock follows zoom, reset zoom and leaving the active page`() {
        val locks = mutableListOf<Boolean>()
        var isActivePage by mutableStateOf(true)
        composeRule.setContent {
            Box(Modifier.size(400.dp)) {
                ZoomableTaggingCanvas(
                    activeImage = image,
                    tags = emptyList(),
                    onPlaceTagAtNormalized = { _, _ -> },
                    onTagClicked = {},
                    onTagMoved = { _, _, _ -> },
                    isActivePage = isActivePage,
                    onPagerLockChanged = { locks += it }
                )
            }
        }

        pinchOutCanvas()
        composeRule.waitForIdle()
        assertEquals(true, locks.last())

        composeRule.onNodeWithTag("reset_zoom_button").performClick()
        composeRule.waitForIdle()
        assertEquals(false, locks.last())

        pinchOutCanvas()
        composeRule.waitForIdle()
        assertEquals(true, locks.last())

        isActivePage = false
        composeRule.waitForIdle()
        assertEquals(false, locks.last())

        // Coming back to the photo shows it fitted again.
        isActivePage = true
        composeRule.waitForIdle()
        assertEquals(false, locks.last())
        composeRule.onNodeWithTag("reset_zoom_button").assertDoesNotExist()
    }

    @Test
    fun `horizontal swipe at fit zoom places no tag`() {
        var placed: Pair<Float, Float>? = null
        setCanvas(onPlace = { x, y -> placed = x to y })

        composeRule.onNodeWithTag("tagging_canvas_box").performTouchInput { swipeLeft() }

        assertNull(placed)
    }

    @Test
    fun `tap while the pager is scrolling places no tag`() {
        var placed: Pair<Float, Float>? = null
        setCanvas(onPlace = { x, y -> placed = x to y }, isPagerScrolling = { true })

        composeRule.onNodeWithTag("tagging_canvas_box").performTouchInput { click(center) }

        assertNull(placed)
    }

    @Test
    fun `finger left after a pinch back to fit never leaks moves or places a tag`() {
        var placed: Pair<Float, Float>? = null
        var leakedMoves = 0
        composeRule.setContent {
            Box(
                Modifier
                    .size(400.dp)
                    // Stands in for the photo pager: a parent sees what the canvas left unconsumed.
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                leakedMoves += event.changes.count { it.positionChanged() }
                            }
                        }
                    }
            ) {
                ZoomableTaggingCanvas(
                    activeImage = image,
                    tags = emptyList(),
                    onPlaceTagAtNormalized = { x, y -> placed = x to y },
                    onTagClicked = {},
                    onTagMoved = { _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("tagging_canvas_box").performTouchInput {
            down(0, center - Offset(40f, 0f))
            down(1, center + Offset(40f, 0f))
            // Pinch out, then back in past the start so the zoom returns to fit.
            for (spread in listOf(80f, 160f, 80f, 20f)) {
                updatePointerTo(0, center - Offset(spread, 0f))
                updatePointerTo(1, center + Offset(spread, 0f))
                move()
            }
            up(0)
            repeat(6) { moveBy(1, Offset(-40f, 0f)) }
            up(1)
        }

        composeRule.onNodeWithTag("reset_zoom_button").assertDoesNotExist()
        assertEquals(0, leakedMoves)
        assertNull(placed)
    }

    private fun setCanvas(
        onPlace: (Float, Float) -> Unit,
        isPagerScrolling: () -> Boolean = { false }
    ) {
        composeRule.setContent {
            Box(Modifier.size(400.dp)) {
                ZoomableTaggingCanvas(
                    activeImage = image,
                    tags = emptyList(),
                    onPlaceTagAtNormalized = onPlace,
                    onTagClicked = {},
                    onTagMoved = { _, _, _ -> },
                    isPagerScrolling = isPagerScrolling
                )
            }
        }
    }

    private fun pinchOutCanvas() {
        composeRule.onNodeWithTag("tagging_canvas_box").performTouchInput {
            pinch(
                start0 = center - Offset(20f, 0f),
                end0 = center - Offset(300f, 0f),
                start1 = center + Offset(20f, 0f),
                end1 = center + Offset(300f, 0f)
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
}
