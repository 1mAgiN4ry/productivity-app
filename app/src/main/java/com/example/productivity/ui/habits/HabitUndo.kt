package com.example.productivity.ui.habits

import com.example.productivity.data.habits.DeletedHabit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Hands a habit deleted on its page (which then closes) to the habit list, so the list can
 * offer "Undo". Like TaskUndo.
 */
class HabitUndo {
    private val _pending = MutableStateFlow<DeletedHabit?>(null)
    val pending: StateFlow<DeletedHabit?> = _pending.asStateFlow()

    fun offer(deleted: DeletedHabit) {
        _pending.value = deleted
    }

    /** Takes the pending deletion, if it's still [deleted]. */
    fun clear(deleted: DeletedHabit) {
        _pending.compareAndSet(deleted, null)
    }
}
