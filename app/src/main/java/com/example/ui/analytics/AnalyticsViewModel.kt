package com.example.ui.analytics

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.StudyPlannerApplication
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.DistractionLogEntity
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.PomodoroMode
import com.example.data.model.SyncPreferencesState
import com.example.data.model.TaskCategory
import com.example.domain.DistractionAnalyzer
import com.example.domain.DistractionInsightSummary
import com.example.domain.ExamReadinessCalculator
import com.example.domain.ExamReadinessSummary
import com.example.domain.FocusGoalCalculator
import com.example.domain.FocusGoalSummary
import com.example.domain.IcsCalendarExporter
import com.example.domain.SemesterComparisonCalculator
import com.example.domain.SemesterComparisonSummary
import com.example.domain.SessionDeviationSummary
import com.example.domain.StudyDigestCalculator
import com.example.domain.StudyDigestSummary
import com.example.domain.SubjectFocusStat
import com.example.domain.WeeklyRecapCalculator
import com.example.domain.WeeklyRecapPngExporter
import com.example.domain.WeeklyRecapSummary
import com.example.domain.breakOnly
import com.example.domain.focusOnly
import com.example.util.StudyFormatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.example.domain.FocusHourHeatmapCell
import com.example.domain.FocusInsightsCalculator
import com.example.domain.SubjectEstimationInsight

enum class AnalyticsRange(val days: Int, val label: String) {
  SEVEN_DAYS(7, "近 7 天"),
  FOURTEEN_DAYS(14, "近 14 天"),
  THIRTY_DAYS(30, "近 30 天"),
}

@Immutable
data class CustomDateSpan(
  val startMillis: Long,
  val endMillis: Long,
) {
  val dayCount: Int
    get() {
      val diffDays = ((endMillis - startMillis) / 86_400_000L).toInt() + 1
      return diffDays.coerceIn(1, 365)
    }

  val label: String
    get() {
      val fmt = SimpleDateFormat("MM/dd", Locale.US)
      return "${fmt.format(startMillis)}–${fmt.format(endMillis)}"
    }
}

@Immutable
data class DailyFocusStat(
  val dateKey: String,
  val shortLabel: String,
  val fullLabel: String,
  val actualSeconds: Int,
  val deviationSeconds: Int,
  val minutes: Int,
  val sessionCount: Int,
) {
  val chartMinutes: Float
    get() = actualSeconds / 60f
}

@Immutable
data class FocusSessionDeviationItem(
  val id: Long,
  val taskId: Long?,
  val mode: PomodoroMode,
  val title: String,
  val plannedSeconds: Int,
  val actualSeconds: Int,
  val deviationSeconds: Int,
  val completedAtMillis: Long,
)

@Immutable
data class CategoryStat(
  val categoryKey: String,
  val categoryName: String,
  val colorHex: Long,
  val totalCount: Int,
  val completedCount: Int,
) {
  val pendingCount: Int get() = (totalCount - completedCount).coerceAtLeast(0)
  val completionRatio: Float get() = if (totalCount == 0) 0f else completedCount.toFloat() / totalCount
}

@Immutable
data class WeekdayCourseStat(
  val dayOfWeek: Int,
  val shortLabel: String,
  val totalMinutes: Int,
  val courseCount: Int,
) {
  val hours: Float get() = totalMinutes / 60f
}

@Immutable
data class CourseCreditFocusStat(
  val courseName: String,
  val credits: Float,
  val focusMinutes: Int,
  val minutesPerCredit: Float,
  val absenceCount: Int,
  val maxAbsenceLimit: Int,
  val targetScore: String,
)

@Immutable
data class AnalyticsUiState(
  val selectedRange: AnalyticsRange = AnalyticsRange.SEVEN_DAYS,
  val customDateSpan: CustomDateSpan? = null,
  val activeRangeLabel: String = AnalyticsRange.SEVEN_DAYS.label,
  val dailyFocusStats: List<DailyFocusStat> = emptyList(),
  val totalFocusSecondsInRange: Int = 0,
  val totalFocusMinutesInRange: Int = 0,
  val totalFocusSessionsInRange: Int = 0,
  val averageDailyFocusSeconds: Int = 0,
  val averageDailyFocusMinutes: Float = 0f,
  val allTimeFocusSeconds: Int = 0,
  val allTimeFocusMinutes: Int = 0,
  val allTimeFocusSessions: Int = 0,
  val totalDeviationSecondsInRange: Int = 0,
  val allTimeDeviationSeconds: Int = 0,
  val averageDeviationSecondsInRange: Int = 0,
  val overtimeSessionCountInRange: Int = 0,
  val earlySessionCountInRange: Int = 0,
  val onTimeSessionCountInRange: Int = 0,
  val focusDeviationInRange: SessionDeviationSummary = SessionDeviationSummary(),
  val breakDeviationInRange: SessionDeviationSummary = SessionDeviationSummary(),
  val recentFocusDeviationItems: List<FocusSessionDeviationItem> = emptyList(),
  val recentBreakDeviationItems: List<FocusSessionDeviationItem> = emptyList(),
  val recentDeviationItems: List<FocusSessionDeviationItem> = emptyList(),
  val availableTasks: List<StudyTaskEntity> = emptyList(),
  val categoriesByKey: Map<String, TaskCategoryEntity> = emptyMap(),
  val totalTasks: Int = 0,
  val completedTasks: Int = 0,
  val completionRate: Float = 0f,
  val categoryStats: List<CategoryStat> = emptyList(),
  val weeklyCourseStats: List<WeekdayCourseStat> = emptyList(),
  val totalWeeklyCourseMinutes: Int = 0,
  val availableSemesters: List<String> = emptyList(),
  val selectedSemester: String? = null,
  val todayFocusCount: Int = 0,
  val todayActualFocusSeconds: Int = 0,
  val todayFocusDeviation: SessionDeviationSummary = SessionDeviationSummary(),
  val todayBreakDeviation: SessionDeviationSummary = SessionDeviationSummary(),
  val focusGoalSummary: FocusGoalSummary = FocusGoalSummary(),
  val subjectInsights: List<SubjectEstimationInsight> = emptyList(),
  val focusHeatmap: List<FocusHourHeatmapCell> = emptyList(),
  val subjectFocusStats: List<SubjectFocusStat> = emptyList(),
  val studyDigest: StudyDigestSummary = StudyDigestSummary("", emptyList(), ""),
  val allSessionsForCsvExport: List<PomodoroSessionEntity> = emptyList(),
  val courseCreditFocusStats: List<CourseCreditFocusStat> = emptyList(),
  val totalFilteredCredits: Float = 0f,
  val examReadinessSummary: ExamReadinessSummary = ExamReadinessSummary(),
  val distractionSummary: DistractionInsightSummary = DistractionInsightSummary(),
  val weeklyRecapSummary: WeeklyRecapSummary =
    WeeklyRecapSummary(
      weekRangeLabel = "",
      totalFocusSeconds = 0,
      focusSessionCount = 0,
      completedTasksCount = 0,
      topCourseName = "尚無主科紀錄",
      topCourseMinutes = 0,
      currentStreakDays = 0,
      bestStreakDays = 0,
      heatmapCells = emptyList(),
      headline = "",
    ),
  val semesterComparisonSummary: SemesterComparisonSummary? = null,
)

private data class AnalyticsSourceSnapshot(
  val tasks: List<StudyTaskEntity>,
  val categories: List<TaskCategoryEntity>,
  val sessions: List<PomodoroSessionEntity>,
  val courses: List<CourseScheduleEntity>,
  val prefs: SyncPreferencesState,
  val distractionLogs: List<DistractionLogEntity>,
)

private data class AnalyticsFilterSnapshot(
  val range: AnalyticsRange,
  val customSpan: CustomDateSpan?,
  val semesterFilter: String?,
)

class AnalyticsViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = (application as StudyPlannerApplication).repository
  private val selectedRange = MutableStateFlow(AnalyticsRange.SEVEN_DAYS)
  private val customDateSpan = MutableStateFlow<CustomDateSpan?>(null)
  private val selectedSemester = MutableStateFlow<String?>(null)
  private val _snackbarMessage = MutableStateFlow<String?>(null)
  val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()
  private val _lastDeletedSession = MutableStateFlow<PomodoroSessionEntity?>(null)
  val canUndoDeleteSession: StateFlow<Boolean> =
    _lastDeletedSession
      .map { it != null }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

  private val primaryDataFlow =
    combine(
      repository.activeTasks,
      repository.allCategories,
      repository.allPomodoroSessions,
    ) { tasks, categories, sessions ->
      Triple(tasks, categories, sessions)
    }

  private val sourceFlow =
    combine(
      primaryDataFlow,
      repository.allCourses,
      repository.syncPreferences,
      repository.allDistractionLogs,
    ) { primary, courses, prefs, distractions ->
      AnalyticsSourceSnapshot(
        tasks = primary.first,
        categories = primary.second,
        sessions = primary.third,
        courses = courses,
        prefs = prefs,
        distractionLogs = distractions,
      )
    }

  private val filterFlow =
    combine(selectedRange, customDateSpan, selectedSemester) { range, customSpan, semesterFilter ->
      AnalyticsFilterSnapshot(range, customSpan, semesterFilter)
    }

  val uiState: StateFlow<AnalyticsUiState> =
    combine(sourceFlow, filterFlow) { source, filter ->
        buildAnalyticsState(
          tasks = source.tasks,
          rawCategories = source.categories,
          allSessions = source.sessions,
          courses = source.courses,
          prefs = source.prefs,
          distractionLogs = source.distractionLogs,
          range = filter.range,
          customSpan = filter.customSpan,
          semesterFilter = filter.semesterFilter,
        )
      }
      .flowOn(Dispatchers.Default)
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AnalyticsUiState(),
      )

  fun selectRange(range: AnalyticsRange) {
    customDateSpan.value = null
    selectedRange.value = range
  }

  fun selectCustomRange(startMillis: Long, endMillis: Long) {
    val start = minOf(startMillis, endMillis)
    val end = maxOf(startMillis, endMillis)
    customDateSpan.value = CustomDateSpan(startMillis = start, endMillis = end)
  }

  fun selectCustomDays(days: Int) {
    val clamped = days.coerceIn(1, 365)
    val endCal = Calendar.getInstance()
    val startCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -(clamped - 1)) }
    customDateSpan.value = CustomDateSpan(startMillis = startCal.timeInMillis, endMillis = endCal.timeInMillis)
  }

  fun clearCustomRange() {
    customDateSpan.value = null
  }

  fun selectSemester(semester: String?) {
    selectedSemester.value = semester?.takeIf { it.isNotBlank() }
  }

  fun updateFocusGoals(dailyMinutes: Int, weeklyMinutes: Int) {
    viewModelScope.launch {
      repository.setFocusGoals(dailyMinutes, weeklyMinutes)
    }
  }

  fun reassignSessionTask(sessionId: Long, task: StudyTaskEntity?) {
    viewModelScope.launch {
      repository.reassignPomodoroSessionTask(
        sessionId = sessionId,
        taskId = task?.id,
        taskTitleSnapshot = task?.title,
      )
    }
  }

  fun deleteSession(sessionId: Long) {
    viewModelScope.launch {
      val deleted = repository.deletePomodoroSession(sessionId)
      if (deleted != null) {
        _lastDeletedSession.value = deleted
        val label = deleted.taskTitleSnapshot?.takeIf { it.isNotBlank() } ?: "${deleted.mode.label}時段"
        _snackbarMessage.value = "已刪除「$label」紀錄"
      }
    }
  }

  fun undoDeleteSession() {
    val session = _lastDeletedSession.value ?: return
    _lastDeletedSession.value = null
    viewModelScope.launch {
      repository.restorePomodoroSession(session)
      _snackbarMessage.value = "已復原計時紀錄"
    }
  }

  fun clearSnackbar() {
    _snackbarMessage.value = null
    _lastDeletedSession.value = null
  }

  fun insertManualFocusSession(
    task: StudyTaskEntity?,
    durationMinutes: Int,
    completedAtMillis: Long,
  ) {
    val safeMinutes = durationMinutes.coerceIn(1, 360)
    viewModelScope.launch {
      repository.insertManualFocusSession(
        taskId = task?.id,
        taskTitleSnapshot = task?.title,
        durationMinutes = safeMinutes,
        completedAtMillis = completedAtMillis,
      )
      _snackbarMessage.value = "已補登 $safeMinutes 分鐘專注紀錄"
    }
  }

  fun exportAnalyticsCsvContent(): String {
    val state = uiState.value
    return IcsCalendarExporter.exportStudyAnalyticsCsv(
      sessions = state.allSessionsForCsvExport,
      tasks = state.availableTasks,
      categoriesByKey = state.categoriesByKey,
    )
  }

  fun writeAnalyticsCsvToUri(context: Context, uri: Uri) {
    viewModelScope.launch {
      val result =
        withContext(Dispatchers.IO) {
          runCatching {
            val csv = exportAnalyticsCsvContent()
            context.contentResolver.openOutputStream(uri)?.use { out ->
              out.write(csv.toByteArray(Charsets.UTF_8))
            } ?: error("無法開啟輸出檔案")
          }
        }
      _snackbarMessage.value =
        if (result.isSuccess) "已成功匯出專注統計 CSV"
        else "匯出失敗：${result.exceptionOrNull()?.localizedMessage ?: "未知錯誤"}"
    }
  }

  fun exportWeeklyRecapPngToUri(context: Context, uri: Uri) {
    val recap = uiState.value.weeklyRecapSummary
    viewModelScope.launch {
      val result =
        withContext(Dispatchers.IO) {
          runCatching {
            val bitmap = WeeklyRecapPngExporter.renderRecapBitmap(recap)
            try {
              context.contentResolver.openOutputStream(uri)?.use { out ->
                WeeklyRecapPngExporter.writeBitmapPng(bitmap, out)
              } ?: error("無法開啟輸出檔案")
            } finally {
              bitmap.recycle()
            }
          }
        }
      _snackbarMessage.value =
        if (result.isSuccess) "已成功匯出每週學習回顧圖片"
        else "匯出圖片失敗：${result.exceptionOrNull()?.localizedMessage ?: "未知錯誤"}"
    }
  }

  fun shareWeeklyRecapPng(context: Context) {
    val recap = uiState.value.weeklyRecapSummary
    viewModelScope.launch {
      val result =
        withContext(Dispatchers.IO) {
          runCatching {
            WeeklyRecapPngExporter.saveToShareableUri(context, recap)
          }
        }
      result.fold(
        onSuccess = { uri ->
          val sendIntent =
            Intent(Intent.ACTION_SEND).apply {
              type = "image/png"
              putExtra(Intent.EXTRA_STREAM, uri)
              putExtra(Intent.EXTRA_SUBJECT, "StudyPlanner 每週學習回顧 ${recap.weekRangeLabel}")
              addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
          val chooser =
            Intent.createChooser(sendIntent, "分享每週學習回顧圖片").apply {
              if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
              }
            }
          runCatching { context.startActivity(chooser) }
            .onFailure { err ->
              _snackbarMessage.value = "無法開啟分享選單：${err.localizedMessage ?: "未知錯誤"}"
            }
        },
        onFailure = { err ->
          _snackbarMessage.value = "產生分享圖片失敗：${err.localizedMessage ?: "未知錯誤"}"
        },
      )
    }
  }

  private fun buildAnalyticsState(
    tasks: List<StudyTaskEntity>,
    rawCategories: List<TaskCategoryEntity>,
    allSessions: List<PomodoroSessionEntity>,
    courses: List<CourseScheduleEntity>,
    prefs: SyncPreferencesState,
    distractionLogs: List<DistractionLogEntity>,
    range: AnalyticsRange,
    customSpan: CustomDateSpan?,
    semesterFilter: String?,
  ): AnalyticsUiState {
    val focusSessions = allSessions.focusOnly()
    val breakSessions = allSessions.breakOnly()

    val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val shortFmt = SimpleDateFormat("MM/dd", Locale.US)
    val fullFmt = SimpleDateFormat("MM/dd (E)", Locale.TRADITIONAL_CHINESE)

    val focusByDate = focusSessions.groupBy { it.dateKey }
    val breakByDate = breakSessions.groupBy { it.dateKey }
    val dailyStats = mutableListOf<DailyFocusStat>()
    val focusSessionsInRange = mutableListOf<PomodoroSessionEntity>()
    val breakSessionsInRange = mutableListOf<PomodoroSessionEntity>()
    val cal = Calendar.getInstance()
    val spanDays =
      if (customSpan != null) {
        cal.timeInMillis = customSpan.startMillis
        customSpan.dayCount
      } else {
        cal.add(Calendar.DAY_OF_YEAR, -(range.days - 1))
        range.days
      }

    repeat(spanDays) {
      val date = cal.time
      val key = keyFmt.format(date)
      val dayFocusSessions = focusByDate[key].orEmpty()
      val dayBreakSessions = breakByDate[key].orEmpty()
      focusSessionsInRange.addAll(dayFocusSessions)
      breakSessionsInRange.addAll(dayBreakSessions)
      val dayActualSec = dayFocusSessions.sumOf { it.effectiveActualSeconds() }
      val dayDevSec = dayFocusSessions.sumOf { it.deviationSeconds }
      dailyStats.add(
        DailyFocusStat(
          dateKey = key,
          shortLabel = shortFmt.format(date),
          fullLabel = fullFmt.format(date),
          actualSeconds = dayActualSec,
          deviationSeconds = dayDevSec,
          minutes = dayActualSec / 60,
          sessionCount = dayFocusSessions.size,
        )
      )
      cal.add(Calendar.DAY_OF_YEAR, 1)
    }

    val rangeSeconds = dailyStats.sumOf { it.actualSeconds }
    val rangeMinutes = rangeSeconds / 60
    val rangeSessions = dailyStats.sumOf { it.sessionCount }
    val avgDailySec = if (dailyStats.isEmpty()) 0 else rangeSeconds / dailyStats.size
    val avgDailyMin = if (dailyStats.isEmpty()) 0f else (rangeSeconds / 60f) / dailyStats.size

    val focusDeviationInRange = SessionDeviationSummary.fromSessions(focusSessionsInRange)
    val breakDeviationInRange = SessionDeviationSummary.fromSessions(breakSessionsInRange)
    val allTimeFocusDeviation = SessionDeviationSummary.fromSessions(focusSessions)

    fun PomodoroSessionEntity.toDeviationItem(): FocusSessionDeviationItem =
      FocusSessionDeviationItem(
        id = id,
        taskId = taskId,
        mode = mode,
        title = taskTitleSnapshot?.takeIf { it.isNotBlank() } ?: "${mode.label}時段",
        plannedSeconds = inferredPlannedSeconds(),
        actualSeconds = effectiveActualSeconds(),
        deviationSeconds = deviationSeconds,
        completedAtMillis = completedAtMillis,
      )

    val recentFocusItems =
      focusSessionsInRange.sortedByDescending { it.completedAtMillis }.map { it.toDeviationItem() }
    val recentBreakItems =
      breakSessionsInRange.sortedByDescending { it.completedAtMillis }.map { it.toDeviationItem() }
    val recentItems = allSessions.take(8).map { it.toDeviationItem() }

    val completedTasks = tasks.count { it.isCompleted }
    val totalTasks = tasks.size
    val completionRate = if (totalTasks == 0) 0f else completedTasks.toFloat() / totalTasks

    val categories = rawCategories.ifEmpty { TaskCategoryEntity.defaults() }
    val categoriesByKey = categories.associateBy { it.categoryKey }
    val tasksByCategoryKey = tasks.groupBy { it.categoryKey }
    val orderedCategoryKeys =
      (categories.map { it.categoryKey } + tasksByCategoryKey.keys).distinct()

    val catStats =
      orderedCategoryKeys.map { key ->
        val catEntity = categoriesByKey[key]
        val matching = tasksByCategoryKey[key].orEmpty()
        val fallbackColor =
          runCatching { TaskCategory.valueOf(key).defaultColorHex }
            .getOrDefault(TaskCategory.OTHER.defaultColorHex)
        CategoryStat(
          categoryKey = key,
          categoryName = catEntity?.name ?: TaskCategoryEntity.resolveName(key, categoriesByKey),
          colorHex = catEntity?.colorHex ?: fallbackColor,
          totalCount = matching.size,
          completedCount = matching.count { it.isCompleted },
        )
      }

    val availableSemesters =
      courses.map { it.semester.trim() }.filter { it.isNotEmpty() }.distinct().sortedDescending()
    val effectiveSemester = semesterFilter?.takeIf { it in availableSemesters }
    val filteredCourses =
      if (effectiveSemester != null) courses.filter { it.semester.trim() == effectiveSemester }
      else courses
    val coursesByDay = filteredCourses.groupBy { it.dayOfWeek }
    val weeklyStats =
      (1..7).map { day ->
        val dayCourses = coursesByDay[day].orEmpty()
        val mins = dayCourses.sumOf { (it.endMinuteOfDay - it.startMinuteOfDay).coerceAtLeast(0) }
        WeekdayCourseStat(
          dayOfWeek = day,
          shortLabel = StudyFormatters.dayOfWeekShortLabel(day),
          totalMinutes = mins,
          courseCount = dayCourses.size,
        )
      }

    val taskByIdAll = tasks.associateBy { it.id }
    val allTimeFocusSecondsByCourse =
      focusSessions
        .mapNotNull { session ->
          val course = session.taskId?.let { taskByIdAll[it]?.courseName?.trim() }.orEmpty()
          if (course.isEmpty()) null else course.lowercase() to session.effectiveActualSeconds()
        }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, secs) -> secs.sum() }

    val courseCreditStats =
      filteredCourses
        .filter { it.courseName.isNotBlank() }
        .groupBy { it.courseName.trim() }
        .map { (name, group) ->
          val cr = group.maxOfOrNull { it.credits } ?: 0f
          val focusMin = (allTimeFocusSecondsByCourse[name.lowercase()] ?: 0) / 60
          CourseCreditFocusStat(
            courseName = name,
            credits = cr,
            focusMinutes = focusMin,
            minutesPerCredit = if (cr > 0f) focusMin / cr else 0f,
            absenceCount = group.sumOf { it.absenceCount },
            maxAbsenceLimit = group.maxOfOrNull { it.maxAbsenceLimit } ?: 0,
            targetScore = group.firstOrNull { it.targetScore.isNotBlank() }?.targetScore ?: "",
          )
        }
        .sortedWith(
          compareByDescending<CourseCreditFocusStat> { it.credits }
            .thenByDescending { it.focusMinutes }
            .thenBy { it.courseName }
        )
    val totalFilteredCredits =
      courseCreditStats.filter { it.credits > 0f }.sumOf { it.credits.toDouble() }.toFloat()

    val todayKey = keyFmt.format(Calendar.getInstance().time)
    val todayFocusList = focusByDate[todayKey].orEmpty()
    val todayBreakList = breakByDate[todayKey].orEmpty()
    val todayFocusDev = SessionDeviationSummary.fromSessions(todayFocusList)
    val todayBreakDev = SessionDeviationSummary.fromSessions(todayBreakList)

    val focusGoalSummary =
      FocusGoalCalculator.compute(
        sessions = allSessions,
        dailyGoalMinutes = prefs.dailyFocusGoalMinutes,
        weeklyGoalMinutes = prefs.weeklyFocusGoalMinutes,
      )

    val subjectInsights =
      FocusInsightsCalculator.computeSubjectInsights(
        focusSessions = focusSessionsInRange,
        tasksById = tasks.associateBy { it.id },
        categoriesByKey = categoriesByKey,
      )
    val focusHeatmap = FocusInsightsCalculator.computeFocusHeatmap(focusSessionsInRange)
    val subjectFocusStats =
      StudyDigestCalculator.computeSubjectFocusStats(
        tasks = tasks,
        sessions = focusSessionsInRange,
      )
    val activeLabel = customSpan?.label ?: range.label
    val studyDigest =
      StudyDigestCalculator.buildStudyDigest(
        rangeLabel = activeLabel,
        totalFocusSecondsInRange = rangeSeconds,
        focusSessionCount = rangeSessions,
        completionRate = completionRate,
        goalSummary = focusGoalSummary,
        heatmapCells = focusHeatmap,
        subjectInsights = subjectInsights,
        subjectFocusStats = subjectFocusStats,
      )

    val rangeDateKeys = dailyStats.map { it.dateKey }.toSet()
    val distractionsInRange = distractionLogs.filter { it.dateKey in rangeDateKeys }
    val distractionSummary = DistractionAnalyzer.summarize(distractionsInRange)
    val examReadinessSummary =
      ExamReadinessCalculator.compute(
        tasks = tasks,
        courses = courses,
        allFocusSessions = focusSessions,
        subjectInsights = subjectInsights,
        defaultPomodoroMinutes = prefs.pomodoroFocusMinutes,
      )
    val weeklyRecapSummary =
      WeeklyRecapCalculator.computeForRollingWeek(
        allSessions = allSessions,
        tasks = tasks,
        dailyGoalMinutes = prefs.dailyFocusGoalMinutes,
        weeklyGoalMinutes = prefs.weeklyFocusGoalMinutes,
      )
    val semesterComparisonSummary =
      SemesterComparisonCalculator.computeComparison(
        allCourses = courses,
        availableSemesters = prefs.savedSemesters.toList(),
        selectedSemester = effectiveSemester,
      )

    return AnalyticsUiState(
      selectedRange = range,
      customDateSpan = customSpan,
      activeRangeLabel = activeLabel,
      dailyFocusStats = dailyStats,
      totalFocusSecondsInRange = rangeSeconds,
      totalFocusMinutesInRange = rangeMinutes,
      totalFocusSessionsInRange = rangeSessions,
      averageDailyFocusSeconds = avgDailySec,
      averageDailyFocusMinutes = avgDailyMin,
      allTimeFocusSeconds = allTimeFocusDeviation.totalActualSeconds,
      allTimeFocusMinutes = allTimeFocusDeviation.totalActualSeconds / 60,
      allTimeFocusSessions = allTimeFocusDeviation.sessionCount,
      totalDeviationSecondsInRange = focusDeviationInRange.totalDeviationSeconds,
      allTimeDeviationSeconds = allTimeFocusDeviation.totalDeviationSeconds,
      averageDeviationSecondsInRange = focusDeviationInRange.averageDeviationSeconds,
      overtimeSessionCountInRange = focusDeviationInRange.overtimeCount,
      earlySessionCountInRange = focusDeviationInRange.earlyCount,
      onTimeSessionCountInRange = focusDeviationInRange.onTimeCount,
      focusDeviationInRange = focusDeviationInRange,
      breakDeviationInRange = breakDeviationInRange,
      recentFocusDeviationItems = recentFocusItems,
      recentBreakDeviationItems = recentBreakItems,
      recentDeviationItems = recentItems,
      availableTasks = tasks,
      categoriesByKey = categoriesByKey,
      totalTasks = totalTasks,
      completedTasks = completedTasks,
      completionRate = completionRate,
      categoryStats = catStats,
      weeklyCourseStats = weeklyStats,
      totalWeeklyCourseMinutes = weeklyStats.sumOf { it.totalMinutes },
      availableSemesters = availableSemesters,
      selectedSemester = effectiveSemester,
      todayFocusCount = todayFocusDev.sessionCount,
      todayActualFocusSeconds = todayFocusDev.totalActualSeconds,
      todayFocusDeviation = todayFocusDev,
      todayBreakDeviation = todayBreakDev,
      focusGoalSummary = focusGoalSummary,
      subjectInsights = subjectInsights,
      focusHeatmap = focusHeatmap,
      subjectFocusStats = subjectFocusStats,
      studyDigest = studyDigest,
      allSessionsForCsvExport = allSessions,
      courseCreditFocusStats = courseCreditStats,
      totalFilteredCredits = totalFilteredCredits,
      examReadinessSummary = examReadinessSummary,
      distractionSummary = distractionSummary,
      weeklyRecapSummary = weeklyRecapSummary,
      semesterComparisonSummary = semesterComparisonSummary,
    )
  }
}
