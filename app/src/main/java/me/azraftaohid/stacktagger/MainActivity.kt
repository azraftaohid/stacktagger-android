package me.azraftaohid.stacktagger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import me.azraftaohid.stacktagger.ui.navigation.StackTaggerNavHost
import me.azraftaohid.stacktagger.ui.theme.StackTaggerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as StackTaggerApp).container
        setContent {
            StackTaggerTheme {
                StackTaggerNavHost(
                    homeViewModelFactory = container.stacksHomeViewModelFactory,
                    workspaceViewModelFactory = container.workspaceViewModelFactory,
                    settingsViewModelFactory = container.settingsViewModelFactory
                )
            }
        }
    }
}
