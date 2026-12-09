package com.deepanjanxyz.notepad.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsRepositoryImplTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun labelAppearanceDefaultsToOffAndPersistsChanges() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val settingsDirectory = temporaryFolder.newFolder("settings")
            val dataStore = PreferenceDataStoreFactory.create(scope = scope) {
                settingsDirectory.resolve("settings.preferences_pb")
            }
            val repository = SettingsRepositoryImpl(dataStore)

            assertFalse(repository.settings.first().labelAppearanceEnabled)
            repository.setLabelAppearanceEnabled(true)
            assertTrue(repository.settings.first().labelAppearanceEnabled)
        } finally {
            scope.cancel()
        }
    }
}
