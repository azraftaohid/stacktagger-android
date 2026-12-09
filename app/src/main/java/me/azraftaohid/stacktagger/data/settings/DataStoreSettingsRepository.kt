package me.azraftaohid.stacktagger.data.settings

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import me.azraftaohid.stacktagger.domain.SettingsRepository
import me.azraftaohid.stacktagger.domain.model.AppSettings

/** All [AppSettings] in one Preferences DataStore file. Create one instance per process. */
class DataStoreSettingsRepository(private val dataStore: DataStore<Preferences>) :
    SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data
        .catch { e ->
            if (e is IOException) {
                Log.w(TAG, "Could not read settings; using defaults", e)
                emit(emptyPreferences())
            } else {
                throw e
            }
        }
        .map { it.toAppSettings() }

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.updateData { current ->
            val updated = transform(current.toAppSettings())
            current.toMutablePreferences().apply {
                this[KEEP_PHOTO_METADATA] = updated.keepPhotoMetadata
                this[MAX_IMPORT_DIMENSION] = validDimension(updated.maxImportDimension)
            }
        }
    }

    companion object {
        private const val TAG = "SettingsRepository"
        private const val FILE_NAME = "app_settings"
        private val KEEP_PHOTO_METADATA = booleanPreferencesKey("keep_photo_metadata")
        private val MAX_IMPORT_DIMENSION = intPreferencesKey("max_import_dimension")

        /** Builds the app's settings store; call once, from `AppContainer`. */
        fun create(context: Context): DataStoreSettingsRepository {
            val appContext = context.applicationContext
            return DataStoreSettingsRepository(
                PreferenceDataStoreFactory.create {
                    appContext.preferencesDataStoreFile(FILE_NAME)
                }
            )
        }

        private fun Preferences.toAppSettings() = AppSettings(
            keepPhotoMetadata = this[KEEP_PHOTO_METADATA] ?: false,
            maxImportDimension = validDimension(
                this[MAX_IMPORT_DIMENSION] ?: AppSettings.DEFAULT_MAX_IMPORT_DIMENSION
            )
        )

        private fun validDimension(value: Int): Int =
            if (value in AppSettings.MAX_IMPORT_DIMENSION_OPTIONS) {
                value
            } else {
                AppSettings.DEFAULT_MAX_IMPORT_DIMENSION
            }
    }
}
