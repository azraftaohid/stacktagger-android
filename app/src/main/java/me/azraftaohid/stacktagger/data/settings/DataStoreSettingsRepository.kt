package me.azraftaohid.stacktagger.data.settings

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import me.azraftaohid.stacktagger.domain.SettingsRepository
import me.azraftaohid.stacktagger.domain.model.AppSettings

/** The one DataStore per process for the settings file (the delegate caches it). */
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    "app_settings"
)

/** All [AppSettings] in one Preferences DataStore file. */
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
        private val KEEP_PHOTO_METADATA = booleanPreferencesKey("keep_photo_metadata")
        private val MAX_IMPORT_DIMENSION = intPreferencesKey("max_import_dimension")

        /** Builds a repository on the process-wide settings DataStore. */
        fun create(context: Context): DataStoreSettingsRepository =
            DataStoreSettingsRepository(context.applicationContext.settingsDataStore)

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
