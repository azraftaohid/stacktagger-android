package me.azraftaohid.stacktagger.ui.navigation

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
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
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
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
 * The app's navigation graph and its one snackbar host. It owns the Photo Picker and backup
 * document launchers, so a pick result is delivered even when the process died while the picker
 * was open: the new-stack result goes to the `home` destination's [StacksHomeViewModel], which
 * restores its draft from its `SavedStateHandle`, the append result goes to the restored
 * workspace destination's [WorkspaceViewModel], which takes its stack from the route argument,
 * and a picked backup document goes to the destination that started the pick: `home`
 * ([StacksHomeViewModel]) for the onboarding restore from the empty library, `settings`
 * ([SettingsViewModel]) for backup export and import. After process death the restored back
 * stack recreates that destination, which takes the document waiting here; only the current
 * destination is composed when a result arrives, so no other destination can consume it.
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
    val showMessage: (String) -> Unit = { message ->
        messageScope.launch { snackbarHostState.showSnackbar(message) }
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

    // Each destination's own Scaffold owns the system-bar insets, so the root applies none
    // (applying them here too stacked a second navigation-bar inset on every screen). The
    // snackbar is the root's only inset-aware content: it clears the navigation bar itself.
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        },
        contentWindowInsets = WindowInsets(0)
    ) { rootPadding ->
        // Zero: the root has no bars and no content insets.
        NavHost(
            navController = navController,
            startDestination = StackTaggerRoutes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(rootPadding)
        ) {
            composable(StackTaggerRoutes.HOME) {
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
                    showMessage = showMessage
                )
            }
            composable(
                route = StackTaggerRoutes.WORKSPACE,
                arguments = listOf(
                    navArgument(StackTaggerRoutes.STACK_ID_ARG) { type = NavType.StringType }
                )
            ) {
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
                    showMessage = showMessage
                )
            }
            composable(StackTaggerRoutes.SETTINGS) {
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
                    showMessage = showMessage
                )
            }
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
