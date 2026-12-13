package com.facetlauncher.app.ui.components

import com.facetlauncher.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.data.icon.IconStyler
import com.facetlauncher.app.data.icon.StyledIcon
import com.facetlauncher.app.data.icon.StyledPicture
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.AppProfile
import com.facetlauncher.app.data.model.DrawerListItemSize
import com.facetlauncher.app.data.model.GlassStyle
import com.facetlauncher.app.data.model.IconBackground
import com.facetlauncher.app.data.model.IconColour
import com.facetlauncher.app.data.model.IconRenderMode
import com.facetlauncher.app.data.model.IconStyle
import com.facetlauncher.app.data.model.NotificationBadgeStyle
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.IconTile
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.DarkContent
import com.facetlauncher.app.ui.theme.InkInverted
import com.facetlauncher.app.ui.theme.LightContent
import com.facetlauncher.app.ui.theme.LocalIconRenderMode
import com.facetlauncher.app.ui.theme.LocalIconScale
import com.facetlauncher.app.ui.theme.LocalIconShape
import com.facetlauncher.app.ui.theme.LocalStyledIconCache
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.Surface
import kotlin.math.abs

/** F13's badge count is capped at a single digit for legibility at these icon sizes — "9+" beyond that, not the more common "99+". */
private fun badgeLabel(count: Int): String = if (count > 9) "9+" else count.toString()

/**
 * The app's three [AppIcon] sizes. [ICON] and [COMPACT] are drawn at [scaled] wherever the icon is the user's own
 * (Home, dock, drawer, folder sheets, Private Space); settings screens, pickers and the long-press menu use them
 * unscaled so their layouts never shift.
 */
object AppIconSize {
    /** Every app icon: list rows, grid tiles, the dock and folder tiles. */
    val ICON = DrawerListItemSize.REGULAR.iconSizeDp.dp

    /** A Compact list row's icon (the drawer's Compact size, Home's list once it shrinks to fit), and every settings picker row. */
    val COMPACT = DrawerListItemSize.COMPACT.iconSizeDp.dp

    /** The mini icons inside a folder tile, and other glyphs that small; scaled with their tile. */
    val FOLDER_MINI = 20.dp

    /** The widest a dock tile's one-line label runs (and the Home preview's), under an [ICON]: 64dp, as the dock holds at most five icons; scaled with it. */
    val GRID_LABEL_WIDTH = 64.dp

    /** [base] at the user's Icon size setting. */
    @Composable
    fun scaled(base: Dp = ICON): Dp = base * LocalIconScale.current

    /** The icon of a list row of [size], at the user's Icon size setting. */
    @Composable
    fun forRow(size: DrawerListItemSize): Dp = scaled(size.iconSizeDp.dp)
}

/** [AppIcon] for an [AppInfo]: also draws the Work / other-profile badge, so two copies of one app (personal and Work) can be told apart. */
@Composable
fun AppIcon(
    app: AppInfo,
    size: Dp,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    notificationCount: Int? = null,
    badgeStyle: NotificationBadgeStyle = NotificationBadgeStyle.DOT,
) {
    AppIcon(
        icon = app.icon,
        monochromeIcon = app.monochromeIcon,
        fromIconPack = app.iconFromPack,
        size = size,
        contentDescription = contentDescription,
        modifier = modifier,
        notificationCount = notificationCount,
        badgeStyle = badgeStyle,
        isWorkApp = app.profile == AppProfile.WORK,
        isOtherProfileApp = app.profile == AppProfile.OTHER,
        isHiddenApp = app.isHiddenResult,
    )
}

/**
 * The single app-icon renderer used everywhere an [icon] bitmap is shown — Home's favorites/dock,
 * the App Drawer's List/Grid rows, the long-press context menu, and the facet carousel's
 * preview cards. Kept as one composable specifically so F11's icon-rendering mode only needs to
 * change this one place rather than every surface that draws an icon independently — see
 * [LocalIconRenderMode]/[AppIconGlyph]'s own doc for how that mode is applied.
 *
 * [notificationCount], when positive, renders F13's notification badge — a real M3
 * [BadgedBox]/[Badge] anchored to the icon's corner. [badgeStyle] picks between README's original
 * dot-only spec ([NotificationBadgeStyle.DOT] — [Badge] with no content renders just the small
 * dot) and a numeric count ([NotificationBadgeStyle.COUNT], still capped for legibility — see
 * [badgeLabel]), a deliberate departure from the spec's default offered as a user choice from the
 * dedicated Notification settings screen rather than replacing the default outright.
 */
@Composable
fun AppIcon(
    icon: ImageBitmap?,
    size: Dp,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    /** The app's themed-icon layer, for the glyph and outline icon styles; see [AppInfo.monochromeIcon]. */
    monochromeIcon: ImageBitmap? = null,
    /** [icon] is an icon pack's, which carries its own shape: drawn unclipped unless [IconOutline.clipsPackIcons]. */
    fromIconPack: Boolean = false,
    notificationCount: Int? = null,
    badgeStyle: NotificationBadgeStyle = NotificationBadgeStyle.DOT,
    isWorkApp: Boolean = false,
    /** True for [com.facetlauncher.app.data.model.AppProfile.OTHER] — a profile that exists but
     * isn't positively identified as Work/Private (most commonly an OEM dual-app/clone profile).
     * Mutually exclusive with [isWorkApp] in practice (an app has exactly one [AppProfile]), so
     * both never render at once. */
    isOtherProfileApp: Boolean = false,
    /** A hidden app in the search results. */
    isHiddenApp: Boolean = false,
) {
    Box(modifier = modifier) {
        if (notificationCount != null && notificationCount > 0) {
            BadgedBox(badge = { NotificationBadge(count = notificationCount, style = badgeStyle) }) {
                AppIconGlyph(icon = icon, monochromeIcon = monochromeIcon, fromIconPack = fromIconPack, size = size, contentDescription = contentDescription)
            }
        } else {
            AppIconGlyph(icon = icon, monochromeIcon = monochromeIcon, fromIconPack = fromIconPack, size = size, contentDescription = contentDescription)
        }
        // Bottom-start, not stacked with the notification dot above (top-end, via BadgedBox) —
        // matches every other Android launcher's own convention for where a Work Profile badge
        // sits, so a user switching from another launcher isn't relearning icon language.
        if (isWorkApp) {
            WorkProfileBadge(iconSize = size, modifier = Modifier.align(Alignment.BottomStart))
        } else if (isOtherProfileApp) {
            OtherProfileBadge(modifier = Modifier.align(Alignment.BottomStart))
        }
        if (isHiddenApp) {
            // The corner opposite the profile badges.
            HiddenAppBadge(size = size * WORK_BADGE_SIZE_FRACTION, modifier = Modifier.align(Alignment.BottomEnd))
        }
    }
}

/** Shared badge content for both the icon-corner badge above and the trailing-the-name badge on list-style rows. */
@Composable
fun NotificationBadge(count: Int, style: NotificationBadgeStyle, modifier: Modifier = Modifier) {
    if (style == NotificationBadgeStyle.COUNT) {
        Badge(containerColor = Accent, contentColor = Surface, modifier = modifier.testTag("app_icon_badge")) {
            Text(text = badgeLabel(count), style = MaterialTheme.typography.labelSmall)
        }
    } else {
        Badge(containerColor = Accent, modifier = modifier.testTag("app_icon_badge"))
    }
}

/** The briefcase's height as a share of the icon's, and how opaque it is. */
private const val WORK_BADGE_SIZE_FRACTION = 0.25f
private const val WORK_BADGE_ALPHA = 0.7f

/**
 * A themed briefcase for a Work Profile app's icon — deliberately not Android's own
 * [android.content.pm.PackageManager.getUserBadgedIcon] asset, which would render with the OS's
 * baseline tones instead of this app's palette (CLAUDE.md's shape/theming rule). [iconSize] is the
 * icon it sits on; the briefcase is [WORK_BADGE_SIZE_FRACTION] of it, in [Accent] at [WORK_BADGE_ALPHA].
 */
@Composable
private fun WorkProfileBadge(iconSize: Dp, modifier: Modifier = Modifier) {
    Icon(
        imageVector = Icons.Filled.Work,
        contentDescription = null,
        tint = Accent.copy(alpha = WORK_BADGE_ALPHA),
        modifier = modifier.size(iconSize * WORK_BADGE_SIZE_FRACTION).testTag("work_profile_badge"),
    )
}

/** The crossed eye on a hidden app that search turned up, drawn like [WorkProfileBadge]; also beside the name where rows have no icons. */
@Composable
fun HiddenAppBadge(size: Dp, modifier: Modifier = Modifier) {
    Icon(
        imageVector = Icons.Filled.VisibilityOff,
        contentDescription = stringResource(R.string.search_hidden_app_badge),
        tint = Accent.copy(alpha = WORK_BADGE_ALPHA),
        modifier = modifier.size(size).testTag("hidden_app_badge"),
    )
}

/** Sibling to [WorkProfileBadge] for [com.facetlauncher.app.data.model.AppProfile.OTHER] apps — a small person glyph (not just a plain dot) so it reads as visually distinct from the Work badge at a glance. */
@Composable
private fun OtherProfileBadge(modifier: Modifier = Modifier) {
    Badge(containerColor = Muted, contentColor = Surface, modifier = modifier.testTag("other_profile_badge")) {
        Icon(imageVector = Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(10.dp))
    }
}

/**
 * [LocalIconRenderMode] picks what gets drawn. [IconRenderMode.SYSTEM_DEFAULT] draws [icon]
 * unchanged. The monochrome modes tint it with [BlendMode.Color], which keeps the icon's own
 * luminosity and swaps only hue and saturation, so recolored icons stay told apart by their detail
 * (the app's own monochrome layer is a flat glyph and looked out of place beside them). The glyph
 * and outline modes draw the [StyledIcon] for [icon] and [monochromeIcon] (its shaded whole-icon
 * fallback where it has no glyph or outline); while it is being made nothing is drawn.
 */
@Composable
private fun AppIconGlyph(icon: ImageBitmap?, monochromeIcon: ImageBitmap?, fromIconPack: Boolean, size: Dp, contentDescription: String?, modifier: Modifier = Modifier) {
    val renderMode = LocalIconRenderMode.current
    val outline = LocalIconShape.current
    val iconShape = remember(outline.shape) { outline.shape.toComposeShape() }
    if (icon != null) {
        val styled = rememberStyledIcon(renderMode, icon, monochromeIcon)
        val styledPicture = renderMode.pictureOf(styled)
        val shadedIcon = styled?.fallback
        val paint = renderMode.paint(accent = Accent, ink = Ink, inkInverted = InkInverted)
        val tintColor = paint.tone
        val shadeColor = tintColor ?: Accent
        val pending = renderMode.isStyled() && styled == null
        // A whole-icon fallback sits a little inside its tile or panel, as a glyph does; without one it stays the full size.
        val insetsFallback = insetsFallback(shadedIcon, styledPicture, fromIconPack, paint.tile, paint.glass)
        val shadeFilter = remember(shadeColor) { toneShadeFilter(shadeColor) }
        val fallbackFilter = remember(shadeColor, styled) { styled?.let { anchoredShadeFilter(shadeColor, it.fallbackAnchor(shadeColor.lightness())) } }
        Image(
            bitmap = styledPicture ?: shadedIcon ?: icon,
            contentDescription = contentDescription,
            colorFilter = when {
                styledPicture != null -> shadeFilter
                shadedIcon != null -> fallbackFilter
                else -> tintColor.asColorTint()
            },
            alpha = if (pending) 0f else 1f,
            modifier = modifier.size(size)
                .iconClip(iconShape, paint.tile.takeUnless { pending }, paint.glass.takeUnless { pending }, unclipped = styledPicture != null || (fromIconPack && !outline.clipsPackIcons))
                .fallbackInset(insetsFallback, size, iconShape),
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .background(color = IconTile, shape = iconShape)
                .then(
                    if (contentDescription != null) {
                        Modifier.semantics { this.contentDescription = contentDescription }
                    } else {
                        Modifier
                    },
                ),
        )
    }
}

/** How far, as a share of the icon's size on each side, a fallback icon is inset within its tile. */
internal const val FALLBACK_INSET = 0.08f

private fun insetsFallback(fallback: Any?, picture: Any?, fromIconPack: Boolean, tile: Any?, glass: Any?) =
    fallback != null && picture == null && !fromIconPack && (tile != null || glass != null)

private fun Modifier.fallbackInset(apply: Boolean, size: Dp, shape: Shape): Modifier = if (apply) padding(size * FALLBACK_INSET).clip(shape) else this

private fun Color?.asColorTint(): ColorFilter? = this?.let { ColorFilter.tint(it, BlendMode.Color) }

/** A tile is clipped and filled, a glass panel is clipped and tinted, a styled picture is left unclipped (its own shape is the point), anything else is clipped to the icon shape. */
@Composable
private fun Modifier.iconClip(shape: Shape, tile: Color?, glass: GlassStyle?, unclipped: Boolean): Modifier = when {
    glass != null -> glassBackground(glass, shape, sampleWallpaper = LocalIconGlassSamplesWallpaper.current)
    tile != null -> clip(shape).background(tile)
    unclipped -> this
    else -> clip(shape)
}

/** Paints a styled picture (a shade around mid grey, see `IconStyler`) as the tone colour: mid grey is the tone exactly, lighter and darker greys lift and lower it. */
private fun toneShadeFilter(tone: Color): ColorFilter {
    fun shift(channel: Float) = (channel - 0.5f) * 255f
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                1f, 0f, 0f, 0f, shift(tone.red),
                0f, 1f, 0f, 0f, shift(tone.green),
                0f, 0f, 1f, 0f, shift(tone.blue),
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}

/**
 * The glyph or outline picture for [icon] under the styles that draw one, null for every other style and while it is being
 * made. One already made is used on the first frame, so a built icon never shows unstyled.
 */
@Composable
private fun rememberStyledIcon(renderMode: IconRenderMode, icon: ImageBitmap, monochromeIcon: ImageBitmap?): StyledIcon? {
    val cache = LocalStyledIconCache.current
    val picture = renderMode.styledPicture() ?: return null
    val made = produceState<Pair<ImageBitmap, StyledIcon>?>(initialValue = null, icon, monochromeIcon, picture) {
        value = icon to cache.styled(icon, monochromeIcon, picture)
    }.value
    return cache.cached(icon, picture) ?: made?.takeIf { it.first === icon && it.second.picture == picture }?.second
}

private fun IconRenderMode.pictureOf(styled: StyledIcon?): ImageBitmap? = when (style) {
    IconStyle.GLYPH -> styled?.glyph
    IconStyle.OUTLINE -> styled?.outline
    else -> null
}

private fun IconRenderMode.isStyled() = styledPicture() != null

/** What an icon is painted with: [tone] colours the icon (null leaves it as it is) and [tile] or [glass], where there is one, fills the icon shape behind it. */
private class IconPaint(val tone: Color?, val tile: Color? = null, val glass: GlassStyle? = null)

/** The picture a style draws, null for the styles that draw no glyph or outline. */
private fun IconRenderMode.styledPicture(): StyledPicture? = when (style) {
    IconStyle.GLYPH -> StyledPicture.GLYPH
    IconStyle.OUTLINE -> StyledPicture.OUTLINE
    else -> null
}

/** The `BlendMode.Color` tone for the styles that tint the whole icon, which is also what stands in while a glyph or outline is being made; a tiled mode adds a tile in the colour and a tone readable on it. */
private fun IconRenderMode.paint(accent: Color, ink: Color, inkInverted: Color): IconPaint {
    val colour = when (colour) {
        null -> return IconPaint(tone = null)
        IconColour.ACCENT -> accent
        IconColour.THEME -> ink
        IconColour.LIGHT -> LightContent
        IconColour.DARK -> DarkContent
    }
    return colour.paintedOn(background, ink, inkInverted)
}

/** A glass panel leaves the picture in the colour, a tile puts the colour behind it, a reversed tile behind a readable tone. */
private fun Color.paintedOn(background: IconBackground, ink: Color, inkInverted: Color): IconPaint {
    fun readable() = if (abs(ink.lightness() - lightness()) > abs(inkInverted.lightness() - lightness())) ink else inkInverted
    return when {
        background.glass != null -> IconPaint(tone = this, glass = background.glass)
        background == IconBackground.NONE -> IconPaint(tone = this)
        background == IconBackground.TILE -> IconPaint(tone = readable(), tile = this)
        else -> IconPaint(tone = this, tile = readable())
    }
}

private fun Color.lightness() = 0.299f * red + 0.587f * green + 0.114f * blue

/** Paints a whole icon's own lightness as the accent, with the icon's [anchor] tone landing on the tone colour itself and lighter and darker tones lifted and lowered around it. */
private fun anchoredShadeFilter(tone: Color, anchor: Float): ColorFilter {
    val spread = IconStyler.SHADE_SPREAD
    fun shift(channel: Float) = (channel - spread * anchor) * 255f
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                spread, 0f, 0f, 0f, shift(tone.red),
                0f, spread, 0f, 0f, shift(tone.green),
                0f, 0f, spread, 0f, shift(tone.blue),
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}
