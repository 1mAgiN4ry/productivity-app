package com.example.productivity.ui.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * A squircle: the superellipse |x|ⁿ + |y|ⁿ = 1. Rounder at the corners than a rounded square,
 * flatter along the sides than a circle. Used for habit ticks.
 */
internal object SquircleShape : Shape {
    private const val EXPONENT = 4.0
    private const val STEPS = 64

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val rx = size.width / 2f
        val ry = size.height / 2f
        val path = Path()
        for (i in 0..STEPS) {
            val t = 2 * Math.PI * i / STEPS
            val c = cos(t)
            val s = sin(t)
            // The superellipse in polar form: x = |cos t|^(2/n)·sign(cos t), likewise y.
            val x = rx + rx * (abs(c).pow(2 / EXPONENT) * sign(c)).toFloat()
            val y = ry + ry * (abs(s).pow(2 / EXPONENT) * sign(s)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}
