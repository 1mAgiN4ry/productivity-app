package com.example.productivity.data.tasks

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class TodayFlowTest {

    private val day1 = LocalDate.of(2026, 12, 12)
    private val day2 = day1.plusDays(1)

    private var now = ZonedDateTime.of(day1.atTime(12, 0), ZoneId.of("Europe/London"))
    private val changes = Channel<Unit>(Channel.UNLIMITED)
    private val dates = mutableListOf<LocalDate>()

    private fun CoroutineScope.collect() = launch {
        todayFlow({ now }, changes.receiveAsFlow()).collect { dates += it }
    }

    private suspend fun signal() {
        changes.send(Unit)
        delay(50) // Let the collector handle it.
    }

    private suspend fun waitFor(condition: () -> Boolean) = withTimeout(5_000) {
        while (!condition()) delay(10)
    }

    @Test
    fun `a date change signal re-reads the date without waiting for midnight`() = runBlocking {
        val job = collect()
        waitFor { dates == listOf(day1) }

        signal() // Nothing changed: the date isn't repeated.
        assertEquals(listOf(day1), dates)

        // Woken the next morning, hours after midnight, by the system's broadcast.
        now = ZonedDateTime.of(day2.atTime(7, 30), now.zone)
        signal()
        assertEquals(listOf(day1, day2), dates)
        job.cancel()
    }

    @Test
    fun `a time zone change can move the date`() = runBlocking {
        now = ZonedDateTime.of(day1.atTime(23, 30), ZoneId.of("Europe/London"))
        val job = collect()
        waitFor { dates == listOf(day1) }

        // 23:30 in London is already tomorrow in Tokyo.
        now = now.withZoneSameInstant(ZoneId.of("Asia/Tokyo"))
        signal()
        assertEquals(listOf(day1, day2), dates)
        job.cancel()
    }
}
