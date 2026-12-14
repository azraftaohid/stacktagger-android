package me.azraftaohid.stacktagger.testing

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/** A screen's snackbar state, and the message to show on it while [message] is non-null. */
class TestSnackbar(
    val hostState: SnackbarHostState = SnackbarHostState(),
    val message: () -> String? = { null }
)

/** Shows [TestSnackbar.message] until dismissed, so a test can measure the visible snackbar. */
@Composable
fun TestSnackbar.ShowMessageEffect() {
    val text = message() ?: return
    LaunchedEffect(text) {
        hostState.showSnackbar(text, duration = SnackbarDuration.Indefinite)
    }
}
