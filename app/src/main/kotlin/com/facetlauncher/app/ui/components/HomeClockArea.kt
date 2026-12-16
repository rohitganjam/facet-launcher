package com.facetlauncher.app.ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect

/** Where Home's clock last sat, in fractions of the window, so a preview can judge the wallpaper as Home will; `null` until Home has shown it. */
@Stable
class HomeClockArea {
    var bounds: Rect? by mutableStateOf(null)
}

val LocalHomeClockArea = staticCompositionLocalOf<HomeClockArea?> { null }
