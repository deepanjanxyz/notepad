package com.deepanjanxyz.notepad.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.deepanjanxyz.notepad.domain.model.AppSettings
import com.deepanjanxyz.notepad.domain.model.ThemeMode
import com.deepanjanxyz.notepad.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * DataStore-backed implementation of [SettingsRepository].
 *
 * The preference keys are preserved from the legacy SharedPreferences
 * implementation so that values already written by older builds are picked up
 * unchanged.
 */
class SettingsRepositoryImpl(
    private val dataStore: DataStore<Preferences>
) : SettingsRepository {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("pref_theme")
        val GRID_LAYOUT = booleanPreferencesKey("pref_grid_layout")
        val LOCK_ENABLED = booleanPreferencesKey("pref_lock")
        val AUTO_BACKUP = booleanPreferencesKey("pref_auto_backup")
        val LABEL_APPEARANCE_ENABLED = booleanPreferencesKey("pref_label_appearance_enabled")
        val MIXED_CHECKLIST_ENABLED = booleanPreferencesKey("pref_mixed_checklist_enabled")
        val SORT_OPTION = stringPreferencesKey("pref_sort_option")
        val CUSTOM_ORDER = stringPreferencesKey("pref_custom_order")
    }

    override val settings: Flow<AppSettings> = dataStore.data
        .catch { throwable ->
            // A corrupt or unreadable file should fall back to defaults rather
            // than crash the app; genuine errors are rethrown.
            if (throwable is IOException) emit(emptyPreferences()) else throw throwable
        }
        .map { preferences ->
            val rawOrder = preferences[Keys.CUSTOM_ORDER].orEmpty()
            val parsedOrder = if (rawOrder.isBlank()) {
                emptyList()
            } else {
                rawOrder.split(",").mapNotNull { it.trim().toLongOrNull() }.distinct()
            }
            AppSettings(
                themeMode = preferences[Keys.THEME_MODE] ?: ThemeMode.SYSTEM,
                isGridLayout = preferences[Keys.GRID_LAYOUT] ?: true,
                lockEnabled = preferences[Keys.LOCK_ENABLED] ?: false,
                autoBackup = preferences[Keys.AUTO_BACKUP] ?: false,
                labelAppearanceEnabled = preferences[Keys.LABEL_APPEARANCE_ENABLED] ?: false,
                mixedChecklistEnabled = preferences[Keys.MIXED_CHECKLIST_ENABLED] ?: false,
                sortOption = preferences[Keys.SORT_OPTION] ?: "LAST_MODIFIED",
                customOrder = parsedOrder
            )
        }

    override suspend fun setThemeMode(themeMode: String) {
        dataStore.edit { preferences -> preferences[Keys.THEME_MODE] = themeMode }
    }

    override suspend fun setGridLayout(isGridLayout: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.GRID_LAYOUT] = isGridLayout }
    }

    override suspend fun setLockEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.LOCK_ENABLED] = enabled }
    }

    override suspend fun setAutoBackup(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.AUTO_BACKUP] = enabled }
    }

    override suspend fun setLabelAppearanceEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.LABEL_APPEARANCE_ENABLED] = enabled }
    }

    override suspend fun setMixedChecklistEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.MIXED_CHECKLIST_ENABLED] = enabled }
    }

    override suspend fun setSortOption(sortOption: String) {
        dataStore.edit { preferences -> preferences[Keys.SORT_OPTION] = sortOption }
    }

    override suspend fun setCustomOrder(order: List<Long>) {
        dataStore.edit { preferences ->
            preferences[Keys.CUSTOM_ORDER] = order.distinct().joinToString(",")
        }
    }

    override suspend fun setCustomOrderAndSort(order: List<Long>, sortOption: String) {
        dataStore.edit { preferences ->
            preferences[Keys.CUSTOM_ORDER] = order.distinct().joinToString(",")
            preferences[Keys.SORT_OPTION] = sortOption
        }
    }
}
