package com.example.data.calendar

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.StudyPlannerApplication
import java.util.concurrent.TimeUnit

class CalendarSyncWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val app = applicationContext as? StudyPlannerApplication ?: return Result.failure()
    val syncResult = app.repository.syncWithLocalCalendar()
    return if (syncResult.isError) Result.success() else Result.success()
  }

  companion object {
    private const val PERIODIC_WORK_NAME = "study_planner_periodic_calendar_sync"
    private const val ONE_TIME_WORK_NAME = "study_planner_one_time_calendar_sync"

    fun schedulePeriodicSync(context: Context, intervalHours: Int) {
      val safeHours = intervalHours.coerceAtLeast(1).toLong()
      val request =
        PeriodicWorkRequestBuilder<CalendarSyncWorker>(safeHours, TimeUnit.HOURS).build()
      WorkManager.getInstance(context)
        .enqueueUniquePeriodicWork(
          PERIODIC_WORK_NAME,
          ExistingPeriodicWorkPolicy.UPDATE,
          request,
        )
    }

    fun cancelPeriodicSync(context: Context) {
      WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME)
    }

    fun enqueueOneTimeSync(context: Context) {
      val request = OneTimeWorkRequestBuilder<CalendarSyncWorker>().build()
      WorkManager.getInstance(context)
        .enqueueUniqueWork(ONE_TIME_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }
  }
}
