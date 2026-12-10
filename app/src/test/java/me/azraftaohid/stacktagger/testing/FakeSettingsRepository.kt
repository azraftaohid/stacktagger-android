package me.azraftaohid.stacktagger.testing

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import me.azraftaohid.stacktagger.domain.SettingsRepository
import me.azraftaohid.stacktagger.domain.model.AppSettings

/** In-memory [SettingsRepository] for ViewModel tests; counts each [update]. */
class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    override val settings: StateFlow<AppSettings> = state
    var updateCount = 0
        private set

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        updateCount++
        state.value = transform(state.value)
    }
}
