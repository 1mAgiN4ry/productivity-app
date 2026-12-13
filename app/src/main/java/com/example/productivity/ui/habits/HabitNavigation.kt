package com.example.productivity.ui.habits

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

object HabitRoutes {
    /** The Habit Tracker tab's nested graph; also its navbar route. */
    const val GRAPH = "habits"
    const val LIST = "habits/list"
    const val DETAIL = "habits/habit/{habitId}"
    const val ARCHIVED = "habits/archived"

    fun habit(id: Long) = "habits/habit/$id"
}

fun NavGraphBuilder.habitGraph(nav: NavController, onStartPomodoro: (checkpointId: Long) -> Unit = {}) {
    navigation(startDestination = HabitRoutes.LIST, route = HabitRoutes.GRAPH) {
        composable(HabitRoutes.LIST) {
            val c = container()
            val vm = viewModel { HabitViewModel(c.habitRepository, c.habitUndo, c.appScope) }
            GruvboxTheme {
                HabitTrackerScreen(
                    vm,
                    onOpenHabit = { nav.navigate(HabitRoutes.habit(it)) },
                    onOpenArchived = { nav.navigate(HabitRoutes.ARCHIVED) },
                    onStartPomodoro = onStartPomodoro,
                )
            }
        }
        composable(HabitRoutes.ARCHIVED) { entry ->
            val c = container()
            val vm = viewModel { ArchivedHabitsViewModel(c.habitRepository) }
            GruvboxTheme {
                ArchivedHabitsScreen(vm, onBack = nav.backFrom(entry), onOpenHabit = { nav.navigate(HabitRoutes.habit(it)) })
            }
        }
        composable(
            HabitRoutes.DETAIL,
            arguments = listOf(navArgument("habitId") { type = NavType.LongType }),
        ) { entry ->
            val c = container()
            val habitId = entry.arguments!!.getLong("habitId")
            val vm = viewModel { HabitDetailViewModel(c.habitRepository, c.habitUndo, c.appScope, habitId) }
            GruvboxTheme {
                HabitDetailScreen(vm, onBack = nav.backFrom(entry))
            }
        }
    }
}
