package com.example.productivity.ui.components

import java.time.LocalTime

/**
 * The rules for typing a 24-hour time into two short fields (HH and MM). Pure, so they can be
 * unit tested apart from the text fields.
 */
internal object TimeEntry {

    /**
     * What a field holds after an edit: its digits, at most two. A digit typed into a field that's
     * already full starts it again rather than being dropped, wherever the cursor was.
     */
    fun digits(text: String, cursor: Int): String {
        val digits = text.filter(Char::isDigit)
        if (digits.length <= 2) return digits
        val typed = text.getOrNull(cursor - 1)?.takeIf(Char::isDigit) ?: digits.last()
        return typed.toString()
    }

    /**
     * The hour field after an edit, and whether to move on to the minutes: once it has two
     * digits, or a first digit no hour starts with ("7" can only mean 07).
     */
    fun hour(digits: String): Pair<String, Boolean> = when {
        digits.length == 1 && digits[0] > '2' -> "0$digits" to true
        digits.length == 2 -> digits to true
        else -> digits to false
    }

    /** "9" becomes "09" when leaving the field; anything else is left as it is. */
    fun pad(digits: String): String = if (digits.length == 1) "0$digits" else digits

    fun twoDigits(value: Int): String = value.toString().padStart(2, '0')

    fun hourValid(digits: String) = digits.toIntOrNull() in 0..23

    fun minuteValid(digits: String) = digits.toIntOrNull() in 0..59

    /** The time the fields describe, or null while either is empty or out of range. */
    fun parse(hour: String, minute: String): LocalTime? =
        if (hourValid(hour) && minuteValid(minute)) LocalTime.of(hour.toInt(), minute.toInt()) else null
}
