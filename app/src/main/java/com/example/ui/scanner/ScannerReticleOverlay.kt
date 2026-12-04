package com.example.ui.scanner

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
fun ScannerReticleOverlay(
    accentColor: Color,
    isPaused: Boolean,
    focusPoint: Offset?,
    modifier: Modifier = Modifier
) {
    val focusScale by animateFloatAsState(
        targetValue = if (focusPoint != null) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "focus_ring"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val minDim = size.minDimension
        val boxSize = (minDim * 0.66f).coerceIn(180.dp.toPx(), 300.dp.toPx())
        val left = (size.width - boxSize) / 2f
        val top = (size.height - boxSize) / 2f - 28.dp.toPx()
        val cornerRadius = 20.dp.toPx()

        val outerPath = Path().apply {
            addRect(Rect(Offset.Zero, size))
        }
        val cutoutPath = Path().apply {
            addRoundRect(
                RoundRect(
                    left = left,
                    top = top,
                    right = left + boxSize,
                    bottom = top + boxSize,
                    cornerRadius = CornerRadius(cornerRadius, cornerRadius)
                )
            )
        }
        val scrimPath = Path.combine(PathOperation.Difference, outerPath, cutoutPath)
        drawPath(
            path = scrimPath,
            color = Color.Black.copy(alpha = if (isPaused) 0.62f else 0.44f)
        )

        // Crisp architectural corner brackets (no neon glow, no cluttered lines)
        val strokeWidth = 3.dp.toPx()
        val bracketLen = 28.dp.toPx()
        val bracketColor = if (isPaused) Color.White.copy(alpha = 0.5f) else Color.White

        val r = cornerRadius
        val right = left + boxSize
        val bottom = top + boxSize

        // Top-Left
        drawPath(
            path = Path().apply {
                moveTo(left, top + bracketLen)
                lineTo(left, top + r)
                quadraticTo(left, top, left + r, top)
                lineTo(left + bracketLen, top)
            },
            color = bracketColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
        // Top-Right
        drawPath(
            path = Path().apply {
                moveTo(right - bracketLen, top)
                lineTo(right - r, top)
                quadraticTo(right, top, right, top + r)
                lineTo(right, top + bracketLen)
            },
            color = bracketColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
        // Bottom-Left
        drawPath(
            path = Path().apply {
                moveTo(left, bottom - bracketLen)
                lineTo(left, bottom - r)
                quadraticTo(left, bottom, left + r, bottom)
                lineTo(left + bracketLen, bottom)
            },
            color = bracketColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
        // Bottom-Right
        drawPath(
            path = Path().apply {
                moveTo(right - bracketLen, bottom)
                lineTo(right - r, bottom)
                quadraticTo(right, bottom, right, bottom - r)
                lineTo(right, bottom - bracketLen)
            },
            color = bracketColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )

        // Subtle center crosshair dot
        if (!isPaused) {
            drawCircle(
                color = accentColor.copy(alpha = 0.85f),
                radius = 3.dp.toPx(),
                center = Offset(left + boxSize / 2f, top + boxSize / 2f)
            )
        }

        // Tap-to-focus crisp ring
        if (focusPoint != null && focusScale > 0.05f) {
            drawCircle(
                color = accentColor,
                radius = 28.dp.toPx() * focusScale,
                center = focusPoint,
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}
