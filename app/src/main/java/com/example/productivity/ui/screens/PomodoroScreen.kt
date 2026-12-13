package com.example.productivity.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.productivity.timer.HabitMark
import com.example.productivity.ui.components.AppIcons
import com.example.productivity.ui.habits.HabitChoice
import com.example.productivity.ui.tasks.TaskChoice
import com.example.productivity.ui.theme.DmMono
import com.example.productivity.ui.theme.DmSans
import com.example.productivity.ui.theme.PomodoroInk
import kotlin.math.roundToInt

/**
 * Pomodoro "timer ready" screen, built from the design reference.
 *
 * The screen does not paint its own background: the hosting Scaffold fills it with
 * [PomodoroMode.color] so the navbar and system bars change colour along with it.
 */
@Composable
fun PomodoroScreen(
    state: PomodoroState,
    onModeChange: (PomodoroMode) -> Unit,
    onStartPause: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    sessionsPerCycle: Int = 4,
    taskTitle: String = "",
    onTaskTyped: (String) -> Unit = {},
    taskChoices: List<TaskChoice> = emptyList(),
    linkedTaskId: Long? = null,
    onTaskPicked: (TaskChoice) -> Unit = {},
    habitChoices: List<HabitChoice> = emptyList(),
    linkedCheckpointId: Long? = null,
    onHabitPicked: (HabitChoice) -> Unit = {},
    habitMark: HabitMark? = null,
    onMarkHabitDone: () -> Unit = {},
    onDismissHabitMark: () -> Unit = {},
) {
    val mode = state.mode
    // Same 300ms tween as the Scaffold background, so the "cut-out" colours stay in sync.
    val modeColor by animateColorAsState(
        targetValue = mode.color,
        animationSpec = tween(durationMillis = 300),
        label = "PomodoroModeColor"
    )
    var picking by rememberSaveable { mutableStateOf(false) }

    CompositionLocalProvider(LocalContentColor provides PomodoroInk) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .imePadding()
                // The design's 64px top / 48px bottom include the status bar and home
                // indicator; on Android the Scaffold insets already account for those.
                .padding(start = 32.dp, end = 32.dp, top = 32.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ModePicker(
                mode = mode,
                modeColor = modeColor,
                onModeChange = onModeChange,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
                // Sit above centre: of the free space, 20% goes above the dial and 80% below
                // the button, leaving room for the task area and keeping proportions on any
                // screen height.
                contentAlignment = BiasAlignment(horizontalBias = 0f, verticalBias = -0.6f),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(56.dp),
                ) {
                    TimerDial(state = state, sessionsPerCycle = sessionsPerCycle)
                    Box(contentAlignment = Alignment.TopCenter) {
                        StartButton(
                            label = when (state.status) {
                                TimerStatus.Ready -> "Start"
                                TimerStatus.Running -> "Pause"
                                TimerStatus.Paused -> "Resume"
                            },
                            modeColor = modeColor,
                            onClick = onStartPause,
                        )
                        // Offset below the button rather than laid out after it, so showing it
                        // doesn't shift the dial and button away from the design's positions.
                        ResetLink(
                            visible = state.status == TimerStatus.Paused,
                            onClick = onReset,
                            modifier = Modifier.offset(y = 72.dp + 12.dp),
                        )
                    }
                }
            }
            if (habitMark != null) {
                HabitMarkPrompt(habitMark.title, onMarkHabitDone, onDismissHabitMark)
            }
            TaskField(
                value = taskTitle,
                onValueChange = onTaskTyped,
                onPickTask = { picking = true },
            )
        }
    }

    if (picking) {
        FocusPickerSheet(
            choices = taskChoices,
            selectedId = linkedTaskId,
            onPick = onTaskPicked,
            onDismiss = { picking = false },
            habitChoices = habitChoices,
            selectedCheckpointId = linkedCheckpointId,
            onPickHabit = onHabitPicked,
        )
    }
}

/** After a focus session on a habit: "Mark “Read” done?" with Done and Not now. */
@Composable
private fun HabitMarkPrompt(title: String, onDone: () -> Unit, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .width(280.dp)
            .padding(bottom = 12.dp)
            .border(1.5.dp, PomodoroInk, RoundedCornerShape(16.dp))
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .semantics(mergeDescendants = false) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Mark “$title” done?",
            style = TaskTextStyle,
            color = PomodoroInk,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "Done",
            style = TaskTextStyle.copy(fontWeight = FontWeight.Bold),
            color = PomodoroInk,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onDone)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        )
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(role = Role.Button, onClickLabel = "Not now", onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Close, contentDescription = "Not now", tint = PomodoroInk, modifier = Modifier.size(18.dp))
        }
    }
}

private val PickerTextStyle = TextStyle(
    fontFamily = DmSans,
    fontWeight = FontWeight.Bold,
    fontSize = 16.sp,
)

@Composable
private fun ModePicker(
    mode: PomodoroMode,
    modeColor: Color,
    onModeChange: (PomodoroMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    Box(modifier.size(width = 220.dp, height = 48.dp)) {
        PickerSurface(modeColor) {
            PickerRow(
                modifier = Modifier.clickable(
                    role = Role.DropdownList,
                    onClickLabel = "Change timer mode",
                ) { expanded = true },
            ) {
                Text(mode.label, style = PickerTextStyle)
                Icon(
                    imageVector = ChevronDownIcon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // The open list is a popup laid exactly over the closed pill, so it draws above the
        // dial and closes on any tap outside it (including the navbar) or on Back. It stays
        // until its closing animation has finished.
        val visibility = remember { MutableTransitionState(expanded) }
        visibility.targetState = expanded
        if (visibility.currentState || visibility.targetState) {
            Popup(
                alignment = Alignment.TopStart,
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                ModeList(visibility, mode, modeColor) { option ->
                    onModeChange(option)
                    expanded = false
                }
            }
        }
    }
}

/**
 * The open list. It grows down out of the closed pill on a soft spring, fading in over it, with
 * the rows drifting into place one after another; closing plays it back, a little quicker.
 */
@Composable
private fun ModeList(
    visibility: MutableTransitionState<Boolean>,
    mode: PomodoroMode,
    modeColor: Color,
    onPick: (PomodoroMode) -> Unit,
) {
    val transition = rememberTransition(visibility, label = "ModeList")
    val reveal by transition.animateFloat(
        transitionSpec = {
            if (targetState) spring(dampingRatio = 0.75f, stiffness = 380f) else tween(180, easing = FastOutLinearInEasing)
        },
        label = "Reveal",
    ) { open -> if (open) 1f else 0f }
    val fade by transition.animateFloat(
        transitionSpec = { tween(if (targetState) 160 else 140) },
        label = "Fade",
    ) { open -> if (open) 1f else 0f }

    val shape = RoundedCornerShape(24.dp)
    CompositionLocalProvider(LocalContentColor provides PomodoroInk) {
        Column(
            modifier = Modifier
                .width(220.dp)
                .graphicsLayer { alpha = fade }
                // Outside the height change below, so the rounded border grows with the list
                // rather than the list being cut off by it.
                .clip(shape)
                .background(modeColor)
                .border(2.dp, PomodoroInk, shape)
                .layout { measurable, constraints ->
                    val list = measurable.measure(constraints)
                    val closed = 48.dp.roundToPx() // The closed pill's height.
                    val height = (closed + (list.height - closed) * reveal).roundToInt().coerceAtLeast(0)
                    layout(list.width, height) { list.place(0, 0) }
                }
                .padding(2.dp),
        ) {
            PomodoroMode.entries.forEachIndexed { index, option ->
                val selected = option == mode
                // Each row follows the reveal a beat behind the one above it.
                val rowReveal = ((reveal - index * ROW_STAGGER) / (1f - 2 * ROW_STAGGER)).coerceIn(0f, 1f)
                PickerRow(
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = rowReveal
                            translationY = (1f - rowReveal) * -6.dp.toPx()
                        }
                        .selectable(selected = selected, role = Role.Tab) { onPick(option) },
                    background = if (selected) PomodoroInk else Color.Transparent,
                    contentColor = if (selected) modeColor else PomodoroInk,
                ) {
                    Text(option.label, style = PickerTextStyle)
                }
            }
        }
    }
}

private const val ROW_STAGGER = 0.12f

/** The picker's outlined pill; used for both the closed button and the open list. */
@Composable
private fun PickerSurface(
    modeColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    CompositionLocalProvider(LocalContentColor provides PomodoroInk) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(modeColor)
                .border(2.dp, PomodoroInk, shape)
                .padding(2.dp),
            content = content,
        )
    }
}

@Composable
private fun PickerRow(
    modifier: Modifier = Modifier,
    background: Color = Color.Transparent,
    contentColor: Color = PomodoroInk,
    content: @Composable RowScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(background)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            content = content,
        )
    }
}

@Composable
private fun TimerDial(
    state: PomodoroState,
    sessionsPerCycle: Int,
    modifier: Modifier = Modifier,
) {
    Box(modifier.size(300.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            // Geometry is specified on a 300-unit artboard; scale it in case the dial
            // is squeezed on narrow screens.
            val unit = size.minDimension / 300f
            val ringRadius = 140f * unit
            val ring = Stroke(width = 14f * unit)

            drawCircle(
                color = PomodoroInk.copy(alpha = 0.22f),
                radius = ringRadius,
                center = center,
                style = ring,
            )

            // One segment per minute, separated by gaps of 0.4% of the circumference,
            // with a gap centred at 12 o'clock. As time runs down the ring empties
            // anticlockwise back towards the top.
            val segments = state.durationMinutes
            val step = 360f / segments
            val gap = 360f * 0.004f
            val filledTo = state.progress * 360f
            val arcTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
            val arcSize = Size(ringRadius * 2, ringRadius * 2)
            repeat(segments) { i ->
                val segmentStart = i * step + gap / 2
                val segmentEnd = (i + 1) * step - gap / 2
                val sweep = minOf(segmentEnd, filledTo) - segmentStart
                if (sweep <= 0f) return@repeat
                drawArc(
                    color = PomodoroInk,
                    startAngle = -90f + segmentStart,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = ring,
                )
            }

            drawCircle(
                color = PomodoroInk,
                radius = 118f * unit,
                center = center,
                style = Stroke(width = 2f * unit),
            )
        }
        Column(
            modifier = Modifier.padding(top = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(36.dp),
        ) {
            Text(
                text = formatTime(state.remainingSeconds),
                style = TextStyle(
                    fontFamily = DmMono,
                    fontWeight = FontWeight.Medium,
                    fontSize = 72.sp,
                    lineHeight = 72.sp,
                    letterSpacing = (-0.02).em,
                ),
            )
            SessionDots(current = state.session, total = maxOf(sessionsPerCycle, state.session))
        }
    }
}

@Composable
private fun SessionDots(current: Int, total: Int) {
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "Session $current of $total"
        },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(total) { i ->
            val dot = Modifier.size(10.dp)
            Box(
                if (i < current) dot.background(PomodoroInk, CircleShape)
                else dot.border(2.dp, PomodoroInk, CircleShape)
            )
        }
    }
}

@Composable
private fun StartButton(label: String, modeColor: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 280.dp, height = 72.dp)
            .clip(RoundedCornerShape(36.dp))
            .background(PomodoroInk)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = modeColor,
            style = TextStyle(
                fontFamily = DmSans,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
            ),
        )
    }
}

@Composable
private fun ResetLink(visible: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Box(
            modifier = Modifier
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Reset",
                style = TextStyle(
                    fontFamily = DmSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                ),
            )
        }
    }
}

private val TaskTextStyle = TextStyle(
    fontFamily = DmSans,
    fontWeight = FontWeight.Medium,
    fontSize = 16.sp,
)

@Composable
private fun TaskField(
    value: String,
    onValueChange: (String) -> Unit,
    onPickTask: () -> Unit,
) {
    Column(Modifier.width(280.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "Task" },
                singleLine = true,
                textStyle = TaskTextStyle.copy(color = PomodoroInk),
                cursorBrush = SolidColor(PomodoroInk),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            Text(
                                text = "Add or pick a task",
                                style = TaskTextStyle,
                                color = PomodoroInk,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clickable(role = Role.Button, onClick = onPickTask),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TaskListIcon,
                    contentDescription = "Choose an existing task",
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(PomodoroInk.copy(alpha = 0.7f))
        )
    }
}

internal fun formatTime(totalSeconds: Long): String =
    "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)

// Stroke icons copied from the design's SVGs (24x24 viewBox).
private val ChevronDownIcon: ImageVector = strokeIcon(
    name = "ChevronDown",
    pathData = "M6 9l6 6 6-6",
    strokeWidth = 2.5f,
)

private val TaskListIcon: ImageVector = strokeIcon(
    name = "TaskList",
    pathData = "M9 6h11M9 12h11M9 18h11M4.5 6h.01M4.5 12h.01M4.5 18h.01",
    strokeWidth = 2f,
)

private fun strokeIcon(name: String, pathData: String, strokeWidth: Float): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(pathData),
        stroke = SolidColor(Color.Black), // replaced by Icon's tint
        strokeLineWidth = strokeWidth,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()

@Preview(widthDp = 390, heightDp = 760)
@Composable
private fun PomodoroScreenPreview() {
    Box(Modifier.background(PomodoroMode.Focus.color)) {
        PomodoroScreen(state = PomodoroState(), onModeChange = {}, onStartPause = {}, onReset = {})
    }
}
