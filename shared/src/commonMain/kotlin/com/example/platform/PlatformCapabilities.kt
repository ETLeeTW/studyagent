package com.example.platform

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf

@Immutable
data class PlatformCapabilities(
  val isDesktop: Boolean = false,
  val supportsDeviceCalendarSync: Boolean = true,
  val supportsSystemDnd: Boolean = true,
  val supportsScreenOrientationLock: Boolean = true,
  val supportsDynamicColor: Boolean = true,
  val supportsAutoBackupFolder: Boolean = true,
  val supportsLiveUpdates: Boolean = true,
  val supportsWindowAlwaysOnTop: Boolean = false,
  val supportsCloseToTray: Boolean = false,
  val supportsDesktopNotifications: Boolean = false,
  val supportsNotificationPermissionPrompt: Boolean = true,
  val supportsKeepScreenOn: Boolean = true,
) {
  companion object {
    val Android = PlatformCapabilities()

    val Desktop =
      PlatformCapabilities(
        isDesktop = true,
        supportsDeviceCalendarSync = false,
        supportsSystemDnd = false,
        supportsScreenOrientationLock = false,
        supportsDynamicColor = false,
        supportsAutoBackupFolder = false,
        supportsLiveUpdates = false,
        supportsWindowAlwaysOnTop = true,
        supportsCloseToTray = true,
        supportsDesktopNotifications = true,
        supportsNotificationPermissionPrompt = false,
        supportsKeepScreenOn = false,
      )
  }
}

val LocalPlatformCapabilities = compositionLocalOf { PlatformCapabilities.Android }
