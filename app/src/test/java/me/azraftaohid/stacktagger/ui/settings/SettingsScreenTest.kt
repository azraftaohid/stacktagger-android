package me.azraftaohid.stacktagger.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import java.util.Locale
import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.ui.theme.StackTaggerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class SettingsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `metadata switch toggles and reports each change`() {
        val changes = mutableListOf<Boolean>()
        setSettings(onKeepPhotoMetadataChange = { changes += it })

        composeRule.onNodeWithText("100% Offline").assertDoesNotExist()
        val switch = composeRule.onNodeWithTag("switch_keep_photo_metadata")
        switch.assertIsDisplayed().assertIsOff()
        switch.assert(hasText("Keep photo metadata on export"))

        switch.performClick()
        switch.assertIsOn()
        switch.performClick()
        switch.assertIsOff()
        assertEquals(listOf(true, false), changes)
    }

    @Test
    fun `import size rows show labels and report the chosen size`() {
        val chosen = mutableListOf<Int>()
        setSettings(onMaxImportDimensionChange = { chosen += it })

        val expected = mapOf(
            2048 to "Compact · Smaller storage",
            3072 to "Balanced · Sharp detail & fast export",
            4096 to "Maximum · Best for dense wide shots"
        )
        expected.forEach { (size, description) ->
            composeRule.onNodeWithTag("radio_import_size_$size")
                .performScrollTo()
                .assertIsDisplayed()
                .assert(hasText("$size px"))
                .assert(hasText(description))
        }
        composeRule.onNodeWithTag("radio_import_size_3072")
            .assert(hasText("Default"))
            .assertIsSelected()
        composeRule.onNodeWithTag("radio_import_size_2048").assertIsNotSelected()

        composeRule.onNodeWithTag("radio_import_size_4096").performScrollTo().performClick()
        composeRule.onNodeWithTag("radio_import_size_4096").assertIsSelected()
        composeRule.onNodeWithTag("radio_import_size_3072").assertIsNotSelected()
        composeRule.onNodeWithTag("radio_import_size_2048").performScrollTo().performClick()
        composeRule.onNodeWithTag("radio_import_size_2048").assertIsSelected()
        assertEquals(listOf(4096, 2048), chosen)
    }

    @Test
    fun `section overlines stay ASCII under a Turkish default locale`() {
        val original = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("tr-TR"))
        try {
            setSettings()

            composeRule.onNodeWithText("IMPORT RESOLUTION").assertIsDisplayed()
            composeRule.onNodeWithText("EXPORT & PRIVACY").assertIsDisplayed()
            composeRule.onAllNodesWithText("İ", substring = true).assertCountEquals(0)
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun `footer shows the app name and version below the sections`() {
        setSettings()

        composeRule.onNodeWithTag("text_app_version")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(hasText("StackTagger"))
            .assert(hasText("Version $VERSION_NAME"))
        val footerTop = composeRule.onNodeWithTag("text_app_version")
            .getUnclippedBoundsInRoot().top
        val lastRowBottom = composeRule.onNodeWithTag("radio_import_size_4096")
            .getUnclippedBoundsInRoot().bottom
        assertTrue(footerTop >= lastRowBottom)
    }

    private fun setSettings(
        onKeepPhotoMetadataChange: (Boolean) -> Unit = {},
        onMaxImportDimensionChange: (Int) -> Unit = {}
    ) {
        composeRule.setContent {
            var settings by remember { mutableStateOf(AppSettings()) }
            StackTaggerTheme {
                SettingsScreen(
                    settings = settings,
                    versionName = VERSION_NAME,
                    maxImportDimensionOptions = AppSettings.MAX_IMPORT_DIMENSION_OPTIONS,
                    onKeepPhotoMetadataChange = {
                        onKeepPhotoMetadataChange(it)
                        settings = settings.copy(keepPhotoMetadata = it)
                    },
                    onMaxImportDimensionChange = {
                        onMaxImportDimensionChange(it)
                        settings = settings.copy(maxImportDimension = it)
                    },
                    onBack = {}
                )
            }
        }
    }

    private companion object {
        const val VERSION_NAME = "9.9.9-test"
    }
}
