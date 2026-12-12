package com.example.productivity.ui.habits

import com.example.productivity.data.habits.DeletedHabit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A change made on a habit's page (which then closes) that the list offers to undo. */
sealed interface HabitPageChange {
    val title: String

    data class Deleted(val deleted: DeletedHabit) : HabitPageChange {
        override val title: String get() = deleted.habit.title
    }

    data class Archived(val habitId: Long, override val title: String) : HabitPageChange
}

/**
 * Hands a habit deleted or archived on its page to the habit list, so the list can offer
 * "Undo". Like TaskUndo.
 */
class HabitUndo {
    private val _pending = MutableStateFlow<HabitPageChange?>(null)
    val pending: StateFlow<HabitPageChange?> = _pending.asStateFlow()

    fun offer(change: HabitPageChange) {
        _pending.value = change
    }

    /** Takes the pending change, if it's still [change]. */
    fun clear(change: HabitPageChange) {
        _pending.compareAndSet(change, null)
    }
}
