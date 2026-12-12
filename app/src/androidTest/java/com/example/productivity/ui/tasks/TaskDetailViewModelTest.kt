package com.example.productivity.ui.tasks

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.productivity.data.AppDatabase
import com.example.productivity.data.tasks.TaskRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Title edits are saved once typing pauses, and straight away on leaving the page. */
@RunWith(AndroidJUnit4::class)
class TaskDetailViewModelTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: TaskRepository
    private val writes = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val store = ViewModelStore()

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
        repo = TaskRepository(db)
    }

    @After
    fun tearDown() {
        writes.cancel()
        db.close()
    }

    private fun viewModel(taskId: Long): TaskDetailViewModel = onMain {
        val factory = viewModelFactory { initializer { TaskDetailViewModel(repo, TaskUndo(), writes, taskId) } }
        ViewModelProvider(store, factory)[TaskDetailViewModel::class.java]
    }

    @Test
    fun typingQuicklySavesTheFinalTitleOncePaused() {
        val id = runBlocking { repo.createTask("Renew") }
        val vm = viewModel(id)
        onMain { listOf("Renew b", "Renew bi", "Renew bike lock").forEach(vm::rename) }

        // Not yet: still within the pause.
        assertEquals("Renew", title(id))
        waitFor { title(id) == "Renew bike lock" }
    }

    @Test
    fun leavingThePageSavesStraightAway() {
        val id = runBlocking { repo.createTask("Renew") }
        val vm = viewModel(id)
        onMain {
            vm.rename("Renew bike lock")
            store.clear() // Back pressed before the pause ends.
        }
        waitFor(timeoutMillis = 300) { title(id) == "Renew bike lock" }
    }

    @Test
    fun deletingDropsAnUnsavedTitle() {
        val id = runBlocking { repo.createTask("Renew") }
        val vm = viewModel(id)
        onMain { vm.rename("Renew bike lock") }
        runBlocking { vm.delete() }
        onMain { store.clear() }
        Thread.sleep(600) // Past the pause: nothing should try to rename the deleted task.
        assertNull(runBlocking { repo.getTask(id) })
    }

    private fun title(id: Long) = runBlocking { repo.getTask(id)?.title }

    private fun <T> onMain(block: () -> T): T {
        var result: Result<T>? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { result = runCatching(block) }
        return result!!.getOrThrow()
    }

    private fun waitFor(timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "Timed out" }
            Thread.sleep(20)
        }
    }
}
