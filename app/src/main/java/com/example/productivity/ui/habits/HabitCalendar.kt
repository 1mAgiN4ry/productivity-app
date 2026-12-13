package com.example.productivity.ui.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.productivity.data.habits.DayState
import com.example.productivity.data.habits.HabitStats
import com.example.productivity.data.habits.StreakUnit
import com.example.productivity.ui.components.AppIcons
import com.example.productivity.ui.components.PlainIconButton
import com.example.productivity.ui.components.dashedBorder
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
import com.example.productivity.ui.firstDayOfWeek

/**
 * A month of days, starting on this month: done days filled, part-done days shaded, days off
 * the schedule dimmed. Earlier months are open for backfilling; days after [today] can't be
 * tapped. Weeks start on the day chosen in Settings, or else the locale's first day.
 */
@Composable
internal fun HabitCalendar(
    today: LocalDate,
    stateOf: (LocalDate) -> DayState,
    onDayClick: (LocalDate) -> Unit,
    isScheduled: (LocalDate) -> Boolean = { true },
    isSkipped: (LocalDate) -> Boolean = { false },
) {
    val locale = LocalConfiguration.current.locales[0]
    val firstDay = firstDayOfWeek()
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
                                state = stateOf(date),
                                isToday = date == today,
                                isFuture = date.isAfter(today),
                                isScheduled = isScheduled(date),
                                isSkipped = !date.isAfter(today) && isSkipped(date),
                                onClick = { onDayClick(date) },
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
    state: DayState,
    isToday: Boolean,
    isFuture: Boolean,
    isScheduled: Boolean,
    /** Set aside: a dashed ring, unless it was done anyway. */
    isSkipped: Boolean,
    onClick: () -> Unit,
) {
    val isDone = state == DayState.Done
    val showSkipped = isSkipped && !isDone
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(
                when (state) {
                    DayState.Done -> GruvFg0
                    DayState.Partial -> GruvBg2
                    DayState.None -> Color.Transparent
                }
            )
            .then(
                when {
                    showSkipped -> Modifier.dashedBorder(if (isToday) GruvFg0 else GruvFg3, radius = 20.dp)
                    isToday && !isDone -> Modifier.border(2.dp, GruvFg0, CircleShape)
                    else -> Modifier
                }
            )
            .clickable(enabled = !isFuture, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = if (isToday) "Today, $description" else description
                stateDescription = if (showSkipped) "Skipped" else when (state) {
                    DayState.Done -> "Done"
                    DayState.Partial -> "Partly done"
                    DayState.None -> if (isScheduled) "Not done" else "Not scheduled"
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = day.toString(),
            style = dmMono(
                14,
                when {
                    isDone -> GruvBg0
                    isFuture -> GruvFg4
                    !isScheduled && state == DayState.None -> GruvFg4
                    else -> GruvFg0
                },
            ),
        )
    }
}

/**
 * Current and best streak (in days or weeks, as the schedule counts), how the recent stretch
 * went, and how many days were ever done, as a 2×2 grid.
 */
@Composable
internal fun HabitStatsGrid(stats: HabitStats) {
    val streak = { n: Int -> if (stats.unit == StreakUnit.Weeks) weeks(n) else days(n) }
    val recent = if (stats.unit == StreakUnit.Weeks) "Last 4 weeks" else "Last 30 days"
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(streak(stats.currentStreak), "Current streak", Modifier.weight(1f))
            StatTile(streak(stats.bestStreak), "Best streak", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("${stats.recentDone} / ${stats.recentDue}", recent, Modifier.weight(1f))
            StatTile(days(stats.totalDays), "Total done", Modifier.weight(1f))
        }
    }
}

internal fun days(n: Int) = if (n == 1) "1 day" else "$n days"

internal fun weeks(n: Int) = if (n == 1) "1 week" else "$n weeks"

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
