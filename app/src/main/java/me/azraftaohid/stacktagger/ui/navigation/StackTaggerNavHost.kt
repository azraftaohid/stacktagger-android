package me.azraftaohid.stacktagger.ui.navigation

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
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

/** String routes of the app's destinations. */
private object StackTaggerRoutes {
    const val HOME = "home"
    const val STACK_ID_ARG = "stackId"
    const val WORKSPACE = "workspace/{$STACK_ID_ARG}"

    fun workspace(stackId: String): String = "workspace/$stackId"
}

/**
 * The app's navigation graph and its one snackbar host. It owns the Photo Picker launchers, so
 * a pick result is delivered even when the process died while the picker was open: the
 * new-stack result goes to the `home` destination's [StacksHomeViewModel], which restores its
 * draft from its `SavedStateHandle`.
 *
 * Transitional (MIGRATION 4.2): the workspace destination renders content supplied by the
 * caller, which binds it to the legacy `StackViewModel`.
 */
@Composable
fun StackTaggerNavHost(
    homeViewModelFactory: ViewModelProvider.Factory,
    onAppendPhotosPicked: (List<Uri>) -> Unit,
    workspaceContent: @Composable (
        stackId: String,
        onBack: () -> Unit,
        onPickPhotosToAppend: () -> Unit,
        showMessage: (String) -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val messageScope = rememberCoroutineScope()
    val showMessage: (String) -> Unit = { message ->
        messageScope.launch { snackbarHostState.showSnackbar(message) }
    }

    // After process death the result arrives before the graph is composed, so the picked
    // photos wait here until the home destination hands them to its ViewModel.
    var photosForNewStack by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val newStackPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) photosForNewStack = uris.map(Uri::toString)
    }
    val appendPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) onAppendPhotosPicked(uris)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { rootPadding ->
        NavHost(
            navController = navController,
            startDestination = StackTaggerRoutes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = rootPadding.calculateBottomPadding())
        ) {
            composable(StackTaggerRoutes.HOME) {
                val homeViewModel: StacksHomeViewModel = viewModel(factory = homeViewModelFactory)
                LaunchedEffect(photosForNewStack) {
                    if (photosForNewStack.isNotEmpty()) {
                        homeViewModel.createStackFromPhotos(photosForNewStack)
                        photosForNewStack = emptyList()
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
                    showMessage = showMessage
                )
            }
            composable(
                route = StackTaggerRoutes.WORKSPACE,
                arguments = listOf(
                    navArgument(StackTaggerRoutes.STACK_ID_ARG) { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val stackId = backStackEntry.arguments?.getString(StackTaggerRoutes.STACK_ID_ARG)
                if (stackId != null) {
                    workspaceContent(
                        stackId,
                        { navController.popBackStack(StackTaggerRoutes.HOME, inclusive = false) },
                        { appendPicker.launch(imageOnlyRequest()) },
                        showMessage
                    )
                }
            }
        }
    }
}

private fun imageOnlyRequest() =
    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
