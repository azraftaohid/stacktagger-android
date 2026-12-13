package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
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
class ExportAndSettingsSheetTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val exports = mutableListOf<ExportAction>()

    private fun showExport(stack: ImageStack, keepPhotoMetadata: Boolean = false) {
        composeRule.setContent {
            ExportBottomSheet(
                stack = stack,
                isBusy = false,
                keepPhotoMetadata = keepPhotoMetadata,
                onDismiss = {},
                onSaveCurrentImageToGallery = { exports += ExportAction.SAVE_CURRENT },
                onSaveEntireStackToGallery = { exports += ExportAction.SAVE_ALL },
                onShareCurrentImage = { exports += ExportAction.SHARE_CURRENT },
                onShareEntireStack = { exports += ExportAction.SHARE_ALL },
                onExportCsvSummary = { exports += ExportAction.CSV }
            )
        }
    }

    private fun click(tag: String) {
        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
    }

    private fun assertAbsent(vararg tags: String) {
        tags.forEach { composeRule.onAllNodesWithTag(it).assertCountEquals(0) }
    }

    @Test
    fun `export scope switches the gallery and share actions`() {
        showExport(stack(photos = 3, tags = 2))

        composeRule.onNodeWithTag("export_scope_all").assertIsSelected()
        assertAbsent("btn_export_gallery_current", "btn_share_current_image")
        click("btn_export_gallery_all")
        click("btn_share_entire_stack")

        click("export_scope_current")
        assertAbsent("btn_export_gallery_all", "btn_share_entire_stack")
        click("btn_export_gallery_current")
        click("btn_share_current_image")

        assertEquals(
            listOf(
                ExportAction.SAVE_ALL,
                ExportAction.SHARE_ALL,
                ExportAction.SAVE_CURRENT,
                ExportAction.SHARE_CURRENT
            ),
            exports
        )
    }

    @Test
    fun `a single-photo stack defaults to the current photo scope`() {
        showExport(stack(photos = 1, tags = 1))

        composeRule.onNodeWithTag("export_scope_current").assertIsSelected()
        composeRule.onNodeWithTag("btn_export_gallery_current")
            .assert(hasText("1 annotated JPEG · Metadata stripped"))
    }

    @Test
    fun `all photos of a single-photo stack is still one photo`() {
        showExport(stack(photos = 1, tags = 1))

        click("export_scope_all")

        composeRule.onNodeWithTag("btn_export_gallery_all")
            .assert(hasText("1 annotated JPEG · Metadata stripped"))
        composeRule.onNodeWithTag("btn_share_entire_stack").assert(hasText("Share Photo"))
    }

    @Test
    fun `gallery subtitle says metadata is stripped when the setting is off`() {
        showExport(stack(photos = 3, tags = 2), keepPhotoMetadata = false)

        composeRule.onNodeWithTag("btn_export_gallery_all")
            .assert(hasText("3 annotated JPEGs · Metadata stripped"))
    }

    @Test
    fun `gallery subtitle says EXIF is included when the setting is on`() {
        showExport(stack(photos = 3, tags = 2), keepPhotoMetadata = true)

        composeRule.onNodeWithTag("btn_export_gallery_all")
            .assert(hasText("3 annotated JPEGs · Includes EXIF"))
    }

    @Test
    fun `CSV export is disabled without tags`() {
        showExport(stack(photos = 2, tags = 0))

        composeRule.onNodeWithTag("btn_export_csv_report")
            .performScrollTo()
            .assertIsNotEnabled()
            .assert(hasText("0 tags across 2 photos · Spreadsheet-ready"))
        click("btn_export_csv_report")
        assertTrue(exports.isEmpty())
    }

    @Test
    fun `CSV export is enabled with tags`() {
        showExport(stack(photos = 2, tags = 1))

        composeRule.onNodeWithTag("btn_export_csv_report")
            .performScrollTo()
            .assertIsEnabled()
            .assert(hasText("1 tag across 2 photos · Spreadsheet-ready"))
        click("btn_export_csv_report")
        assertEquals(listOf(ExportAction.CSV), exports)
    }

    @Test
    fun `stack settings saves the new name and retroactive preferences`() {
        val saves =
            mutableListOf<Triple<String, RetroactiveStylePreference, RetroactiveStylePreference>>()
        composeRule.setContent {
            StackSettingsDialog(
                stack = stack(photos = 1, tags = 0),
                onDismiss = {},
                onSaveSettings = { name, style, sequence ->
                    saves += Triple(name, style, sequence)
                },
                onClearAllTags = {}
            )
        }

        composeRule.onNodeWithTag("radio_retro_pref_ASK_ALWAYS").assertIsSelected()
        composeRule.onNodeWithTag("input_stack_settings_name").performTextReplacement("Dock 4")
        click("radio_retro_pref_APPLY_TO_NEW_ONLY")
        click("radio_retro_seq_pref_APPLY_TO_ALL_EXISTING")
        composeRule.onNodeWithTag("radio_retro_pref_APPLY_TO_NEW_ONLY").assertIsSelected()
        assertAbsent("btn_prompt_clear_tags")
        click("btn_save_stack_settings")

        assertEquals(
            listOf(
                Triple(
                    "Dock 4",
                    RetroactiveStylePreference.APPLY_TO_NEW_ONLY,
                    RetroactiveStylePreference.APPLY_TO_ALL_EXISTING
                )
            ),
            saves
        )
    }

    @Test
    fun `clearing all tags needs a second confirming tap`() {
        val clears = mutableListOf<Boolean>()
        composeRule.setContent {
            StackSettingsDialog(
                stack = stack(photos = 2, tags = 12),
                onDismiss = {},
                onSaveSettings = { _, _, _ -> },
                onClearAllTags = { reset -> clears += reset }
            )
        }

        composeRule.onNodeWithTag("btn_prompt_clear_tags").performScrollTo()
        assertAbsent("btn_confirm_clear_tags")
        click("btn_prompt_clear_tags")
        assertTrue(clears.isEmpty())
        assertAbsent("btn_prompt_clear_tags")

        click("btn_confirm_clear_tags")

        assertEquals(listOf(true), clears)
    }

    private companion object {
        const val STACK_ID = "s1"

        fun stack(photos: Int, tags: Int): ImageStack {
            val images = (0 until photos).map { i ->
                StackImage(
                    id = "img$i",
                    stackId = STACK_ID,
                    localPath = "/files/stacks/$STACK_ID/img$i.jpg",
                    displayOrder = i,
                    intrinsicWidth = 100,
                    intrinsicHeight = 100
                )
            }
            val tagItems = (1..tags).map { n ->
                TagItem(
                    id = "t$n",
                    imageId = images.first().id,
                    stackId = STACK_ID,
                    label = "bag-$n",
                    sequenceNumber = n,
                    normalizedX = 0.5f,
                    normalizedY = 0.5f,
                    style = TagStyle(),
                    incrementConfigSnapshot = IncrementConfig(),
                    placementOrder = n.toLong()
                )
            }
            return ImageStack(
                id = STACK_ID,
                name = "Terminal B · Luggage Audit",
                createdAt = 0L,
                images = images,
                tags = tagItems,
                incrementConfig = IncrementConfig(),
                currentDefaultStyle = TagStyle(),
                currentCounterValue = tags + 1
            )
        }
    }
}
