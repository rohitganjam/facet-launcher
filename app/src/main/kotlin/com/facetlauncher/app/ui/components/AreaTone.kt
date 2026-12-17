package com.facetlauncher.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.facetlauncher.app.data.model.GlassStyle
import com.facetlauncher.app.ui.theme.LocalSystemWallpaperDark

/** Whether light content reads better over one area ([dark], `null` where the theme decides), placed by [modifier]. */
internal class AreaTone(val dark: Boolean?, val modifier: Modifier)

@Composable
internal fun rememberAreaTone(
    glass: GlassStyle,
    rootKey: Any? = null,
    luma: WallpaperLuma? = LocalWallpaperLuma.current,
    /** Judge this part of the window (fractions) instead of where the area sits, as a preview of what Home will show. */
    fixedArea: Rect? = null,
    rootOf: (LayoutCoordinates) -> LayoutCoordinates? = { it.findRootCoordinates() },
): AreaTone {
    val latestRootOf by rememberUpdatedState(rootOf)
    val tint = glassTint(glass)
    // The same coordinates object comes back after a move, so every report has to count as a change.
    var placed by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
    val dark by remember(luma, tint, rootKey, fixedArea) {
        derivedStateOf {
            if (fixedArea != null) return@derivedStateOf luma?.isDark(fixedArea.left, fixedArea.top, fixedArea.right, fixedArea.bottom, tint)
            val area = placed?.takeIf { it.isAttached }
            // The wallpaper copy covers this root, so the area is judged by where it sits in it.
            val root = area?.let(latestRootOf)?.takeIf { it.isAttached }
            luma?.let { wallpaperIsDark(it, tint, root, area) }
        }
    }
    val systemDark = LocalSystemWallpaperDark.current
    return AreaTone(if (luma == null) toneWithoutCopy(glass, systemDark) else dark, Modifier.onGloballyPositioned { placed = it })
}

/** With no copy to judge: a solid panel decides for itself, the theme fill is the theme's, and anything see-through goes by [systemDark]. */
internal fun toneWithoutCopy(glass: GlassStyle, systemDark: Boolean?): Boolean? = when (glass) {
    GlassStyle.SOLID_LIGHT -> systemDark?.let { false }
    GlassStyle.SOLID_DARK -> systemDark?.let { true }
    GlassStyle.THEME -> null
    else -> systemDark
}

private fun wallpaperIsDark(luma: WallpaperLuma, tint: GlassTint?, root: LayoutCoordinates?, area: LayoutCoordinates?): Boolean? {
    if (root == null || area == null) return null
    val bounds = root.localBoundingBoxOf(area, clipBounds = false)
    val width = root.size.width.toFloat()
    val height = root.size.height.toFloat()
    return luma.isDark(bounds.left / width, bounds.top / height, bounds.right / width, bounds.bottom / height, tint)
}
