package com.example.productivity

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.productivity.navigation.Screen
import com.example.productivity.ui.habits.HabitRoutes
import com.example.productivity.ui.habits.habitGraph
import com.example.productivity.ui.screens.PomodoroViewModel
import com.example.productivity.ui.screens.PomodoroScreen
import com.example.productivity.ui.screens.SettingsScreen
import com.example.productivity.ui.screens.TimerStatus
import com.example.productivity.ui.rememberNotificationPermissionRequest
import com.example.productivity.ui.tasks.TaskRoutes
import com.example.productivity.ui.tasks.taskGraph
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvboxTheme
import androidx.compose.ui.platform.LocalContext
import com.example.productivity.ui.theme.GruvFg0
import com.example.productivity.ui.theme.GruvFg3
import com.example.productivity.ui.theme.PomodoroInk
import com.example.productivity.ui.theme.ProductivityAppTheme
import com.example.productivity.ui.LocalWeekStart

class MainActivity : ComponentActivity() {

    /** Set when a notification is tapped; the screen then shows what it's about. */
    private var openRequest by mutableStateOf<OpenRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Not when recreated (e.g. rotation): the tap was already handled.
        if (savedInstanceState == null) handle(intent)
        val settings = (application as ProductivityApp).container.settings
        setContent {
            val weekStart by settings.weekStart.collectAsStateWithLifecycle()
            ProductivityAppTheme {
                CompositionLocalProvider(LocalWeekStart provides weekStart) {
                    MainAppScreen(openRequest)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        val taskId = intent?.getLongExtra(EXTRA_OPEN_TASK, -1L) ?: -1L
        val habitId = intent?.getLongExtra(EXTRA_OPEN_HABIT, -1L) ?: -1L
        val focusOn = intent?.getLongExtra(EXTRA_START_POMODORO_TASK, -1L) ?: -1L
        openRequest = when {
            focusOn >= 0 -> OpenRequest(OpenTarget.StartPomodoro(focusOn))
            taskId >= 0 -> OpenRequest(OpenTarget.Task(taskId))
            habitId >= 0 -> OpenRequest(OpenTarget.Habit(habitId))
            intent?.getBooleanExtra(EXTRA_OPEN_POMODORO, false) == true -> OpenRequest(OpenTarget.Pomodoro)
            intent?.getBooleanExtra(EXTRA_OPEN_HABITS, false) == true -> OpenRequest(OpenTarget.Habits)
            intent?.getBooleanExtra(EXTRA_NEW_TASK, false) == true -> OpenRequest(OpenTarget.NewTask)
            intent?.getBooleanExtra(EXTRA_OPEN_TASKS, false) == true -> OpenRequest(OpenTarget.Tasks)
            else -> return
        }
    }

    companion object {
        const val EXTRA_OPEN_POMODORO = "open_pomodoro"
        const val EXTRA_OPEN_TASK = "open_task"
        const val EXTRA_OPEN_HABIT = "open_habit"
        const val EXTRA_OPEN_HABITS = "open_habits"
        const val EXTRA_OPEN_TASKS = "open_tasks"
        const val EXTRA_NEW_TASK = "new_task"
        /** A task id: link it to the timer, start a focus session if idle, and show the Pomodoro. */
        const val EXTRA_START_POMODORO_TASK = "start_pomodoro_task"
    }
}

sealed interface OpenTarget {
    data object Pomodoro : OpenTarget
    data class Task(val id: Long) : OpenTarget
    data class Habit(val id: Long) : OpenTarget
    data object Habits : OpenTarget
    data object Tasks : OpenTarget
    data object NewTask : OpenTarget
    data class StartPomodoro(val taskId: Long) : OpenTarget
}

/** Not a data class: tapping the same notification twice is two requests. */
class OpenRequest(val target: OpenTarget)

@Composable
fun MainAppScreen(openRequest: OpenRequest? = null) {
    val navController = rememberNavController()
    val showTab = { screen: Screen ->
        navController.navigate(screen.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val showPomodoro = { showTab(Screen.Pomodoro) }
    LaunchedEffect(openRequest) {
        when (val target = openRequest?.target) {
            OpenTarget.Pomodoro -> showPomodoro()
            is OpenTarget.Task -> {
                showTab(Screen.TaskList)
                navController.navigate(TaskRoutes.task(target.id)) { launchSingleTop = true }
            }
            OpenTarget.Habits -> {
                showTab(Screen.HabitTracker)
                // Back to the list from a habit's page or the archive.
                navController.popBackStack(HabitRoutes.LIST, inclusive = false)
            }
            is OpenTarget.Habit -> {
                showTab(Screen.HabitTracker)
                navController.navigate(HabitRoutes.habit(target.id)) { launchSingleTop = true }
            }
            OpenTarget.Tasks, OpenTarget.NewTask -> {
                showTab(Screen.TaskList)
                // Back to the list from a group or a task.
                navController.popBackStack(TaskRoutes.ALL, inclusive = false)
                if (target == OpenTarget.NewTask) {
                    runCatching { navController.getBackStackEntry(TaskRoutes.ALL) }.getOrNull()
                        ?.savedStateHandle?.set(TaskRoutes.NEW_TASK_REQUEST, true)
                }
            }
            is OpenTarget.StartPomodoro, null -> Unit // Below, once the timer is at hand.
        }
    }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val destination = navBackStackEntry?.destination

    val isDark = isSystemInDarkTheme()
    // A tab can hold several screens (Task List: list, group, detail), so match on the hierarchy.
    val activeScreen = Screen.items.firstOrNull { screen ->
        destination?.hierarchy?.any { it.route == screen.route } == true
    } ?: Screen.Pomodoro
    /** The screens styled after the Task List design: dark Gruvbox, navbar included. */
    val onGruvbox = activeScreen == Screen.TaskList || activeScreen == Screen.HabitTracker || activeScreen == Screen.Settings
    // Task detail is full-screen, as in the design.
    val showNavbar = destination?.route != TaskRoutes.DETAIL && destination?.route != HabitRoutes.DETAIL

    // Activity-scoped so the timer keeps running across tab switches and rotation, and so
    // the navbar and system bars can follow the current Pomodoro mode.
    val pomodoro: PomodoroViewModel = viewModel()
    val onPomodoro = activeScreen == Screen.Pomodoro
    val askForNotifications = rememberNotificationPermissionRequest()
    LaunchedEffect(openRequest) {
        val target = openRequest?.target as? OpenTarget.StartPomodoro ?: return@LaunchedEffect
        // As the ▶ on a Task List row does.
        askForNotifications()
        pomodoro.startOn(target.taskId)
        showPomodoro()
    }

    val targetColor = when {
        onPomodoro -> pomodoro.state.mode.color
        isDark -> activeScreen.darkColor
        else -> activeScreen.lightColor
    }

    val animatedColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 300),
        label = "NavbarColorAnimation"
    )

    // Pomodoro's saturated modes and the dark Gruvbox screens need light status/nav bar icons.
    val view = LocalView.current
    val lightSystemBars = !onPomodoro && !onGruvbox && !isDark
    if (!view.isInEditMode) {
        LaunchedEffect(lightSystemBars) {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = lightSystemBars
                isAppearanceLightNavigationBars = lightSystemBars
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(animatedColor),
        containerColor = animatedColor,
        bottomBar = {
            if (showNavbar) NavigationBar(
                containerColor = animatedColor,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                // On Pomodoro, mirror the design's mode picker: cream indicator, mode-coloured icon.
                val itemColors = if (onPomodoro) {
                    NavigationBarItemDefaults.colors(
                        indicatorColor = PomodoroInk,
                        selectedIconColor = animatedColor,
                        selectedTextColor = PomodoroInk,
                        unselectedIconColor = PomodoroInk.copy(alpha = 0.7f),
                        unselectedTextColor = PomodoroInk.copy(alpha = 0.7f)
                    )
                } else if (onGruvbox) {
                    // Gruvbox, as in the Task List design.
                    NavigationBarItemDefaults.colors(
                        indicatorColor = GruvFg0,
                        selectedIconColor = GruvBg0,
                        selectedTextColor = GruvFg0,
                        unselectedIconColor = GruvFg3,
                        unselectedTextColor = GruvFg3
                    )
                } else {
                    NavigationBarItemDefaults.colors(
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Screen.items.forEach { screen ->
                    val isSelected = activeScreen == screen
                    NavigationBarItem(
                        icon = {
                            Icon(
                                imageVector = screen.icon,
                                contentDescription = screen.title
                            )
                        },
                        label = { Text(screen.title) },
                        selected = isSelected,
                        onClick = {
                            if (isSelected) {
                                // Re-tapping the Task List tab returns to its main list.
                                if (screen == Screen.TaskList) {
                                    navController.popBackStack(TaskRoutes.ALL, inclusive = false)
                                }
                            } else {
                                navController.navigate(screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        colors = itemColors
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Pomodoro.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                // Lets imePadding() inside screens ignore the space the navbar already takes.
                .consumeWindowInsets(innerPadding)
        ) {
            composable(Screen.Pomodoro.route) {
                val choices by pomodoro.taskChoices.collectAsStateWithLifecycle()
                val habitChoices by pomodoro.habitChoices.collectAsStateWithLifecycle()
                val sessionsPerCycle by pomodoro.sessionsPerCycle.collectAsStateWithLifecycle()
                PomodoroScreen(
                    state = pomodoro.state,
                    sessionsPerCycle = sessionsPerCycle,
                    onModeChange = pomodoro::selectMode,
                    onStartPause = {
                        if (pomodoro.state.status != TimerStatus.Running) askForNotifications()
                        pomodoro.toggle()
                    },
                    onReset = pomodoro::reset,
                    taskTitle = pomodoro.task.title,
                    onTaskTyped = pomodoro::typeTask,
                    taskChoices = choices,
                    linkedTaskId = pomodoro.task.taskId,
                    onTaskPicked = pomodoro::pickTask,
                    habitChoices = habitChoices,
                    linkedCheckpointId = pomodoro.task.checkpointId,
                    onHabitPicked = pomodoro::pickHabit,
                    habitMark = pomodoro.habitMark,
                    onMarkHabitDone = pomodoro::markHabitDone,
                    onDismissHabitMark = pomodoro::dismissHabitMark,
                )
            }
            taskGraph(navController, onStartPomodoro = { taskId ->
                askForNotifications()
                pomodoro.startOn(taskId)
                showPomodoro()
            })
            habitGraph(navController, onStartPomodoro = { checkpointId ->
                askForNotifications()
                pomodoro.startOnHabit(checkpointId)
                showPomodoro()
            })
            composable(Screen.Settings.route) {
                val app = LocalContext.current.applicationContext as ProductivityApp
                GruvboxTheme { SettingsScreen(app.container.dataBackup, app.container.settings) }
            }
        }
    }
}
