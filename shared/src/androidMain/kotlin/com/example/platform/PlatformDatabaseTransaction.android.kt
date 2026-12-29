package com.example.platform

import androidx.room.withTransaction
import com.example.data.local.StudyDatabase

actual fun StudyDatabase.createTransactionRunner(): PlatformTransactionRunner =
  object : PlatformTransactionRunner {
    override suspend fun <R> run(block: suspend () -> R): R = withTransaction(block)
  }
