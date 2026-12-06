package com.facetlauncher.app.ui.launcher

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.ui.geometry.Rect
import com.facetlauncher.app.data.model.ProReason
import com.facetlauncher.app.ui.home.HomeMenuMode
import com.facetlauncher.app.ui.home.ClockWidgetHostCache
import com.facetlauncher.app.ui.home.HomeClockActions
import com.facetlauncher.app.ui.home.HomeClockWidgetActions
import com.facetlauncher.app.ui.home.HomeItemActions
import com.facetlauncher.app.ui.home.HomeLayoutMode
import com.facetlauncher.app.ui.home.HomeMediaActions
import com.facetlauncher.app.ui.home.HomeScreenActions
import com.facetlauncher.app.ui.home.HomeUiState
import com.facetlauncher.app.ui.home.HomeViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Where Home's actions can send the user. */
internal class HomeNavigation(
    val toSettings: () -> Unit,
    val toFacetSettings: (facetId: Long) -> Unit,
    val toFacetPro: (ProReason) -> Unit,
    /** One facet's clock style options. */
    val toClockStyle: (facetId: Long) -> Unit,
    /** One facet's clock accessories (alarm, battery, weather). */
    val toClockAccessories: (facetId: Long) -> Unit,
    val toClockStack: () -> Unit,
)

/** The route's own state that Home's actions change. */
internal class HomeRouteHooks(
    val setAdjustMode: (HomeMenuMode) -> Unit,
    val setDraggingHandle: (Boolean) -> Unit,
    val setClockWidgetBounds: (Rect?) -> Unit,
    val setAppListBounds: (Rect?) -> Unit,
    val setClockPaneBounds: (Rect?) -> Unit,
    val setClockZoneBounds: (Rect?) -> Unit,
    val openClockWidgetPicker: (itemId: Long) -> Unit,
    /** Opens the picker to add a page to the facet's stack. */
    val openAddClockWidgetPicker: (facetId: Long) -> Unit,
    val openWeather: () -> Unit = {},
    /** "Add widget" on a facet that hides its widget stack. */
    val askAboutHiddenWidgets: (facetId: Long) -> Unit = {},
)

/** What [homeScreenActions] reads: the values Home's actions act on. */
internal class HomeActionsInputs(
    val homeUiState: HomeUiState,
    val layoutMode: HomeLayoutMode,
    val context: Context,
    val coroutineScope: CoroutineScope,
    val widgetHosts: ClockWidgetHostCache,
)

/** Everything [HomeScreen][com.facetlauncher.app.ui.home.HomeScreen] can do, wired to the view model, the swipes and the route. */
internal fun homeScreenActions(
    viewModel: HomeViewModel,
    inputs: HomeActionsInputs,
    itemActions: HomeItemActions,
    swipe: HomeSwipeController,
    hooks: HomeRouteHooks,
    navigation: HomeNavigation,
): HomeScreenActions = HomeScreenActions(
    item = itemActions,
    clock = homeClockActions(viewModel, inputs, swipe, hooks, navigation),
    widget = homeClockWidgetActions(viewModel, inputs, swipe, hooks),
    media = HomeMediaActions(
        onPrevious = viewModel::onMediaPrevious,
        onPlayPause = viewModel::onMediaPlayPause,
        onNext = viewModel::onMediaNext,
        onOpen = viewModel::onMediaOpen,
        onOpenApp = viewModel::onMediaOpenApp,
    ),
    onEmptySpaceDoubleTap = viewModel::onEmptySpaceDoubleTap,
    onAppListBoundsChange = hooks.setAppListBounds,
    onClockPaneBoundsChange = hooks.setClockPaneBounds,
    onClockZoneBoundsChange = hooks.setClockZoneBounds,
)

private fun homeClockActions(
    viewModel: HomeViewModel,
    inputs: HomeActionsInputs,
    swipe: HomeSwipeController,
    hooks: HomeRouteHooks,
    navigation: HomeNavigation,
): HomeClockActions {
    val state = inputs.homeUiState
    val mode = inputs.layoutMode
    return HomeClockActions(
        onClockClick = { inputs.context.openClockApp() },
        onWeatherClick = hooks.openWeather,
        onWaterClick = viewModel::addWaterGlass,
        onWaterRemove = viewModel::removeWaterGlass,
        onBatteryClick = { inputs.context.openBatterySettings() },
        onClockStylesClick = { state.activeFacet?.let { navigation.toClockStyle(it.id) } },
        onClockAccessoriesClick = { state.activeFacet?.let { navigation.toClockAccessories(it.id) } },
        onNavigateToSettings = navigation.toSettings,
        onNavigateToFacetSettings = { state.activeFacet?.let { navigation.toFacetSettings(it.id) } },
        onOpenFacetCarousel = { inputs.coroutineScope.launch { swipe.facet.open() } },
        onWidgetStackClick = navigation.toClockStack,
        onReplaceWidgetClick = { state.visibleClockItem?.let { hooks.openClockWidgetPicker(it.id) } },
        onRemoveWidgetClick = {
            state.visibleClockItem?.let { item ->
                inputs.coroutineScope.launch { viewModel.clockWidgetFacet.remove(item.id) }
            }
        },
        onAddWidgetClick = {
            state.activeFacet?.let { if (it.showWidgetStack) hooks.openAddClockWidgetPicker(it.id) else hooks.askAboutHiddenWidgets(it.id) }
        },
        onEventClick = { event -> openCalendarEvent(inputs.context, event) },
        onZoneHeightCommit = { viewModel.onClockZoneHeightCommit(it, mode) },
        onBoxSizeCommit = { width, height -> viewModel.onClockBoxSizeCommit(width, height, mode) },
        onAlignmentChange = { viewModel.onClockAlignmentCommit(it, mode) },
        onAdjustModeChange = hooks.setAdjustMode,
        onDraggingHandleChange = hooks.setDraggingHandle,
        pageOffset = { swipe.clockPager.offset.value },
        pageAnchorIndex = { swipe.clockPager.anchorIndex },
        pageDragging = { swipe.clockPager.dragActive },
    )
}

private fun homeClockWidgetActions(
    viewModel: HomeViewModel,
    inputs: HomeActionsInputs,
    swipe: HomeSwipeController,
    hooks: HomeRouteHooks,
): HomeClockWidgetActions {
    return HomeClockWidgetActions(
        createHostView = inputs.widgetHosts::get,
        onSizeChange = viewModel.clockWidgetHost::updateSize,
        onSizeCommit = { widthDp, heightDp ->
            inputs.homeUiState.visibleClockItem?.let { item ->
                inputs.coroutineScope.launch { viewModel.clockWidgetFacet.commitSize(item.id, widthDp, heightDp, inputs.layoutMode) }
            }
        },
        onRemoveOrphan = {
            inputs.homeUiState.visibleClockItem?.let { item ->
                inputs.coroutineScope.launch { viewModel.clockWidgetFacet.remove(item.id) }
            }
        },
        onBoundsChange = hooks.setClockWidgetBounds,
        onNestedScrollStart = swipe.widgetScroll::start,
        onLeftoverScroll = swipe.widgetScroll::leftoverScroll,
        onNestedScrollStop = swipe.widgetScroll::stop,
        onLeftoverFling = swipe.widgetScroll::leftoverFling,
    )
}

/** Opens system Settings > Battery. */
private fun Context.openBatterySettings() {
    runCatching { startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * Opens the clock app: `ACTION_SHOW_ALARMS` only finds which package is the clock app, then that
 * package's own launcher entry opens. On some OEM builds the alarms intent itself lands on a narrow
 * alarms screen without the app's tabs. Every real clock app declares a launcher activity.
 */
private fun Context.openClockApp() {
    runCatching {
        Intent(AlarmClock.ACTION_SHOW_ALARMS).resolveActivity(packageManager)
            ?.packageName
            ?.let { packageManager.getLaunchIntentForPackage(it) }
            ?.let { startActivity(it) }
    }
}
