package me.azraftaohid.stacktagger

import android.content.Context
import me.azraftaohid.stacktagger.data.RoomStackRepository
import me.azraftaohid.stacktagger.data.db.StackDatabase
import me.azraftaohid.stacktagger.data.demo.DemoContent
import me.azraftaohid.stacktagger.data.export.AndroidStackExporter
import me.azraftaohid.stacktagger.data.export.TagBitmapRenderer
import me.azraftaohid.stacktagger.data.files.ImageFileStore
import me.azraftaohid.stacktagger.data.settings.DataStoreSettingsRepository
import me.azraftaohid.stacktagger.domain.SettingsRepository
import me.azraftaohid.stacktagger.domain.StackExporter
import me.azraftaohid.stacktagger.domain.StackRepository

/** The app's long-lived objects, built once by [StackTaggerApp]. Wiring only. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val fileStore = ImageFileStore(appContext)

    val settingsRepository: SettingsRepository = DataStoreSettingsRepository.create(appContext)

    val stackRepository: StackRepository = RoomStackRepository(
        stackDao = StackDatabase.getInstance(appContext).stackDao(),
        fileStore = fileStore,
        settingsRepository = settingsRepository,
        context = appContext
    )

    val stackExporter: StackExporter = AndroidStackExporter(
        context = appContext,
        settingsRepository = settingsRepository,
        fileStore = fileStore,
        renderer = TagBitmapRenderer(appContext, fileStore)
    )

    /** True only in debug builds, where sample stacks and photos can be generated. */
    val demoAvailable: Boolean = DemoContent.isAvailable
}
