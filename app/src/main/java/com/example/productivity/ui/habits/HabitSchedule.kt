package com.example.productivity.ui.habits

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.productivity.data.habits.Schedule
import com.example.productivity.ui.components.SegmentedControl
import com.example.productivity.ui.components.ToggleChips
import com.example.productivity.ui.components.dmSans
import com.example.productivity.ui.theme.GruvFg3
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import com.example.productivity.ui.firstDayOfWeek
import java.util.Locale

private enum class ScheduleKind(val label: String) { Daily("Daily"), Days("Some days"), Weekly("Weekly") }

private val Schedule.kind: ScheduleKind
    get() = when {
        this == Schedule.Daily -> ScheduleKind.Daily
        this is Schedule.OnDays -> ScheduleKind.Days
        else -> ScheduleKind.Weekly
    }

private val WEEKDAYS = DayOfWeek.entries.take(5).toSet()

/** Keeps a schedule across rotation, as "days:1,3,5" or "week:3". */
internal val ScheduleSaver = Saver<Schedule, String>(
    save = {
        when (it) {
            is Schedule.OnDays -> "days:" + it.days.joinToString(",") { day -> day.value.toString() }
            is Schedule.PerWeek -> "week:${it.times}:" + it.days.joinToString(",") { day -> day.value.toString() }
        }
    },
    restore = {
        val (kind, value) = it.split(":", limit = 2)
        if (kind == "week") {
            val (times, days) = (value.split(":", limit = 2) + "").let { parts -> parts[0] to parts[1] }
            Schedule.PerWeek(times.toInt(), days.split(",").filter(String::isNotEmpty).mapTo(mutableSetOf()) { day -> DayOfWeek.of(day.toInt()) })
        } else {
            Schedule.OnDays(value.split(",").mapTo(mutableSetOf()) { day -> DayOfWeek.of(day.toInt()) })
        }
    },
)

/** The seven days from [first], e.g. Sunday first in the US. */
internal fun weekFrom(first: DayOfWeek): List<DayOfWeek> = (0L until 7L).map(first::plus)

/** "Daily", "Weekdays", "Mon, Wed, Fri", "Weekly", "3× a week", "Weekly · Sat". Days run from [firstDay]. */
internal fun describe(
    schedule: Schedule,
    locale: Locale,
    firstDay: DayOfWeek = WeekFields.of(locale).firstDayOfWeek,
): String = when (schedule) {
    Schedule.Daily -> "Daily"
    is Schedule.OnDays -> days(schedule.days, locale, firstDay)
    is Schedule.PerWeek -> {
        val often = if (schedule.times == 1) "Weekly" else "${schedule.times}× a week"
        if (schedule.days.isEmpty()) often else "$often · ${days(schedule.days, locale, firstDay)}"
    }
}

private fun days(days: Set<DayOfWeek>, locale: Locale, firstDay: DayOfWeek): String = when (days) {
    WEEKDAYS -> "Weekdays"
    setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) -> "Weekends"
    else -> weekFrom(firstDay).filter { it in days }
        .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
}

/**
 * Daily, some days of the week, or a number of times a week. Picking a kind starts from a
 * sensible default (weekdays; once a week), and at least one day always stays chosen.
 */
@Composable
internal fun SchedulePicker(schedule: Schedule, onChange: (Schedule) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    // Kept apart from the schedule, so choosing all seven days doesn't jump to Daily mid-tap.
    var kind by rememberSaveable { mutableStateOf(schedule.kind) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SegmentedControl(
            options = ScheduleKind.entries,
            selected = kind,
            label = ScheduleKind::label,
            onSelect = {
                kind = it
                onChange(
                    when (it) {
                        ScheduleKind.Daily -> Schedule.Daily
                        ScheduleKind.Days -> (schedule as? Schedule.OnDays)?.takeIf { s -> s != Schedule.Daily }
                            ?: Schedule.OnDays(WEEKDAYS)
                        ScheduleKind.Weekly -> schedule as? Schedule.PerWeek ?: Schedule.Weekly
                    }
                )
            },
            height = 38.dp,
        )
        when (kind) {
            ScheduleKind.Daily -> Unit
            ScheduleKind.Days -> {
                val days = (schedule as? Schedule.OnDays)?.days.orEmpty()
                ToggleChips(
                    options = weekFrom(firstDayOfWeek()),
                    selected = days,
                    label = { it.getDisplayName(TextStyle.SHORT, locale) },
                    onToggle = { day ->
                        val next = if (day in days) days - day else days + day
                        if (next.isNotEmpty()) onChange(Schedule.OnDays(next))
                    },
                )
            }
            ScheduleKind.Weekly -> {
                val weekly = schedule as? Schedule.PerWeek ?: Schedule.Weekly
                Text("Days a week", style = dmSans(13, FontWeight.Bold, GruvFg3))
                ToggleChips(
                    options = (1..6).toList(),
                    selected = setOf(weekly.times),
                    label = { "$it×" },
                    role = Role.RadioButton,
                    onToggle = { onChange(weekly.copy(times = it)) },
                )
                Text("Shows on", style = dmSans(13, FontWeight.Bold, GruvFg3))
                ToggleChips(
                    options = weekFrom(firstDayOfWeek()),
                    selected = weekly.days,
                    label = { it.getDisplayName(TextStyle.SHORT, locale) },
                    onToggle = { day ->
                        onChange(weekly.copy(days = if (day in weekly.days) weekly.days - day else weekly.days + day))
                    },
                )
                Text(
                    if (weekly.days.isEmpty()) {
                        "No days chosen: it shows every day until the week's done."
                    } else {
                        "Doing it on another day still counts. If a chosen day is missed, it stays on the list until the week's done."
                    },
                    style = dmSans(13, color = GruvFg3),
                )
            }
        }
    }
}
