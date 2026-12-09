package me.azraftaohid.stacktagger

import android.app.Application

/** Builds the one [AppContainer] for the process. */
class StackTaggerApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
