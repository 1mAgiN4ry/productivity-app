package com.example.productivity.data.habits

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A checkpoint's reminder, going off on [date] at [at]. */
data class HabitAlert(val habitId: Long, val checkpointId: Long, val date: LocalDate, val at: Instant)

/**
 * Whether [checkpoint]'s reminder should go off on [date]: the habit is due that day (not skipped,
 * not off its schedule, its week not already met) and neither the checkpoint nor the day is done.
 */
fun HabitHistory.wantsReminder(checkpoint: HabitCheckpoint, date: LocalDate): Boolean {
    if (checkpoint.remindAt == null || !checkpoint.activeOn(date)) return false
    if (!isDueOn(date) || isDone(date) || checkpoint.id in ticksOn(date)) return false
    val weekMet = setupOn(date).schedule is Schedule.PerWeek && isWeekMet(weekStart(date), date)
    return !weekMet
}

/**
 * Reminders in ([after], [upTo]] that still want going off. Only those of [upTo]'s day: one
 * missed while the phone was off is still shown later that day, but never carried into the next.
 */
fun habitAlertsDue(
    habits: List<Pair<HabitEntity, HabitHistory>>,
    after: Instant,
    upTo: Instant,
    zone: ZoneId,
): List<HabitAlert> {
    val today = upTo.atZone(zone).toLocalDate()
    return habits.flatMap { (habit, history) ->
        history.checkpointsOn(today).mapNotNull { checkpoint ->
            val at = checkpoint.remindAt?.let { today.atTime(it).atZone(zone).toInstant() } ?: return@mapNotNull null
            if (at.isAfter(after) && !at.isAfter(upTo) && history.wantsReminder(checkpoint, today)) {
                HabitAlert(habit.id, checkpoint.id, today, at)
            } else {
                null
            }
        }
    }.sortedBy { it.at }
}

/**
 * When the next reminder after [after] may go off, or null if none is set. Today's are judged
 * now; tomorrow's are judged when they come, as ticks and skips can change meanwhile.
 */
fun nextHabitAlertTime(habits: List<Pair<HabitEntity, HabitHistory>>, after: Instant, zone: ZoneId): Instant? {
    val today = after.atZone(zone).toLocalDate()
    return habits.flatMap { (_, history) ->
        listOf(today, today.plusDays(1)).flatMap { date ->
            history.checkpointsOn(date).mapNotNull { checkpoint ->
                val at = checkpoint.remindAt?.let { date.atTime(it).atZone(zone).toInstant() } ?: return@mapNotNull null
                at.takeIf { it.isAfter(after) && (date != today || history.wantsReminder(checkpoint, date)) }
            }
        }
    }.minOrNull()
}
