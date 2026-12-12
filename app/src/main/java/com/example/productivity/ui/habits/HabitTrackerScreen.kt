package com.example.productivity.ui.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.productivity.data.habits.HabitStatus
import com.example.productivity.ui.components.AppIcons
import com.example.productivity.ui.components.AppSheet
import com.example.productivity.ui.components.AppSnackbar
import com.example.productivity.ui.components.EmptyMessage
import com.example.productivity.ui.components.PrimaryButton
import com.example.productivity.ui.components.SheetBody
import com.example.productivity.ui.components.SquircleShape
import com.example.productivity.ui.components.TitleForm
import com.example.productivity.ui.components.bottomRule
import com.example.productivity.ui.components.dmMono
import com.example.productivity.ui.components.dmSans
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvBg1
import com.example.productivity.ui.theme.GruvBg2
import com.example.productivity.ui.theme.GruvFg0
import com.example.productivity.ui.theme.GruvYellow

/** Daily habits: tick today with the squircle, tap a habit to open it, long-press and drag to reorder. */
@Composable
fun HabitTrackerScreen(vm: HabitViewModel, onOpenHabit: (Long) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var creating by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val reorder = remember(listState) { Reorder(listState) }

    UndoDeleteEffect(vm, snackbar)
    // A fresh order from the database replaces the one shown since the drop.
    LaunchedEffect(state.habits) { if (reorder.draggingId == null) reorder.order = null }

    val habits = reorder.arrange(state.habits)
    // Read by drag gestures, which outlive a single composition.
    val currentIds by rememberUpdatedState(habits.ids())

    Box(Modifier.fillMaxSize().background(GruvBg0)) {
        Column(Modifier.fillMaxSize()) {
            Text(
                "Habits",
                style = dmSans(28, FontWeight.Bold),
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 16.dp),
            )
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
                if (!state.loading && habits.isEmpty()) {
                    item(key = "empty") { EmptyMessage("No habits yet. Tap New to add one, then tick it off each day.") }
                }
                items(habits, key = { it.habit.id }) { status ->
                    val id = status.habit.id
                    val dragging = reorder.draggingId == id
                    val index = habits.indexOf(status)
                    HabitRow(
                        status = status,
                        dragging = dragging,
                        onToggle = { vm.setTick(status.checkpoints.first().id, state.today, it) },
                        onOpen = { onOpenHabit(id) },
                        onMoveUp = if (index > 0) ({ vm.reorder(habits.ids().moved(index, index - 1)) }) else null,
                        onMoveDown = if (index < habits.lastIndex) ({ vm.reorder(habits.ids().moved(index, index + 1)) }) else null,
                        modifier = Modifier
                            .then(
                                if (dragging) {
                                    Modifier.zIndex(1f).graphicsLayer { translationY = reorder.offset }
                                } else {
                                    Modifier.animateItem()
                                }
                            )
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
            PrimaryButton(
                text = "New",
                icon = AppIcons.Plus,
                onClick = { creating = true },
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 16.dp),
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp)) { AppSnackbar(it) }
    }

    if (creating) {
        AppSheet(onDismiss = { creating = false }) {
            SheetBody {
                Text("New habit", style = dmSans(22, FontWeight.Bold))
                TitleForm("e.g. Stretch for 10 minutes", "Create habit") {
                    vm.createHabit(it)
                    creating = false
                }
            }
        }
    }
}

/** "Deleted …" with Undo, when coming back from deleting a habit on its page. */
@Composable
private fun UndoDeleteEffect(vm: HabitViewModel, host: SnackbarHostState) {
    val pending by vm.pendingUndo.collectAsStateWithLifecycle()
    LaunchedEffect(pending) {
        val deleted = pending ?: return@LaunchedEffect
        val result = host.showSnackbar(
            message = "Deleted “${deleted.habit.title}”",
            actionLabel = "Undo",
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) vm.undoDelete(deleted) else vm.dismissUndo(deleted)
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
 * The squircle ticks today; the rest of the row opens the habit. Screen readers get Move up and
 * Move down in place of dragging.
 */
@Composable
private fun HabitRow(
    status: HabitStatus,
    dragging: Boolean,
    onToggle: (Boolean) -> Unit,
    onOpen: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val done = status.doneToday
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
            .padding(start = 12.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // A 48dp touch target around the 24dp squircle.
        Box(
            modifier = Modifier
                .size(48.dp)
                .toggleable(value = done, role = Role.Checkbox, onValueChange = onToggle)
                .semantics {
                    contentDescription = "Done today"
                    stateDescription = if (done) "Ticked" else "Not ticked"
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(SquircleShape)
                    .background(if (done) GruvFg0 else Color.Transparent)
                    .border(2.dp, GruvFg0, SquircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (done) Icon(AppIcons.Check, contentDescription = null, tint = GruvBg0, modifier = Modifier.size(15.dp))
            }
        }
        Column(Modifier.weight(1f).padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(status.habit.title, style = dmSans(16, FontWeight.Medium, lineHeight = 22))
            if (status.streak > 0) {
                Text("${status.streak}-day streak", style = dmMono(13, GruvYellow))
            }
        }
    }
}
