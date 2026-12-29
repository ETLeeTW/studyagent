package com.example.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.MainActivity
import com.example.StudyPlannerApplication
import com.example.data.local.StudyDatabase
import com.example.data.local.getInstance
import com.example.data.preferences.SyncPreferencesRepository
import com.example.data.repository.StudyRepository
import com.example.ui.pomodoro.PomodoroTimerStateStore
import com.example.util.StudyFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val WIDGET_TASK_ID_KEY = ActionParameters.Key<Long>("task_id")

object StudyPlannerWidgetUpdater {
  private val updateScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  @Volatile private var pendingJob: Job? = null

  fun requestUpdate(context: Context) {
    val appContext = context.applicationContext
    synchronized(this) {
      pendingJob?.cancel()
      pendingJob =
        updateScope.launch {
          delay(250L)
          runCatching { StudyPlannerWidget().updateAll(appContext) }
        }
    }
  }
}

class CompleteTaskWidgetAction : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    val taskId = parameters[WIDGET_TASK_ID_KEY] ?: return
    val app = context.applicationContext as? StudyPlannerApplication
    if (app != null) {
      withContext(Dispatchers.IO) {
        app.repository.toggleTaskCompletedAndSpawnNext(taskId, true)
      }
    } else {
      withContext(Dispatchers.IO) {
        StudyDatabase.getInstance(context).studyTaskDao()
          .markCompleted(taskId, true, System.currentTimeMillis())
      }
    }
    runCatching { StudyPlannerWidget().updateAll(context.applicationContext) }
    TimetableWidgetUpdater.requestUpdate(context.applicationContext)
  }
}

class TogglePomodoroWidgetAction : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    val app = context.applicationContext as? StudyPlannerApplication
    if (app != null) {
      app.pomodoroController.awaitInitialRestore()
      withContext(Dispatchers.Main.immediate) {
        app.pomodoroController.startOrPause()
      }
      app.pomodoroController.flushPersistence()
    }
    runCatching { StudyPlannerWidget().updateAll(context.applicationContext) }
  }
}

data class WidgetTaskPreview(
  val taskId: Long,
  val title: String,
  val courseName: String,
  val priorityLabel: String,
)

data class StudyWidgetSnapshot(
  val todayFocusMinutes: Int,
  val dailyGoalMinutes: Int,
  val pendingTasks: List<WidgetTaskPreview>,
  val totalPendingCount: Int,
  val timerIsRunning: Boolean = false,
  val timerIsPaused: Boolean = false,
  val timerRemainingSeconds: Int = 25 * 60,
)

internal fun buildLaunchScheduleIntent(context: Context): Intent =
  Intent(context, MainActivity::class.java).apply {
    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    data = Uri.parse("studyplanner://widget/schedule")
    putExtra(MainActivity.EXTRA_INITIAL_TAB, "schedule")
  }

internal fun buildLaunchPomodoroIntent(
  context: Context,
  taskId: Long? = null,
): Intent =
  Intent(context, MainActivity::class.java).apply {
    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    val safeId = taskId?.takeIf { it > 0L }
    data = Uri.parse("studyplanner://widget/pomodoro/${safeId ?: 0L}")
    putExtra(MainActivity.EXTRA_INITIAL_TAB, "pomodoro")
    if (safeId != null) {
      putExtra(MainActivity.EXTRA_POMODORO_TASK_ID, safeId)
    }
  }

internal suspend fun loadStudyWidgetSnapshot(context: Context): StudyWidgetSnapshot {
  return runCatching {
    val db = StudyDatabase.getInstance(context)
    val prefs = SyncPreferencesRepository(context).getSnapshot()
    val todayKey = StudyRepository.todayDateKey()
    val allTasks = db.studyTaskDao().getActiveTasksOnce()
    val pending = allTasks.filter { !it.isCompleted }.sortedBy { it.dueTimeMillis }
    val todayFocusSec =
      db.pomodoroSessionDao()
        .getTodayFocusSessions(todayKey)
        .sumOf { it.effectiveActualSeconds() }
    val timerResolved =
      PomodoroTimerStateStore(context)
        .readSnapshot()
        ?.resolve(SystemClock.elapsedRealtime(), System.currentTimeMillis())
        ?.snapshot
    StudyWidgetSnapshot(
      todayFocusMinutes = todayFocusSec / 60,
      dailyGoalMinutes = prefs.dailyFocusGoalMinutes.coerceAtLeast(10),
      pendingTasks =
        pending.take(3).map { task ->
          WidgetTaskPreview(
            taskId = task.id,
            title = task.title,
            courseName = task.courseName,
            priorityLabel = task.priority.label,
          )
        },
      totalPendingCount = pending.size,
      timerIsRunning = timerResolved?.isRunning == true,
      timerIsPaused = timerResolved != null && !timerResolved.isRunning && timerResolved.elapsedSeconds > 0,
      timerRemainingSeconds = timerResolved?.remainingSeconds ?: (prefs.pomodoroFocusMinutes * 60),
    )
  }.getOrElse {
    StudyWidgetSnapshot(
      todayFocusMinutes = 0,
      dailyGoalMinutes = 90,
      pendingTasks = emptyList(),
      totalPendingCount = 0,
    )
  }
}

class StudyPlannerWidget : GlanceAppWidget() {

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val snapshot = withContext(Dispatchers.IO) { loadStudyWidgetSnapshot(context) }
    provideContent {
      GlanceTheme {
        StudyPlannerWidgetContent(context = context, snapshot = snapshot)
      }
    }
  }
}

@Composable
private fun StudyPlannerWidgetContent(
  context: Context,
  snapshot: StudyWidgetSnapshot,
) {
  val openScheduleIntent = buildLaunchScheduleIntent(context)
  val progress = (snapshot.todayFocusMinutes.toFloat() / snapshot.dailyGoalMinutes).coerceIn(0f, 1f)
  val timerLabel =
    when {
      snapshot.timerIsRunning ->
        "暫停 ${StudyFormatters.formatTimerRemaining(snapshot.timerRemainingSeconds)}"
      snapshot.timerIsPaused ->
        "繼續 ${StudyFormatters.formatTimerRemaining(snapshot.timerRemainingSeconds)}"
      else -> "開始專注"
    }

  Column(
    modifier =
      GlanceModifier.fillMaxSize()
        .background(GlanceTheme.colors.surface)
        .cornerRadius(24.dp)
        .padding(14.dp)
        .clickable(actionStartActivity(openScheduleIntent)),
  ) {
    Row(
      modifier = GlanceModifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = GlanceModifier.defaultWeight()) {
        Text(
          text = "學程規劃",
          style =
            TextStyle(
              color = GlanceTheme.colors.onSurface,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
            ),
        )
        Text(
          text = "今日專注 ${snapshot.todayFocusMinutes}/${snapshot.dailyGoalMinutes} 分",
          style =
            TextStyle(
              color = GlanceTheme.colors.onSurfaceVariant,
              fontSize = 11.sp,
            ),
        )
      }
      Spacer(modifier = GlanceModifier.width(8.dp))
      Box(
        modifier =
          GlanceModifier.background(
            if (snapshot.timerIsRunning) GlanceTheme.colors.tertiaryContainer
            else GlanceTheme.colors.primaryContainer
          )
            .cornerRadius(16.dp)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .clickable(actionRunCallback<TogglePomodoroWidgetAction>()),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = timerLabel,
          style =
            TextStyle(
              color =
                if (snapshot.timerIsRunning) GlanceTheme.colors.onTertiaryContainer
                else GlanceTheme.colors.onPrimaryContainer,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
            ),
        )
      }
    }

    Spacer(modifier = GlanceModifier.height(6.dp))

    LinearProgressIndicator(
      progress = progress,
      modifier = GlanceModifier.fillMaxWidth().height(6.dp),
      color = GlanceTheme.colors.primary,
      backgroundColor = GlanceTheme.colors.surfaceVariant,
    )

    Spacer(modifier = GlanceModifier.height(8.dp))

    if (snapshot.pendingTasks.isEmpty()) {
      Text(
        text = "目前沒有待辦任務，點擊開始專注或新增排程。",
        style =
          TextStyle(
            color = GlanceTheme.colors.onSurfaceVariant,
            fontSize = 12.sp,
          ),
      )
    } else {
      snapshot.pendingTasks.forEach { task ->
        val taskFocusIntent = buildLaunchPomodoroIntent(context, taskId = task.taskId)
        Row(
          modifier =
            GlanceModifier.fillMaxWidth()
              .cornerRadius(10.dp)
              .padding(vertical = 3.dp, horizontal = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              GlanceModifier.size(28.dp)
                .background(GlanceTheme.colors.secondaryContainer)
                .cornerRadius(8.dp)
                .clickable(
                  actionRunCallback<CompleteTaskWidgetAction>(
                    actionParametersOf(WIDGET_TASK_ID_KEY to task.taskId)
                  )
                ),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "✓",
              style =
                TextStyle(
                  color = GlanceTheme.colors.onSecondaryContainer,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                ),
            )
          }
          Spacer(modifier = GlanceModifier.width(8.dp))
          Row(
            modifier =
              GlanceModifier.defaultWeight()
                .clickable(actionStartActivity(taskFocusIntent)),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "[${task.priorityLabel}]",
              style =
                TextStyle(
                  color = GlanceTheme.colors.primary,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(modifier = GlanceModifier.width(5.dp))
            Text(
              text = task.title,
              maxLines = 1,
              style =
                TextStyle(
                  color = GlanceTheme.colors.onSurface,
                  fontSize = 12.sp,
                ),
              modifier = GlanceModifier.defaultWeight(),
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
              text = "專注",
              style =
                TextStyle(
                  color = GlanceTheme.colors.primary,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                ),
            )
          }
        }
      }
      if (snapshot.totalPendingCount > snapshot.pendingTasks.size) {
        Text(
          text = "還有 ${snapshot.totalPendingCount - snapshot.pendingTasks.size} 項待辦…",
          style =
            TextStyle(
              color = GlanceTheme.colors.onSurfaceVariant,
              fontSize = 10.sp,
            ),
          modifier = GlanceModifier.padding(top = 2.dp),
        )
      }
    }
  }
}

class StudyPlannerWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = StudyPlannerWidget()
}
