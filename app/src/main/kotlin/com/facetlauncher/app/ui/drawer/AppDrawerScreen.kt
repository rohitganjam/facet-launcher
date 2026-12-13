package com.facetlauncher.app.ui.drawer

import com.facetlauncher.app.ui.components.FrostSurface
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder as FolderIcon
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.toImmutableMap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.facetlauncher.app.R
import com.facetlauncher.app.data.WorkProfileInfo
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.AppListGridDisplayMode
import com.facetlauncher.app.data.model.AppProfile
import com.facetlauncher.app.data.model.AppStore
import com.facetlauncher.app.data.model.ContactConnection
import com.facetlauncher.app.data.model.ContactInfo
import com.facetlauncher.app.data.model.DrawerFolderDisplayMode
import com.facetlauncher.app.data.model.DrawerItem
import com.facetlauncher.app.data.model.Folder
import com.facetlauncher.app.data.model.DrawerListItemSize
import com.facetlauncher.app.data.model.DrawerPresentation
import com.facetlauncher.app.data.model.RecentlyInstalledPosition
import com.facetlauncher.app.data.model.SearchBarPosition
import com.facetlauncher.app.domain.GroupAppsByLetterUseCase
import com.facetlauncher.app.domain.RankBySearchRelevanceUseCase
import com.facetlauncher.app.domain.RecentlyChangedAppsUseCase
import com.facetlauncher.app.domain.RecentlyInstalledAppsUseCase
import com.facetlauncher.app.domain.GroupedItems
import com.facetlauncher.app.ui.components.AppContextMenu
import com.facetlauncher.app.ui.components.BackdropEdge
import com.facetlauncher.app.ui.components.OnWallpaper
import com.facetlauncher.app.ui.components.GroupChoice
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.ui.components.AppIcon
import com.facetlauncher.app.ui.components.HiddenAppBadge
import com.facetlauncher.app.ui.components.AppIconSize
import com.facetlauncher.app.ui.components.AppMenuNotifications
import com.facetlauncher.app.ui.components.BlockHomeSwipesWhileShown
import com.facetlauncher.app.ui.components.FolderContentsSheet
import com.facetlauncher.app.ui.components.FolderSheetHeaderAction
import com.facetlauncher.app.ui.components.FolderTileContextMenu
import com.facetlauncher.app.ui.components.NotificationBadge
import com.facetlauncher.app.ui.components.ProfileTab
import com.facetlauncher.app.ui.components.ProfileTabRow
import com.facetlauncher.app.ui.components.SwipeTabs
import com.facetlauncher.app.ui.components.TextActionButton
import com.facetlauncher.app.ui.components.TonalButton
import com.facetlauncher.app.ui.components.RecencyIcon
import com.facetlauncher.app.ui.components.RecentlyInstalledIcon
import com.facetlauncher.app.ui.components.longPressReleaseClickable
import com.facetlauncher.app.ui.components.label
import com.facetlauncher.app.ui.home.FolderTileGlyph
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.DrawerAppTextColor
import com.facetlauncher.app.ui.theme.DrawerHeaderTextColor
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.FACET_TRANSITION_DURATION_MS
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.FacetTransitionEasing
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.Scrim
import com.facetlauncher.app.ui.theme.Surface
import com.facetlauncher.app.ui.theme.SurfaceContainer
import com.facetlauncher.app.ui.theme.launcherSystemBarInsets
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TOUCH_ZONE_HEIGHT_FRACTION = 0.9f

/** The floating search button and its margins. */
private val SEARCH_BUTTON_CLEARANCE = 80.dp

/**
 * Was `34` — narrower than Android's own recommended minimum touch target of `48.dp` (this
 * project's own guideline value, see chat history), which made the edge genuinely hard to hit
 * reliably. The visible rail itself stays compact ([AlphabetRail]'s own `.width(34.dp)`) — only
 * this invisible catching area grows, so the touch target is more forgiving without the letters
 * themselves looking any wider.
 */
private const val EDGE_ZONE_WIDTH_DP = 48

/**
 * App Drawer — List (`1h`) or Grid (`1i`) presentation, per Settings. Search
 * (`1j`) text-filters the list and is reached from the header, a bottom bar or a floating button (Settings' "Search
 * position"); the header's ⋮ opens the drawer's own sheet.
 * Alphabet-jump covers both the right rail (F7) and, always, the same behavior from a left-edge
 * gesture zone (F8) — no second rail is rendered on the left, it's the same touch behavior from
 * a different edge. Both zones span 90% of the drawer height; the visible rail itself wraps its
 * own (much shorter) content height and sits centered within that zone — a touch above/below
 * the rail's actual letters still clamps to the nearest end letter rather than requiring
 * pixel-precise placement — see [letterAt].
 *
 * The rail, its drag/band-clamping logic, and the letter-grouping computation ([GroupAppsByLetterUseCase])
 * are identical for both presentations — only the terminal scroll call (into a [LazyListState] or
 * [LazyGridState]) and the tile-rendering differ, since a flat "1 header + N per-app items"
 * sequence indexes the same way regardless of how those items are laid out visually.
 */
/** How opaque the drawer's theme tint is while there is no wallpaper copy to frost (with one it is frosted glass instead). */
private const val DRAWER_TINT_OPACITY = 0.75f

@Composable
fun AppDrawerScreen(
    apps: ImmutableList<AppInfo>,
    modifier: Modifier = Modifier,
    /** Every genuine Work Profile currently on this device — see [com.facetlauncher.app.ui.launcher.LauncherUiState.workProfiles]'s own doc for why this isn't just inferred from [apps]. One tab per entry, in addition to the always-present Personal tab (which also carries [AppProfile.OTHER] apps — an unclassifiable profile, like an OEM clone/dual-app profile, badged but not split into its own tab). */
    workProfiles: ImmutableList<WorkProfileInfo> = persistentListOf(),
    listState: LazyListState = rememberLazyListState(),
    gridState: LazyGridState = rememberLazyGridState(),
    /** Search results' own scroll position — distinct from [listState]/[gridState] (the browse-mode lists), so the caller's swipe-down-to-close nested scroll connection can tell whether the *visible* list is actually at its top while searching. */
    searchListState: LazyListState = rememberLazyListState(),
    actions: DrawerItemActions = DrawerItemActions(),
    appearance: DrawerAppearance = DrawerAppearance(),
    query: String = "",
    onQueryChange: (String) -> Unit = {},
    searchBar: DrawerSearchBarConfig = DrawerSearchBarConfig(),
    searchSources: DrawerSearchSources = DrawerSearchSources(),
    appMenuNotifications: AppMenuNotifications = AppMenuNotifications.None,
    /**
     * The full folder library — both the long-press "Add to folder" row's candidate list and,
     * per [DrawerAppearance.folderDisplayMode], the browse-mode content this screen renders as its own drawer
     * entries. `null`/empty either way just means no folders exist yet.
     */
    folderCandidates: ImmutableList<Folder>? = null,
    /** True while the drawer itself is open/opening (caller's own `isDrawerOpen`). Used only to reset the connections sheet once the drawer is fully closed — see the `LaunchedEffect` below. */
    isDrawerOpen: Boolean = true,
    /** Injected into `DrawerViewModel`; the default serves previews and tests, which have none. */
    listUseCases: DrawerListUseCases = DrawerListUseCases(RankBySearchRelevanceUseCase(), GroupAppsByLetterUseCase(), RecentlyInstalledAppsUseCase(), RecentlyChangedAppsUseCase()),
) {
    val categories = rememberDrawerCategories(apps, appearance.groups, query)
    val browse = rememberDrawerBrowseModel(
        apps = categories.browseApps,
        workProfiles = workProfiles,
        query = query,
        folderCandidates = folderCandidates,
        presentation = appearance.presentation,
        folderDisplayMode = appearance.folderDisplayMode,
        recentlyInstalledPosition = appearance.recentlyInstalledPosition,
        listUseCases = listUseCases,
        searchSignals = searchSources.searchSignals,
        hiddenApps = searchSources.hiddenApps,
    )
    val focusManager = LocalFocusManager.current
    val connectionsSheet = rememberConnectionsSheet(searchSources.onRequestConnections, isDrawerOpen)

    // The search sheet owns Back while open: it closes and returns to the drawer, which keeps its own BackHandler.
    val search = rememberSearchSheet(searchBar.focusRequest, isDrawerOpen, onQueryChange)

    var optionsOpen by remember { mutableStateOf(false) }
    // The screen stays composed while the drawer is closed, so the sheet is closed with it.
    LaunchedEffect(isDrawerOpen) { if (!isDrawerOpen) optionsOpen = false }

    // Outer Box so the connections sheet can overlay the entire screen.
    Box(modifier = modifier.fillMaxSize()) {
        // Edge-to-edge is enforced unconditionally at this app's targetSdk (36) — without this, the
        // drawer's content (notably a TOP search bar) draws straight under the status bar/notch.
        FrostSurface(SurfaceContainer.copy(alpha = DRAWER_TINT_OPACITY), modifier = Modifier.fillMaxSize()) {
Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(launcherSystemBarInsets()),
        ) {
            DrawerHeader(
                title = categories.selected?.label() ?: stringResource(R.string.drawer_heading_apps),
                config = searchBar,
                onSearch = search.show,
                onMore = { optionsOpen = true },
                onSearchIconPlace = { search.origin.value = it },
            )

            // Browse-mode only — hidden entirely on a device with no Work Profile, so this is a genuine
            // no-op for the common case.
            if (workProfiles.isNotEmpty()) {
                DrawerProfileTabRow(
                    tabs = browse.tabs,
                    selected = browse.selectedTab,
                    onSelect = browse.onSelectTab,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            val floating = searchBar.position == SearchBarPosition.FLOATING
            val shown = if (floating) appearance.copy(bottomClearance = SEARCH_BUTTON_CLEARANCE) else appearance
            DrawerBrowseArea(
                categories, browse, DrawerBrowseInputs(apps, workProfiles, folderCandidates, shown, actions, appMenuNotifications, listUseCases), listState, gridState,
                searchOpen = search.isOpen,
                onFloatingSearch = search.show.takeIf { floating },
                modifier = Modifier.weight(1f),
            )

            DrawerGroupBar(categories, actions.onReorderGroups)

            if (searchBar.position == SearchBarPosition.BOTTOM) DrawerSearchBar(search.show)
        }
}

        DrawerSearchSheet(
            visible = search.isOpen,
            onClose = search.close,
            exitInstantly = search.closedOffScreen,
            onOpenSettings = searchBar.onOpenSearchSettings,
            revealOrigin = { search.origin.value },
            query = query,
            onQueryChange = onQueryChange,
            barPosition = searchBar.position,
            apps = apps,
            searchResultApps = browse.searchResultApps,
            searchListState = searchListState,
            appearance = appearance,
            actions = actions,
            sources = searchSources,
            appMenuNotifications = appMenuNotifications,
            folderCandidates = folderCandidates,
            listUseCases = listUseCases,
            // Closing the keyboard here (not just clearing text-field focus): the user was very likely still typing.
            onContactClick = { focusManager.clearFocus(); connectionsSheet.open(it) },
        )

        ContactConnectionsOverlay(connectionsSheet.contact, connectionsSheet.connections, connectionsSheet.dismiss, connectionsSheet.closedOffScreen)

        if (optionsOpen) DrawerOptionsSheet(searchBar, onDismiss = { optionsOpen = false })
    }
}

/** The browse list, with the Floating position's search button over its bottom corner. */
@Composable
private fun DrawerBrowseArea(
    categories: DrawerCategories,
    browse: DrawerBrowseModel,
    inputs: DrawerBrowseInputs,
    listState: LazyListState,
    gridState: LazyGridState,
    searchOpen: Boolean,
    onFloatingSearch: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        // The sheet is modal: hide the list from accessibility (and tests) while it is open.
        val swipesProfiles = inputs.workProfiles.isNotEmpty() && !searchOpen && inputs.appearance.presentation != DrawerPresentation.PAGES
        DrawerGroupSlide(
            keys = categories.keys,
            selected = categories.content?.id,
            // The group arriving takes over the drawer's own scroll states, which it must find at the top.
            // Not scrollToItem, which waits for a layout the list or grid not in use never has.
            onArrive = {
                listState.requestScrollToItem(0)
                gridState.requestScrollToItem(0)
            },
            modifier = Modifier.fillMaxSize().then(if (searchOpen) Modifier.clearAndSetSemantics {} else Modifier),
        ) { group, settled ->
            DrawerGroupPage(group, settled, categories, browse, inputs, listState, gridState, swipesProfiles)
        }
        if (onFloatingSearch != null) {
            // Inset from the end so it stays clear of the alphabet rail.
            DrawerSearchButton(onFloatingSearch, Modifier.align(Alignment.BottomEnd).padding(end = EDGE_ZONE_WIDTH_DP.dp, bottom = 12.dp))
        }
    }
}

/** One group's apps: the selected group's are [browse], another sliding past builds its own. */
@Composable
private fun DrawerGroupPage(
    group: Long?,
    settled: Boolean,
    categories: DrawerCategories,
    browse: DrawerBrowseModel,
    inputs: DrawerBrowseInputs,
    listState: LazyListState,
    gridState: LazyGridState,
    swipesProfiles: Boolean,
) {
    val selected = group == categories.content?.id
    val apps = remember(inputs.apps, inputs.appearance.groups, group) {
        val groups = inputs.appearance.groups
        if (groups == null || group == null) inputs.apps else inputs.apps.filter { groups.groupOfApp[it.packageName] == group }.toImmutableList()
    }
    val groupInputs = remember(inputs, apps) { inputs.withApps(apps) }
    val model = if (selected) {
        browse
    } else {
        rememberDrawerBrowseModel(
            apps = apps,
            workProfiles = inputs.workProfiles,
            query = "",
            folderCandidates = inputs.folderCandidates,
            presentation = inputs.appearance.presentation,
            folderDisplayMode = inputs.appearance.folderDisplayMode,
            recentlyInstalledPosition = inputs.appearance.recentlyInstalledPosition,
            listUseCases = inputs.listUseCases,
            fixedTab = browse.selectedTab,
        )
    }
    val ownListState = rememberLazyListState()
    val ownGridState = rememberLazyGridState()
    DrawerTabsPager(
        model,
        groupInputs,
        if (settled) listState else ownListState,
        if (settled) gridState else ownGridState,
        enabled = selected && swipesProfiles,
        modifier = Modifier.fillMaxSize(),
    )
}

/** The Smart groups bar; nothing in any other layout. */
@Composable
private fun DrawerGroupBar(categories: DrawerCategories, onReorder: (List<Long>) -> Unit) {
    if (categories.tabs.isEmpty()) return
    OnWallpaper(BackdropEdge.BOTTOM) {
        DrawerCategoryTabBar(
            tabs = categories.tabs,
            selected = categories.selected,
            onSelect = categories.onSelect,
            onScrubbingChange = categories.onScrubbingChange,
            onReorder = { ids ->
                // Pinned, or an untouched selection (the first tab) would pass to whichever group is moved there.
                categories.selected?.let(categories.onSelect)
                onReorder(ids)
            },
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 20.dp),
        )
    }
}

/** How long a sliding finger has to stay on a group before its apps are shown. */
private const val SCRUB_REST_MS = 100L

/**
 * The Categories layout's tabs and apps; with any other layout the tabs are empty and [browseApps] is every app. [selected] is the
 * tab picked, [content] the group whose apps show: the same, except while a finger slides along the bar without resting.
 */
@Stable
private class DrawerCategories(
    val tabs: ImmutableList<DrawerGroup>,
    val selected: DrawerGroup?,
    val content: DrawerGroup?,
    val onSelect: (DrawerGroup) -> Unit,
    val onScrubbingChange: (Boolean) -> Unit,
    val browseApps: ImmutableList<AppInfo>,
) {
    val keys: ImmutableList<Long> = tabs.map { it.id }.toImmutableList()
}

@Composable
private fun rememberDrawerCategories(apps: ImmutableList<AppInfo>, groups: DrawerGroups?, query: String): DrawerCategories {
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val tabs = remember(apps, groups) {
        groups?.let { g ->
            val used = apps.mapNotNullTo(mutableSetOf()) { g.groupOfApp[it.packageName] }
            g.groups.filter { it.id in used }.toImmutableList()
        } ?: persistentListOf()
    }
    // The tab last picked while it still has apps, else the first one.
    val selected = tabs.firstOrNull { it.id == selectedId } ?: tabs.firstOrNull()
    // Building a group's apps for every tab a finger passes over drops frames, so a slide waits for it to rest.
    var scrubbing by remember { mutableStateOf(false) }
    var restedId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(selected?.id, scrubbing) {
        if (scrubbing) delay(SCRUB_REST_MS)
        restedId = selected?.id
    }
    val content = if (scrubbing) tabs.firstOrNull { it.id == restedId } ?: selected else selected
    // Searching looks through every app, so only browsing is scoped to the tab.
    val browseApps = remember(apps, groups, content, query) {
        if (groups == null || content == null || query.isNotBlank()) apps else apps.filter { groups.groupOfApp[it.packageName] == content.id }.toImmutableList()
    }
    return DrawerCategories(tabs, selected, content, { selectedId = it.id }, { scrubbing = it }, browseApps)
}

/** Whether the search sheet is open and how to open or close it; closing also clears the query. */
@Stable
private class SearchSheetState(
    val isOpen: Boolean,
    val closedOffScreen: Boolean,
    val show: () -> Unit,
    val close: () -> Unit,
    /** The header's search icon, in root coordinates. */
    val origin: MutableState<Offset>,
)

@Composable
private fun rememberSearchSheet(focusRequest: Int, isDrawerOpen: Boolean, onQueryChange: (String) -> Unit): SearchSheetState {
    var open by remember { mutableStateOf(false) }
    // Closed because the drawer closed: the sheet is off screen, and its own slide out would bring it back into view.
    var closedOffScreen by remember { mutableStateOf(false) }
    val clearQuery by rememberUpdatedState(onQueryChange)
    val close = { open = false; clearQuery("") }
    val show = { closedOffScreen = false; open = true }
    LaunchedEffect(focusRequest) { if (focusRequest > 0) show() }
    // The screen stays composed while the drawer is closed, so reset the sheet then.
    LaunchedEffect(isDrawerOpen) { if (!isDrawerOpen) { closedOffScreen = true; close() } }
    val origin = remember { mutableStateOf(Offset.Unspecified) }
    return SearchSheetState(open, closedOffScreen, show, close, origin)
}

/** The connections sheet's state: the contact it is open for and that contact's ways to reach them. */
@Stable
private class ConnectionsSheet(
    val contact: ContactInfo?,
    val connections: ImmutableList<ContactConnection>,
    val open: (ContactInfo) -> Unit,
    val dismiss: () -> Unit,
    val closedOffScreen: Boolean,
)

/**
 * Hoisted to the screen (not down in the results) so the sheet can overlay the whole drawer. The screen never leaves composition
 * when the drawer closes (it is only translated off-screen), so it is reset once the drawer is closed. Home closes the drawer
 * around it, so the sheet slides out with the drawer rather than on its own.
 */
@Composable
private fun rememberConnectionsSheet(onRequestConnections: suspend (ContactInfo) -> List<ContactConnection>, isDrawerOpen: Boolean): ConnectionsSheet {
    var contact by remember { mutableStateOf<ContactInfo?>(null) }
    var connections by remember { mutableStateOf<ImmutableList<ContactConnection>>(persistentListOf()) }
    val currentOnRequestConnections by rememberUpdatedState(onRequestConnections)
    LaunchedEffect(contact) {
        val selected = contact
        connections = if (selected != null) currentOnRequestConnections(selected).toImmutableList() else persistentListOf()
    }
    var closedOffScreen by remember { mutableStateOf(false) }
    LaunchedEffect(isDrawerOpen) {
        if (!isDrawerOpen) { closedOffScreen = true; contact = null }
    }
    return ConnectionsSheet(contact, connections, open = { closedOffScreen = false; contact = it }, dismiss = { contact = null }, closedOffScreen)
}

/** Browse mode: the app list or grid with the alphabet rail beside it, the left-edge jump zone and the rail's selection popup. */
@Composable
private fun BoxScope.DrawerBrowseBody(
    browse: DrawerBrowseModel,
    listState: LazyListState,
    gridState: LazyGridState,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
    folderCandidates: ImmutableList<Folder>?,
) {
    val coroutineScope = rememberCoroutineScope()
    var draggingSelection by remember { mutableStateOf<RailSelection?>(null) }
    var railHeightPx by remember { mutableFloatStateOf(0f) }
    val isGrid = appearance.presentation.isGrid
    val isPages = appearance.presentation == DrawerPresentation.PAGES
    val pagedItems = remember(browse.groupedItems, browse.pinnedFolders, appearance.folderDisplayMode) {
        pagedGridItems(browse.groupedItems.groups.values.flatten(), browse.pinnedFolders, appearance.folderDisplayMode).toImmutableList()
    }
    var pageSize by remember { mutableIntStateOf(Int.MAX_VALUE) }
    val pagerState = rememberPagerState { drawerPageCount(pagedItems.size, pageSize) }

    // The pure index math lives in [railScrollTarget]; this only scrolls there.
    fun onRailSelectionChanged(selection: RailSelection?) {
        draggingSelection = selection
        val target = selection?.let {
            railScrollTarget(
                selection = it,
                presentation = appearance.presentation,
                groupedItems = browse.groupedItems,
                folderDisplayMode = appearance.folderDisplayMode,
                pinnedFolderCount = browse.pinnedFolders.size,
                recentlyInstalledPosition = appearance.recentlyInstalledPosition,
                recentlyInstalledOffset = browse.recentlyInstalledOffset,
            )
        } ?: return
        coroutineScope.launch {
            when {
                isPages -> pagerState.scrollToPage(drawerPageOfIndex(target, pageSize))
                isGrid -> gridState.scrollToItem(target)
                else -> listState.scrollToItem(target)
            }
        }
    }

    val itemLetters = remember(browse.groupedItems) { itemLettersOf(browse.groupedItems) }
    val railLetter = (draggingSelection as? RailSelection.Letter)?.letter
    CompositionLocalProvider(LocalRailLetter provides railLetter) {
    Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        if (isPages) {
            DrawerPagedGridContent(
                items = pagedItems,
                itemLetters = itemLetters,
                pagerState = pagerState,
                onPageSizeChange = { pageSize = it },
                appearance = appearance,
                actions = actions,
                appMenuNotifications = appMenuNotifications,
                folderCandidates = folderCandidates,
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("drawer_grid"),
            )
        } else if (isGrid) {
            DrawerGridContent(
                groupedItems = browse.groupedItems,
                pinnedFolders = browse.pinnedFolders,
                gridState = gridState,
                appearance = appearance,
                actions = actions,
                appMenuNotifications = appMenuNotifications,
                folderCandidates = folderCandidates,
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("drawer_grid"),
            )
        } else {
            DrawerListContent(
                groupedItems = browse.groupedItems,
                pinnedFolders = browse.pinnedFolders,
                recentlyInstalledApps = browse.recentlyInstalledApps,
                listState = listState,
                appearance = appearance,
                actions = actions,
                appMenuNotifications = appMenuNotifications,
                folderCandidates = folderCandidates,
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("drawer_list"),
            )
        }
        LetterJumpZone(
            letters = browse.railLetters,
            activeSelection = draggingSelection,
            folderPosition = browse.railFolderPosition,
            recentlyInstalledPosition = browse.railRecentlyInstalledPosition,
            onSelectionChange = ::onRailSelectionChanged,
            showRail = true,
            railHeightPx = railHeightPx,
            onRailHeightMeasure = { railHeightPx = it },
            modifier = Modifier.testTag("alphabet_rail"),
        )
    }
    }

    LetterJumpZone(
        letters = browse.railLetters,
        activeSelection = draggingSelection,
        folderPosition = browse.railFolderPosition,
        recentlyInstalledPosition = browse.railRecentlyInstalledPosition,
        onSelectionChange = ::onRailSelectionChanged,
        showRail = false,
        railHeightPx = railHeightPx,
        onRailHeightMeasure = {},
        modifier = Modifier.align(Alignment.CenterStart).testTag("left_edge_letter_jump_zone"),
        requireDrag = true,
    )

    draggingSelection?.let { RailSelectionIndicator(it, Modifier.align(Alignment.Center)) }
}

/** The popup naming the letter, folder glyph or "Recently installed" glyph the rail is currently on. A fixed footprint, so a wide letter like "W" doesn't resize it versus a narrow one like "I". */
@Composable
private fun RailSelectionIndicator(selection: RailSelection, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .testTag("alphabet_rail_indicator")
            .background(color = Surface.copy(alpha = 0.92f), shape = RoundedCornerShape(20.dp))
            .size(width = 96.dp, height = 64.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (selection) {
            // displayMedium, not FacetType.clock — that's fixed ExtraLight/SansSerif regardless of the user's font setting, and reads thin next to the icons.
            is RailSelection.Letter -> Text(text = selection.letter, style = MaterialTheme.typography.displayMedium, color = Accent)
            RailSelection.Folders -> Icon(
                imageVector = Icons.Outlined.FolderIcon,
                contentDescription = stringResource(R.string.app_picker_tab_folders),
                tint = Accent,
                modifier = Modifier.size(40.dp),
            )
            RailSelection.RecentlyInstalled -> Icon(
                imageVector = RecencyIcon,
                contentDescription = stringResource(R.string.drawer_recently_installed_label),
                tint = Accent,
                modifier = Modifier.size(40.dp),
            )
        }
    }
}

/** Phase 9's connections sheet — a scrim and a slide-up-from-bottom sheet over the whole drawer while [contact] is set. */
@Composable
private fun BoxScope.ContactConnectionsOverlay(
    contact: ContactInfo?,
    connections: ImmutableList<ContactConnection>,
    onDismiss: () -> Unit,
    exitInstantly: Boolean,
) {
    // Drags on the sheet belong to its own list; without this the drawer's pull-to-close takes a downward drag before the list can scroll back up.
    if (contact != null) BlockHomeSwipesWhileShown()
    AnimatedVisibility(
        visible = contact != null,
        enter = fadeIn(animationSpec = tween(240)),
        exit = if (exitInstantly) ExitTransition.None else fadeOut(animationSpec = tween(240)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Scrim)
                .testTag("contact_connections_scrim")
                .clickable(onClick = onDismiss),
        )
    }
    AnimatedVisibility(
        visible = contact != null,
        enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(FACET_TRANSITION_DURATION_MS, easing = FacetTransitionEasing)),
        exit = if (exitInstantly) {
            ExitTransition.None
        } else {
            slideOutVertically(targetOffsetY = { it }, animationSpec = tween(FACET_TRANSITION_DURATION_MS, easing = FacetTransitionEasing))
        },
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        contact?.let { shown ->
            val context = LocalContext.current
            ContactConnectionsSheet(
                contactName = shown.displayName,
                connections = connections,
                onConnectionClick = { intent ->
                    runCatching { context.startActivity(intent) }
                    onDismiss()
                },
                onViewContactClick = {
                    val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, shown.id)
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    onDismiss()
                },
            )
        }
    }
}

/** A tab's stable id, for its test tag and for a swipe to find the next one. */
private fun DrawerTab.key() = when (this) {
    DrawerTab.Personal -> "personal"
    is DrawerTab.Work -> "work_${handle.hashCode()}"
}

/** Keeps a tab swipe off the letter rail. */
private val DRAWER_TAB_SWIPE_END_EXCLUSION = 48.dp

/** What a browse body needs besides its model, bundled so the neighbouring tab can build its own. */
@Immutable
private class DrawerBrowseInputs(
    val apps: ImmutableList<AppInfo>,
    val workProfiles: ImmutableList<WorkProfileInfo>,
    val folderCandidates: ImmutableList<Folder>?,
    val appearance: DrawerAppearance,
    val actions: DrawerItemActions,
    val appMenuNotifications: AppMenuNotifications,
    val listUseCases: DrawerListUseCases,
) {
    fun withApps(shown: ImmutableList<AppInfo>) = DrawerBrowseInputs(shown, workProfiles, folderCandidates, appearance, actions, appMenuNotifications, listUseCases)
}

/** The browse list with profile tabs: a swipe slides to the next tab, whose list is already there beside it. */
@Composable
private fun DrawerTabsPager(
    browse: DrawerBrowseModel,
    inputs: DrawerBrowseInputs,
    listState: LazyListState,
    gridState: LazyGridState,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    SwipeTabs(
        keys = browse.tabs.map { it.key() },
        selected = browse.selectedTab.key(),
        onSelect = { key -> browse.tabs.firstOrNull { it.key() == key }?.let(browse.onSelectTab) },
        modifier = modifier,
        enabled = enabled,
        endExclusion = DRAWER_TAB_SWIPE_END_EXCLUSION,
    ) { key ->
        val tab = browse.tabs.firstOrNull { it.key() == key } ?: browse.selectedTab
        if (tab == browse.selectedTab) {
            Box(Modifier.fillMaxSize()) { DrawerBrowseBody(browse, listState, gridState, inputs.appearance, inputs.actions, inputs.appMenuNotifications, inputs.folderCandidates) }
        } else {
            NeighbourDrawerBody(tab, inputs)
        }
    }
}

/** A tab's list as it would show if selected, drawn beside the current one while swiping; it has its own scroll position. */
@Composable
private fun NeighbourDrawerBody(tab: DrawerTab, inputs: DrawerBrowseInputs) {
    val model = rememberDrawerBrowseModel(
        apps = inputs.apps,
        workProfiles = inputs.workProfiles,
        query = "",
        folderCandidates = inputs.folderCandidates,
        presentation = inputs.appearance.presentation,
        folderDisplayMode = inputs.appearance.folderDisplayMode,
        recentlyInstalledPosition = inputs.appearance.recentlyInstalledPosition,
        listUseCases = inputs.listUseCases,
        fixedTab = tab,
    )
    Box(Modifier.fillMaxSize()) {
        DrawerBrowseBody(model, rememberLazyListState(), rememberLazyGridState(), inputs.appearance, inputs.actions, inputs.appMenuNotifications, inputs.folderCandidates)
    }
}

/** Personal/Work switcher shown above the app list only when a Work Profile exists: the shared [ProfileTabRow]. */
@Composable
private fun DrawerProfileTabRow(tabs: ImmutableList<DrawerTab>, selected: DrawerTab, onSelect: (DrawerTab) -> Unit, modifier: Modifier = Modifier) {
    val personalLabel = stringResource(R.string.drawer_tab_personal)
    val items = remember(tabs, personalLabel) { tabs.map { ProfileTab(it.key(), if (it is DrawerTab.Work) it.label else personalLabel) }.toImmutableList() }
    ProfileTabRow(
        tabs = items,
        selectedKey = selected.key(),
        onSelect = { key -> tabs.firstOrNull { it.key() == key }?.let(onSelect) },
        tagPrefix = "drawer_profile_tab_",
        modifier = modifier,
    )
}

/**
 * Search-mode results (`1j`): apps first (top [MAX_APP_SEARCH_RESULTS], presentation-aware —
 * rows for List, tiles for Grid, no letter headers either way), then a contacts section — never
 * shown at all when [contacts] wasn't even queried (F6 disabled or `READ_CONTACTS` denied; the
 * caller passes an empty list in that case, which reads identically to "no matches" from here,
 * exactly matching the `4p` mockup's own "denied → app results only" annotation). Both sections
 * are capped independently, no "N more" affordance. The `4q` empty state shows only when *both*
 * are empty. Apps render with the exact same [showLabels]/[itemSize] the Drawer's own browse-mode
 * grid/list uses — search used to always render at a fixed base size/label visibility regardless
 * of those settings, which read as a different, unrelated screen (see chat history). Contacts stay
 * list-form regardless of [presentation] (grid doesn't apply to them), but also honor [itemSize].
 */
@Composable
internal fun DrawerSearchResults(
    query: String,
    apps: ImmutableList<AppInfo>,
    listState: LazyListState,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    sources: DrawerSearchSources,
    onClearSearch: () -> Unit,
    appMenuNotifications: AppMenuNotifications,
    folderCandidates: ImmutableList<Folder>?,
    onContactClick: (ContactInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val hasContactsSection = sources.contacts.isNotEmpty() || sources.showContactsPermissionPrompt || sources.showContactsSettingPrompt
    if (apps.isEmpty() && sources.settingsEntries.isEmpty() && !hasContactsSection) {
        DrawerSearchEmptyState(
            query = query,
            appStore = sources.appStore,
            onAppStoreSearch = { store ->
                focusManager.clearFocus()
                sources.onAppStoreSearchClick(store, query)
            },
            onClearSearch = onClearSearch,
            modifier = modifier,
        )
        return
    }
    LazyColumn(state = listState, modifier = modifier.padding(horizontal = 24.dp)) {
        if (apps.isNotEmpty()) {
            appsSection(apps, appearance, actions, appMenuNotifications, folderCandidates)
        }
        if (hasContactsSection) {
            contactsSection(sources, appearance, onContactClick)
        }
        if (sources.settingsEntries.isNotEmpty()) {
            item { SearchSectionHeader(R.string.drawer_search_section_settings) }
            item {
                SettingsResultsGrid(sources.settingsEntries, appearance) { entry ->
                    focusManager.clearFocus()
                    sources.onSettingsEntryClick(entry)
                }
            }
        }
    }
}

/** The apps section: its header, then the matches as tiles (Grid) or rows (List). */
private fun LazyListScope.appsSection(
    apps: ImmutableList<AppInfo>,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
    folderCandidates: ImmutableList<Folder>?,
) {
    item { SearchSectionHeader(R.string.drawer_search_section_apps) }
    if (appearance.presentation.isGrid) {
        item { SearchAppsGrid(apps, appearance, actions, appMenuNotifications, folderCandidates) }
    } else {
        items(apps, key = { "app_" + it.packageName + it.activityName + it.userHandle.hashCode() }) { app ->
            DrawerAppRow(
                app = app,
                onClick = { actions.onAppClick(app) },
                appearance = appearance,
                badgeCount = appearance.badgeCounts[app.packageName],
                appMenuNotifications = appMenuNotifications,
                actions = actions,
                folderCandidates = folderCandidates,
            )
        }
    }
}

/** A small label above one section of the search results. */
@Composable
internal fun SearchSectionHeader(@StringRes textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.labelSmall,
        color = DrawerHeaderTextColor,
        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
    )
}

/** The contacts section: its header, the permission or setting prompt when one applies, then the matching contacts. */
private fun LazyListScope.contactsSection(
    sources: DrawerSearchSources,
    appearance: DrawerAppearance,
    onContactClick: (ContactInfo) -> Unit,
) {
    item { SearchSectionHeader(R.string.drawer_search_section_contacts) }
    if (sources.showContactsPermissionPrompt) {
        item { ContactsAccessStrip(onClick = sources.onContactsPermissionPromptClick, modifier = Modifier.padding(bottom = 4.dp)) }
    } else if (sources.showContactsSettingPrompt) {
        item { ContactsSettingOffStrip(onClick = sources.onContactsSettingPromptClick, modifier = Modifier.padding(bottom = 4.dp)) }
    }
    if (sources.contacts.isNotEmpty()) {
        item { ContactResultsGrid(sources.contacts, appearance, onContactClick) }
    }
}

/** Matching apps as tiles in the same column count as the browse grid; no fixed row height, the browse grid's "fill N screen rows" doesn't apply here. */
@Composable
internal fun SearchAppsGrid(
    apps: ImmutableList<AppInfo>,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
    folderCandidates: ImmutableList<Folder>?,
    maxRows: Int = Int.MAX_VALUE,
) {
    SearchTileGrid(apps, appearance, maxRows = maxRows) { app ->
        DrawerGridTile(
            app = app,
            onClick = { actions.onAppClick(app) },
            appearance = appearance,
            badgeCount = appearance.badgeCounts[app.packageName],
            appMenuNotifications = appMenuNotifications,
            actions = actions,
            folderCandidates = folderCandidates,
        )
    }
}

/**
 * Same dashed-strip styling as Home's empty Recents hint (`HomeSlots.kt`'s `UsageListHint`), drawn with the Drawer's own
 * `Ink`/`Muted`/`Accent`. Shown in
 * place of contacts search results while `READ_CONTACTS` isn't granted (see
 * `DrawerViewModel.showContactsPermissionPrompt`'s doc for the exact condition).
 */
@Composable
private fun ContactsAccessStrip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("drawer_contacts_access_strip")
            .drawerDashedBorder(color = Ink.copy(alpha = 0.16f), cornerRadius = 10.dp)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.drawer_contacts_access_needed),
            style = MaterialTheme.typography.bodyMedium,
            color = Muted,
            modifier = Modifier.weight(1f),
        )
        Text(text = stringResource(R.string.open_settings), style = MaterialTheme.typography.bodyMedium, color = Accent)
    }
}

/**
 * Same dashed-strip styling as [ContactsAccessStrip], for the opposite gap: `READ_CONTACTS` is
 * already granted (e.g. via Settings → Permissions) but the "Search contacts" toggle itself is
 * off. Tapping turns the setting on directly (see `DrawerViewModel.enableContactSearch`) — no
 * system Settings round-trip needed since the permission is already in hand.
 */
@Composable
private fun ContactsSettingOffStrip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("drawer_contacts_setting_off_strip")
            .drawerDashedBorder(color = Ink.copy(alpha = 0.16f), cornerRadius = 10.dp)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.drawer_contacts_search_off),
            style = MaterialTheme.typography.bodyMedium,
            color = Muted,
            modifier = Modifier.weight(1f),
        )
        Text(text = stringResource(R.string.permission_turn_on), style = MaterialTheme.typography.bodyMedium, color = Accent)
    }
}

internal fun Modifier.drawerDashedBorder(color: Color, cornerRadius: androidx.compose.ui.unit.Dp, strokeWidth: androidx.compose.ui.unit.Dp = 1.dp): Modifier = drawBehind {
    drawRoundRect(
        color = color,
        style = Stroke(width = strokeWidth.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(cornerRadius.toPx()),
    )
}

/** `4q` — shown when a search matches nothing at all: offers to search [appStore] for the query, then to clear it. */
@Composable
private fun DrawerSearchEmptyState(
    query: String,
    appStore: AppStore?,
    onAppStoreSearch: (AppStore) -> Unit,
    onClearSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = Icons.Default.SearchOff, contentDescription = null, tint = Muted, modifier = Modifier.size(32.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text(text = stringResource(R.string.drawer_search_no_matches, query), style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(18.dp))
        if (appStore != null) {
            TonalButton(
                text = stringResource(appStore.searchLabelRes()),
                onClick = { onAppStoreSearch(appStore) },
                modifier = Modifier.testTag("drawer_search_app_store"),
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        TextActionButton(
            text = stringResource(R.string.drawer_search_clear),
            onClick = onClearSearch,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("drawer_search_clear"),
        )
    }
}

@StringRes
private fun AppStore.searchLabelRes(): Int = when (this) {
    AppStore.PLAY_STORE -> R.string.drawer_search_play_store
    AppStore.OTHER_STORE -> R.string.drawer_search_app_store
    AppStore.WEB -> R.string.drawer_search_play_store_web
}

/**
 * Touch zone for letter-jump, 90% of the drawer height (right edge always; left edge when F8
 * is on). A touch anywhere in the zone maps onto [letters] (or, when [folderPosition] isn't
 * [RailFolderPosition.NONE], the folder glyph at that end) via [railSelectionAt], clamped to the
 * visible rail's own (content-sized, much shorter) band — computed from [railHeightPx], which
 * the right-edge zone measures from its actual rendered [AlphabetRail] (folder glyph included)
 * and reports via [onRailHeightMeasure] so the left-edge zone (gesture-only, no visible rail of
 * its own) can use the same band. Only the right-edge zone renders the visible [AlphabetRail]
 * ([showRail]).
 */
@Composable
private fun LetterJumpZone(
    letters: ImmutableList<String>,
    activeSelection: RailSelection?,
    onSelectionChange: (RailSelection?) -> Unit,
    showRail: Boolean,
    railHeightPx: Float,
    onRailHeightMeasure: (Float) -> Unit,
    modifier: Modifier = Modifier,
    folderPosition: RailFolderPosition = RailFolderPosition.NONE,
    recentlyInstalledPosition: RailFolderPosition = RailFolderPosition.NONE,
    requireDrag: Boolean = false,
) {
    var zoneHeightPx by remember { mutableFloatStateOf(0f) }

    fun selectionFor(y: Float): RailSelection? {
        val bandTop = (zoneHeightPx - railHeightPx) / 2f
        return railSelectionAt(
            y = y,
            bandTopPx = bandTop,
            bandBottomPx = bandTop + railHeightPx,
            letters = letters,
            folderPosition = folderPosition,
            recentlyInstalledPosition = recentlyInstalledPosition,
        )
    }

    Box(
        modifier = modifier
            .fillMaxHeight(TOUCH_ZONE_HEIGHT_FRACTION)
            .width(EDGE_ZONE_WIDTH_DP.dp)
            .onSizeChanged { zoneHeightPx = it.height.toFloat() }
            // The right rail (requireDrag=false) jumps straight to a letter on the initial down
            // (awaitFirstDown, no slop wait) — this makes it feel responsive. The left edge
            // (requireDrag=true) requires a drag past the system's touch-slop threshold before
            // activating, preventing accidental jumps from simple touches.
            .pointerInput(letters, folderPosition, recentlyInstalledPosition, requireDrag) {
                if (requireDrag) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            onSelectionChange(selectionFor(offset.y))
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            onSelectionChange(selectionFor(change.position.y))
                        },
                        onDragEnd = { onSelectionChange(null) },
                        onDragCancel = { onSelectionChange(null) }
                    )
                } else {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        onSelectionChange(selectionFor(down.position.y))
                        var tracking = true
                        while (tracking) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (change != null && change.pressed) {
                                change.consume()
                                onSelectionChange(selectionFor(change.position.y))
                            } else {
                                tracking = false
                            }
                        }
                        onSelectionChange(null)
                    }
                }
            },
    ) {
        if (showRail) {
            AlphabetRail(
                letters = letters,
                activeLetter = (activeSelection as? RailSelection.Letter)?.letter,
                folderPosition = folderPosition,
                folderActive = activeSelection is RailSelection.Folders,
                recentlyInstalledPosition = recentlyInstalledPosition,
                recentlyInstalledActive = activeSelection is RailSelection.RecentlyInstalled,
                modifier = Modifier
                    .align(Alignment.Center)
                    .onSizeChanged { onRailHeightMeasure(it.height.toFloat()) },
            )
        }
    }
}

@Composable
private fun DrawerListContent(
    groupedItems: GroupedItems<DrawerItem>,
    pinnedFolders: ImmutableList<Folder>,
    recentlyInstalledApps: ImmutableList<AppInfo>,
    listState: LazyListState,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
    folderCandidates: ImmutableList<Folder>?,
    modifier: Modifier = Modifier,
) {
    val folderDisplayMode = appearance.folderDisplayMode
    val recentlyInstalledPosition = appearance.recentlyInstalledPosition
    val pinnedFolderContent: LazyListScope.() -> Unit = {
        drawerFolderSection(pinnedFolders, appearance, actions, appMenuNotifications)
    }
    val recentlyInstalledContent: LazyListScope.() -> Unit = {
        recentlyInstalledSection(recentlyInstalledApps, appearance, actions, appMenuNotifications)
    }
    LazyColumn(
        state = listState,
        // Left inset (48dp) lines rows up with where the search bar's own content starts. No
        // right inset — this content already sits in a weight(1f) slot next to LetterJumpZone
        // (see chat history), so its own right edge already stops exactly at the rail's touch
        // zone; an extra end padding here just left an empty gap between the two.
        modifier = modifier.padding(start = 48.dp, top = 4.dp),
        contentPadding = PaddingValues(bottom = 16.dp + appearance.bottomClearance),
    ) {
        if (recentlyInstalledPosition == RecentlyInstalledPosition.SHOW_FIRST) recentlyInstalledContent()
        if (folderDisplayMode == DrawerFolderDisplayMode.SHOW_FIRST) pinnedFolderContent()
        letterGroups(groupedItems, appearance, actions, appMenuNotifications, folderCandidates)
        if (folderDisplayMode == DrawerFolderDisplayMode.SHOW_LAST) pinnedFolderContent()
        if (recentlyInstalledPosition == RecentlyInstalledPosition.SHOW_LAST) recentlyInstalledContent()
    }
}

/** The "Recently installed" category, when there are apps for it: the icon header, then its one row. */
private fun LazyListScope.recentlyInstalledSection(
    apps: ImmutableList<AppInfo>,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
) {
    if (apps.isEmpty()) return
    item(key = "header_recently_installed") { DrawerRecentlyInstalledHeader() }
    item(key = "recently_installed") {
        DrawerRecentlyInstalledRow(apps, appearance, actions, appMenuNotifications)
    }
}

/** The alphabetical content: a letter header, then its apps (and, in `INLINE` folder mode, folders), for every letter. */
private fun LazyListScope.letterGroups(
    groupedItems: GroupedItems<DrawerItem>,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
    folderCandidates: ImmutableList<Folder>?,
) {
    for ((letter, itemsInGroup) in groupedItems.groups) {
        item(key = "header_$letter") {
            Text(
                text = letter,
                style = MaterialTheme.typography.labelSmall,
                color = DrawerHeaderTextColor,
                modifier = railDimModifier(letter)
                    .padding(top = 14.dp, bottom = 4.dp)
                    .testTag("header_$letter"),
            )
        }
        items(itemsInGroup, key = { it.itemKey() }) { item ->
            Box(railDimModifier(letter)) {
            when (item) {
                is DrawerItem.AppEntry -> DrawerAppRow(
                    app = item.app,
                    onClick = { actions.onAppClick(item.app) },
                    appearance = appearance,
                    badgeCount = appearance.badgeCounts[item.app.packageName],
                    appMenuNotifications = appMenuNotifications,
                    actions = actions,
                    folderCandidates = folderCandidates,
                )
                is DrawerItem.FolderEntry -> DrawerFolderRow(item.folder, appearance, actions, appMenuNotifications)
            }
            }
        }
    }
}

/** Each item's letter group, by [itemKey]; pinned folders and other items outside the groups have none. */
internal fun itemLettersOf(groupedItems: GroupedItems<DrawerItem>): ImmutableMap<String, String> =
    groupedItems.groups.flatMap { (letter, items) -> items.map { it.itemKey() to letter } }.toMap().toImmutableMap()

/** The letter the rail finger is on, or null when it isn't in use; items of other letters dim while it is set. */
@Suppress("CompositionLocalAllowlist") // Read by every list and grid item; threading it as a parameter would touch them all.
internal val LocalRailLetter = compositionLocalOf<String?> { null }

private const val RAIL_DIMMED_ALPHA = 0.25f

/** Dims an item under [letter] while the rail points at a different letter, and eases back when the finger lifts. */
@Composable
internal fun railDimModifier(letter: String): Modifier {
    val active = LocalRailLetter.current
    val alpha by animateFloatAsState(if (active == null || active == letter) 1f else RAIL_DIMMED_ALPHA, label = "railDim")
    return Modifier.graphicsLayer { this.alpha = alpha }
}

/** Stable per-item [LazyColumn]/[LazyVerticalGrid] key, shared by browse-mode's letter-grouped and pinned-folder sections. */
internal fun DrawerItem.itemKey(): String = when (this) {
    is DrawerItem.AppEntry -> app.packageName + app.activityName + app.userHandle.hashCode()
    is DrawerItem.FolderEntry -> "folder_${folder.id}"
}

/** [DrawerFolderDisplayMode.SHOW_FIRST]/`SHOW_LAST`'s pinned section — its own "Folders" header (List only; Grid renders no headers at all, same as the lettered content) followed by every folder, outside alphabetical order. A no-op when [folders] is empty, so callers don't need to gate on [DrawerFolderDisplayMode] themselves beyond picking where to call it. */
private fun LazyListScope.drawerFolderSection(
    folders: List<Folder>,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
) {
    if (folders.isEmpty()) return
    item(key = "header_folders") {
        Text(
            text = stringResource(R.string.app_picker_tab_folders),
            style = MaterialTheme.typography.labelSmall,
            color = DrawerHeaderTextColor,
            modifier = Modifier
                .padding(top = 14.dp, bottom = 4.dp)
                .testTag("header_folders"),
        )
    }
    items(folders, key = { "folder_${it.id}" }) { folder ->
        DrawerFolderRow(folder, appearance, actions, appMenuNotifications)
    }
}

/** The "Recently installed" category's own section header — icon-only (no label, unlike [drawerFolderSection]'s text "Folders" header), same [MaterialTheme.typography.labelSmall]/[DrawerHeaderTextColor]/padding treatment as a letter header. */
@Composable
private fun DrawerRecentlyInstalledHeader(modifier: Modifier = Modifier) {
    val glyphSize = with(LocalDensity.current) { MaterialTheme.typography.labelSmall.fontSize.toDp() }
    Icon(
        imageVector = RecencyIcon,
        contentDescription = null,
        tint = DrawerHeaderTextColor,
        modifier = modifier
            .padding(top = 14.dp, bottom = 4.dp)
            .size(glyphSize)
            .testTag("header_recently_installed"),
    )
}

/**
 * The "Recently installed" category — always the very first row, List-only, above even a
 * `SHOW_FIRST` folder section. A virtual item, not a real [Folder]: no long-press menu, just
 * tap-to-open. Reuses [FolderContentsSheet] via a synthetic `Folder(id = -1L, ...)` with
 * [FolderSheetHeaderAction.None] (no "Rename") and `showRecencyBadge = true`.
 */
@Composable
private fun DrawerRecentlyInstalledRow(
    apps: ImmutableList<AppInfo>,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
    modifier: Modifier = Modifier,
) {
    val itemSize = appearance.listItemSize
    var sheetOpen by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .clickable(onClick = { sheetOpen = true })
                .testTag("drawer_recently_installed_row")
                .padding(horizontal = 8.dp, vertical = itemSize.verticalPaddingDp.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RecentlyInstalledIcon(size = AppIconSize.forRow(itemSize))
            Text(
                text = stringResource(R.string.drawer_recently_installed_label),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = appearance.labelFontWeight),
                color = DrawerAppTextColor,
            )
        }
        if (sheetOpen) {
            FolderContentsSheet(
                folder = Folder(id = -1L, name = stringResource(R.string.drawer_recently_installed_label), apps = apps),
                onDismissRequest = { sheetOpen = false },
                onAppClick = actions.onAppClick,
                presentation = DrawerPresentation.LIST,
                onRemoveFromFolder = { _, _ -> },
                headerAction = FolderSheetHeaderAction.None,
                showRecencyBadge = true,
                appMenuNotifications = appMenuNotifications,
                onAppInfo = actions.onAppInfo,
            )
        }
    }
}

/** The Drawer's own folder row — [DrawerAppRow]'s layout/styling (icon size from [itemSize], [DrawerAppTextColor]/`bodyLarge` label) with [FolderTileGlyph] standing in for [AppIcon] and [FolderContentsSheet]/[FolderTileContextMenu] standing in for [AppContextMenu], mirroring [com.facetlauncher.app.ui.home.FolderRow]'s identical relationship to [com.facetlauncher.app.ui.home.AppRow] on Home. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerFolderRow(
    folder: Folder,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
    modifier: Modifier = Modifier,
) {
    val itemSize = appearance.listItemSize
    val labelFontWeight = appearance.labelFontWeight
    var sheetOpen by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .longPressReleaseClickable(onClick = { sheetOpen = true }, onLongPress = { menuExpanded = true })
                .testTag("drawer_folder_row_${folder.id}")
                .padding(horizontal = 8.dp, vertical = itemSize.verticalPaddingDp.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FolderTileGlyph(folder = folder, size = AppIconSize.forRow(itemSize))
            Text(text = folder.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = labelFontWeight), color = DrawerAppTextColor)
        }
        if (sheetOpen) {
            FolderContentsSheet(
                folder = folder,
                onDismissRequest = { sheetOpen = false },
                onAppClick = actions.onAppClick,
                presentation = DrawerPresentation.LIST,
                onRemoveFromFolder = actions.onRemoveFromFolder,
                headerAction = FolderSheetHeaderAction.Rename(onRename = actions.onRenameFolder),
                appMenuNotifications = appMenuNotifications,
                onAppInfo = actions.onAppInfo,
            )
        }
        FolderTileContextMenu(
            folder = folder,
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            onRename = actions.onRenameFolder,
            onRequestQuickAddState = actions.onRequestFolderQuickAddState,
            onFavoritesAction = actions.onFolderFavoritesAction,
            onDockAction = actions.onFolderDockAction,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerAppRow(
    app: AppInfo,
    onClick: () -> Unit,
    appearance: DrawerAppearance,
    badgeCount: Int?,
    appMenuNotifications: AppMenuNotifications,
    actions: DrawerItemActions,
    folderCandidates: ImmutableList<Folder>?,
    modifier: Modifier = Modifier,
) {
    val itemSize = appearance.listItemSize
    val labelFontWeight = appearance.labelFontWeight
    var menuExpanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // Large/16dp (MaterialTheme.shapes.large — see CLAUDE.md's shape table, which
                // names this the "navigation drawers" token) clips the ripple/press state to a
                // rounded rect instead of a full-bleed rectangle (see chat history).
                .clip(MaterialTheme.shapes.large)
                .longPressReleaseClickable(onClick = onClick, onLongPress = { menuExpanded = true })
                .testTag("drawer_app_row_${app.packageName}")
                // Base 6dp vertical padding plus the selected size tier's extra (0/8/16dp) — see
                // DrawerListItemSize's own doc (see chat history).
                .padding(horizontal = 8.dp, vertical = itemSize.verticalPaddingDp.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (appearance.showIcons) {
                // Icon grows alongside the row height for Regular/Spacious (see
                // DrawerListItemSize's own doc) — corner radius follows from size via AppIcon's
                // own M3 shape-scale default, not a hand-picked ratio (see chat history).
                AppIcon(
                    icon = app.icon,
                    monochromeIcon = app.monochromeIcon,
                    fromIconPack = app.iconFromPack,
                    size = AppIconSize.forRow(itemSize),
                    contentDescription = null,
                    isWorkApp = app.profile == AppProfile.WORK,
                    isOtherProfileApp = app.profile == AppProfile.OTHER,
                    isHiddenApp = app.isHiddenResult,
                )
            }
            Text(text = app.label, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = labelFontWeight), color = DrawerAppTextColor)
            // With icons off there is no corner for the mark.
            if (app.isHiddenResult && !appearance.showIcons) HiddenAppBadge(size = 16.dp)
            if (badgeCount != null && badgeCount > 0) NotificationBadge(count = badgeCount, style = appearance.notificationBadgeStyle)
        }
        AppContextMenu(
            app = app,
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            appMenuNotifications = appMenuNotifications,
            onOpenApp = actions.onAppClick,
            onAppInfo = actions.onAppInfo,
            onRequestQuickAddState = actions.onRequestQuickAddState,
            onFavoritesAction = actions.onFavoritesAction,
            onDockAction = actions.onDockAction,
            folderCandidates = folderCandidates,
            onCreateFolder = actions.onCreateFolder,
            onAddToFolder = actions.onAddToFolder,
            drawerPresentation = DrawerPresentation.LIST,
            groupChoice = groupChoiceFor(app, appearance, actions),
        )
    }
}

internal val GRID_CONTENT_TOP_PADDING = 4.dp
private val GRID_CONTENT_BOTTOM_PADDING = 16.dp
internal val GRID_VERTICAL_SPACING = 20.dp
internal val GRID_HORIZONTAL_SPACING = 2.dp
internal val GRID_START_PADDING = 36.dp

/**
 * Grid layout (`1i`): [density]-driven columns, icons `44×44`/`13dp` corners, centered label
 * beneath. Unlike List, Grid renders no letter headers — a continuous grid of all apps in
 * alphabetical order, not visually grouped. The alphabet rail still works: dragging to a letter
 * scrolls to that letter's *first item* ([GroupedItems.firstAppIndexForLetter]) rather than a
 * header row, since there's no header to scroll to. [pinnedFolders] follows the same no-header
 * rule when [folderDisplayMode] pins it to either end — just N folder tiles, no "Folders" label
 * (List's equivalent section gets one only because List already headers every letter group too).
 *
 * The column and row counts come from [density] and the viewport size ([drawerGridColumns],
 * [drawerGridRows]), so the same setting suits a phone, a foldable and a tablet. The rows divide
 * the *viewport* height into equal-height rows — each tile is given exactly that height, so a
 * whole number of rows always fits the visible area regardless of how many apps there are. The
 * grid still scrolls past that computed row height when there are more apps than fit.
 */
@Composable
private fun DrawerGridContent(
    groupedItems: GroupedItems<DrawerItem>,
    pinnedFolders: ImmutableList<Folder>,
    gridState: LazyGridState,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
    folderCandidates: ImmutableList<Folder>?,
    modifier: Modifier = Modifier,
) {
    val density = appearance.gridDensity
    val folderDisplayMode = appearance.folderDisplayMode
    val items = remember(groupedItems) { groupedItems.groups.values.flatten() }
    val itemLetters = remember(groupedItems) { itemLettersOf(groupedItems) }
    BoxWithConstraints(modifier = modifier) {
        val availableHeight = maxHeight - GRID_CONTENT_TOP_PADDING - GRID_CONTENT_BOTTOM_PADDING
        val columns = drawerGridColumns(maxWidth - GRID_START_PADDING, density)
        val rows = drawerGridRows(availableHeight, density)
        val rowHeight = ((availableHeight - GRID_VERTICAL_SPACING * (rows - 1)) / rows).coerceAtLeast(0.dp)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            // No right inset — same reasoning as DrawerListContent's identical fix (see chat
            // history): this content is already in a weight(1f) slot next to LetterJumpZone, so
            // its right edge already stops exactly at the rail's touch zone.
            contentPadding = PaddingValues(start = GRID_START_PADDING, top = GRID_CONTENT_TOP_PADDING, bottom = GRID_CONTENT_BOTTOM_PADDING + appearance.bottomClearance),
            verticalArrangement = Arrangement.spacedBy(GRID_VERTICAL_SPACING),
            horizontalArrangement = Arrangement.spacedBy(GRID_HORIZONTAL_SPACING),
        ) {
            if (folderDisplayMode == DrawerFolderDisplayMode.SHOW_FIRST) {
                drawerFolderTiles(pinnedFolders, columns, rowHeight, appearance, actions, appMenuNotifications)
            }
            items(items, key = { it.itemKey() }) { item ->
                DrawerGridCell(item, columns, rowHeight, appearance, actions, appMenuNotifications, folderCandidates, itemLetters[item.itemKey()].orEmpty())
            }
            if (folderDisplayMode == DrawerFolderDisplayMode.SHOW_LAST) {
                drawerFolderTiles(pinnedFolders, columns, rowHeight, appearance, actions, appMenuNotifications)
            }
        }
    }
}

/** One grid cell: an app tile or a folder tile, [rowHeight] tall. Shared by the scrolling grid and the paged one. */
@Composable
internal fun DrawerGridCell(
    item: DrawerItem,
    columns: Int,
    rowHeight: Dp,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
    folderCandidates: ImmutableList<Folder>?,
    letter: String,
    modifier: Modifier = Modifier,
) {
    val dimmed = modifier.then(railDimModifier(letter))
    when (item) {
        is DrawerItem.AppEntry -> DrawerGridTile(
            app = item.app,
            onClick = { actions.onAppClick(item.app) },
            appearance = appearance,
            badgeCount = appearance.badgeCounts[item.app.packageName],
            appMenuNotifications = appMenuNotifications,
            actions = actions,
            folderCandidates = folderCandidates,
            modifier = dimmed.height(rowHeight),
        )
        is DrawerItem.FolderEntry -> DrawerFolderTile(
            folder = item.folder,
            appearance = appearance,
            actions = actions,
            appMenuNotifications = appMenuNotifications,
            gridColumns = columns,
            modifier = dimmed.height(rowHeight),
        )
    }
}

/** [DrawerGridContent]'s pinned-folder tiles — no header (see [DrawerGridContent]'s own doc), just the tiles themselves at [rowHeight]. */
private fun LazyGridScope.drawerFolderTiles(
    folders: List<Folder>,
    gridColumns: Int,
    rowHeight: Dp,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
) {
    items(folders, key = { "folder_${it.id}" }) { folder ->
        DrawerFolderTile(folder, appearance, actions, appMenuNotifications, gridColumns, railDimModifier("").height(rowHeight))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerGridTile(
    app: AppInfo,
    onClick: () -> Unit,
    appearance: DrawerAppearance,
    badgeCount: Int?,
    appMenuNotifications: AppMenuNotifications,
    actions: DrawerItemActions,
    folderCandidates: ImmutableList<Folder>?,
    modifier: Modifier = Modifier,
) {
    val labelFontWeight = appearance.labelFontWeight
    var menuExpanded by remember { mutableStateOf(false) }
    // `modifier` carries DrawerGridContent's explicit per-row height; fillMaxWidth centres the icon in its cell.
    // The context menu is a sheet in its own window, so it takes no space inside this Column.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .longPressReleaseClickable(onClick = onClick, onLongPress = { menuExpanded = true })
            .testTag("drawer_grid_tile_${app.packageName}")
            .padding(top = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        // The row height can exceed the icon+label's own height — center them within it.
        verticalArrangement = Arrangement.Center,
    ) {
        AppIcon(
            icon = app.icon,
            monochromeIcon = app.monochromeIcon,
            fromIconPack = app.iconFromPack,
            size = AppIconSize.scaled(),
            contentDescription = null,
            notificationCount = badgeCount,
            badgeStyle = appearance.notificationBadgeStyle,
            isWorkApp = app.profile == AppProfile.WORK,
            isOtherProfileApp = app.profile == AppProfile.OTHER,
            isHiddenApp = app.isHiddenResult,
        )
        if (appearance.showLabels) {
            Spacer(modifier = Modifier.height(7.dp))
            Text(
                text = app.label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = labelFontWeight),
                color = DrawerAppTextColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AppContextMenu(
            app = app,
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            appMenuNotifications = appMenuNotifications,
            onOpenApp = actions.onAppClick,
            onAppInfo = actions.onAppInfo,
            onRequestQuickAddState = actions.onRequestQuickAddState,
            onFavoritesAction = actions.onFavoritesAction,
            onDockAction = actions.onDockAction,
            folderCandidates = folderCandidates,
            onCreateFolder = actions.onCreateFolder,
            onAddToFolder = actions.onAddToFolder,
            drawerPresentation = DrawerPresentation.GRID,
            groupChoice = groupChoiceFor(app, appearance, actions),
        )
    }
}

/** [DrawerGridTile]'s folder counterpart — [FolderTileGlyph] instead of [AppIcon] (no badge slot, folders don't carry notification counts), [FolderContentsSheet]/[FolderTileContextMenu] instead of [AppContextMenu]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerFolderTile(
    folder: Folder,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
    /** The drawer grid's column count, which the folder's own grid matches. */
    gridColumns: Int,
    modifier: Modifier = Modifier,
) {
    val labelFontWeight = appearance.labelFontWeight
    var sheetOpen by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    // See DrawerGridTile: the sheets are separate windows, so they sit inside the Column.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .longPressReleaseClickable(onClick = { sheetOpen = true }, onLongPress = { menuExpanded = true })
            .testTag("drawer_grid_folder_tile_${folder.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        FolderTileGlyph(folder = folder, size = AppIconSize.scaled())
        if (appearance.showLabels) {
            Spacer(modifier = Modifier.height(7.dp))
            Text(
                text = folder.name,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = labelFontWeight),
                color = DrawerAppTextColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (sheetOpen) {
            FolderContentsSheet(
                folder = folder,
                onDismissRequest = { sheetOpen = false },
                onAppClick = actions.onAppClick,
                presentation = DrawerPresentation.GRID,
                gridColumns = gridColumns,
                gridDisplayMode = if (appearance.showLabels) AppListGridDisplayMode.ICONS_AND_TEXT else AppListGridDisplayMode.ICONS,
                onRemoveFromFolder = actions.onRemoveFromFolder,
                headerAction = FolderSheetHeaderAction.Rename(onRename = actions.onRenameFolder),
                appMenuNotifications = appMenuNotifications,
                onAppInfo = actions.onAppInfo,
            )
        }
        FolderTileContextMenu(
            folder = folder,
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            onRename = actions.onRenameFolder,
            onRequestQuickAddState = actions.onRequestFolderQuickAddState,
            onFavoritesAction = actions.onFolderFavoritesAction,
            onDockAction = actions.onFolderDockAction,
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Preview(name = "Dark", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AppDrawerScreenPreview() {
    FacetLauncherTheme {
        AppDrawerScreen(
            apps = ('A'..'Z').flatMap { letter ->
                listOf(
                    AppInfo(
                        packageName = "com.example.$letter",
                        activityName = ".Main",
                        label = "$letter App",
                        icon = null,
                    ),
                )
            }.toImmutableList(),
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Preview(name = "Dark", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AppDrawerScreenGridPreview() {
    FacetLauncherTheme {
        AppDrawerScreen(
            apps = ('A'..'Z').flatMap { letter ->
                listOf(
                    AppInfo(
                        packageName = "com.example.$letter",
                        activityName = ".Main",
                        label = "$letter App",
                        icon = null,
                    ),
                )
            }.toImmutableList(),
            appearance = DrawerAppearance(presentation = DrawerPresentation.GRID),
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 400)
@Preview(name = "Dark", showBackground = true, widthDp = 390, heightDp = 400, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DrawerSearchEmptyStatePreview() {
    FacetLauncherTheme {
        DrawerSearchEmptyState(query = "duolingo", appStore = AppStore.PLAY_STORE, onAppStoreSearch = {}, onClearSearch = {})
    }
}

/** The menu's Category row, only in the Smart groups layout. */
private fun groupChoiceFor(app: AppInfo, appearance: DrawerAppearance, actions: DrawerItemActions): GroupChoice? =
    appearance.groups?.takeIf { it.groups.isNotEmpty() }?.let { g ->
        GroupChoice(g.groups, g.groupOfApp[app.packageName] ?: g.groups.first().id) { actions.onSetAppGroup(app, it) }
    }
