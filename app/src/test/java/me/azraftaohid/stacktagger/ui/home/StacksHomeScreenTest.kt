package me.azraftaohid.stacktagger.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.platform.app.InstrumentationRegistry
import me.azraftaohid.stacktagger.domain.model.BackupProgress
import me.azraftaohid.stacktagger.domain.model.StackSummary
import me.azraftaohid.stacktagger.testing.FakeAppBackupManager
import me.azraftaohid.stacktagger.testing.ShowMessageEffect
import me.azraftaohid.stacktagger.testing.TestSnackbar
import me.azraftaohid.stacktagger.ui.components.SNACKBAR_TEST_TAG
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
class StacksHomeScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** The snackbar [setHome] gives the screen, if any. */
    private var snackbar: TestSnackbar? = null

    @Test
    fun `empty state shows create and restore CTAs and no FAB or demo action without demo`() {
        var opened = 0
        var imports = 0
        setHome(
            stacks = emptyList(),
            onOpenNewStackDialog = { opened++ },
            onImportBackup = { imports++ }
        )

        composeRule.onNodeWithText("No Stacks Yet").assertIsDisplayed()
        composeRule.onNodeWithTag("home_topbar_divider").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_new_stack").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_empty_create_demo").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_empty_choose_photos").performClick()
        assertEquals(1, opened)
        composeRule.onNodeWithText("Restore from Backup").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_empty_import_backup").performClick()
        assertEquals(1, imports)
        assertEquals(1, opened)
    }

    @Test
    fun `populated state shows cards, FAB and deletes through the card menu`() {
        val deleted = mutableListOf<String>()
        val opened = mutableListOf<String>()
        setHome(
            stacks = listOf(summary("s1", "Shelf A"), summary("s2", "Shelf B", imageCount = 5)),
            onDeleteStack = { deleted += it },
            onOpenStack = { opened += it }
        )

        composeRule.onNodeWithText("2 stacks").assertIsDisplayed()
        composeRule.onNodeWithText("6 photos").assertIsDisplayed()
        composeRule.onNodeWithText("6 tags").assertIsDisplayed()
        composeRule.onNodeWithText("2 stacks · Offline").assertDoesNotExist()
        composeRule.onNodeWithTag("home_topbar_divider").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_new_stack").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_empty_import_backup").assertDoesNotExist()
        composeRule.onNodeWithTag("stack_card_s2").assertIsDisplayed()
        composeRule.onNodeWithText("+2").assertIsDisplayed()
        composeRule.onNodeWithTag("delete_stack_s1").assertDoesNotExist()

        composeRule.onNodeWithTag("stack_menu_s1").performClick()
        composeRule.onNodeWithTag("delete_stack_s1").performClick()
        assertEquals(listOf("s1"), deleted)

        composeRule.onNodeWithTag("stack_card_s2").performClick()
        assertEquals(listOf("s2"), opened)
    }

    @Test
    fun `snackbar sits above the FAB and leaves it tappable`() {
        var opened = 0
        snackbar = TestSnackbar(message = { "Deleted Shelf B" })
        setHome(stacks = listOf(summary("s1", "Shelf A")), onOpenNewStackDialog = { opened++ })

        val snackbarBounds = composeRule.onNodeWithTag(SNACKBAR_TEST_TAG)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val fab = composeRule.onNodeWithTag("fab_new_stack").getUnclippedBoundsInRoot()
        assertTrue("snackbar $snackbarBounds overlaps FAB $fab", snackbarBounds.bottom <= fab.top)

        composeRule.onNodeWithTag("fab_new_stack").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun `card keeps frosted menu in cover corner well separated from footer tag badge`() {
        setHome(stacks = listOf(summary("s1", "Shelf A")))

        val inCard = hasAnyAncestor(hasTestTag("stack_card_s1"))
        val card = composeRule.onNodeWithTag("stack_card_s1").getUnclippedBoundsInRoot()
        val menu = composeRule.onNodeWithTag("stack_menu_s1").getUnclippedBoundsInRoot()
        val photos = composeRule.onNode(hasText("1 photo") and inCard, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val tags = composeRule.onNode(hasText("3 tags") and inCard, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

        // The 184dp full-bleed cover sits between the top-right menu and the footer tag badge.
        val menuToTagsGap = tags.top - menu.bottom
        assertTrue("menu-to-tags gap $menuToTagsGap is under 120dp", menuToTagsGap >= 120.dp)
        // Photo chip sits over the bottom of the collage, above the footer's tag badge.
        assertTrue("photo chip must sit above footer tag badge", photos.bottom < tags.top)
        // Footer gives substantial breathing room rather than a thin strip.
        val footerHeight = card.bottom - photos.bottom
        assertTrue("footer area $footerHeight is too thin", footerHeight >= 64.dp)
    }

    @Test
    @Config(qualifiers = "w900dp-h891dp")
    fun `stack cards stay within the 680dp reading width on wide screens`() {
        setHome(stacks = listOf(summary("s1", "Shelf A")))

        val width = composeRule.onNodeWithTag("stack_card_s1").getUnclippedBoundsInRoot().width
        // 680dp list minus 16dp side padding on each side; a reversed modifier order fills 900dp.
        assertTrue("card width $width exceeds 680dp", width <= 680.dp)
        assertTrue("card width $width did not fill the capped list", width >= 640.dp)
    }

    @Test
    fun `new stack sheet previews the sequence and passes the draft to the picker`() {
        var picked: Triple<String, String, Int>? = null
        composeRule.setContent {
            StackTaggerTheme {
                CreateStackDialog(
                    demoAvailable = false,
                    onDismiss = {},
                    onPickFromGallery = { name, prefix, start ->
                        picked =
                            Triple(name, prefix, start)
                    },
                    onCreateWithDemoImages = {}
                )
            }
        }

        composeRule.onNodeWithText("bag-01").assertExists()
        composeRule.onNodeWithTag("input_new_stack_prefix").performTextReplacement("box-")
        composeRule.onNodeWithTag("input_new_stack_start").performTextReplacement("7")
        composeRule.onNodeWithText("box-07").assertExists()
        composeRule.onNodeWithText("box-09").assertExists()

        composeRule.onNodeWithTag("prefix_chip_4").performScrollTo().performClick()
        composeRule.onNodeWithText("08").assertExists()
        composeRule.onNodeWithTag("btn_dialog_create_demo_stack").assertDoesNotExist()

        composeRule.onNodeWithTag("btn_pick_gallery_images").performClick()
        assertEquals(Triple("", "", 7), picked)
    }

    @Test
    fun `new stack sheet focuses the stack name field on open`() {
        // Devices open sheets in touch mode; outside it the window re-seeds focus on attach.
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        composeRule.setContent {
            StackTaggerTheme {
                CreateStackDialog(
                    demoAvailable = false,
                    onDismiss = {},
                    onPickFromGallery = { _, _, _ -> },
                    onCreateWithDemoImages = {}
                )
            }
        }

        val nameField = composeRule.onNodeWithTag("input_new_stack_name")
        nameField.assertIsNotFocused()
        // Robolectric never focuses the sheet's dialog window, so grant it as a device would.
        val sheetRoot = nameField.fetchSemanticsNode().root as ViewRootForTest
        composeRule.runOnUiThread { sheetRoot.view.dispatchWindowFocusChanged(true) }

        nameField.assertIsFocused()
    }

    @Test
    fun `restore confirmation shows the backup and offers only restore or cancel`() {
        var confirms = 0
        var dismisses = 0
        composeRule.setContent {
            StackTaggerTheme {
                HomeRestoreConfirmDialog(
                    summary = FakeAppBackupManager.SUMMARY,
                    onConfirm = { confirms++ },
                    onDismiss = { dismisses++ }
                )
            }
        }

        composeRule.onNodeWithTag("dialog_confirm_home_restore").assertIsDisplayed()
        composeRule.onNodeWithText("Restore backup?").assertIsDisplayed()
        composeRule.onNodeWithTag("backup_summary").assertIsDisplayed()
        composeRule.onNodeWithTag("radio_import_mode_merge").assertDoesNotExist()
        composeRule.onNodeWithTag("radio_import_mode_replace").assertDoesNotExist()
        composeRule.onNodeWithTag("text_replace_all_warning").assertDoesNotExist()

        composeRule.onNodeWithTag("btn_confirm_home_restore").assert(hasText("Restore"))
            .performClick()
        composeRule.onNodeWithTag("btn_cancel_home_restore").assert(hasText("Cancel"))
            .performClick()
        assertEquals(1, confirms)
        assertEquals(1, dismisses)
    }

    @Test
    fun `restore dialogs follow the restore state`() {
        var state by mutableStateOf<HomeRestoreState>(HomeRestoreState.Idle)
        var cancels = 0
        composeRule.setContent {
            StackTaggerTheme {
                HomeRestoreDialogs(
                    state = state,
                    onConfirmRestore = {},
                    onDismissRestore = {},
                    onCancelTransfer = { cancels++ }
                )
            }
        }

        composeRule.onNodeWithTag("dialog_backup_progress").assertDoesNotExist()
        state = HomeRestoreState.Inspecting
        composeRule.onNodeWithText("Checking Backup").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_cancel_backup").performClick()
        assertEquals(1, cancels)

        state = HomeRestoreState.AwaitingConfirmation("content://b", FakeAppBackupManager.SUMMARY)
        composeRule.onNodeWithTag("dialog_backup_progress").assertDoesNotExist()
        composeRule.onNodeWithTag("dialog_confirm_home_restore").assertIsDisplayed()

        state = HomeRestoreState.Restoring(BackupProgress("Restoring photos…", 2, 5))
        composeRule.onNodeWithTag("dialog_confirm_home_restore").assertDoesNotExist()
        composeRule.onNodeWithText("Restoring Backup").assertIsDisplayed()
        composeRule.onNodeWithText("2 / 5").assertIsDisplayed()

        state = HomeRestoreState.Idle
        composeRule.onNodeWithTag("dialog_backup_progress").assertDoesNotExist()
    }

    private fun setHome(
        stacks: List<StackSummary>,
        onOpenNewStackDialog: () -> Unit = {},
        onDeleteStack: (String) -> Unit = {},
        onOpenStack: (String) -> Unit = {},
        onImportBackup: () -> Unit = {}
    ) {
        val snackbar = snackbar
        composeRule.setContent {
            snackbar?.ShowMessageEffect()
            StackTaggerTheme {
                StacksHomeScreen(
                    stacks = stacks,
                    demoAvailable = false,
                    onOpenStack = onOpenStack,
                    onOpenNewStackDialog = onOpenNewStackDialog,
                    onCreateDemoStack = {},
                    onDeleteStack = onDeleteStack,
                    onOpenSettings = {},
                    onImportBackup = onImportBackup,
                    snackbarHostState = snackbar?.hostState
                )
            }
        }
    }

    private fun summary(id: String, name: String, imageCount: Int = 1) = StackSummary(
        id = id,
        name = name,
        createdAt = 0L,
        imageCount = imageCount,
        tagCount = 3,
        coverImagePaths = List(minOf(imageCount, StackSummary.MAX_COVER_IMAGES)) {
            "/missing/$id-$it.jpg"
        }
    )
}
