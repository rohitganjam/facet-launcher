package com.facetlauncher.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.facetlauncher.app.ui.theme.DarkContent
import com.facetlauncher.app.ui.theme.LightContent
import com.facetlauncher.app.ui.theme.LocalIsDarkTheme

/** Whether light content reads better than dark at the top (headers), middle (lists) and bottom (bars) of a frosted picture. */
@Immutable
data class BackdropTones(val topIsDark: Boolean, val middleIsDark: Boolean, val bottomIsDark: Boolean)

/** The tones behind the panel being drawn; `null` without a frosted wallpaper, where the theme decides. */
val LocalBackdropTones = compositionLocalOf<BackdropTones?> { null }

enum class BackdropEdge { TOP, MIDDLE, BOTTOM }

/** [content] sits at [edge] of a panel: its theme colours ([com.facetlauncher.app.ui.theme.Ink] and the like) follow the wallpaper there. */
@Composable
fun OnWallpaper(edge: BackdropEdge, content: @Composable () -> Unit) {
    val tones = LocalBackdropTones.current
    val dark = when {
        tones == null -> LocalIsDarkTheme.current
        edge == BackdropEdge.TOP -> tones.topIsDark
        edge == BackdropEdge.MIDDLE -> tones.middleIsDark
        else -> tones.bottomIsDark
    }
    CompositionLocalProvider(LocalIsDarkTheme provides dark, content = content)
}

/** The parts of the picture's height the headers, the list and the bottom bar cover. */
private val TOP_BAND = 0.04f..0.14f
private val MIDDLE_BAND = 0.18f..0.80f
private val BOTTOM_BAND = 0.82f..0.96f
private const val SAMPLE_STEP = 2
private const val CONTRAST_OFFSET = 0.05f

/** The tones of a [width] by [height] frosted picture once [wash] is laid over it, its alpha running from [topAlpha] to [bottomAlpha]. */
internal fun backdropTones(pixels: IntArray, width: Int, height: Int, wash: Color, topAlpha: Float, bottomAlpha: Float): BackdropTones {
    fun isDark(band: ClosedFloatingPointRange<Float>): Boolean {
        var total = 0f
        var count = 0
        val last = (band.endInclusive * height).toInt().coerceIn(0, height - 1)
        for (y in (band.start * height).toInt().coerceIn(0, last)..last step SAMPLE_STEP) {
            val over = wash.copy(alpha = topAlpha + (bottomAlpha - topAlpha) * y / height)
            for (x in 0 until width step SAMPLE_STEP) {
                total += over.compositeOver(Color(pixels[y * width + x])).luminance()
                count++
            }
        }
        return lightContentReadsBetter(total / count)
    }
    return BackdropTones(topIsDark = isDark(TOP_BAND), middleIsDark = isDark(MIDDLE_BAND), bottomIsDark = isDark(BOTTOM_BAND))
}

/** The brightness grid of a [width] by [height] frosted picture once [wash] is laid over it, as [backdropTones] sees it. */
internal fun washedLuma(pixels: IntArray, width: Int, height: Int, wash: Color, topAlpha: Float, bottomAlpha: Float): WallpaperLuma {
    val columns = (width / SAMPLE_STEP).coerceAtLeast(1)
    val rows = (height / SAMPLE_STEP).coerceAtLeast(1)
    val washed = IntArray(columns * rows) {
        val x = (it % columns) * width / columns
        val y = (it / columns) * height / rows
        wash.copy(alpha = topAlpha + (bottomAlpha - topAlpha) * y / height).compositeOver(Color(pixels[y * width + x])).toArgb()
    }
    return WallpaperLuma.of(washed, columns, rows)
}

/** WCAG contrast against a background of [luminance]. */
internal fun lightContentReadsBetter(luminance: Float): Boolean =
    (LightContent.luminance() + CONTRAST_OFFSET) / (luminance + CONTRAST_OFFSET) > (luminance + CONTRAST_OFFSET) / (DarkContent.luminance() + CONTRAST_OFFSET)
