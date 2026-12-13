package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.TagStyle
import me.azraftaohid.stacktagger.ui.theme.TagPresetColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ConfigBottomSheetTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `alphabetic strategy floors a typed zero counter at 1`() {
        var saved: Pair<IncrementConfig, Int>? = null
        composeRule.setContent {
            ConfigBottomSheet(
                stack = stack(),
                initialTab = 0,
                onDismiss = {},
                onSaveIncrementConfig = { config, counter -> saved = config to counter },
                onApplyTagStyle = {}
            )
        }

        composeRule.onNodeWithTag("input_next_counter").performTextReplacement("0")
        composeRule.onNodeWithTag("strategy_chip_ALPHABETIC_UPPER")
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithTag("sequence_live_preview_text")
            .assertTextEquals("bag-A → bag-B → bag-C → bag-D")
        composeRule.onNodeWithTag("save_increment_config_button").performScrollTo().performClick()
        assertEquals(1, saved?.second)
    }

    @Test
    fun `color target toggle routes swatch picks to fill, text and border`() {
        var applied: TagStyle? = null
        composeRule.setContent {
            ConfigBottomSheet(
                stack = stack(),
                initialTab = 1,
                onDismiss = {},
                onSaveIncrementConfig = { _, _ -> },
                onApplyTagStyle = { applied = it }
            )
        }

        composeRule.onNodeWithTag("color_target_fill").performScrollTo().performClick()
        pick("bg_color", 2)
        composeRule.onNodeWithTag("color_target_text").performScrollTo().performClick()
        pick("text_color", 5)
        composeRule.onNodeWithTag("color_target_border").performScrollTo().performClick()
        pick("border_color", 6)
        composeRule.onNodeWithTag("save_apply_style_button").performScrollTo().performClick()

        val style = requireNotNull(applied)
        assertEquals(TagPresetColors[2], style.backgroundColorArgb)
        assertEquals(TagPresetColors[5], style.textColorArgb)
        assertEquals(TagPresetColors[6], style.borderColorArgb)
    }

    @Test
    fun `color swatches are 48dp radio buttons named after their color`() {
        composeRule.setContent {
            ConfigBottomSheet(
                stack = stack(),
                initialTab = 1,
                onDismiss = {},
                onSaveIncrementConfig = { _, _ -> },
                onApplyTagStyle = {}
            )
        }

        composeRule.onNodeWithTag("bg_color_swatches").performScrollTo()
        composeRule.onNodeWithTag("bg_color_swatch_0")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertIsSelected()
            .assertContentDescriptionEquals("Safety Amber")
            .assertHeightIsAtLeast(48.dp)
        pick("bg_color", 2)
        composeRule.onNodeWithTag("bg_color_swatch_2").assertIsSelected()
        composeRule.onNodeWithTag("bg_color_swatch_0").assertIsNotSelected()
    }

    @Test
    fun `next counter input keeps at most 9 digits`() {
        composeRule.setContent {
            ConfigBottomSheet(
                stack = stack(),
                initialTab = 0,
                onDismiss = {},
                onSaveIncrementConfig = { _, _ -> },
                onApplyTagStyle = {}
            )
        }

        composeRule.onNodeWithTag("input_next_counter").performTextReplacement("123456789012")

        composeRule.onNodeWithTag("input_next_counter").assertTextContains("123456789")
        composeRule.onNodeWithTag("input_next_counter").assert(
            SemanticsMatcher("has no 10th digit") { node ->
                node.config[SemanticsProperties.EditableText].text == "123456789"
            }
        )
    }

    /** Scrolls the swatch row into view, then the swatch within it, and clicks it. */
    private fun pick(tagPrefix: String, index: Int) {
        composeRule.onNodeWithTag("${tagPrefix}_swatches").performScrollTo()
        composeRule.onNodeWithTag("${tagPrefix}_swatch_$index").performScrollTo().performClick()
    }

    private fun stack() = ImageStack(
        id = "s1",
        name = "Shelf",
        createdAt = 0L,
        images = emptyList(),
        tags = emptyList(),
        incrementConfig = IncrementConfig(),
        currentDefaultStyle = TagStyle(),
        currentCounterValue = 3
    )
}
