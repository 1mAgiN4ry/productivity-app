package com.example.productivity.ui.tasks

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import com.example.productivity.ui.components.backFrom
import com.example.productivity.ui.components.container
import com.example.productivity.ui.theme.GruvboxTheme

object TaskRoutes {
    /** The Task List tab's nested graph; also its navbar route. */
    const val GRAPH = "tasks"
    const val ALL = "tasks/all"
    const val GROUP = "tasks/group/{groupId}"
    const val DETAIL = "tasks/task/{taskId}"

    /** Set on the All view's back stack entry to open its New sheet (from the widget's +). */
    const val NEW_TASK_REQUEST = "new_task_request"

    fun group(id: Long) = "tasks/group/$id"
    fun task(id: Long) = "tasks/task/$id"
}

/** [onStartPomodoro] gets a task id from a ▶ button or a task's "Start pomodoro". */
fun NavGraphBuilder.taskGraph(nav: NavController, onStartPomodoro: (Long) -> Unit) {
    navigation(startDestination = TaskRoutes.ALL, route = TaskRoutes.GRAPH) {
        composable(TaskRoutes.ALL) { entry ->
            val c = container()
            val vm = viewModel { TaskListViewModel(c.taskRepository, c.taskUndo, c.appScope, groupId = null, c.taskFilter) }
            val newTask by entry.savedStateHandle.getStateFlow(TaskRoutes.NEW_TASK_REQUEST, false).collectAsState()
            GruvboxTheme {
                AllTasksScreen(
                    vm = vm,
                    newTaskRequested = newTask,
                    onNewTaskShown = { entry.savedStateHandle[TaskRoutes.NEW_TASK_REQUEST] = false },
                    onOpenTask = { nav.navigate(TaskRoutes.task(it)) },
                    onOpenGroup = { nav.navigate(TaskRoutes.group(it)) },
                    onStartPomodoro = onStartPomodoro,
                )
            }
        }
        composable(
            TaskRoutes.GROUP,
            arguments = listOf(navArgument("groupId") { type = NavType.LongType }),
        ) { entry ->
            val c = container()
            val groupId = entry.arguments!!.getLong("groupId")
            val vm = viewModel { TaskListViewModel(c.taskRepository, c.taskUndo, c.appScope, groupId) }
            GruvboxTheme {
                GroupScreen(
                    vm = vm,
                    onBack = nav.backFrom(entry),
                    onOpenTask = { nav.navigate(TaskRoutes.task(it)) },
                    onOpenGroup = { if (it != groupId) nav.navigate(TaskRoutes.group(it)) },
                    onStartPomodoro = onStartPomodoro,
                )
            }
        }
        composable(
            TaskRoutes.DETAIL,
            arguments = listOf(navArgument("taskId") { type = NavType.LongType }),
        ) { entry ->
            val c = container()
            val taskId = entry.arguments!!.getLong("taskId")
            val vm = viewModel { TaskDetailViewModel(c.taskRepository, c.taskUndo, c.appScope, taskId) }
            GruvboxTheme {
                TaskDetailScreen(
                    vm = vm,
                    onBack = nav.backFrom(entry),
                    onOpenTask = { if (it != taskId) nav.navigate(TaskRoutes.task(it)) },
                    onOpenGroup = { nav.navigate(TaskRoutes.group(it)) },
                    onStartPomodoro = onStartPomodoro,
                )
            }
        }
    }
}
