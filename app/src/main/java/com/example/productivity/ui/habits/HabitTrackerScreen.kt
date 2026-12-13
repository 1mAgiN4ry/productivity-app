package com.example.productivity.ui.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.productivity.data.habits.HabitStatus
import com.example.productivity.data.habits.Schedule
import com.example.productivity.ui.components.AppIcons
import com.example.productivity.ui.components.AppSheet
import com.example.productivity.ui.components.AppSnackbar
import com.example.productivity.ui.components.EmptyMessage
import com.example.productivity.ui.components.PlainIconButton
import com.example.productivity.ui.components.PrimaryButton
import com.example.productivity.ui.components.RoundIconToggle
import com.example.productivity.ui.components.SheetBody
import com.example.productivity.ui.components.SquircleShape
import com.example.productivity.ui.components.TitleField
import com.example.productivity.ui.components.bottomRule
import com.example.productivity.ui.components.dashedBorder
import com.example.productivity.ui.components.dmMono
import com.example.productivity.ui.components.dmSans
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvBg1
import com.example.productivity.ui.theme.GruvBg2
import com.example.productivity.ui.theme.GruvFg0
import com.example.productivity.ui.theme.GruvFg3
import com.example.productivity.ui.theme.GruvYellow
import kotlinx.coroutines.launch

/**
 * Habits due today: tick with the squircles, tap a habit to open it, long-press and drag to
 * reorder. Habits not due today (a day off their schedule, or a weekly target already met) are
 * hidden until the eye is on, as blocked tasks are on the Task List.
 */
@Composable
fun HabitTrackerScreen(
    vm: HabitViewModel,
    onOpenHabit: (Long) -> Unit,
    onOpenArchived: () -> Unit = {},
    onStartPomodoro: (checkpointId: Long) -> Unit = {},
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var creating by rememberSaveable { mutableStateOf(false) }
    /** The habit whose ▶ asked which checkpoint to focus on. */
    var focusing by rememberSaveable { mutableStateOf<Long?>(null) }
    val listState = rememberLazyListState()
    val reorder = remember(listState) { Reorder(listState) }

    UndoDeleteEffect(vm, snackbar)
    // A fresh order from the database replaces the one shown since the drop.
    LaunchedEffect(state.shown) { if (reorder.draggingId == null) reorder.order = null }

    val habits = reorder.arrange(state.shown)
    // Read by drag gestures, which outlive a single composition.
    val currentIds by rememberUpdatedState(habits.ids())

    Box(Modifier.fillMaxSize().background(GruvBg0)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Habits", style = dmSans(28, FontWeight.Bold), modifier = Modifier.weight(1f))
                RoundIconToggle(
                    icon = AppIcons.Eye,
                    description = "Show habits not due today",
                    pressed = state.showHidden,
                    onClick = vm::toggleHidden,
                )
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
                if (!state.loading && state.all.isEmpty()) {
                    item(key = "empty") { EmptyMessage("No habits yet. Tap New to add one, then tick it off each day.") }
                } else if (!state.loading && habits.isEmpty()) {
                    item(key = "empty") { EmptyMessage("Nothing due today.") }
                }
                items(habits, key = { it.habit.id }) { status ->
                    val id = status.habit.id
                    val dragging = reorder.draggingId == id
                    val index = habits.indexOf(status)
                    val weekly = status.schedule is Schedule.PerWeek
                    val skip = { skipped: Boolean ->
                        vm.setSkip(id, skipped)
                        if (skipped) {
                            scope.launch {
                                val result = snackbar.showSnackbar(
                                    message = "Skipped “${status.habit.title}” ${if (weekly) "this week" else "today"}",
                                    actionLabel = "Undo",
                                    duration = SnackbarDuration.Short,
                                )
                                if (result == SnackbarResult.ActionPerformed) vm.setSkip(id, false)
                            }
                        }
                    }
                    SwipeToSkip(
                        skipped = status.skipped,
                        weekly = weekly,
                        onSkip = skip,
                        modifier = Modifier
                            .then(
                                if (dragging) {
                                    Modifier.zIndex(1f).graphicsLayer { translationY = reorder.offset }
                                } else {
                                    Modifier.animateItem()
                                }
                            ),
                    ) {
                        HabitRow(
                            status = status,
                            dragging = dragging,
                            onTick = { checkpointId, done -> vm.setTick(checkpointId, state.today, done) },
                            onOpen = { onOpenHabit(id) },
                            onStart = status.focusable().let { open ->
                                when {
                                    open.isEmpty() -> null
                                    open.size == 1 -> ({ onStartPomodoro(open.single().id) })
                                    else -> ({ focusing = id })
                                }
                            },
                            onMoveUp = if (index > 0) ({ vm.reorder(habits.ids().moved(index, index - 1)) }) else null,
                            onMoveDown = if (index < habits.lastIndex) ({ vm.reorder(habits.ids().moved(index, index + 1)) }) else null,
                            modifier = Modifier
                                .pointerInput(id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { reorder.start(id, currentIds) },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            reorder.drag(amount.y)
                                        },
                                        onDragEnd = { reorder.finish()?.let(vm::reorder) },
                                        onDragCancel = { reorder.finish()?.let(vm::reorder) },
                                    )
                                },
                        )
                    }
                }
                item(key = "hidden") { HiddenHabitsLink(state.showHidden, state.hiddenCount, vm::toggleHidden) }
                if (state.archivedCount > 0) {
                    item(key = "archived") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clickable(role = Role.Button, onClick = onOpenArchived),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${state.archivedCount} archived", style = dmSans(14, FontWeight.Medium, GruvFg3))
                        }
                    }
                }
            }
            PrimaryButton(
                text = "New",
                icon = AppIcons.Plus,
                onClick = { creating = true },
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 16.dp),
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp)) { AppSnackbar(it) }
    }

    val focusStatus = focusing?.let { id -> state.all.firstOrNull { it.habit.id == id } }
    if (focusStatus != null) {
        FocusCheckpointSheet(
            status = focusStatus,
            onPick = {
                focusing = null
                onStartPomodoro(it)
            },
            onDismiss = { focusing = null },
        )
    }

    if (creating) {
        NewHabitSheet(
            onCreate = { title, schedule ->
                vm.createHabit(title, schedule)
                creating = false
            },
            onDismiss = { creating = false },
        )
    }
}

/** The checkpoints a focus session could be on: today's, not yet ticked. None if skipped or not due. */
private fun HabitStatus.focusable() =
    if (!isDue || skipped) emptyList() else checkpoints.filter { it.id !in tickedToday }

/** ▶ on a habit with several checkpoints left to do: which one is the session for? */
@Composable
private fun FocusCheckpointSheet(status: HabitStatus, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    AppSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                "Focus on",
                style = dmSans(22, FontWeight.Bold),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            Text(
                "When the session ends, you'll be asked whether to tick it.",
                style = dmSans(14, color = GruvFg3, lineHeight = 20),
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
            )
            for (checkpoint in status.focusable()) {
                Text(
                    text = checkpoint.title ?: status.habit.title,
                    style = dmSans(16, FontWeight.Medium),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button) { onPick(checkpoint.id) }
                        .bottomRule(GruvBg2)
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
        }
    }
}

/** A name and how often. Checkpoints and the minimum are set on the habit's page. */
@Composable
private fun NewHabitSheet(onCreate: (String, Schedule) -> Unit, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var schedule by rememberSaveable(stateSaver = ScheduleSaver) { mutableStateOf<Schedule>(Schedule.Daily) }
    val create = { if (title.isNotBlank()) onCreate(title, schedule) }
    AppSheet(onDismiss) {
        SheetBody {
            Text("New habit", style = dmSans(22, FontWeight.Bold))
            TitleField(title, { title = it }, "e.g. Stretch for 10 minutes", onDone = create)
            SchedulePicker(schedule) { schedule = it }
            PrimaryButton("Create habit", onClick = create, enabled = title.isNotBlank())
        }
    }
}

/** "3 not due today" with an eye, or "Hide habits not due today" while they're shown. */
@Composable
private fun HiddenHabitsLink(showHidden: Boolean, count: Int, onClick: () -> Unit) {
    if (count == 0) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .height(44.dp)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!showHidden) {
            Icon(AppIcons.Eye, contentDescription = null, tint = GruvFg3, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            if (showHidden) "Hide habits not due today" else "$count not due today",
            style = dmSans(14, FontWeight.Medium, GruvFg3),
        )
    }
}

/** "Deleted …" or "Archived …" with Undo, when coming back from doing so on a habit's page. */
@Composable
private fun UndoDeleteEffect(vm: HabitViewModel, host: SnackbarHostState) {
    val pending by vm.pendingUndo.collectAsStateWithLifecycle()
    LaunchedEffect(pending) {
        val change = pending ?: return@LaunchedEffect
        val verb = when (change) {
            is HabitPageChange.Deleted -> "Deleted"
            is HabitPageChange.Archived -> "Archived"
        }
        val result = host.showSnackbar(
            message = "$verb “${change.title}”",
            actionLabel = "Undo",
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) vm.undo(change) else vm.dismissUndo(change)
    }
}

private fun List<HabitStatus>.ids() = map { it.habit.id }

private fun <T> List<T>.moved(from: Int, to: Int): List<T> = toMutableList().apply { add(to, removeAt(from)) }

/**
 * Drag-to-reorder for the habit list. While a row is held, [order] is the order shown and
 * [offset] how far the row sits from its slot; rows swap once the held one's centre passes into
 * a neighbour. The order is saved on drop, and kept on screen until the database catches up.
 */
private class Reorder(private val list: LazyListState) {
    var draggingId by mutableStateOf<Long?>(null)
        private set
    var order by mutableStateOf<List<Long>?>(null)
    var offset by mutableFloatStateOf(0f)
        private set

    fun arrange(habits: List<HabitStatus>): List<HabitStatus> {
        val ids = order ?: return habits
        val byId = habits.associateBy { it.habit.id }
        // Only while it still covers exactly these habits (one may have been added or deleted meanwhile).
        return if (ids.size == habits.size && ids.all(byId::containsKey)) ids.map(byId::getValue) else habits
    }

    fun start(id: Long, ids: List<Long>) {
        draggingId = id
        order = ids
        offset = 0f
    }

    fun drag(dy: Float) {
        val id = draggingId ?: return
        val ids = order ?: return
        offset += dy
        val info = list.layoutInfo
        val held = info.visibleItemsInfo.firstOrNull { it.key == id } ?: return
        // Wait for the layout to catch up with the last swap before judging the next one.
        if (held.index != ids.indexOf(id)) return

        val centre = held.offset + offset + held.size / 2f
        val target = info.visibleItemsInfo.firstOrNull {
            it.key != id && it.key is Long && centre >= it.offset && centre < it.offset + it.size
        }
        if (target != null) {
            val from = ids.indexOf(id)
            val to = ids.indexOf(target.key as Long)
            order = ids.moved(from, to)
            // Where the held row's slot will be after the swap; keep the row under the finger.
            val newSlot = if (to > from) target.offset + target.size - held.size else target.offset
            offset += held.offset - newSlot
        }

        // Near the top or bottom edge: scroll so rows out of view can be reached.
        val top = held.offset + offset
        val edge = held.size / 2f
        val scroll = when {
            top + held.size > info.viewportEndOffset - edge -> 12f
            top < info.viewportStartOffset + edge -> -12f
            else -> 0f
        }
        if (scroll != 0f) offset += list.dispatchRawDelta(scroll)
    }

    /** Ends the drag; returns the new order to save, or null if nothing moved. */
    fun finish(): List<Long>? {
        val started = draggingId ?: return null
        draggingId = null
        offset = 0f
        val ids = order
        return ids?.takeIf { started in it }
    }
}

/**
 * A plain habit has one squircle on the left. One with several checkpoints shows how many are
 * ticked on the left and a labelled squircle for each beneath its name. The rest of the row
 * opens the habit. Screen readers get Move up and Move down in place of dragging.
 */
@OptIn(ExperimentalLayoutApi::class) // FlowRow, stable from Compose 1.8
@Composable
private fun HabitRow(
    status: HabitStatus,
    dragging: Boolean,
    onTick: (checkpointId: Long, done: Boolean) -> Unit,
    onOpen: () -> Unit,
    onStart: (() -> Unit)?,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val single = status.checkpoints.singleOrNull()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .background(if (dragging) GruvBg1 else GruvBg0)
            .clickable(role = Role.Button, onClickLabel = "Open", onClick = onOpen)
            .semantics {
                customActions = listOfNotNull(
                    onMoveUp?.let { CustomAccessibilityAction("Move up") { it(); true } },
                    onMoveDown?.let { CustomAccessibilityAction("Move down") { it(); true } },
                )
            }
            .bottomRule(GruvBg2)
            .alpha(if (status.isDue) 1f else 0.55f)
            .padding(start = 12.dp, end = if (onStart != null) 12.dp else 24.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            if (single != null) {
                val done = single.id in status.tickedToday
                SquircleTick(
                    checked = done,
                    size = 24.dp,
                    modifier = Modifier
                        .size(48.dp)
                        .toggleable(value = done, role = Role.Checkbox, onValueChange = { onTick(single.id, it) })
                        .semantics {
                            contentDescription = "Done today"
                            stateDescription = if (done) "Ticked" else "Not ticked"
                        },
                )
            } else {
                val ticked = status.checkpoints.count { it.id in status.tickedToday }
                Text(
                    text = "$ticked/${status.checkpoints.size}",
                    style = dmMono(14, if (status.doneToday) GruvYellow else GruvFg3),
                    modifier = Modifier.semantics {
                        contentDescription = "$ticked of ${status.checkpoints.size} ticked today"
                    },
                )
            }
        }
        Column(Modifier.weight(1f).padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(status.habit.title, style = dmSans(16, FontWeight.Medium, lineHeight = 22))
            HabitSubtitle(status)
            if (single == null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (checkpoint in status.checkpoints) {
                        val done = checkpoint.id in status.tickedToday
                        CheckpointTick(
                            label = checkpoint.title ?: status.habit.title,
                            checked = done,
                            onToggle = { onTick(checkpoint.id, it) },
                        )
                    }
                }
            }
        }
        if (onStart != null) {
            PlainIconButton(AppIcons.Play, "Start pomodoro on ${status.habit.title}", onStart, iconSize = 18.dp)
        }
    }
}

/** The streak, then whatever else explains the habit today: its week so far, its minimum, or that it's not due. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HabitSubtitle(status: HabitStatus) {
    val schedule = status.schedule
    val streak = when {
        status.streak == 0 -> null
        schedule is Schedule.PerWeek -> "${status.streak}-week streak"
        else -> "${status.streak}-day streak"
    }
    val notes = listOfNotNull(
        when {
            status.skipped && schedule is Schedule.PerWeek -> "Skipped this week"
            status.skipped -> "Skipped today"
            schedule is Schedule.PerWeek && (status.doneThisWeek ?: 0) >= schedule.times -> "Done this week"
            schedule is Schedule.PerWeek && schedule.times > 1 -> "${status.doneThisWeek ?: 0} of ${schedule.times} this week"
            schedule is Schedule.PerWeek -> "Due this week"
            !status.isDue -> "Not due today"
            else -> null
        },
        if (status.checkpoints.size > 1 && status.minimum < status.checkpoints.size) {
            "Any ${status.minimum} of ${status.checkpoints.size}"
        } else {
            null
        },
    )
    if (streak == null && notes.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        streak?.let { Text(it, style = dmMono(13, GruvYellow)) }
        for (note in notes) Text(note, style = dmSans(13, color = GruvFg3))
    }
}

/** A small labelled squircle for one checkpoint, e.g. "Floss". */
@Composable
private fun CheckpointTick(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onToggle),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SquircleTick(checked = checked, size = 20.dp)
        Text(label, style = dmSans(14, FontWeight.Medium))
    }
}

/** The squircle itself: an outline, or filled cream with a tick. */
@Composable
internal fun SquircleTick(checked: Boolean, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(SquircleShape)
                .background(if (checked) GruvFg0 else Color.Transparent)
                .border(2.dp, GruvFg0, SquircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(AppIcons.Check, contentDescription = null, tint = GruvBg0, modifier = Modifier.size(size * 0.62f))
        }
    }
}

/**
 * Swipe left to skip today (or this week, for a weekly-style habit), or to unskip a habit already
 * skipped. Also offered to screen readers as an action, since they can't swipe.
 */
@Composable
private fun SwipeToSkip(
    skipped: Boolean,
    weekly: Boolean,
    onSkip: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val label = when {
        skipped -> "Unskip"
        weekly -> "Skip this week"
        else -> "Skip today"
    }
    val swipe = rememberSwipeToDismissBoxState(
        confirmValueChange = {
            if (it == SwipeToDismissBoxValue.EndToStart) onSkip(!skipped)
            false // Slides back; a skipped habit then leaves the list by itself.
        },
    )
    SwipeToDismissBox(
        state = swipe,
        enableDismissFromStartToEnd = false,
        modifier = modifier.semantics {
            customActions = listOf(CustomAccessibilityAction(label) { onSkip(!skipped); true })
        },
        backgroundContent = {
            if (swipe.dismissDirection != SwipeToDismissBoxValue.EndToStart) return@SwipeToDismissBox
            Row(
                modifier = Modifier.fillMaxSize().clearAndSetSemantics {}.background(GruvBg2).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            ) {
                Text(label, style = dmSans(16, FontWeight.Bold))
                Box(Modifier.size(20.dp).dashedBorder(GruvFg0, radius = 10.dp))
            }
        },
    ) {
        Box(Modifier.background(GruvBg0)) { content() }
    }
}
