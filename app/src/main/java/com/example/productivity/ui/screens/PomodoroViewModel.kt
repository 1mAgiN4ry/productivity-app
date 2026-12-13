package com.example.productivity.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.productivity.ProductivityApp
import com.example.productivity.data.habits.HabitRepository
import com.example.productivity.data.tasks.TaskRepository
import com.example.productivity.timer.HabitMark
import com.example.productivity.ui.habits.HabitChoice
import com.example.productivity.ui.habits.focusChoices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import com.example.productivity.timer.PomodoroTask
import com.example.productivity.timer.PomodoroTimer
import com.example.productivity.ui.tasks.TaskChoice
import com.example.productivity.ui.tasks.taskChoices
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** The Pomodoro screen's view of the app-wide [PomodoroTimer], which outlives it. */
class PomodoroViewModel(
    application: Application,
    private val timer: PomodoroTimer,
    tasks: TaskRepository,
    private val habits: HabitRepository,
    private val writes: CoroutineScope,
) : AndroidViewModel(application) {

    /** Used by the default ViewModel factory. */
    constructor(application: Application) : this(
        application,
        (application as ProductivityApp).container.pomodoroTimer,
        (application as ProductivityApp).container.taskRepository,
        application.container.habitRepository,
        application.container.appScope,
    )

    val state: PomodoroState get() = timer.state

    /** Focus sessions before a long break, for the dial's dots. */
    val sessionsPerCycle: StateFlow<Int> =
        timer.settings.map { it.sessionsPerCycle }
            .stateIn(viewModelScope, SharingStarted.Eagerly, timer.settings.value.sessionsPerCycle)
    val task: PomodoroTask get() = timer.task

    /** After a focus session on a habit: offer to tick it. */
    val habitMark: HabitMark? get() = timer.habitMark

    /** Today's habits for the task field's picker. */
    val habitChoices: StateFlow<List<HabitChoice>> =
        habits.habits.map { it.focusChoices() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Open tasks for the task field's picker. */
    val taskChoices: StateFlow<List<TaskChoice>> =
        combine(tasks.graph, tasks.today) { graph, today -> graph.taskChoices(today) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectMode(mode: PomodoroMode) = timer.selectMode(mode)
    fun reset() = timer.reset()
    fun toggle() = timer.toggle()
    fun typeTask(text: String) = timer.typeTask(text)
    fun pickTask(choice: TaskChoice) = timer.pickTask(choice.id, choice.title)
    fun startOn(taskId: Long) = timer.startOn(taskId)
    fun pickHabit(choice: HabitChoice) = timer.pickHabit(choice.checkpointId, choice.title)
    fun startOnHabit(checkpointId: Long) = timer.startOnHabit(checkpointId)

    fun markHabitDone() {
        val mark = timer.habitMark ?: return
        timer.clearHabitMark()
        writes.launch { habits.tickFromFocus(mark.checkpointId, mark.date) }
    }

    fun dismissHabitMark() = timer.clearHabitMark()
}
