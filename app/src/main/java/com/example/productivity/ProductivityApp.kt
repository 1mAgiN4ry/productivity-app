package com.example.productivity

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import com.example.productivity.alerts.TaskNotifier
import com.example.productivity.data.AppDatabase
import com.example.productivity.data.dateChanges
import com.example.productivity.data.habits.HabitRepository
import com.example.productivity.data.tasks.SampleData
import com.example.productivity.data.tasks.TaskFilterStore
import com.example.productivity.data.tasks.TaskRepository
import com.example.productivity.timer.AndroidTimerEffects
import com.example.productivity.timer.PomodoroTimer
import com.example.productivity.timer.PrefsTimerStore
import com.example.productivity.timer.TimerNotifications
import com.example.productivity.ui.habits.HabitUndo
import com.example.productivity.ui.tasks.TaskUndo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch

/** App-wide singletons, created once per process. */
class AppContainer(context: Context) {
    /**
     * For writes that must finish even if the screen that started them closes (e.g. the last
     * keystroke of a title edit as you tap Back). Screen-scoped coroutines would cancel them.
     */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase = AppDatabase.create(context)
    /** Date, time and time zone change broadcasts, shared by everything that needs them. */
    private val dateChanges = context.dateChanges().shareIn(appScope, SharingStarted.WhileSubscribed())

    val taskRepository = TaskRepository(database, dateChanges = dateChanges)
    val taskUndo = TaskUndo()
    val taskFilter = TaskFilterStore(context.getSharedPreferences("tasks", Context.MODE_PRIVATE))

    val habitRepository = HabitRepository(database, dateChanges = dateChanges)
    val habitUndo = HabitUndo()

    val taskNotifier = TaskNotifier(context, taskRepository, dateChanges, appScope)

    /** App-wide, not screen-scoped, so a session keeps running in the background. */
    val pomodoroTimer = PomodoroTimer(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        taskTitle = { id -> taskRepository.observeTask(id).map { it?.task?.title } },
        store = PrefsTimerStore(context),
        effects = AndroidTimerEffects(context),
    )
}

class ProductivityApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        TimerNotifications.createChannels(this)
        TaskNotifier.createChannel(this)
        container = AppContainer(this)
        container.taskNotifier.start()
        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            loadSampleDataOnce()
        }
    }

    /** Debug builds only: fill the database with the mockup's examples the first time. */
    private fun loadSampleDataOnce() {
        val prefs = getSharedPreferences("debug", MODE_PRIVATE)
        if (prefs.getBoolean(SAMPLE_DATA_LOADED, false)) return
        container.appScope.launch {
            SampleData.load(container.taskRepository)
            prefs.edit().putBoolean(SAMPLE_DATA_LOADED, true).apply()
        }
    }

    private companion object {
        const val SAMPLE_DATA_LOADED = "sample_data_loaded"
    }
}
