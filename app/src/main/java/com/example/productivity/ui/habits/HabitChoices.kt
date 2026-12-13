package com.example.productivity.ui.habits

import com.example.productivity.data.habits.HabitStatus
import com.example.productivity.data.habits.checkpointLabel

/** A habit checkpoint the Pomodoro's picker offers, e.g. "Teeth · Floss". */
data class HabitChoice(val checkpointId: Long, val title: String)

/** The checkpoints of today's habits not yet ticked, in list order. Skipped habits aren't offered. */
fun List<HabitStatus>.focusChoices(): List<HabitChoice> =
    filter { it.isDue && !it.skipped }.flatMap { status ->
        val several = status.checkpoints.size > 1
        status.checkpoints
            .filter { it.id !in status.tickedToday }
            .map { HabitChoice(it.id, checkpointLabel(status.habit, it, several)) }
    }
