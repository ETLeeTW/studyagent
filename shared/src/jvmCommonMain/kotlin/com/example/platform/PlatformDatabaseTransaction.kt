package com.example.platform

import com.example.data.local.StudyDatabase

interface PlatformTransactionRunner {
  suspend fun <R> run(block: suspend () -> R): R
}

expect fun StudyDatabase.createTransactionRunner(): PlatformTransactionRunner

suspend fun <R> StudyDatabase.runStudyTransaction(block: suspend () -> R): R =
  createTransactionRunner().run(block)
