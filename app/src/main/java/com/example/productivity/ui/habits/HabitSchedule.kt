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
            is Schedule.PerWeek -> "week:${it.times}"
        }
    },
    restore = {
        val (kind, value) = it.split(":", limit = 2)
        if (kind == "week") {
            Schedule.PerWeek(value.toInt())
        } else {
            Schedule.OnDays(value.split(",").mapTo(mutableSetOf()) { day -> DayOfWeek.of(day.toInt()) })
        }
    },
)

/** Days of the week in the locale's order, e.g. Sunday first in the US. */
internal fun weekInLocaleOrder(locale: Locale): List<DayOfWeek> {
    val first = WeekFields.of(locale).firstDayOfWeek
    return (0L until 7L).map(first::plus)
}

/** "Daily", "Weekdays", "Mon, Wed, Fri", "Weekly", "3× a week". */
internal fun describe(schedule: Schedule, locale: Locale): String = when (schedule) {
    Schedule.Daily -> "Daily"
    is Schedule.OnDays -> when (schedule.days) {
        WEEKDAYS -> "Weekdays"
        setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) -> "Weekends"
        else -> weekInLocaleOrder(locale).filter { it in schedule.days }
            .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
    }
    is Schedule.PerWeek -> if (schedule.times == 1) "Weekly" else "${schedule.times}× a week"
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
                    options = weekInLocaleOrder(locale),
                    selected = days,
                    label = { it.getDisplayName(TextStyle.SHORT, locale) },
                    onToggle = { day ->
                        val next = if (day in days) days - day else days + day
                        if (next.isNotEmpty()) onChange(Schedule.OnDays(next))
                    },
                )
            }
            ScheduleKind.Weekly -> {
                val times = (schedule as? Schedule.PerWeek)?.times ?: 1
                Text("Days a week, any days", style = dmSans(13, FontWeight.Bold, GruvFg3))
                ToggleChips(
                    options = (1..6).toList(),
                    selected = setOf(times),
                    label = { "$it×" },
                    role = Role.RadioButton,
                    onToggle = { onChange(Schedule.PerWeek(it)) },
                )
            }
        }
    }
}
