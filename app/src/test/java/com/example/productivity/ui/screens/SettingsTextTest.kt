package com.example.productivity.ui.screens

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsTextTest {

    private val today = LocalDate.of(2026, 12, 13)

    @Test
    fun `the last export reads in days`() {
        assertEquals("Never exported yet.", lastExported(null, today))
        assertEquals("Last exported today.", lastExported(today, today))
        assertEquals("Last exported yesterday.", lastExported(today.minusDays(1), today))
        assertEquals("Last exported 40 days ago.", lastExported(today.minusDays(40), today))
    }

    @Test
    fun `typed minutes are brought within range, and nothing typed keeps the old value`() {
        assertEquals(45, typedNumber("45", 1..60))
        assertEquals(60, typedNumber("90", 1..60))
        assertEquals(1, typedNumber("0", 1..60))
        assertEquals(null, typedNumber("", 1..60))
    }
}
