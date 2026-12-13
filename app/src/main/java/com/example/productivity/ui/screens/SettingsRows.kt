package com.example.productivity.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.productivity.ui.components.AppIcons
import com.example.productivity.ui.components.SectionLabel
import com.example.productivity.ui.components.bottomRule
import com.example.productivity.ui.components.dmSans
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvBg2
import com.example.productivity.ui.theme.GruvBg3
import com.example.productivity.ui.theme.GruvFg0
import com.example.productivity.ui.theme.GruvFg3
import com.example.productivity.ui.theme.GruvRed

/** A section heading, spaced from the rows above it. */
@Composable
internal fun SettingsSection(title: String) {
    Box(Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 4.dp)) { SectionLabel(title) }
}

/** A row that does something when tapped. [warning] colours the title, for something that needs fixing. */
@Composable
internal fun SettingRow(
    title: String,
    detail: String,
    enabled: Boolean = true,
    warning: Boolean = false,
    onClick: (() -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick) else Modifier)
            .bottomRule(GruvBg2)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, style = dmSans(16, FontWeight.Medium, if (warning) GruvRed else Color.Unspecified))
        Text(detail, style = dmSans(13, color = GruvFg3, lineHeight = 18))
    }
}

/** An on/off choice, with the app's round tick on the right. */
@Composable
internal fun ToggleRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .bottomRule(GruvBg2)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = dmSans(16, FontWeight.Medium))
            Text(detail, style = dmSans(13, color = GruvFg3, lineHeight = 18))
        }
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (checked) GruvFg0 else Color.Transparent)
                .border(2.dp, GruvFg0, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(AppIcons.Check, contentDescription = null, tint = GruvBg0, modifier = Modifier.size(15.dp))
        }
    }
}

/**
 * A number picked with − and +, kept within [range]. [format] shows the value (e.g. "25 min").
 * With [unit] set, the number can also be typed, and [unit] (e.g. "min") follows it.
 *
 * [onChange] gets a change to apply to the stored number as it is then, not to [value], which can
 * be a moment behind (e.g. a typed number saved as − is tapped).
 */
@Composable
internal fun StepperRow(
    title: String,
    value: Int,
    range: IntRange,
    format: (Int) -> String,
    unit: String? = null,
    onChange: ((Int) -> Int) -> Unit,
) {
    val focus = LocalFocusManager.current
    // A number still being typed is saved first, so the step applies on top of it.
    fun step(by: Int) {
        focus.clearFocus()
        onChange { it + by }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .bottomRule(GruvBg2)
            .padding(start = 24.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = dmSans(16, FontWeight.Medium), modifier = Modifier.weight(1f))
        StepButton(AppIcons.Minus, "Decrease $title", enabled = value > range.first) { step(-1) }
        if (unit != null) {
            Row(
                modifier = Modifier.widthIn(min = 92.dp).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            ) {
                NumberField(value, range, "$title, ${format(value)}") { typed -> onChange { typed } }
                Text(unit, style = dmSans(15, FontWeight.Bold))
            }
        } else {
            Text(
                format(value),
                style = dmSans(15, FontWeight.Bold),
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 64.dp),
            )
        }
        StepButton(AppIcons.Plus, "Increase $title", enabled = value < range.last) { step(1) }
    }
}

@Composable
private fun StepButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(30.dp).border(2.dp, if (enabled) GruvFg0 else GruvBg3, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (enabled) GruvFg0 else GruvBg3, modifier = Modifier.size(14.dp))
        }
    }
}

/**
 * What typing [text] into a number field within [range] gives: null when there's no number (the
 * field goes back to what it was), else the number brought within [range].
 */
internal fun typedNumber(text: String, range: IntRange): Int? =
    text.toIntOrNull()?.coerceIn(range)

/**
 * A number typed in place, cream while focused. Focusing it selects what's there, so typing
 * replaces it. A number within [range] saves as it's typed; one outside it is outlined red, and
 * brought within [range] on Done, on leaving the field, or on leaving the screen.
 */
@Composable
private fun NumberField(value: Int, range: IntRange, description: String, onChange: (Int) -> Unit) {
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(TextFieldValue(value.toString())) }
    // Follow − and + (and anything else outside), except mid-typing.
    if (!focused && field.text != value.toString()) field = TextFieldValue(value.toString())
    // After the frame, so the tap that focused it can't move the cursor back over the selection.
    LaunchedEffect(focused) {
        if (focused) field = field.copy(selection = TextRange(0, field.text.length))
    }
    val digits = range.last.toString().length
    val valid = field.text.isEmpty() || field.text.toIntOrNull()?.let { it in range } == true
    fun save() {
        val typed = typedNumber(field.text, range)
        if (typed != null && typed != value) onChange(typed)
    }
    val latestSave by rememberUpdatedState(::save)
    val stillFocused by rememberUpdatedState(focused)
    // Switching tabs mid-typing loses the field without it ever reporting losing focus.
    DisposableEffect(Unit) { onDispose { if (stillFocused) latestSave() } }
    val shape = RoundedCornerShape(8.dp)
    BasicTextField(
        value = field,
        onValueChange = { edited ->
            val text = edited.text.filter(Char::isDigit).take(digits)
            field = if (text == edited.text) edited else TextFieldValue(text, TextRange(text.length))
            text.toIntOrNull()?.takeIf { it in range && it != value }?.let(onChange)
        },
        textStyle = dmSans(15, FontWeight.Bold, if (focused) GruvBg0 else GruvFg0).copy(textAlign = TextAlign.Center),
        cursorBrush = SolidColor(GruvBg0),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = Modifier
            .size(width = 44.dp, height = 36.dp)
            // A hardware Enter saves and leaves. Consumed whole, or its key-up would go on to
            // click whatever takes focus next (the − button).
            .onPreviewKeyEvent { event ->
                if (event.key != Key.Enter && event.key != Key.NumPadEnter) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyUp) focus.clearFocus()
                true
            }
            .onFocusChanged { state ->
                if (focused && !state.isFocused) {
                    val typed = typedNumber(field.text, range)
                    save()
                    field = TextFieldValue((typed ?: value).toString())
                }
                focused = state.isFocused
            }
            .clip(shape)
            .background(if (focused) GruvFg0 else GruvBg2)
            .border(2.dp, if (valid) Color.Transparent else GruvRed, shape)
            .semantics { contentDescription = description },
        decorationBox = { inner -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { inner() } },
    )
}
