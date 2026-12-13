package me.azraftaohid.stacktagger.ui.components

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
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
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import me.azraftaohid.stacktagger.ui.theme.AppMonoFontFamily
import me.azraftaohid.stacktagger.ui.theme.AppSansFontFamily
import me.azraftaohid.stacktagger.ui.theme.MonoTypography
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
    fun `mono styles use standard monospace and labels use standard sans-serif`() {
        assertEquals(AppMonoFontFamily, MonoTypography.large.fontFamily)
        assertEquals(AppMonoFontFamily, MonoTypography.medium.fontFamily)
        assertEquals(AppMonoFontFamily, MonoTypography.small.fontFamily)
        assertEquals(AppSansFontFamily, Typography.labelLarge.fontFamily)
        assertEquals(AppSansFontFamily, Typography.labelMedium.fontFamily)
        assertEquals(AppSansFontFamily, Typography.labelSmall.fontFamily)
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

    @Test
    fun `modal sheet back press clears field focus first and dismisses on the next press`() {
        assertSheetBackPresses(dismissible = true, expectedDismissals = 1)
    }

    @Test
    fun `non-dismissible modal sheet back press clears focus but never dismisses`() {
        assertSheetBackPresses(dismissible = false, expectedDismissals = 0)
    }

    private fun assertSheetBackPresses(dismissible: Boolean, expectedDismissals: Int) {
        var dismissals = 0
        lateinit var dispatcher: OnBackPressedDispatcher
        // Devices are in touch mode; outside it a cleared window refocuses its first field.
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        composeRule.setContent {
            StackTaggerTheme {
                StudioModalSheet(onDismissRequest = { dismissals++ }, dismissible = dismissible) {
                    dispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
                    Text("Sheet body", modifier = Modifier.testTag("sheet_body"))
                    TextField(
                        value = "bag-",
                        onValueChange = {},
                        modifier = Modifier.testTag("sheet_field")
                    )
                }
            }
        }

        composeRule.onNodeWithTag("sheet_field").requestFocus().assertIsFocused()
        composeRule.runOnUiThread { dispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sheet_field").assertIsNotFocused()
        assertEquals(0, dismissals)

        composeRule.runOnUiThread { dispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertEquals(expectedDismissals, dismissals)
    }
}
