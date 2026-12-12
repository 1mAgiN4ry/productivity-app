package com.example.productivity.ui.tasks

import com.example.productivity.data.tasks.DeletedTask
import com.example.productivity.data.tasks.DismantledGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Something just removed that can still be put back. */
sealed interface UndoableChange {
    data class TaskDeleted(val deleted: DeletedTask) : UndoableChange
    data class GroupDismantled(val dismantled: DismantledGroup) : UndoableChange
}

/**
 * Hands a just-made change from the screen that made it (which closes: a deleted task's page, a
 * dismantled group's page) to whichever list screen comes back into view, so that screen can
 * offer "Undo".
 */
class TaskUndo {
    private val _pending = MutableStateFlow<UndoableChange?>(null)
    val pending: StateFlow<UndoableChange?> = _pending.asStateFlow()

    fun offer(change: UndoableChange) {
        _pending.value = change
    }

    /** Takes the pending change, if it's still [change] (so two screens can't both claim it). */
    fun clear(change: UndoableChange) {
        _pending.compareAndSet(change, null)
    }
}
