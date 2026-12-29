package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import java.io.File

@Volatile private var androidPrefsDataStore: DataStore<Preferences>? = null

fun getAndroidPreferencesDataStore(context: Context): DataStore<Preferences> {
  val appContext = context.applicationContext
  return androidPrefsDataStore
    ?: synchronized(SyncPreferencesRepository::class.java) {
      androidPrefsDataStore
        ?: PreferenceDataStoreFactory.create(
            produceFile = {
              File(appContext.filesDir, "datastore/study_planner_prefs.preferences_pb").apply {
                parentFile?.mkdirs()
              }
            }
          )
          .also { androidPrefsDataStore = it }
    }
}

fun SyncPreferencesRepository(context: Context): SyncPreferencesRepository =
  SyncPreferencesRepository(getAndroidPreferencesDataStore(context))
