package com.example.productivity.ui.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.productivity.ui.theme.DmMono
import com.example.productivity.ui.theme.DmSans

// Text styles and modifiers from the Task List mockup, shared by the Gruvbox screens.

internal fun dmSans(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified, lineHeight: Int? = null) =
    TextStyle(
        fontFamily = DmSans,
        fontWeight = weight,
        fontSize = size.sp,
        color = color,
        lineHeight = lineHeight?.sp ?: TextStyle.Default.lineHeight,
    )

internal fun dmMono(size: Int, color: Color = Color.Unspecified) =
    TextStyle(fontFamily = DmMono, fontWeight = FontWeight.Normal, fontSize = size.sp, color = color)

// Modifiers

/** A line along the bottom edge, solid or dashed. */
internal fun Modifier.bottomRule(color: Color, dashed: Boolean = false, thickness: Dp = 1.dp) = drawBehind {
    val y = size.height - thickness.toPx() / 2
    drawLine(
        color = color,
        start = Offset(0f, y),
        end = Offset(size.width, y),
        strokeWidth = thickness.toPx(),
        pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())) else null,
    )
}

/** A dashed rounded outline, like the mockup's info boxes. */
internal fun Modifier.dashedBorder(color: Color, width: Dp = 2.dp, radius: Dp = 16.dp) = drawBehind {
    val stroke = width.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(stroke / 2, stroke / 2),
        size = size.copy(width = size.width - stroke, height = size.height - stroke),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(
            width = stroke,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
        ),
    )
}

// Rows
