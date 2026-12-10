package me.azraftaohid.stacktagger.ui.navigation

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

/** String routes of the app's destinations. */
private object StackTaggerRoutes {
    const val HOME = "home"
    const val STACK_ID_ARG = "stackId"
    const val WORKSPACE = "workspace/{$STACK_ID_ARG}"

    fun workspace(stackId: String): String = "workspace/$stackId"
}

/**
 * The app's navigation graph. It owns the Photo Picker launchers, so a pick result is delivered
 * even when the activity was recreated while the picker was open.
 *
 * Transitional (MIGRATION 4.1): both destinations render content supplied by the caller, which
 * binds them to the legacy `StackViewModel`. [legacyOpenedStackId] is the stack that ViewModel
 * opened by itself (a new or sample stack); Home follows it to the workspace.
 */
@Composable
fun StackTaggerNavHost(
    onCreateStackPhotosPicked: (List<Uri>) -> Unit,
    onAppendPhotosPicked: (List<Uri>) -> Unit,
    homeContent: @Composable (
        onOpenStack: (stackId: String) -> Unit,
        onPickPhotosForNewStack: () -> Unit
    ) -> Unit,
    workspaceContent: @Composable (
        stackId: String,
        onBack: () -> Unit,
        onPickPhotosToAppend: () -> Unit
    ) -> Unit,
    legacyOpenedStackId: String?,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    val newStackPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) onCreateStackPhotosPicked(uris)
    }
    val appendPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) onAppendPhotosPicked(uris)
    }

    LaunchedEffect(legacyOpenedStackId) {
        if (legacyOpenedStackId != null &&
            navController.currentDestination?.route == StackTaggerRoutes.HOME
        ) {
            navController.navigate(StackTaggerRoutes.workspace(legacyOpenedStackId)) {
                launchSingleTop = true
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = StackTaggerRoutes.HOME,
        modifier = modifier
    ) {
        composable(StackTaggerRoutes.HOME) {
            homeContent(
                { stackId ->
                    navController.navigate(StackTaggerRoutes.workspace(stackId)) {
                        launchSingleTop = true
                    }
                },
                { newStackPicker.launch(imageOnlyRequest()) }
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
                    { appendPicker.launch(imageOnlyRequest()) }
                )
            }
        }
    }
}

private fun imageOnlyRequest() =
    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
