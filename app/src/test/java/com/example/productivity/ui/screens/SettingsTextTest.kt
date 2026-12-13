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
}
