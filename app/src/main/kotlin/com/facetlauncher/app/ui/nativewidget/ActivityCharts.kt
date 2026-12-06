package com.facetlauncher.app.ui.nativewidget

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.Hairline
import com.facetlauncher.app.ui.theme.Muted
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** The steps ring and bars; water is [WaterColor]. */
internal val StepsColor = Color(0xFFE5484D)
internal val WaterColor = Color(0xFF3B82F6)

private const val HOURS = 24

/** Two concentric rings: [outer] in [outerColor] around [inner] in [innerColor], each a 0..1 progress. */
@Composable
internal fun DualRings(outer: Float, inner: Float, outerColor: Color, innerColor: Color, diameter: Dp, modifier: Modifier = Modifier) {
    val track = Hairline
    Canvas(modifier.size(diameter).clearAndSetSemantics { }) {
        val stroke = size.width * RING_STROKE
        drawRing(track, outerColor, outer, stroke, 0f)
        drawRing(track, innerColor, inner, stroke, stroke * 1.55f)
    }
}

private const val RING_STROKE = 0.1f

private fun DrawScope.drawRing(track: Color, color: Color, progress: Float, stroke: Float, inset: Float) {
    val topLeft = Offset(stroke / 2 + inset, stroke / 2 + inset)
    val arc = Size(size.width - stroke - inset * 2, size.height - stroke - inset * 2)
    drawArc(track, 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
    if (progress > 0f) drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
}

/** A droplet outline in a [size] square from (0,0). */
private fun dropPath(size: Float): Path = Path().apply {
    moveTo(size * 0.5f, size * 0.06f)
    cubicTo(size * 0.5f, size * 0.06f, size * 0.12f, size * 0.46f, size * 0.12f, size * 0.64f)
    cubicTo(size * 0.12f, size * 0.86f, size * 0.28f, size * 0.96f, size * 0.5f, size * 0.96f)
    cubicTo(size * 0.72f, size * 0.96f, size * 0.88f, size * 0.86f, size * 0.88f, size * 0.64f)
    cubicTo(size * 0.88f, size * 0.46f, size * 0.5f, size * 0.06f, size * 0.5f, size * 0.06f)
    close()
}

/** A glass that fills from the bottom to [fraction]. */
@Composable
internal fun WaterGlass(fraction: Float, modifier: Modifier = Modifier, color: Color = WaterColor) {
    val outline = Muted
    Canvas(modifier.clearAndSetSemantics { }) {
        val w = size.width
        val h = size.height
        val glass = Path().apply {
            moveTo(w * 0.14f, h * 0.04f)
            lineTo(w * 0.86f, h * 0.04f)
            lineTo(w * 0.76f, h * 0.96f)
            lineTo(w * 0.24f, h * 0.96f)
            close()
        }
        val top = h * 0.96f - (h * 0.92f) * fraction.coerceIn(0f, 1f)
        clipPath(glass) {
            drawRect(color.copy(alpha = 0.85f), Offset(0f, top), Size(w, h - top))
        }
        drawPath(glass, outline, style = Stroke(w * 0.07f, join = StrokeJoin.Round))
    }
}

private val DROP_GAP = 2.dp

/** The height [goal] droplets of [dropSize] take when wrapped to [width], or `null` when not even one fits across it. */
internal fun dropletBlockHeight(goal: Int, dropSize: Dp, width: Dp): Dp? {
    val perLine = ((width + DROP_GAP) / (dropSize + DROP_GAP)).toInt()
    if (perLine < 1) return null
    val lines = (goal + perLine - 1) / perLine
    return dropSize * lines + DROP_GAP * (lines - 1)
}

/** One droplet per goal glass, the first [filled] solid; wraps onto further lines when they don't fit the width. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DropletRow(filled: Int, goal: Int, dropSize: Dp, modifier: Modifier = Modifier, color: Color = WaterColor) {
    val track = Hairline
    FlowRow(modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(DROP_GAP), verticalArrangement = Arrangement.spacedBy(DROP_GAP)) {
        repeat(goal) { index ->
            Canvas(Modifier.size(dropSize)) {
                val path = dropPath(size.width)
                if (index < filled) drawPath(path, color) else drawPath(path, track, style = Stroke(size.width * 0.1f, join = StrokeJoin.Round))
            }
        }
    }
}

/** 24 thin bars, one per hour, scaled to [max]; [description] is spoken for the whole strip. */
@Composable
internal fun HourStrip(values: ImmutableList<Int>, max: Int, color: Color, description: String, modifier: Modifier = Modifier) {
    val track = Hairline
    Canvas(modifier.semantics { contentDescription = description }) {
        val slot = size.width / HOURS
        val bar = slot * 0.62f
        val top = max.coerceAtLeast(1).toFloat()
        for (hour in 0 until HOURS) {
            val value = values.getOrElse(hour) { 0 }
            val height = (size.height * (value / top)).coerceIn(if (value > 0) 2.dp.toPx() else 0f, size.height)
            val x = hour * slot + (slot - bar) / 2
            drawRoundRect(track, Offset(x, size.height - 2.dp.toPx()), Size(bar, 2.dp.toPx()), CornerRadius(bar / 2))
            if (height > 0f) drawRoundRect(color, Offset(x, size.height - height), Size(bar, height), CornerRadius(bar / 2))
        }
    }
}

/** 12a 6a 12p 6p under a strip: the four labels spread over its width. */
@Composable
internal fun HourLabels(modifier: Modifier = Modifier) {
    val labels = persistentListOf(
        stringResource(R.string.native_widget_hour_midnight),
        stringResource(R.string.native_widget_hour_six),
        stringResource(R.string.native_widget_hour_noon),
        stringResource(R.string.native_widget_hour_eighteen),
    )
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        labels.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1) }
    }
}

/**
 * Hourly bars with a vertical axis on each side that is used: [barLabels] (top to bottom) on the right for the bars,
 * and, when [line] is given, [lineLabels] on the left for the running total drawn over them against a dashed [goalFraction].
 */
@Composable
internal fun HourChart(
    bars: ImmutableList<Int>,
    barMax: Int,
    barColor: Color,
    barLabels: ImmutableList<String>,
    description: String,
    modifier: Modifier = Modifier,
    line: ImmutableList<Int>? = null,
    lineMax: Int = 1,
    lineLabels: ImmutableList<String> = persistentListOf(),
    goalFraction: Float? = null,
    lineColor: Color = Accent,
    height: Dp = 130.dp,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (line != null) AxisLabels(lineLabels, TextAlign.End)
            ChartCanvas(bars, barMax, barColor, line, lineMax, goalFraction, lineColor, description, Modifier.weight(1f).fillMaxHeight())
            AxisLabels(barLabels, TextAlign.Start)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (line != null) Box(Modifier.width(AXIS_WIDTH))
            HourLabels(Modifier.weight(1f))
            Box(Modifier.width(AXIS_WIDTH))
        }
    }
}

private val AXIS_WIDTH = 30.dp

@Composable
private fun AxisLabels(labels: ImmutableList<String>, align: TextAlign) {
    Column(Modifier.width(AXIS_WIDTH).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
        labels.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1, textAlign = align, modifier = Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun ChartCanvas(
    bars: ImmutableList<Int>,
    barMax: Int,
    barColor: Color,
    line: ImmutableList<Int>?,
    lineMax: Int,
    goalFraction: Float?,
    lineColor: Color,
    description: String,
    modifier: Modifier = Modifier,
) {
    val grid = Hairline
    Canvas(modifier.semantics { contentDescription = description }) {
        val slot = size.width / HOURS
        val bar = slot * 0.62f
        val top = barMax.coerceAtLeast(1).toFloat()
        listOf(0f, 0.5f, 1f).forEach { drawLine(grid, Offset(0f, size.height * it), Offset(size.width, size.height * it), 1.dp.toPx()) }
        for (hour in 0 until HOURS) {
            val value = bars.getOrElse(hour) { 0 }
            if (value > 0) {
                val h = (size.height * (value / top)).coerceIn(2.dp.toPx(), size.height)
                drawRoundRect(barColor, Offset(hour * slot + (slot - bar) / 2, size.height - h), Size(bar, h), CornerRadius(bar / 2))
            }
        }
        if (line != null) drawRunningTotal(line, lineMax, lineColor, goalFraction, slot)
    }
}

private fun DrawScope.drawRunningTotal(line: ImmutableList<Int>, lineMax: Int, color: Color, goalFraction: Float?, slot: Float) {
    goalFraction?.let {
        val y = size.height * (1f - it.coerceIn(0f, 1f))
        drawLine(color.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
    }
    val path = Path()
    var total = 0
    line.take(HOURS).forEachIndexed { hour, value ->
        total += value
        val point = Offset(hour * slot + slot / 2, size.height * (1f - total / lineMax.coerceAtLeast(1).toFloat()))
        if (hour == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
    }
    drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** [value] rounded up to a multiple of [step], and never below [min]. */
internal fun niceCeil(value: Int, step: Int, min: Int): Int = maxOf(min, ((value + step - 1) / step) * step)

/** Whole thousands as "4k"; below one thousand the plain number. */
internal fun axisCount(value: Int): String = if (value >= 1_000 && value % 1_000 == 0) "${value / 1_000}k" else value.toString()
