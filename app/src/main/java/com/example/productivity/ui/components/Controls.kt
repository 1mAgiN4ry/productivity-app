package com.example.productivity.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvBg2
import com.example.productivity.ui.theme.GruvBg3
import com.example.productivity.ui.theme.GruvFg0
import com.example.productivity.ui.theme.GruvFg3

// Buttons, rows and messages shared by the Gruvbox screens (tasks and habits).

/** The 44dp round outlined button; filled when [pressed]. */
@Composable
internal fun RoundIconToggle(
    icon: ImageVector,
    description: String,
    pressed: Boolean,
    onClick: () -> Unit,
    iconSize: Dp = 20.dp,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (pressed) GruvFg0 else Color.Transparent)
            .border(2.dp, GruvFg0, CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Switch
                contentDescription = description
                stateDescription = if (pressed) "On" else "Off"
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (pressed) GruvBg0 else GruvFg0, modifier = Modifier.size(iconSize))
    }
}

@Composable
internal fun PlainIconButton(icon: ImageVector, description: String, onClick: () -> Unit, iconSize: Dp = 22.dp) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = null, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize))
    }
}

/** The outlined pill with an icon (the header's "Filter"); filled when [active]. */
@Composable
internal fun PillButton(text: String, icon: ImageVector, active: Boolean, activeDescription: String, onClick: () -> Unit) {
    val content = if (active) GruvBg0 else GruvFg0
    Row(
        modifier = Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (active) GruvFg0 else Color.Transparent)
            .border(2.dp, GruvFg0, RoundedCornerShape(22.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { if (active) stateDescription = activeDescription }
            .padding(start = 14.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
        Text(text, style = dmSans(14, FontWeight.Bold, content))
    }
}

/** Multi-select pills (the filter sheet's State and Dates). They wrap onto more lines as needed. */
@OptIn(ExperimentalLayoutApi::class) // FlowRow, stable from Compose 1.8
@Composable
internal fun <T> ToggleChips(
    options: List<T>,
    selected: Set<T>,
    label: (T) -> String,
    /** [Role.RadioButton] when only one can be on. */
    role: Role = Role.Checkbox,
    onToggle: (T) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val on = option in selected
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (on) GruvFg0 else Color.Transparent)
                    .border(2.dp, GruvFg0, RoundedCornerShape(18.dp))
                    .toggleable(value = on, role = role, onValueChange = { onToggle(option) })
                    .padding(start = if (on) 10.dp else 14.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (on) Icon(AppIcons.Check, contentDescription = null, tint = GruvBg0, modifier = Modifier.size(14.dp))
                Text(label(option), style = dmSans(14, FontWeight.Bold, if (on) GruvBg0 else GruvFg0))
            }
        }
    }
}

/** The full-width cream "New" button. */
@Composable
internal fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(if (enabled) GruvFg0 else GruvBg3)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = GruvBg0, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = dmSans(18, FontWeight.Bold, color = GruvBg0))
    }
}

/**
 * The outlined segmented control (Grouping, Sort by, task State). [onSelect] gets the tapped
 * option, even if it's already selected.
 */
@Composable
internal fun <T> SegmentedControl(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .border(BorderStroke(2.dp, GruvFg0), RoundedCornerShape(24.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(height)
                    .clip(RoundedCornerShape(height / 2))
                    .background(if (isSelected) GruvFg0 else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(option) }
                    .semantics { this.selected = isSelected },
                contentAlignment = Alignment.Center,
            ) {
                Text(label(option), style = dmSans(14, FontWeight.Bold, if (isSelected) GruvBg0 else GruvFg0))
            }
        }
    }
}

/** The mockup's dashed info box. */
@Composable
internal fun InfoNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = dmSans(13, color = GruvFg3, lineHeight = 19),
        modifier = modifier
            .fillMaxWidth()
            .dashedBorder(GruvBg3)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    )
}

@Composable
internal fun EmptyMessage(text: String) {
    Text(
        text = text,
        style = dmSans(15, color = GruvFg3, lineHeight = 22),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
    )
}

/** Gruvbox-styled snackbar: cream, with the action in bold. */
@Composable
internal fun AppSnackbar(data: SnackbarData) {
    Snackbar(
        snackbarData = data,
        containerColor = GruvFg0,
        contentColor = GruvBg0,
        actionColor = GruvBg0,
        shape = RoundedCornerShape(16.dp),
    )
}

/** A label with a value on the right, e.g. a due date. Tappable unless [onClick] is null. */
@Composable
internal fun PropertyRow(label: String, onClick: (() -> Unit)?, value: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .bottomRule(GruvBg2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = dmSans(16, FontWeight.Medium), modifier = Modifier.weight(1f))
        value()
    }
}

/** The "+ Add" value shown for an empty date. */
@Composable
internal fun AddValue() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(AppIcons.PlusThin, contentDescription = null, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text("Add", style = dmSans(16, FontWeight.Medium))
    }
}

/**
 * A property row whose value opens a dropdown of [options]. The first option is the "none" choice,
 * shown dimmed. Long names are cut short with "…", and a long list scrolls.
 */
@Composable
internal fun <K> DropdownField(
    label: String,
    options: List<Pair<K, String>>,
    selected: K,
    onSelect: (K) -> Unit,
    /** Whether the first option means "none" (e.g. "No group"), shown muted. */
    firstIsNone: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.first == selected } ?: options.first()
    val isNone = firstIsNone && current == options.first()
    PropertyRow(label, onClick = { open = true }) {
        Box(Modifier.widthIn(max = 220.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = current.second,
                    style = dmSans(16, FontWeight.Medium, if (isNone) GruvFg3 else GruvFg0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(AppIcons.ChevronDown, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                modifier = Modifier.heightIn(max = 320.dp).widthIn(min = 200.dp, max = 280.dp),
                shape = RoundedCornerShape(20.dp),
                containerColor = GruvBg0,
                border = BorderStroke(2.dp, GruvFg0),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
            ) {
                options.forEachIndexed { i, (key, name) ->
                    val on = key == selected
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = name,
                                style = dmSans(16, FontWeight.Bold, if (firstIsNone && i == 0) GruvFg3 else GruvFg0),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingIcon = if (on) {
                            { Icon(AppIcons.Check, contentDescription = "Selected", modifier = Modifier.size(18.dp)) }
                        } else {
                            null
                        },
                        onClick = {
                            open = false
                            onSelect(key)
                        },
                        contentPadding = PaddingValues(horizontal = 20.dp),
                    )
                }
            }
        }
    }
}

/** A row with a round tick box, for picking several items. */
@Composable
internal fun TickRow(title: String, detail: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .bottomRule(GruvBg2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (checked) GruvFg0 else Color.Transparent)
                .border(2.dp, GruvFg0, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(AppIcons.Check, contentDescription = null, tint = GruvBg0, modifier = Modifier.size(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = dmSans(16, FontWeight.Medium))
            Text(detail, style = dmSans(12, color = GruvFg3))
        }
    }
}

/** A dropdown menu in the app's style: dark surface, cream outline, rounded like the pills. */
@Composable
internal fun AppMenu(expanded: Boolean, onDismiss: () -> Unit, items: List<Pair<String, () -> Unit>>) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = GruvBg0,
        border = BorderStroke(2.dp, GruvFg0),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        items.forEach { (label, action) ->
            DropdownMenuItem(
                text = { Text(label, style = dmSans(16, FontWeight.Bold)) },
                onClick = {
                    onDismiss()
                    action()
                },
                contentPadding = PaddingValues(horizontal = 20.dp),
            )
        }
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(text, style = dmSans(13, FontWeight.Bold, GruvFg3))
}

/**
 * A page title editable in place; saves as you type. Local state so saved values don't fight the
 * cursor. [key] identifies what's being edited (e.g. its id), so a different item starts afresh.
 */
@Composable
internal fun EditableTitle(initial: String, key: Any, description: String, onChange: (String) -> Unit) {
    var text by rememberSaveable(key) { mutableStateOf(initial) }
    val focus = LocalFocusManager.current
    BasicTextField(
        value = text,
        onValueChange = {
            text = it
            onChange(it)
        },
        textStyle = dmSans(24, FontWeight.Bold, GruvFg0),
        cursorBrush = SolidColor(GruvFg0),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = description }
            .bottomRule(GruvFg0, thickness = 2.dp)
            .padding(bottom = 8.dp),
    )
}
