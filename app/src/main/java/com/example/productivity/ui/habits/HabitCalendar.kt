package com.example.productivity.ui.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.productivity.data.habits.HabitStats
import com.example.productivity.ui.components.AppIcons
import com.example.productivity.ui.components.PlainIconButton
import com.example.productivity.ui.components.dmMono
import com.example.productivity.ui.components.dmSans
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvBg2
import com.example.productivity.ui.theme.GruvFg0
import com.example.productivity.ui.theme.GruvFg3
import com.example.productivity.ui.theme.GruvFg4
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields

/**
 * A month of days to tick or untick, starting on this month. Earlier months are open for
 * backfilling; days after [today] can't be ticked. Weeks start on the locale's first day.
 */
@Composable
internal fun HabitCalendar(today: LocalDate, done: Set<LocalDate>, onToggle: (LocalDate, Boolean) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val firstDay = WeekFields.of(locale).firstDayOfWeek
    val thisMonth = YearMonth.from(today)
    // Months since year 0, so it survives rotation as a plain Int.
    var monthIndex by rememberSaveable { mutableIntStateOf(thisMonth.year * 12 + thisMonth.monthValue - 1) }
    val month = YearMonth.of(monthIndex / 12, monthIndex % 12 + 1)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlainIconButton(AppIcons.ChevronLeft, "Previous month", { monthIndex-- })
            Text(
                text = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)),
                style = dmSans(16, FontWeight.Bold),
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            if (month < thisMonth) {
                PlainIconButton(AppIcons.ChevronRight, "Next month", { monthIndex++ })
            } else {
                Box(Modifier.size(48.dp)) // Keeps the title centred; nothing ahead to tick.
            }
        }

        Row {
            for (i in 0L until 7L) {
                Text(
                    text = firstDay.plus(i).getDisplayName(TextStyle.NARROW, locale),
                    style = dmSans(12, FontWeight.Bold, GruvFg3),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        val leading = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
        val weeks = (leading + month.lengthOfMonth() + 6) / 7
        val describe = DateTimeFormatter.ofPattern("EEEE d MMMM", locale)
        for (week in 0 until weeks) {
            Row {
                for (col in 0 until 7) {
                    val dayOfMonth = week * 7 + col - leading + 1
                    Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                        if (dayOfMonth in 1..month.lengthOfMonth()) {
                            val date = month.atDay(dayOfMonth)
                            DayCell(
                                day = dayOfMonth,
                                description = date.format(describe),
                                isDone = date in done,
                                isToday = date == today,
                                isFuture = date.isAfter(today),
                                onToggle = { onToggle(date, it) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: Int,
    description: String,
    isDone: Boolean,
    isToday: Boolean,
    isFuture: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (isDone) GruvFg0 else Color.Transparent)
            .then(if (isToday && !isDone) Modifier.border(2.dp, GruvFg0, CircleShape) else Modifier)
            .toggleable(value = isDone, enabled = !isFuture, role = Role.Checkbox, onValueChange = onToggle)
            .semantics { contentDescription = if (isToday) "Today, $description" else description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = day.toString(),
            style = dmMono(
                14,
                when {
                    isDone -> GruvBg0
                    isFuture -> GruvFg4
                    else -> GruvFg0
                },
            ),
        )
    }
}

/** Current and best streak, then the last 30 days and all-time total, as a 2×2 grid. */
@Composable
internal fun HabitStatsGrid(stats: HabitStats) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(days(stats.currentStreak), "Current streak", Modifier.weight(1f))
            StatTile(days(stats.bestStreak), "Best streak", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("${stats.last30Days} / 30", "Last 30 days", Modifier.weight(1f))
            StatTile(days(stats.totalDays), "Total done", Modifier.weight(1f))
        }
    }
}

private fun days(n: Int) = if (n == 1) "1 day" else "$n days"

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier) {
    Column(
        modifier = modifier
            .border(2.dp, GruvBg2, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(value, style = dmMono(20, GruvFg0))
        Text(label, style = dmSans(13, color = GruvFg3))
    }
}
