package com.example.productivity.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvBg2
import com.example.productivity.ui.theme.GruvFg0
import com.example.productivity.ui.theme.GruvFg3
import com.example.productivity.ui.theme.GruvRed

/**
 * A 24-hour time typed into two fields, HH : MM. The hour moves on to the minutes once it's
 * complete. Hold the two halves as text (see [TimeEntry]) and parse them with [TimeEntry.parse].
 */
@Composable
internal fun TimeInput(hour: String, minute: String, onHour: (String) -> Unit, onMinute: (String) -> Unit) {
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
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TimeField(
            value = hour,
            label = "Hour",
            valid = hour.isEmpty() || TimeEntry.hourValid(hour),
            onValueChange = { digits ->
                val (text, moveOn) = TimeEntry.hour(digits)
                onHour(text)
                if (moveOn) moveToMinute = true
            },
            onLeave = { onHour(TimeEntry.pad(hour)) },
            imeAction = ImeAction.Next,
            onImeAction = { minuteFocus.requestFocus() },
        )
        Text(":", style = dmMono(44, GruvFg0), modifier = Modifier.padding(top = 8.dp))
        TimeField(
            value = minute,
            label = "Minute",
            valid = minute.isEmpty() || TimeEntry.minuteValid(minute),
            onValueChange = onMinute,
            onLeave = { onMinute(TimeEntry.pad(minute)) },
            imeAction = ImeAction.Done,
            onImeAction = { focus.clearFocus() },
            modifier = Modifier.focusRequester(minuteFocus),
        )
    }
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
