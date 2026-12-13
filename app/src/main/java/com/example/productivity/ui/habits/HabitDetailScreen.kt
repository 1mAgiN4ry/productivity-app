package com.example.productivity.ui.habits

import com.example.productivity.ui.firstDayOfWeek
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.productivity.data.habits.HabitCheckpoint
import com.example.productivity.data.habits.HabitDetail
import com.example.productivity.data.habits.Schedule
import com.example.productivity.ui.components.AppIcons
import com.example.productivity.ui.components.AppSheet
import com.example.productivity.ui.components.AppSnackbar
import com.example.productivity.ui.components.DropdownField
import com.example.productivity.ui.components.EditableTitle
import com.example.productivity.ui.components.InfoNote
import com.example.productivity.ui.components.PlainIconButton
import com.example.productivity.ui.components.PropertyRow
import com.example.productivity.ui.components.SectionLabel
import com.example.productivity.ui.components.SheetBody
import com.example.productivity.ui.components.TextInputDialog
import com.example.productivity.ui.components.TimeEntry
import com.example.productivity.ui.components.TimeInput
import com.example.productivity.ui.components.bottomRule
import com.example.productivity.ui.components.dashedBorder
import com.example.productivity.ui.components.dmMono
import com.example.productivity.ui.components.dmSans
import com.example.productivity.ui.rememberNotificationPermissionRequest
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvBg1
import com.example.productivity.ui.theme.GruvBg2
import com.example.productivity.ui.theme.GruvFg0
import com.example.productivity.ui.theme.GruvFg3
import com.example.productivity.ui.theme.GruvRed
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/** Which pop-up is open on the page. */
private sealed interface PageDialog {
    data object Schedule : PageDialog
    data object AddCheckpoint : PageDialog
    data class RenameCheckpoint(val id: Long) : PageDialog
    data class Reminder(val id: Long) : PageDialog
    data class Day(val epochDay: Long) : PageDialog
}

/**
 * One habit: rename it, set how often and what counts, tick or untick any past day, see its
 * stats, or delete it.
 */
@Composable
fun HabitDetailScreen(vm: HabitDetailViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var dialog by rememberSaveable(stateSaver = PageDialogSaver) { mutableStateOf<PageDialog?>(null) }
    val detail = state.detail
    if (detail == null) {
        Box(Modifier.fillMaxSize().background(GruvBg0))
        // Deleted (here or elsewhere): leave.
        if (!state.loading) LaunchedEffect(Unit) { onBack() }
        return
    }
    val locale = LocalConfiguration.current.locales[0]
    val history = detail.history
    val checkpoints = detail.checkpoints
    val askForNotifications = rememberNotificationPermissionRequest()
    val archivedOn = detail.habit.archivedOn

    val snackbar = remember { SnackbarHostState() }
    UndoRemoveEffect(vm, snackbar)

    Box(Modifier.fillMaxSize().background(GruvBg0)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(64.dp).padding(start = 14.dp, end = 14.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlainIconButton(AppIcons.ChevronLeft, "Back to habits", onBack)
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                if (archivedOn != null) {
                    InfoNote(
                        "Archived on ${archivedOn.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale))}: " +
                            "off the list, with no reminders. Unarchive it to pick up where you left off; " +
                            "the days it was away count as skipped."
                    )
                }
                EditableTitle(
                    initial = detail.habit.title,
                    key = detail.habit.id,
                    description = "Habit name",
                    onChange = vm::rename,
                )

                Column {
                    PropertyRow("Schedule", onClick = { dialog = PageDialog.Schedule }) {
                        Text(describe(detail.setup.schedule, locale, firstDayOfWeek()), style = dmSans(16, FontWeight.Medium))
                    }
                    if (checkpoints.size > 1) {
                        DropdownField(
                            label = "Counts as done",
                            options = (1..checkpoints.size).map {
                                it to if (it == checkpoints.size) "All ${checkpoints.size}" else "Any $it of ${checkpoints.size}"
                            },
                            selected = history.minimumOn(detail.today),
                            onSelect = vm::setMinimum,
                            firstIsNone = false,
                        )
                    }
                }

                CheckpointsSection(
                    detail = detail,
                    onRename = { dialog = PageDialog.RenameCheckpoint(it) },
                onReminder = { dialog = PageDialog.Reminder(it) },
                    onRemove = vm::removeCheckpoint,
                    onReorder = vm::reorderCheckpoints,
                    onAdd = { dialog = PageDialog.AddCheckpoint },
                )

                HabitCalendar(
                    today = detail.today,
                    stateOf = history::dayState,
                    isScheduled = history::isScheduled,
                    isSkipped = history::isSkipped,
                    onDayClick = { date -> dialog = PageDialog.Day(date.toEpochDay()) },
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionLabel("Stats")
                    HabitStatsGrid(detail.stats)
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    if (archivedOn == null) {
                        PageAction("Archive habit", GruvFg0) {
                            scope.launch {
                                vm.archive()
                                onBack()
                            }
                        }
                    } else {
                        PageAction("Unarchive", GruvFg0, vm::unarchive)
                    }
                    PageAction("Delete habit", GruvRed) {
                        scope.launch {
                            vm.delete()
                            onBack()
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp)) { AppSnackbar(it) }
    }

    when (val open = dialog) {
        PageDialog.Schedule -> AppSheet(onDismiss = { dialog = null }) {
            SheetBody {
                Text("Schedule", style = dmSans(22, FontWeight.Bold))
                SchedulePicker(detail.setup.schedule, vm::setSchedule)
                if (history.hasTicksBefore(detail.today)) {
                    InfoNote("Changes apply from today. Earlier days keep the schedule they had, so past streaks stay as they were.")
                }
            }
        }
        PageDialog.AddCheckpoint -> TextInputDialog(
            heading = "Add checkpoint",
            initial = "",
            confirmLabel = "Add",
            onConfirm = vm::addCheckpoint,
            onDismiss = { dialog = null },
        )
        is PageDialog.RenameCheckpoint -> {
            val checkpoint = checkpoints.find { it.id == open.id }
            if (checkpoint == null) {
                dialog = null
            } else {
                TextInputDialog(
                    heading = "Rename checkpoint",
                    initial = checkpoint.title ?: detail.habit.title,
                    confirmLabel = "Rename",
                    onConfirm = { vm.renameCheckpoint(checkpoint.id, it) },
                    onDismiss = { dialog = null },
                )
            }
        }
        is PageDialog.Reminder -> {
            val checkpoint = checkpoints.find { it.id == open.id }
            if (checkpoint == null) {
                dialog = null
            } else {
                HabitReminderDialog(
                    label = checkpoint.label(detail),
                    initial = checkpoint.remindAt,
                    onSave = {
                        vm.setReminder(checkpoint.id, it)
                        if (it != null) askForNotifications()
                    },
                    onDismiss = { dialog = null },
                )
            }
        }
        is PageDialog.Day -> DaySheet(
            detail = detail,
            date = LocalDate.ofEpochDay(open.epochDay),
            onTick = { id, done -> vm.setTick(id, LocalDate.ofEpochDay(open.epochDay), done) },
            onSkip = { vm.setSkip(LocalDate.ofEpochDay(open.epochDay), it) },
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
}

/**
 * The habit's checkpoints today: tap one to rename it, × to remove it (when there's more than
 * one), long-press and drag to reorder. A plain habit's single checkpoint shows the habit's own
 * name until it's given one.
 */
@Composable
private fun CheckpointsSection(
    detail: HabitDetail,
    onRename: (Long) -> Unit,
    onReminder: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onReorder: (List<Long>) -> Unit,
    onAdd: () -> Unit,
) {
    val drag = remember { ColumnDrag() }
    val ids = detail.checkpoints.map { it.id }
    // A fresh order from the database replaces the one shown since the drop.
    LaunchedEffect(ids) { if (drag.draggingId == null) drag.order = null }
    val checkpoints = drag.arrange(detail.checkpoints) { it.id }
    val currentIds by rememberUpdatedState(checkpoints.map { it.id })

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel("Checkpoints")
        Column {
            checkpoints.forEachIndexed { index, checkpoint ->
                val id = checkpoint.id
                val dragging = drag.draggingId == id
                CheckpointRow(
                    label = checkpoint.label(detail),
                    remindAt = checkpoint.remindAt,
                    dragging = dragging,
                    onClick = { onRename(id) },
                    onReminder = { onReminder(id) },
                    onRemove = if (checkpoints.size > 1) ({ onRemove(id) }) else null,
                    onMoveUp = if (index > 0) ({ onReorder(currentIds.moved(index, index - 1)) }) else null,
                    onMoveDown = if (index < checkpoints.lastIndex) ({ onReorder(currentIds.moved(index, index + 1)) }) else null,
                    modifier = Modifier
                        .then(if (dragging) Modifier.zIndex(1f).graphicsLayer { translationY = drag.offset } else Modifier)
                        .pointerInput(id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { drag.start(id, currentIds, size.height.toFloat()) },
                                onDrag = { change, amount ->
                                    change.consume()
                                    drag.drag(amount.y)
                                },
                                onDragEnd = { drag.finish()?.let(onReorder) },
                                onDragCancel = { drag.finish()?.let(onReorder) },
                            )
                        },
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(role = Role.Button, onClick = onAdd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(AppIcons.PlusThin, contentDescription = null, tint = GruvFg3, modifier = Modifier.size(18.dp))
                Text("Add checkpoint", style = dmSans(16, FontWeight.Medium, GruvFg3))
            }
        }
        if (checkpoints.size == 1) {
            InfoNote("Add checkpoints for habits with several parts, like brushing morning and evening and flossing.")
        }
    }
}

/**
 * Drag-to-reorder for a short, plain column of equal-height rows: the held row swaps with its
 * neighbour once it has moved half a row, and the order is saved on drop.
 */
private class ColumnDrag {
    var draggingId by mutableStateOf<Long?>(null)
        private set
    var order by mutableStateOf<List<Long>?>(null)
    var offset by mutableFloatStateOf(0f)
        private set
    private var rowHeight = 1f

    fun <T> arrange(items: List<T>, id: (T) -> Long): List<T> {
        val ids = order ?: return items
        val byId = items.associateBy(id)
        return if (ids.size == items.size && ids.all(byId::containsKey)) ids.map(byId::getValue) else items
    }

    fun start(id: Long, ids: List<Long>, height: Float) {
        draggingId = id
        order = ids
        offset = 0f
        rowHeight = height.coerceAtLeast(1f)
    }

    fun drag(dy: Float) {
        val id = draggingId ?: return
        val ids = order ?: return
        offset += dy
        val from = ids.indexOf(id)
        if (offset > rowHeight / 2 && from < ids.lastIndex) {
            order = ids.moved(from, from + 1)
            offset -= rowHeight
        } else if (offset < -rowHeight / 2 && from > 0) {
            order = ids.moved(from, from - 1)
            offset += rowHeight
        }
    }

    fun finish(): List<Long>? {
        val started = draggingId ?: return null
        draggingId = null
        offset = 0f
        return order?.takeIf { started in it }
    }
}

/** "Removed “Floss”" with Undo. */
@Composable
private fun UndoRemoveEffect(vm: HabitDetailViewModel, host: SnackbarHostState) {
    val pending by vm.removed.collectAsStateWithLifecycle()
    LaunchedEffect(pending) {
        val removed = pending ?: return@LaunchedEffect
        val result = host.showSnackbar(
            message = "Removed “${removed.checkpoint.title ?: "checkpoint"}”",
            actionLabel = "Undo",
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) vm.undoRemove(removed) else vm.dismissRemoved(removed)
    }
}

private fun HabitCheckpoint.label(detail: HabitDetail) = title ?: detail.habit.title

@Composable
private fun CheckpointRow(
    label: String,
    remindAt: LocalTime?,
    dragging: Boolean,
    onClick: () -> Unit,
    onReminder: () -> Unit,
    onRemove: (() -> Unit)?,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .background(if (dragging) GruvBg1 else GruvBg0)
            .clickable(role = Role.Button, onClickLabel = "Rename", onClick = onClick)
            .semantics {
                customActions = listOfNotNull(
                    onMoveUp?.let { CustomAccessibilityAction("Move up") { it(); true } },
                    onMoveDown?.let { CustomAccessibilityAction("Move down") { it(); true } },
                )
            }
            .bottomRule(GruvBg2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = dmSans(16, FontWeight.Medium), modifier = Modifier.weight(1f))
        ReminderButton(label, remindAt, onReminder)
        if (onRemove != null) PlainIconButton(AppIcons.Close, "Remove $label", onRemove, iconSize = 18.dp)
    }
}

/**
 * One day of a habit: tick what was done (each checkpoint, or the habit itself if it has just
 * one), or set the day aside. For a weekly-style habit, skipping sets aside the whole week.
 */
@Composable
private fun DaySheet(
    detail: HabitDetail,
    date: LocalDate,
    onTick: (Long, Boolean) -> Unit,
    onSkip: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val history = detail.history
    val ticked = history.ticksOn(date)
    val onDay = history.checkpointsOn(date)
    val weekly = history.setupOn(date).schedule is Schedule.PerWeek
    val skipped = history.isSkipped(date)
    AppSheet(onDismiss) {
        SheetBody {
            Text(
                if (date == detail.today) "Today" else date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale)),
                style = dmSans(22, FontWeight.Bold),
            )
            Column {
                for (checkpoint in onDay) {
                    val done = checkpoint.id in ticked
                    SheetToggleRow(
                        label = if (onDay.size == 1) "Done" else checkpoint.label(detail),
                        checked = done,
                        onChange = { onTick(checkpoint.id, it) },
                    ) { SquircleTick(checked = done, size = 22.dp) }
                }
                SheetToggleRow(
                    label = if (weekly) "Skip this week" else "Skip this day",
                    checked = skipped,
                    onChange = onSkip,
                ) { SkipMark(skipped) }
            }
            val minimum = history.minimumOn(date)
            Text(
                when {
                    weekly && skipped -> "This week is set aside: it won't count, and won't break the streak."
                    skipped -> "This day is set aside: it won't count, and won't break the streak."
                    onDay.size == 1 -> "Skip a day you couldn't do it, so it doesn't break the streak."
                    minimum == onDay.size -> "All ${onDay.size} make the day count."
                    else -> "Any $minimum of ${onDay.size} make the day count."
                },
                style = dmSans(13, color = GruvFg3),
            )
        }
    }
}

@Composable
private fun SheetToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, mark: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .bottomRule(GruvBg2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        mark()
        Text(label, style = dmSans(16, FontWeight.Medium, GruvFg0))
    }
}

/** The calendar's dashed ring, small: filled in when skipped. */
@Composable
private fun SkipMark(skipped: Boolean) {
    Box(
        Modifier
            .size(22.dp)
            .dashedBorder(GruvFg0, radius = 11.dp)
            .then(if (skipped) Modifier.padding(5.dp).clip(CircleShape).background(GruvFg0) else Modifier),
    )
}

/** A bell, with the time when a reminder is set: "🔔 08:00". */
@Composable
private fun ReminderButton(label: String, remindAt: LocalTime?, onClick: () -> Unit) {
    val time = remindAt?.format(DateTimeFormatter.ofPattern("HH:mm"))
    Row(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (time == null) "Add a reminder for $label" else "Reminder for $label at $time" }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(AppIcons.Bell, contentDescription = null, tint = if (time == null) GruvFg3 else GruvFg0, modifier = Modifier.size(18.dp))
        if (time != null) Text(time, style = dmMono(14, GruvFg0))
    }
}

/** A checkpoint's reminder time, 24-hour; Remove when one is set. Starts at 09:00. */
@Composable
private fun HabitReminderDialog(label: String, initial: LocalTime?, onSave: (LocalTime?) -> Unit, onDismiss: () -> Unit) {
    var hour by rememberSaveable { mutableStateOf(TimeEntry.twoDigits(initial?.hour ?: 9)) }
    var minute by rememberSaveable { mutableStateOf(TimeEntry.twoDigits(initial?.minute ?: 0)) }
    val time = TimeEntry.parse(hour, minute)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remind me: $label") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TimeInput(hour, minute, onHour = { hour = it }, onMinute = { minute = it })
                Text("Every day it's due, unless it's already ticked or skipped.", style = dmSans(13, color = GruvFg3))
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    time?.let(onSave)
                    onDismiss()
                },
                enabled = time != null,
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (initial != null) TextButton(onClick = { onSave(null); onDismiss() }) { Text("Remove") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
        containerColor = GruvBg1,
    )
}

@Composable
private fun PageAction(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Text(
        text = text,
        style = dmSans(14, FontWeight.Bold, color),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    )
}

/** Keeps the open pop-up across rotation. */
private val PageDialogSaver = androidx.compose.runtime.saveable.Saver<PageDialog?, String>(
    save = {
        when (it) {
            PageDialog.Schedule -> "schedule"
            PageDialog.AddCheckpoint -> "add"
            is PageDialog.RenameCheckpoint -> "rename:${it.id}"
            is PageDialog.Reminder -> "reminder:${it.id}"
            is PageDialog.Day -> "day:${it.epochDay}"
            null -> ""
        }
    },
    restore = {
        val (kind, value) = (it.split(":", limit = 2) + "").let { parts -> parts[0] to parts[1] }
        when (kind) {
            "schedule" -> PageDialog.Schedule
            "add" -> PageDialog.AddCheckpoint
            "rename" -> PageDialog.RenameCheckpoint(value.toLong())
            "reminder" -> PageDialog.Reminder(value.toLong())
            "day" -> PageDialog.Day(value.toLong())
            else -> null
        }
    },
)

private fun <T> List<T>.moved(from: Int, to: Int): List<T> = toMutableList().apply { add(to, removeAt(from)) }
