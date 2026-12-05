@file:Suppress("MatchingDeclarationName") // The templates are the file's point; the enum only selects a face.

package com.facetlauncher.app.ui.home.clock

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.facetlauncher.app.ui.components.HomeText
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.sin

internal enum class AnalogFaceStyle { HAIRLINE, BARS, NUMERALS }

private val FaceSize = 132.dp

/** The face, then the date and accessory row, like every other template — with no digits, so the time is announced through [semantics]. */
@Composable
internal fun ClockTemplateData.AnalogTemplate(style: AnalogFaceStyle, modifier: Modifier = Modifier) {
    val spoken = now.format(timeFormatter(use24HourTime, locale))
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = horizontalAlignment) {
        AnalogFace(
            style = style,
            hourDegrees = ((now.hour % 12) * 60 + now.minute) / 2f,
            minuteDegrees = now.minute * 6f,
            ink = textColor,
            accent = accentColor,
            family = family,
            modifier = Modifier.size(FaceSize).semantics { contentDescription = spoken },
        )
        TemplateDateText(now.format(dateFormatter(locale, dateStyle)), family, mutedTextColor)
        ClockAccessoryRow(nextAlarmText, batteryPercent, isCharging, family, mutedTextColor, fontSize = 19.sp)
    }
}

@Composable
private fun AnalogFace(
    style: AnalogFaceStyle,
    hourDegrees: Float,
    minuteDegrees: Float,
    ink: Color,
    accent: Color,
    family: FontFamily,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val radius = size.minDimension / 2f - 2.dp.toPx()
        when (style) {
            AnalogFaceStyle.HAIRLINE -> {
                drawCircle(ink.copy(alpha = 0.55f), radius, style = Stroke(1.dp.toPx()))
                drawCircle(ink, 2.dp.toPx(), center.pointAt(0f, radius - 7.dp.toPx()))
                hand(hourDegrees, radius * 0.5f, ink, 1.6.dp.toPx())
                hand(minuteDegrees, radius * 0.78f, ink, 1.2.dp.toPx())
                drawCircle(accent, 3.dp.toPx(), center)
            }
            AnalogFaceStyle.BARS -> {
                for (hour in 0 until 12) {
                    val major = hour % 3 == 0
                    tick(hour * 30f, radius * if (major) 0.78f else 0.88f, radius, ink, (if (major) 2.4f else 1.3f).dp.toPx())
                }
                hand(hourDegrees, radius * 0.5f, ink, 4.5.dp.toPx())
                hand(minuteDegrees, radius * 0.76f, accent, 3.2.dp.toPx())
                drawCircle(ink, 4.dp.toPx(), center)
            }
            AnalogFaceStyle.NUMERALS -> {
                val numeralStyle = TextStyle(fontFamily = family, fontWeight = FontWeight.Light, fontSize = 17.sp)
                listOf(0f to "12", 90f to "3", 180f to "6", 270f to "9").forEach { (degrees, label) ->
                    val laid = measurer.measure(label, numeralStyle)
                    val at = center.pointAt(degrees, radius - 11.dp.toPx())
                    drawText(laid, if (degrees == 0f) accent else ink, Offset(at.x - laid.size.width / 2f, at.y - laid.size.height / 2f))
                }
                for (hour in 0 until 12) if (hour % 3 != 0) tick(hour * 30f, radius * 0.92f, radius, ink, 1.dp.toPx())
                hand(hourDegrees, radius * 0.46f, ink, 2.2.dp.toPx())
                hand(minuteDegrees, radius * 0.7f, ink, 1.5.dp.toPx())
                drawCircle(accent, 2.6.dp.toPx(), center)
            }
        }
    }
}

private fun Offset.pointAt(degrees: Float, length: Float): Offset {
    val radians = Math.toRadians(degrees.toDouble())
    return Offset(x + length * sin(radians).toFloat(), y - length * cos(radians).toFloat())
}

/** A line with a soft dark underlay so thin strokes stay readable on a light wallpaper. */
private fun DrawScope.stroke(from: Offset, to: Offset, color: Color, width: Float) {
    val lift = Offset(0f, 1.dp.toPx())
    drawLine(Color.Black.copy(alpha = 0.28f), from + lift, to + lift, width + 0.8.dp.toPx(), StrokeCap.Round)
    drawLine(color, from, to, width, StrokeCap.Round)
}

private fun DrawScope.hand(degrees: Float, length: Float, color: Color, width: Float) = stroke(center, center.pointAt(degrees, length), color, width)

private fun DrawScope.tick(degrees: Float, from: Float, to: Float, color: Color, width: Float) =
    stroke(center.pointAt(degrees, from), center.pointAt(degrees, to), color, width)

private val CardDark = Color(0xFF14161A)
private val CardLight = Color(0xFFF4F4F2)
private const val CARD_ALPHA = 0.88f

/** The card is the tone that contrasts most with the digits, so light text sits on a dark card and dark text on a light one. */
internal fun flipCardColor(digits: Color): Color {
    val digitLuminance = digits.copy(alpha = 1f).luminance()
    val onDark = (digitLuminance + 0.05f) / (CardDark.luminance() + 0.05f)
    val onLight = (CardLight.luminance() + 0.05f) / (digitLuminance + 0.05f)
    return (if (onDark >= onLight) CardDark else CardLight).copy(alpha = CARD_ALPHA)
}

private val CardWidth = 94.dp
private val CardHeight = 110.dp
private val HingeGap = 2.dp
private const val FLIP_MILLIS = 400

/** Hour and minute cards with a see-through gap at the hinge; a digit that changes folds down. */
@Composable
internal fun ClockTemplateData.FlipCardsTemplate(modifier: Modifier = Modifier) {
    val hours = now.format(DateTimeFormatter.ofPattern(if (use24HourTime) "HH" else "h", locale))
    val minutes = now.format(DateTimeFormatter.ofPattern("mm", locale))
    val card = flipCardColor(textColor)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = horizontalAlignment) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FlipCard(hours, card, textColor, family)
            FlipCard(minutes, card, textColor, family)
            if (meridiem != null) MeridiemText(meridiem, family, textColor, Modifier.padding(start = 2.dp, bottom = 6.dp))
        }
        TemplateDateText(now.format(dateFormatter(locale, dateStyle)), family, mutedTextColor)
        ClockAccessoryRow(nextAlarmText, batteryPercent, isCharging, family, mutedTextColor, fontSize = 19.sp)
    }
}

@Composable
private fun FlipCard(value: String, card: Color, digits: Color, family: FontFamily) {
    var old by remember { mutableStateOf(value) }
    var started by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(value) {
        if (value != old) {
            progress.snapTo(0f)
            started = true
            progress.animateTo(1f, tween(FLIP_MILLIS))
        }
        old = value
        started = false
    }
    val flipping = old != value
    // Until the effect starts, show the flip's first frame rather than the finished one.
    val p = if (started) progress.value else 0f
    val cameraDistance = 12f * LocalDensity.current.density
    Box(Modifier.size(CardWidth, CardHeight).semantics { text = AnnotatedString(value) }) {
        CardHalf(value, top = true, card, digits, family, Modifier.align(Alignment.TopCenter))
        CardHalf(if (flipping) old else value, top = false, card, digits, family, Modifier.align(Alignment.BottomCenter))
        if (flipping && p < 0.5f) {
            CardHalf(
                old, top = true, card, digits, family,
                Modifier.align(Alignment.TopCenter).graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    rotationX = 180f * p
                    this.cameraDistance = cameraDistance
                },
            )
        } else if (flipping) {
            CardHalf(
                value, top = false, card, digits, family,
                Modifier.align(Alignment.BottomCenter).graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    rotationX = 180f * (p - 1f)
                    this.cameraDistance = cameraDistance
                },
            )
        }
    }
}

/** One half of a card: the whole digit, centered on the card, clipped to this half. */
@Composable
private fun CardHalf(text: String, top: Boolean, card: Color, digits: Color, family: FontFamily, modifier: Modifier = Modifier) {
    val half = (CardHeight - HingeGap) / 2
    val corner = 12.dp
    val shape = if (top) RoundedCornerShape(topStart = corner, topEnd = corner) else RoundedCornerShape(bottomStart = corner, bottomEnd = corner)
    Box(modifier.size(CardWidth, half).clip(shape).background(card).clearAndSetSemantics {}) {
        Box(
            Modifier.requiredSize(CardWidth, CardHeight).offset(y = (CardHeight - half) / 2 - if (top) 0.dp else half + HingeGap),
            contentAlignment = Alignment.Center,
        ) {
            HomeText(
                text = text,
                style = TextStyle(fontFamily = family, fontWeight = FontWeight.Light, fontSize = 62.sp),
                color = digits,
            )
        }
    }
}
