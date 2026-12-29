package com.example.ui

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.ViewWeek
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import androidx.compose.runtime.key
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.CloudAuthState
import com.example.data.cloud.CloudSyncEngine
import com.example.data.cloud.CloudSyncUiSnapshot
import com.example.platform.rememberResolvedStudyAppDependencies
import com.example.ui.analytics.AnalyticsScreen
import com.example.ui.analytics.AnalyticsViewModel
import com.example.ui.cloud.AuthScreen
import com.example.ui.cloud.SyncConflictDialog
import com.example.ui.cloud.SyncStatusBanner
import com.example.ui.pomodoro.PomodoroScreen
import com.example.ui.pomodoro.PomodoroViewModel
import com.example.ui.schedule.ScheduleScreen
import com.example.ui.schedule.ScheduleViewModel
import com.example.ui.sync.SyncScreen
import com.example.ui.sync.SyncViewModel
import com.example.ui.theme.LocalAnimatedVisibilityScope
import com.example.ui.theme.LocalSharedTransitionScope
import com.example.ui.timetable.TimetableScreen
import com.example.ui.timetable.TimetableViewModel
import kotlinx.coroutines.launch

const val ROUTE_SCHEDULE = "schedule"
const val ROUTE_POMODORO = "pomodoro"
const val ROUTE_TIMETABLE = "timetable"
const val ROUTE_ANALYTICS = "analytics"
const val ROUTE_SETTINGS = "settings"

private data class NavTab(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val NAV_TABS =
  listOf(
    NavTab(
      route = ROUTE_SCHEDULE,
      label = "時程",
      selectedIcon = Icons.AutoMirrored.Filled.EventNote,
      unselectedIcon = Icons.AutoMirrored.Outlined.EventNote,
      testTag = "nav_tab_schedule",
    ),
    NavTab(
      route = ROUTE_POMODORO,
      label = "番茄鐘",
      selectedIcon = Icons.Filled.Timer,
      unselectedIcon = Icons.Outlined.Timer,
      testTag = "nav_tab_pomodoro",
    ),
    NavTab(
      route = ROUTE_TIMETABLE,
      label = "課表",
      selectedIcon = Icons.Filled.ViewWeek,
      unselectedIcon = Icons.Outlined.ViewWeek,
      testTag = "nav_tab_timetable",
    ),
    NavTab(
      route = ROUTE_ANALYTICS,
      label = "統計",
      selectedIcon = Icons.Filled.BarChart,
      unselectedIcon = Icons.Outlined.BarChart,
      testTag = "nav_tab_analytics",
    ),
    NavTab(
      route = ROUTE_SETTINGS,
      label = "設定",
      selectedIcon = Icons.Filled.Settings,
      unselectedIcon = Icons.Outlined.Settings,
      testTag = "nav_tab_settings",
    ),
  )

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StudyPlannerApp(
  requestedTab: String? = null,
  requestedPomodoroTaskId: Long? = null,
  requestedOpenAddTask: Boolean = false,
  onRequestedTabConsumed: () -> Unit = {},
) {
  val deps = rememberResolvedStudyAppDependencies()
  val cloudEngine = deps.cloudSyncEngine
  if (cloudEngine != null) {
    val cloudState by cloudEngine.uiState.collectAsStateWithLifecycle()
    val authScope = rememberCoroutineScope()
    val currentUser = cloudState.currentUser
    if (currentUser == null) {
      AuthScreen(
        uiState = cloudState,
        initialDesktopConfig = remember(cloudEngine) { cloudEngine.client.currentDesktopOAuthConfig() },
        onSignInClick = { authScope.launch { cloudEngine.signInWithGoogle() } },
        onCancelSignIn = { cloudEngine.cancelInteractiveSignIn() },
        onSaveDesktopConfig = { cfg -> cloudEngine.saveDesktopOAuthConfig(cfg) },
      )
      return
    }
    key(currentUser.uid) {
      StudyPlannerAuthenticatedContent(
        sessionKey = currentUser.uid,
        cloudEngine = cloudEngine,
        cloudState = cloudState,
        requestedTab = requestedTab,
        requestedPomodoroTaskId = requestedPomodoroTaskId,
        requestedOpenAddTask = requestedOpenAddTask,
        onRequestedTabConsumed = onRequestedTabConsumed,
      )
    }
  } else {
    StudyPlannerAuthenticatedContent(
      sessionKey = "local",
      cloudEngine = null,
      cloudState = null,
      requestedTab = requestedTab,
      requestedPomodoroTaskId = requestedPomodoroTaskId,
      requestedOpenAddTask = requestedOpenAddTask,
      onRequestedTabConsumed = onRequestedTabConsumed,
    )
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StudyPlannerAuthenticatedContent(
  sessionKey: String,
  cloudEngine: CloudSyncEngine?,
  cloudState: CloudSyncUiSnapshot?,
  requestedTab: String?,
  requestedPomodoroTaskId: Long?,
  requestedOpenAddTask: Boolean,
  onRequestedTabConsumed: () -> Unit,
) {
  val deps = rememberResolvedStudyAppDependencies()
  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_SCHEDULE
  val appScope = rememberCoroutineScope()

  val scheduleViewModel: ScheduleViewModel =
    viewModel(key = "schedule_$sessionKey") { ScheduleViewModel(deps.repository) }
  val pomodoroViewModel: PomodoroViewModel =
    viewModel(key = "pomodoro_$sessionKey") { PomodoroViewModel(deps.repository, deps.pomodoroController) }
  val timetableViewModel: TimetableViewModel =
    viewModel(key = "timetable_$sessionKey") { TimetableViewModel(deps.repository) }
  val analyticsViewModel: AnalyticsViewModel =
    viewModel(key = "analytics_$sessionKey") { AnalyticsViewModel(deps.repository) }
  val syncViewModel: SyncViewModel =
    viewModel(key = "sync_$sessionKey") { SyncViewModel(deps.repository) }

  var pendingAddTaskCourse by remember { mutableStateOf<String?>(null) }
  var pendingAddTaskStartMillis by remember { mutableStateOf<Long?>(null) }
  var pendingAddTaskDueMillis by remember { mutableStateOf<Long?>(null) }
  var openAddTaskSignal by remember { mutableIntStateOf(0) }
  var showConflictDialog by remember { mutableStateOf(false) }
  var lastPromptedConflictCount by remember { mutableIntStateOf(0) }

  val conflictCount = cloudState?.conflictCount ?: 0
  LaunchedEffect(conflictCount) {
    if (conflictCount > lastPromptedConflictCount) {
      showConflictDialog = true
    } else if (conflictCount == 0) {
      showConflictDialog = false
    }
    lastPromptedConflictCount = conflictCount
  }

  fun navigateToTab(route: String) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  LaunchedEffect(requestedTab, requestedPomodoroTaskId, requestedOpenAddTask) {
    val target = requestedTab
    val targetTaskId = requestedPomodoroTaskId
    if (targetTaskId != null && targetTaskId > 0L) {
      pomodoroViewModel.bindTaskById(targetTaskId)
    }
    if (requestedOpenAddTask) {
      pendingAddTaskCourse = null
      pendingAddTaskStartMillis = null
      pendingAddTaskDueMillis = null
      openAddTaskSignal += 1
      navigateToTab(ROUTE_SCHEDULE)
      onRequestedTabConsumed()
    } else if (target != null && NAV_TABS.any { it.route == target }) {
      navigateToTab(target)
      onRequestedTabConsumed()
    } else if (targetTaskId != null && targetTaskId > 0L) {
      navigateToTab(ROUTE_POMODORO)
      onRequestedTabConsumed()
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 600.dp

    if (useRail) {
      val railState = rememberWideNavigationRailState()
      val railScope = rememberCoroutineScope()
      val isRailExpanded = railState.targetValue == WideNavigationRailValue.Expanded
      Row(modifier = Modifier.fillMaxSize()) {
        WideNavigationRail(
          state = railState,
          header = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              IconButton(
                onClick = {
                  railScope.launch {
                    if (isRailExpanded) railState.collapse() else railState.expand()
                  }
                },
                modifier = Modifier.testTag("nav_rail_toggle"),
              ) {
                Icon(
                  imageVector =
                    if (isRailExpanded) Icons.AutoMirrored.Filled.MenuOpen else Icons.Filled.Menu,
                  contentDescription = if (isRailExpanded) "收合側邊導覽列" else "展開側邊導覽列",
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              FloatingActionButton(
                onClick = {
                  pendingAddTaskCourse = null
                  pendingAddTaskStartMillis = null
                  pendingAddTaskDueMillis = null
                  openAddTaskSignal += 1
                  navigateToTab(ROUTE_SCHEDULE)
                },
                elevation = FloatingActionButtonDefaults.bottomAppBarFabElevation(),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.testTag("nav_rail_fab"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Add,
                  contentDescription = "前往時程新增任務",
                )
              }
            }
          },
          colors =
            WideNavigationRailDefaults.colors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
          windowInsets =
            WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
        ) {
          NAV_TABS.forEach { tab ->
            val selected = currentRoute == tab.route
            WideNavigationRailItem(
              railExpanded = isRailExpanded,
              selected = selected,
              onClick = { navigateToTab(tab.route) },
              icon = {
                if (tab.route == ROUTE_SETTINGS && conflictCount > 0) {
                  BadgedBox(badge = { Badge { Text(conflictCount.toString()) } }) {
                    Icon(
                      imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                      contentDescription = tab.label,
                    )
                  }
                } else {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                  )
                }
              },
              label = { Text(tab.label) },
              modifier = Modifier.testTag(tab.testTag),
            )
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
          Column(modifier = Modifier.widthIn(max = 1040.dp).fillMaxSize()) {
            if (cloudState != null) {
              SyncStatusBanner(
                uiState = cloudState,
                onConflictClick = { showConflictDialog = true },
              )
            }
            StudyNavHost(
              navController = navController,
              scheduleViewModel = scheduleViewModel,
              pomodoroViewModel = pomodoroViewModel,
              timetableViewModel = timetableViewModel,
              analyticsViewModel = analyticsViewModel,
              syncViewModel = syncViewModel,
              cloudEngine = cloudEngine,
              cloudState = cloudState,
              onOpenConflicts = { showConflictDialog = true },
              pendingAddTaskCourse = pendingAddTaskCourse,
              pendingAddTaskStartMillis = pendingAddTaskStartMillis,
              pendingAddTaskDueMillis = pendingAddTaskDueMillis,
              openAddTaskSignal = openAddTaskSignal,
              onConsumeAddTaskRequest = {
                pendingAddTaskCourse = null
                pendingAddTaskStartMillis = null
                pendingAddTaskDueMillis = null
                openAddTaskSignal = 0
              },
              onCreateTaskForCourse = { courseName ->
                pendingAddTaskCourse = courseName
                pendingAddTaskStartMillis = null
                pendingAddTaskDueMillis = null
                openAddTaskSignal += 1
                navigateToTab(ROUTE_SCHEDULE)
              },
              onScheduleTaskInWindow = { startMs, dueMs ->
                pendingAddTaskCourse = null
                pendingAddTaskStartMillis = startMs
                pendingAddTaskDueMillis = dueMs
                openAddTaskSignal += 1
                navigateToTab(ROUTE_SCHEDULE)
              },
              onStartPomodoroForCourse = { courseName, taskId ->
                if (taskId != null) {
                  pomodoroViewModel.bindTaskById(taskId)
                } else {
                  pomodoroViewModel.preselectCourseForFocus(courseName)
                }
                navigateToTab(ROUTE_POMODORO)
              },
              onNavigateToTab = ::navigateToTab,
              modifier = Modifier.weight(1f).fillMaxSize(),
            )
          }
        }
      }
    } else {
      Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
          ShortNavigationBar(
            windowInsets = WindowInsets.navigationBars,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
          ) {
            NAV_TABS.forEach { tab ->
              val selected = currentRoute == tab.route
              ShortNavigationBarItem(
                selected = selected,
                onClick = { navigateToTab(tab.route) },
                icon = {
                  if (tab.route == ROUTE_SETTINGS && conflictCount > 0) {
                    BadgedBox(badge = { Badge { Text(conflictCount.toString()) } }) {
                      Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tab.label,
                      )
                    }
                  } else {
                    Icon(
                      imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                      contentDescription = tab.label,
                    )
                  }
                },
                label = { Text(tab.label) },
                modifier = Modifier.testTag(tab.testTag),
              )
            }
          }
        },
      ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          if (cloudState != null) {
            SyncStatusBanner(
              uiState = cloudState,
              onConflictClick = { showConflictDialog = true },
            )
          }
          StudyNavHost(
            navController = navController,
            scheduleViewModel = scheduleViewModel,
            pomodoroViewModel = pomodoroViewModel,
            timetableViewModel = timetableViewModel,
            analyticsViewModel = analyticsViewModel,
            syncViewModel = syncViewModel,
            cloudEngine = cloudEngine,
            cloudState = cloudState,
            onOpenConflicts = { showConflictDialog = true },
            pendingAddTaskCourse = pendingAddTaskCourse,
            pendingAddTaskStartMillis = pendingAddTaskStartMillis,
            pendingAddTaskDueMillis = pendingAddTaskDueMillis,
            openAddTaskSignal = openAddTaskSignal,
            onConsumeAddTaskRequest = {
              pendingAddTaskCourse = null
              pendingAddTaskStartMillis = null
              pendingAddTaskDueMillis = null
              openAddTaskSignal = 0
            },
            onCreateTaskForCourse = { courseName ->
              pendingAddTaskCourse = courseName
              pendingAddTaskStartMillis = null
              pendingAddTaskDueMillis = null
              openAddTaskSignal += 1
              navigateToTab(ROUTE_SCHEDULE)
            },
            onScheduleTaskInWindow = { startMs, dueMs ->
              pendingAddTaskCourse = null
              pendingAddTaskStartMillis = startMs
              pendingAddTaskDueMillis = dueMs
              openAddTaskSignal += 1
              navigateToTab(ROUTE_SCHEDULE)
            },
            onStartPomodoroForCourse = { courseName, taskId ->
              if (taskId != null) {
                pomodoroViewModel.bindTaskById(taskId)
              } else {
                pomodoroViewModel.preselectCourseForFocus(courseName)
              }
              navigateToTab(ROUTE_POMODORO)
            },
            onNavigateToTab = ::navigateToTab,
            modifier = Modifier.weight(1f).fillMaxSize(),
          )
        }
      }
    }
  }

  if (showConflictDialog && cloudEngine != null && cloudState != null && cloudState.unresolvedConflicts.isNotEmpty()) {
    SyncConflictDialog(
      conflicts = cloudState.unresolvedConflicts,
      onResolve = { conflictId, resolution ->
        appScope.launch { cloudEngine.resolveConflict(conflictId, resolution) }
      },
      onDismiss = { showConflictDialog = false },
    )
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun StudyNavHost(
  navController: NavHostController,
  scheduleViewModel: ScheduleViewModel,
  pomodoroViewModel: PomodoroViewModel,
  timetableViewModel: TimetableViewModel,
  analyticsViewModel: AnalyticsViewModel,
  syncViewModel: SyncViewModel,
  cloudEngine: CloudSyncEngine?,
  cloudState: CloudSyncUiSnapshot?,
  onOpenConflicts: () -> Unit,
  pendingAddTaskCourse: String?,
  pendingAddTaskStartMillis: Long?,
  pendingAddTaskDueMillis: Long?,
  openAddTaskSignal: Int,
  onConsumeAddTaskRequest: () -> Unit,
  onCreateTaskForCourse: (String) -> Unit,
  onScheduleTaskInWindow: (Long, Long) -> Unit,
  onStartPomodoroForCourse: (String, Long?) -> Unit,
  onNavigateToTab: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val expressiveMotion = MotionScheme.expressive()
  val navScope = rememberCoroutineScope()
  SharedTransitionLayout(modifier = modifier) {
    CompositionLocalProvider(LocalSharedTransitionScope provides this) {
      NavHost(
        navController = navController,
        startDestination = ROUTE_SCHEDULE,
        modifier = Modifier.fillMaxSize(),
        enterTransition = {
          fadeIn(animationSpec = expressiveMotion.defaultEffectsSpec()) +
            scaleIn(
              initialScale = 0.96f,
              animationSpec = expressiveMotion.defaultSpatialSpec(),
            )
        },
        exitTransition = { fadeOut(animationSpec = expressiveMotion.fastEffectsSpec()) },
        popEnterTransition = {
          fadeIn(animationSpec = expressiveMotion.defaultEffectsSpec()) +
            scaleIn(
              initialScale = 0.96f,
              animationSpec = expressiveMotion.defaultSpatialSpec(),
            )
        },
        popExitTransition = { fadeOut(animationSpec = expressiveMotion.fastEffectsSpec()) },
      ) {
        composable(ROUTE_SCHEDULE) {
          CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
            ScheduleScreen(
              viewModel = scheduleViewModel,
              onStartPomodoroForTask = { taskId ->
                pomodoroViewModel.bindTaskById(taskId)
                onNavigateToTab(ROUTE_POMODORO)
              },
              onNavigateToSync = { onNavigateToTab(ROUTE_SETTINGS) },
              onNavigateToAnalytics = { onNavigateToTab(ROUTE_ANALYTICS) },
              onNavigateToTimetable = { onNavigateToTab(ROUTE_TIMETABLE) },
              pendingAddTaskCourse = pendingAddTaskCourse,
              pendingAddTaskStartMillis = pendingAddTaskStartMillis,
              pendingAddTaskDueMillis = pendingAddTaskDueMillis,
              openAddTaskSignal = openAddTaskSignal,
              onConsumeAddTaskRequest = onConsumeAddTaskRequest,
            )
          }
        }
        composable(ROUTE_POMODORO) {
          CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
            PomodoroScreen(viewModel = pomodoroViewModel)
          }
        }
        composable(ROUTE_TIMETABLE) {
          CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
            TimetableScreen(
              viewModel = timetableViewModel,
              onCreateTaskForCourse = onCreateTaskForCourse,
              onScheduleTaskInWindow = onScheduleTaskInWindow,
              onStartPomodoroForCourse = onStartPomodoroForCourse,
            )
          }
        }
        composable(ROUTE_ANALYTICS) {
          CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
            AnalyticsScreen(
              viewModel = analyticsViewModel,
              onOpenTimetable = {
                navController.navigate(ROUTE_TIMETABLE) {
                  launchSingleTop = true
                  restoreState = true
                }
              },
            )
          }
        }
        composable(ROUTE_SETTINGS) {
          CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
            SyncScreen(
              viewModel = syncViewModel,
              cloudSyncState = cloudState,
              onCloudSyncNow = { navScope.launch { cloudEngine?.syncNow() } },
              onCloudOpenConflicts = onOpenConflicts,
              onCloudSignOut = { navScope.launch { cloudEngine?.signOut() } },
            )
          }
        }
      }
    }
  }
}
