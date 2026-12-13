package com.example.productivity.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.productivity.alerts.HabitNotifier
import com.example.productivity.alerts.TaskNotifier
import com.example.productivity.data.AppSettings
import com.example.productivity.data.DataBackup
import com.example.productivity.timer.PomodoroSettings
import com.example.productivity.timer.TimerNotifications
import com.example.productivity.ui.components.AppMenu
import com.example.productivity.ui.components.AppSnackbar
import com.example.productivity.ui.components.InfoNote
import com.example.productivity.ui.components.dmSans
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvBg1
import com.example.productivity.ui.theme.GruvRed
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import kotlinx.coroutines.launch

/**
 * Settings: the Pomodoro's sessions, the habits' week, notifications, the user's data, and
 * about. The app is fully local, so backups are files the user exports and keeps where they like.
 */
@Composable
fun SettingsScreen(backup: DataBackup, settings: AppSettings, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val locale = LocalConfiguration.current.locales[0]
    var working by remember { mutableStateOf(false) }
    /** The backup chosen to import, waiting for the user to confirm. */
    var importing by rememberSaveable { mutableStateOf<Uri?>(null) }
    var undoing by rememberSaveable { mutableStateOf(false) }
    var licences by rememberSaveable { mutableStateOf(false) }
    if (licences) {
        LicencesScreen(onBack = { licences = false }, modifier = modifier)
        return
    }

    fun run(done: String?, action: suspend () -> Unit) {
        working = true
        scope.launch {
            val message = try {
                action()
                done
            } catch (e: Exception) {
                e.message ?: "That didn't work."
            }
            working = false
            message?.let { snackbar.showSnackbar(it) }
        }
    }

    val exportTo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            run("Exported your habits, tasks and settings.") {
                backup.export(uri)
                settings.exported()
            }
        }
    }
    val importFrom = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importing = uri
    }

    Box(modifier.fillMaxSize().background(GruvBg0)) {
        val focus = LocalFocusManager.current
        Column(
            Modifier
                .fillMaxSize()
                // A tap anywhere else closes a minutes field being typed in, which saves it.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(pass = PointerEventPass.Initial)
                        val up = waitForUpOrCancellation(pass = PointerEventPass.Initial)
                        if (up != null && !up.isConsumed) focus.clearFocus()
                    }
                }
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                "Settings",
                style = dmSans(34, FontWeight.Bold),
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 0.dp),
            )
            PomodoroSettingsSection(settings)
            HabitSettingsSection(settings)
            NotificationSettingsSection()
            SettingsSection("Your data")
            val lastExport by settings.lastExport.collectAsState()
            val today = LocalDate.now()
            val exportedOn = lastExport?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
            SettingRow(
                "Export data",
                "Save your habits, tasks and settings to a file. ${lastExported(exportedOn, today)}",
                enabled = !working,
                warning = exportedOn != null && exportedOn.plusDays(EXPORT_STALE_DAYS).isBefore(today),
            ) {
                exportTo.launch("on-with-it-backup-${LocalDate.now()}.db")
            }
            SettingRow("Import data", "Replace everything with a backup file", enabled = !working) {
                importFrom.launch(arrayOf("*/*"))
            }
            val saved = backup.beforeImport
            if (saved.exists()) {
                val date = Instant.ofEpochMilli(saved.lastModified()).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("d MMMM, HH:mm", locale))
                SettingRow("Undo last import", "Go back to your data from before importing on $date", enabled = !working) {
                    undoing = true
                }
            }
            InfoNote(
                "Everything stays on this phone; nothing is backed up online. Export now and then, " +
                    "and keep the file somewhere safe, so a lost or reset phone doesn't take your " +
                    "habits and tasks with it.",
                modifier = Modifier.padding(24.dp),
            )
            SettingsSection("About")
            SettingRow("Version", appVersion(context), onClick = null)
            SettingRow("Licences", "The open-source fonts and libraries in this app") { licences = true }
            Spacer(Modifier.height(24.dp))
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp)) { AppSnackbar(it) }
    }

    importing?.let { uri ->
        ConfirmDialog(
            title = "Replace everything?",
            text = "All habits, tasks and settings will be replaced with the ones in this backup, and the app " +
                "will restart. Until your next import, Settings can undo it.",
            confirm = "Replace",
            onConfirm = {
                importing = null
                run(done = null) {
                    backup.import(uri)
                    DataBackup.restartApp(context)
                }
            },
            onDismiss = { importing = null },
        )
    }
    if (undoing) {
        ConfirmDialog(
            title = "Undo last import?",
            text = "Your habits, tasks and settings go back to how they were before the import, and the app will restart. " +
                "Anything changed since the import is lost.",
            confirm = "Undo import",
            onConfirm = {
                undoing = false
                run(done = null) {
                    backup.undoImport()
                    DataBackup.restartApp(context)
                }
            },
            onDismiss = { undoing = false },
        )
    }
}

@Composable
private fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = GruvRed) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = GruvBg1,
    )
}

@Composable
private fun PomodoroSettingsSection(settings: AppSettings) {
    val pomodoro by settings.pomodoro.collectAsState()
    fun set(change: PomodoroSettings.() -> PomodoroSettings) = settings.updatePomodoro(change)
    val minutes = { n: Int -> "$n min" }
    SettingsSection("Pomodoro")
    StepperRow("Focus", pomodoro.focusMinutes, PomodoroSettings.FOCUS_MINUTES, minutes, unit = "min") {
        set { copy(focusMinutes = it(focusMinutes)) }
    }
    StepperRow("Short break", pomodoro.shortBreakMinutes, PomodoroSettings.BREAK_MINUTES, minutes, unit = "min") {
        set { copy(shortBreakMinutes = it(shortBreakMinutes)) }
    }
    StepperRow("Long break", pomodoro.longBreakMinutes, PomodoroSettings.BREAK_MINUTES, minutes, unit = "min") {
        set { copy(longBreakMinutes = it(longBreakMinutes)) }
    }
    StepperRow("Sessions before a long break", pomodoro.sessionsPerCycle, PomodoroSettings.SESSIONS, { "$it" }) {
        set { copy(sessionsPerCycle = it(sessionsPerCycle)) }
    }
    ToggleRow(
        "Start the next session automatically",
        "Breaks and focus sessions follow on without pressing Start",
        pomodoro.autoStart,
    ) { set { copy(autoStart = it) } }
    ToggleRow(
        "Chime in the app",
        "Play a sound when a session ends while the app is open",
        pomodoro.chime,
    ) { set { copy(chime = it) } }
}

@Composable
private fun HabitSettingsSection(settings: AppSettings) {
    val chosen by settings.weekStart.collectAsState()
    val locale = LocalConfiguration.current.locales[0]
    val phone = WeekFields.of(locale).firstDayOfWeek
    val name = { day: DayOfWeek -> day.getDisplayName(TextStyle.FULL, locale) }
    var open by remember { mutableStateOf(false) }
    SettingsSection("Habits")
    Box {
        SettingRow(
            "Week starts on",
            "${chosen?.let(name) ?: "${name(phone)} (phone's setting)"}. Weekly habits count from this day, " +
                "past weeks included.",
        ) { open = true }
        AppMenu(
            expanded = open,
            onDismiss = { open = false },
            items = listOf("Phone's setting (${name(phone)})" to { settings.setWeekStart(null) }) +
                listOf(DayOfWeek.MONDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY).map { day ->
                    name(day) to { settings.setWeekStart(day) }
                },
        )
    }
}

@Composable
private fun NotificationSettingsSection() {
    val context = LocalContext.current
    // Rechecked on return from the system's pages, where these get changed.
    var checks by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { checks++ }
    val allowed = remember(checks) { SystemSettings.notificationsAllowed(context) }
    val exact = remember(checks) { SystemSettings.exactAlarmsAllowed(context) }
    val channels = listOf(
        Triple(TaskNotifier.CHANNEL, "Task reminders", "Before a task is due, and on check-back dates"),
        Triple(HabitNotifier.CHANNEL, "Habit reminders", "At the times set on a habit's checkpoints"),
        Triple(TimerNotifications.CHANNEL_DONE, "Pomodoro sessions", "When a focus session or break ends"),
    )
    val channelsOn = remember(checks) { channels.associate { (id) -> id to SystemSettings.channelOn(context, id) } }

    SettingsSection("Notifications")
    if (!allowed) {
        SettingRow(
            "Notifications are off",
            "Reminders and the timer can't alert you. Tap to allow them.",
            warning = true,
        ) { SystemSettings.openAppNotifications(context) }
    }
    if (!exact) {
        SettingRow(
            "Reminders may be late",
            "Without permission for alarms, reminders and the timer can go off minutes late. Tap to allow it.",
            warning = true,
        ) { SystemSettings.openExactAlarms(context) }
    }
    channels.forEach { (id, title, detail) ->
        // With notifications off for the whole app, the warning above already says so.
        val off = allowed && !channelsOn.getValue(id)
        SettingRow(title, if (off) "Off · $detail" else detail) { SystemSettings.openChannel(context, id) }
    }
}

/** After this many days the last export shows as a warning: a month of habits is worth keeping. */
private const val EXPORT_STALE_DAYS = 30L

/** "Never exported yet.", "Last exported today.", "Last exported 3 days ago." */
internal fun lastExported(on: LocalDate?, today: LocalDate): String {
    val days = on?.let { ChronoUnit.DAYS.between(it, today) } ?: return "Never exported yet."
    return when {
        days <= 0 -> "Last exported today."
        days == 1L -> "Last exported yesterday."
        else -> "Last exported $days days ago."
    }
}

private fun appVersion(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "Unknown"
} catch (e: PackageManager.NameNotFoundException) {
    "Unknown"
}
