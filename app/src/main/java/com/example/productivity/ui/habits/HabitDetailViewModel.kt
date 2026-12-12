package com.example.productivity.ui.habits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.productivity.data.habits.HabitDetail
import com.example.productivity.data.habits.HabitRepository
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HabitDetailUiState(
    val loading: Boolean = true,
    /** Null once the habit is gone. */
    val detail: HabitDetail? = null,
)

class HabitDetailViewModel(
    private val repo: HabitRepository,
    private val undo: HabitUndo,
    /** App-scoped, so a write still lands after the page closes. */
    private val writes: CoroutineScope,
    private val habitId: Long,
) : ViewModel() {

    val state: StateFlow<HabitDetailUiState> = repo.detail(habitId)
        .map { HabitDetailUiState(loading = false, detail = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitDetailUiState())

    /** Ticks or unticks a checkpoint on any day up to today. */
    fun setTick(checkpointId: Long, date: LocalDate, done: Boolean) {
        writes.launch { repo.setTick(checkpointId, date, done) }
    }

    /** The latest typed name not yet saved, and the save waiting for typing to pause. */
    @Volatile private var unsavedTitle: String? = null
    private var titleSave: Job? = null

    /** Saves once typing pauses, as on a task's page. Blank names are skipped. */
    fun rename(title: String) {
        if (title.isBlank()) return
        unsavedTitle = title
        titleSave?.cancel()
        titleSave = writes.launch {
            delay(TITLE_SAVE_DELAY_MILLIS)
            saveTitle()
        }
    }

    private suspend fun saveTitle() {
        val title = unsavedTitle ?: return
        unsavedTitle = null
        repo.renameHabit(habitId, title) // A no-op if the habit was deleted meanwhile.
    }

    /** Leaving the page: save what was typed straight away. */
    override fun onCleared() {
        titleSave?.cancel()
        if (unsavedTitle != null) writes.launch { saveTitle() }
    }

    /** The page then closes, and the list offers Undo. */
    suspend fun delete() {
        titleSave?.cancel()
        unsavedTitle = null
        writes.launch { repo.deleteHabit(habitId)?.let(undo::offer) }.join()
    }
}

private const val TITLE_SAVE_DELAY_MILLIS = 400L
