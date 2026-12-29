package com.example.platform

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import com.example.data.local.StudyDatabase

actual fun StudyDatabase.createTransactionRunner(): PlatformTransactionRunner =
  object : PlatformTransactionRunner {
    override suspend fun <R> run(block: suspend () -> R): R =
      useWriterConnection { transactor ->
        transactor.immediateTransaction {
          block()
        }
      }
  }
