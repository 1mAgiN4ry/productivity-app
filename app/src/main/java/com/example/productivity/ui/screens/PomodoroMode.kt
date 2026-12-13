package com.example.productivity.ui.screens

import androidx.compose.ui.graphics.Color
import com.example.productivity.ui.theme.PomodoroFocusRed
import com.example.productivity.ui.theme.PomodoroLongBreakBlue
import com.example.productivity.ui.theme.PomodoroShortBreakGreen

/** The timer's three kinds of session. Their lengths are set in Settings ([com.example.productivity.timer.PomodoroSettings]). */
enum class PomodoroMode(
    val label: String,
    val color: Color,
) {
    Focus("Focus", PomodoroFocusRed),
    ShortBreak("Short break", PomodoroShortBreakGreen),
    LongBreak("Long break", PomodoroLongBreakBlue),
}
