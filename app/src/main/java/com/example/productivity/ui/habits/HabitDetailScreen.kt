package com.example.productivity.ui.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.productivity.data.habits.HabitCheckpoint
import com.example.productivity.data.habits.HabitDetail
import com.example.productivity.ui.components.AppIcons
import com.example.productivity.ui.components.AppSheet
import com.example.productivity.ui.components.DropdownField
import com.example.productivity.ui.components.EditableTitle
import com.example.productivity.ui.components.InfoNote
import com.example.productivity.ui.components.PlainIconButton
import com.example.productivity.ui.components.PropertyRow
import com.example.productivity.ui.components.SectionLabel
import com.example.productivity.ui.components.SheetBody
import com.example.productivity.ui.components.TextInputDialog
import com.example.productivity.ui.components.bottomRule
import com.example.productivity.ui.components.dmSans
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvBg2
import com.example.productivity.ui.theme.GruvFg0
import com.example.productivity.ui.theme.GruvFg3
import com.example.productivity.ui.theme.GruvRed
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/** Which pop-up is open on the page. */
private sealed interface PageDialog {
    data object Schedule : PageDialog
    data object AddCheckpoint : PageDialog
    data class RenameCheckpoint(val id: Long) : PageDialog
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

    Column(Modifier.fillMaxSize().background(GruvBg0)) {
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
            EditableTitle(
                initial = detail.habit.title,
                key = detail.habit.id,
                description = "Habit name",
                onChange = vm::rename,
            )

            Column {
                PropertyRow("Schedule", onClick = { dialog = PageDialog.Schedule }) {
                    Text(describe(detail.setup.schedule, locale), style = dmSans(16, FontWeight.Medium))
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
                onRemove = vm::removeCheckpoint,
                onAdd = { dialog = PageDialog.AddCheckpoint },
            )

            HabitCalendar(
                today = detail.today,
                stateOf = history::dayState,
                isScheduled = history::isScheduled,
                onDayClick = { date ->
                    val onDay = history.checkpointsOn(date)
                    val single = onDay.singleOrNull()
                    if (single != null) {
                        vm.setTick(single.id, date, single.id !in history.ticksOn(date))
                    } else if (onDay.isNotEmpty()) {
                        dialog = PageDialog.Day(date.toEpochDay())
                    }
                },
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Stats")
                HabitStatsGrid(detail.stats)
            }

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Delete habit",
                    style = dmSans(14, FontWeight.Bold, GruvRed),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clickable(role = Role.Button) {
                            scope.launch {
                                vm.delete()
                                onBack()
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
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
        is PageDialog.Day -> DaySheet(
            detail = detail,
            date = LocalDate.ofEpochDay(open.epochDay),
            onTick = { id, done -> vm.setTick(id, LocalDate.ofEpochDay(open.epochDay), done) },
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
}

/**
 * The habit's checkpoints today: tap one to rename it, × to remove it (when there's more than
 * one). A plain habit's single checkpoint shows the habit's own name until it's given one.
 */
@Composable
private fun CheckpointsSection(
    detail: HabitDetail,
    onRename: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    val checkpoints = detail.checkpoints
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel("Checkpoints")
        Column {
            for (checkpoint in checkpoints) {
                CheckpointRow(
                    label = checkpoint.label(detail),
                    onClick = { onRename(checkpoint.id) },
                    onRemove = if (checkpoints.size > 1) ({ onRemove(checkpoint.id) }) else null,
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

private fun HabitCheckpoint.label(detail: HabitDetail) = title ?: detail.habit.title

@Composable
private fun CheckpointRow(label: String, onClick: () -> Unit, onRemove: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClickLabel = "Rename", onClick = onClick)
            .bottomRule(GruvBg2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = dmSans(16, FontWeight.Medium), modifier = Modifier.weight(1f))
        if (onRemove != null) PlainIconButton(AppIcons.Close, "Remove $label", onRemove, iconSize = 18.dp)
    }
}

/** One past day of a habit with several checkpoints: tick each as it was. */
@Composable
private fun DaySheet(detail: HabitDetail, date: LocalDate, onTick: (Long, Boolean) -> Unit, onDismiss: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val history = detail.history
    val ticked = history.ticksOn(date)
    val onDay = history.checkpointsOn(date)
    AppSheet(onDismiss) {
        SheetBody {
            Text(
                if (date == detail.today) "Today" else date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale)),
                style = dmSans(22, FontWeight.Bold),
            )
            Column {
                for (checkpoint in onDay) {
                    val done = checkpoint.id in ticked
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .toggleable(value = done, role = Role.Checkbox, onValueChange = { onTick(checkpoint.id, it) })
                            .bottomRule(GruvBg2),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        SquircleTick(checked = done, size = 22.dp)
                        Text(checkpoint.label(detail), style = dmSans(16, FontWeight.Medium, GruvFg0))
                    }
                }
            }
            val minimum = history.minimumOn(date)
            Text(
                if (minimum == onDay.size) "All ${onDay.size} make the day count." else "Any $minimum of ${onDay.size} make the day count.",
                style = dmSans(13, color = GruvFg3),
            )
        }
    }
}

/** Keeps the open pop-up across rotation. */
private val PageDialogSaver = androidx.compose.runtime.saveable.Saver<PageDialog?, String>(
    save = {
        when (it) {
            PageDialog.Schedule -> "schedule"
            PageDialog.AddCheckpoint -> "add"
            is PageDialog.RenameCheckpoint -> "rename:${it.id}"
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
            "day" -> PageDialog.Day(value.toLong())
            else -> null
        }
    },
)
