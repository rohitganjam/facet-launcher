package com.facetlauncher.app.ui.drawer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.ContactInfo
import com.facetlauncher.app.data.model.SettingsSearchEntry
import com.facetlauncher.app.data.model.DrawerGridDensity
import com.facetlauncher.app.data.model.DrawerPresentation
import com.facetlauncher.app.data.model.Folder
import com.facetlauncher.app.data.model.SearchBarPosition
import com.facetlauncher.app.ui.components.BlockHomeSwipesWhileShown
import com.facetlauncher.app.ui.components.AppMenuNotifications
import com.facetlauncher.app.ui.components.DismissOnHomePress
import com.facetlauncher.app.ui.components.GlassTint
import com.facetlauncher.app.ui.components.LocalWallpaperFrost
import com.facetlauncher.app.ui.theme.FACET_TRANSITION_DURATION_MS
import com.facetlauncher.app.ui.theme.FacetTransitionEasing
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.LocalIsDarkTheme
import com.facetlauncher.app.ui.theme.Surface
import com.facetlauncher.app.ui.theme.SurfaceContainer
import com.facetlauncher.app.ui.theme.SystemBarsBackdrop
import com.facetlauncher.app.ui.theme.SystemBarsCover
import com.facetlauncher.app.ui.theme.SystemBarsCoverEffect
import com.facetlauncher.app.ui.theme.launcherSystemBarInsets
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** The sheet is always a grid: the drawer's own density when the drawer is a grid, else Regular. */
internal fun DrawerAppearance.forSearchSheet(): DrawerAppearance = copy(
    presentation = DrawerPresentation.GRID,
    gridDensity = if (presentation.isGrid) gridDensity else DrawerGridDensity.REGULAR,
)

/** Rows of tiles each suggestion section shows. */
private const val SUGGESTION_ROWS = 2

/**
 * The search sheet: slides in from the edge the search bar is on, over a scrim. Before anything is typed it suggests
 * recently installed or updated, frequently used and last used apps as a grid; once typing, it shows the search results,
 * always as a grid at the drawer's grid density (Regular when the drawer is a list). Back and the scrim close it, returning to the drawer.
 * Home leaves it open so it slides out with the drawer, which resets it once off screen.
 */
@Composable
internal fun DrawerSearchSheet(
    visible: Boolean,
    onClose: () -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    barPosition: SearchBarPosition,
    apps: ImmutableList<AppInfo>,
    searchResultApps: ImmutableList<AppInfo>,
    searchListState: LazyListState,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    sources: DrawerSearchSources,
    appMenuNotifications: AppMenuNotifications,
    folderCandidates: ImmutableList<Folder>?,
    listUseCases: DrawerListUseCases,
    onContactClick: (ContactInfo) -> Unit,
    modifier: Modifier = Modifier,
    /** No slide out: set when the drawer has already carried the sheet off screen. */
    exitInstantly: Boolean = false,
    /** Opens the Search screen from the field; `null` leaves its icon out. */
    onOpenSettings: (() -> Unit)? = null,
    /** Where the header's search icon is, which the sheet grows out of in the Top position. */
    revealOrigin: () -> Offset = { Offset.Unspecified },
) {
    val focusManager = LocalFocusManager.current
    val close = {
        focusManager.clearFocus()
        onClose()
    }
    BackHandler(enabled = visible, onBack = close)
    // Home closes the drawer around the sheet: hold the keyboard's padding so the field rides out with it instead of dropping.
    var heldImeBottomPx by remember { mutableStateOf<Int?>(null) }
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    DismissOnHomePress(enabled = visible) { heldImeBottomPx = ime.getBottom(density) }
    LaunchedEffect(visible) { if (!visible) heldImeBottomPx = null }
    val imeInsets = heldImeBottomPx?.let { WindowInsets(bottom = it) } ?: ime
    if (visible) BlockHomeSwipesWhileShown()

    val atBottom = barPosition != SearchBarPosition.TOP
    if (visible) SearchSheetBarsCover(atBottom)
    val openSpec = tween<IntOffset>(SEARCH_OPEN_DURATION_MS, easing = FacetTransitionEasing)
    val closeSpec = tween<IntOffset>(FACET_TRANSITION_DURATION_MS, easing = FacetTransitionEasing)
    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(visible = visible, enter = fadeIn(), exit = if (exitInstantly) ExitTransition.None else fadeOut()) { SheetScrim(close) }
        AnimatedVisibility(
            visible = visible,
            // The Top position has no slide: revealFrom animates it.
            enter = bottomSheetEnter(atBottom, openSpec),
            exit = bottomSheetExit(atBottom && !exitInstantly, closeSpec),
            modifier = Modifier.align(if (atBottom) Alignment.BottomCenter else Alignment.TopCenter),
        ) {
            val shape = if (atBottom) {
                RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            } else {
                RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
            }
            val reveal = revealFrom(revealOrigin, enabled = !atBottom, instantExit = exitInstantly)
            Column(
                modifier = reveal
                    .fillMaxWidth()
                    .fillMaxSize(0.92f)
                    .clip(shape)
                    .background(SurfaceContainer)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .windowInsetsPadding(launcherSystemBarInsets())
                    .windowInsetsPadding(imeInsets)
                    .testTag("drawer_search_sheet"),
            ) {
                // Enter opens the top result in the order the results are shown: the first app, else the first contact, else the first setting.
                val openTopResult: () -> Unit = {
                    openSearchResult(topSearchResult(query, searchResultApps, sources.contacts, sources.settingsEntries), actions, sources, onContactClick, focusManager)
                }
                val openSettings = onOpenSettings?.let { open ->
                    {
                        focusManager.clearFocus()
                        open()
                    }
                }
                val field = @Composable { SheetSearchField(query, onQueryChange, close, onSubmit = { openTopResult() }, openSettings) }
                if (!atBottom) field()
                SheetBody(
                    query, onQueryChange, apps, searchResultApps, searchListState, appearance, actions, sources,
                    appMenuNotifications, folderCandidates, listUseCases, onContactClick, Modifier.weight(1f),
                )
                if (atBottom) field()
            }
        }
    }
}

/** Search results once something is typed, the suggestion sections before. */
@Composable
private fun SheetBody(
    query: String,
    onQueryChange: (String) -> Unit,
    apps: ImmutableList<AppInfo>,
    searchResultApps: ImmutableList<AppInfo>,
    searchListState: LazyListState,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    sources: DrawerSearchSources,
    appMenuNotifications: AppMenuNotifications,
    folderCandidates: ImmutableList<Folder>?,
    listUseCases: DrawerListUseCases,
    onContactClick: (ContactInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        if (query.isNotBlank()) {
            DrawerSearchResults(
                query = query,
                apps = searchResultApps,
                listState = searchListState,
                appearance = appearance.forSearchSheet(),
                actions = actions,
                sources = sources,
                onClearSearch = { onQueryChange("") },
                appMenuNotifications = appMenuNotifications,
                folderCandidates = folderCandidates,
                onContactClick = onContactClick,
                modifier = Modifier.fillMaxSize().testTag("drawer_search_results"),
            )
        } else {
            SearchSuggestions(apps, appearance, actions, sources, appMenuNotifications, folderCandidates, listUseCases, searchListState)
        }
    }
}

private val SHEET_SCRIM = Color.Black.copy(alpha = 0.4f)

/** The sheet lies behind the bar at its own end; the other bar sits over the scrim, on the frosted drawer. */
@Composable
private fun SearchSheetBarsCover(atBottom: Boolean) {
    val frost = LocalWallpaperFrost.current?.luma(LocalIsDarkTheme.current)
    val scrim = GlassTint(brightness = 0f, wash = SHEET_SCRIM)
    SystemBarsCoverEffect(
        if (atBottom) {
            SystemBarsCover(SystemBarsBackdrop.WALLPAPER, SystemBarsBackdrop.THEME_SURFACE, statusBarWallpaperIsDark = frost?.behindStatusBarIsDark(scrim))
        } else {
            SystemBarsCover(SystemBarsBackdrop.THEME_SURFACE, SystemBarsBackdrop.WALLPAPER, navigationBarWallpaperIsDark = frost?.behindNavigationBarIsDark(scrim))
        },
    )
}

@Composable
private fun SheetScrim(onClose: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(SHEET_SCRIM)
            .pointerInput(Unit) { detectTapGestures { onClose() } }
            .testTag("drawer_search_scrim"),
    )
}

/** The three suggestion sections, as grids. */
@Composable
private fun SearchSuggestions(
    apps: ImmutableList<AppInfo>,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    sources: DrawerSearchSources,
    appMenuNotifications: AppMenuNotifications,
    folderCandidates: ImmutableList<Folder>?,
    listUseCases: DrawerListUseCases,
    listState: LazyListState,
) {
    // Held as first seen, so tiles don't move while the sheet shows or closes; taken late only if nothing was ready.
    var usage by remember { mutableStateOf(sources.usageSuggestions) }
    if (usage == UsageSuggestions()) usage = sources.usageSuggestions

    // Keep only entries the drawer itself lists (not a vaulted or Private Space app).
    val listed = remember(apps) { apps.mapTo(HashSet()) { it.listKey } }
    val recentChanges = remember(apps) { listUseCases.recentlyChanged(apps).toImmutableList() }
    val frequent = remember(usage, listed) { usage.frequent.filter { it.listKey in listed }.toImmutableList() }
    val lastUsed = remember(usage, listed) { usage.lastUsed.filter { it.listKey in listed }.toImmutableList() }
    val gridAppearance = appearance.forSearchSheet()

    LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp).testTag("drawer_search_suggestions")) {
        suggestionSection(R.string.drawer_search_section_recent_changes, recentChanges, gridAppearance, actions, appMenuNotifications, folderCandidates)
        suggestionSection(R.string.drawer_search_section_frequent, frequent, gridAppearance, actions, appMenuNotifications, folderCandidates)
        suggestionSection(R.string.drawer_search_section_last_used, lastUsed, gridAppearance, actions, appMenuNotifications, folderCandidates)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.suggestionSection(
    titleRes: Int,
    apps: ImmutableList<AppInfo>,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
    folderCandidates: ImmutableList<Folder>?,
) {
    if (apps.isEmpty()) return
    item(key = "header_$titleRes") { SearchSectionHeader(titleRes) }
    item(key = "grid_$titleRes") {
        SearchAppsGrid(
            apps = apps,
            appearance = appearance,
            actions = actions,
            appMenuNotifications = appMenuNotifications,
            folderCandidates = folderCandidates,
            maxRows = SUGGESTION_ROWS,
        )
    }
}

/** The sheet's own field: focused as it opens, a back arrow to close, a clear button once something is typed, and Enter to [onSubmit]. */
@Composable
private fun SheetSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    onSubmit: () -> Unit,
    onOpenSettings: (() -> Unit)?,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(CircleShape)
            .background(Surface),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose, modifier = Modifier.testTag("drawer_search_sheet_back")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.content_description_back), tint = Muted)
        }
        TextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.app_picker_search_apps)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onSubmit() }),
            colors = TextFieldDefaults.colors(
                unfocusedContainerColor = Surface,
                focusedContainerColor = Surface,
                unfocusedIndicatorColor = Accent.copy(alpha = 0f),
                focusedIndicatorColor = Accent.copy(alpha = 0f),
            ),
            modifier = Modifier.weight(1f).focusRequester(focusRequester).testTag("drawer_search_field"),
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.drawer_search_clear), tint = Muted)
            }
        }
        if (onOpenSettings != null) {
            IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("drawer_search_settings")) {
                Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.drawer_search_options), tint = Muted)
            }
        }
    }
}

/** What Enter opens in the search sheet. */
internal sealed interface TopSearchResult {
    data class App(val app: AppInfo) : TopSearchResult
    data class Contact(val contact: ContactInfo) : TopSearchResult
    data class Setting(val entry: SettingsSearchEntry) : TopSearchResult
}

/**
 * The first result for [query] in the order the sheet shows them (apps, then contacts, then settings), or `null` for a blank query or when nothing
 * matches, so a search that finds only a contact or a setting still opens it on Enter.
 */
internal fun topSearchResult(
    query: String,
    apps: List<AppInfo>,
    contacts: List<ContactInfo>,
    settings: List<SettingsSearchEntry>,
): TopSearchResult? = when {
    query.isBlank() -> null
    apps.isNotEmpty() -> TopSearchResult.App(apps.first())
    contacts.isNotEmpty() -> TopSearchResult.Contact(contacts.first())
    settings.isNotEmpty() -> TopSearchResult.Setting(settings.first())
    else -> null
}

/** Opens [result] through the same click path as tapping it. */
private fun openSearchResult(result: TopSearchResult?, actions: DrawerItemActions, sources: DrawerSearchSources, onContactClick: (ContactInfo) -> Unit, focusManager: FocusManager) {
    when (result) {
        is TopSearchResult.App -> actions.onAppClick(result.app)
        is TopSearchResult.Contact -> onContactClick(result.contact)
        is TopSearchResult.Setting -> {
            focusManager.clearFocus()
            sources.onSettingsEntryClick(result.entry)
        }
        null -> Unit
    }
}
