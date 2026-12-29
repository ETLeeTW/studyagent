package com.example.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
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
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.MainActivity
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.StudyDatabase
import com.example.data.local.getInstance
import com.example.data.preferences.SyncPreferencesRepository
import com.example.domain.StudyDigestCalculator
import com.example.util.StudyFormatters
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object TimetableWidgetUpdater {
  private val updateScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  @Volatile private var pendingJob: Job? = null

  fun requestUpdate(context: Context) {
    val appContext = context.applicationContext
    synchronized(this) {
      pendingJob?.cancel()
      pendingJob =
        updateScope.launch {
          delay(250L)
          runCatching { TimetableWidget().updateAll(appContext) }
        }
    }
  }
}

data class TimetableWidgetCourseItem(
  val courseId: Long,
  val courseName: String,
  val classroom: String,
  val timeRange: String,
  val isOngoing: Boolean,
)

data class TimetableWidgetSnapshot(
  val semester: String,
  val dayLabel: String,
  val weekNumber: Int?,
  val courses: List<TimetableWidgetCourseItem>,
  val remainingCount: Int,
)

internal fun buildLaunchTimetableIntent(context: Context): Intent =
  Intent(context, MainActivity::class.java).apply {
    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    data = Uri.parse("studyplanner://widget/timetable")
    putExtra(MainActivity.EXTRA_INITIAL_TAB, "timetable")
  }

internal suspend fun loadTimetableWidgetSnapshot(context: Context): TimetableWidgetSnapshot {
  return runCatching {
    val db = StudyDatabase.getInstance(context)
    val prefs = SyncPreferencesRepository(context).getSnapshot()
    val allCourses = db.courseScheduleDao().getAllCourses()
    val activeSemester =
      allCourses.map { it.semester }.distinct().sortedDescending().firstOrNull()
        ?: prefs.savedSemesters.sortedDescending().firstOrNull()
        ?: "114-2"

    val cal = Calendar.getInstance()
    val isoDay =
      when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
      }
    val nowMinute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val dayCourses =
      allCourses
        .filter { it.semester == activeSemester && it.dayOfWeek == isoDay }
        .sortedBy { it.startMinuteOfDay }
    val upcomingOrOngoing =
      dayCourses.filter { it.endMinuteOfDay > nowMinute }.ifEmpty { dayCourses }

    TimetableWidgetSnapshot(
      semester = activeSemester,
      dayLabel = StudyFormatters.dayOfWeekLabel(isoDay),
      weekNumber = StudyDigestCalculator.computeSemesterWeekNumber(prefs.semesterStartDateMillis),
      courses =
        upcomingOrOngoing.take(3).map { course ->
          course.toWidgetItem(nowMinute)
        },
      remainingCount = (upcomingOrOngoing.size - 3).coerceAtLeast(0),
    )
  }.getOrElse {
    TimetableWidgetSnapshot(
      semester = "114-2",
      dayLabel = "今日",
      weekNumber = null,
      courses = emptyList(),
      remainingCount = 0,
    )
  }
}

private fun CourseScheduleEntity.toWidgetItem(nowMinute: Int): TimetableWidgetCourseItem =
  TimetableWidgetCourseItem(
    courseId = id,
    courseName = courseName,
    classroom = classroom,
    timeRange =
      "${StudyFormatters.formatMinuteOfDay(startMinuteOfDay)}–${StudyFormatters.formatMinuteOfDay(endMinuteOfDay)}",
    isOngoing = nowMinute in startMinuteOfDay until endMinuteOfDay,
  )

class TimetableWidget : GlanceAppWidget() {

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val snapshot = withContext(Dispatchers.IO) { loadTimetableWidgetSnapshot(context) }
    provideContent {
      GlanceTheme {
        TimetableWidgetContent(context = context, snapshot = snapshot)
      }
    }
  }
}

@Composable
private fun TimetableWidgetContent(
  context: Context,
  snapshot: TimetableWidgetSnapshot,
) {
  val openTimetableIntent = buildLaunchTimetableIntent(context)
  val weekText = snapshot.weekNumber?.let { " · 第 $it 週" } ?: ""

  Column(
    modifier =
      GlanceModifier.fillMaxSize()
        .background(GlanceTheme.colors.surface)
        .cornerRadius(24.dp)
        .padding(14.dp)
        .clickable(actionStartActivity(openTimetableIntent)),
  ) {
    Row(
      modifier = GlanceModifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = GlanceModifier.defaultWeight()) {
        Text(
          text = "今日課表 · ${snapshot.dayLabel}",
          style =
            TextStyle(
              color = GlanceTheme.colors.onSurface,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
            ),
        )
        Text(
          text = "${snapshot.semester}$weekText",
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
          GlanceModifier.background(GlanceTheme.colors.secondaryContainer)
            .cornerRadius(14.dp)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "完整課表",
          style =
            TextStyle(
              color = GlanceTheme.colors.onSecondaryContainer,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
            ),
        )
      }
    }

    Spacer(modifier = GlanceModifier.height(8.dp))

    if (snapshot.courses.isEmpty()) {
      Text(
        text = "今日沒有排定課程，點擊檢視整週課表。",
        style =
          TextStyle(
            color = GlanceTheme.colors.onSurfaceVariant,
            fontSize = 12.sp,
          ),
      )
    } else {
      snapshot.courses.forEach { item ->
        Row(
          modifier =
            GlanceModifier.fillMaxWidth()
              .padding(vertical = 3.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              GlanceModifier.background(
                if (item.isOngoing) GlanceTheme.colors.primaryContainer
                else GlanceTheme.colors.surfaceVariant
              )
                .cornerRadius(8.dp)
                .padding(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Text(
              text = if (item.isOngoing) "上課中" else item.timeRange,
              style =
                TextStyle(
                  color =
                    if (item.isOngoing) GlanceTheme.colors.onPrimaryContainer
                    else GlanceTheme.colors.onSurfaceVariant,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                ),
            )
          }
          Spacer(modifier = GlanceModifier.width(8.dp))
          Text(
            text = item.courseName,
            maxLines = 1,
            style =
              TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
              ),
            modifier = GlanceModifier.defaultWeight(),
          )
          if (item.classroom.isNotBlank()) {
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
              text = item.classroom,
              maxLines = 1,
              style =
                TextStyle(
                  color = GlanceTheme.colors.onSurfaceVariant,
                  fontSize = 11.sp,
                ),
            )
          }
        }
      }
      if (snapshot.remainingCount > 0) {
        Text(
          text = "今日還有 ${snapshot.remainingCount} 堂課…",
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

class TimetableWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = TimetableWidget()
}
