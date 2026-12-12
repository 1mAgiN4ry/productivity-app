package com.example.productivity.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.productivity.data.tasks.DependencyTarget
import com.example.productivity.data.tasks.GroupEntity
import com.example.productivity.data.tasks.Reminder
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvBg0Hard
import com.example.productivity.ui.theme.GruvBg1
import com.example.productivity.ui.theme.GruvBg2
import com.example.productivity.ui.theme.GruvFg0
import com.example.productivity.ui.theme.GruvFg3
import com.example.productivity.ui.theme.GruvFg4
import com.example.productivity.ui.theme.GruvRed
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TaskSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = GruvBg1,
        contentColor = GruvFg0,
        scrimColor = GruvBg0Hard.copy(alpha = 0.7f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = GruvFg4) },
    ) {
        content()
    }
}

/** The group picker for a task: "No group" plus every group. */
@Composable
internal fun GroupPickerSheet(groups: List<GroupEntity>, selectedId: Long?, onPick: (Long?) -> Unit, onDismiss: () -> Unit) {
    TaskSheet(onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            Text("Group", style = dmSans(22, FontWeight.Bold), modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            val options = listOf<Pair<Long?, String>>(null to "No group") + groups.map { it.id to it.title }
            options.forEach { (id, title) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable(role = Role.RadioButton) {
                            onPick(id)
                            onDismiss()
                        }
                        .bottomRule(GruvBg2)
                        .padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = dmSans(16, FontWeight.Medium, if (id == null) GruvFg3 else GruvFg0),
                        modifier = Modifier.weight(1f),
                    )
                    if (id == selectedId) {
                        Icon(TaskIcons.Check, contentDescription = "Selected", modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

/** A task's "depends on" choice: the circle for a task, stacked layers for a group. */
@Composable
internal fun DependencyIcon(target: DependencyTarget) {
    when (target) {
        is DependencyTarget.OnTask -> Box(Modifier.size(20.dp).border(2.dp, GruvFg0, CircleShape))
        is DependencyTarget.OnGroup -> Icon(TaskIcons.Layers, contentDescription = null, modifier = Modifier.size(20.dp))
    }
}

/** Picks something for a task to depend on. [options] already leave out anything that would loop. */
@Composable
internal fun DependencyPickerSheet(options: List<DependencyItem>, onPick: (DependencyTarget) -> Unit, onDismiss: () -> Unit) {
    TaskSheet(onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            Text("Depends on", style = dmSans(22, FontWeight.Bold), modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            if (options.isEmpty()) {
                EmptyMessage("Nothing else it could wait on. Tasks that are finished, or that already wait on this one, aren't listed.")
            }
            options.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button) {
                            onPick(option.target)
                            onDismiss()
                        }
                        .bottomRule(GruvBg2)
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    DependencyIcon(option.target)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(option.title, style = dmSans(16, FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(option.detail, style = dmSans(13, color = GruvFg3), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** How far ahead a reminder can be: the chips in [ReminderDialog]. */
private val REMINDER_DAYS = listOf(0, 1, 2, 7)

/** A reminder relative to the due date: which day, and a 24-hour time. Starts at the due day, 09:00. */
@Composable
internal fun ReminderDialog(initial: Reminder?, onSave: (Reminder?) -> Unit, onDismiss: () -> Unit) {
    var days by rememberSaveable { mutableIntStateOf(initial?.daysBeforeDue ?: 0) }
    var hour by rememberSaveable { mutableStateOf(TimeEntry.twoDigits(initial?.time?.hour ?: 9)) }
    var minute by rememberSaveable { mutableStateOf(TimeEntry.twoDigits(initial?.time?.minute ?: 0)) }
    val time = TimeEntry.parse(hour, minute)
    val minuteFocus = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    // Moving on to the minutes waits until the hour's new value has been drawn: leaving the
    // field mid-edit makes it report its previous value back, undoing what was just typed.
    var moveToMinute by remember { mutableStateOf(false) }
    LaunchedEffect(moveToMinute) {
        if (moveToMinute) {
            minuteFocus.requestFocus()
            moveToMinute = false
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                ToggleChips(
                    options = REMINDER_DAYS,
                    selected = setOf(days),
                    label = TaskFormat::reminderDays,
                    onToggle = { days = it },
                    role = Role.RadioButton,
                )
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeField(
                        value = hour,
                        label = "Hour",
                        valid = hour.isEmpty() || TimeEntry.hourValid(hour),
                        onValueChange = { digits ->
                            val (text, moveOn) = TimeEntry.hour(digits)
                            hour = text
                            if (moveOn) moveToMinute = true
                        },
                        onLeave = { hour = TimeEntry.pad(hour) },
                        imeAction = ImeAction.Next,
                        onImeAction = { minuteFocus.requestFocus() },
                    )
                    Text(":", style = dmMono(44, GruvFg0), modifier = Modifier.padding(top = 8.dp))
                    TimeField(
                        value = minute,
                        label = "Minute",
                        valid = minute.isEmpty() || TimeEntry.minuteValid(minute),
                        onValueChange = { minute = it },
                        onLeave = { minute = TimeEntry.pad(minute) },
                        imeAction = ImeAction.Done,
                        onImeAction = { focus.clearFocus() },
                        modifier = Modifier.focusRequester(minuteFocus),
                    )
                }
            }
        },
        confirmButton = {
            // Only a complete, in-range time: a cleared field must not quietly mean 00.
            TextButton(
                onClick = {
                    time?.let { onSave(Reminder(days, it)) }
                    onDismiss()
                },
                enabled = time != null,
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton(onClick = { onSave(null); onDismiss() }) { Text("Remove") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
        containerColor = GruvBg1,
    )
}

/**
 * One two-digit half of a time (HH or MM), cream while focused. Focusing it selects what's there,
 * so typing replaces it; see [TimeEntry] for how digits are taken. Outlined red when out of range.
 */
@Composable
private fun TimeField(
    value: String,
    label: String,
    valid: Boolean,
    onValueChange: (String) -> Unit,
    onLeave: () -> Unit,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    // Follow changes made from outside, e.g. padding on leaving.
    if (field.text != value) field = TextFieldValue(value, TextRange(value.length))
    var focused by remember { mutableStateOf(false) }
    // After the frame, so the tap that focused it can't move the cursor back over the selection.
    LaunchedEffect(focused) {
        if (focused) field = field.copy(selection = TextRange(0, field.text.length))
    }
    val shape = RoundedCornerShape(8.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicTextField(
            value = field,
            onValueChange = { edited ->
                if (edited.text == field.text) {
                    // Only the cursor or selection moved (e.g. the tap that focused it): not typing.
                    field = edited
                } else {
                    val digits = TimeEntry.digits(edited.text, edited.selection.start)
                    field = TextFieldValue(digits, TextRange(digits.length))
                    onValueChange(digits)
                }
            },
            textStyle = dmMono(44, if (focused) GruvBg0 else GruvFg0).copy(textAlign = TextAlign.Center),
            cursorBrush = SolidColor(if (focused) GruvBg0 else GruvFg0),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = imeAction),
            keyboardActions = KeyboardActions(onNext = { onImeAction() }, onDone = { onImeAction() }),
            modifier = modifier
                .size(width = 96.dp, height = 72.dp)
                .onFocusChanged { state ->
                    if (focused && !state.isFocused) onLeave()
                    focused = state.isFocused
                }
                .clip(shape)
                .background(if (focused) GruvFg0 else GruvBg2)
                .border(2.dp, if (valid) Color.Transparent else GruvRed, shape)
                .semantics { contentDescription = label },
            decorationBox = { inner -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { inner() } },
        )
        Text(label, style = dmSans(13, color = GruvFg3))
    }
}

/** A dialog with one text field, e.g. renaming a group. */
@Composable
internal fun TextInputDialog(
    heading: String,
    initial: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(heading) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text); onDismiss() }, enabled = text.isNotBlank()) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = GruvBg1,
    )
}

/** Setting a task to Waiting: a required note and an optional check-back date. */
@Composable
internal fun WaitingDialog(
    initialNote: String,
    initialCheckBack: LocalDate?,
    today: LocalDate,
    onSave: (String, LocalDate?) -> Unit,
    onDismiss: () -> Unit,
) {
    var note by rememberSaveable { mutableStateOf(initialNote) }
    var checkBack by rememberSaveable { mutableStateOf(initialCheckBack) }
    var picking by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Waiting on…") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = { Text("e.g. a reply from Sam", color = GruvFg4) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button) { picking = true },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Check back", style = dmSans(16, FontWeight.Medium), modifier = Modifier.weight(1f))
                    Text(
                        text = checkBack?.let { TaskFormat.date(it, today) } ?: "Optional",
                        style = if (checkBack != null) dmMono(15) else dmSans(15, color = GruvFg3),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(note, checkBack); onDismiss() }, enabled = note.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = GruvBg1,
    )
    if (picking) {
        TaskDatePicker(
            heading = "Check back",
            initial = checkBack,
            onPick = { checkBack = it },
            onDismiss = { picking = false },
            minDate = today,
        )
    }
}

/**
 * Android's date picker, Gruvbox-themed, with "Remove" to clear an existing date. Dates outside
 * [minDate]..[maxDate] are greyed out and can't be picked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TaskDatePicker(
    heading: String,
    initial: LocalDate?,
    onPick: (LocalDate?) -> Unit,
    onDismiss: () -> Unit,
    minDate: LocalDate? = null,
    maxDate: LocalDate? = null,
) {
    val selectable = remember(minDate, maxDate) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                inRange(utcTimeMillis.toDate(), minDate, maxDate)

            override fun isSelectableYear(year: Int): Boolean =
                (minDate == null || year >= minDate.year) && (maxDate == null || year <= maxDate.year)
        }
    }
    // Open on the chosen date, else today, else the nearest allowed month.
    val shown = initial ?: LocalDate.now().let { today ->
        when {
            minDate != null && today.isBefore(minDate) -> minDate
            maxDate != null && today.isAfter(maxDate) -> maxDate
            else -> today
        }
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.toUtcMillis(),
        initialDisplayedMonthMillis = shown.withDayOfMonth(1).toUtcMillis(),
        selectableDates = selectable,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { onPick(it.toDate()) }
                    onDismiss()
                },
                enabled = state.selectedDateMillis != null,
            ) { Text("OK") }
        },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton(onClick = { onPick(null); onDismiss() }) { Text("Remove") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    ) {
        DatePicker(
            state = state,
            title = {
                Text(
                    text = heading,
                    style = dmSans(14, FontWeight.Medium, GruvFg3),
                    modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                )
            },
        )
    }
}

// The picker works in UTC-midnight milliseconds.
private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.toDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

internal fun inRange(date: LocalDate, min: LocalDate?, max: LocalDate?): Boolean =
    (min == null || !date.isBefore(min)) && (max == null || !date.isAfter(max))

