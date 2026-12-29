package com.example.platform

import java.util.UUID

actual fun platformCurrentTimeMillis(): Long = System.currentTimeMillis()

actual fun platformRandomUuid(): String = UUID.randomUUID().toString()
