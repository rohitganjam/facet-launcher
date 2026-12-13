# 12 — Flow: App Drawer — search, tabs, and per-app actions

The drawer is the one surface that fans out to the most repositories (`DrawerViewModel` injects
12 repositories, 5 use cases, the `DrawerListUseCases` bundle and the two notification helpers `NotificationActionController` and `NotificationOpener`). Its app list comes from *outside* (`FacetNavHost` passes
`LauncherUiState.apps`); the ViewModel owns search, tabs' supporting data, and every action.

## 1. Data in

```mermaid
flowchart TB
    LVM["LauncherViewModel.uiState.apps\n(GetInstalledAppsUseCase.observe(): live, minus PRIVATE and Facet itself)"] --> NAV[FacetNavHost] --> R[HomeDrawerRoute] --> S[AppDrawerScreen]
    LVM -- workProfiles --> S
    S --> TAB["DrawerTab.Personal → profile ∈ {PERSONAL, OTHER}\nDrawerTab.Work(handle) → userHandle == handle"]
    TAB --> GRP["GroupAppsByLetterUseCase(items, locale) { displayName }\nICU AlphabeticIndex buckets → GroupedItems&lt;DrawerItem&gt;\n(headers + AlphabetRail index maps)\nitems = apps only, or apps+folders merged when INLINE"]
    DVM[DrawerViewModel] -- "badgeCounts, contactResults, settingsResults,\nshowContactsPermissionPrompt, showContactsSettingPrompt,\nprivateSpaceState, secureFolderIntent, folders" --> S
    SET["SettingsRepository.settings"] -- "drawerPresentation LIST/GRID/PAGES, gridDensity,\nlistItemSize, opacity, showIcons/Labels,\nsearchBarPosition, notificationBadgeStyle,\ndrawerFolderDisplayMode, recentlyInstalledPosition" --> S
```

### 1a. Folders in the drawer (`DrawerFolderDisplayMode`)

`AppDrawerScreen` wraps every app as `DrawerItem.AppEntry` regardless of mode, so `DrawerListContent`/`DrawerGridContent` render one item type throughout; only `groupedItems`' construction and an optional pinned section vary by mode:

- `DO_NOT_SHOW` (default): folders never render as drawer entries — `groupedItems` is apps-only, exactly the original behavior. Folders stay reachable via Dock/Favorites or `AppContextMenu`'s "Add to folder" row (`folderCandidates`, unaffected by this setting).
- `INLINE`: apps and `folderCandidates` are merged into one list, sorted by name (folders don't arrive pre-sorted the way `apps` does — see chat history for why a naive concatenation before grouping silently breaks interleaving), then grouped together — a folder tile/row sorts under its own leading letter, indistinguishable in position from an app.
- `SHOW_FIRST`/`SHOW_LAST`: `groupedItems` stays apps-only; every folder instead renders in its own pinned section (`drawerFolderSection`/`drawerFolderTiles`) before or after the lettered content — its own "Folders" header in List (Grid renders no headers at all, same as the lettered content).

The alphabet rail (`AlphabetRail`, `LetterJumpZone`) mirrors this: `RailFolderPosition.NONE` for `DO_NOT_SHOW`/`INLINE` (a folder is reachable by its own letter in `INLINE`, same as any app), `TOP`/`BOTTOM` for `SHOW_FIRST`/`SHOW_LAST` — which renders the Folder icon `RailGlyph` as one more rail entry and makes `railSelectionAt` resolve a drag/touch there to `RailSelection.Folders` instead of a letter, scrolling to that section's own start index. `DrawerFolderRow`/`DrawerFolderTile` reuse `FolderTileGlyph`/`FolderContentsSheet`/`FolderTileContextMenu` (rename + Add to Favorites/Dock), mirroring `ui/home/HomeScreen.kt`'s `FolderRow`/`FolderDockIcon`. Search results never include folders — this is browse-mode only.

### 1b. "Recently installed" category (`RecentlyInstalledPosition`)

A single virtual item — not a real `Folder`/`FolderEntity` — positioned by
`LauncherSettings.recentlyInstalledPosition` (global-only `RecentlyInstalledPosition` enum:
`SHOW_FIRST` default, `SHOW_LAST`, or `DO_NOT_SHOW`; Settings → Appearance → App Drawer → "Recently installed",
a `LabeledDropdownRow` mirroring `DrawerFolderDisplayMode`'s own dropdown). `SHOW_FIRST` places it
above everything, even a `SHOW_FIRST` folder section; `SHOW_LAST` places it below everything, even
a `SHOW_LAST` folder section — each independent of the other (a folder section and the category can
sit at opposite ends, or the same end, with the category always the outermost item at that end).
**List-only**: it has no grid-tile counterpart, so it disappears entirely when
`DrawerPresentation.GRID` or `PAGES` is selected (`recentlyInstalledLeadingSlots` in `DrawerTab.kt` returns 0
whenever `presentation == GRID`, so `recentlyInstalledOffset` is 0 there). Computed live via `RecentlyInstalledAppsUseCase`
(`domain/`, pure/stateless — filters `AppInfo.firstInstallTime` within the last 72 hours, sorted
newest-first) over `tabScopedApps`, the *same* tab-filtered source the lettered list uses —
deliberately unlike pinned folders (which are **not** tab-filtered): the Personal tab shows only
Personal recently-installed apps, a Work tab only that profile's. Hidden entirely (not just an empty
state) whenever the computed list is empty or the position is `DO_NOT_SHOW`, so it never occupies a
dead tap target.

**Section header**: an icon-only header (`DrawerRecentlyInstalledHeader`, `RecencyIcon` tinted
`DrawerHeaderTextColor` at `labelSmall`'s font size, no text label) renders directly above the row
— same `header_$letter` treatment as a letter group's own header, minus the label — for both
`SHOW_FIRST` (leading) and `SHOW_LAST` (trailing) placement, in both `DrawerListContent` and
`PrivateSpaceScreen` (`PrivateSpaceRecentlyInstalledHeader`, `onSurfaceVariant` tint). Adds its own
lazy-list slot, so `recentlyInstalledOffset` is `2` (header + row), not `1`.

**Category glyph**: `DrawerRecentlyInstalledRow`'s leading icon is `RecentlyInstalledGlyph` — the
same 12dp-rounded-tile-with-inset-vignette container shape as `FolderTileGlyph`, but with its own
background (`Ink`, not `FolderGlyphBackground`) and icon tint (`InkInverted`) — deliberately
themed opposite to `FolderTileGlyph`'s fixed-dark tile, since `Ink`/`InkInverted` are exact
inverses of each other in both themes so this stays high-contrast in light and dark alike, unlike
a literal-white icon on a theme-invariant dark tile. `RecencyIcon` stands in for `FolderTileGlyph`'s
own folder icon (not a star — see chat history: a star read as generic/unrelated, so the category
glyph instead reuses the same "history" icon as each contained app's own badge, below).

Tapping it opens `FolderContentsSheet` via a synthetic `Folder(id = -1L, name = "Recently
installed", apps = recentlyInstalledApps)` — reused as-is since `Folder`/`FolderTileGlyph`/
`FolderContentsSheet` are plain-data/Room-decoupled at the UI layer (see `13-flow-facets-…md`'s
own note on this same reuse for Home's "look" preview cards). `FolderSheetHeaderAction` gained a
third case, `None`, so the sheet renders with no "Rename" trailing action on this non-editable
virtual folder. `DrawerRecentlyInstalledRow` has no long-press context menu (nothing to
rename/favorite/dock for a virtual item) — just tap-to-open. Each contained app also gets a small
recency badge (`RecencyBadge`, `FolderContentsSheet.kt`) at its icon's bottom-end corner —
`showRecencyBadge: Boolean` on `FolderContentsSheet`/`FolderContentsList`/`FolderContentsAppRow`,
`false` by default so real folders' contents are unaffected. The badge's (and category's) glyph is
a custom `ImageVector` built from a supplied Material Symbols "history" SVG path (`RecencyIcon` in
`FolderContentsSheet.kt`, `internal` for cross-file reuse) rather than
`androidx.compose.material.icons`' own (older, visually different) `History` icon — parsed via
`PathParser().parsePathString(...)`, then shifted into Compose's `[0, viewportHeight]` coordinate
space with a `group(translationY = 960f)` wrapper, since the source SVG's
`viewBox="0 -960 960 960"` has no direct Compose equivalent. The badge renders it as literal white
(`Color.White`, not a theme token) — its background (`IconTile`) is dark in both light and dark
theme, so a theme-aware tint would go dark-on-dark; the category glyph itself uses `InkInverted`
on `Ink` instead (see above), which stays high-contrast without needing a literal color.

**Alphabet rail entry**: `AlphabetRail`/`railSelectionAt` gained a `recentlyInstalledPosition:
RailFolderPosition` param (reusing the same `NONE`/`TOP`/`BOTTOM` type already used for the folder
glyph — mapped from the data-layer `RecentlyInstalledPosition` at the call site, and forced `NONE`
in Grid) and a third `RailSelection` case, `RecentlyInstalled`. Slot ordering in both the rail's
`Layout` and `railSelectionAt`'s touch-to-selection mapping mirrors the list's own render order:
Recently Installed then a `TOP` folder glyph at the top end, a `BOTTOM` folder glyph then Recently
Installed at the bottom end — so the category is always the outermost item at whichever end it's
on. Tapping/dragging onto it scrolls to index `0` when `SHOW_FIRST`, or to the very last index
(after any `SHOW_LAST` folder section) when `SHOW_LAST`. All three rail targets (a letter, Folders,
Recently installed) come from one pure function, `railScrollTarget` (`ui/drawer/DrawerRailTarget.kt`);
its `afterLettered` value is the shared "index right after all lettered content" that the
`RecentlyInstalled` branch and `Folders`' `SHOW_LAST` branch both use.

A leading header+row shifts every absolute lazy-list index after it by 2 — `railScrollTarget`'s
`Letter` branch and its `RailSelection.Folders`
case (`SHOW_FIRST`'s fixed offset and `SHOW_LAST`'s summed index) add a `recentlyInstalledOffset`
(0 or 2, and always 0 in Grid or when the position is `SHOW_LAST`) to stay correct. A trailing
header+row needs no such offset — `DrawerListContent` renders it as the very last two `item`s
instead, gated on `recentlyInstalledPosition == SHOW_LAST`.

**Private Space's own copy**: `PrivateSpaceScreen`/`PrivateSpaceViewModel` get an independent
instance of the same feature — same `RecentlyInstalledAppsUseCase` class and the same global
`recentlyInstalledPosition` setting (including `SHOW_LAST` placement and its own icon-only
`PrivateSpaceRecentlyInstalledHeader`, via a `recentlyInstalledPosition` param on
`PrivateSpaceScreen` deciding whether its own leading/trailing header+row pair renders), but
computed separately over Private Space's own already-isolated app list
(`PrivateSpaceViewModel.recentlyInstalledApps`, a `combine(apps, query, settings)` `StateFlow`,
hidden while `query` is non-blank — mirroring the main Drawer's own search-hides-browse-mode-content
precedent). Not shared state with the main Drawer's version — no alphabet rail there to place it on
either, just the row's own position in its flat `LazyColumn`. The row there
(`PrivateSpaceRecentlyInstalledRow`) is styled through `PrivateSpaceTheme`'s own
`MaterialTheme.colorScheme.*` tokens, like every other Private Space row, not this app's usual
`Accent`/`Ink`, and also gets the sheet's recency badge (`showRecencyBadge = true`).

### 1c. Grid density (`DrawerGridDensity`)

Grid presentation only. `COMPACT`/`REGULAR`/`SPACIOUS` pick a target cell width and row pitch
(`ui/drawer/DrawerGridLayout.kt`); the column and row counts are computed from the viewport, so one
setting fits a phone, a foldable and a tablet (a typical phone gets 5/5/4 columns and 7/6/5 rows).
`DrawerGridContent` derives both counts from its own constraints and divides the height into equal
rows; search results use the same column count, laid out as equal-weight cells so tiles sit on the
same grid. The setting persists under the old `drawer_grid_size` key; the retired `FIVE_BY_SIX`-style
names still load (`DrawerGridDensity.fromStored`) and map to the nearest density. Home's own grid
(`AppListGridColumns`) is a separate setting and still fixed-column. Density changes the cells, never the icon: grid
icons are always `AppIconSize.ICON` × the Icon size setting, with a one-line label (`showDrawerLabels`) as wide as its cell
(columns round down, so a cell is never narrower than the density's cell width; cells sit 2dp apart).

### 1c-pages. Pages presentation (`DrawerPresentation.PAGES`)

The third option beside List and Grid (`DrawerPresentation.isGrid` is true for both tile presentations, so density, labels, folder sheets and the rail treat Pages as a grid). `DrawerPagedGridContent` (`ui/drawer/DrawerPagedGrid.kt`) uses the same column and row counts as the scrolling grid (less a 24dp indicator strip), so a page holds `columns × rows` cells, and lays the items out in a `HorizontalPager`, one page per screenful, with a dot indicator under it (`drawer_pages`, `drawer_page_indicator`). Items come from `pagedGridItems`: the lettered apps with pinned folders before or after, the same order as the scrolling grid, and `DrawerGridCell` draws a cell for both. `DrawerBrowseBody` owns the `PagerState`; the content reports its page size back so the page count is `drawerPageCount(items, pageSize)`.

- **Rail:** `railScrollTarget` returns the same item index as for Grid; the body scrolls the pager to `drawerPageOfIndex(index, pageSize)`.
- **Tabs:** `SwipeTabs` is disabled in Pages (a horizontal swipe turns the page), so the Personal/Work tabs change by tapping the tab row.
- **Close:** pages never scroll vertically, so `drawerNestedScroll` treats the drawer as always at its top while Pages is shown and a downward drag pulls it closed.
- **Recently installed:** list-only, hidden like in Grid. Search is unchanged (always tiles).
- `DrawerPagedGridTest` (unit), `AppDrawerPagesTest` (instrumented: page swipe and rail jump).

### 1c-rail. Rail letter dimming

While the finger is on a letter of the rail, `DrawerBrowseBody` provides it as `LocalRailLetter`, and every list row, header, grid tile and page tile under another letter fades to 25% (`railDimModifier`, an animated `graphicsLayer` alpha, so it eases back on lift). A tile's letter comes from `itemLettersOf(groupedItems)`; pinned folders and Recently installed have none and dim too in the grid (the list's folder section and Recently installed row do not). The rail marks the active letter with an `Accent` pill behind it (`drawActiveLetterPill`, drawn outside the letter's layout box so nothing shifts).

### 1e. List item size and folder sheets

List presentation only. `DrawerListItemSize` is a row's icon and the padding above and below it: Compact 36dp + 4,
Regular 44dp + 12, Spacious 44dp + 16 (icons × the Icon size setting, see [17 §2b](17-flow-home-layout.md)). Private Space's rows use the same sizes (search results are
tiles, not rows, see §4). A folder opened from the drawer follows the drawer:
from the grid, `FolderContentsSheet` is a grid with the drawer grid's column count (`DrawerFolderTile.gridColumns`)
and its labels on or off; from the list (or "Recently installed", or Private Space), a list of Regular rows whatever
the List item size.

### 1d. Preview on the App drawer settings screen

`AppDrawerSettingsScreen` opens with `AppDrawerSettingsPreview` (`ui/settings/`): the real `AppDrawerScreen` on eight sample
apps (null icons, so the tile placeholder; labels from `R.array.drawer_preview_app_labels`) and one sample folder, in a
card over the system wallpaper. The drawer is laid out at the real screen width and 400dp of height, then scaled down to the
card's width (about 350dp tall on a phone), so its columns and rows are the ones a phone gets (`DrawerGridLayout`'s
two-row minimum lets a short viewport show Compact 3, Regular 3, Spacious 3 rows). The wallpaper is
`AppDrawerSettingsViewModel.homeWallpaper`, so the drawer's own settings preview shows it. It is fed the
current `LauncherSettings`, so presentation, grid density, list size, icons, labels, folders in drawer, recently installed,
search bar position all show as they change. `drawerPreviewSample` builds the sample (two apps installed an hour
ago for the "Recently installed" row). Taps do nothing (an overlay takes them, and its vertical drags scroll the drawer's own list or grid state, passing what they can't consume on to the settings
list), `consumeWindowInsets(systemBars)` stops the drawer padding for the status bar, and
`clearAndSetSemantics` keeps the sample apps out of the accessibility tree.

### 1f. Vaulted apps

`AppRepository.observeInstalledApps()` already leaves out the App Vault's apps, so the drawer, search, Recents and Most used never list them, with no filter of their own. The drawer's ⋮ sheet has an App Vault tile (`DrawerSearchBarConfig.onOpenAppVault`, tag `drawer_search_overflow_app_vault`), which opens `HomeAppVaultOverlay` over the drawer; the long-press menu has no vault action. See [23](23-flow-app-vault.md).

### 1g. Hidden apps

The active facet's hidden apps are dropped from the drawer's apps and folders (`HomeDrawerRoute`, `DrawerViewModel.hiddenKeys`), so browse and search never list them, and from the search suggestions. With "Search hidden apps" on (`searchHiddenAppsEnabled`, off by default), typed search alone also gets them (`DrawerSearchSources.hiddenApps`), each marked `isHiddenResult`: a crossed eye on the icon (bottom end, opposite the profile badges; after the name in a row without icons) and no placement or Hide tiles in its menu. The ⋮ sheet has a Hidden apps tile beside the App Vault, always there (`DrawerSearchBarConfig.onOpenHiddenApps`, tag `drawer_search_overflow_hidden_apps`), and an app's long-press menu on the Home route has a "Hide in <facet>" tile (`LocalAppHider`, an `AppHider` carrying the facet's name). See [24](24-flow-hidden-apps.md).

## 2a. The search sheet

**Sliding between Smart groups.** A tap on the group bar, or a finger slid along it, slides to the group picked (`DrawerGroupSlide`): straight there however far along it is, only the two groups composed. A new pick cancels the slide in progress and carries on from where the content is (one on the other side of the shown group slides back first). The group on screen uses the drawer's own list and grid scroll states; the arriving one has its own until it takes over, with the drawer's scrolled to the top (`requestScrollToItem`: `scrollToItem` never returns for a list that isn't laid out). While a finger slides along the bar the highlight and title follow it, but the apps change only once it rests on a group for 100ms (`SCRUB_REST_MS`) or lifts, so the groups it passes over are never built. The Personal/Work swipe is unchanged.

**Header and search position.** The drawer's top row (`DrawerHeader`, on the Hub's and Switch Facets' `ScreenHeader`, without their count line) names what is shown ("Apps", or the selected group in Smart groups) beside Secure Folder, Private Space (each only when present) and ⋮. `SearchBarPosition` moves only search: `TOP` (default) an icon in the header, `BOTTOM` a full-width `DrawerSearchBar` under the list and group bar, `FLOATING` a `DrawerSearchButton` over the list's bottom corner, clear of the alphabet rail (`DrawerAppearance.bottomClearance` leaves room after the last item and under pages). Tapping any of the three, or a Home press on bare Home with "Home button opens search" on (`DrawerSearchBarConfig.focusRequest`), opens `DrawerSearchSheet` (`ui/drawer/DrawerSearchSheet.kt`) inside `AppDrawerScreen`'s root `Box`. The sheet slides in as a circle growing from the header's search icon for `TOP` (`revealFrom`; the button is all the header's room from the end of the title to the icon, not the title itself), else sliding from the bottom (`FacetTransitionEasing`); either way it opens over `SEARCH_OPEN_DURATION_MS` (550ms, the circle on `FastOutSlowInEasing`), slower than it closes so its content is there when it arrives, over a 40% scrim, with its own focused field at that edge, a back arrow and a clear button. While it is open the browse list is hidden from semantics (`clearAndSetSemantics`).

**The ⋮ sheet.** `DrawerOptionsSheet` is a `ThemedModalBottomSheet` with a light scrim, so changes show on the drawer behind it. An "All settings" pill floats above it and opens Launcher Settings. It holds the action tiles (Edit groups in Smart groups, Hidden apps, App Vault) and `AppDrawerSettingsCard`, the same rows as Settings → App Drawer without the Groups row. Its Search row (subtitled with what search covers) opens `SearchSettingsScreen` (`FacetDestinations.SEARCH_SETTINGS`: search contacts, search device settings, Home button opens search), which Settings → App Drawer navigates to. From the drawer (that row, and the sliders icon in the search field: `DrawerSearchBarConfig.onOpenSearchSettings`) the same screen opens as an overlay (`HomeSearchSettingsOverlay`, `HomeOverlayState.showSearchSettings`), so Back returns to the drawer and the typed search. A change travels as a `DrawerSettingChange` through `DrawerViewModel.changeSetting` to `SettingsRepository.apply`, which the Settings screen's view model uses too. The drawer closing closes the sheet.

- **Start view (empty query):** `SearchSuggestions`, grid sections capped at two rows each: *Recently installed or updated* (`RecentlyChangedAppsUseCase`, first install or last update within 72h, over the drawer's `apps`), *Frequently used* and *Last used* (`DrawerViewModel.usageSuggestions`, from `LaunchHistoryRepository.getMostUsedApps` / `getRecentApps`: kept ready from launcher start, however search is opened, and read again after a launch is recorded, when the hidden or installed apps change and on every resume (`refreshUsageSuggestions`, which is what picks up Usage access statistics); the sheet holds what it first sees, so tiles don't move while it shows; filtered to apps the drawer lists by `AppInfo.listKey`). Both come from Facet's own launch history, so they need no permission and are empty until apps are opened from Facet.
- **Enter:** the field's IME action is Go; it opens the top result in the order the results are shown (`topSearchResult`): the first app, else the first contact, else the first setting, through the same click path as a tap, and does nothing for a blank query or when nothing matches.
- **Typing:** `DrawerSearchResults` unchanged (apps, contacts, settings) but always a grid: `DrawerAppearance.forSearchSheet()` uses the drawer's grid density when the drawer is a grid, else Regular. All three sections are tiles in `SearchTileGrid` (`ui/drawer/SearchResultTiles.kt`, the app grid's column count): apps as `DrawerGridTile`, contacts as `ContactGridTile` (the contact's thumbnail, `ContactInfo.photo`, loaded by `ContactRepository.searchContacts` from `PHOTO_THUMBNAIL_URI`, else their initial) and settings as `SettingsGridTile`. Contact and settings tiles are clipped to the user's icon shape (`LocalIconShape`), the label under them. Each settings entry has its own glyph, `SettingsSearchEntry.icon()` keyed by catalog id (`SETTING_ICONS`), the generic cog for an id with none.
- **No results:** when no app, contact (or contacts prompt) or setting matches, `DrawerSearchEmptyState` shows the query, a **Search Play Store** `TonalButton` and **Clear search**. The button follows `DrawerViewModel.appStore`, which `AppStoreRepository.availableStore()` fills each time a search starts (blank to non-blank): the Play Store by package if installed and enabled, else any `market://` store ("Search app store"), else Google Play on the web ("Search Play Store on the web"), else no button. A tap hides the keyboard and starts `searchIntent(store, trimmed query)` (`market://search?q=…&c=apps` or `https://play.google.com/store/search?q=…&c=apps`). Nothing shows while any section has a result, and Private Space search has no button. Facet makes no request itself.
- **Closing:** Back, the back arrow and the scrim close the sheet and clear the query, leaving the drawer open (`BackHandler`). The Home button closes the drawer instead: the sheet keeps its query and slides out with the drawer, and the drawer reaching closed (`isDrawerOpen` false) closes it and clears the query off screen, with no exit transition (`exitInstantly`): its own slide out would carry it back into view past the drawer's edge. On that press its `DismissOnHomePress` only holds the keyboard's bottom padding at its last value, so the field doesn't drop while the keyboard hides. While open it calls `BlockHomeSwipesWhileShown()` so a drag on it never pulls the drawer shut.

## 2. Search pipeline

Every search surface shares one model, `RankBySearchRelevanceUseCase` (`domain/`): the drawer's apps, contacts and settings, Private Space, the Dock/Favorites/folder pickers and the widget picker (the pickers filter with its top-level `matchesSearch` and keep their own sort).

- **Normalization** (`normalizeForSearch`): NFD with Latin combining accents (U+0300–036F) stripped, lowercase (`Locale.ROOT`), every run of non-letter/digit/mark characters turned into one space, trimmed. "café", "Cafe" and "CAFE " compare equal; a query that normalizes to nothing matches nothing.
- **Tiers**, best first: `EXACT`, `PREFIX`, `WORD_PREFIX` (a word of the label starts with the query, or each query word starts a later label word in order, "goo ma" → Google Maps), `INITIALS` ("gm" → Google Maps; a lowercase-to-uppercase step starts a word, so "wa" → WhatsApp) and `SUBSTRING`. Each tier also matches on the space-free form, so "wifi" finds Wi-Fi. A one-letter query matches only the first three tiers.
- **Order:** an app picked at least twice for this exact normalized query goes first (more picks higher), then tier, then (drawer apps only) launches in the last 30 days, then alphabetical. Learned picks come from Facet's record and launch counts from it too, or from Android's usage events while Usage access is on (`AppUsageStatsRepository`), all through `LaunchHistoryRepository.observeSearchSignals()` as `DrawerViewModel.searchSignals`; `HomeAppDrawerOverlay` records a pick (`onSearchPick`, keyed by `normalize(query)`) whenever an app is opened while a query is typed.
- Ranking runs in composition (`DrawerBrowseModel`, `remember(apps, query, searchSignals)`); each label's prepared form is cached in the use case (cleared past 4096 labels), so a keystroke re-matches but doesn't re-normalize.

```mermaid
flowchart LR
    Q["searchQuery: MutableStateFlow&lt;String&gt;\n(onQueryChange)"]
    Q --> A["Apps: ranked in the composable\nrankBySearchRelevance.apps(apps, query, searchSignals)"]
    Q --> C{"settings.searchContactsEnabled\n&amp;&amp; ContactPermissionRepository.isGranted()"}
    C -- yes --> CR["ContactRepository.searchContacts(query, 50)\nContactsContract via ContentResolver, Dispatchers.IO\n→ rankBySearchRelevance { displayName } → top 5"]
    C -- "enabled but not granted" --> P1["showContactsPermissionPrompt"]
    C -- "granted but disabled" --> P2["showContactsSettingPrompt → enableContactSearch()"]
    Q --> SS{"settings.searchSettingsEnabled"}
    SS -- yes --> SR["SystemSettingsRepository.availableEntries()\nresolvable Settings.ACTION_* catalogue\n→ rankBySearchRelevance.rank(label + keywords) → top 5"]
    CR --> OUT["contactResults: StateFlow"]
    SR --> OUT2["settingsResults: StateFlow"]
    A --> S[AppDrawerScreen sections: Apps / Contacts / Settings]
    OUT --> S
    OUT2 --> S
```

- Contacts and settings searches are `flatMapLatest` over `(query, enabled)` — a new keystroke
  cancels the in-flight `ContentResolver` query. Contacts fetch 50 candidates before ranking, so a
  better match isn't cut by the provider's own order.
- Both prompts are gated by a `MutableStateFlow` "dismissed" flag so they show once per drawer
  session; `contacts_permission_requested` in DataStore records that the system dialog was
  shown at least once.
- Tapping a contact opens `ContactConnectionsSheet`; connections (phone/email/messaging apps
  registered for that contact) are fetched on open via `ContactRepository.getConnections(id)`.

## 3. Per-app actions (long-press → `AppContextMenu`)

| Action | Path | Notes |
|---|---|---|
| Launch | `onAppClick` → `LauncherActivity.launchApp` | other-profile apps via `LauncherApps.startMainActivity`; also fired by tapping the sheet header's name (`onOpenApp`, sheet closes first), and its icon only when no `LocalAppIconEditor` is provided (previews, tests) |
| Change icon | the header icon, with a pencil badge, opens the Change icon page (`AppMenuPage.ChangeIcon`), and from it Browse (`AppMenuPage.BrowsePack`), inside the same sheet; `LocalAppIconEditor` → `AppIconEditorViewModel` | see [22](22-flow-custom-icons.md); Back steps back a page, and Home press closes the whole sheet like the Folders page |
| Notifications zone | `DrawerViewModel.observeAppNotifications(app)` → `ObserveAppNotificationsUseCase` (the active facet's in-app menu setting + `NotificationAccessRepository.isGranted()` + `NotificationBadgeRepository.notificationsFor(pkg, handle)`) → `AppNotificationsState(notifications, needsAccess)` | live while the sheet is open; only this app in this profile; see below |
| Open / dismiss a notification | `DrawerViewModel.openNotification(n)` → `NotificationOpener.open(contentIntent)`, then `NotificationActionController.dismiss` if the notification asked for `autoCancel`; swipe and "Clear all" → `dismissNotifications(keys)` → the listener's `cancelNotifications` | a dismiss with no connected listener is a no-op that returns false |
| Add/remove to Favorites / Dock | `QuickAddState` from `ObserveQuickAddStateUseCase` decides which action is offered; `DrawerViewModel.onFavoritesAction / onDockAction` (and `onFolderFavoritesAction / onFolderDockAction` for a folder) → `applyPlacement` → `AddToActiveListUseCase` / `RemoveFromActiveListUseCase` | routing in [08 §1](08-flow-placements.md) |
| Add to folder / create folder | `DrawerViewModel.createFolder(app, name)`, `addToFolder(app, folderId)` → `FolderRepository` | `folders` observed for the submenu |
| Notification dot/count | `badgeCounts` = `NotificationBadgeRepository.badgeCounts` gated by `notification_dots_enabled` | style from `notification_badge_style` |
| App info | `DrawerViewModel.openAppInfo(app)` → `AppRepository.openAppDetails` (`LauncherApps.startAppDetailsActivity`, profile-aware) | header icon button |
| Uninstall | composable fires `Intent(ACTION_DELETE, package:…)` (`REQUEST_DELETE_PACKAGES`) | header icon button; the system dialog uninstalls; `CleanUpUninstalledAppsUseCase` then deletes any placements |

App shortcuts (`LauncherApps.getShortcuts`) are no longer shown in the menu.

**Sheet layout.** `AppContextMenu` is one scrolling page with three zones, each behind a 1dp
`CardDivider`: a header (icon and name, one tap target that opens the app, or with an icon editor the icon opens Change icon and the name opens the app; then App info and
Uninstall as 48dp icon buttons), the notifications zone (left out only when the setting is off), and the
placement actions. It opens at its full
content height (`skipPartiallyExpanded`) and scrolls when the zones don't fit.

- **Notifications zone.** Present whenever "Show notifications in app menu" is on, and only the setting
  hides it. A header ("Notifications · n" or "Notifications") carries "Clear all", greyed out unless there
  is something to clear. Below it, one of: the access row, an empty state ("No notifications", access
  granted but nothing posted), or the list. The list is a `LazyColumn` window sized from the measured first
  card to two cards plus a 40% peek of the next, and never over a third of the screen. Each card shows the
  title, a compact age (`1s`, `2m`, `3h`, `4d`; `ShortAge.kt`, localised unit strings) and up to two lines
  of text. Cards open on tap (the sheet closes first) and swipe away singly; "Clear all" swipes every visible clearable card off to the right together (each asks the listener once its swipe ends), dismisses the off-screen ones in one batch, and leaves the sheet open. Rows animate out (`animateItem`) and the zone's height animates (`animateContentSize`). A persistent (ongoing, non-clearable) notification is listed
  and tappable but has no swipe, is left out of "Clear all" (which greys out when only persistent ones remain),
  and is never dismissed after opening. With the setting on but no notification access the body is one
  "Enable notifications" row that closes the sheet and calls
  `HomeDrawerRoute.onNavigateToNotificationAccessExplanation` (→ the access explanation route). It is fed to
  the sheet as one `AppMenuNotifications` holder threaded through `HomeScreen`, `AppDrawerScreen` and
  `FolderContentsSheet`.
- **Placement actions** (`PlacementActions`): Favorites, Dock and Folder (or "Remove from folder") as
  `PlacementActionUi`. Each is a tile with its scope pill (`FacetScopeBadge`: "Global" or the facet name)
  on top, an icon with a +/− badge, and the label ("Add to X" / "Remove from X"); an action the app is
  already in is filled with an accent wash. Folder has no pill but its tile keeps an invisible pill's
  height so the three icons align. The tiles become full-width 56dp rows when a measured fit fails:
  any label needs more than two lines, any word is wider than the tile's text width, or any pill is
  wider than it. The check uses `TextMeasurer` at the tile width, so it holds for any language, facet
  name, system font scale or in-app Text size, and all actions switch together.
- **Text scaling.** Text follows both the system font scale and the in-app Text size. Header and
  placement icons grow with them up to `MAX_CHROME_ICON_SCALE` (1.3x, `ChromeScale.kt`) and never shrink
  below their base size; the +/− badge keeps a fixed 16dp.

Folder tiles get the mirror menu (`FolderTileContextMenu`): the same header (folder glyph, name, app
count, Rename as an icon button) over Favorites/Dock tiles. A folder has no notifications, no Uninstall
and no Delete there — a folder is only deleted from Settings → Folders.

**Long-press timing and pick-up:** a plain row/tile (Drawer rows and tiles, rows in a non-reorderable folder or
list) uses `Modifier.longPressReleaseClickable` (`ui/components/LongPressReleaseGesture.kt`): a
`HapticFeedbackType.LongPress` tick and `menuExpanded = true` fire together at the platform long-press threshold
(`ViewConfiguration.getLongPressTimeout()`, 500ms). A cell that can be reordered (`AppRow`, `FolderRow`,
`SingleAppDockIcon`, `FolderDockIcon`, and the rows of an open folder on Home) uses
`Modifier.longPressReorderClickable` (`ui/components/PickUpReorder.kt`) inside a `PickUpReorderHost`: at the threshold the
cell is *picked up* (tick, scaled `PICK_UP_SCALE` = 1.12, no sheet yet). Releasing without moving past
`PICK_UP_DRAG_SLOP` (14dp) then opens the same sheet, so the sheet now opens on lift for these cells; moving past it
drags the cell (`detectPickUpDragGesture` in `PickUpDragGesture.kt` keeps the touch at `PointerEventPass.Initial`, so
Home's swipes and the list's scroll never see it), the neighbours slide into the vacated slots, and the finished order is
saved once on drop (`ReorderActiveListUseCase` for Home's list and Dock, `FolderRepository.reorderFolderApps` for a
folder; on Home's grid it moves or swaps cells, [17 §2c](17-flow-home-layout.md)). A held list row near the top or bottom of the list region scrolls it (`ListAutoScroll`, provided by `HomeAppListRegion`) and the row stays under the finger. Outside a host (previews, the Recents and Most used modes, a one-item list) it falls back to
`longPressReleaseClickable`. The tick is also wired into the Widget Hub's grab gesture (`WidgetGrabGesture.kt`). The
slot centres come from `onGloballyPositioned`; `ReorderGeometry` (target slot, neighbour shift, move) is pure and
covered by `PickUpReorderTest`; `PickUpReorderGestureTest` drives the gesture.

**Swiping between tabs:** `SwipeTabs` (`ui/components/SwipeBetweenTabs.kt`) lets a horizontal drag over a tabbed area move to the next or previous tab: the Drawer's profile tabs (list and grid), the app and folder pickers and the widget picker. The content follows the finger and the neighbouring tab's content shows beside it (the Drawer builds that tab's own list for it, the widget picker carries each tab's groups); on release past 64dp the two finish sliding and the tab switches, and a shorter drag, or one past the first or last tab (which follows at a third of the travel), springs back. Choosing a tab from the tab row slides the content in the same way. It ignores a touch in the 24dp edge zone (the back gesture; 48dp at the end in the Drawer, for the letter rail) and any drag a child takes first. `SwipeBetweenTabsTest` (unit, `adjacentTab`, and instrumented, the slide).

## 4. Gestures & routing (why the drawer isn't a nav destination)

`HomeDrawerRoute` owns every follow-finger drag that starts on Home, on one axis at a time
(`Axis` resolution on the first frame). The logic is `HomeSwipeController` (`launcher/`): three
`SwipeAxisState`s (Drawer, Hub, carousel), the axis lock, the shade-expand rule, and the two
nested-scroll bridges (a hosted clock widget through `WidgetScrollBridge`, and the app list's leftover
scroll). `swipeSettleTarget` is the pure open/closed decision. `HomeSwipeControllerTest` and
`HomeSwipeGesturesTest` cover it:

Settings → Gestures assigns an action to each swipe (`LauncherSettings.swipeActions`, a `SwipeActions` of `SwipeAction` per
`SwipeDirection`): Open app drawer, Open the Hub, Switch facets, Open notification shade or None. The defaults:

| Drag on Home | Opens | Reverse gesture closes |
|---|---|---|
| up | Drawer | drag down on the drawer's list, only once scrolled to the top |
| down | notification shade | (system) |
| right | Hub | drag left on the Hub |
| left | Facet carousel | drag right on the carousel (empty space or first card) |

An action may sit on more than one swipe (the picker warns first), and the app drawer always keeps at least one
(`SwipeActions.canAssign`). `LauncherViewModel` feeds the mapping to `HomeSwipeController.actions`. A drag engages the
first direction along its axis that has an action and drives that action for the whole gesture. Each panel slides in
from the side its swipe pulls it from (`panelOffset`, applied by `Modifier.panelPlacement`, a `graphicsLayer` translation taken from the size the layer is drawn at, so the first frame and a rotation are right (a size remembered from an earlier layout was only the 1000 x 2000 default on the first frame and the old one after a rotation, and drew the parked Hub over Home for a frame) and the panel's cached layer slides on the render thread without being measured or redrawn, as a layout placement made it; the same layer fades the panel in over the first 70% of the swipe and out again on the way closed, `panelAlpha`, so it is opaque before Home's own fade has finished and the wallpaper never shows through mid-swipe): the controller's `drawerDirection` / `hubDirection` /
`facetDirection` are the swipe that last opened the panel, reset to its first swipe when the mapping drops that one. The
reverse drag closes it: on its surface (`panelSurfaceDrag`; for the drawer that is its header, group bar and other non-scrolling parts, from any side, where a quick flick also decides it and the drag stands down while a sheet blocks Home swipes), or through its scrolling content once that can scroll no
further back (`panelCloseNestedScroll`; the drawer coming up keeps `drawerNestedScroll`). A carousel from a side is also
dismissed by a drag past its pager's edge page (`PagerDismissEdge`); from above or below only by its surface. The shade
fades Home the same way whichever swipe opens it.
The carousel can also be opened
from the Home sheet's *Switch facet* row (`HomeClockActions.onOpenFacetCarousel`), and it returns to the active facet
whenever it is closed.

In landscape the whole clock pane is treated like the app list for this: it scrolls its own content, so a
vertical drag that starts there is not Home's (swiping up opens the Drawer from the apps side only), while a
horizontal one still opens the Hub or carousel. `HomeDrawerRoute` gets the pane's bounds through
`HomeScreenActions.onClockPaneBoundsChange`.

**The clock stack's pager comes first for a horizontal drag in the clock zone.** The zone is everything above the
divider in portrait (`HomeScreenActions.onClockZoneBoundsChange`, from the clock block's bottom) and the clock pane in
landscape. When such a drag moves, `HomeSwipeController` asks `ClockPagerState.canMove(dx)`: left needs a next page,
right a previous one. If there is one, the pager owns the whole drag, including a reversal; if not (the first or
last page, a single page, an empty stack) the drag goes to Hub or the carousel as above. A hosted widget's handed-over
scroll (from its own nested scrolling, or taken by `ClockWidgetTouchGate` itself for a horizontal-dominant drag the widget did not claim, so static widgets can be swiped away) counts as starting in the zone, and its fling velocity is negated for the pager (a view's is in scroll
direction). A drag past `PAGE_COMMIT_FRACTION` (20%) or a fling over `PAGE_FLING_VELOCITY_PX` turns the page,
otherwise it springs back.
The pages form a carousel: while the drag moves the pages by the pager's `offset`, the pages beside the visible one (`HomeClockStackState.next` / `previous`, built by `HomeScreenStateBuilder`) are composed and attached all the time, in one keyed list in `PageStack` (`HomeSlots.kt`): the one the drag is turning towards slides in from the other side, the other waits parked far to the side. A page's shift is its distance in pages from the page the swipe began on (`ClockPagerState.anchorIndex`) plus the offset, in zones, so the page that arrives keeps its place when it becomes the visible one. A committed swipe carries the pages to the edge, changes the page, waits for the change to reach Home (`ClockPagerState.awaitPage`) and resets the offset, so the arrived page, keyed by its stack item, is the same node and widget view with no second slide-in. In landscape the stack fills the clock pane and each page rests where its own alignment puts it (top, middle or bottom), so a page that is taller or aligned differently is neither clipped nor repositioned on landing. The clock slot is placed from its height measured in the same layout pass (not last frame's), so a page of another height never shows a frame at the old one's position. A swipe on a hosted widget is taken by `ClockWidgetTouchGate` itself when the widget does not claim it, measured in screen coordinates because the page moves under the finger. A Facet widget page (Weather, Agenda, Now playing) has no touch gate, so Home's detector watches a touch on it but claims only a horizontal drag, as on the app list (`homeTouchClaim` in `HomeSwipeGestures.kt`): the stack turns, and the Agenda's list keeps its vertical scroll. `ClockPagerStateTest`, `HomeSwipeControllerTest`, `HomeSwipeGesturesTest` and five `HomeDrawerRouteTest` cases cover it.

In clock adjust mode (`HomeMenuMode.ADJUST`) the screen-wide detector is replaced by a horizontal-only one (`onAdjustDrag*` on the controller): a drag in the clock zone turns the pages and nothing else (no Hub, carousel or drawer, no hand-off at the ends, adjust mode kept), so each page can be sized and placed in turn. It sits after the handles in the pointer chain, so a handle keeps its own drags; the dots are held visible.

A drag locks to an axis only after 16dp of travel (`HOME_SWIPE_SLOP`), and counts as vertical only
if its vertical movement exceeds `VERTICAL_DOMINANCE` (1.2x) the horizontal — anything else is
horizontal. A touch that starts inside the app list's own region is still watched, but only a
horizontal-dominant drag is claimed (so Hub/carousel work over the list); a vertical one is left to the
list's own scroll, which hands leftover drag back via `appListNestedScrollConnection`. The list's bounds reach the route through a `snapshotFlow` in `HomeBoundsReporting` (`ui/home/HomeScreenEffects.kt`), not a `SideEffect` (which would report stale bounds — the layout state is written after layout and read nowhere in composition — so the drawer would claim drags that should scroll the list).

Commit happens when the drag has travelled `COMMIT_TRAVEL_FRACTION` (20%) of the container *from where
that drag started*, or released above `VELOCITY_THRESHOLD_PX` (1500 px/s); anything short springs back.
A shade swipe from closed Home (no panel showing) expands the notification shade on the same terms
(`SWIPE_DOWN_SHADE_FRACTION`, 20% of the height). The drag follows the finger: `HomeSwipeController.shade` fills 0 to 1 over that distance and feeds the same Home fade as the Drawer (`homeLayerFade`), so Home is fully transparent when releasing would open the shade, It animates back on release or cancel, or after `SHADE_OPEN_HOLD_MS` once the shade has been asked to open (so Home does not reappear before the system shade covers it). With "Hide status bar" on and the bar hidden, that swipe reveals
the bar instead (`SystemBarsState.revealStatusBar`) and the next one opens the shade; see [13](13-flow-facets-theme-notifications-onboarding.md) §2a.

Every Home action menu — `AppContextMenu`, `FolderTileContextMenu`, the Home sheet, the clock's sheet and the one-time
"make Facet your home screen" prompt (`SetDefaultLauncherSheet`) — is a `ThemedModalBottomSheet` (`components/`): one themed M3 `ModalBottomSheet`, so the surface runs behind the
system bars and swipe-down and Back dismiss it the same way everywhere. The surface is `Surface` unless the caller passes `containerColor`: the clock's sheets pass the dimmer `SurfaceContainer` because their content is tonal `SettingsCard`s of icon-badge rows. Two sheets, by what is pressed: a long-press on **free space** opens the Home sheet (`HomeMenuMode.MENU`, `HomeMenuSheetContent`: a first card that is Adjust widget size & position while the stack has a page, or Add widget and the Widget stack when it is empty, then Switch facet, Facet settings and Launcher settings), and a long-press on **a widget** (the clock, the events under it, a Facet widget page or a hosted widget page) opens that widget's sheet (`HomeMenuMode.WIDGET_MENU`, `WidgetSheetContent`, target by `HomeClockWidgetState.sheetTarget()`). Its first card is that widget's settings: the clock's Clock styles (full-screen options) and Calendar settings (which swaps this sheet for the calendar settings bottom sheet, `HomeMenuMode.CALENDAR_SETTINGS`, hosted by `HomeDrawerRoute` as `CalendarSettingsSheet`: it closes on Home press like every sheet); "<Widget> settings" for Weather and Agenda, which opens the settings sheet the widgets' 3-dot button used to (`HomeClockActions.onConfigureNativeWidget`); nothing for Now playing or a hosted widget. The second card is Adjust widget size & position, Replace widget, Remove widget and the Widget stack. The widgets have no 3-dot button; on the Hub the long-press menu has Configure widget for a widget with settings. A tap on an event still opens the event; the long-press on the events block is `longPressFallback`. Add widget opens the clock widget picker with `ClockWidgetPickerTarget.Add`, Replace with `Replace` (`HomeOverlayState.clockWidgetPickerTarget`); Remove goes through `ClockWidgetFacetController.remove`. While one is showing, Home's swipes
are off — otherwise the still-down finger that opened the sheet could go on to open the carousel or Hub
behind it. The Add facet sheet (`FacetLayoutSheet`, see 13) is one too, so Home press closes it over the carousel. The wrapper calls `BlockHomeSwipesWhileShown()` (`HomeSwipeGate`, provided by
`LauncherActivity` via `LocalHomeSwipeGate`); `HomeDrawerRoute` skips its swipe detector and the app
list's scroll handoff while the gate is non-zero (clock *adjust mode*, with its drag handles and no sheet,
is gated separately on `homeMenuMode`).
System back is unaffected.

**Adjust mode** (`HomeMenuMode.ADJUST`, entered from the Home sheet's or a widget sheet's adjust row) has no sheet: the clock or hosted widget
gets corner resize handles (arcs on a rounded outline, `ui/components/ResizeOutline.kt`, shared with the Hub), a full-width height handle (`ClockZoneHandle`, 48dp touch strip), and the
`ClockAdjustToolbar` — an "Alignment" pill with left / center / right. The toolbar sits *below* the height
handle (strip + `CLOCK_ADJUST_TOOLBAR_GAP`), not under the clock: the clock block is pinned only 24dp
(`HOME_CLOCK_MIN_GAP`) above the handle, too little room for it. It writes through
`HomeViewModel.onClockAlignmentCommit` to the facet: the clock page's alignment and divider height are the facet's own (its size is the page's dp box) (`CommitClockPlacementUseCase`, copy-on-first-adjust, see [17](17-flow-home-layout.md)), and a widget page saves its own alignment against its stack item. The Clock Style screen has no alignment row any more. Changing alignment re-clamps an oversized clock through the existing `clockAlignment`-keyed effect. The
toolbar dims to 25% and its options are disabled while any handle or resize drag is active, and becomes usable again
~200ms after release, so a thumb coming off the handle can't tap it (it stays composed, so it doesn't pop in and out).
It swallows taps on its own surface even when disabled, because Home's root exits adjust mode on any tap that reaches
it unconsumed (empty space); there is no Done button — tapping the clock or empty space, Back and Home all exit.

**Media player row** (`MediaPlayerRow`, see [13 §3](13-flow-facets-theme-notifications-onboarding.md)) sits just under the
clock block, at `handlePx - HOME_CLOCK_MIN_GAP + HOME_MEDIA_ROW_GAP`, and while visible pushes a top-aligned app list
down by its own measured height (`HomeMediaLayout.listTopPx` replaces `handlePx` for the list's offset, max height and the compact-spacing
check). A bottom-aligned list stays put and the row fills the gap. Its height is kept after it hides, and it is not composed
in clock adjust mode (so the handles own that space), so neither shifts the list. Its taps are scoped to the art and the
title, so Home's own long-press still works around it.

**Pressing Home** (`LauncherActivity.onNewIntent` → `LauncherViewModel.homePressedEvent`) collapses
everything back to bare Home, where Back only peels off the top layer. `HomeDrawerRoute`'s collector clears
focus, resets the clock adjust sheet and the clock widget picker, and closes the Drawer, Hub and carousel
axes — each close in its own `launch`, never inline: a drag landing on the same `Animatable` throws a
`CancellationException`, and inline that escaped `collect` and unsubscribed the collector for good, so
Home silently stopped working until the app restarted (`HomeDrawerRouteTest`). Every sheet, dialog and
overlay that composes its own state subscribes with `DismissOnHomePress` — `ThemedModalBottomSheet` does it
for every action menu and for the facet automation rule editor (a settings sheet, so a Home press while it is
open closes it and drops the draft), and `FolderContentsSheet` calls it directly; a new one must do the same.
The exception is an overlay inside the Drawer (the search sheet, the contact connections sheet): Home closes the
Drawer around it, so it stays as it is and slides out with the Drawer, then resets once the Drawer is closed
(`isDrawerOpen` false) with no exit transition. Closing it on its own as well made the two motions fight (`HomeDrawerRouteTest`).
The App Vault overlay is the same kind of overlay inside the Drawer: the Drawer closing closes it (`HomeAppDrawerOverlay`) and `HomeAppVaultOverlay` then locks it, so the next open asks for the PIN again ([23](23-flow-app-vault.md)). The Hidden apps overlay (`HomeHiddenAppsOverlay`) closes with the Drawer the same way ([24](24-flow-hidden-apps.md)). A Home press while the launcher is already in front and bare (Drawer, Hub, carousel, clock adjust, pickers, Private Space, the App Vault and sheets all closed) instead opens the Drawer and focuses its search field, but only when the opt-in "Home button opens search" setting (`homeOpensSearch`, off by default, Settings → Gestures) is on; `HomeDrawerRoute` reads it from `LauncherUiState.homeOpensSearch` before closing anything. `LauncherActivity.onNewIntent` passes `whileResumed` (true unless the activity was stopped since it last resumed: a Home press on bare Home only pauses it, but returning from another app stops it first; `lifecycle.currentState` can't tell them apart, as both reach `onNewIntent` in STARTED) to `LauncherViewModel.onHomePressed`, which `HomeDrawerRoute`'s collector reads as `homePressedWhileResumed` before it closes anything, then bumps `DrawerSearchBarConfig.focusRequest`. A press from another app, or with anything open, only returns to bare Home (`HomeDrawerRouteTest`).

The full-screen overlays drawn over a live Drawer or Hub (App Vault, Hidden apps, Private Space, the widget picker) put `Modifier.blockTouchesBehind()` (`components/`) on their root: a background alone lets a press on empty space reach what is underneath (`OverlayTouchBlockingTest`). A new one needs it too.
Samsung's swipe-up gesture injects `KEYCODE_HOME` itself, so it reaches this path exactly like the button.

**Double-tap to lock** (currently disabled: the manifest service, the Gestures switch, the Permissions row and `onEmptySpaceDoubleTap`'s body are commented out until the Play AccessibilityService declaration is approved). `homeEmptySpaceGestures` also reports a double-tap on empty Home (idle clock-adjust mode only; the
detector has no `onTap`, so nothing is delayed) as `HomeScreenActions.onEmptySpaceDoubleTap` → `HomeViewModel.onEmptySpaceDoubleTap()`.
That reads `doubleTapToLock` (opt-in, off by default) and, when on, calls `LockScreenController.lock()`. The controller holds the
lock lambda that the connected `FacetAccessibilityService` attaches (`performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)`, which keeps
biometric unlock working); with no service connected it is a no-op. The service requests no events and reads no screen content, and
is enabled from system Accessibility settings after `AccessibilityAccessExplanationScreen`, checked by
`AccessibilityAccessRepository.isGranted()`. Settings → Gestures (`GesturesScreen` / `GesturesViewModel`) lists every Home gesture
with a *Swipes* card (a row per swipe showing its action; tapping it opens a `ThemedModalBottomSheet` of the actions,
where one another swipe already has asks first through `ConfirmDialog`), the empty-space long-press as a read-only row,
and switches for the two opt-in ones; the lock switch reads
on only while the service is enabled, and turning it on without access routes through the explanation screen. The Permissions
screen has a matching Accessibility access row. `HomeViewModelTest`, `LockScreenControllerTest`, `GesturesViewModelTest`,
`GesturesScreenTest`, `HomeScreenTest` and `HomeDrawerRouteTest` cover it.

Because the transition tracks the finger, none
of these can be `NavHost` transitions — Home, Drawer, Hub and Carousel are composed together
under the single `HOME` destination, and the keyboard is dismissed on drawer close
(`KeyboardDismissalTest`). Everything else (settings, pickers, facet settings) is a real
`FacetDestinations` route.

## Smart groups layout

`DrawerPresentation.TABS` ("Smart groups", set in Settings → App Drawer) shows the grid of one group at a time with a pill of group icons (`DrawerCategoryTabBar`) along the bottom. `AppDrawerScreen` scopes the browse list to the selected tab through `rememberDrawerCategories`; searching still looks through every app. The tabs are groups (`DrawerGroup`, Room `drawer_groups`): the six starter groups (`StarterGroup`: Social, Entertainment, Productivity, Finance, Utilities, Shopping, Other) are ordinary rows the user can rename, re-icon, reorder and delete (at most 8 groups and 20-character names; edited on the Edit groups screen, below). A group is **smart** when it is linked to finer categories (`group_categories`, e.g. Entertainment = games, media, photos, news) and **custom** when it has none.

A long-press on a tab picks it up (`PickUpReorderHost`, horizontal, with the usual haptic): its name floats above the bar, the others make room, and release drops it there. Release in place changes nothing, and a slide without the hold still switches tabs. The new order goes to `DrawerViewModel.reorderGroups` → `DrawerGroupRepository.reorderShown`, which reorders only the groups on the bar and leaves empty ones in their places. Screen readers get "Move left" and "Move right" actions on each tab.

An app's group is a stored choice (`app_group_assignments`, with a source of `USER` or `SMART`); nothing is worked out when the drawer draws. `PlaceAppsInGroupsUseCase.keepPlaced` (started in `LauncherViewModel.init`) gives each app with no choice a group the first time it is seen: the group for its category, else the fallback group (`fallbackGroup`: the one that began as Other, else the last). An app whose group was deleted also falls back. `PopulateGroupsUseCase` re-runs smart grouping for one group or all (`planPopulate`), and counts how many moves undo a `USER` choice so the caller can warn first. `categoryOf` uses the app's declared `ApplicationInfo.category` unless that is missing or "productivity" (Android's catch-all for banks, VPNs and readers). Then the bundled list decides (`assets/app_categories.tsv`, package to `AppCategory`, read once by `AppRepository` into `AppInfo.bundledCategory`; nothing is looked up online), then generic package-name words, else productivity or Other. The list was built from popular-app charts and Play listings (India, US, Brazil, Indonesia, Germany), plus single entries for apps the charts miss.

There are 18 `AppCategory` values including Other. `smartGroupFor` picks the group for one: the group linked to it, else the starter group it began in (so a group stored before a category existed still takes it, and deleting a split-off group sends its apps back), else the same two steps for each of `AppCategory.fallbacks` (for example Finance to Productivity, Photos to Utilities). Adding a smart group takes its category away from whichever group held it (`DrawerGroupRepository.addGroup`). A category is suggested unless a group holds only that category or it is the starter's own namesake.

`HomeAppDrawerOverlay` passes the groups and each app's group in `DrawerAppearance.groups` (`DrawerGroups`; null in the other layouts, which also hides the menu row). The menu's Category row (`GroupChoice`) lists the groups and `DrawerViewModel.setAppGroup` stores a `USER` choice. Tab icons come from the stored key (`ui/components/GroupIcons.kt`, 25 icons). Tabs show only groups that have apps; touching the pill and sliding along it moves the selection under the finger (`detectHorizontalDragGestures`), and a tap selects as usual; the selected tab is kept while the screen lives (`rememberSaveable`), not stored. No network is used and folders play no part. Backups carry the groups and choices in `BackupBundle.drawerGroups` / `groupAssignments` (a backup without them leaves the groups as they are).

**Edit groups** (`FacetDestinations.EDIT_GROUPS`, `EditGroupsScreen` + `EditGroupsViewModel`) is reached from the drawer's ⋮ sheet (`DrawerSearchBarConfig.onEditGroups`, tag `drawer_search_overflow_edit_groups`, shown only in this layout, threaded as `HomeDrawerActions.onEditGroups` from `HomeDrawerRoute.onNavigateToEditGroups`) and from the "Groups" row of Settings → App Drawer (`drawer_groups_row`, shown only in this layout). It lists the groups with a drag handle (`DragReorderState`, committed once on release through `DrawerGroupRepository.reorder`), a 3-dot menu per row (Edit, Delete) and a tap-to-edit row. **Add group** opens `AddGroupSheet`: the smart categories found on the phone that no group is linked to, with app counts, then "Create your own". A suggestion adds a smart group (named and iconed from the category) and straight away asks whether to re-organize apps into it; "Create your own" opens the editor for a custom group and, once saved, its apps picker. `GroupEditorSheet` edits the name (20 characters), the icon (the 25 in `GROUP_ICONS`), opens "Apps in this group" (`GroupAppPickerScreen`, the shared `AppPickerScreen`: adding stores a `USER` choice, removing sends the app to the fallback group, which itself cannot be emptied that way) and, for a smart group, "Regroup automatically" (Save is "Save group"). The Other starter group is itself smart, linked to the Other category, so it collects the apps nothing else claims and can be regrouped like the rest. Regroup (one group, or "Regroup all groups") first shows `PopulateRequest` in a dialog that counts the moves and how many undo the user's own placements; nothing moves until confirmed. Deleting a group with apps asks first, with a "Move apps" dropdown: Automatically (each app to the smart group for its category, else the fallback group) or a chosen group (stored as the user's choice); `DeleteGroupUseCase` places the apps before deleting; the last group cannot be deleted, and Add is disabled at 8 groups. The tab pill shrinks each tab's side padding when 8 tabs would not fit a narrow phone.
