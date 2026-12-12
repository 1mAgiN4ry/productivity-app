package com.example.productivity.ui.habits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.productivity.data.habits.HabitRepository
import com.example.productivity.data.habits.HabitStatus
import com.example.productivity.data.habits.Schedule
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HabitUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    /** Every habit, in list order. */
    val all: List<HabitStatus> = emptyList(),
    /** Whether habits not due today are listed too. */
    val showHidden: Boolean = false,
    val archivedCount: Int = 0,
) {
    /** What the list shows: due habits, or all of them while [showHidden]. */
    val shown: List<HabitStatus> get() = if (showHidden) all else all.filter { it.isDue }
    val hiddenCount: Int get() = all.count { !it.isDue }
}

class HabitViewModel(
    private val repo: HabitRepository,
    private val undo: HabitUndo,
    /** App-scoped, so a tick or reorder still lands if the screen closes mid-write. */
    private val writes: CoroutineScope,
) : ViewModel() {

    private val showHidden = MutableStateFlow(false)

    val state: StateFlow<HabitUiState> =
        combine(repo.habits, repo.today, showHidden, repo.archived) { habits, today, show, archived ->
            HabitUiState(loading = false, today = today, all = habits, showHidden = show, archivedCount = archived.size)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitUiState())

    fun toggleHidden() = showHidden.update { !it }

    /** A habit just deleted on its page, for an Undo snackbar here. */
    val pendingUndo: StateFlow<HabitPageChange?> = undo.pending

    fun createHabit(title: String, schedule: Schedule) {
        writes.launch { repo.createHabit(title, schedule) }
    }

    /** Ticks or unticks a checkpoint for [date], the day the screen was showing when tapped. */
    fun setTick(checkpointId: Long, date: LocalDate, done: Boolean) {
        writes.launch { repo.setTick(checkpointId, date, done) }
    }

    /** Sets today (or for a weekly-style habit, this week) aside, or stops doing so. */
    fun setSkip(habitId: Long, skipped: Boolean) {
        val today = state.value.today
        writes.launch { repo.setSkip(habitId, today, skipped) }
    }

    /**
     * [shownIds]: the habits on screen, in their new order. Hidden habits keep their slots
     * among them, so a habit that's not due today doesn't jump about.
     */
    fun reorder(shownIds: List<Long>) {
        val all = state.value.all.map { it.habit.id }
        writes.launch { repo.reorder(mergeOrder(all, shownIds)) }
    }

    fun undo(change: HabitPageChange) {
        undo.clear(change)
        writes.launch {
            when (change) {
                is HabitPageChange.Deleted -> repo.restoreHabit(change.deleted)
                is HabitPageChange.Archived -> repo.unarchiveHabit(change.habitId)
            }
        }
    }

    fun dismissUndo(change: HabitPageChange) = undo.clear(change)
}

/** [all] with the ids in [shownInOrder] rearranged into that order, every other id staying put. */
internal fun mergeOrder(all: List<Long>, shownInOrder: List<Long>): List<Long> {
    val shown = shownInOrder.toSet()
    val next = shownInOrder.iterator()
    return all.map { if (it in shown && next.hasNext()) next.next() else it }
}
