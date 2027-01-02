package com.deepanjanxyz.notepad.domain.usecase.settings

import com.deepanjanxyz.notepad.domain.repository.SettingsRepository

/** Persists changes to individual settings. */
class SaveSettingsUseCase(
    private val settingsRepository: SettingsRepository
) {
    suspend fun setThemeMode(themeMode: String) = settingsRepository.setThemeMode(themeMode)

    suspend fun setGridLayout(isGridLayout: Boolean) = settingsRepository.setGridLayout(isGridLayout)

    suspend fun setLockEnabled(enabled: Boolean) = settingsRepository.setLockEnabled(enabled)

    suspend fun setAutoBackup(enabled: Boolean) = settingsRepository.setAutoBackup(enabled)

    suspend fun setLabelAppearanceEnabled(enabled: Boolean) =
        settingsRepository.setLabelAppearanceEnabled(enabled)

    suspend fun setMixedChecklistEnabled(enabled: Boolean) =
        settingsRepository.setMixedChecklistEnabled(enabled)

    suspend fun setSortOption(sortOption: String) = settingsRepository.setSortOption(sortOption)

    suspend fun setCustomOrder(order: List<Long>) = settingsRepository.setCustomOrder(order)

    suspend fun setCustomOrderAndSort(order: List<Long>, sortOption: String) =
        settingsRepository.setCustomOrderAndSort(order, sortOption)
}
