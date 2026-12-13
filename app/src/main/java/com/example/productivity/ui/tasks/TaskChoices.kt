package com.example.productivity.ui.tasks

import com.example.productivity.data.tasks.Grouping
import com.example.productivity.data.tasks.TaskFilter
import com.example.productivity.data.tasks.TaskGraph
import java.time.LocalDate

/** A task offered by the Pomodoro's picker, e.g. "Write the essay" / "Uni · Today". */
data class TaskChoice(val id: Long, val title: String, val detail: String?)

/** The open tasks you could work on now (not blocked or upcoming), soonest due first. */
fun TaskGraph.taskChoices(today: LocalDate): List<TaskChoice> =
    query(TaskFilter(grouping = Grouping.All), today).map { status ->
        val task = status.task
        val detail = listOfNotNull(
            task.groupId?.let(::group)?.title,
            task.dueDate?.let { TaskFormat.date(it, today) },
        ).joinToString(" · ").ifEmpty { null }
        TaskChoice(task.id, task.title, detail)
    }

/** Picks a task for the Pomodoro timer. Gruvbox-styled, like the Task List it comes from. */
