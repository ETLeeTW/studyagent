package com.example.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import java.io.File

fun createDesktopPreferencesDataStore(prefsFile: File): DataStore<Preferences> {
  prefsFile.parentFile?.mkdirs()
  return PreferenceDataStoreFactory.create(produceFile = { prefsFile })
}

fun createDesktopPreferencesRepository(prefsFile: File): SyncPreferencesRepository =
  SyncPreferencesRepository(createDesktopPreferencesDataStore(prefsFile))
