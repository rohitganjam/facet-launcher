package com.facetlauncher.app.ui.home

import com.facetlauncher.app.data.model.NativeWidgetRef
import com.facetlauncher.app.ui.nativewidget.NoteRemovalGuard
import com.facetlauncher.app.ui.nativewidget.rememberNoteRemovalGuard
import com.facetlauncher.app.domain.ListAlignment
import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.data.model.landscape
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.DrawerListItemSize
import com.facetlauncher.app.data.model.AppListColumnAlignment
import com.facetlauncher.app.data.model.AppListVerticalAlignment
import com.facetlauncher.app.data.model.AppRowPosition
import com.facetlauncher.app.data.model.AppRowPresentation
import com.facetlauncher.app.data.model.PlacedItem
import com.facetlauncher.app.ui.home.HomeMenuMode
import com.facetlauncher.app.ui.home.HomeDockState
import com.facetlauncher.app.ui.home.HomeItemActions
import com.facetlauncher.app.ui.home.HomeLayoutMode
import com.facetlauncher.app.ui.home.HomeListState
import com.facetlauncher.app.ui.home.HomeScreen
import com.facetlauncher.app.ui.home.HomeScreenActions
import com.facetlauncher.app.ui.home.HomeScreenState
import com.facetlauncher.app.ui.home.rememberHomeLandscapeSpace
import com.facetlauncher.app.ui.home.rememberHomeLayoutMode
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Home surface (`1a`, Airy density `1e`): clock + a short curated app list + dock. It only renders [state]
 * and reports through [actions]; [HomeFrame] resolves the geometry, and the layouts, slots and adjust
 * overlays live beside it.
 */
@Composable
fun HomeScreen(
    state: HomeScreenState,
    actions: HomeScreenActions,
    modifier: Modifier = Modifier,
    layoutMode: HomeLayoutMode = rememberHomeLayoutMode(),
    landscapeSpace: HomeLandscapeSpace = rememberHomeLandscapeSpace(),
    /** Called once, when the clock and the app list have both finished fading in: Home is then fully drawn. */
    onFullyReveal: () -> Unit = {},
) {
    val layout = rememberHomeScreenLayout()
    val frame = rememberHomeFrame(state, actions, layout, layoutMode, landscapeSpace)
    HomeScreenEffects(frame)
    val currentFrame by rememberUpdatedState(frame)
    val currentOnFullyReveal by rememberUpdatedState(onFullyReveal)
    LaunchedEffect(Unit) {
        snapshotFlow { currentFrame.isFullyRevealed }.first { it }
        currentOnFullyReveal()
    }
    // The frame's own state and actions: the clock's saved box turned into a scale, and a scale commit into a box.
    val state = frame.state
    val actions = frame.actions
    val clock = state.clock
    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned {
                layout.rootCoordinates = it
                layout.rootSize = it.size
                layout.rootOriginInRoot = it.positionInRoot()
            }
            .homeEmptySpaceGestures(clock.adjustMode, actions.clock.onAdjustModeChange, actions.onEmptySpaceDoubleTap, inClockBox = { at -> currentFrame.clockBoxContains(at) })
            .testTag(homeTag("home_screen_root")),
    ) {
        HomeLayoutContent(frame)
        val adjustEnv = ClockAdjustEnv(layout, frame.geometry, frame.metrics, clock, state.widget, actions, frame.widgetMinPx, frame.landscapeDockReserve)
        ClockAdjustOverlays(adjustEnv, landscape = frame.isLandscape)
        ClockAdjustPills(adjustEnv, adjusting = clock.adjustMode == HomeMenuMode.ADJUST, landscape = frame.isLandscape)
        HomeBoundsReporting(frame)
        if (clock.adjustMode == HomeMenuMode.MENU) HomeMenuSheet(state.clockStack, actions.clock)
        // Outside the sheet, which has closed by the time its Remove or Replace asks to be confirmed.
        val noteGuard = rememberNoteRemovalGuard()
        if (clock.adjustMode == HomeMenuMode.WIDGET_MENU) {
            val hasNote = state.widget?.let { state.nativeWidgets.overrides[NativeWidgetRef.Home(it.itemId)]?.note } != null
            WidgetSheet(state.clockStack, state.widget, actions.clock.confirmingNoteRemoval(noteGuard, hasNote))
        }
    }
}

/**
 * Portrait or landscape content. The first layout, and each new one when the screen changes shape (a fold, a resize, a rotation), fades in
 * instead of appearing at once.
 */
@Composable
private fun HomeLayoutContent(frame: HomeFrame) {
    val isLandscape = frame.isLandscape
    var shown by remember { mutableStateOf<Boolean?>(null) }
    // A layout starts invisible in the composition that first shows it, so it never appears at full strength for a frame first.
    val fade = remember(isLandscape) { Animatable(if (isLandscape == shown) 1f else 0f) }
    LaunchedEffect(isLandscape) {
        shown = isLandscape
        fade.animateTo(1f, tween(HOME_LAYOUT_FADE_MS))
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }) {
        if (isLandscape) HomeLandscapeContent(frame) else HomePortraitContent(frame)
    }
}

/** How long a Home layout takes to fade in, at start and after the screen changes shape. */
private const val HOME_LAYOUT_FADE_MS = 220

/** Minimum gap always kept between the clock+calendar block's bottom edge and its grab handle. */
internal val HOME_CLOCK_MIN_GAP = 24.dp

/** Gap between the clock block's bottom edge and the media row, and between the media row and the app list below it: the same, so a background behind the row sits evenly between them. */
internal val HOME_MEDIA_ROW_GAP = 12.dp

/** Visible gap between the height handle's touch strip and the alignment toolbar below it — Material's minimum between touch targets. */
internal val CLOCK_ADJUST_TOOLBAR_GAP = 8.dp

/** How long the toolbar stays dimmed and disabled after a drag ends — see its use in [HomeScreen]. */
internal const val CLOCK_ADJUST_TOOLBAR_REAPPEAR_DELAY_MS = 200L

/** The toolbar's opacity while a drag is active or just ended — a visible ghost, not gone. */
internal const val CLOCK_ADJUST_TOOLBAR_DIMMED_ALPHA = 0.25f



/** Half the resize handle's hit box — the amount it extends past the clock corner it sits on. */
internal val HOME_CLOCK_RESIZE_HANDLE_INSET = 20.dp

/** Home's list rows are the drawer's Regular rows, and its Compact rows once "Shrink list to fit" shrinks them. */
internal val HOME_APP_ROW_REGULAR_VERTICAL_PADDING = DrawerListItemSize.REGULAR.verticalPaddingDp.dp

internal val HOME_APP_ROW_COMPACT_VERTICAL_PADDING = DrawerListItemSize.COMPACT.verticalPaddingDp.dp

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Preview(name = "Dark", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenPreview() {
    FacetLauncherTheme {
        val apps = (1..9).map {
            AppInfo(packageName = "com.example.app$it", activityName = ".MainActivity", label = "App $it", icon = null)
        }
        HomeScreen(
            state = HomeScreenState(
                list = HomeListState(items = apps.take(5).map { PlacedItem.SingleApp(it) }),
                dock = HomeDockState(items = apps.drop(5).take(4).map { PlacedItem.SingleApp(it) }),
            ),
            actions = HomeScreenActions(item = HomeItemActions(onAppClick = {})),
        )
    }
}

/** Position = Right: rows hug the right edge, label-then-icon. */
@Preview(name = "Right position", showBackground = true, widthDp = 390, heightDp = 844)
@Preview(
    name = "Right position - Dark",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun HomeScreenRightPositionPreview() {
    FacetLauncherTheme {
        val apps = (1..5).map {
            AppInfo(packageName = "com.example.app$it", activityName = ".MainActivity", label = "App $it", icon = null)
        }
        HomeScreen(
            state = HomeScreenState(
                list = HomeListState(
                    items = apps.map { PlacedItem.SingleApp(it) },
                    alignment = ListAlignment(AppRowPosition.RIGHT, AppListVerticalAlignment.BOTTOM, AppListColumnAlignment.BOTH_LEFT),
                ),
                dock = HomeDockState(items = emptyList()),
            ),
            actions = HomeScreenActions(item = HomeItemActions(onAppClick = {})),
        )
    }
}

/** Presentation = Text Only: no icons in the app list. */
@Preview(name = "Text only presentation", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun HomeScreenTextOnlyPresentationPreview() {
    FacetLauncherTheme {
        val apps = (1..5).map {
            AppInfo(packageName = "com.example.app$it", activityName = ".MainActivity", label = "App $it", icon = null)
        }
        HomeScreen(
            state = HomeScreenState(
                list = HomeListState(items = apps.map { PlacedItem.SingleApp(it) }, rowPresentation = AppRowPresentation.TEXT_ONLY),
                dock = HomeDockState(items = emptyList()),
            ),
            actions = HomeScreenActions(item = HomeItemActions(onAppClick = {})),
        )
    }
}

/** Replacing or removing a page that holds a note asks first. */
private fun HomeClockActions.confirmingNoteRemoval(guard: NoteRemovalGuard, hasNote: Boolean) = copy(
    onRemoveWidgetClick = { guard.remove(hasNote, onRemoveWidgetClick) },
    onReplaceWidgetClick = { guard.remove(hasNote, onReplaceWidgetClick) },
)
