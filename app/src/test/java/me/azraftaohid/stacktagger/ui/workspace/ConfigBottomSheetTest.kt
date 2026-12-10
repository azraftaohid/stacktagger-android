package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.TagStyle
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
