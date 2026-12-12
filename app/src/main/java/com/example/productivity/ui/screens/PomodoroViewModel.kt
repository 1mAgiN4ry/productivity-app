package com.example.productivity.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.productivity.ProductivityApp
import com.example.productivity.data.tasks.TaskRepository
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
) : AndroidViewModel(application) {

    /** Used by the default ViewModel factory. */
    constructor(application: Application) : this(
        application,
        (application as ProductivityApp).container.pomodoroTimer,
        (application as ProductivityApp).container.taskRepository,
    )

    val state: PomodoroState get() = timer.state
    val task: PomodoroTask get() = timer.task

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
}
