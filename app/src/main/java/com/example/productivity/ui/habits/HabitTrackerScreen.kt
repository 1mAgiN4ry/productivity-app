package com.example.productivity.ui.habits

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.productivity.data.habits.HabitStatus
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvBg2
import com.example.productivity.ui.theme.GruvFg0
import com.example.productivity.ui.theme.GruvYellow
import com.example.productivity.ui.components.AppIcons
import com.example.productivity.ui.components.AppMenu
import com.example.productivity.ui.components.AppSheet
import com.example.productivity.ui.components.AppSnackbar
import com.example.productivity.ui.components.EmptyMessage
import com.example.productivity.ui.components.PrimaryButton
import com.example.productivity.ui.components.SheetBody
import com.example.productivity.ui.components.TitleForm
import com.example.productivity.ui.components.bottomRule
import com.example.productivity.ui.components.dmMono
import com.example.productivity.ui.components.dmSans

/** Daily habits: tap to tick today, long-press to delete. Styled like the task list. */
@Composable
fun HabitTrackerScreen(vm: HabitViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var creating by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(vm) {
        vm.deleted.collect { deleted ->
            val result = snackbar.showSnackbar(
                message = "Deleted “${deleted.habit.title}”",
                actionLabel = "Undo",
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) vm.undoDelete(deleted)
        }
    }

    Box(Modifier.fillMaxSize().background(GruvBg0)) {
        Column(Modifier.fillMaxSize()) {
            Text(
                "Habits",
                style = dmSans(28, FontWeight.Bold),
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 16.dp),
            )
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                if (!state.loading && state.habits.isEmpty()) {
                    item { EmptyMessage("No habits yet. Tap New to add one, then tick it off each day.") }
                }
                items(state.habits, key = { it.habit.id }) { status ->
                    HabitRow(
                        status,
                        onToggle = { vm.setDone(status.habit.id, state.today, !status.doneToday) },
                        onDelete = { vm.delete(status.habit.id) },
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

/** A round tick for today, the name, and the streak. Long-press for a menu with Delete. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HabitRow(status: HabitStatus, onToggle: () -> Unit, onDelete: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val done = status.doneToday
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .combinedClickable(
                    role = Role.Checkbox,
                    onClickLabel = if (done) "Untick today" else "Tick today",
                    onLongClickLabel = "Show options",
                    onLongClick = { menuOpen = true },
                    onClick = onToggle,
                )
                .semantics {
                    stateDescription = if (done) "Done today" else "Not done today"
                    customActions = listOf(CustomAccessibilityAction("Delete") { onDelete(); true })
                }
                .bottomRule(GruvBg2)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (done) GruvFg0 else Color.Transparent)
                    .border(2.dp, GruvFg0, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (done) Icon(AppIcons.Check, contentDescription = null, tint = GruvBg0, modifier = Modifier.size(15.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(status.habit.title, style = dmSans(16, FontWeight.Medium, lineHeight = 22))
                if (status.streak > 0) {
                    Text("${status.streak}-day streak", style = dmMono(13, GruvYellow))
                }
            }
        }
        AppMenu(menuOpen, onDismiss = { menuOpen = false }, items = listOf("Delete" to onDelete))
    }
}
