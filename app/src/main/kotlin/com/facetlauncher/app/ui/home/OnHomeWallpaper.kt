package com.facetlauncher.app.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.facetlauncher.app.data.model.GlassStyle
import com.facetlauncher.app.ui.components.rememberAreaTone
import com.facetlauncher.app.ui.theme.LocalWallpaperContentDark
import com.facetlauncher.app.ui.theme.resolve

/**
 * [content] is one area of Home: "Automatic" colours inside it follow the wallpaper behind wherever [content] puts the modifier it is given,
 * seen through the area's [glass] panel.
 */
@Composable
internal fun OnHomeWallpaper(frame: HomeFrame, glass: GlassStyle, content: @Composable (Modifier) -> Unit) {
    val tone = rememberAreaTone(glass, frame.layout) { frame.layout.rootCoordinates }
    CompositionLocalProvider(LocalWallpaperContentDark provides tone.dark) { content(tone.modifier) }
}

/** The calendar events' area: on the clock's panel they take the colour the clock area was judged, off it they are judged where they sit. */
@Composable
internal fun EventsArea(glass: GlassStyle, ownArea: @Composable (@Composable (Modifier) -> Unit) -> Unit, content: @Composable (Modifier) -> Unit) {
    if (glass == GlassStyle.OFF) ownArea(content) else content(Modifier)
}

/** [HomeFrame.itemStyle] with the label colour as it resolves here, inside an [OnHomeWallpaper] area. */
@Composable
internal fun HomeFrame.areaItemStyle(): HomeItemStyle {
    val color = state.list.look.labelColorOption.resolve()
    return remember(itemStyle, color) { itemStyle.copy(labelColor = color) }
}
