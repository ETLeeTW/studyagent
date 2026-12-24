package com.example.data.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.StudyPlannerApplication
import com.example.domain.WeeklyRecapCalculator
import com.example.ui.ROUTE_ANALYTICS
import com.example.util.StudyFormatters
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

class WeeklyRecapWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val app = applicationContext as? StudyPlannerApplication ?: return Result.success()
    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(
          applicationContext,
          Manifest.permission.POST_NOTIFICATIONS,
        ) != PackageManager.PERMISSION_GRANTED
    ) {
      return Result.success()
    }

    val prefs = app.repository.getPreferencesSnapshot()
    val sessions = app.repository.allPomodoroSessions.first()
    val tasks = app.repository.activeTasks.first()
    val recap =
      WeeklyRecapCalculator.computeForRollingWeek(
        allSessions = sessions,
        tasks = tasks,
        dailyGoalMinutes = prefs.dailyFocusGoalMinutes,
        weeklyGoalMinutes = prefs.weeklyFocusGoalMinutes,
      )
    if (recap.totalFocusSeconds <= 0 && recap.completedTasksCount <= 0) {
      return Result.success()
    }

    ensureChannel(applicationContext)
    val intent =
      Intent(applicationContext, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(MainActivity.EXTRA_INITIAL_TAB, ROUTE_ANALYTICS)
      }
    val pendingIntent =
      PendingIntent.getActivity(
        applicationContext,
        9041,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(applicationContext, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_timer_notification)
        .setContentTitle("本週學習回顧已生成")
        .setContentText(
          "本週累計專注 ${StudyFormatters.formatDurationSeconds(recap.totalFocusSeconds)}，完成 ${recap.completedTasksCount} 項任務 · 點擊查看與分享圖卡"
        )
        .setStyle(NotificationCompat.BigTextStyle().bigText(recap.headline))
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    val nm =
      applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    nm?.notify(NOTIFICATION_ID, notification)
    return Result.success()
  }

  companion object {
    const val CHANNEL_ID = "weekly_recap_channel"
    private const val NOTIFICATION_ID = 9041

    fun ensureChannel(context: Context) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val channel =
          NotificationChannel(
            CHANNEL_ID,
            "每週學習回顧通知",
            NotificationManager.IMPORTANCE_DEFAULT,
          ).apply {
            description = "每週日晚間提醒查看與匯出本週學習回顧摘要"
          }
        nm?.createNotificationChannel(channel)
      }
    }
  }
}

object WeeklyRecapScheduler {
  private const val WORK_NAME = "study_planner_sunday_weekly_recap"

  fun computeDelayToNextSundayEveningMillis(nowMillis: Long = System.currentTimeMillis()): Long {
    val target =
      Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY)
        set(Calendar.HOUR_OF_DAY, 20)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    if (target.timeInMillis <= nowMillis) {
      target.add(Calendar.WEEK_OF_YEAR, 1)
    }
    return (target.timeInMillis - nowMillis).coerceAtLeast(60_000L)
  }

  fun scheduleWeeklySundayRecap(context: Context) {
    val initialDelay = computeDelayToNextSundayEveningMillis()
    val request =
      PeriodicWorkRequestBuilder<WeeklyRecapWorker>(7, TimeUnit.DAYS)
        .setInitialDelay(initialDelay, TimeUnit.MILLISECONDS)
        .build()
    runCatching {
      WorkManager.getInstance(context)
        .enqueueUniquePeriodicWork(
          WORK_NAME,
          ExistingPeriodicWorkPolicy.KEEP,
          request,
        )
    }
  }
}
