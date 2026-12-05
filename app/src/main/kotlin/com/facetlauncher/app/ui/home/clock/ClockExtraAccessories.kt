package com.facetlauncher.app.ui.home.clock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.facetlauncher.app.ui.components.HomeText
import com.facetlauncher.app.ui.nativewidget.longPressFallback
import com.facetlauncher.app.ui.theme.homeIconShadow
import com.facetlauncher.app.ui.theme.homeTextShadow

/** The activity items of the accessory row, after the weather. */
enum class ClockExtraKind { STEPS, SCREEN_TIME, UNLOCKS, WATER }

/** One activity item: its [text] ("6.2k"), the whole spoken [contentDescription], and what a tap does ([onClick] `null` is not tappable). */
@Immutable
data class ClockExtraAccessory(
    val kind: ClockExtraKind,
    val text: String,
    val contentDescription: String,
    val onClick: (() -> Unit)? = null,
)

/** The activity items the clock shows; a local for the same reason as [LocalClockWeather]. */
@Suppress("CompositionLocalAllowlist") // Read by every template's accessory row; threading it as a parameter would touch all of them.
internal val LocalClockExtraAccessories = compositionLocalOf<List<ClockExtraAccessory>> { emptyList() }

/**
 * The activity items, after the weather, for the places that lay the accessories out one by one. Each item takes [modifier]
 * (a pill or cell around it); items of a plain row are separated by a dot, as the row's own items are.
 */
@Composable
internal fun ExtraAccessoriesContent(
    color: Color,
    family: FontFamily,
    leadingDot: Boolean,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    fontWeight: FontWeight = FontWeight.Medium,
    iconAtEnd: Boolean = false,
) {
    val plain = modifier == Modifier
    LocalClockExtraAccessories.current.forEachIndexed { index, extra ->
        if (plain && (index > 0 || leadingDot)) AccessoryDot(family, fontWeight, fontSize, color)
        val tap = extra.onClick
        IconAndText(
            modifier = modifier
                .longPressFallback(LocalAccessoryLongPress.current)
                .let { if (tap != null) it.clickable(role = Role.Button, onClick = tap) else it }
                .semantics(mergeDescendants = true) {
                    contentDescription = extra.contentDescription
                    if (tap != null) role = Role.Button
                },
            iconAtEnd = iconAtEnd,
            icon = { ExtraIcon(extra.kind, color, Modifier.size(ClockAccessoryIconSize).homeIconShadow(color).clearAndSetSemantics { }) },
            text = {
                HomeText(
                    text = extra.text,
                    style = TextStyle(fontFamily = family, fontWeight = fontWeight, fontSize = fontSize, shadow = homeTextShadow()),
                    color = color,
                    softWrap = false,
                    modifier = Modifier.clearAndSetSemantics { },
                )
            },
        )
    }
}

/** The glyph of an activity item, drawn on a 12-unit grid like the alarm clock. */
@Composable
fun ExtraIcon(kind: ClockExtraKind, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val unit = size.width / 12f
        val stroke = Stroke(width = 1.2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (kind) {
            ClockExtraKind.STEPS -> steps(tint, unit, stroke)
            ClockExtraKind.SCREEN_TIME -> hourglass(tint, unit, stroke)
            ClockExtraKind.UNLOCKS -> unlock(tint, unit, stroke)
            ClockExtraKind.WATER -> drop(tint, unit, stroke)
        }
    }
}

private fun DrawScope.steps(tint: Color, unit: Float, stroke: Stroke) {
    drawOval(tint, Offset(1.6f * unit, 2.2f * unit), androidx.compose.ui.geometry.Size(3.4f * unit, 5.2f * unit), style = stroke)
    drawOval(tint, Offset(7f * unit, 4.4f * unit), androidx.compose.ui.geometry.Size(3.4f * unit, 5.2f * unit), style = stroke)
    drawCircle(tint, 0.7f * unit, Offset(3.3f * unit, 9.6f * unit))
    drawCircle(tint, 0.7f * unit, Offset(8.7f * unit, 2.6f * unit))
}

private fun DrawScope.hourglass(tint: Color, unit: Float, stroke: Stroke) {
    val path = Path().apply {
        moveTo(2.6f * unit, 1.4f * unit); lineTo(9.4f * unit, 1.4f * unit); lineTo(9.4f * unit, 3f * unit)
        lineTo(6f * unit, 6f * unit); lineTo(9.4f * unit, 9f * unit); lineTo(9.4f * unit, 10.6f * unit)
        lineTo(2.6f * unit, 10.6f * unit); lineTo(2.6f * unit, 9f * unit); lineTo(6f * unit, 6f * unit)
        lineTo(2.6f * unit, 3f * unit); close()
    }
    drawPath(path, tint, style = stroke)
}

private fun DrawScope.unlock(tint: Color, unit: Float, stroke: Stroke) {
    drawRoundRect(tint, Offset(2f * unit, 5.4f * unit), androidx.compose.ui.geometry.Size(8f * unit, 5.6f * unit), androidx.compose.ui.geometry.CornerRadius(1.4f * unit), style = stroke)
    val shackle = Path().apply {
        moveTo(4f * unit, 5.4f * unit); lineTo(4f * unit, 3.6f * unit)
        cubicTo(4f * unit, 0.9f * unit, 8.6f * unit, 0.9f * unit, 8.6f * unit, 3.6f * unit); lineTo(8.6f * unit, 4f * unit)
    }
    drawPath(shackle, tint, style = stroke)
}

private fun DrawScope.drop(tint: Color, unit: Float, stroke: Stroke) {
    val path = Path().apply {
        moveTo(6f * unit, 1.2f * unit)
        cubicTo(6f * unit, 1.2f * unit, 2.2f * unit, 5.4f * unit, 2.2f * unit, 7.4f * unit)
        cubicTo(2.2f * unit, 9.6f * unit, 3.8f * unit, 10.8f * unit, 6f * unit, 10.8f * unit)
        cubicTo(8.2f * unit, 10.8f * unit, 9.8f * unit, 9.6f * unit, 9.8f * unit, 7.4f * unit)
        cubicTo(9.8f * unit, 5.4f * unit, 6f * unit, 1.2f * unit, 6f * unit, 1.2f * unit)
        close()
    }
    drawPath(path, tint, style = stroke)
}
