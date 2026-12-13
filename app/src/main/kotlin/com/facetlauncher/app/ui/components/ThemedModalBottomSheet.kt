package com.facetlauncher.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.ui.theme.LocalIsDarkTheme
import com.facetlauncher.app.ui.theme.LocalLightStatusBarIcons
import com.facetlauncher.app.ui.theme.MatchStatusBarVisibility
import com.facetlauncher.app.ui.theme.Scrim
import com.facetlauncher.app.ui.theme.Surface
import com.facetlauncher.app.ui.theme.UnscaledTypography

/**
 * The one bottom sheet every Home action menu uses ([AppContextMenu], [FolderTileContextMenu], the
 * clock adjust menu) — a themed M3 [ModalBottomSheet] (see `CLAUDE.md`'s "theme every Material3
 * component explicitly"), so its surface runs behind the system bars and swipe-down and Back
 * dismiss it the same way everywhere. It's showing for exactly as long as it's composed; callers
 * gate it on their own `expanded`/mode state. Composing it blocks Home's swipes and makes Home
 * close it ([BlockHomeSwipesWhileShown], [DismissOnHomePress]). Its text ignores the Font size and Font weight options
 * ([UnscaledTypography]); the system font scale still applies.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemedModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    /** `true` opens straight to the content's full height instead of clamping at half the screen — for menus short enough to always show whole. */
    skipPartiallyExpanded: Boolean = false,
    /** The sheet surface; [Surface] normally, the dimmer [com.facetlauncher.app.ui.theme.SurfaceContainer] for a sheet of [SettingsCard]s. */
    containerColor: Color = Surface,
    /** Lighter than usual for a sheet whose changes are watched on the screen behind it. */
    scrimColor: Color = Scrim,
    /** Floats just above the sheet's surface and moves with it. */
    above: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    DismissOnHomePress(onDismiss = onDismissRequest)
    BlockHomeSwipesWhileShown()
    // The sheet is its own window: its surface sits under the nav bar, so nav icons follow the theme;
    // the status bar keeps whatever Home is showing (null outside LauncherActivity = inherit).
    val statusIconsLight = LocalLightStatusBarIcons.current
    val isDarkTheme = LocalIsDarkTheme.current
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        properties = if (statusIconsLight != null) {
            ModalBottomSheetProperties(
                isAppearanceLightStatusBars = !statusIconsLight,
                isAppearanceLightNavigationBars = !isDarkTheme,
            )
        } else {
            ModalBottomSheetDefaults.properties
        },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded),
        // With something floating above it, the sheet itself is see-through and the surface is drawn below that.
        shape = if (above == null) SHEET_SHAPE else RectangleShape,
        containerColor = if (above == null) containerColor else Color.Transparent,
        scrimColor = scrimColor,
        contentWindowInsets = { if (above == null) BottomSheetDefaults.windowInsets else WindowInsets(0, 0, 0, 0) },
        dragHandle = { if (above == null) AppContextMenuDragHandle() else FloatingAboveHandle(containerColor, above) },
        content = {
            val columnScope = this
            MatchStatusBarVisibility()
            UnscaledTypography {
                if (above == null) {
                    columnScope.content()
                } else {
                    Column(Modifier.fillMaxWidth().background(containerColor).navigationBarsPadding(), content = content)
                }
            }
        },
    )
}

@Composable
private fun FloatingAboveHandle(containerColor: Color, above: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(bottom = 8.dp)) { UnscaledTypography { above() } }
        Box(Modifier.fillMaxWidth().clip(SHEET_SHAPE).background(containerColor), contentAlignment = Alignment.Center) {
            AppContextMenuDragHandle()
        }
    }
}
