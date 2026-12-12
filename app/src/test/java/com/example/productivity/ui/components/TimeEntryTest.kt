package com.example.productivity.ui.components

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimeEntryTest {

    @Test
    fun `a digit typed into a full field starts it again instead of being dropped`() {
        // "09" with the cursor at the end, then "1": the case TimeInput used to ignore.
        assertEquals("1", TimeEntry.digits("091", cursor = 3))
        // Cursor at the start instead.
        assertEquals("1", TimeEntry.digits("109", cursor = 1))
        assertEquals("18", TimeEntry.digits("18", cursor = 2))
        assertEquals("7", TimeEntry.digits("7a", cursor = 2))
    }

    @Test
    fun `the hour moves on to minutes once it can't take another digit`() {
        assertEquals("1" to false, TimeEntry.hour("1"))
        assertEquals("2" to false, TimeEntry.hour("2"))
        assertEquals("07" to true, TimeEntry.hour("7"))
        assertEquals("18" to true, TimeEntry.hour("18"))
        assertEquals("" to false, TimeEntry.hour(""))
    }

    @Test
    fun `only a complete, in-range time can be saved`() {
        assertEquals(LocalTime.of(18, 30), TimeEntry.parse("18", "30"))
        assertEquals(LocalTime.of(0, 5), TimeEntry.parse("00", "05"))
        assertNull(TimeEntry.parse("", "30")) // A cleared field no longer means midnight.
        assertNull(TimeEntry.parse("24", "00"))
        assertNull(TimeEntry.parse("18", "60"))
    }

    @Test
    fun `single digits are padded when leaving the field`() {
        assertEquals("09", TimeEntry.pad("9"))
        assertEquals("", TimeEntry.pad(""))
        assertEquals("18", TimeEntry.pad("18"))
    }
}
