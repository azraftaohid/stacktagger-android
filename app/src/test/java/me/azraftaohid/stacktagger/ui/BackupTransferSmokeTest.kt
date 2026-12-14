package me.azraftaohid.stacktagger.ui

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.storage.StorageManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.azraftaohid.stacktagger.MainActivity
import me.azraftaohid.stacktagger.StackTaggerApp
import me.azraftaohid.stacktagger.data.db.StackDatabase
import me.azraftaohid.stacktagger.domain.model.AppSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowStorageManager

/**
 * End-to-end backup on the real app (Room, photo files, DataStore and the ZIP manager): export
 * through the "create document" picker, merge the backup back in next to a newer local stack,
 * then replace everything with it and check the restored stack's photos, tags and counter;
 * and the onboarding restore from the empty Home, which stays on Home throughout.
 * Only the platform's free-space query is shadowed (see [InternalVolumeStorageManager]).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [InternalVolumeStorageManager::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BackupTransferSmokeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    /**
     * The database and settings store outlive one Robolectric test, so leave them as the next
     * test expects: no stacks, no photo files, default settings.
     */
    @After
    fun tearDown() = runBlocking {
        val app = app()
        StackDatabase.getInstance(app).stackDao().deleteAllStacks()
        File(app.filesDir, "stacks").deleteRecursively()
        app.container.settingsRepository.update { AppSettings() }
    }

    @Test
    fun `export, merge import, then replace all restores the backed-up stack`() {
        // 1. A stack of two photos, tagged bag-01 and bag-02 on the shared counter.
        clickTag("btn_empty_choose_photos")
        clickTag("btn_pick_gallery_images")
        returnPickedPhotos(sourceJpeg("a.jpg"), sourceJpeg("b.jpg"))
        waitForTag("filmstrip_image_2")
        tapCanvasCenter()
        waitForTag("tag_item_bag-01")
        clickTag("filmstrip_image_2")
        waitForTagGone("tag_item_bag-01")
        tapCanvasCenter()
        waitForTag("tag_item_bag-02")
        composeRule.onNodeWithTag("next_tag_preview_chip").assertTextEquals("bag-03")
        val originalStackId = stackIds().single()
        clickTag("btn_workspace_back")

        // 2. Settings to back up: metadata on, 4096 px.
        openSettings()
        clickTag("switch_keep_photo_metadata")
        clickTag("radio_import_size_4096")
        waitForSettings(AppSettings(keepPhotoMetadata = true, maxImportDimension = 4096))

        // 3. Export through the "create document" picker.
        val backupFile = File(composeRule.activity.cacheDir, "backup-test.zip")
        clickTag("btn_export_backup")
        returnDocument(Intent.ACTION_CREATE_DOCUMENT, Uri.fromFile(backupFile))
        waitForText("Backup exported: 1 stack, 2 photos, 2 tags.")
        waitForTagGone("dialog_backup_progress")
        assertTrue(backupFile.length() > 0)

        // 4. Change the settings and add a second, local-only stack.
        clickTag("switch_keep_photo_metadata")
        clickTag("radio_import_size_2048")
        waitForSettings(AppSettings(keepPhotoMetadata = false, maxImportDimension = 2048))
        clickTag("btn_settings_back")
        clickTag("fab_new_stack")
        clickTag("btn_pick_gallery_images")
        returnPickedPhotos(sourceJpeg("c.jpg"))
        waitForTag("filmstrip_image_1")
        waitUntil { stackIds().size == 2 }
        val localStackId = stackIds().single { it != originalStackId }
        clickTag("btn_workspace_back")

        // 5-6. Import with Merge, the preselected mode.
        importBackup(backupFile)
        composeRule.onNodeWithTag("backup_summary").assert(hasText("1 stack · 2 photos · 2 tags"))
        composeRule.onNodeWithTag("radio_import_mode_merge").assertIsSelected()
        clickTag("btn_confirm_backup_import")
        waitForText("Backup merged: added 1 stack, 2 photos, 2 tags.")

        // 7. Settings come back from the backup; the merged copy is a third, new stack.
        waitForSettings(AppSettings(keepPhotoMetadata = true, maxImportDimension = 4096))
        composeRule.onNodeWithTag("switch_keep_photo_metadata").performScrollTo().assertIsOn()
        composeRule.onNodeWithTag("radio_import_size_4096").performScrollTo().assertIsSelected()
        val afterMerge = stackIds()
        assertEquals(3, afterMerge.size)
        assertTrue(originalStackId in afterMerge && localStackId in afterMerge)
        clickTag("btn_settings_back")
        waitForTag("stack_card_$originalStackId")

        // 8. Import the same file again, replacing everything.
        importBackup(backupFile)
        clickTag("radio_import_mode_replace")
        waitForTag("text_replace_all_warning")
        clickTag("btn_confirm_backup_import")
        waitForText("Backup restored: 1 stack, 2 photos, 2 tags.")

        // 9. Only the restored stack remains, under a new ID, with its photos, tags and counter.
        val restoredStackId = stackIds().single()
        assertFalse(restoredStackId in afterMerge)
        clickTag("btn_settings_back")
        waitForTag("stack_card_$restoredStackId")
        assertEquals(1, nodeCount(tagPrefix("stack_card_")))
        clickTag("stack_card_$restoredStackId")
        waitForTag("filmstrip_image_2")
        waitForTag("tag_item_bag-01")
        composeRule.onNodeWithTag("next_tag_preview_chip").assertTextEquals("bag-03")
        clickTag("filmstrip_image_2")
        waitForTag("tag_item_bag-02")
        waitForTagGone("tag_item_bag-01")
    }

    @Test
    fun `empty home restores a backup in place, after a cancelled first attempt`() {
        // 1. A backup of one stack whose two photos share the counter (bag-01, bag-02), then an
        //    empty library again.
        val originalStackId = createTaggedStack()
        val backupFile = File(composeRule.activity.cacheDir, "onboarding-backup.zip")
        val exported = runBlocking {
            app().container.appBackupManager.exportBackup(Uri.fromFile(backupFile).toString()) {}
        }
        assertTrue("export failed: $exported", backupFile.length() > 0)
        clearLibrary()
        waitForTag("btn_empty_import_backup")

        // 2. Cancelling the confirmation leaves the empty Home as it was.
        pickBackupFromEmptyHome(backupFile)
        waitForTag("dialog_confirm_home_restore")
        assertOnHome()
        composeRule.onNodeWithTag("backup_summary").assert(hasText("1 stack · 2 photos · 2 tags"))
        assertEquals(0, nodeCount(exactTag("radio_import_mode_merge")))
        assertEquals(0, nodeCount(exactTag("radio_import_mode_replace")))
        clickTag("btn_cancel_home_restore")
        waitForTagGone("dialog_confirm_home_restore")
        assertOnHome()
        composeRule.onNodeWithTag("btn_empty_import_backup").assertIsDisplayed()
        assertTrue(stackIds().isEmpty())

        // 3. Picking it again and confirming restores it on Home.
        pickBackupFromEmptyHome(backupFile)
        waitForTag("dialog_confirm_home_restore")
        clickTag("btn_confirm_home_restore")
        waitForText("Backup restored: 1 stack, 2 photos, 2 tags.")
        waitForTagGone("dialog_backup_progress")
        assertOnHome()

        // 4. The restored stack's card is on Home at once, under a new ID, with its counts.
        val restoredStackId = stackIds().single()
        assertFalse(restoredStackId == originalStackId)
        val card = "stack_card_$restoredStackId"
        waitForTag(card)
        val inCard = hasAnyAncestor(hasTestTag(card))
        composeRule.onNode(hasText("2 photos") and inCard, useUnmergedTree = true).assertExists()
        composeRule.onNode(hasText("2 tags") and inCard, useUnmergedTree = true).assertExists()
        assertEquals(0, nodeCount(exactTag("btn_empty_import_backup")))

        // 5. Its photos, tags and shared counter came back intact.
        clickTag(card)
        waitForTag("filmstrip_image_2")
        waitForTag("tag_item_bag-01")
        composeRule.onNodeWithTag("next_tag_preview_chip").assertTextEquals("bag-03")
        clickTag("filmstrip_image_2")
        waitForTag("tag_item_bag-02")
        waitForTagGone("tag_item_bag-01")
    }

    @Test
    fun `an invalid file picked from the empty home keeps the user on the empty home`() {
        val notABackup = File(composeRule.activity.cacheDir, "not-a-backup.zip").apply {
            writeText("not a zip")
        }
        waitForTag("btn_empty_import_backup")

        pickBackupFromEmptyHome(notABackup)

        waitForText("This file is not a valid StackTagger backup.")
        waitForTagGone("dialog_backup_progress")
        assertOnHome()
        assertEquals(0, nodeCount(exactTag("dialog_confirm_home_restore")))
        composeRule.onNodeWithTag("btn_empty_import_backup").assertIsDisplayed()
        assertTrue(stackIds().isEmpty())
    }

    /** Builds a two-photo stack tagged bag-01 and bag-02 and returns to Home; returns its ID. */
    private fun createTaggedStack(): String {
        clickTag("btn_empty_choose_photos")
        clickTag("btn_pick_gallery_images")
        returnPickedPhotos(sourceJpeg("a.jpg"), sourceJpeg("b.jpg"))
        waitForTag("filmstrip_image_2")
        tapCanvasCenter()
        waitForTag("tag_item_bag-01")
        clickTag("filmstrip_image_2")
        waitForTagGone("tag_item_bag-01")
        tapCanvasCenter()
        waitForTag("tag_item_bag-02")
        val stackId = stackIds().single()
        clickTag("btn_workspace_back")
        waitForTag("stack_card_$stackId")
        return stackId
    }

    /** Empties the library the way [tearDown] does; Home observes Room, so it turns empty. */
    private fun clearLibrary() = runBlocking {
        StackDatabase.getInstance(app()).stackDao().deleteAllStacks()
        File(app().filesDir, "stacks").deleteRecursively()
    }

    private fun pickBackupFromEmptyHome(file: File) {
        clickTag("btn_empty_import_backup")
        returnDocument(Intent.ACTION_OPEN_DOCUMENT, Uri.fromFile(file))
    }

    /** Home's settings button is on screen and no Settings control is. */
    private fun assertOnHome() {
        assertTrue(nodeCount(exactTag("btn_open_settings")) > 0)
        assertEquals(0, nodeCount(exactTag("btn_settings_back")))
        assertEquals(0, nodeCount(exactTag("btn_import_backup")))
    }

    private fun openSettings() {
        clickTag("btn_open_settings")
        waitForTag("btn_import_backup")
    }

    private fun importBackup(backupFile: File) {
        openSettings()
        clickTag("btn_import_backup")
        returnDocument(Intent.ACTION_OPEN_DOCUMENT, Uri.fromFile(backupFile))
        waitForTag("dialog_confirm_backup_import")
    }

    private fun returnPickedPhotos(vararg uris: Uri) {
        val activity = shadowOf(composeRule.activity)
        val request = checkNotNull(activity.nextStartedActivityForResult) { "Picker not opened" }
        val clip = ClipData.newRawUri(null, uris.first())
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        val result = Intent().apply { clipData = clip }
        composeRule.runOnUiThread {
            activity.receiveResult(request.intent, Activity.RESULT_OK, result)
        }
    }

    /** Answers the document picker opened with [action] by choosing [uri]. */
    private fun returnDocument(action: String, uri: Uri) {
        val activity = shadowOf(composeRule.activity)
        val request = checkNotNull(activity.nextStartedActivityForResult) { "Picker not opened" }
        assertEquals(action, request.intent.action)
        composeRule.runOnUiThread {
            activity.receiveResult(request.intent, Activity.RESULT_OK, Intent().setData(uri))
        }
    }

    private fun sourceJpeg(name: String): Uri {
        val dir = File(composeRule.activity.cacheDir, "picked").apply { mkdirs() }
        val file = File(dir, name)
        val bitmap = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.GRAY)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Uri.fromFile(file)
    }

    private fun app() = composeRule.activity.application as StackTaggerApp

    private fun stackIds(): List<String> =
        runBlocking { StackDatabase.getInstance(app()).stackDao().getAllStackIds() }

    private fun waitForSettings(expected: AppSettings) = waitUntil {
        runBlocking { app().container.settingsRepository.settings.first() } == expected
    }

    /** Clicks through semantics, so a snackbar over the node cannot take the touch. */
    private fun clickTag(tag: String) {
        waitForTag(tag)
        composeRule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun tapCanvasCenter() {
        composeRule.onNodeWithTag("tagging_canvas_box").performTouchInput { click(center) }
    }

    private fun waitUntil(condition: () -> Boolean) =
        composeRule.waitUntil(TIMEOUT_MILLIS, condition)

    private fun waitForTag(tag: String) = waitUntil { nodeCount(exactTag(tag)) > 0 }

    private fun waitForTagGone(tag: String) = waitUntil { nodeCount(exactTag(tag)) == 0 }

    private fun waitForText(text: String) = waitUntil {
        nodeCount(
            SemanticsMatcher("text $text") { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            }
        ) > 0
    }

    private fun exactTag(tag: String) = SemanticsMatcher("tag $tag") {
        it.config.getOrNull(SemanticsProperties.TestTag) == tag
    }

    private fun tagPrefix(prefix: String) = SemanticsMatcher("tag $prefix*") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true
    }

    private fun nodeCount(matcher: SemanticsMatcher): Int =
        composeRule.onAllNodes(matcher).fetchSemanticsNodes().size

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
    }
}

/**
 * Robolectric's storage service is a stub: it lists no volumes (so the real `getUuidForPath`
 * fails on Robolectric's temporary data directory) and reports 0 allocatable bytes. Like the
 * platform on a device, map the app's own data directory to the default internal volume, and
 * give that volume ample free space.
 */
@Implements(StorageManager::class)
class InternalVolumeStorageManager : ShadowStorageManager() {
    @Implementation
    fun getUuidForPath(path: File): UUID {
        val dataDir = RuntimeEnvironment.getApplication().dataDir.canonicalPath
        if (!path.canonicalPath.startsWith(dataDir)) {
            throw FileNotFoundException("No storage volume for $path")
        }
        return StorageManager.UUID_DEFAULT
    }

    @Implementation
    fun getAllocatableBytes(storageUuid: UUID): Long =
        if (storageUuid == StorageManager.UUID_DEFAULT) FREE_BYTES else 0L

    private companion object {
        const val FREE_BYTES = 8L * 1024 * 1024 * 1024
    }
}
