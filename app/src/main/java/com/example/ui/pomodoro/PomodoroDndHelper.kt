package com.example.ui.pomodoro

import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences

/**
 * Automates Android Do Not Disturb (Interruption Filter) during active Pomodoro focus sessions
 * when the user enables the DND toggle and has granted notification policy access.
 *
 * Prior filter state is stored in [SharedPreferences] so pause, reset, break, or finish restores
 * the exact user filter without leaving DND stuck on.
 */
object PomodoroDndHelper {
  private const val PREFS_NAME = "pomodoro_dnd_state"
  private const val KEY_MANAGED_ACTIVE = "managed_active"
  private const val KEY_PREVIOUS_FILTER = "previous_filter"

  fun hasPolicyAccess(context: Context): Boolean =
    runCatching {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      nm?.isNotificationPolicyAccessGranted == true
    }.getOrDefault(false)

  fun enableFocusDnd(context: Context): Boolean {
    val nm =
      context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
    if (!runCatching { nm.isNotificationPolicyAccessGranted }.getOrDefault(false)) {
      return false
    }
    return runCatching {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      if (!prefs.getBoolean(KEY_MANAGED_ACTIVE, false)) {
        val currentFilter = nm.currentInterruptionFilter
        prefs
          .edit()
          .putBoolean(KEY_MANAGED_ACTIVE, true)
          .putInt(KEY_PREVIOUS_FILTER, currentFilter)
          .apply()
      }
      if (nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_PRIORITY) {
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
      }
      true
    }.getOrDefault(false)
  }

  fun restoreDndIfNeeded(context: Context): Boolean {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    if (!prefs.getBoolean(KEY_MANAGED_ACTIVE, false)) return false

    val previousFilter =
      prefs.getInt(KEY_PREVIOUS_FILTER, NotificationManager.INTERRUPTION_FILTER_ALL)
    prefs.edit().putBoolean(KEY_MANAGED_ACTIVE, false).apply()

    val nm =
      context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
    if (!runCatching { nm.isNotificationPolicyAccessGranted }.getOrDefault(false)) {
      return false
    }
    return runCatching {
      nm.setInterruptionFilter(previousFilter)
      true
    }.getOrDefault(false)
  }
}
