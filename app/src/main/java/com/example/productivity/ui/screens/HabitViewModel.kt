package com.example.productivity.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.productivity.data.habits.DeletedHabit
import com.example.productivity.data.habits.HabitRepository
import com.example.productivity.data.habits.HabitStatus
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HabitUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val habits: List<HabitStatus> = emptyList(),
)

class HabitViewModel(
    private val repo: HabitRepository,
    /** App-scoped, so a tick or delete still lands if the screen closes mid-write. */
    private val writes: CoroutineScope,
) : ViewModel() {

    val state: StateFlow<HabitUiState> =
        combine(repo.habits, repo.today) { habits, today -> HabitUiState(loading = false, today, habits) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitUiState())

    fun createHabit(title: String) {
        writes.launch { repo.createHabit(title) }
    }

    /** Ticks or unticks [habitId] for [date], the day the screen was showing when tapped. */
    fun setDone(habitId: Long, date: LocalDate, done: Boolean) {
        writes.launch { repo.setDone(habitId, date, done) }
    }

    private val _deleted = Channel<DeletedHabit>(Channel.BUFFERED)

    /** Habits just deleted, for an Undo snackbar. */
    val deleted: Flow<DeletedHabit> = _deleted.receiveAsFlow()

    fun delete(habitId: Long) {
        writes.launch { repo.deleteHabit(habitId)?.let { _deleted.send(it) } }
    }

    fun undoDelete(deleted: DeletedHabit) {
        writes.launch { repo.restoreHabit(deleted) }
    }
}
