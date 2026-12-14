package me.azraftaohid.stacktagger.ui.navigation

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import me.azraftaohid.stacktagger.ui.home.StacksHomeRoute
import me.azraftaohid.stacktagger.ui.home.StacksHomeViewModel
import me.azraftaohid.stacktagger.ui.settings.SettingsRoute
import me.azraftaohid.stacktagger.ui.settings.SettingsViewModel
import me.azraftaohid.stacktagger.ui.workspace.WorkspaceRoute
import me.azraftaohid.stacktagger.ui.workspace.WorkspaceViewModel

/** String routes of the app's destinations. */
private object StackTaggerRoutes {
    const val HOME = "home"
    const val STACK_ID_ARG = WorkspaceViewModel.KEY_STACK_ID
    const val WORKSPACE = "workspace/{$STACK_ID_ARG}"
    const val SETTINGS = "settings"

    fun workspace(stackId: String): String = "workspace/$stackId"
}

/**
 * The app's navigation graph and its one [SnackbarHostState]. Each destination renders the
 * snackbar in its own `Scaffold`, so it sits above that screen's bottom dock or FAB instead of
 * covering them; the state lives here so a message survives navigation (a stack's "Created"
 * message is shown on the workspace it opens). Only the current back stack entry gets the
 * state, so the snackbar is never drawn twice while a transition shows two destinations.
 *
 * It owns the Photo Picker and backup document launchers, so a pick result is delivered even when
 * the process died while the picker was open: the new-stack result goes to the `home` destination's
 * [StacksHomeViewModel], which restores its draft from its `SavedStateHandle`, the append result
 * goes to the restored workspace destination's [WorkspaceViewModel], which takes its stack from the
 * route argument, and a picked backup document goes to the destination that started the pick:
 * `home` ([StacksHomeViewModel]) for the onboarding restore from the empty library, `settings`
 * ([SettingsViewModel]) for backup export and import. After process death the restored back stack
 * recreates that destination, which takes the document waiting here; only the current destination
 * is composed when a result arrives, so no other destination can consume it.
 */
@Composable
fun StackTaggerNavHost(
    homeViewModelFactory: ViewModelProvider.Factory,
    workspaceViewModelFactory: ViewModelProvider.Factory,
    settingsViewModelFactory: ViewModelProvider.Factory,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val messageScope = rememberCoroutineScope()
    val messageJob = remember { arrayOfNulls<Job>(1) }
    // A new message replaces the visible one instead of queueing behind it, so rapid actions
    // (repeated Undo) never leave a backlog of stale snackbars.
    val showMessage: (String) -> Unit = { message ->
        messageJob[0]?.cancel()
        snackbarHostState.currentSnackbarData?.dismiss()
        messageJob[0] = messageScope.launch { snackbarHostState.showSnackbar(message) }
    }
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val snackbarHostStateFor: (NavBackStackEntry) -> SnackbarHostState? = { entry ->
        snackbarHostState.takeIf { entry.id == currentBackStackEntry?.id }
    }

    // After process death a result arrives before the graph is composed, so the picked
    // photos wait here until the destination hands them to its ViewModel.
    var photosForNewStack by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var photosToAppend by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val newStackPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) photosForNewStack = uris.map(Uri::toString)
    }
    val appendPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) photosToAppend = uris.map(Uri::toString)
    }
    // Backup documents wait here the same way until the settings destination takes them.
    var pendingBackupExportUri by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingBackupImportUri by rememberSaveable { mutableStateOf<String?>(null) }
    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(BACKUP_MIME_TYPE)
    ) { uri ->
        if (uri != null) pendingBackupExportUri = uri.toString()
    }
    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pendingBackupImportUri = uri.toString()
    }
    // A device may have no document picker at all; say so instead of crashing.
    val launchDocumentPicker: (launch: () -> Unit) -> Unit = { launch ->
        try {
            launch()
        } catch (ignored: ActivityNotFoundException) {
            showMessage(NO_FILE_PICKER_MESSAGE)
        }
    }
    val openBackupImportPicker: () -> Unit = {
        launchDocumentPicker { backupImportLauncher.launch(BACKUP_OPEN_MIME_TYPES) }
    }

    // Each destination's own Scaffold owns the system-bar insets and its snackbar.
    NavHost(
        navController = navController,
        startDestination = StackTaggerRoutes.HOME,
        modifier = modifier.fillMaxSize()
    ) {
        composable(StackTaggerRoutes.HOME) { entry ->
            val homeViewModel: StacksHomeViewModel = viewModel(factory = homeViewModelFactory)
            LaunchedEffect(photosForNewStack) {
                if (photosForNewStack.isNotEmpty()) {
                    homeViewModel.createStackFromPhotos(photosForNewStack)
                    photosForNewStack = emptyList()
                }
            }
            LaunchedEffect(pendingBackupImportUri) {
                pendingBackupImportUri?.let { uri ->
                    homeViewModel.inspectBackupFrom(uri)
                    pendingBackupImportUri = null
                }
            }
            StacksHomeRoute(
                viewModel = homeViewModel,
                onOpenStack = { stackId ->
                    navController.navigate(StackTaggerRoutes.workspace(stackId)) {
                        launchSingleTop = true
                    }
                },
                onPickPhotosForNewStack = { newStackPicker.launch(imageOnlyRequest()) },
                onOpenSettings = {
                    navController.navigate(StackTaggerRoutes.SETTINGS) {
                        launchSingleTop = true
                    }
                },
                onImportBackup = openBackupImportPicker,
                showMessage = showMessage,
                snackbarHostState = snackbarHostStateFor(entry)
            )
        }
        composable(
            route = StackTaggerRoutes.WORKSPACE,
            arguments = listOf(
                navArgument(StackTaggerRoutes.STACK_ID_ARG) { type = NavType.StringType }
            )
        ) { entry ->
            val workspaceViewModel: WorkspaceViewModel =
                viewModel(factory = workspaceViewModelFactory)
            LaunchedEffect(photosToAppend) {
                if (photosToAppend.isNotEmpty()) {
                    workspaceViewModel.appendPhotos(photosToAppend)
                    photosToAppend = emptyList()
                }
            }
            WorkspaceRoute(
                viewModel = workspaceViewModel,
                onBack = {
                    navController.popBackStack(StackTaggerRoutes.HOME, inclusive = false)
                },
                onPickPhotosToAppend = { appendPicker.launch(imageOnlyRequest()) },
                showMessage = showMessage,
                snackbarHostState = snackbarHostStateFor(entry)
            )
        }
        composable(StackTaggerRoutes.SETTINGS) { entry ->
            val settingsViewModel: SettingsViewModel =
                viewModel(factory = settingsViewModelFactory)
            LaunchedEffect(pendingBackupExportUri) {
                pendingBackupExportUri?.let { uri ->
                    settingsViewModel.exportBackupTo(uri)
                    pendingBackupExportUri = null
                }
            }
            LaunchedEffect(pendingBackupImportUri) {
                pendingBackupImportUri?.let { uri ->
                    settingsViewModel.inspectBackupFrom(uri)
                    pendingBackupImportUri = null
                }
            }
            SettingsRoute(
                viewModel = settingsViewModel,
                onBack = {
                    navController.popBackStack(StackTaggerRoutes.HOME, inclusive = false)
                },
                onPickBackupExportDestination = {
                    launchDocumentPicker {
                        backupExportLauncher.launch(settingsViewModel.suggestedBackupFileName())
                    }
                },
                onPickBackupImportSource = openBackupImportPicker,
                showMessage = showMessage,
                snackbarHostState = snackbarHostStateFor(entry)
            )
        }
    }
}

private const val BACKUP_MIME_TYPE = "application/zip"
private const val NO_FILE_PICKER_MESSAGE = "No app on this device can pick a backup file."

/** Backups are ZIPs, but some providers label them differently; validation decides. */
private val BACKUP_OPEN_MIME_TYPES = arrayOf(
    BACKUP_MIME_TYPE,
    "application/x-zip-compressed",
    "application/octet-stream"
)

private fun imageOnlyRequest() =
    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
