package me.azraftaohid.stacktagger.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.azraftaohid.stacktagger.domain.SettingsRepository
import me.azraftaohid.stacktagger.domain.model.AppSettings

/**
 * The `settings` destination. Every change is written straight to [repository]; the photo
 * metadata choice is read at export time and the import size at the next import.
 * [versionName] is the installed build's version, shown in the screen's footer.
 */
class SettingsViewModel(private val repository: SettingsRepository, val versionName: String) :
    ViewModel() {
    /** The stored settings, or null until they have been read once. */
    val settings: StateFlow<AppSettings?> = repository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = null
    )

    val maxImportDimensionOptions: List<Int> = AppSettings.MAX_IMPORT_DIMENSION_OPTIONS

    fun setKeepPhotoMetadata(keep: Boolean) {
        viewModelScope.launch {
            repository.update { it.copy(keepPhotoMetadata = keep) }
        }
    }

    /** Ignores a value that is not one of [maxImportDimensionOptions]. */
    fun setMaxImportDimension(dimension: Int) {
        if (dimension !in maxImportDimensionOptions) return
        viewModelScope.launch {
            repository.update { it.copy(maxImportDimension = dimension) }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
