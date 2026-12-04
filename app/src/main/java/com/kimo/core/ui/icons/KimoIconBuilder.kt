package com.kimo.core.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Shared vector builder utilities for Kimo's internally authored 24x24dp SVG icon library.
 */
internal object KimoIconGeometry {
    const val VIEWPORT = 24f
    const val STROKE_REGULAR = 1.75f
    const val STROKE_BOLD = 2.2f

    fun build(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = "KimoIcon.$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = VIEWPORT,
        viewportHeight = VIEWPORT
    ).apply(block).build()

    fun ImageVector.Builder.stroke(
        width: Float = STROKE_REGULAR,
        block: PathBuilder.() -> Unit
    ) {
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block
        )
    }

    fun ImageVector.Builder.fill(
        block: PathBuilder.() -> Unit
    ) {
        path(
            fill = SolidColor(Color.White),
            pathFillType = PathFillType.EvenOdd,
            pathBuilder = block
        )
    }

    fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(
            horizontalEllipseRadius = r,
            verticalEllipseRadius = r,
            theta = 0f,
            isMoreThanHalf = true,
            isPositiveArc = false,
            x1 = cx - r,
            y1 = cy
        )
        arcTo(
            horizontalEllipseRadius = r,
            verticalEllipseRadius = r,
            theta = 0f,
            isMoreThanHalf = true,
            isPositiveArc = false,
            x1 = cx + r,
            y1 = cy
        )
        close()
    }

    fun PathBuilder.roundRect(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float
    ) {
        val r = radius.coerceIn(0f, minOf((right - left) / 2f, (bottom - top) / 2f))
        moveTo(left + r, top)
        lineTo(right - r, top)
        quadTo(right, top, right, top + r)
        lineTo(right, bottom - r)
        quadTo(right, bottom, right - r, bottom)
        lineTo(left + r, bottom)
        quadTo(left, bottom, left, bottom - r)
        lineTo(left, top + r)
        quadTo(left, top, left + r, top)
        close()
    }
}
