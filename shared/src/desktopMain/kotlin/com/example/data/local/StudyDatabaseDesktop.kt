package com.example.data.local

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import kotlinx.coroutines.Dispatchers

fun createDesktopStudyDatabase(dbFile: File): StudyDatabase {
  dbFile.parentFile?.mkdirs()
  return Room.databaseBuilder<StudyDatabase>(name = dbFile.absolutePath)
    .setDriver(BundledSQLiteDriver())
    .setQueryCoroutineContext(Dispatchers.IO)
    .addMigrations(*StudyDatabase.DEFAULT_MIGRATIONS)
    .addCallback(StudyDatabase.DEFAULT_CALLBACK)
    .build()
}
