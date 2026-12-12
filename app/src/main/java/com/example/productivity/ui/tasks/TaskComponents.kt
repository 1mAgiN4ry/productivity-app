package com.example.productivity.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.productivity.data.tasks.GroupSummary
import com.example.productivity.data.tasks.TaskState
import com.example.productivity.data.tasks.TaskStatus
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvBg2
import com.example.productivity.ui.theme.GruvBg3
import com.example.productivity.ui.theme.GruvFg0
import com.example.productivity.ui.theme.GruvFg3
import com.example.productivity.ui.theme.GruvFg4
import com.example.productivity.ui.theme.GruvYellow
import java.time.LocalDate
import com.example.productivity.ui.components.AppIcons
import com.example.productivity.ui.components.PlainIconButton
import com.example.productivity.ui.components.bottomRule
import com.example.productivity.ui.components.dmMono
import com.example.productivity.ui.components.dmSans

// Text styles from the mockup.

/**
 * [groupName] is shown in the flat lists, where tasks from different groups sit together.
 * [onStart] adds the ▶ button that starts a pomodoro on the task (open and waiting tasks only).
 */
@OptIn(ExperimentalLayoutApi::class) // FlowRow, stable from Compose 1.8
@Composable
internal fun TaskRow(
    status: TaskStatus,
    today: LocalDate,
    groupName: String? = null,
    onStart: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val task = status.task
    val finished = !task.state.isActive
    val showStart = onStart != null && !finished
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .bottomRule(GruvBg2)
            .padding(start = 24.dp, end = if (showStart) 10.dp else 24.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            when (task.state) {
                TaskState.Done -> Icon(AppIcons.Check, contentDescription = "Done", tint = GruvFg4, modifier = Modifier.size(18.dp))
                TaskState.Dropped -> Box(Modifier.size(8.dp).border(1.5.dp, GruvFg4, CircleShape))
                else -> Box(Modifier.size(8.dp).background(GruvFg0, CircleShape))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = task.title,
                style = if (finished) {
                    dmSans(16, FontWeight.Medium, GruvFg4, lineHeight = 22).copy(textDecoration = TextDecoration.LineThrough)
                } else {
                    dmSans(16, FontWeight.Medium, lineHeight = 22)
                },
            )
            val waiting = task.waitingNote?.takeIf { task.state == TaskState.Waiting }
            val checkBack = task.checkBackDate?.takeIf { task.state == TaskState.Waiting }
            if (task.dueDate != null || waiting != null || checkBack != null || groupName != null || task.state == TaskState.Dropped) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (task.state == TaskState.Dropped) Text("Dropped", style = dmSans(13, color = GruvFg4))
                    task.dueDate?.let {
                        Text(TaskFormat.date(it, today), style = dmMono(13, if (finished) GruvFg4 else GruvYellow))
                    }
                    groupName?.let {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f, fill = false),
                        ) {
                            Icon(AppIcons.Layers, contentDescription = "Group", tint = GruvFg3, modifier = Modifier.size(13.dp))
                            Text(it, style = dmSans(13, color = GruvFg3), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    waiting?.let {
                        Text(
                            text = "Waiting · $it",
                            style = dmSans(13, color = GruvFg3),
                            modifier = Modifier
                                .border(1.dp, GruvFg3, RoundedCornerShape(10.dp))
                                .padding(horizontal = 8.dp, vertical = 1.dp),
                        )
                    }
                    checkBack?.let {
                        // Highlighted once it's time to check back.
                        val due = !it.isAfter(today)
                        Text(
                            text = "Check back ${TaskFormat.date(it, today)}",
                            style = dmSans(13, if (due) FontWeight.Bold else FontWeight.Normal, if (due) GruvYellow else GruvFg3),
                        )
                    }
                }
            }
        }
        if (showStart) PlainIconButton(AppIcons.Play, "Start pomodoro on this task", onStart!!, iconSize = 18.dp)
    }
}

/**
 * Swipe right to mark a task done. [onDone] is also offered to screen readers as an action,
 * since they can't swipe. Without [onDone] the row doesn't swipe.
 */
@Composable
internal fun SwipeToDone(onDone: (() -> Unit)?, resetKey: Any?, content: @Composable () -> Unit) {
    if (onDone == null) {
        content()
        return
    }
    val swipe = rememberSwipeToDismissBoxState(
        confirmValueChange = {
            if (it == SwipeToDismissBoxValue.StartToEnd) onDone()
            it != SwipeToDismissBoxValue.EndToStart
        },
    )
    // If the row stays (e.g. the filter shows done tasks), slide it back once its state changes.
    LaunchedEffect(resetKey) {
        if (swipe.currentValue != SwipeToDismissBoxValue.Settled) swipe.snapTo(SwipeToDismissBoxValue.Settled)
    }
    SwipeToDismissBox(
        state = swipe,
        enableDismissFromEndToStart = false,
        modifier = Modifier.semantics {
            customActions = listOf(CustomAccessibilityAction("Mark done") { onDone(); true })
        },
        backgroundContent = {
            // Only while swiping, and silent: the row's "Mark done" action already says this.
            if (swipe.dismissDirection != SwipeToDismissBoxValue.StartToEnd) return@SwipeToDismissBox
            Row(
                modifier = Modifier.fillMaxSize().clearAndSetSemantics {}.background(GruvFg0).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(AppIcons.Check, contentDescription = null, tint = GruvBg0, modifier = Modifier.size(22.dp))
                Text("Done", style = dmSans(16, FontWeight.Bold, GruvBg0))
            }
        },
    ) {
        Box(Modifier.background(GruvBg0)) { content() }
    }
}

/** A blocked or upcoming task, shown muted with a dashed divider when hidden tasks are on. */
@Composable
internal fun HiddenTaskRow(
    status: TaskStatus,
    today: LocalDate,
    onClick: () -> Unit,
    onBlockerClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .bottomRule(GruvBg3, dashed = true)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            imageVector = if (status.isBlocked) AppIcons.Lock else AppIcons.Calendar,
            contentDescription = if (status.isBlocked) "Blocked" else "Upcoming",
            tint = GruvFg4,
            modifier = Modifier.size(22.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(status.task.title, style = dmSans(16, color = GruvFg4, lineHeight = 22))
            if (status.isBlocked) {
                Text(
                    text = TaskFormat.blockedBy(status.blockers),
                    style = dmSans(13, color = GruvFg3).copy(textDecoration = TextDecoration.Underline),
                    modifier = Modifier
                        .clickable(role = Role.Button, onClick = onBlockerClick)
                        .padding(vertical = 2.dp),
                )
            } else {
                status.task.startDate?.let {
                    Text("Starts ${TaskFormat.date(it, today)}", style = dmMono(13, GruvFg4))
                }
            }
        }
    }
}

@Composable
internal fun GroupRow(summary: GroupSummary, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .bottomRule(GruvBg2)
            .padding(start = 24.dp, end = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(AppIcons.Layers, contentDescription = null, modifier = Modifier.size(22.dp))
        Text(
            text = summary.group.title,
            style = dmSans(16, FontWeight.Bold),
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(20.dp))
    }
}

// Buttons

/** The muted link under the list ("1 blocked · 1 upcoming" / "Hide blocked & upcoming"). */
@Composable
internal fun HiddenTasksLink(showHidden: Boolean, blocked: Int, upcoming: Int, onClick: () -> Unit) {
    val text = if (showHidden) "Hide blocked & upcoming" else TaskFormat.hiddenSummary(blocked, upcoming) ?: return
    if (showHidden && blocked + upcoming == 0) return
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
        Text(text, style = dmSans(14, FontWeight.Medium, GruvFg3))
    }
}
