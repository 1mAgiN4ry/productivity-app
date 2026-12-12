package com.example.productivity.ui.habits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.productivity.data.habits.DeletedHabit
import com.example.productivity.data.habits.HabitRepository
import com.example.productivity.data.habits.HabitStatus
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HabitUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    /** In list order. */
    val habits: List<HabitStatus> = emptyList(),
)

class HabitViewModel(
    private val repo: HabitRepository,
    private val undo: HabitUndo,
    /** App-scoped, so a tick or reorder still lands if the screen closes mid-write. */
    private val writes: CoroutineScope,
) : ViewModel() {

    val state: StateFlow<HabitUiState> =
        combine(repo.habits, repo.today) { habits, today -> HabitUiState(loading = false, today, habits) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitUiState())

    /** A habit just deleted on its page, for an Undo snackbar here. */
    val pendingUndo: StateFlow<DeletedHabit?> = undo.pending

    fun createHabit(title: String) {
        writes.launch { repo.createHabit(title) }
    }

    /** Ticks or unticks a checkpoint for [date], the day the screen was showing when tapped. */
    fun setTick(checkpointId: Long, date: LocalDate, done: Boolean) {
        writes.launch { repo.setTick(checkpointId, date, done) }
    }

    /** [orderedIds]: every habit, top to bottom. */
    fun reorder(orderedIds: List<Long>) {
        writes.launch { repo.reorder(orderedIds) }
    }

    fun undoDelete(deleted: DeletedHabit) {
        undo.clear(deleted)
        writes.launch { repo.restoreHabit(deleted) }
    }

    fun dismissUndo(deleted: DeletedHabit) = undo.clear(deleted)
}
