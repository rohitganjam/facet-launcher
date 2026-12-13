package com.facetlauncher.app.ui.components

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** The brightness of the sharp wallpaper copy on a coarse grid, to judge what sits behind any part of the screen. */
@Immutable
class WallpaperLuma private constructor(private val width: Int, private val height: Int, private val pixels: IntArray) {
    private val values = FloatArray(pixels.size) { Color(pixels[it]).luminance() }

    // Answers live as long as this grid, so a new wallpaper starts afresh; a new glass setting is a new tint, and so a new key.
    private val verdicts = ConcurrentHashMap<Area, Boolean>()
    private data class Area(val columns: IntRange, val rows: IntRange, val tint: GlassTint?)

    /** How many areas have been worked out rather than remembered. */
    internal val judgedAreas get() = verdicts.size

    /**
     * Whether light content reads better over the given part of the screen, in fractions of its size. A part wholly off to one side (a page
     * waiting to slide in) is judged across the full width; `null` when it is off the top or bottom. A [tint] is the panel between the
     * content and the wallpaper.
     */
    fun isDark(left: Float, top: Float, right: Float, bottom: Float, tint: GlassTint? = null): Boolean? {
        if (bottom <= 0f || top >= 1f) return null
        val onScreen = right > 0f && left < 1f
        val columns = cells(if (onScreen) left else 0f, if (onScreen) right else 1f, width)
        val rows = cells(top, bottom, height)
        return verdicts.getOrPut(Area(columns, rows, tint)) { judge(columns, rows, tint) }
    }

    private fun judge(columns: IntRange, rows: IntRange, tint: GlassTint?): Boolean {
        var total = 0f
        for (y in rows) for (x in columns) {
            val index = y * width + x
            total += if (tint == null) values[index] else tint.luminanceOver(Color(pixels[index]))
        }
        return lightContentReadsBetter(total / (rows.count() * columns.count()))
    }

    /** [isDark] for the strip the status bar covers. */
    fun behindStatusBarIsDark(tint: GlassTint? = null): Boolean? = isDark(0f, 0f, 1f, BAR_STRIP, tint)

    /** [isDark] for the strip the navigation bar covers. */
    fun behindNavigationBarIsDark(tint: GlassTint? = null): Boolean? = isDark(0f, 1f - BAR_STRIP, 1f, 1f, tint)

    private fun cells(from: Float, to: Float, count: Int): IntRange {
        val first = floor(from * count).toInt().coerceIn(0, count - 1)
        return first..(ceil(to * count).toInt() - 1).coerceIn(first, count - 1)
    }

    private fun GlassTint.luminanceOver(behind: Color): Float {
        fun lifted(channel: Float) = (channel + brightness).coerceIn(0f, 1f)
        return wash.compositeOver(Color(lifted(behind.red), lifted(behind.green), lifted(behind.blue))).luminance()
    }

    companion object {
        fun of(pixels: IntArray, width: Int, height: Int) = WallpaperLuma(width, height, pixels.copyOf())
    }
}

/** The brightness grid of the frosted picture a full-screen panel draws, its wash included; `null` outside one. */
val LocalFrostLuma = staticCompositionLocalOf<WallpaperLuma?> { null }

/** `null` where there is no usable wallpaper copy. */
val LocalWallpaperLuma = staticCompositionLocalOf<WallpaperLuma?> { null }

/** How much of the screen's height a system bar covers, near enough. */
private const val BAR_STRIP = 0.04f

/** The long side of the grid: fine enough to tell a clock's patch of sky from the ground, small enough to cost nothing. */
private const val LUMA_LONG_SIDE = 80

/** [copy]'s brightness grid, made off the main thread; `null` until ready. */
@Composable
internal fun rememberWallpaperLuma(copy: Bitmap?): WallpaperLuma? {
    val luma by produceState<WallpaperLuma?>(initialValue = null, copy) {
        value = copy?.let {
            withContext(Dispatchers.Default) {
                val soft = if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it
                val scale = LUMA_LONG_SIDE.toFloat() / maxOf(soft.width, soft.height)
                val width = (soft.width * scale).toInt().coerceAtLeast(1)
                val height = (soft.height * scale).toInt().coerceAtLeast(1)
                val small = Bitmap.createScaledBitmap(soft, width, height, true)
                WallpaperLuma.of(IntArray(width * height).also { out -> small.getPixels(out, 0, width, 0, 0, width, height) }, width, height)
            }
        }
    }
    return luma
}
