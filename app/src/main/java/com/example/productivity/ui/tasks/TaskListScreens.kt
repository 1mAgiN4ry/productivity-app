package com.example.productivity.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.productivity.data.tasks.Blocker
import com.example.productivity.data.tasks.TaskState
import com.example.productivity.data.tasks.TaskStatus
import java.time.LocalDate
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvFg3
import com.example.productivity.ui.components.AppIcons
import com.example.productivity.ui.components.AppMenu
import com.example.productivity.ui.components.AppSnackbar
import com.example.productivity.ui.components.EmptyMessage
import com.example.productivity.ui.components.InfoNote
import com.example.productivity.ui.components.PillButton
import com.example.productivity.ui.components.PlainIconButton
import com.example.productivity.ui.components.PrimaryButton
import com.example.productivity.ui.components.RoundIconToggle
import com.example.productivity.ui.components.dmMono
import com.example.productivity.ui.components.dmSans
import com.example.productivity.ui.components.TextInputDialog

/** Opens whatever is blocking a task: the first blocker, task or group. */
private fun openBlocker(status: TaskStatus, onOpenTask: (Long) -> Unit, onOpenGroup: (Long) -> Unit) {
    when (val blocker = status.blockers.firstOrNull()) {
        is Blocker.Task -> onOpenTask(blocker.task.id)
        is Blocker.Group -> onOpenGroup(blocker.group.id)
        null -> onOpenTask(status.task.id)
    }
}

/** Shows "Deleted “…” · Undo" (or "Dismantled “…”") when coming back from making that change. */
@Composable
private fun UndoChangeEffect(vm: TaskListViewModel, host: SnackbarHostState) {
    val pending by vm.pendingUndo.collectAsStateWithLifecycle()
    LaunchedEffect(pending) {
        val change = pending ?: return@LaunchedEffect
        val message = when (change) {
            is UndoableChange.TaskDeleted -> "Deleted “${change.deleted.task.title}”"
            is UndoableChange.GroupDismantled -> "Dismantled “${change.dismantled.group.title}”"
        }
        val result = host.showSnackbar(message = message, actionLabel = "Undo", duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) vm.undo(change) else vm.dismissUndo(change)
    }
}

/** "Marked … done" with Undo, after a swipe. */
@Composable
private fun UndoDoneEffect(vm: TaskListViewModel, host: SnackbarHostState) {
    LaunchedEffect(vm) {
        vm.completed.collect { before ->
            val result = host.showSnackbar(
                message = "Marked “${before.title}” done",
                actionLabel = "Undo",
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) vm.undoDone(before)
        }
    }
}

/** A list row: muted for blocked/upcoming tasks, otherwise swipeable with a ▶ button. */
@Composable
private fun ListTaskRow(
    status: TaskStatus,
    today: LocalDate,
    groupName: String?,
    vm: TaskListViewModel,
    onOpenTask: (Long) -> Unit,
    onOpenGroup: (Long) -> Unit,
    onStartPomodoro: (Long) -> Unit,
) {
    val id = status.task.id
    if (status.isHidden) {
        HiddenTaskRow(
            status, today,
            onClick = { onOpenTask(id) },
            onBlockerClick = { openBlocker(status, onOpenTask, onOpenGroup) },
        )
    } else {
        val active = status.task.state.isActive
        SwipeToDone(onDone = if (active) ({ vm.markDone(id) }) else null, resetKey = status.task.state) {
            TaskRow(status, today, groupName, onStart = { onStartPomodoro(id) }) { onOpenTask(id) }
        }
    }
}

@Composable
fun AllTasksScreen(
    vm: TaskListViewModel,
    onOpenTask: (Long) -> Unit,
    onOpenGroup: (Long) -> Unit,
    onStartPomodoro: (Long) -> Unit = {},
    /** The widget's + asked for the New sheet; [onNewTaskShown] once it's open. */
    newTaskRequested: Boolean = false,
    onNewTaskShown: () -> Unit = {},
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var creating by rememberSaveable { mutableStateOf(false) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(newTaskRequested) {
        if (newTaskRequested) {
            creating = true
            onNewTaskShown()
        }
    }
    UndoChangeEffect(vm, snackbar)
    UndoDoneEffect(vm, snackbar)
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Box(Modifier.fillMaxSize().background(GruvBg0)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Tasks", style = dmSans(28, FontWeight.Bold), modifier = Modifier.weight(1f))
                PillButton(
                    text = "Filter",
                    icon = AppIcons.Filter,
                    active = state.filter.isCustomised,
                    activeDescription = "Filter on",
                    onClick = { filtering = true },
                )
                RoundIconToggle(
                    icon = AppIcons.Eye,
                    description = "Show blocked and upcoming tasks",
                    pressed = state.showHidden,
                    onClick = vm::toggleHidden,
                )
            }

            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                val listEmpty = state.tasks.isEmpty() && state.groups.isEmpty()
                if (!state.loading && listEmpty && state.filter.isCustomised) {
                    item { NoMatchMessage(onClear = vm::clearFilter) }
                } else if (!state.loading && listEmpty && state.hiddenBlocked + state.hiddenUpcoming == 0) {
                    item { EmptyMessage("Nothing here yet. Tap New to add a task or a group.") }
                }
                items(state.tasks, key = { "task-${it.task.id}" }) { status ->
                    val groupName = status.task.groupId?.let(state.groupLabels::get)
                    ListTaskRow(status, state.today, groupName, vm, onOpenTask, onOpenGroup, onStartPomodoro)
                }
                items(state.groups, key = { "group-${it.group.id}" }) { summary ->
                    GroupRow(summary) { onOpenGroup(summary.group.id) }
                }
                item {
                    HiddenTasksLink(state.showHidden, state.hiddenBlocked, state.hiddenUpcoming, vm::toggleHidden)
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

    if (filtering) {
        FilterSheet(
            current = state.filter,
            preview = vm::previewFor,
            onApply = vm::applyFilter,
            onDismiss = { filtering = false },
        )
    }
    if (creating) {
        NewSheet(
            groups = state.allGroups,
            today = state.today,
            onCreateTask = vm::createTask,
            onCreateGroup = vm::createGroup,
            onDismiss = { creating = false },
        )
    }
}

@Composable
fun GroupScreen(
    vm: TaskListViewModel,
    onBack: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onOpenGroup: (Long) -> Unit,
    onStartPomodoro: (Long) -> Unit = {},
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var showFinished by rememberSaveable { mutableStateOf(false) }
    UndoChangeEffect(vm, snackbar)
    UndoDoneEffect(vm, snackbar)
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val group = state.group
    if (!state.loading && group == null) {
        // Dismantled (here or elsewhere): nothing left to show.
        LaunchedEffect(Unit) { onBack() }
    }

    Box(Modifier.fillMaxSize().background(GruvBg0)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 20.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlainIconButton(AppIcons.ChevronLeft, "Back to all tasks", onBack)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = group?.group?.title.orEmpty(),
                        style = dmSans(26, FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (group != null) {
                        Text(TaskFormat.groupSummary(group.activeCount, group.doneCount), style = dmMono(13, GruvFg3))
                    }
                }
                RoundIconToggle(
                    icon = AppIcons.Eye,
                    description = "Show blocked and upcoming tasks",
                    pressed = state.showHidden,
                    onClick = vm::toggleHidden,
                )
                Box {
                    PlainIconButton(AppIcons.More, "Group options", { menuOpen = true })
                    AppMenu(
                        expanded = menuOpen,
                        onDismiss = { menuOpen = false },
                        items = listOf(
                            "Rename" to { renaming = true },
                            // No confirmation: the list underneath offers Undo, as for a deleted task.
                            "Dismantle" to vm::dismantleGroup,
                        ),
                    )
                }
            }

            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                if (!state.loading && state.tasks.isEmpty() && state.hiddenBlocked + state.hiddenUpcoming == 0) {
                    item { EmptyMessage("No open tasks in this group.") }
                }
                items(state.tasks, key = { it.task.id }) { status ->
                    ListTaskRow(status, state.today, null, vm, onOpenTask, onOpenGroup, onStartPomodoro)
                }
                item {
                    HiddenTasksLink(state.showHidden, state.hiddenBlocked, state.hiddenUpcoming, vm::toggleHidden)
                }
                if (state.finished.isNotEmpty()) {
                    item(key = "finished-header") {
                        FinishedHeader(state.finished, expanded = showFinished) { showFinished = !showFinished }
                    }
                    if (showFinished) {
                        items(state.finished, key = { it.task.id }) { status ->
                            ListTaskRow(status, state.today, null, vm, onOpenTask, onOpenGroup, onStartPomodoro)
                        }
                    }
                }
                item {
                    InfoNote(
                        text = "This group completes on its own once none of its tasks are open.",
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
                    )
                }
            }

            PrimaryButton(
                text = "Add task",
                icon = AppIcons.Plus,
                onClick = { creating = true },
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 16.dp),
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp)) { AppSnackbar(it) }
    }

    if (creating && group != null) {
        AddToGroupSheet(
            groupTitle = group.group.title,
            candidates = state.candidates,
            today = state.today,
            onCreateTask = { title, start, due -> vm.createTask(title, group.group.id, start, due) },
            onAddExisting = vm::addExisting,
            onDismiss = { creating = false },
        )
    }
    if (renaming && group != null) {
        TextInputDialog("Rename group", group.group.title, "Rename", vm::renameGroup) { renaming = false }
    }
}

/** "Done · 3" (or "Done & dropped · 3"), tapping shows or hides the group's finished tasks. */
@Composable
private fun FinishedHeader(finished: List<TaskStatus>, expanded: Boolean, onToggle: () -> Unit) {
    val label = if (finished.any { it.task.state == TaskState.Dropped }) "Done & dropped" else "Done"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = if (expanded) "Hide" else "Show", onClick = onToggle)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("$label · ${finished.size}", style = dmSans(14, FontWeight.Bold, GruvFg3), modifier = Modifier.weight(1f))
        Icon(
            imageVector = if (expanded) AppIcons.ChevronDown else AppIcons.ChevronRight,
            contentDescription = null,
            tint = GruvFg3,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** Shown when the filter leaves nothing to list. */
@Composable
private fun NoMatchMessage(onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp)) {
        Text("No tasks match this filter.", style = dmSans(15, color = GruvFg3, lineHeight = 22))
        Text(
            text = "Clear filter",
            style = dmSans(15, FontWeight.Medium).copy(textDecoration = TextDecoration.Underline),
            modifier = Modifier
                .clickable(role = Role.Button, onClick = onClear)
                .padding(vertical = 12.dp),
        )
    }
}
