package com.example.productivity.data.tasks

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** A notification a task asks for at a moment in time. */
data class TaskAlert(val taskId: Long, val kind: Kind, val at: Instant) {
    enum class Kind {
        /** The task's [Reminder], relative to its due date. */
        Reminder,

        /** A waiting task's check-back date has come. */
        CheckBack,
    }
}

/** Check-back dates have no time of their own; they're announced at the start of the working day. */
val CHECK_BACK_TIME: LocalTime = LocalTime.of(9, 0)

/**
 * The alerts [task] currently wants, in [zone]. Finished tasks want none; a check-back only
 * applies while the task is still waiting.
 */
fun alertsOf(task: TaskEntity, zone: ZoneId): List<TaskAlert> {
    if (!task.state.isActive) return emptyList()
    val reminder = task.reminder?.let { r ->
        task.dueDate?.minusDays(r.daysBeforeDue.toLong())?.atTime(r.time)?.atZone(zone)?.toInstant()
            ?.let { TaskAlert(task.id, TaskAlert.Kind.Reminder, it) }
    }
    val checkBack = task.checkBackDate?.takeIf { task.state == TaskState.Waiting }?.let {
        TaskAlert(task.id, TaskAlert.Kind.CheckBack, it.atTime(CHECK_BACK_TIME).atZone(zone).toInstant())
    }
    return listOfNotNull(reminder, checkBack)
}

/** Alerts that fall in ([after], [upTo]]: due now, and not already handled by an earlier check. */
fun alertsDue(tasks: List<TaskEntity>, after: Instant, upTo: Instant, zone: ZoneId): List<TaskAlert> =
    tasks.flatMap { alertsOf(it, zone) }.filter { it.at.isAfter(after) && !it.at.isAfter(upTo) }.sortedBy { it.at }

/** When the next alert after [after] is due, or null if none is coming. */
fun nextAlertTime(tasks: List<TaskEntity>, after: Instant, zone: ZoneId): Instant? =
    tasks.flatMap { alertsOf(it, zone) }.map { it.at }.filter { it.isAfter(after) }.minOrNull()
