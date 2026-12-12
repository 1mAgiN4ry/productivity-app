package com.example.productivity.ui.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.productivity.data.habits.HabitEntity
import com.example.productivity.data.habits.HabitRepository
import com.example.productivity.ui.components.AppIcons
import com.example.productivity.ui.components.EmptyMessage
import com.example.productivity.ui.components.PlainIconButton
import com.example.productivity.ui.components.bottomRule
import com.example.productivity.ui.components.dmSans
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvBg2
import com.example.productivity.ui.theme.GruvFg3
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class ArchivedHabitsViewModel(repo: HabitRepository) : ViewModel() {
    /** Null until loaded. */
    val habits: StateFlow<List<HabitEntity>?> =
        repo.archived.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Habits taken off the list. Each opens its page, where it can be unarchived. */
@Composable
fun ArchivedHabitsScreen(vm: ArchivedHabitsViewModel, onBack: () -> Unit, onOpenHabit: (Long) -> Unit) {
    val habits by vm.habits.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val date = DateTimeFormatter.ofPattern("d MMMM", locale)
    Column(Modifier.fillMaxSize().background(GruvBg0)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(64.dp).padding(start = 14.dp, end = 14.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlainIconButton(AppIcons.ChevronLeft, "Back to habits", onBack)
        }
        Text(
            "Archived",
            style = dmSans(28, FontWeight.Bold),
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
        )
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            val list = habits ?: return@LazyColumn
            if (list.isEmpty()) item { EmptyMessage("Nothing archived.") }
            items(list, key = { it.id }) { habit ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClickLabel = "Open") { onOpenHabit(habit.id) }
                        .bottomRule(GruvBg2)
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(habit.title, style = dmSans(16, FontWeight.Medium, lineHeight = 22))
                    habit.archivedOn?.let { Text("Archived ${it.format(date)}", style = dmSans(13, color = GruvFg3)) }
                }
            }
        }
    }
}
