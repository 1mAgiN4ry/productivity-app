package com.example.productivity.data.tasks

import androidx.room.withTransaction
import com.example.productivity.data.AppDatabase
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map

class CircularDependencyException(message: String) : IllegalArgumentException(message)

class InvalidDatesException : IllegalArgumentException("The start date can't be after the due date")

/** Everything removed with a task, so the deletion can be undone. */
data class DeletedTask(
    val task: TaskEntity,
    val taskDependencies: List<TaskDependency>,
    val groupDependencies: List<GroupDependency>,
)

/** Everything changed by dismantling a group, so it can be undone. */
data class DismantledGroup(
    val group: GroupEntity,
    /** Its tasks at the time, which became ungrouped. */
    val taskIds: List<Long>,
    /** Tasks that were waiting on it; those links were removed with it. */
    val dependents: List<GroupDependency>,
)

/**
 * The single entry point for task data. Screens observe derived results and call these
 * functions to make changes; validation (non-blank titles, no dependency loops) lives here.
 */
class TaskRepository(
    private val db: AppDatabase,
    /** Fixed in tests. Null means the system clock in the current time zone, read afresh each time. */
    private val fixedClock: Clock? = null,
    /** Date, time and time zone change signals, so [today] can't go stale. See [todayFlow]. */
    dateChanges: Flow<Unit> = emptyFlow(),
) {
    private val dao = db.taskDao()

    // Not captured once: the default zone changes when the person travels.
    private val clock: Clock get() = fixedClock ?: Clock.systemDefaultZone()

    private fun now(): Instant = clock.instant()

    /** Re-emits whenever any task, group or dependency changes. */
    val graph: Flow<TaskGraph> = combine(
        dao.observeTasks(),
        dao.observeGroups(),
        dao.observeTaskDependencies(),
        dao.observeGroupDependencies(),
        ::TaskGraph,
    )

    /** The current date, re-emitted when it changes (midnight, clock or time zone changes). */
    val today: Flow<LocalDate> = todayFlow({ ZonedDateTime.now(clock) }, dateChanges)

    fun observeTasks(filter: TaskFilter): Flow<List<TaskStatus>> =
        combine(graph, today) { graph, today -> graph.query(filter, today) }

    fun observeTask(id: Long): Flow<TaskStatus?> =
        combine(graph, today) { graph, today -> graph.task(id)?.let { graph.statusOf(it, today) } }

    fun observeGroups(): Flow<List<GroupSummary>> = graph.map { it.groupSummaries() }

    suspend fun getTask(id: Long): TaskEntity? = dao.getTask(id)

    /** Every task, read once (e.g. by an alarm, with no screen observing). */
    suspend fun allTasks(): List<TaskEntity> = dao.getTasks()

    // Tasks

    suspend fun createTask(
        title: String,
        groupId: Long? = null,
        startDate: LocalDate? = null,
        dueDate: LocalDate? = null,
    ): Long {
        checkDateOrder(startDate, dueDate)
        // A new task has no dependencies of its own, so it can't close a loop.
        return dao.insertTask(TaskEntity(
            title = cleanTitle(title),
            groupId = groupId,
            startDate = startDate,
            dueDate = dueDate,
            createdAt = now(),
        ))
    }

    /**
     * Applies [change] to the current stored version of a task, so concurrent edits to different
     * fields don't overwrite each other. Rejects a move into a group if that would create a
     * dependency loop, and keeps [TaskEntity.completedAt] and the waiting fields consistent.
     */
    suspend fun editTask(id: Long, change: (TaskEntity) -> TaskEntity) = db.withTransaction {
        val existing = requireNotNull(dao.getTask(id)) { "No task $id" }
        val edited = change(existing)
        val updated = normalise(
            existing,
            edited.copy(id = existing.id, title = cleanTitle(edited.title), createdAt = existing.createdAt),
        )
        // Only when a date changes, so older data that breaks the rule can still be edited otherwise.
        if (updated.startDate != existing.startDate || updated.dueDate != existing.dueDate) {
            checkDateOrder(updated.startDate, updated.dueDate)
        }
        if (updated.groupId != existing.groupId && loadGraph().withTask(updated).hasCycle()) {
            throw CircularDependencyException("Moving it into that group would make it wait on itself")
        }
        dao.updateTask(updated)
    }

    suspend fun updateTask(task: TaskEntity) = editTask(task.id) { task }

    /** A reminder is relative to the due date, so one is ignored on a task without a due date. */
    suspend fun setReminder(taskId: Long, reminder: Reminder?) = editTask(taskId) { it.copy(reminder = reminder) }

    suspend fun setState(
        taskId: Long,
        state: TaskState,
        waitingNote: String? = null,
        checkBackDate: LocalDate? = null,
    ) = editTask(taskId) { it.copy(state = state, waitingNote = waitingNote, checkBackDate = checkBackDate) }

    /** Deletes a task and its dependency links, returning what's needed to [restoreTask] it. */
    suspend fun deleteTask(id: Long): DeletedTask? = db.withTransaction {
        val task = dao.getTask(id) ?: return@withTransaction null
        val deleted = DeletedTask(
            task = task,
            taskDependencies = dao.getTaskDependencies().filter { it.taskId == id || it.dependsOnTaskId == id },
            groupDependencies = dao.getGroupDependencies().filter { it.taskId == id },
        )
        dao.deleteTask(id)
        deleted
    }

    /**
     * Puts a deleted task back with its original id. Links to things deleted since, or that
     * would now form a loop, are skipped; if its group is gone it comes back ungrouped.
     */
    suspend fun restoreTask(deleted: DeletedTask) = db.withTransaction {
        val groupIds = dao.getGroups().mapTo(HashSet()) { it.id }
        val task = deleted.task.let { if (it.groupId != null && it.groupId !in groupIds) it.copy(groupId = null) else it }
        dao.insertTask(task)
        var graph = loadGraph()
        for (dep in deleted.taskDependencies) {
            if (graph.task(dep.taskId) == null || graph.task(dep.dependsOnTaskId) == null) continue
            val next = graph.withDependency(dep.taskId, DependencyTarget.OnTask(dep.dependsOnTaskId))
            if (next.hasCycle()) continue
            dao.insertTaskDependency(dep)
            graph = next
        }
        for (dep in deleted.groupDependencies) {
            if (dep.dependsOnGroupId !in groupIds) continue
            val next = graph.withDependency(dep.taskId, DependencyTarget.OnGroup(dep.dependsOnGroupId))
            if (next.hasCycle()) continue
            dao.insertGroupDependency(dep)
            graph = next
        }
    }

    // Groups

    suspend fun createGroup(title: String): Long =
        dao.insertGroup(GroupEntity(title = cleanTitle(title), createdAt = now()))

    suspend fun renameGroup(id: Long, title: String) = dao.renameGroup(id, cleanTitle(title))

    /**
     * Deletes the group but keeps its tasks, ungrouped. Dependencies on the group go with it.
     * Returns what's needed to [restoreGroup] it, or null if it was already gone.
     */
    suspend fun dismantleGroup(id: Long): DismantledGroup? = db.withTransaction {
        val group = dao.getGroups().find { it.id == id } ?: return@withTransaction null
        val dismantled = DismantledGroup(
            group = group,
            taskIds = dao.getTasks().filter { it.groupId == id }.map { it.id },
            dependents = dao.getGroupDependencies().filter { it.dependsOnGroupId == id },
        )
        dao.deleteGroup(id)
        dismantled
    }

    /**
     * Puts a dismantled group back with its original id. Its tasks rejoin it unless they've been
     * deleted or put in another group since; links that would now form a loop are skipped.
     */
    suspend fun restoreGroup(dismantled: DismantledGroup) = db.withTransaction {
        dao.insertGroup(dismantled.group)
        var graph = loadGraph()
        for (taskId in dismantled.taskIds) {
            val task = graph.task(taskId) ?: continue
            if (task.groupId != null) continue
            val moved = task.copy(groupId = dismantled.group.id)
            val next = graph.withTask(moved)
            if (next.hasCycle()) continue
            dao.updateTask(moved)
            graph = next
        }
        for (dep in dismantled.dependents) {
            if (graph.task(dep.taskId) == null) continue
            val next = graph.withDependency(dep.taskId, DependencyTarget.OnGroup(dep.dependsOnGroupId))
            if (next.hasCycle()) continue
            dao.insertGroupDependency(dep)
            graph = next
        }
    }

    // Dependencies

    /** @throws CircularDependencyException if [target] already (transitively) depends on [taskId]. */
    suspend fun addDependency(taskId: Long, target: DependencyTarget) = db.withTransaction {
        if (target == DependencyTarget.OnTask(taskId)) {
            throw CircularDependencyException("A task can't depend on itself")
        }
        val graph = loadGraph()
        requireNotNull(graph.task(taskId)) { "No task $taskId" }
        when (target) {
            is DependencyTarget.OnTask -> requireNotNull(graph.task(target.taskId)) { "No task ${target.taskId}" }
            is DependencyTarget.OnGroup -> requireNotNull(graph.group(target.groupId)) { "No group ${target.groupId}" }
        }
        if (graph.withDependency(taskId, target).hasCycle()) {
            throw CircularDependencyException("That would create a loop of tasks waiting on each other")
        }
        when (target) {
            is DependencyTarget.OnTask -> dao.insertTaskDependency(TaskDependency(taskId, target.taskId))
            is DependencyTarget.OnGroup -> dao.insertGroupDependency(GroupDependency(taskId, target.groupId))
        }
    }

    suspend fun removeDependency(taskId: Long, target: DependencyTarget) = when (target) {
        is DependencyTarget.OnTask -> dao.deleteTaskDependency(TaskDependency(taskId, target.taskId))
        is DependencyTarget.OnGroup -> dao.deleteGroupDependency(GroupDependency(taskId, target.groupId))
    }

    // Helpers

    private suspend fun loadGraph() = TaskGraph(
        dao.getTasks(), dao.getGroups(), dao.getTaskDependencies(), dao.getGroupDependencies(),
    )

    /** @throws InvalidDatesException if the start date is after the due date (same day is fine). */
    private fun checkDateOrder(start: LocalDate?, due: LocalDate?) {
        if (start != null && due != null && start.isAfter(due)) throw InvalidDatesException()
    }

    private fun cleanTitle(title: String): String =
        title.trim().also { require(it.isNotEmpty()) { "Title can't be blank" } }

    private fun normalise(old: TaskEntity, new: TaskEntity): TaskEntity {
        val completedAt = when {
            new.state.isActive -> null
            old.state.isActive -> now() // just finished
            else -> old.completedAt     // already finished (e.g. done -> dropped)
        }
        // A reminder counts back from the due date; without one it has nothing to count from.
        val reminder = new.reminder?.takeIf { new.dueDate != null }
        return if (new.state == TaskState.Waiting) {
            new.copy(completedAt = completedAt, reminder = reminder)
        } else {
            new.copy(completedAt = completedAt, reminder = reminder, waitingNote = null, checkBackDate = null)
        }
    }
}
