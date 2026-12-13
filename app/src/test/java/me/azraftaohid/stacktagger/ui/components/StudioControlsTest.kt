package me.azraftaohid.stacktagger.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import java.util.Locale
import me.azraftaohid.stacktagger.ui.theme.JetBrainsMonoFontFamily
import me.azraftaohid.stacktagger.ui.theme.MonoTypography
import me.azraftaohid.stacktagger.ui.theme.PlusJakartaSansFontFamily
import me.azraftaohid.stacktagger.ui.theme.StackTaggerTheme
import me.azraftaohid.stacktagger.ui.theme.Typography
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioControlsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `segmented toggle reports selection and exposes selected semantics`() {
        val clicks = mutableListOf<Int>()
        composeRule.setContent {
            StackTaggerTheme {
                var selected by remember { mutableIntStateOf(0) }
                StudioSegmentedToggle(
                    options = listOf("Ask", "Future", "All"),
                    selectedIndex = selected,
                    onSelect = {
                        clicks += it
                        selected = it
                    },
                    optionTestTags = listOf("opt_ask", "opt_future", "opt_all")
                )
            }
        }

        composeRule.onNodeWithTag("opt_ask").assertIsSelected()
        composeRule.onNodeWithTag("opt_all").assertIsNotSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithTag("opt_all").performClick()
        composeRule.onNodeWithTag("opt_all").assertIsSelected()
        composeRule.onNodeWithTag("opt_ask").assertIsNotSelected()

        composeRule.onNodeWithText("Future").performClick()
        composeRule.onNodeWithTag("opt_future").assertIsSelected()
        assertEquals(listOf(2, 1), clicks)
    }

    @Test
    fun `sheet header close button invokes callback`() {
        var closed = 0
        composeRule.setContent {
            StackTaggerTheme {
                StudioSheetHeader(title = "Export", onClose = {
                    closed++
                }, closeTestTag = "btn_close")
            }
        }

        composeRule.onNodeWithText("Export").assertExists()
        composeRule.onNodeWithTag("btn_close").assertTouchHeightIsEqualTo(48.dp).performClick()
        assertEquals(1, closed)
    }

    @Test
    fun `mono styles use JetBrains Mono and labels use Plus Jakarta Sans`() {
        assertEquals(JetBrainsMonoFontFamily, MonoTypography.large.fontFamily)
        assertEquals(JetBrainsMonoFontFamily, MonoTypography.medium.fontFamily)
        assertEquals(JetBrainsMonoFontFamily, MonoTypography.small.fontFamily)
        assertEquals(PlusJakartaSansFontFamily, Typography.labelLarge.fontFamily)
        assertEquals(PlusJakartaSansFontFamily, Typography.labelMedium.fontFamily)
        assertEquals(PlusJakartaSansFontFamily, Typography.labelSmall.fontFamily)
    }

    @Test
    fun `section overline uppercases with root locale under Turkish default`() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            composeRule.setContent {
                StackTaggerTheme {
                    StudioSectionOverline(text = "Import Resolution")
                }
            }

            composeRule.onNodeWithText("IMPORT RESOLUTION").assertExists()
            composeRule.onNodeWithText("İMPORT RESOLUTİON").assertDoesNotExist()
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun `sequence preview strip merges pills into one arrow-joined text`() {
        composeRule.setContent {
            StackTaggerTheme {
                SequencePreviewStrip(
                    title = "First Tags",
                    labels = listOf("bag-01", "bag-02", "bag-03"),
                    previewTestTag = "preview",
                    mergedSemantics = true
                )
            }
        }

        composeRule.onNodeWithText("FIRST TAGS").assertExists()
        composeRule.onNodeWithTag("preview").assertTextEquals("bag-01 → bag-02 → bag-03")
    }

    @Test
    fun `pill button fills width with at least 52dp height and invokes callback`() {
        var clicks = 0
        composeRule.setContent {
            StackTaggerTheme {
                StudioPillButton(
                    text = "Choose Photos",
                    onClick = { clicks++ },
                    modifier = Modifier.testTag("btn_pill")
                )
            }
        }

        composeRule.onNodeWithTag("btn_pill").assertHeightIsAtLeast(52.dp).performClick()
        assertEquals(1, clicks)
    }
}
