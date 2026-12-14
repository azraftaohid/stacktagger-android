package me.azraftaohid.stacktagger.ui.components

import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * A destination's snackbar host, for its own `Scaffold(snackbarHost = …)` so the snackbar sits
 * above that screen's bottom bar or FAB instead of over them. A user can swipe the snackbar away
 * sideways. Renders nothing when [hostState] is null, which is how a destination that is not
 * the current back stack entry stays silent during a navigation transition.
 */
@Composable
fun StudioSnackbarHost(hostState: SnackbarHostState?, modifier: Modifier = Modifier) {
    if (hostState == null) return
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        // A fresh swipe state per message, so a swiped-away snackbar's offset never carries over.
        key(data) {
            val dismissState = rememberSwipeToDismissBoxState()
            LaunchedEffect(dismissState.currentValue) {
                if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) data.dismiss()
            }
            SwipeToDismissBox(state = dismissState, backgroundContent = {}) {
                Snackbar(snackbarData = data, modifier = Modifier.testTag(SNACKBAR_TEST_TAG))
            }
        }
    }
}

/** Test tag of the snackbar that [StudioSnackbarHost] shows. */
const val SNACKBAR_TEST_TAG = "studio_snackbar"
