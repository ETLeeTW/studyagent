# StudyPlanner（「學程規劃」）Agent Codebase Map

> **Purpose**: Read this file first before searching or reading source files. Locate exact files, symbols, `testTag`s, persistence schemas, and build/test commands in one pass to minimize token usage.

> **MANDATORY DOC-SYNC RULE FOR ALL AGENTS**: Whenever you add, modify, remove, or refactor features, screens, ViewModels, database schemas/migrations, `testTag`s, background services/receivers, or test workflows, you **MUST update BOTH `AGENTS.md` (agent index) AND `README.md` (human documentation)** in the same task before finishing!

---

## 1. Project Snapshot & Commands

- **Package / Namespace**: `com.example` (`applicationId = "com.aistudio.studyplanner.krmvtz"`)
- **Stack**: Kotlin + Jetpack Compose + Material 3 (`composeBom = 2026.12.00`) + Navigation Compose + Room (`version = 5`, KSP) + DataStore Preferences + WorkManager + Coroutines/Flow.
- **SDK**: `compileSdk = 37.1`, `targetSdk = 37`, `minSdk = 24`.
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
- `composeBom` is `2026.12.00` — uses official Material 3 Expressive APIs (`MaterialExpressiveTheme`, `MotionScheme.expressive()`, `ShortNavigationBar`, `WideNavigationRail`, `MediumFlexibleTopAppBar`, `ToggleButton`/`ButtonGroupDefaults`, `LinearWavyProgressIndicator`, `LoadingIndicator`, `HorizontalFloatingToolbar`, `ButtonDefaults.shapes()`) with `LocalIsDarkTheme` for dark-mode semantic color contrast.

---

## 2. Feature → File Map ("Where to Edit")

### App Shell, Entry & DI
| Area | File (`app/src/main/java/com/example/...`) | Key Symbols / Responsibility |
|---|---|---|
| Singletons & App init | `StudyPlannerApplication.kt` | Lazy `database`, `preferencesRepository`, `calendarSyncManager`, `repository`, `pomodoroController` (eagerly warmed in `onCreate`). |
| Activity & Intent routing | `MainActivity.kt` | Edge-to-edge, orientation lock from DataStore, `EXTRA_INITIAL_TAB`, `EXTRA_POMODORO_TASK_ID`. |
| Bottom Bar / Nav Rail | `ui/StudyPlannerApp.kt` | `NAV_TABS`, `ROUTE_SCHEDULE/POMODORO/TIMETABLE/ANALYTICS/SETTINGS`, shared VMs, adaptive `ShortNavigationBar` vs expandable `WideNavigationRail` (`>= 600.dp`, `nav_rail_toggle`). |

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
- **Settings**: `settings_screen_title`, `export_backup_button`, `import_backup_button`, `auto_backup_switch`, `select_auto_backup_folder_button`
- **Analytics (Insights)**: `analytics_subject_error_card`, `analytics_focus_heatmap_card`
- **Pomodoro (Enhancements)**: `pomodoro_enhancements_card`, `pomodoro_auto_cycle_switch`, `pomodoro_dnd_switch`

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

1. **字體資源補齊（高優先）**
   - `res/font/` 目前僅有單一 `FontWeight.Normal` 的 `plus_jakarta_sans.ttf` 與 `jetbrains_mono.ttf`；需於本機補入 **Variable Font**（或 `Medium`/`SemiBold`/`Bold` 靜態字重）與繁體中文 **`Noto Sans TC`** 配對，並同步更新 `ui/theme/Type.kt`。
2. **套件名稱重構與未使用依賴清理（中優先）**
   - 正式發布前將預設 `namespace = "com.example"` 重構為正式套件名（同步更新 Manifest 與測試）。
   - 清理 `app/build.gradle.kts` 內註解掉且未使用的依賴（Firebase、CameraX、Retrofit、Moshi），但務必保留 `signingConfigs` / `signingConfig`。
3. **番茄鐘計時環與浮動控制列（中優先）**
   - 將 `PomodoroScreen.kt` 內手刻的 `Canvas` 倒數環評估替換為官方 `CircularWavyProgressIndicator`，並導入已備好的 `ExpressiveFloatingToolbar`（`HorizontalFloatingToolbar`）作為底部快捷控制列。
4. **互動與版型進階優化（中低優先）**
   - `SharedTransitionLayout` 串接「時程任務卡片 → 番茄鐘專注畫面」的連續形變轉場。
   - 評估將成對主次動作（例如匯出／匯入、新增／批次匯入）升級為官方 `SplitButtonLayout`。
   - 為 `WideNavigationRail` 頂部加上新增任務 FAB，提升平板單手操作效率。
5. **驗證與測試補強（高優先）**
   - 於本機 Android SDK 或 GitHub Actions 執行 `./gradlew :app:testDebugUnitTest`，確認升級後的官方 M3E API（`MaterialExpressiveTheme`、`ShortNavigationBar`、`WideNavigationRail`、`MediumFlexibleTopAppBar`）編譯與 Robolectric 測試全數通過。
   - 補上深／淺色模式與 `MediumFlexibleTopAppBar` 捲動收折行為的 UI 測試。
