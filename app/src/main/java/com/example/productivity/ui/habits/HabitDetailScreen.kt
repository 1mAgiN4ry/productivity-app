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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.productivity.ui.components.AppIcons
import com.example.productivity.ui.components.EditableTitle
import com.example.productivity.ui.components.PlainIconButton
import com.example.productivity.ui.components.SectionLabel
import com.example.productivity.ui.components.dmSans
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvRed
import kotlinx.coroutines.launch

/** One habit: rename it, tick or untick any past day, see its stats, or delete it. */
@Composable
fun HabitDetailScreen(vm: HabitDetailViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val detail = state.detail
    if (detail == null) {
        Box(Modifier.fillMaxSize().background(GruvBg0))
        // Deleted (here or elsewhere): leave.
        if (!state.loading) LaunchedEffect(Unit) { onBack() }
        return
    }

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

            HabitCalendar(
                today = detail.today,
                stateOf = detail.history::dayState,
                onDayClick = { date ->
                    val checkpoint = detail.history.checkpointsOn(date).first()
                    vm.setTick(checkpoint.id, date, checkpoint.id !in detail.history.ticksOn(date))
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
}
