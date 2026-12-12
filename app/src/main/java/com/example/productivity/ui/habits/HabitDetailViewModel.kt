package com.example.productivity.ui.habits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.productivity.data.habits.HabitDetail
import com.example.productivity.data.habits.HabitRepository
import com.example.productivity.data.habits.RemovedCheckpoint
import com.example.productivity.data.habits.Schedule
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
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

    /** Sets a day (or for a weekly-style habit, its week) aside, or stops doing so. */
    fun setSkip(date: LocalDate, skipped: Boolean) {
        writes.launch { repo.setSkip(habitId, date, skipped) }
    }

    fun setSchedule(schedule: Schedule) {
        writes.launch { repo.setSchedule(habitId, schedule) }
    }

    fun setMinimum(minimum: Int) {
        writes.launch { repo.setMinimum(habitId, minimum) }
    }

    fun addCheckpoint(title: String) {
        if (title.isBlank()) return
        writes.launch { repo.addCheckpoint(habitId, title) }
    }

    fun renameCheckpoint(checkpointId: Long, title: String) {
        writes.launch { repo.renameCheckpoint(checkpointId, title) }
    }

    private val _removed = MutableStateFlow<RemovedCheckpoint?>(null)

    /** The checkpoint just removed, while the page offers Undo. */
    val removed: StateFlow<RemovedCheckpoint?> = _removed

    /** The page hides Remove when only one is left, so this can't empty a habit. */
    fun removeCheckpoint(checkpointId: Long) {
        writes.launch {
            runCatching { repo.removeCheckpoint(checkpointId) }.getOrNull()?.let { _removed.value = it }
        }
    }

    fun undoRemove(removed: RemovedCheckpoint) {
        _removed.compareAndSet(removed, null)
        writes.launch { repo.restoreCheckpoint(removed) }
    }

    fun dismissRemoved(removed: RemovedCheckpoint) {
        _removed.compareAndSet(removed, null)
    }

    /** A daily reminder for a checkpoint on days the habit is due, or none. */
    fun setReminder(checkpointId: Long, time: LocalTime?) {
        writes.launch { repo.setReminder(checkpointId, time) }
    }

    /** [orderedIds]: today's checkpoints, top to bottom. */
    fun reorderCheckpoints(orderedIds: List<Long>) {
        writes.launch { repo.reorderCheckpoints(orderedIds) }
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
        writes.launch { repo.deleteHabit(habitId)?.let { undo.offer(HabitPageChange.Deleted(it)) } }.join()
    }

    /** The page then closes, and the list offers Undo. */
    suspend fun archive() {
        titleSave?.cancel()
        val title = unsavedTitle
        unsavedTitle = null
        writes.launch {
            title?.let { repo.renameHabit(habitId, it) }
            repo.archiveHabit(habitId)
            val habit = state.value.detail?.habit
            undo.offer(HabitPageChange.Archived(habitId, title ?: habit?.title.orEmpty()))
        }.join()
    }

    fun unarchive() {
        writes.launch { repo.unarchiveHabit(habitId) }
    }
}

private const val TITLE_SAVE_DELAY_MILLIS = 400L
