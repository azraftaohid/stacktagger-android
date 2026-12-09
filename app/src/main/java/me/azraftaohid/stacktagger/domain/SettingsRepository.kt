package me.azraftaohid.stacktagger.domain

import kotlinx.coroutines.flow.Flow
import me.azraftaohid.stacktagger.domain.model.AppSettings

interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun update(transform: (AppSettings) -> AppSettings)
}
