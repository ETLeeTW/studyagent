# StudyPlanner（「學程規劃」）Agent Codebase Map

> **Purpose**: Read this file first before searching or reading source files. Locate exact files, symbols, `testTag`s, persistence schemas, and build/test commands in one pass to minimize token usage.

> **MANDATORY DOC-SYNC RULE FOR ALL AGENTS**: Whenever you add, modify, remove, or refactor features, screens, ViewModels, database schemas/migrations, `testTag`s, background services/receivers, or test workflows, you **MUST update BOTH `AGENTS.md` (agent index) AND `README.md` (human documentation)** in the same task before finishing!

---

## 1. Project Snapshot & Commands

- **Modules**: `:app` (Android entry, `CalendarContract` sync, Firebase Auth/Firestore client, Glance Widgets, Quick Settings Tile, Foreground Service + Android 16 Live Updates, WorkManager, Robolectric tests), `:shared` (`com.android.kotlin.multiplatform.library` + `jvm("desktop")` — Room KMP v10 + `sqlite-bundled`, DataStore Core, cloud sync engine & UI, pure domain, ViewModels, Compose Multiplatform UI & `Res`), `:desktopApp` (Windows Desktop Compose app, OAuth2/PKCE + Firestore REST v1 sync, System Tray, toast notifications, `javax.sound.sampled` audio synthesizer, MSI/EXE packaging).
- **Package / Namespace**: `com.example` (`applicationId = "com.aistudio.studyplanner.krmvtz"`)
- **Stack**: Kotlin `2.4.21` + Compose Multiplatform `1.13.0` + Material 3 (`composeBom = 2026.12.00`) + Navigation Compose + Room `2.7.0` (`version = 10`, KSP) + `sqlite-bundled:2.7.0` + DataStore Preferences Core + Firebase Auth / Firestore (named DB) + Credential Manager + WorkManager (Android) + Coroutines/Flow.
- **SDK**: `compileSdk = 37.1`, `targetSdk = 37`, `minSdk = 24`; Desktop JVM 17.
- **Tests**: Robolectric 4.16.1 `@Config(sdk = [36])` in `app/src/test/java/com/example/StudyPlannerTest.kt` and `StudyPlannerEnhancementsTest.kt`; JVM desktop tests in `shared/src/desktopTest/kotlin/com/example/DesktopSharedTests.kt`, `CloudSyncTests.kt`, and `desktopApp/src/test/kotlin/com/example/desktop/DesktopPomodoroControllerTest.kt`.

### Fast Build & Test Commands
- **Compile Android**: use `compile_applet` (or `./gradlew :app:assembleDebug`).
- **Compile Desktop**: `./gradlew :shared:compileKotlinDesktop :desktopApp:compileKotlin --console=plain`
- **Run Desktop tests**: `./gradlew :shared:desktopTest :desktopApp:test --console=plain`
- **Run all Android unit + Compose UI tests (offline Robolectric)**:
  ```bash
  JAVA_TOOL_OPTIONS="-Drobolectric.offline=true -Drobolectric.dependency.dir=/home/appuser/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7" ./gradlew :app:testDebugUnitTest --console=plain
  ```
- **Run single test**: append `--tests "com.example.StudyPlannerTest.<test name>"`.
- **Package Windows installers (on `windows-latest` CI)**: `./gradlew :desktopApp:packageMsi :desktopApp:packageExe`

### Hard Constraints (Do Not Break)
- **Keep Docs Updated**: Any code/behavior/schema/`testTag` change requires updating **both `AGENTS.md` and `README.md`**.
- Never edit `signingConfigs` / `signingConfig` in `app/build.gradle.kts`, `debug.keystore`, or `debug.keystore.base64`.
- Keep `metadata.json` `"name"` synced with `res/values/strings.xml` `app_name` (`學程規劃`), and preserve `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` in `metadata.json`.
- `composeBom` is `2026.12.00` — uses official Material 3 Expressive APIs (`MaterialExpressiveTheme`, `MotionScheme.expressive()`, `ShortNavigationBar`, `WideNavigationRail`, `MediumFlexibleTopAppBar`, `ToggleButton`/`ButtonGroupDefaults`, `LinearWavyProgressIndicator`, `LoadingIndicator`, `HorizontalFloatingToolbar`, `ButtonDefaults.shapes()`) with `LocalIsDarkTheme` for dark-mode semantic color contrast.

---

## 2. Feature → File Map ("Where to Edit")

### App Shell, Entry & DI
| Area | File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|---|
| Singletons & App init | `StudyPlannerApplication.kt` | Lazy `database`, `preferencesRepository`, `calendarSyncManager`, `repository`, `pomodoroController` (eagerly warmed in `onCreate`). |
| Activity & Intent routing | `MainActivity.kt` | Edge-to-edge, orientation lock from DataStore, `EXTRA_INITIAL_TAB`, `EXTRA_POMODORO_TASK_ID`. |
| Bottom Bar / Nav Rail | `ui/StudyPlannerApp.kt` | `NAV_TABS`, `ROUTE_SCHEDULE/POMODORO/TIMETABLE/ANALYTICS/SETTINGS`, shared VMs, adaptive `ShortNavigationBar` vs expandable `WideNavigationRail` (`>= 600.dp`, `nav_rail_toggle`). |

### Schedule Tab (時程：今日時間軸 / 清單 / 月曆 / 甘特圖 / 範本庫與重複週期)
| Feature | File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|---|
| Screen & List pagination | `ui/schedule/ScheduleScreen.kt`, `ScheduleListComponents.kt`, `ScheduleUiModels.kt` | `ScheduleScreen`, `SplitButtonLayout` (`add_task_fab` + `add_task_split_menu_button`), contextual selection `TopAppBar` + `PredictiveBackHandler`, bottom `batch_action_bar`, Undo Snackbar (`"復原"`), `ExpressiveSegmentedSwipeItem` left-swipe delete, `ExpressiveLoadMoreFooter`, onboarding banner, cross-module today card (`TodayCrossModuleCard`). |
| State, Filters & Undo | `ui/schedule/ScheduleViewModel.kt`, `ScheduleCalendarDelegate.kt`, `ScheduleBatchImportDelegate.kt` | `SCHEDULE_PAGE_SIZE = 6`, `ScheduleViewMode` (`TODAY/LIST/CALENDAR/GANTT`), `ScheduleUiState`, pagination, multi-select batch edit/delete/undo, category CRUD, task templates CRUD, passive free-gap finder (`FreeGapFinder`), spaced repetition expansion, onboarding setup; delegates calendar/Gantt navigation & CSV/JSON batch import. |
| Today Unified Timeline | `ui/schedule/TodayTimelineSection.kt` | `todayTimelineItems`: chronologically merges today's courses, timed tasks, and passive free-gap cards (`>= 20m` between 07:00–23:00) with manual `today_gap_add_button_<startMin>`. (Automatic gap scheduling has been removed.) |
| Pure Filter/Sort logic | `ui/schedule/ScheduleFilterModels.kt` | `ScheduleFilterState`, `filterAndSortTasks(...)` (search, multi-category, priority, status, due date, course, sync, sort). |
| Filter Bar & Sheet | `ui/schedule/TaskFilterBottomSheet.kt` | `ScheduleSearchAndFilterBar`, `TaskFilterBottomSheet`. |
| Add / Edit Task + Templates + Batch Import | `ui/schedule/TaskEditorBottomSheet.kt` | `TaskEditorBottomSheet` (single task + checklist + reminder + `TaskRecurrence` incl. `BIWEEKLY` + estimated Pomodoros + Ebbinghaus spaced repetition presets + built-in/custom template library + delete button `onDelete`, CSV/JSON batch tab). |
| Batch Edit Sheet | `ui/schedule/BatchEditTasksBottomSheet.kt` | `BatchEditTasksBottomSheet` (opt-in multi-task edit for category, priority, course name, completion status, local calendar sync). |
| Custom Categories CRUD | `ui/schedule/CategoryManagerBottomSheet.kt` | `CategoryManagerBottomSheet` (create/edit/delete default & custom categories; deleted categories reassign tasks to `OTHER`). |
| Monthly Calendar View | `ui/schedule/CalendarViewSection.kt` | `CALENDAR_DAY_PAGE_SIZE = 6`, `calendarViewItems` (supports `onTaskLongClick`), `MonthlyCalendarCard` (conflict dots `cal_conflict_dot_<date>`), day conflict banner (`cal_day_conflict_banner`), `LocalCalendarEventCard`, `CalendarTaskAgendaCard` (swipeable + multi-select + 1-tap `順延1天` `cal_task_shift_next_day_<id>`), `CalendarVisibilityFilterSheet`. |
| Gantt Timeline View | `ui/schedule/GanttViewSection.kt` | `ganttViewItems` (zoom ranges + pinch-to-zoom, drag-to-reschedule `gantt_bar_<id>` / `gantt_drag_delta_badge_<id>`, `gantt_conflict_banner`, day headers, task bars). |

### Pomodoro Tab (番茄鐘：記憶體＋持久化倒數 / Live Updates 通知 / 自動勿擾與嚴格專注)
| Feature | File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|---|
| Pomodoro UI | `ui/pomodoro/PomodoroScreen.kt`, `PomodoroControlsAndDialogs.kt`, `PomodoroOverlayComponents.kt`, `PomodoroTimerComponents.kt`, `PomodoroEnhancementsCard.kt` | `POMODORO_SESSION_PAGE_SIZE = 5`, wide 2-pane vs compact layout, `PomodoroBoundChecklistCard` (`complete_bound_task_button`), daily goal achievement banner/badge, `keepScreenOn` toggle effect, strict focus `ON_STOP` lifecycle observer, fullscreen/banner/pill overlays (`PomodoroFullScreenOverlay`, `PomodoroLiveNotificationPill`, `PomodoroOvertimeWarningBanner`, `PomodoroCompletedBanner`). |
| ViewModel | `ui/pomodoro/PomodoroViewModel.kt` | Delegates countdown to `app.pomodoroController`, binds tasks, toggles bound task & checklist completion, tracks daily focus goal & strict focus mode, combines `todaySessions` / `todayBreakSessions` / `PomodoroUiState`. |
| Core Timer Engine | `ui/pomodoro/PomodoroTimerController.kt` | Process-scoped singleton. Target timestamp math (`SystemClock.elapsedRealtime()`), modes (`FOCUS/SHORT_BREAK/LONG_BREAK`), overtime tracking, DND automation trigger via `PomodoroDndHelper`, test hooks (`disposeForTest`, `hasPendingPersistence`). |
| DND Automation | `ui/pomodoro/PomodoroDndHelper.kt` | Automatic Do Not Disturb (`INTERRUPTION_FILTER_PRIORITY`) toggle during active focus & restore on finish/pause/reset when permission granted. |
| Disk Persistence | `ui/pomodoro/PomodoroTimerStateStore.kt` | DataStore (`pomodoro_timer_state.preferences_pb`). Persists `PersistedPomodoroState` (`RUNNING/PAUSED/IDLE`, target elapsed & epoch timestamps) and `resolveForRestore(...)` (survives APK update + reboot wall-clock rebase). |
| Foreground Service | `ui/pomodoro/PomodoroTimerService.kt` | `START_STICKY` FGS (`specialUse`), hosts ongoing countdown notification & actions (pause/resume/finish/reset). |
| Android 16 Live Updates | `ui/pomodoro/PomodoroNotificationHelper.kt` | `PomodoroLiveState` (`RUNNING`, `ENDING_SOON`, `ENDED`, `OVERTIME`), `setShortCriticalText` status chip, progress segments, `Notification.ProgressStyle`, `canPostPromotedNotifications`. |
| Exact/Wakeup Alarm | `ui/pomodoro/PomodoroAlarmScheduler.kt` | `AlarmManager.ELAPSED_REALTIME_WAKEUP` for `ACTION_TIMER_TARGET_REACHED`. |
| Reboot / Update Recovery | `ui/pomodoro/PomodoroRecoveryReceiver.kt` | Handles `MY_PACKAGE_REPLACED`, `BOOT_COMPLETED`, `ACTION_TIMER_TARGET_REACHED` (`goAsync()` + `restoreAndResumeIfNeeded`). |

### Timetable Tab (課表：學分 / 缺席警示 / 空堂排程 / ICS & PNG 匯出)
| Feature | File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|---|
| Timetable UI & Sheets | `ui/timetable/TimetableScreen.kt`, `TimetableComponents.kt`, `TimetableSheets.kt` | Weekly grid (`weekly_timeline_grid`) & day-list view, semester chips + total credits, gap divider quick scheduling (`timetable_gap_schedule_button_<idx>`), `SemesterManagerBottomSheet` (ICS & PNG export/share), `CourseDetailBottomSheet` (credits, target score, `course_absence_card` `+/-` stepper), conflict badges, `CsvImportBottomSheet` & `AddCourseBottomSheet` (credits/maxAbsence/targetScore). |
| Timetable State | `ui/timetable/TimetableViewModel.kt` | `selectedSemester`, `totalSemesterCredits`, `conflictingCourseIds`, course add/edit/delete, `adjustCourseAbsence`, `exportSemesterIcs`, `exportSemesterPngToUri`, `shareSemesterPng`, `deleteAllCoursesInSemester`, CSV import (merge/overwrite). |

### Analytics Tab (統計：雙欄自適應 / 考前預測 / 週回顧 / 分心分析 / 多學期比較)
| Feature | File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|---|
| Analytics Screen | `ui/analytics/AnalyticsScreen.kt`, `AnalyticsHeroSection.kt`, `AnalyticsFiltersAndDialogs.kt`, `ManualFocusSessionDialog.kt` | Top compact dropdown filters, wide 2-pane layouts (`maxWidth >= 600.dp`), `ExpressiveHeroAnalyticsCard`, `FocusGoalEditDialog`, `ManualFocusSessionDialog`. |
| Charts, Insights & Deviation Lists | `ui/analytics/AnalyticsCharts.kt`, `AnalyticsInsightCharts.kt`, `AnalyticsInsightCardsNew.kt`, `AnalyticsDeviationComponents.kt` | `RECENT_DEVIATION_PREVIEW_COUNT = 3`, `DailyFocusBarChartCard`, `FocusDeviationCard`, `SubjectErrorRateCard`, `FocusHeatmapCard`, `StudyDigestCard`, `SubjectFocusDistributionCard`, `CourseCreditFocusCard`, `WeeklyCourseLoadChartCard`, `ExamReadinessCard`, `WeeklyRecapCard` (PNG export/share), `DistractionInsightsCard`, `SemesterComparisonCard`. |
| Aggregation VM | `ui/analytics/AnalyticsViewModel.kt` | `AnalyticsRange` (7/14/30d), `FocusSessionDeviationItem`, `CategoryStat`, `WeekdayCourseStat`, `CourseCreditFocusStat`, `totalFilteredCredits`, `examReadinessSummary`, `weeklyRecapSummary`, `distractionInsightSummary`, `semesterComparisonSummary`. |

### Settings / Sync / Backup Tab (設定與引導)
| Feature | File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|---|
| Settings & Backup UI | `ui/sync/SyncScreen.kt`, `SyncAppearanceSection.kt`, `SyncCalendarSection.kt`, `SyncPomodoroAndBackupSection.kt`, `SyncDialogs.kt` | Modularized settings cards (appearance/palette/orientation, calendar permissions & sync, live updates, pomodoro DND automation/`keepScreenOn`/`strictFocus`, reopen onboarding wizard, JSON/auto backup) and dialogs. |
| Settings VM | `ui/sync/SyncViewModel.kt` | Handles backup JSON encoding/decoding, calendar selection, sync triggers, preference writes (`setPomodoroKeepScreenOn`, `setPomodoroStrictFocusEnabled`, `applyOnboardingSetup`). |

### Shared UI Components & Theme
| File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|
| `ui/components/ExpressiveListComponents.kt` | `rememberExpressiveSegmentedShape` (`20.dp` outer / `4.dp` inner), `ExpressiveSegmentedSwipeItem` (`EndToStart` left-swipe remove + optional `enableSwipe` / `border` + error lerp + haptic + TalkBack action), `ExpressiveSegmentedSurface`, `ExpressiveLoadMoreFooter`. |
| `ui/components/ExpressiveComponents.kt` | `ExpressiveConnectedSegmentedRow`, `ExpressiveDropdownField`, `ExpressiveSectionCard`, `ExpressivePillButton`, `ExpressiveWavyProgressBar`, `ExpressiveMorphingLoader`, `ExpressiveFloatingToolbar`. |
| `ui/components/OnboardingWizard.kt` | Non-blocking `OnboardingQuickBannerCard` + 3-step `OnboardingWizardBottomSheet` (semester & sample timetable, daily/weekly goals, live focus tips). |
| `ui/components/ReassignSessionTaskSheet.kt` | `ReassignSessionTaskSheet` (used by both Pomodoro & Analytics session rows). |
| `ui/theme/Theme.kt`, `Color.kt`, `Type.kt`, `SharedTransitionLocals.kt` | `StudyPlannerTheme`, `ExpressiveMotion` springs, `StudySemanticColors`, `GoogleSansFlexFamily` + `LocaleList("zh-Hant-TW")`, `MonoTimerTextStyle`, `studySharedBounds` (`SharedTransitionLayout` locals). |

### Data, Persistence, Calendar, Reminders & Domain
| Layer | File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|---|
| Repository (SSOT) | `data/repository/StudyRepository.kt` | Coordinates DAOs, Calendar sync, `deduplicateSyncedCalendarEventsDetailed`/`deduplicateSyncedCalendarEvents`, `deduplicateDedicatedCalendarEvents`, `removeExactDuplicateTasks`, `batchUpdateTasks`/`batchDeleteTasks`/`restoreTasks`, reminders, category CRUD, `restoreTask`, `deleteSemester`, backup export/import, and `StudyPlannerWidgetUpdater.requestUpdate`. |
| Room Schema (v10) | `data/local/StudyDatabase.kt` | Entities: `StudyTaskEntity`, `CourseScheduleEntity`, `PomodoroSessionEntity`, `TaskCategoryEntity`, `DistractionLogEntity`, `TaskTemplateEntity`, `SyncConflictEntity`. Migrations `1_2`..`9_10` (`seedDefaultCategories`/`seedDefaultTemplates` use `includeSyncColumns = false` in historical migrations). |
| Room Entities | `data/local/StudyEntities.kt` | `SyncConstants` + sync columns (`syncId`, `updatedAtMillis`, `isDeleted`, `syncDirtyState`, `lastCloudSyncedHash`, `lastUpdatedByDevice`, `taskSyncId`), `SyncConflictEntity`, plus existing domain tables. |
| Room DAOs | `data/local/StudyDaos.kt` | Active queries filter `isDeleted = 0`; dirty/syncId/soft-delete queries + `SyncConflictDao`; `TaskCategoryDao.deleteCategoryWithReassignment` marks dirty tasks. |
| Cloud Sync (Shared) | `shared/src/jvmCommonMain/kotlin/com/example/data/cloud/*`, `ui/cloud/*` | `CloudSyncModels`, `CloudSyncClient`, `CloudEntityMapper` (round-trips, SHA-256 hashes, JSON snapshots, Traditional Chinese diff summaries), `CloudSyncEngine` (initial merge, realtime batching, active Pomodoro sync, manual conflict resolution); `AuthScreen`, `CloudSyncStatusCard`, `SyncConflictDialog`, `SyncStatusBanner`. |
| Cloud Sync (Android) | `app/src/main/java/com/example/data/cloud/*` | `AndroidGoogleAuthHelper` (Credential Manager silent + interactive Google Sign-In, `FirebaseApp.getApps` guard for Robolectric), `FirebaseCloudSyncClient` (named Firestore DB `R.string.firestore_database_id`, `.snapshots()`, `FieldValue.delete()`), `FirestoreErrorHandler`. |
| Cloud Sync (Desktop) | `desktopApp/src/main/kotlin/com/example/desktop/cloud/*` | `DesktopCloudConfig` (env vars or `<dataDir>/cloud_sync.properties`), `DesktopOAuthAuthClient` (browser OAuth2 + PKCE S256 + `HttpServer` loopback + Firebase Auth REST), `DesktopRestCloudSyncClient` (JDK 17 `HttpClient` Firestore REST v1 `:commit`/`:runQuery`, adaptive polling). |
| Models / Enums | `data/model/StudyModels.kt` | `TaskCategory` (default keys + `KEY_OTHER`), `TaskPriority`, `TaskRecurrence` (incl. `BIWEEKLY`), `DistractionReason`, `PomodoroMode`, `ThemeMode`, `ThemePalette`, `ScreenOrientationMode`, `SyncPreferencesState` (onboarding, `pomodoroKeepScreenOn`, `pomodoroStrictFocusEnabled`). |
| App Preferences | `data/preferences/SyncPreferencesRepository.kt` | DataStore (`sync_preferences`): theme, orientation, selected/hidden calendars, pomodoro durations & focus behavior, focus goals, saved semesters, onboarding flag. |
| Calendar Sync | `data/calendar/CalendarSyncManager.kt`, `CalendarProviderDataSource.kt`, `CalendarSyncWorker.kt` | Two-way local `CalendarContract` sync; links matching unlinked events instead of inserting duplicates; attempts duplicate cleanup on all synced/visible calendars (`CalendarDedupResult` / `deduplicateCalendarEventsDetailed`) and reports OS-refused deletions transparently (`系統限制未刪 N 筆`). |
| Auto Backup | `data/backup/AutoBackupWorker.kt` | `AutoBackupRetention` (same-day overwrite + keep newest 7 managed JSON files), `AutoBackupScheduler` (WorkManager). |
| Glance Widgets & FileProvider | `widget/StudyPlannerWidget.kt`, `widget/TimetableWidget.kt`, `res/xml/file_paths.xml`, `res/xml/shortcuts.xml` | Interactive task check-off & Pomodoro toggle in `StudyPlannerWidget`, `TimetableWidget` (`StudyPlannerWidgetUpdater.requestUpdate`), App Shortcuts, `FileProvider` for ICS/PNG sharing. |
| Task Reminders & Weekly Recap | `data/reminder/TaskReminderScheduler.kt`, `TaskReminderWorker.kt`, `TaskReminderActionReceiver.kt`, `data/reminder/WeeklyRecapWorker.kt` | WorkManager due-time notifications + mark-complete action; `WeeklyRecapScheduler` Sunday evening recap notification. |
| Domain Logic | `domain/CsvTimetableParser.kt`, `ScheduleBatchParser.kt`, `NotesChecklistCodec.kt`, `FocusGoalCalculator.kt`, `SessionDeviationStats.kt`, `StudyBackupCodec.kt`, `TaskConflictDetector.kt`, `FreeGapFinder.kt`, `SpacedRepetitionHelper.kt`, `TimetablePngExporter.kt`, `IcsCalendarExporter.kt`, `RecurringTaskHelper.kt`, `StudyDigestCalculator.kt`, `ExamReadinessCalculator.kt`, `DistractionAnalyzer.kt`, `SemesterComparisonCalculator.kt`, `WeeklyRecapCalculator.kt`, `WeeklyRecapPngExporter.kt` | Pure Kotlin parsers/codecs/calculators + passive free-gap finder (no auto-scheduling), Ebbinghaus spaced repetition offsets, exam readiness & schedule health, distraction analyzer, semester comparison, weekly recap PNG renderer, weekly timetable PNG renderer, ICS exporter, recurring tasks, study digest/CSV export, and conflict/duplicate detection. |
| Formatters | `util/StudyFormatters.kt` | Date/time/duration/deviation/weekday formatting. |

---

## 3. High-Frequency `testTag` Reference

- **Bottom Nav / Rail**: `nav_tab_schedule`, `nav_tab_pomodoro`, `nav_tab_timetable`, `nav_tab_analytics`, `nav_tab_settings`, `nav_rail_toggle`, `nav_rail_fab`
- **Onboarding**: `onboarding_banner_card`, `onboarding_start_button`, `onboarding_dismiss_button`, `onboarding_wizard_sheet`, `onboarding_step_1`, `onboarding_step_2`, `onboarding_step_3`, `onboarding_semester_input`, `onboarding_sample_timetable_switch`, `onboarding_prev_button`, `onboarding_next_button`, `onboarding_finish_button`
- **Schedule**: `schedule_lazy_column`, `schedule_view_today`, `schedule_view_list`, `schedule_view_calendar`, `schedule_view_gantt`, `today_cross_module_card`, `today_timeline_header_card`, `today_timeline_empty_card`, `today_empty_add_button`, `today_course_<id>`, `today_task_<id>`, `today_task_check_<id>`, `today_task_focus_<id>`, `today_gap_card_<min>`, `today_gap_add_button_<min>`, `schedule_search_input`, `clear_schedule_search_button`, `open_schedule_filter_button`, `scan_duplicate_tasks_button`, `add_task_fab`, `add_task_split_menu_button`, `split_menu_batch_import`, `split_menu_categories`, `empty_add_task_button`, `task_swipe_<id>`, `task_card_<id>`, `task_check_<id>`, `task_select_<id>`, `task_focus_<id>`, `task_conflict_badge_<id>`, `task_recurrence_badge_<id>`, `task_pomodoro_badge_<id>`, `task_recurrence_biweekly`, `task_spaced_rep_none`, `task_spaced_rep_<preset>`, `open_template_library_button`, `apply_template_chip_<id>`, `save_as_template_button`, `delete_template_<id>`, `library_apply_template_<id>`, `custom_template_name_input`, `confirm_save_template_button`, `load_more_tasks_button`, `collapse_tasks_button`, `editor_delete_task_button`
- **Schedule Batch Edit / Multi-Select**: `selection_count_text`, `exit_selection_mode_button`, `toggle_select_all_button`, `batch_action_bar`, `batch_edit_button`, `batch_complete_button`, `batch_delete_button`, `confirm_batch_delete_button`, `batch_edit_sheet`, `batch_category_unchanged`, `batch_category_<key>`, `batch_priority_unchanged`, `batch_priority_<name>`, `batch_course_checkbox`, `batch_course_input`, `batch_status_unchanged/unfinished/completed`, `batch_sync_unchanged/enabled/disabled`, `apply_batch_edit_button`
- **Calendar View**: `monthly_calendar_card`, `open_calendar_filter_button`, `cal_cell_<date>`, `cal_conflict_dot_<date>`, `cal_day_conflict_banner`, `cal_task_shift_next_day_<id>`, `cal_load_more_button`, `cal_collapse_button`, `cal_task_swipe_<id>`, `cal_task_conflict_badge_<id>`
- **Gantt View**: `gantt_controls_card`, `gantt_chart_board`, `gantt_conflict_banner`, `gantt_bar_<id>`, `gantt_drag_delta_badge_<id>`, `gantt_conflict_icon_<id>`
- **Pomodoro**: `pomodoro_lazy_column`, `pomodoro_timer_text`, `pomodoro_fullscreen_button`, `bind_task_card`, `pomodoro_bound_checklist_card`, `complete_bound_task_button`, `pomodoro_goal_achieved_badge`, `pomodoro_goal_achieved_banner`, `pomodoro_distraction_button`, `fullscreen_distraction_button`, `distraction_reason_dialog`, `distraction_reason_<reason>`, `confirm_distraction_button`, `pomodoro_enhancements_card`, `pomodoro_auto_cycle_switch`, `pomodoro_dnd_switch`, `pomodoro_load_more_focus_button`, `pomodoro_collapse_focus_button`, `pomodoro_load_more_break_button`, `pomodoro_collapse_break_button`
- **Timetable**: `toggle_timetable_view_button`, `open_csv_import_button`, `add_course_button`, `open_semester_manager_button`, `delete_current_semester_button`, `semester_chip_<sem>`, `manage_semesters_button`, `export_ics_button`, `export_png_button`, `share_png_button`, `weekly_mode_compact`, `weekly_mode_timeline`, `weekly_export_png_button`, `weekly_share_png_button`, `weekly_timeline_grid`, `timetable_gap_schedule_button_<idx>`, `course_card_<id>`, `course_conflict_badge_<id>`, `course_absence_badge_<id>`, `course_detail_sheet`, `course_detail_start_pomodoro_button`, `course_task_start_pomodoro_<id>`, `course_absence_card`, `course_absence_dec_button`, `course_absence_inc_button`, `course_credits_input`, `course_max_absence_input`, `course_target_score_input`, `course_import_conflict_notice`, `course_conflict_warning_card`
- **Analytics**: `analytics_lazy_column`, `analytics_hero_card`, `analytics_range_0/1/2`, `analytics_custom_span_button`, `clear_custom_span_button`, `daily_focus_chart_card`, `focus_deviation_card`, `focus_recent_toggle_button`, `break_recent_toggle_button`, `analytics_session_row_<id>`, `category_donut_chart_card`, `category_completion_chart_card`, `weekly_course_chart_card`, `analytics_subject_error_card`, `analytics_focus_heatmap_card`, `analytics_digest_card`, `add_manual_focus_button`, `share_study_digest_button`, `export_analytics_csv_button`, `analytics_subject_focus_card`, `analytics_course_credit_card`, `analytics_exam_readiness_card`, `analytics_weekly_recap_card`, `weekly_recap_export_png_button`, `weekly_recap_share_png_button`, `analytics_distraction_card`, `analytics_semester_comparison_card`, `analytics_semester_delta_chip`, `manual_focus_dialog`
- **Settings**: `settings_lazy_column`, `settings_screen_title`, `export_backup_button`, `import_backup_button`, `auto_backup_switch`, `select_auto_backup_folder_button`, `settings_pomodoro_auto_cycle_switch`, `settings_pomodoro_dnd_switch`, `settings_keep_screen_on_switch`, `settings_strict_focus_switch`, `settings_desktop_always_on_top_switch`, `settings_desktop_close_to_tray_switch`, `reopen_onboarding_button`
- **Cloud Auth / Sync / Conflict**: `google_sign_in_button`, `cancel_sign_in_button`, `desktop_oauth_config_button`, `desktop_oauth_config_dialog`, `auth_error_banner`, `cloud_sync_status_card`, `open_sync_conflicts_button`, `cloud_sync_now_button`, `cloud_sign_out_button`, `confirm_cloud_sign_out_button`, `sync_conflict_dialog`, `conflict_keep_local_button`, `conflict_use_remote_button`, `conflict_keep_both_button`, `sync_conflict_banner`, `sync_status_banner`

---

## 4. Non-Obvious Gotchas (Save Debugging Time)

1. **Task Deletion vs Undo**: Tasks synced with a device calendar (`calendarEventId != null`) are soft-deleted (`pendingDelete = 1`) instead of removed immediately; `StudyRepository.restoreTask(task)` uses `OnConflictStrategy.REPLACE` so Undo (`"復原"`) restores the exact row ID and `calendarEventId`.
2. **Task Categories Fallback**: Both default and custom categories can be edited/deleted, EXCEPT `TaskCategory.KEY_OTHER` cannot be deleted while active tasks still reference it. Deleting any category reassigns its tasks to `OTHER` atomically in `TaskCategoryDao.deleteCategoryWithReassignment`.
3. **SwipeToDismissBox (M3 2024.09.00)**: `dismissState.progress` can read `1f` when `Settled`. Guard background rendering with `dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart`.
4. **Robolectric Coroutines & Touch Tests**:
   - Do NOT use `runBlocking` directly on the main thread when waiting for `PomodoroTimerController` `Dispatchers.IO` persistence; use `awaitMainCondition` in `StudyPlannerTest.kt` to pump `Shadows.shadowOf(Looper.getMainLooper()).idle()`.
   - When UI-testing tall `LazyColumn` items (e.g., `FocusDeviationCard`) or items near `ExpressiveFloatingToolbar`, call `.performScrollTo()` after `performScrollToNode(...)` and avoid swiping in the bottom FAB overlap zone.
5. **Notification Channel / Live Updates**: Android 16+ uses `Notification.ProgressStyle` + `setShortCriticalText`; keep notification channel changes compatible with pre-API 36 devices.
---

## 已完成強化紀錄
- **課表畫面 M3E 色彩、節奏與安全感精修（2026-12）**：移除學期列與單堂課程卡片外露的刪除圖示，改由左滑（`ExpressiveSegmentedSwipeItem`）、長按確認對話框及「管理」Bottom Sheet 操作；統一學期與星期膠囊使用 `primaryContainer` 主色焦點與圓潤形狀家族；TopAppBar 動作縮減為 3 項；課程卡片移除重複學期標籤，改為左側「加粗開始／弱化結束」時間欄＋依時長調整卡片高度＋時長膠囊，並於空堂 ≥40 分鐘處加入空堂／午休區隔線。
- **時程畫面 M3E 視覺與互動精修（2026-12）**：將右下角浮動工具列改為官方 `HorizontalFloatingToolbar` 並隨捲動收合（含 `add_task_fab` 收縮為純圖示）、`LazyColumn` 底部留白加至 `128.dp` 消除遮擋；`ScheduleOverviewCard` 右側補上 `CircularWavyProgressIndicator` 圓形進度環並移除重複「統計」捷徑；拉開深色模式 `surfaceContainer` / `surfaceContainerLow` 色階，並升級優先度徽章為高對比 `errorContainer`/`tertiaryContainer`；排程卡片勾選鈕與右側專注鈕改為 Squircle 動態形變元件，課程名稱移至標題下方副標。
- **CI 修復與五大功能升級（2026-12）**：
  - 修復 `ExpressiveComponents.kt` 在 Compose M3 1.5 的 `Unresolved reference 'ExposedDropdownMenu'`（補上顯式 `import androidx.compose.material3.ExposedDropdownMenu`）。
  - **任務卡片與通知雙向升級**：`StudyTaskRowContent` 補上高／中／低優先度「形狀＋圖示＋色彩」雙重指示與 `contentDescription`；`PomodoroNotificationHelper.kt` 精簡標題與動作按鈕（「暫停／繼續」、「紀錄」）。
  - **桌面小工具（Jetpack Glance 1.2.0）**：新增 `widget/StudyPlannerWidget.kt`、`res/xml/study_planner_widget_info.xml` 與 Manifest receiver，顯示今日專注進度、前 3 筆待辦並支援一鍵啟動番茄鐘（套用 Material 動態色彩）。
  - **番茄鐘進階專注體驗**：新增純本機 `AudioTrack` 合成 `PomodoroWhiteNoisePlayer.kt`（關閉／白噪音／粉紅／褐噪音與完成提示音），以及 `PomodoroEnhancementsCard.kt`（長休息自動循環進度點與免打擾設定快速跳轉）。
  - **學習統計深度洞察**：於 `SessionDeviationStats.kt` 新增 `FocusInsightsCalculator`，並於 `AnalyticsInsightCharts.kt` 新增「各科目預估誤差率」與「最常專注時段熱力圖」。
  - **定期本機自動備份**：新增 `data/backup/AutoBackupWorker.kt`（`AutoBackupScheduler`），搭配 `SyncScreen` SAF 資料夾選擇器（`OpenDocumentTree`）與 WorkManager 定期寫入 JSON 備份（每 12 小時／每日／每週）。
- **截圖與 M3 Foundations 修正（2026-12）**：修復 `PomodoroScreen` 今日統計卡 `EditorialNumericStyle` 折行爆版與「已暫停」重複膠囊；`MainActivity` 動態切換 `SystemBarStyle` 修復淺色模式狀態列圖示過淺；`AnalyticsCharts` 14 天 X 軸標籤改為不換行且保留首尾間距；`ExpressiveDropdownField` 升級為官方 `ExposedDropdownMenuBox`（等寬對齊＋無障礙焦點）；`TaskReminderWorker` 通知文案依 M3 Content Design 調整為短靜態標題＋動態內文＋精簡動作按鈕。
- **預測式返回與快捷整合**：`PomodoroScreen` 全螢幕退出與 `ScheduleScreen` FAB 選單已升級為 `PredictiveBackHandler`；新增 `PomodoroTileService` 系統快捷圖塊、`res/xml/locales_config.xml` 與 `strings.xml` 核心字串；`SyncScreen` 新增調色盤即時預覽卡，並移除舊版未使用圖示資源。
- **App 圖示已替換**：採用 IconKitchen 輸出之 Adaptive Icon（含 Android 13+ Monochrome 主題圖示與 `mdpi`–`xxxhdpi` 各解析度）及 Play Store 512×512 圖示。
- **番茄鐘計時環與浮動控制列**：已替換為官方 `CircularWavyProgressIndicator` 與 `HorizontalFloatingToolbar`（`ExpressiveFloatingToolbar`）＋ `ButtonDefaults.shapes()`。
- **寬螢幕導覽 FAB**：已於 `WideNavigationRail` header 加上可展開按鈕與快捷 FAB（`nav_rail_fab`）。

## 待辦與後續改善紀錄（Backlog）

- **番茄鐘 M3E 精修（`PomodoroScreen.kt`、`ExpressiveComponents.kt`）**：
  - **P0 版面壓迫與換行修正**：縮減計時環直徑（緊湊版 `252.dp → 216.dp`、寬螢幕 `216.dp → 196.dp`）、緊湊版 `LazyColumn` 垂直間距 `16.dp → 12.dp` 與 `bottom = 24.dp`，隱藏空白橫幅佔位，並將專注／休息的超時與提前偏差改為雙欄並列徽章，避免文字被導覽列裁切或孤立換行。
  - **P1 統一模式色彩角色**：於 `ExpressiveConnectedSegmentedRow` 新增可選 `checkedContainerColor`/`checkedContentColor` 參數，並新增 `pomodoroMode*Color` 輔助函式，讓 **專注（`primary` 暖珊瑚橘）**、**短休息（藍綠）**、**長休息（紫）** 整頁 Token（切換列、時長晶片、計時環、主按鈕、統計卡）隨模式同步切換。
  - **P2 形狀階層與控制解耦**：移除擠在一起的膠囊工具列，將「開始／暫停／繼續」獨立放大為 `RoundedCornerShape(24.dp)` 主按鈕（最小 `152×60.dp`），左右搭配 `52.dp` 圓形 `OutlinedIconButton`（重設）與 `FilledTonalIconButton`（完成／停止並紀錄）；時長預設晶片改用 `RoundedCornerShape(14.dp)` 與上方膠囊切換列做出形狀對比。
  - **字級與互動可辨識度**：計時數字改用 `displayLarge` ExtraBold 幾何無襯線搭配等寬數字（`tnum`），拉開環內模式標籤間距；關聯任務卡「結案」改為 `FilledTonalButton`。

- **統計與設定頁面 M3E 精修（`AnalyticsScreen.kt`、`AnalyticsCharts.kt`、`AnalyticsInsightCharts.kt`、`SyncScreen.kt`、`ExpressiveComponents.kt`）**：
  - **正向情緒色盤**：將統計頁「超時」與正向投入偏差由警示紅色（`error` / `errorContainer`）改為柔和強調色（`tertiary` / `tertiaryContainer`），「提前／中斷」改用低飽和 `secondaryContainer`，降低焦慮感。
  - **波浪進度條收斂與統一元件語言**：調降 `ExpressiveWavyProgressBar` 振幅與波長並於 `>= 100%` 時自動拉平；目標卡片新增「已達標 +N分」膠囊徽章，並將「類型完成率」改為同一套 `ExpressiveWavyProgressBar`。
  - **長條圖與熱力圖層次強化**：`DailyFocusBarChartCard` 選中長條加上淡色外光暈與 `2.dp` `primary` 描邊，軌道與數值條圓角一致；`FocusHeatmapCard` 補上格線邊框並提高低／中活躍度對比；核心 KPI 補上等寬數字 `tnum`。
  - **設定頁形狀階梯與 Switch／下拉選單質感**：頂部授權狀態卡改用 `CircleShape`／`28.dp` 區隔一般設定群組；四顆 `Switch` 全面導入高對比 `SwitchDefaults.colors`；「立即同步」按鈕提升至 `54.dp` 高；`ExpressiveDropdownField` 鎖定 `TextAlign.Start` 與 `maxLines = 1` + `Ellipsis` 防止窄螢幕裁切。

- **CI 編譯修復與 Node 24 工作流程升級（`AnalyticsScreen.kt`、`.github/workflows/`）**：
  - 修復 `AnalyticsScreen.kt` 漏匯入 `androidx.compose.foundation.shape.RoundedCornerShape` 導致的 `:app:compileDebugKotlin` 編譯錯誤（其餘所有檔案均已編譯通過）。
  - 將 `android-ci.yml` 與 `android-release.yml` 升級為 Node 24 原生支援版本：`actions/checkout@v5`、`actions/setup-java@v5`、`gradle/actions/setup-gradle@v5`、`actions/upload-artifact@v6`。

- **工作流程去重複與分頁測試修復（`.github/workflows/android-release.yml`、`StudyPlannerTest.kt`）**：
  - 移除 `android-release.yml` 的 `push.branches: [ main, master ]` 觸發條件，改為僅在推送 `v*` 版本標籤或手動 `workflow_dispatch` 時執行，避免一般提交每次同時觸發兩個 GitHub Actions。
  - 修復 `StudyPlannerTest` 的 `schedule list paginates tasks with load more and collapse buttons`：在窄螢幕 Robolectric 測試環境中改以 `performScrollTo().performSemanticsAction(SemanticsActions.OnClick)` 點擊 `load_more_tasks_button` 並等待 `collapse_tasks_button` 出現，避免點擊被浮動工具列遮擋。

- **統計頁面全螢幕左右滑動子頁面重構（`AnalyticsScreen.kt`、`AnalyticsCharts.kt`、`AnalyticsViewModel.kt`）**：
  - **移除 TopAppBar**：不再顯示「統計／分析」標題列，將整個畫面（除底部時間篩選列與導航列外）全部留給統計資料。
  - **6 大左右滑動子頁面（`HorizontalPager`）**：頂部配置精簡膠囊頁籤指示列，依序為 ① 達成率卡片、② 專注分析、③ 計時偏差、④ 類型分佈＋完成率＋誤差率、⑤ 熱力圖、⑥ 每週課時。
  - **計時偏差紀錄改為獨立 Modal Bottom Sheet**：點擊「查看全部專注／休息紀錄」後彈出可關閉的臨時視窗分別顯示所有紀錄（`focus_records_sheet` / `break_records_sheet`），取代原先卡片內就地展開。
  - **底部時間篩選群組＋自訂時間跨距**：保留 `近 7 天 / 近 14 天 / 近 30 天` 相連按鈕群組，並於右側整合日期圖示按鈕開啟「自訂時間跨距」對話框（支援快速天數與 1–365 天輸入，套用後顯示可清除的自訂範圍膠囊）。
  - 同步更新 `StudyPlannerTest.kt` 的統計分頁與 Modal 視窗測試斷言。

- **統計頁「每週課時」動態學期篩選列（`AnalyticsScreen.kt`、`AnalyticsViewModel.kt`）**：滑動至第 6 頁「每週課時」時，底部相連 `ButtonGroup` 會透過 `AnimatedContent` 自動切換為 **學期篩選**（`全部學期` + 課表內既有學期清單，學期超過 4 個時支援水平滑動），其餘頁面維持時間篩選與自訂跨距按鈕。

- **番茄鐘介面精簡與跨頁整併（`PomodoroScreen.kt`、`AnalyticsScreen.kt`、`AnalyticsViewModel.kt`、`SyncScreen.kt`、`SyncViewModel.kt`）**：
  - **統計併入分析頁**：將今日番茄鐘次數、專注時長與超時／提前偏差摘要移至「統計」第 1 頁（達成）下方的 `TodayPomodoroStatsCard`。
  - **設定併入設定頁**：將「長休息自動循環」與「專注中免打擾提醒（含系統勿擾跳轉）」併入設定頁 `PomodoroAndGoalsSettingsCard`，並移除番茄鐘 TopAppBar 的自訂時長按鈕。
  - **番茄鐘極簡與放大操作**：保留 **循環次數（下拉選單）** 與 **背景音場**；放大模式切換列（`56.dp`）、計時圓環（緊湊 `284.dp` / 寬螢幕 `288.dp`、數字 `56.sp`）與主控按鈕群組（「開始／暫停／繼續」`176×68.dp`、兩側圓形鈕 `60.dp`）；將關聯任務簡化為僅顯示事件名稱（或「自由專注」）的下拉選單。

- **統計分頁 Robolectric 測試修復（`StudyPlannerTest.kt`）**：新增 `waitForTagExists` 輔助函式，於 `analytics_page_tab_2`／`analytics_page_tab_3` 的捲動後元件（`focus_recent_toggle_button`、`category_completion_chart_card`）先等待節點存在再呼叫 `performScrollTo().assertIsDisplayed()`，解決 CI `:app:testDebugUnitTest` 2 項失敗。

- **番茄鐘下拉選單精簡並排（`PomodoroScreen.kt`）**：新增 `CompactPomodoroDropdownField`（`48.dp` 緊湊高度，`ExposedDropdownMenuBox` + `matchAnchorWidth = false`），將「關聯任務」與「循環次數」並排於同一列（寬度 `< 280.dp` 時自動改為上下排列），並收斂底部間距讓直式畫面免上下捲動。

- **Release 工作流程恢復自動觸發與缺少 Secrets 明確報錯（`.github/workflows/android-release.yml`）**：恢復 `push.branches: [ main, master ]` 觸發條件，並將簽章 Secrets 檢查改為逐項列出缺少名稱且直接 `exit 1`（寫入 Job Summary），避免未設定時誤顯示成功卻未建立 Release（`build-<run>-<sha>`）。

- **排程時段衝突檢測與完全重複自動清理（`domain/TaskConflictDetector.kt`、`StudyRepository.kt`、`ScheduleViewModel.kt`、`TaskEditorBottomSheet.kt`、`ScheduleScreen.kt`）**：
  - 新增純 Kotlin `TaskConflictDetector`，提供全欄位簽章比對（`contentSignature`，忽略 `id`/`updatedAtMillis`/`calendarEventId`）、保留最佳單筆策略（優先保留已連結日曆事件者，其次最舊 `id`）、未完成排程時段重疊檢測與批次匯入預檢。
  - `StudyRepository.removeExactDuplicateTasks()` 會將完全重複的排程刪到剩 1 筆；於 `ScheduleViewModel.init`、`saveTask`、`confirmBatchImport` 與 `importFullBackup`（覆蓋／合併）全面防止重複匯入與重複新增。
  - UI 新增時程卡片衝突徽章（`task_conflict_badge_<id>`）、編輯器即時重複警告（`task_duplicate_warning_card`）／時段衝突警告（`task_conflict_warning_card`），以及批次匯入重複略過／衝突提示（`import_duplicate_notice`、`import_conflict_notice`）。

- **全面體驗優化、專屬本機日曆去重、字體與架構模組化（2026-12）**：
  - **字體與語系對齊**：改採 bundled `Google Sans Flex`（`res/font/google_sans_flex.ttf`）負責英文與數字，全站 `TextStyle` 加上 `LocaleList("zh-Hant-TW")` 交由系統繁體中文 **Noto Sans CJK TC** 呈現中文（`font-util` 提供的 `noto_sans_tc.ttf` 僅含拉丁子集且缺 CJK 字形，已移除未使用的舊字型）；`res/xml/locales_config.xml` 收斂為 `zh-Hant-TW`，並於 `res/values/strings.xml` 補上衝突／去重文案資源。
  - **小工具即時更新與查詢最佳化**：`PomodoroSessionDao` 新增 `getTodayFocusSessions(dateKey)`；`StudyPlannerWidgetUpdater.requestUpdate(context)` 於任務、番茄鐘、備份與專注目標變更後自動觸發 `updateAll`。
  - **自動備份保留策略**：`AutoBackupWorker` 新增 `AutoBackupRetention`，同日重複執行改為直接覆寫同檔（`"wt"`），並自動清理最舊檔案最多保留 7 份。
  - **衝堂／撞課檢測與專屬本機日曆完全重複清理**：`TaskConflictDetector` 擴充課表衝堂、單日任務撞課（排除 >24 小時長週期專案）及日曆事件簽章去重；課表（`course_conflict_badge_<id>`、表單與匯入警示）、時程清單（`task_course_conflict_badge_<id>`）、月曆（`cal_task_conflict_badge_<id>`）、甘特圖（`gantt_conflict_icon_<id>`）皆已標示衝突。`CalendarProviderDataSource.deduplicateDedicatedCalendarEvents` 僅清理 App 專屬本機日曆（`StudyPlanner`）內的完全重複事件（絕不動到個人／外部日曆），同步與啟動／手動掃描（篩選器 `scan_duplicate_tasks_button`）皆會觸發。
  - **大型畫面模組化**：抽出 `ui/sync/SyncDialogs.kt`、`ui/timetable/TimetableSheets.kt`、`ui/pomodoro/PomodoroOverlayComponents.kt`。
  - **單元測試補強**：新增課表衝堂、任務撞課、專屬日曆重複清理、自動備份保留、`getTodayFocusSessions` 及手動掃描重複按鈕測試（依使用者指示保留原 `namespace = "com.example"` 與註解依賴）。

- **本機日曆同步完全重複全面整理與移除撞課顯示（2026-12）**：
  - `TaskConflictDetector` 新增 `findMatchingUnlinkedEvent`、`findCrossCalendarDuplicateEvents` 與 `deduplicateEventsForDisplay`。
  - `CalendarSyncManager.syncNow()` 先清理完全重複的 Room 排程（保護仍被保留排程引用的 `calendarEventId`），新增／重建遠端事件前優先連結既有完全相同事件；同步後會清理專屬本機日曆與已選取之可寫入同步日曆內部及跨日曆的完全重複事件（不動唯讀日曆）。
  - `CalendarProviderDataSource.deduplicateCalendarEvents` 支援多個可寫入日曆，`StudyRepository.deduplicateSyncedCalendarEvents()` 供啟動與手動掃描呼叫；`ScheduleViewModel` 與 `CalendarViewSection` 顯示層同步去重並比對原始／含分類前綴標題，避免出現雙胞胎項目。
  - 依使用者要求移除時程清單、月曆與甘特圖上的「撞課」顯示與 `courseConflictingTaskNames` 計算（保留課表衝堂與任務時段衝突提醒）。

- **全同步日曆重複清理嘗試與長按多選批量編輯排程（2026-12）**：
  - **全同步日曆嘗試去重**：`CalendarProviderDataSource` 新增 `CalendarDedupResult(deletedIds, blockedCount)` 與 `deduplicateCalendarEventsDetailed`，移除 Kotlin 端 `isWritable` 預先過濾，改對所有專屬／已選取／可見本機日曆嘗試刪除完全重複事件，若遭系統拒絕則安全捕捉並於同步／掃描結果顯示「`系統限制未刪 N 筆`」。
  - **長按多選與批量編輯**：`ScheduleScreen` 與 `CalendarViewSection` 支援長按（含觸覺回饋）進入多選模式，顯示上下文選取 `TopAppBar`（含 `PredictiveBackHandler` 返回退出、全選／取消全選、窄螢幕不裁切排版）、底部 `batch_action_bar`（批量編輯、快速切換完成狀態、確認刪除＋多筆「復原」Snackbar）。
  - **批量編輯表單**：新增 `ui/schedule/BatchEditTasksBottomSheet.kt`（`.weight(1f, fill = false)` 固定底部套用鈕），支援選擇性覆寫類型、優先順序、課程名稱、完成狀態與本機日曆同步；`StudyRepository.batchUpdateTasks` 僅修改指定欄位並自動重新排程提醒、清理完全重複與更新小工具。
  - **元件擴充與測試**：`ExpressiveSegmentedSwipeItem` 新增 `enableSwipe` 與 `border` 參數；`StudyPlannerTest.kt` 新增 `batchUpdateTasks`、`batchDeleteTasks`/`restoreTasks` 與長按批量改類型 UI 測試。

- **架構模組化、互動整合與上架整備（2026-12）**：
  - **無障礙 48dp 觸控補齊**：為 `AnalyticsScreen` 自訂時間跨距清除鈕（`clear_custom_span_button`）與 `TimetableComponents` 學期／星期膠囊補上 `Modifier.minimumInteractiveComponentSize()`。
  - **Widget 與 Quick Settings Tile 互動升級**：`StudyPlannerWidget` 每筆待辦可直接點擊帶 `EXTRA_POMODORO_TASK_ID` 與唯一 URI 開啟綁定該任務的番茄鐘；`PomodoroTileService` 支援直接切換計時開始／暫停並顯示剩餘時間與狀態。
  - **M3 Expressive SplitButton 與共享轉場**：`ScheduleScreen` 右下角升級為 `SplitButtonLayout`（`add_task_fab` + `add_task_split_menu_button` 展開 `split_menu_batch_import`／`split_menu_categories`）；`StudyPlannerApp` 透過 `SharedTransitionLayout` 與 `SharedTransitionLocals.kt`（`studySharedBounds`）串接時程任務專注鈕與番茄鐘關聯任務。
  - **大型檔案拆分**：將 `SyncSections.kt` 拆為 `SyncAppearanceSection.kt`、`SyncCalendarSection.kt`、`SyncPomodoroAndBackupSection.kt`；將 `ScheduleViewModel.kt` 批次匯入與日曆／甘特圖邏輯抽至 `ScheduleBatchImportDelegate.kt` 與 `ScheduleCalendarDelegate.kt`。
  - **系統備份規則與 ProGuard**：補齊 `res/xml/data_extraction_rules.xml` 與 `backup_rules.xml`（以白名單 `<include>` 僅納入 `study_planner.db` 與 `study_planner_prefs.preferences_pb`，自動排除過期的 `pomodoro_timer_state.preferences_pb` 並通過 `FullBackupContent` Lint 檢查），並於 `proguard-rules.pro` 補齊 Worker／Receiver／Service／Widget keep 規則。
  - **新增測試**：新增 `app/src/test/java/com/example/StudyPlannerEnhancementsTest.kt` 驗證 Widget Intent、Tile Service、AutoBackupScheduler、SplitButton、SharedTransition 與 48dp 觸控目標。
- **全面 UI/UX 與核心功能擴充（2026-12，不含 AI 助理）**：
  - **Room Schema 升級至 v8 (`MIGRATION_5_6`..`MIGRATION_7_8`)**：`StudyTaskEntity` 支援重複規則 (`recurrenceRule`)、預估番茄數 (`estimatedPomodoros`) 與父週期編號；`CourseScheduleEntity` 新增學分 (`credits`)、缺席次數 (`absenceCount`)、缺席上限 (`maxAbsenceLimit`) 與目標分數 (`targetScore`)；`SyncPreferencesState` 新增引導狀態與番茄鐘螢幕常亮／嚴格專注設定。
  - **今日時間軸、空檔整理與間隔複習**：新增 `ScheduleViewMode.TODAY`（`TodayTimelineSection` 整合今日課表、任務與被動空檔卡片）、`FreeGapFinder`（純計算空檔，已移除自動排程功能），以及編輯器「艾賓浩斯間隔複習」一鍵建立複習任務（`SpacedRepetitionHelper`）。
  - **番茄鐘自動化與專注品質升級**：`PomodoroDndHelper` 支援開始專注自動開啟勿擾並於結束／暫停還原；新增綁定任務 48dp 快速完成鈕、螢幕常亮與嚴格專注模式（切換背景自動暫停提示），以及每日目標達標即時徽章／橫幅。
  - **課表實用強化與桌面小工具互動**：支援學分統計、缺席加減警示、目標分數、空堂一鍵排入學習、ICS 行事曆匯出、`TimetablePngExporter` 週課表長圖匯出／分享、`TimetableWidget` 課表小工具，以及 `StudyPlannerWidget` 直接勾選完成任務與切換專注開關。
  - **統計雙欄化、學分專注與新手引導**：寬螢幕（`>= 600.dp`）統計頁面採用雙欄排版；新增「課程學分與專注時數」卡、`StudyDigestCalculator` 週報匯出／CSV、`ManualFocusSessionDialog` 手動補登，以及非侵入式三步驟新手引導（`OnboardingWizard` + 設定頁重開入口）。

- **全站 UI/UX 健檢與資料矛盾修正（2026-12）**：
  - **資料與狀態矛盾修復**：`StudyDigestCalculator.buildStudyDigest` 改以 `weeklyFocusMinutes >= weeklyGoalMinutes` 判斷本週達標（不再誤用統計區間 `totalMinutes`）並明確區分「近 N 天」與「本週（週一至週日）」；`TodayTimelineSection` 與 `CalendarViewSection` 強化去重合併（正規化標題＋時間重疊比對），優先採用 Room 課表／任務資料覆蓋過期同步副本，消除重複項目與教室矛盾。
  - **時程與甘特圖優化**：`ScheduleScreen` 為各 `ScheduleViewMode` 配置獨立 `LazyListState`（避免 `AnimatedContent` 共用捲動狀態造成甘特圖偏移或殘影），綁定當前視圖捲動自動收合 `HorizontalFloatingToolbar`、底部留白增至 `136.dp`、`LIST` 視圖移除重複篩選鈕並將 `scan_duplicate_tasks_button` 移至 SplitButton 選單；`ScheduleOverviewCard` 移除重複線性進度條；`StudyTaskRowContent` 修復「順延」按鈕直排換行（`maxLines = 1, softWrap = false`）並簡化低優先度徽章；`GanttViewSection` 加寬左側欄位至 `158.dp`（兩行標題）、新增類型篩選向右捲動提示，短任務條改為清晰方塊（`minWidth = 48.dp`, `10.dp` 圓角）；`CategoryManagerBottomSheet` 將「兜底」改為「預設」、淡化垃圾桶圖示；`Color.kt` 將「深海藍」替換為高區隔「苔蘚綠」；`TaskFilterBottomSheet` 正規化課程全半形括號顯示。
  - **番茄鐘修正**：音量 `Slider` 明確設定 `SliderDefaults.colors`（消除 5% 看似滿條錯誤）；「關聯任務」改為開啟強化版可搜尋 `ModalBottomSheet`（`pomodoro_task_picker_search`、`bind_task_free`、`bind_task_<id>`），統一循環次數文案為「每 N 次長休」。
  - **課表與統計重構**：`TimetableComponents` 統一時長標籤為中文格式（`StudyFormatters.formatDurationMinutes`）、週視圖操作列改為不截斷圖示鈕＋滑動提示並調整欄寬與 3 行標題；`AnalyticsScreen` 將時間／學期篩選收進頂部單行下拉晶片列（釋放底部空間）、`DailyFocusBarChartCard` 補上區間標題與 Y 軸刻度、`ExpressiveWavyProgressBar` 於 `<15%` 改用圓角線性進度條、`ManualFocusSessionDialog` 補上小標題與 2×3 等寬預設時長、`CourseCreditFocusCard` 支援點擊前往課表設定。
  - **設定與文案一致性**：`SyncCalendarSection` 新增 `PermissionsStatusCard` 合併通知／即時動態與日曆權限為單卡標準列表列；`SyncAppearanceSection` 色盤預覽改為圓角矩形方塊並統一全形括號；`StudyFormatters.formatDeviationSeconds` 改為「準時（0 秒）」。
- **類型管理彈窗與單元測試修復（2026-12）**：將 `CategoryManagerBottomSheet` 新增／編輯表單整合進 `LazyColumn`（搭配 `weight(1f, fill = false)` 與點選編輯自動捲動至頂部），避免小螢幕或鍵盤開啟時類型清單高度被壓縮至 `0dp` 造成無法顯示與 `performScrollToNode` 卡死；同步修正 `StudyPlannerTest` 甘特圖捲動斷言與全學期刪除測試的跨測試課程清理，確保整套單元與 UI 測試可穩定執行通過。
- **Kotlin Multiplatform Windows 桌面版（2026-12）**：
  - **模組拆分**：共用資料層（Room KMP v9 + `sqlite-bundled`）、DataStore Core、純 Kotlin Domain、Repository、ViewModels、Theme、通用元件與完整五大分頁 Compose UI 已遷移至 `:shared`（`commonMain` / `jvmCommonMain` / `androidMain` / `desktopMain`）；Android 專屬 `CalendarContract`、Glance Widgets、Quick Settings Tile、Foreground Service + Live Updates、WorkManager 與 Robolectric 測試保留於 `:app`；Windows 入口實作於 `:desktopApp`。
  - **平台橋接與資源**：`PlatformCapabilities` 與 `PlatformUiBridges` 抽象動態色彩、預測式返回、系統權限／勿擾、原生存取檔對話框（Android SAF / Desktop AWT `FileDialog` + `JFileChooser`）及分享（Android `FileProvider` / Desktop 剪貼簿與開啟圖片）；字型與空狀態圖檔改由 CMP `com.example.shared.resources.Res` 載入，並於 `:shared` 啟用 `androidResources { enable = true }` 確保 Android 資源正常打包。
  - **桌面端功能（`:desktopApp`）**：實作 `DesktopAppContainer`（Windows `%LOCALAPPDATA%\StudyPlanner` SQLite + DataStore）、`DesktopPomodoroController`（壁鐘目標時間戳、超時通知、白噪音淡出、自動寫入專注紀錄）、`DesktopAudioPlayer`（`javax.sound.sampled` 白／粉／褐噪音與完成提示音）、`Main.kt`（1200×800 預設 / 480×640 最小視窗、`WideNavigationRail`、系統匣 `Tray` 即時倒數 tooltip 與快捷選單、Toast 通知、`desktopAlwaysOnTop`、`desktopCloseToTray` 與自訂 `icon.ico`／`icon.png`）。
  - **設定與測試**：`SyncAppearanceSection` 加入桌面視窗選項（`settings_desktop_always_on_top_switch`、`settings_desktop_close_to_tray_switch`），`SyncScreen` 依 `PlatformCapabilities` 平衡雙欄排版並隱藏僅 Android 支援項目；新增 `DesktopSharedTests`、`DesktopPomodoroControllerTest`、`.github/workflows/android-ci.yml` 的 `desktop_check` Job 與 `.github/workflows/windows-release.yml`（`windows-latest` 打包 MSI/EXE）。
  - **注意**：`TodayTimelineEntry` 與 `buildTodayTimelineEntries` 為跨模組 Android 測試而設為 `public`。
- **即時跨裝置同步（Android + Windows 桌面版）與自動編譯 Windows `.exe` 至 Release（2026-12）**：
  - **Firebase Firestore & Google Sign-In**：部署零信任 `firestore.rules`（Named DB `ai-studio-android-de92be4f-3764-4a71-8ac8-21b88d261402`）；Android 使用 Jetpack Credential Manager（`GetGoogleIdOption` / `GetSignInWithGoogleOption`）與 `FirebaseCloudSyncClient`（`.snapshots()`），嚴禁匿名登入或密碼登入；Windows 桌面版使用 `DesktopOAuthAuthClient`（瀏覽器 OAuth2 + PKCE S256 + `HttpServer` loopback + Firebase Auth REST）與 `DesktopRestCloudSyncClient`（Firestore REST v1 `:commit`/`:runQuery`）。
  - **Room Schema v10（`MIGRATION_9_10`）**：為所有同步資料表加上 `syncId`（唯一索引）、`updatedAtMillis`、`isDeleted`、`syncDirtyState`、`lastCloudSyncedHash`、`lastUpdatedByDevice` 與關聯欄位 `taskSyncId`，並新增 `sync_conflicts` 資料表；同時修正 `MIGRATION_4_5`/`MIGRATION_8_9` seeders（`includeSyncColumns = false`）以確保舊版資料庫可無痛升級至 v10。
  - **全資料即時合併與手動衝突提示**：首次登入自動合併本機與雲端（任務、分類、範本、課表、番茄鐘紀錄、分心紀錄、偏好設定與進行中番茄鐘倒數狀態，裝置專屬欄位保留本機）；離線同時修改同一筆資料時彈出 `SyncConflictDialog`（`保留本機` / `採用雲端` / `兩者都保留`）。
  - **Robolectric 保護與測試**：`StudyPlannerApplication`、`MainActivity` 與 `AndroidGoogleAuthHelper` 以 `FirebaseApp.getApps(context).isNotEmpty()` 區分未執行 `FirebaseInitProvider` 的 Robolectric 測試環境；新增 `shared/src/desktopTest/kotlin/com/example/CloudSyncTests.kt`，並修復 `StudyPlannerTest` / `StudyPlannerEnhancementsTest` 遷移清單與重複 `syncId` 測試案例（Android 71/71 與 Desktop 測試全數通過）。
  - **Desktop OAuth 設定**：支援透過環境變數（`DESKTOP_GOOGLE_OAUTH_CLIENT_ID`、`DESKTOP_GOOGLE_OAUTH_CLIENT_SECRET`、`FIREBASE_WEB_API_KEY`）、`<dataDir>/cloud_sync.properties` 或登入頁設定對話框（`desktop_oauth_config_dialog`）注入，無硬編碼金鑰。
  - **CI / Release 工作流程（`.github/workflows/android-ci.yml`）**：整合 `build_windows_exe`（`windows-latest` 編譯 `.exe` 安裝檔）與 `publish_release`（`softprops/action-gh-release@v2`），自動將 Android APK 與 Windows `.exe` 一併發布至 GitHub Release。

## 待處理後續事項
1. **實體機／Release 混淆實測**：於正式環境測試 `./gradlew :app:assembleRelease`（含 R8 與上傳金鑰）驗證通知、WorkManager 與桌面小工具實際行為。
2. **Windows 安裝檔實測**：推送 `v*` 標籤或手動觸發 `windows-release.yml` 於 `windows-latest` 產出 `.msi` 與 `.exe` 並於 Windows 實機確認系統匣通知與音訊輸出。
3. **多語系與套件命名空間（依需求選做）**：若未來對外提供英文版或公開專案，可再規劃字串抽離至 `strings.xml` 及重構 `com.example` 套件路徑。
