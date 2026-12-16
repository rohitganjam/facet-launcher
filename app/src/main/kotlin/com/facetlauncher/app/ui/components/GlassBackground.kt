package com.facetlauncher.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.Immutable
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.data.model.GlassStyle
import com.facetlauncher.app.ui.theme.Hairline
import com.facetlauncher.app.ui.theme.DarkContent
import com.facetlauncher.app.ui.theme.LightContent
import com.facetlauncher.app.ui.theme.Surface
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls

private fun fill(top: Float, bottom: Float, color: Color = Color.White) =
    Brush.verticalGradient(listOf(color.copy(alpha = top), color.copy(alpha = bottom)))

private fun edge(top: Float, bottom: Float, color: Color = Color.White) = fill(top, bottom, color)

/** The diagonal edge of [GlassStyle.CLEAR_GLASS]: bright at the top left and bottom right, fading between. */
private val ClearGlassEdge = Brush.linearGradient(
    listOf(Color.White.copy(alpha = 0.75f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.35f)),
)

/** A panel's flat colour, its alpha running from [top] to [bottom]. */
private class Wash(val color: Color, val top: Float, val bottom: Float = top) {
    val brush: Brush = fill(top, bottom, color)

    /** The wash as one colour, for judging what reads on it. */
    val average: Color get() = color.copy(alpha = color.alpha * (top + bottom) / 2)
}

private val Smoke = Color(0xFF0A0C18)

private val FrostWash = Wash(Color.White, 0.22f, 0.10f)
private val DarkFrostWash = Wash(Smoke, 0.42f)
private val BrightWash = Wash(Color.White, 0.38f, 0.24f)
private val DimWash = Wash(Smoke, 0.50f, 0.34f)
private val ClearWash = Wash(Color.White, 0.07f, 0.05f)
private val DarkGlassWash = Wash(Smoke, 0.42f)

private fun accentWash(accent: Color) = Wash(accent, 0.38f, 0.18f)

/** What a panel does to the wallpaper behind it: lifts or lowers its brightness, then lays [wash] over it. */
@Immutable
data class GlassTint(val brightness: Float, val wash: Color)

/** The [GlassTint] of [style] as drawn over the wallpaper copy; `null` with no panel. */
@Composable
fun glassTint(style: GlassStyle): GlassTint? = glassTint(style, MaterialTheme.colorScheme.primary, Surface)

internal fun glassTint(style: GlassStyle, accent: Color, surface: Color): GlassTint? {
    fun sampled(look: BackdropLook, wash: Wash) = GlassTint(look.brightness, (look.wash ?: wash).average)
    return when (style) {
        GlassStyle.OFF -> null
        GlassStyle.FROST -> sampled(FrostLook, FrostWash)
        GlassStyle.DARK_FROST -> sampled(DarkFrostLook, DarkFrostWash)
        GlassStyle.BRIGHT -> sampled(BrightLook, BrightWash)
        GlassStyle.DIM -> sampled(DimLook, DimWash)
        GlassStyle.CLEAR_GLASS -> sampled(ClearLook, ClearWash)
        GlassStyle.DARK_GLASS -> sampled(DarkGlassLook, DarkGlassWash)
        GlassStyle.ACCENT -> sampled(AccentLook, accentWash(accent))
        GlassStyle.THEME -> GlassTint(0f, surface.copy(alpha = THEME_FILL_ALPHA))
        GlassStyle.SOLID_LIGHT -> GlassTint(0f, LightContent.copy(alpha = THEME_FILL_ALPHA))
        GlassStyle.SOLID_DARK -> GlassTint(0f, DarkContent.copy(alpha = THEME_FILL_ALPHA))
    }
}

/**
 * A frosted-glass panel behind the content, drawn per [style]. It tints rather than blurs, since Compose can't blur the
 * wallpaper behind the window. No-op for [GlassStyle.OFF].
 */
@Composable
fun Modifier.glassBackground(style: GlassStyle, shape: Shape = MaterialTheme.shapes.medium, sampleWallpaper: Boolean = false): Modifier {
    val accent = MaterialTheme.colorScheme.primary
    // Only a caller that opts in samples the wallpaper copy; the rest keep the tint.
    val backdrop = LocalWallpaperBackdrop.current.takeIf { sampleWallpaper }
    val backdropTint = LocalBackdropTint.current.takeIf { sampleWallpaper }
    // A frozen picture stands in for the live sampling, and only when there is none.
    val frozen = LocalFrozenGlass.current.takeIf { sampleWallpaper && backdrop == null && it?.style == style }
    val placed = remember { PlacedPanel() }
    return when (style) {
        GlassStyle.OFF -> this
        GlassStyle.FROST -> glassPanel(shape, FrostWash.brush, edge(0.35f, 0.08f), backdrop, FrostLook, backdropTint, frozen, placed)
        GlassStyle.DARK_FROST -> glassPanel(shape, DarkFrostWash.brush, edge(0.18f, 0.08f), backdrop, DarkFrostLook, backdropTint, frozen, placed)
        GlassStyle.BRIGHT -> glassPanel(shape, BrightWash.brush, edge(0.6f, 0.25f), backdrop, BrightLook, backdropTint, frozen, placed)
        GlassStyle.DIM -> glassPanel(shape, DimWash.brush, edge(0.30f, 0.12f), backdrop, DimLook, backdropTint, frozen, placed)
        GlassStyle.CLEAR_GLASS -> glassPanel(shape, ClearWash.brush, ClearGlassEdge, backdrop, ClearLook, backdropTint, frozen, placed)
        GlassStyle.DARK_GLASS -> glassPanel(shape, DarkGlassWash.brush, ClearGlassEdge, backdrop, DarkGlassLook, backdropTint, frozen, placed)
        GlassStyle.ACCENT -> glassPanel(shape, accentWash(accent).brush, edge(0.45f, 0.15f, accent), backdrop, AccentLook, backdropTint, frozen, placed)
        GlassStyle.THEME -> solidPanel(shape, Surface.copy(alpha = THEME_FILL_ALPHA), Hairline)
        GlassStyle.SOLID_LIGHT -> solidPanel(shape, LightContent.copy(alpha = THEME_FILL_ALPHA), LightContent.copy(alpha = THEME_FILL_ALPHA))
        GlassStyle.SOLID_DARK -> solidPanel(shape, DarkContent.copy(alpha = THEME_FILL_ALPHA), DarkContent.copy(alpha = THEME_FILL_ALPHA))
    }
}

/** How opaque the solid fills are: the widget backing before glass existed, so the wallpaper still shows through. */
private const val THEME_FILL_ALPHA = 0.6f

/**
 * A glass panel with [content] on top that can itself carry glass (an icon on a dock, a row's icon): the panel records its own glass into a
 * layer, and [content] blurs the wallpaper and that layer together, so a glass icon sits on the dock's frost rather than on the bare wallpaper.
 * The glass is a layer behind [content], not a modifier on it, so what it records never includes [content]. With no wallpaper copy, or for
 * [GlassStyle.OFF], it is the plain tint behind (or no panel), which already stacks.
 */
@Composable
fun GlassPanel(style: GlassStyle, shape: Shape, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val parent = LocalWallpaperBackdrop.current
    val layer = rememberLayerBackdrop()
    val nested = if (parent != null && style != GlassStyle.OFF) rememberCombinedBackdrop(parent, layer) else parent
    Box(modifier = modifier) {
        if (style != GlassStyle.OFF) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .then(if (parent != null) Modifier.layerBackdrop(layer) else Modifier)
                    .glassBackground(style, shape, sampleWallpaper = true),
            )
        }
        CompositionLocalProvider(LocalWallpaperBackdrop provides nested) { content() }
    }
}

private fun Modifier.solidPanel(shape: Shape, color: Color, edge: Color): Modifier = clip(shape).background(color).border(1.dp, edge, shape)

private fun Modifier.glassPanel(
    shape: Shape,
    fill: Brush,
    edge: Brush,
    backdrop: Backdrop?,
    look: BackdropLook,
    backdropTint: Color? = null,
    frozen: FrozenGlass? = null,
    placed: PlacedPanel? = null,
): Modifier =
    if (backdrop == null && frozen != null && placed != null) {
        clip(shape).drawFrozen(frozen, placed).background(look.wash?.brush ?: fill).border(1.dp, edge, shape)
    } else if (backdrop == null) {
        clip(shape).background(fill).border(1.dp, edge, shape)
    } else {
        drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                colorControls(look.brightness, 1f, look.saturation)
                blur(look.blurDp.dp.toPx())
                // Clear glass bends the wallpaper at the rim; the lens needs API 33, below that it does nothing.
                if (look.lens && shape is CornerBasedShape) clearGlassLens(shape, LENS_HEIGHT_DP.dp.toPx(), LENS_AMOUNT_DP.dp.toPx(), LENS_DEPTH_WEIGHT)
            },
            highlight = null,
            shadow = null,
            onDrawSurface = {
                backdropTint?.let { drawRect(it) }
                drawRect(look.wash?.brush ?: fill)
            },
        ).border(1.dp, edge, shape)
    }

/** Where a frozen panel sits, read when it is drawn. */
private class PlacedPanel {
    var coordinates: LayoutCoordinates? = null
}

/** Draws the part of [frozen]'s picture that lies behind this panel, as the wallpaper copy fills the window. */
private fun Modifier.drawFrozen(frozen: FrozenGlass, placed: PlacedPanel): Modifier =
    onPlaced { placed.coordinates = it }.drawBehind {
        frozen.scroll()
        val here = placed.coordinates?.takeIf { it.isAttached } ?: return@drawBehind
        val root = here.findRootCoordinates()
        val origin = root.localPositionOf(here, Offset.Zero)
        translate(-origin.x, -origin.y) { drawImageCropped(frozen.picture, into = root.size.toSize()) }
    }

/** The look of [style], if it is a glass at all. */
private fun lookOf(style: GlassStyle): BackdropLook? = when (style) {
    GlassStyle.FROST -> FrostLook
    GlassStyle.DARK_FROST -> DarkFrostLook
    GlassStyle.BRIGHT -> BrightLook
    GlassStyle.DIM -> DimLook
    GlassStyle.CLEAR_GLASS -> ClearLook
    GlassStyle.DARK_GLASS -> DarkGlassLook
    GlassStyle.ACCENT -> AccentLook
    else -> null
}

/** The long side of a picture for a look that blurs little: at the frost's 320 its softness would show beside the sharp wallpaper. */
private const val SHARP_LONG_SIDE = 960
private const val SHARP_BLUR_DP = 4f

/** [copy] as [style] blurs and lifts it, made once; `null` for a style with no glass. The panel's wash and edge are drawn over it live, as they cost nothing. */
internal fun frozenGlassPicture(copy: Bitmap, style: GlassStyle, density: Float): ImageBitmap? {
    val look = lookOf(style) ?: return null
    val longSide = if (look.blurDp < SHARP_BLUR_DP) SHARP_LONG_SIDE else FROST_LONG_SIDE
    return frostedCopy(copy, look.blurDp * density, look.brightness, look.saturation, longSide).asImageBitmap()
}

/** What a style does to the wallpaper copy behind it: how much it blurs, how it brightens and saturates it, and (for a lighter wash than the tint alone) its own [Wash]. */
private class BackdropLook(val blurDp: Float, val brightness: Float = 0f, val saturation: Float = 1f, val wash: Wash? = null, val lens: Boolean = false)

/** Milky and diffuse: the heaviest blur under a soft white wash, lifting the backdrop a little (Bright does it more). */
private val FrostLook = BackdropLook(blurDp = 16f, brightness = 0.05f, saturation = 1.5f, lens = true)

/** Dark and calm, with the colour kept close to natural, darkening the backdrop a little (Dim does it more). */
private val DarkFrostLook = BackdropLook(blurDp = 12f, brightness = -0.05f, saturation = 1.15f, lens = true)

/** Clear glass, darker: the wallpaper stays sharp and bends at the rim, under a dark wash. */
private val DarkGlassLook = BackdropLook(blurDp = 1.5f, brightness = -0.05f, wash = Wash(Smoke, 0.30f), lens = true)

/** Crisp and luminous: a light blur, a brightened and more vivid backdrop, and only a thin wash. */
private val BrightLook = BackdropLook(blurDp = 7f, brightness = 0.10f, saturation = 1.4f, wash = Wash(Color.White, 0.12f, 0.04f), lens = true)

/** Bright's counterpart: a light blur, a darkened and slightly richer backdrop, and a smoke wash. */
private val DimLook = BackdropLook(blurDp = 7f, brightness = -0.10f, saturation = 1.2f, wash = Wash(Smoke, 0.32f, 0.22f), lens = true)

private val AccentLook = BackdropLook(blurDp = 12f, saturation = 1.5f, lens = true)

/** The wallpaper stays sharp and bends at the rim. */
private val ClearLook = BackdropLook(blurDp = 1.5f, lens = true)

/** What the full-screen frost ([FrostSurface]) does to the copy, which it does once into a picture ([frostedCopy]) instead of live: the same blur, lift and wash as [GlassStyle.FROST] or [GlassStyle.DARK_FROST]. */
internal class FrostSpec(val blurDp: Float, val brightness: Float, val saturation: Float, val washColor: Color, val washTop: Float, val washBottom: Float) {
    val wash: Brush = fill(washTop, washBottom, washColor)
}

internal fun frostSpec(dark: Boolean): FrostSpec =
    if (dark) frostSpec(DarkFrostLook, DarkFrostWash) else frostSpec(FrostLook, FrostWash)

private fun frostSpec(look: BackdropLook, wash: Wash) = FrostSpec(look.blurDp, look.brightness, look.saturation, wash.color, wash.top, wash.bottom)

private const val LENS_HEIGHT_DP = 14f
private const val LENS_AMOUNT_DP = 24f

/** How much of a pull away from the panel's centre is added to the edge-normal bend; 0 is none and 1 is the library's depth effect. */
private const val LENS_DEPTH_WEIGHT = 0.8f
