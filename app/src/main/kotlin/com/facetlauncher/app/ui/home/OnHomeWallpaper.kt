package com.facetlauncher.app.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.facetlauncher.app.data.model.GlassStyle
import com.facetlauncher.app.ui.components.LocalWallpaperLuma
import com.facetlauncher.app.ui.components.WallpaperLuma
import com.facetlauncher.app.ui.theme.LocalWallpaperContentDark
import com.facetlauncher.app.ui.theme.resolve

/**
 * [content] is one area of Home: "Automatic" colours inside it follow the wallpaper behind wherever [content] puts the modifier it is given.
 * On a [glass] panel they stay with the theme, which the panel is drawn for.
 */
@Composable
internal fun OnHomeWallpaper(frame: HomeFrame, glass: GlassStyle, content: @Composable (Modifier) -> Unit) {
    val luma = LocalWallpaperLuma.current
    // The same coordinates object comes back after a move, so every report has to count as a change.
    var placed by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
    val dark by remember(luma, glass, frame.layout) {
        derivedStateOf {
            val root = frame.layout.rootCoordinates?.takeIf { it.isAttached }
            val area = placed?.takeIf { it.isAttached }
            if (luma == null || glass != GlassStyle.OFF) null else wallpaperIsDark(luma, root, area)
        }
    }
    CompositionLocalProvider(LocalWallpaperContentDark provides dark) { content(Modifier.onGloballyPositioned { placed = it }) }
}

private fun wallpaperIsDark(luma: WallpaperLuma, root: LayoutCoordinates?, area: LayoutCoordinates?): Boolean? {
    if (root == null || area == null) return null
    val bounds = root.localBoundingBoxOf(area, clipBounds = false)
    val width = root.size.width.toFloat()
    val height = root.size.height.toFloat()
    return luma.isDark(bounds.left / width, bounds.top / height, bounds.right / width, bounds.bottom / height)
}

/** [HomeFrame.itemStyle] with the label colour as it resolves here, inside an [OnHomeWallpaper] area. */
@Composable
internal fun HomeFrame.areaItemStyle(): HomeItemStyle {
    val color = state.list.look.labelColorOption.resolve()
    return remember(itemStyle, color) { itemStyle.copy(labelColor = color) }
}
