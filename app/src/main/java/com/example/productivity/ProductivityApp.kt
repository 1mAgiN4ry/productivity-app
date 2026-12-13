package com.example.productivity

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import com.example.productivity.alerts.HabitNotifier
import com.example.productivity.alerts.TaskNotifier
import com.example.productivity.data.AppDatabase
import com.example.productivity.data.AppSettings
import com.example.productivity.data.DataBackup
import com.example.productivity.data.dateChanges
import com.example.productivity.data.habits.HabitRepository
import com.example.productivity.data.habits.HabitSampleData
import com.example.productivity.data.tasks.SampleData
import com.example.productivity.data.tasks.TaskFilterStore
import com.example.productivity.data.tasks.TaskRepository
import com.example.productivity.timer.AndroidTimerEffects
import com.example.productivity.timer.PomodoroTimer
import com.example.productivity.timer.PrefsTimerStore
import com.example.productivity.timer.TimerNotifications
import com.example.productivity.widget.HabitWidget
import com.example.productivity.widget.PomodoroWidget
import com.example.productivity.widget.TaskWidget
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

    /** The choices made in Settings. */
    val settings = AppSettings(context.getSharedPreferences("settings", Context.MODE_PRIVATE))

    val taskRepository = TaskRepository(database, dateChanges = dateChanges)
    val taskUndo = TaskUndo()
    val taskFilter = TaskFilterStore(context.getSharedPreferences("tasks", Context.MODE_PRIVATE))

    val habitRepository = HabitRepository(
        database,
        dateChanges = dateChanges,
        firstDayOfWeek = settings::firstDayOfWeek,
        weekStartChanges = settings.weekStart,
    )
    val dataBackup = DataBackup(context, database, settings)
    val habitUndo = HabitUndo()

    val taskNotifier = TaskNotifier(context, taskRepository, dateChanges, appScope)
    val habitNotifier = HabitNotifier(context, habitRepository, dateChanges, appScope)

    /** App-wide, not screen-scoped, so a session keeps running in the background. */
    val pomodoroTimer = PomodoroTimer(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        taskTitle = { id -> taskRepository.observeTask(id).map { it?.task?.title } },
        habitTitle = habitRepository::checkpointLabel,
        store = PrefsTimerStore(context),
        effects = AndroidTimerEffects(context, chimeOn = { settings.pomodoro.value.chime }),
        settings = settings.pomodoro,
    )
}

class ProductivityApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        TimerNotifications.createChannels(this)
        TaskNotifier.createChannel(this)
        HabitNotifier.createChannel(this)
        container = AppContainer(this)
        container.taskNotifier.start()
        container.habitNotifier.start()
        HabitWidget.keepUpdated(this, container.habitRepository, container.appScope)
        TaskWidget.keepUpdated(this, container.taskRepository, container.appScope)
        PomodoroWidget.keepUpdated(this, container.pomodoroTimer, container.appScope)
        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            loadSampleDataOnce()
        }
    }

    /**
     * Debug builds only: fill the database with examples the first time. Each set has its own
     * flag, so installs that already had the earlier sets still get the later ones.
     */
    private fun loadSampleDataOnce() {
        val prefs = getSharedPreferences("debug", MODE_PRIVATE)
        container.appScope.launch {
            if (!prefs.getBoolean(SAMPLE_DATA_LOADED, false)) {
                SampleData.load(container.taskRepository)
                prefs.edit().putBoolean(SAMPLE_DATA_LOADED, true).apply()
            }
            if (!prefs.getBoolean(HABIT_SAMPLE_DATA_LOADED, false)) {
                HabitSampleData.load(container.habitRepository)
                prefs.edit().putBoolean(HABIT_SAMPLE_DATA_LOADED, true).apply()
            }
            if (!prefs.getBoolean(HABIT_SCHEDULE_SAMPLES_LOADED, false)) {
                HabitSampleData.loadSchedules(container.habitRepository)
                prefs.edit().putBoolean(HABIT_SCHEDULE_SAMPLES_LOADED, true).apply()
            }
        }
    }

    private companion object {
        const val SAMPLE_DATA_LOADED = "sample_data_loaded"
        const val HABIT_SAMPLE_DATA_LOADED = "habit_sample_data_loaded"
        const val HABIT_SCHEDULE_SAMPLES_LOADED = "habit_schedule_samples_loaded"
    }
}
