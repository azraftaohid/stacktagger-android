package me.azraftaohid.stacktagger

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import me.azraftaohid.stacktagger.data.RoomStackRepository
import me.azraftaohid.stacktagger.data.backup.ZipAppBackupManager
import me.azraftaohid.stacktagger.data.db.StackDatabase
import me.azraftaohid.stacktagger.data.demo.DemoContent
import me.azraftaohid.stacktagger.data.export.AndroidStackExporter
import me.azraftaohid.stacktagger.data.export.TagBitmapRenderer
import me.azraftaohid.stacktagger.data.files.ImageFileStore
import me.azraftaohid.stacktagger.data.settings.DataStoreSettingsRepository
import me.azraftaohid.stacktagger.domain.AppBackupManager
import me.azraftaohid.stacktagger.domain.SettingsRepository
import me.azraftaohid.stacktagger.domain.StackExporter
import me.azraftaohid.stacktagger.domain.StackRepository
import me.azraftaohid.stacktagger.ui.home.StacksHomeViewModel
import me.azraftaohid.stacktagger.ui.settings.SettingsViewModel
import me.azraftaohid.stacktagger.ui.workspace.WorkspaceViewModel

/** The app's long-lived objects and ViewModel factories, built once by [StackTaggerApp]. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val fileStore = ImageFileStore(appContext)
    private val stackDao = StackDatabase.getInstance(appContext).stackDao()

    val settingsRepository: SettingsRepository = DataStoreSettingsRepository.create(appContext)

    val stackRepository: StackRepository = RoomStackRepository(
        stackDao = stackDao,
        fileStore = fileStore,
        settingsRepository = settingsRepository
    )

    val stackExporter: StackExporter = AndroidStackExporter(
        context = appContext,
        settingsRepository = settingsRepository,
        fileStore = fileStore,
        renderer = TagBitmapRenderer(fileStore)
    )

    val appBackupManager: AppBackupManager = ZipAppBackupManager(
        context = appContext,
        stackDao = stackDao,
        fileStore = fileStore,
        settingsRepository = settingsRepository,
        appVersion = BuildConfig.VERSION_NAME
    )

    /** True only in debug builds, where sample stacks and photos can be generated. */
    val demoAvailable: Boolean = DemoContent.isAvailable

    val stacksHomeViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
        initializer {
            StacksHomeViewModel(
                savedStateHandle = createSavedStateHandle(),
                repository = stackRepository,
                backupManager = appBackupManager,
                demoAvailable = demoAvailable
            )
        }
    }

    val workspaceViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
        initializer {
            WorkspaceViewModel(
                savedStateHandle = createSavedStateHandle(),
                repository = stackRepository,
                exporter = stackExporter,
                settingsRepository = settingsRepository,
                demoAvailable = demoAvailable
            )
        }
    }

    val settingsViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
        initializer {
            SettingsViewModel(
                repository = settingsRepository,
                backupManager = appBackupManager,
                versionName = BuildConfig.VERSION_NAME
            )
        }
    }
}
