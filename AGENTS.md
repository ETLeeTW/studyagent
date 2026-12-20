# StudyPlanner（「學程規劃」）Agent Codebase Map

> **Purpose**: Read this file first before searching or reading source files. Locate exact files, symbols, `testTag`s, persistence schemas, and build/test commands in one pass to minimize token usage.

> **MANDATORY DOC-SYNC RULE FOR ALL AGENTS**: Whenever you add, modify, remove, or refactor features, screens, ViewModels, database schemas/migrations, `testTag`s, background services/receivers, or test workflows, you **MUST update BOTH `AGENTS.md` (agent index) AND `README.md` (human documentation)** in the same task before finishing!

---

## 1. Project Snapshot & Commands

- **Package / Namespace**: `com.example` (`applicationId = "com.aistudio.studyplanner.krmvtz"`)
- **Stack**: Kotlin + Jetpack Compose + Material 3 (`composeBom = 2024.09.00`) + Navigation Compose + Room (`version = 5`, KSP) + DataStore Preferences + WorkManager + Coroutines/Flow.
- **SDK**: `compileSdk = 36.1`, `targetSdk = 36`, `minSdk = 24`.
- **Tests**: Robolectric 4.16.1 `@Config(sdk = [36])` in `app/src/test/java/com/example/StudyPlannerTest.kt`.

### Fast Build & Test Commands
- **Compile**: use `compile_applet` (or `./gradlew :app:assembleDebug`).
- **Run all unit + Compose UI tests (offline Robolectric)**:
  ```bash
  JAVA_TOOL_OPTIONS="-Drobolectric.offline=true -Drobolectric.dependency.dir=/home/appuser/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7" ./gradlew :app:testDebugUnitTest --console=plain
  ```
- **Run single test**: append `--tests "com.example.StudyPlannerTest.<test name>"`.

### Hard Constraints (Do Not Break)
- **Keep Docs Updated**: Any code/behavior/schema/`testTag` change requires updating **both `AGENTS.md` and `README.md`**.
- Never edit `signingConfigs` / `signingConfig` in `app/build.gradle.kts`, `debug.keystore`, or `debug.keystore.base64`.
- Keep `metadata.json` `"name"` synced with `res/values/strings.xml` `app_name` (`學程規劃`), and preserve `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` in `metadata.json`.
- `composeBom` is `2024.09.00` (pre-M3 Expressive alpha artifacts) — Expressive patterns (`ExpressiveMotion`, `ExpressiveSegmentedSwipeItem`, `ExpressiveSegmentedSurface`, etc.) are implemented on top of standard M3 in `ui/theme/Theme.kt` and `ui/components/`.

---

## 2. Feature → File Map ("Where to Edit")

### App Shell, Entry & DI
| Area | File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|---|
| Singletons & App init | `StudyPlannerApplication.kt` | Lazy `database`, `preferencesRepository`, `calendarSyncManager`, `repository`, `pomodoroController` (eagerly warmed in `onCreate`). |
| Activity & Intent routing | `MainActivity.kt` | Edge-to-edge, orientation lock from DataStore, `EXTRA_INITIAL_TAB`, `EXTRA_POMODORO_TASK_ID`. |
| Bottom Bar / Nav Rail | `ui/StudyPlannerApp.kt` | `NAV_TABS`, `ROUTE_SCHEDULE/POMODORO/TIMETABLE/ANALYTICS/SETTINGS`, shared VMs, adaptive `NavigationBar` vs `NavigationRail` (`>= 600.dp`). |

### Schedule Tab (時程：清單 / 月曆 / 甘特圖 / 分類 / 篩選)
| Feature | File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|---|
| Screen & List pagination | `ui/schedule/ScheduleScreen.kt` | `ScheduleScreen`, `StudyTaskRowContent`, Undo Snackbar (`"復原"`), `ExpressiveSegmentedSwipeItem` left-swipe delete, `ExpressiveLoadMoreFooter`. |
| State, Filters & Undo | `ui/schedule/ScheduleViewModel.kt` | `SCHEDULE_PAGE_SIZE = 6`, `ScheduleViewMode`, `ScheduleUiState` (`displayedTasks`, `remainingTaskCount`), `loadMoreTasks`, `collapseTasks`, `undoLastDelete`, category CRUD, CSV/JSON batch import. |
| Pure Filter/Sort logic | `ui/schedule/ScheduleFilterModels.kt` | `ScheduleFilterState`, `filterAndSortTasks(...)` (search, multi-category, priority, status, due date, course, sync, sort). |
| Filter Bar & Sheet | `ui/schedule/TaskFilterBottomSheet.kt` | `ScheduleSearchAndFilterBar`, `TaskFilterBottomSheet`. |
| Add / Edit Task + Batch Import | `ui/schedule/TaskEditorBottomSheet.kt` | `TaskEditorBottomSheet` (single task + checklist + reminder + delete button `onDelete`, CSV/JSON batch tab). |
| Custom Categories CRUD | `ui/schedule/CategoryManagerBottomSheet.kt` | `CategoryManagerBottomSheet` (create/edit/delete default & custom categories; deleted categories reassign tasks to `OTHER`). |
| Monthly Calendar View | `ui/schedule/CalendarViewSection.kt` | `CALENDAR_DAY_PAGE_SIZE = 6`, `calendarViewItems`, `MonthlyCalendarCard`, `LocalCalendarEventCard`, `CalendarTaskAgendaCard` (swipeable), `CalendarVisibilityFilterSheet`. |
| Gantt Timeline View | `ui/schedule/GanttViewSection.kt` | `ganttViewItems` (zoom ranges, day headers, task bars). |

### Pomodoro Tab (番茄鐘：記憶體＋持久化倒數 / Live Updates 通知)
| Feature | File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|---|
| Pomodoro UI | `ui/pomodoro/PomodoroScreen.kt` | `POMODORO_SESSION_PAGE_SIZE = 5`, wide 2-pane vs compact layout, `PomodoroLiveNotificationPill`, fullscreen overlay, today focus/break segmented lists + load more/collapse. |
| ViewModel | `ui/pomodoro/PomodoroViewModel.kt` | Delegates countdown to `app.pomodoroController`, binds tasks, combines `todaySessions` / `todayBreakSessions` / `PomodoroUiState`. |
| Core Timer Engine | `ui/pomodoro/PomodoroTimerController.kt` | Process-scoped singleton. Target timestamp math (`SystemClock.elapsedRealtime()`), modes (`FOCUS/SHORT_BREAK/LONG_BREAK`), overtime tracking, test hooks (`disposeForTest`, `hasPendingPersistence`). |
| Disk Persistence | `ui/pomodoro/PomodoroTimerStateStore.kt` | DataStore (`pomodoro_timer_state.preferences_pb`). Persists `PersistedPomodoroState` (`RUNNING/PAUSED/IDLE`, target elapsed & epoch timestamps) and `resolveForRestore(...)` (survives APK update + reboot wall-clock rebase). |
| Foreground Service | `ui/pomodoro/PomodoroTimerService.kt` | `START_STICKY` FGS (`specialUse`), hosts ongoing countdown notification & actions (pause/resume/finish/reset). |
| Android 16 Live Updates | `ui/pomodoro/PomodoroNotificationHelper.kt` | `PomodoroLiveState` (`RUNNING`, `ENDING_SOON`, `ENDED`, `OVERTIME`), `setShortCriticalText` status chip, progress segments, `Notification.ProgressStyle`, `canPostPromotedNotifications`. |
| Exact/Wakeup Alarm | `ui/pomodoro/PomodoroAlarmScheduler.kt` | `AlarmManager.ELAPSED_REALTIME_WAKEUP` for `ACTION_TIMER_TARGET_REACHED`. |
| Reboot / Update Recovery | `ui/pomodoro/PomodoroRecoveryReceiver.kt` | Handles `MY_PACKAGE_REPLACED`, `BOOT_COMPLETED`, `ACTION_TIMER_TARGET_REACHED` (`goAsync()` + `restoreAndResumeIfNeeded`). |

### Timetable Tab (課表)
| Feature | File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|---|
| Timetable UI & CSV Sheet | `ui/timetable/TimetableScreen.kt` | Weekly grid & day-list view, semester chips, `SemesterManagerDialog`, delete-entire-semester confirmation, CSV import sheet. |
| Timetable State | `ui/timetable/TimetableViewModel.kt` | `selectedSemester`, course add/edit/delete, `deleteAllCoursesInSemester`, CSV import (merge/overwrite). |

### Analytics Tab (統計)
| Feature | File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|---|
| Analytics Screen | `ui/analytics/AnalyticsScreen.kt` | Sections (`專注分析` / `任務與課表`), `ExpressiveHeroAnalyticsCard` (daily/weekly goals + streaks), `FocusGoalEditDialog`, wide 2-col layout (`widthIn(max = 1040.dp)`). |
| Charts & Deviation Lists | `ui/analytics/AnalyticsCharts.kt` | `RECENT_DEVIATION_PREVIEW_COUNT = 3`, `DailyFocusBarChartCard`, `FocusDeviationCard`, `CollapsibleDeviationSessionGroup` (segmented + 3-item fold/expand), `CategoryDonutChartCard`, `CategoryCompletionChartCard`, `WeeklyCourseLoadChartCard`. |
| Aggregation VM | `ui/analytics/AnalyticsViewModel.kt` | `AnalyticsRange` (7/14/30d), `FocusSessionDeviationItem`, `CategoryStat`, `WeekdayCourseStat`, full in-range recent focus/break lists. |

### Settings / Sync / Backup Tab (設定)
| Feature | File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|---|
| Settings & Backup UI | `ui/sync/SyncScreen.kt` | Theme mode/palette/dynamic color, orientation, Pomodoro default durations, focus goals, device calendar picker & sync toggle, JSON backup export/import (merge or overwrite). |
| Settings VM | `ui/sync/SyncViewModel.kt` | Handles backup JSON encoding/decoding, calendar selection, sync triggers, preference writes. |

### Shared UI Components & Theme
| File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|
| `ui/components/ExpressiveListComponents.kt` | `rememberExpressiveSegmentedShape` (`20.dp` outer / `4.dp` inner), `ExpressiveSegmentedSwipeItem` (`EndToStart` left-swipe remove + error lerp + haptic + TalkBack action), `ExpressiveSegmentedSurface`, `ExpressiveLoadMoreFooter`. |
| `ui/components/ExpressiveComponents.kt` | `ExpressiveConnectedSegmentedRow`, `ExpressiveDropdownField`, `ExpressiveSectionCard`, `ExpressivePillButton`, `ExpressiveWavyProgressBar`, `ExpressiveMorphingLoader`, `ExpressiveFloatingToolbar`. |
| `ui/components/ReassignSessionTaskSheet.kt` | `ReassignSessionTaskSheet` (used by both Pomodoro & Analytics session rows). |
| `ui/theme/Theme.kt`, `Color.kt`, `Type.kt` | `StudyPlannerTheme`, `ExpressiveMotion` springs, `StudySemanticColors`, `MonoTimerTextStyle`, `MonoBadgeTextStyle`. |

### Data, Persistence, Calendar, Reminders & Domain
| Layer | File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|---|
| Repository (SSOT) | `data/repository/StudyRepository.kt` | Coordinates DAOs, Calendar sync, reminders, category CRUD (`deleteCategoryWithReassignment`), `restoreTask` (undo), `deleteSemester`, `exportFullBackupJson`/`importFullBackup`. |
| Room Schema (v5) | `data/local/StudyDatabase.kt` | Entities: `StudyTaskEntity`, `CourseScheduleEntity`, `PomodoroSessionEntity`, `TaskCategoryEntity`. Migrations `1_2`, `2_3`, `3_4`, `4_5`. |
| Room Entities | `data/local/StudyEntities.kt` | Table definitions, `TaskCategoryEntity.resolveName(...)`, `PomodoroSessionEntity.inferredPlannedSeconds()`. |
| Room DAOs | `data/local/StudyDaos.kt` | `StudyTaskDao` (soft-delete when `calendarEventId != null`), `CourseScheduleDao`, `PomodoroSessionDao`, `TaskCategoryDao.deleteCategoryWithReassignment`. |
| Models / Enums | `data/model/StudyModels.kt` | `TaskCategory` (default keys + `KEY_OTHER`), `TaskPriority`, `PomodoroMode`, `ThemeMode`, `ThemePalette`, `ScreenOrientationMode`, `SyncPreferencesState`. |
| App Preferences | `data/preferences/SyncPreferencesRepository.kt` | DataStore (`sync_preferences`): theme, orientation, selected/hidden calendars, pomodoro durations, focus goals, saved semesters. |
| Calendar Sync | `data/calendar/CalendarSyncManager.kt`, `CalendarProviderDataSource.kt`, `CalendarSyncWorker.kt` | Two-way local `CalendarContract` sync + WorkManager background sync. |
| Task Reminders | `data/reminder/TaskReminderScheduler.kt`, `TaskReminderWorker.kt`, `TaskReminderActionReceiver.kt` | WorkManager due-time notifications + mark-complete notification action. |
| Domain Logic | `domain/CsvTimetableParser.kt`, `ScheduleBatchParser.kt`, `NotesChecklistCodec.kt`, `FocusGoalCalculator.kt`, `SessionDeviationStats.kt`, `StudyBackupCodec.kt` | Pure Kotlin parsers/codecs/calculators (easy to unit test without Android UI). |
| Formatters | `util/StudyFormatters.kt` | Date/time/duration/deviation/weekday formatting. |

---

## 3. High-Frequency `testTag` Reference

- **Bottom Nav / Rail**: `nav_tab_schedule`, `nav_tab_pomodoro`, `nav_tab_timetable`, `nav_tab_analytics`, `nav_tab_settings`
- **Schedule**: `schedule_lazy_column`, `schedule_view_list`, `schedule_view_calendar`, `schedule_view_gantt`, `schedule_search_input`, `clear_schedule_search_button`, `open_schedule_filter_button`, `add_task_fab`, `empty_add_task_button`, `task_swipe_<id>`, `task_card_<id>`, `task_check_<id>`, `load_more_tasks_button`, `collapse_tasks_button`, `editor_delete_task_button`
- **Calendar View**: `monthly_calendar_card`, `open_calendar_filter_button`, `cal_load_more_button`, `cal_collapse_button`, `cal_task_swipe_<id>`
- **Pomodoro**: `pomodoro_lazy_column`, `pomodoro_timer_text`, `pomodoro_fullscreen_button`, `pomodoro_load_more_focus_button`, `pomodoro_collapse_focus_button`, `pomodoro_load_more_break_button`, `pomodoro_collapse_break_button`
- **Timetable**: `open_csv_import_button`, `add_course_button`, `open_semester_manager_button`, `delete_current_semester_button`, `semester_chip_<sem>`
- **Analytics**: `analytics_lazy_column`, `analytics_hero_card`, `analytics_range_0/1/2`, `daily_focus_chart_card`, `focus_deviation_card`, `focus_recent_toggle_button`, `break_recent_toggle_button`, `analytics_session_row_<id>`, `category_donut_chart_card`, `category_completion_chart_card`, `weekly_course_chart_card`
- **Settings**: `settings_screen_title`, `export_backup_button`, `import_backup_button`

---

## 4. Non-Obvious Gotchas (Save Debugging Time)

1. **Task Deletion vs Undo**: Tasks synced with a device calendar (`calendarEventId != null`) are soft-deleted (`pendingDelete = 1`) instead of removed immediately; `StudyRepository.restoreTask(task)` uses `OnConflictStrategy.REPLACE` so Undo (`"復原"`) restores the exact row ID and `calendarEventId`.
2. **Task Categories Fallback**: Both default and custom categories can be edited/deleted, EXCEPT `TaskCategory.KEY_OTHER` cannot be deleted while active tasks still reference it. Deleting any category reassigns its tasks to `OTHER` atomically in `TaskCategoryDao.deleteCategoryWithReassignment`.
3. **SwipeToDismissBox (M3 2024.09.00)**: `dismissState.progress` can read `1f` when `Settled`. Guard background rendering with `dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart`.
4. **Robolectric Coroutines & Touch Tests**:
   - Do NOT use `runBlocking` directly on the main thread when waiting for `PomodoroTimerController` `Dispatchers.IO` persistence; use `awaitMainCondition` in `StudyPlannerTest.kt` to pump `Shadows.shadowOf(Looper.getMainLooper()).idle()`.
   - When UI-testing tall `LazyColumn` items (e.g., `FocusDeviationCard`) or items near `ExpressiveFloatingToolbar`, call `.performScrollTo()` after `performScrollToNode(...)` and avoid swiping in the bottom FAB overlap zone.
5. **Notification Channel / Live Updates**: Android 16+ uses `Notification.ProgressStyle` + `setShortCriticalText`; keep notification channel changes compatible with pre-API 36 devices.
