package com.facetlauncher.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.ui.theme.Accent
import kotlinx.collections.immutable.ImmutableList

/** How far outside a box the resize outline and its corner arcs are drawn. */
private val OUTLINE_OUTSET = 2.dp
private val OUTLINE_WIDTH = 1.5.dp
private val ARC_WIDTH = 6.dp

/** Extra width of the surface-coloured edge under an arc, so it stays visible on an accent-like wallpaper. */
private val ARC_HALO = 2.dp

/** The inner line on the corner being pulled: how far each side runs (long enough to show past a fingertip) and how it looks. */
private val CUE_LENGTH = 32.dp
private val CUE_INSET = 6.dp
private val CUE_RADIUS = 12.dp
private val CUE_WIDTH = 3.dp
private const val CUE_ALPHA = 0.6f

/** A corner of a box being resized, with where its quarter arc starts. */
internal enum class BoxCorner(val isStart: Boolean, val isTop: Boolean, val arcStartAngle: Float) {
    TOP_START(isStart = true, isTop = true, arcStartAngle = 180f),
    TOP_END(isStart = false, isTop = true, arcStartAngle = 270f),
    BOTTOM_END(isStart = false, isTop = false, arcStartAngle = 0f),
    BOTTOM_START(isStart = true, isTop = false, arcStartAngle = 90f),
}

/** The rounded outline around a box being resized (or whose menu is open). */
@Composable
internal fun Modifier.resizeOutline(): Modifier {
    val color = Accent
    val shape = MaterialTheme.shapes.large
    return drawWithContent {
        drawContent()
        val outset = OUTLINE_OUTSET.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(-outset, -outset),
            size = Size(size.width + outset * 2, size.height + outset * 2),
            cornerRadius = CornerRadius(shape.topStart.toPx(size, this)),
            style = Stroke(OUTLINE_WIDTH.toPx()),
        )
    }
}

/**
 * The thick arcs that mark which corners of a [resizeOutline] can be dragged. The [dragged] one also gets a thinner line
 * just inside it.
 */
@Composable
internal fun Modifier.resizeCornerArcs(corners: ImmutableList<BoxCorner>, dragged: BoxCorner? = null): Modifier {
    val color = Accent
    val haloColor = MaterialTheme.colorScheme.surface
    val shape = MaterialTheme.shapes.large
    return drawWithContent {
        drawContent()
        val radius = shape.topStart.toPx(size, this)
        corners.forEach { corner ->
            val point = Offset(if (corner.isStart) 0f else size.width, if (corner.isTop) 0f else size.height)
            drawCornerArc(corner, point, radius, ARC_WIDTH.toPx(), color, haloColor)
        }
        if (dragged != null) drawDragCue(dragged, color.copy(alpha = CUE_ALPHA))
    }
}

/** A line following [corner] from inside the box, never running past the middle of either side. */
private fun DrawScope.drawDragCue(corner: BoxCorner, color: Color) {
    val inset = CUE_INSET.toPx()
    val endX = minOf(CUE_LENGTH.toPx(), size.width / 2)
    val endY = minOf(CUE_LENGTH.toPx(), size.height / 2)
    val radius = minOf(CUE_RADIUS.toPx(), endX - inset, endY - inset).coerceAtLeast(0f)
    // Drawn as the top-start corner, then mirrored onto the others.
    fun x(value: Float) = if (corner.isStart) value else size.width - value
    fun y(value: Float) = if (corner.isTop) value else size.height - value
    val path = Path().apply {
        moveTo(x(inset), y(endY))
        lineTo(x(inset), y(inset + radius))
        quadraticTo(x(inset), y(inset), x(inset + radius), y(inset))
        lineTo(x(endX), y(inset))
    }
    drawPath(path, color, style = Stroke(CUE_WIDTH.toPx(), cap = StrokeCap.Round))
}

/** One corner's arc, over the outline of a box whose own corner is at [point]. */
private fun DrawScope.drawCornerArc(corner: BoxCorner, point: Offset, radius: Float, width: Float, color: Color, haloColor: Color) {
    // The centre of the outline's rounded corner.
    val inward = radius - OUTLINE_OUTSET.toPx()
    val center = point + Offset(if (corner.isStart) inward else -inward, if (corner.isTop) inward else -inward)
    fun arc(arcColor: Color, arcWidth: Float) = drawArc(
        color = arcColor,
        startAngle = corner.arcStartAngle,
        sweepAngle = 90f,
        useCenter = false,
        topLeft = center - Offset(radius, radius),
        size = Size(radius * 2, radius * 2),
        style = Stroke(arcWidth, cap = StrokeCap.Round),
    )
    arc(haloColor, width + ARC_HALO.toPx())
    arc(color, width)
}
