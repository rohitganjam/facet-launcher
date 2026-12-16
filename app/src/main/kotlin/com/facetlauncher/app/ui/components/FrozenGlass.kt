package com.facetlauncher.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import com.facetlauncher.app.data.model.GlassStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The wallpaper copy as [style] frosts it, made once: panels draw the part behind them instead of sampling the wallpaper live. [scroll] reads whatever moves them. */
@Immutable
internal class FrozenGlass(val style: GlassStyle, val picture: ImageBitmap, val scroll: () -> Int)

internal val LocalFrozenGlass = staticCompositionLocalOf<FrozenGlass?> { null }

/**
 * Glass panels of [style] in [content] draw a frosted picture built once, fixed to the window, in place of the live blur, which re-samples the
 * wallpaper every frame a panel moves. Until it is ready, or with no wallpaper copy, they draw their plain tint. [scroll] must read what moves
 * the panels, so they are drawn again in the frame they move.
 */
@Composable
fun ProvideFrozenGlass(style: GlassStyle, scroll: () -> Int, content: @Composable () -> Unit) {
    val copy = LocalWallpaperCopy.current
    val density = LocalDensity.current.density
    val picture by produceState<ImageBitmap?>(initialValue = null, copy, style, density) {
        value = null
        value = copy?.let { withContext(Dispatchers.Default) { frozenGlassPicture(it, style, density) } }
    }
    val currentScroll by rememberUpdatedState(scroll)
    val frozen = picture?.let { ready -> remember(style, ready) { FrozenGlass(style, ready) { currentScroll() } } }
    CompositionLocalProvider(LocalWallpaperBackdrop provides null, LocalFrozenGlass provides frozen, content = content)
}
