package me.azraftaohid.stacktagger.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import java.time.Instant
import java.util.Locale
import java.util.TimeZone
import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.domain.model.BackupImportMode
import me.azraftaohid.stacktagger.domain.model.BackupProgress
import me.azraftaohid.stacktagger.domain.model.BackupSummary
import me.azraftaohid.stacktagger.ui.components.BackupProgressDialog
import me.azraftaohid.stacktagger.ui.components.formatBackupDate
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
            composeRule.onNodeWithText("BACKUP & TRANSFER").performScrollTo().assertIsDisplayed()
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
        val lastRowBottom = composeRule.onNodeWithTag("btn_import_backup")
            .getUnclippedBoundsInRoot().bottom
        assertTrue(footerTop >= lastRowBottom)
    }

    @Test
    fun `backup rows sit below import resolution and report taps`() {
        var exports = 0
        var imports = 0
        setSettings(onExportBackup = { exports++ }, onImportBackup = { imports++ })

        composeRule.onNodeWithTag("btn_export_backup")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
            .assert(hasText("Export app backup"))
            .assert(
                hasText(
                    "Save settings, stacks, photos (with original EXIF), and tags to a .zip file."
                )
            )
            .performClick()
        composeRule.onNodeWithTag("btn_import_backup")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
            .assert(hasText("Import app backup"))
            .assert(hasText("Merge into current data or replace everything from a .zip backup."))
            .performClick()

        assertEquals(1, exports)
        assertEquals(1, imports)
        val sizeBottom = composeRule.onNodeWithTag("radio_import_size_4096")
            .getUnclippedBoundsInRoot().bottom
        val exportTop = composeRule.onNodeWithTag("btn_export_backup")
            .getUnclippedBoundsInRoot().top
        assertTrue(exportTop >= sizeBottom)
    }

    @Test
    fun `backup rows are disabled while a transfer runs`() {
        var taps = 0
        setSettings(backupBusy = true, onExportBackup = { taps++ }, onImportBackup = { taps++ })

        listOf("btn_export_backup", "btn_import_backup").forEach { tag ->
            composeRule.onNodeWithTag(tag).performScrollTo().assertIsNotEnabled().performClick()
        }

        assertEquals(0, taps)
    }

    // region dialogs

    @Test
    fun `import confirmation summarizes the backup and defaults to merge`() {
        val confirmed = mutableListOf<BackupImportMode>()
        setConfirmDialog(onConfirm = { confirmed += it })

        composeRule.onNodeWithTag("dialog_confirm_backup_import").assertIsDisplayed()
        composeRule.onNodeWithTag("backup_summary")
            .assert(hasText("2 stacks · 1 photo · 9 tags"))
            .assert(hasText("Keep EXIF on export: On"))
            .assert(hasText("Import cap: 4096 px"))
            .assert(hasText("App version 1.2.3"))
        composeRule.onNodeWithTag("radio_import_mode_merge")
            .assertIsSelected()
            .assert(hasText("Merge with existing data"))
        composeRule.onNodeWithTag("radio_import_mode_replace")
            .assertIsNotSelected()
            .assert(hasText("Replace all app data"))
        composeRule.onNodeWithTag("text_replace_all_warning").assertDoesNotExist()

        composeRule.onNodeWithTag("btn_confirm_backup_import")
            .assert(hasText("Merge Backup"))
            .performClick()

        assertEquals(listOf(BackupImportMode.MERGE), confirmed)
    }

    @Test
    fun `choosing replace all warns and confirms in that mode`() {
        val confirmed = mutableListOf<BackupImportMode>()
        setConfirmDialog(onConfirm = { confirmed += it })

        composeRule.onNodeWithTag("radio_import_mode_replace").performClick()

        composeRule.onNodeWithTag("radio_import_mode_replace").assertIsSelected()
        composeRule.onNodeWithTag("radio_import_mode_merge").assertIsNotSelected()
        composeRule.onNodeWithTag("text_replace_all_warning")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(hasText("permanently deleted", substring = true))
        composeRule.onNodeWithTag("btn_confirm_backup_import")
            .assert(hasText("Replace All"))
            .performClick()
        assertEquals(listOf(BackupImportMode.REPLACE_ALL), confirmed)

        composeRule.onNodeWithTag("radio_import_mode_merge").performScrollTo().performClick()
        composeRule.onNodeWithTag("text_replace_all_warning").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_confirm_backup_import").assert(hasText("Merge Backup"))
    }

    @Test
    fun `cancelling the import confirmation dismisses it`() {
        var dismissed = 0
        val confirmed = mutableListOf<BackupImportMode>()
        setConfirmDialog(onConfirm = { confirmed += it }, onDismiss = { dismissed++ })

        composeRule.onNodeWithTag("btn_cancel_backup_import").performClick()

        assertEquals(1, dismissed)
        assertTrue(confirmed.isEmpty())
    }

    @Test
    fun `backup date uses ASCII digits under an Arabic locale`() {
        val originalLocale = Locale.getDefault()
        val originalZone = TimeZone.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-u-nu-arab"))
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

            assertEquals("2026-12-14 09:30", formatBackupDate(BACKED_UP_AT))
        } finally {
            Locale.setDefault(originalLocale)
            TimeZone.setDefault(originalZone)
        }
    }

    @Test
    fun `progress dialog shows the step and cancels`() {
        var cancels = 0
        composeRule.setContent {
            StackTaggerTheme {
                BackupProgressDialog(
                    title = "Exporting Backup",
                    progress = BackupProgress("Exporting photos…", 3, 8),
                    onCancel = { cancels++ }
                )
            }
        }

        composeRule.onNodeWithTag("dialog_backup_progress").assertIsDisplayed()
        composeRule.onNodeWithText("Exporting Backup").assertIsDisplayed()
        composeRule.onNodeWithText("Exporting photos…").assertIsDisplayed()
        composeRule.onNodeWithText("3 / 8").assertIsDisplayed()
        composeRule.onNodeWithTag("backup_progress_bar")
            .assertRangeInfoEquals(ProgressBarRangeInfo(3f / 8f, 0f..1f))
        composeRule.onNodeWithTag("btn_cancel_backup").assert(hasText("Cancel")).performClick()

        assertEquals(1, cancels)
    }

    @Test
    fun `progress dialog disables cancel once the transfer is committing`() {
        var cancels = 0
        var progress by mutableStateOf(BackupProgress("Restoring photos…", 5, 5))
        composeRule.setContent {
            StackTaggerTheme {
                BackupProgressDialog(
                    title = "Restoring Backup",
                    progress = progress,
                    onCancel = { cancels++ }
                )
            }
        }

        composeRule.onNodeWithTag("btn_cancel_backup").assertIsEnabled()
        progress = BackupProgress("Saving restored data…", 5, 5, cancellable = false)

        composeRule.onNodeWithText("Saving restored data…").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_cancel_backup").assertIsNotEnabled().performClick()
        assertEquals(0, cancels)
    }

    @Test
    fun `progress dialog without a total is indeterminate`() {
        composeRule.setContent {
            StackTaggerTheme {
                BackupProgressDialog(
                    title = "Checking Backup",
                    progress = BackupProgress("Reading backup file…", 0, 0),
                    onCancel = {}
                )
            }
        }

        composeRule.onNodeWithText("Reading backup file…").assertIsDisplayed()
        composeRule.onNodeWithTag("backup_progress_bar")
            .assertRangeInfoEquals(ProgressBarRangeInfo.Indeterminate)
        composeRule.onNodeWithText("0 / 0").assertDoesNotExist()
    }

    @Test
    fun `transfer dialogs follow the backup state`() {
        var state by mutableStateOf<BackupTransferState>(BackupTransferState.Idle)
        composeRule.setContent {
            StackTaggerTheme {
                BackupTransferDialogs(
                    state = state,
                    onConfirmImport = {},
                    onDismissImport = {},
                    onCancelTransfer = {}
                )
            }
        }

        composeRule.onNodeWithTag("dialog_backup_progress").assertDoesNotExist()
        state = BackupTransferState.Inspecting
        composeRule.onNodeWithText("Checking Backup").assertIsDisplayed()
        state = BackupTransferState.ConfirmImport("content://backup.zip", SUMMARY)
        composeRule.onNodeWithTag("dialog_confirm_backup_import").assertIsDisplayed()
        composeRule.onNodeWithTag("dialog_backup_progress").assertDoesNotExist()
        state = BackupTransferState.Importing(BackupProgress("Restoring photos…", 1, 2))
        composeRule.onNodeWithText("Restoring Backup").assertIsDisplayed()
        state = BackupTransferState.Exporting(BackupProgress("Exporting photos…", 1, 2))
        composeRule.onNodeWithText("Exporting Backup").assertIsDisplayed()
        state = BackupTransferState.Idle
        composeRule.onNodeWithTag("dialog_backup_progress").assertDoesNotExist()
    }

    private fun setConfirmDialog(
        onConfirm: (BackupImportMode) -> Unit = {},
        onDismiss: () -> Unit = {}
    ) {
        composeRule.setContent {
            StackTaggerTheme {
                BackupImportConfirmDialog(
                    summary = SUMMARY,
                    onConfirm = onConfirm,
                    onDismiss = onDismiss
                )
            }
        }
    }

    // endregion

    private fun setSettings(
        onKeepPhotoMetadataChange: (Boolean) -> Unit = {},
        onMaxImportDimensionChange: (Int) -> Unit = {},
        backupBusy: Boolean = false,
        onExportBackup: () -> Unit = {},
        onImportBackup: () -> Unit = {}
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
                    onBack = {},
                    backupBusy = backupBusy,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup
                )
            }
        }
    }

    private companion object {
        const val VERSION_NAME = "9.9.9-test"
        val BACKED_UP_AT = Instant.parse("2026-12-14T09:30:00Z").toEpochMilli()
        val SUMMARY = BackupSummary(
            formatVersion = 1,
            appVersion = "1.2.3",
            exportedAtMillis = BACKED_UP_AT,
            stackCount = 2,
            photoCount = 1,
            tagCount = 9,
            settings = AppSettings(keepPhotoMetadata = true, maxImportDimension = 4096)
        )
    }
}
