package com.example.productivity.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import java.time.DayOfWeek
import java.time.temporal.WeekFields

/** The week start chosen in Settings, or null to follow the phone's language and region. */
val LocalWeekStart = compositionLocalOf<DayOfWeek?> { null }

/** The day calendars and day pickers begin their weeks on. */
@Composable
fun firstDayOfWeek(): DayOfWeek =
    LocalWeekStart.current ?: WeekFields.of(LocalConfiguration.current.locales[0]).firstDayOfWeek
