package com.example.productivity.data.tasks

import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * The current date: emitted at once, after each midnight, and whenever [changes] fires.
 *
 * The midnight timer alone isn't enough: coroutine delays only count time the device is awake,
 * so after a night asleep it would fire hours late. [changes] should fire on the system's date,
 * time and time zone broadcasts, which arrive on time (and cover manual clock changes and travel).
 */
internal fun todayFlow(now: () -> ZonedDateTime, changes: Flow<Unit>): Flow<LocalDate> = channelFlow {
    launch { changes.collect { send(now().toLocalDate()) } }
    launch {
        while (true) {
            val current = now()
            send(current.toLocalDate())
            val nextMidnight = current.toLocalDate().plusDays(1).atStartOfDay(current.zone)
            delay(Duration.between(current, nextMidnight).toMillis() + 1_000)
        }
    }
    awaitClose()
}.distinctUntilChanged()
