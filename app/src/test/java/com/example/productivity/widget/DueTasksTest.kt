package com.example.productivity.widget

import com.example.productivity.data.tasks.TODAY
import com.example.productivity.data.tasks.TaskState
import com.example.productivity.data.tasks.graph
import com.example.productivity.data.tasks.group
import com.example.productivity.data.tasks.task
import org.junit.Assert.assertEquals
import org.junit.Test

class DueTasksTest {

    @Test
    fun `due today and overdue, oldest first, without blocked, finished or later tasks`() {
        val due = graph(
            tasks = listOf(
                task(1, due = TODAY),
                task(2, due = TODAY.minusDays(3)),
                task(3, due = TODAY.plusDays(1)), // Not yet.
                task(4), // No due date.
                task(5, state = TaskState.Done, due = TODAY),
                task(6, state = TaskState.Dropped, due = TODAY),
                task(7, due = TODAY), // Blocked by 3.
                task(8, state = TaskState.Waiting, due = TODAY.minusDays(1), groupId = 1),
            ),
            groups = listOf(group(1, "Work")),
            taskDeps = listOf(7L to 3L),
        ).dueBy(TODAY)

        assertEquals(listOf(2L, 8L, 1L), due.map { it.id })
        assertEquals(DueTask(8, "Task 8", TODAY.minusDays(1), waiting = true, group = "Work", createdAt = due[1].createdAt), due[1])
    }

    @Test
    fun `a task just ticked stays in its place, shown done`() {
        val tasks = graph(listOf(task(1, due = TODAY.minusDays(1)), task(2, due = TODAY), task(3, due = TODAY))).dueBy(TODAY)
        val ticked = tasks[1]
        val shown = withJustDone(tasks - ticked, listOf(ticked))

        assertEquals(listOf(1L, 2L, 3L), shown.map { it.id })
        assertEquals(listOf(false, true, false), shown.map { it.done })
    }
}
