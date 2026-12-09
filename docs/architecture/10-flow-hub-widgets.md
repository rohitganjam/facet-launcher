# 10 — Flow: Hub Widgets (host lifecycle, add, move, resize, delete, orphans)

The Hub is Facet's widget surface: a 5-column grid (`HUB_COLUMNS = 5`, `HUB_MAX_ROWS = 50`,
`HUB_MAX_WIDGETS = 20` in `domain/HubGridConstants.kt`) hosting real `AppWidgetHostView`s.
Two stores cooperate: the **system** `AppWidgetService` owns bindings (which `appWidgetId` maps to
which provider), Facet's Room `widget_placements` owns *where* each id sits.

The Hub also holds widgets the app draws itself (weather, agenda, now playing). They share `widget_placements`, and so the move, resize, delete and landscape paths below, but have a negative id, no provider and no orphan state; see [20](20-flow-native-widgets.md).

## 1. Who owns what

```mermaid
flowchart LR
    subgraph SYS["Android AppWidgetService"]
        H["host id 1024\nappWidgetId → provider binding\n(survives Facet data clear)"]
    end
    subgraph APP["Facet"]
        LH["LauncherAppWidgetHost : AppWidgetHost\nproviderChanges: SharedFlow&lt;Int&gt;"]
        AWR["AppWidgetRepository (@Singleton)\nallocate / bind / configure / createHostView\nupdateWidgetSize / delete / start&stopListening"]
        WPR["WidgetPlacementRepository\nwidget_placements (appWidgetId PK, row, col, colSpan, rowSpan, profile, userId)"]
        UC["ObserveHubStateUseCase\ncombine(placements, merge(refreshTrigger, providerChanges))\n→ HubWidgetState(isOrphaned = getAppWidgetInfo(id) == null)"]
        VM["HubViewModel"]
        SCR["HubScreen / HubGrid / HubWidgetTile"]
    end
    H <--> LH
    LH --> AWR
    AWR --> UC
    WPR --> UC
    UC --> VM --> SCR
    SCR -- "createHostView(context, id)" --> VM --> AWR
```

- **Host listening** is tied to visibility, not process: `HomeHubOverlay` (`ui/launcher/HomeOverlays.kt`, wired from `HomeDrawerRoute`) calls
  `hubViewModel.onHubVisible()` → `AppWidgetRepository.startListening()` when the Hub opens (or a clock widget is on Home) and
  `onHubHidden()` → `stopListening()` in the `DisposableEffect`'s `onDispose`. Widgets don't receive updates while the Hub
  is closed.
- **Orphans**: a placement whose `appWidgetId` no longer has provider info (provider uninstalled,
  Work Profile removed, or bindings lost) is rendered as `OrphanedWidgetTile` with
  *Remove* (`DeleteWidgetUseCase`) / *Keep space* (`onKeepOrphanSpace` — no-op, the row stays).
  A hosted widget on Home's clock stack is orphaned the same way (`ClockWidgetHostController.isOrphaned`, re-checked on each
  Home resume); that page draws the same tile with *Remove* only (`ClockWidgetFacetController.remove` →
  `RemoveClockStackItemUseCase`), at its saved size or a placeholder one. Home keeps one built view per widget page of the stack (`ClockWidgetHostCache`, created in `HomeDrawerRoute`, the other pages built one per frame when the stack changes, dropped with the page or on leaving Home), so a swipe re-attaches a view instead of inflating one. The pages either side of the visible one also stay composed and attached (parked out of sight, see `12`), so a widget is never detached and re-attached as a swipe reaches it. Each page is sized by its own widget (`HomeWidgetSizing` is asked per widget id) and a page not yet shown is clamped to the same room as the visible one (`ClockGeometry.widgetRoomPx`, `HomeFrame.neighborWidgetSizePx`), so it never resizes as it lands. A hosted view is only told its size when that size changes (`ClockWidgetTile`), since every push makes the provider redraw. Only the built-in clock page carries the calendar events list under it; a widget page draws just the widget (`ClockBlock` skips `CalendarEventsBlock` when a widget id is set). The tile has a surface background at the drawer's default 60% opacity so it reads over a busy wallpaper.
- Providers are enumerated per profile
  (`userManager.userProfiles.flatMap { getInstalledProvidersForProfile(it) }`), so Work Profile
  widgets appear in the picker tagged with their `AppProfile`; `widget_placements.profile/userId`
  record which profile a placed widget came from.
  The owning app's label is looked up through `LauncherApps` for the provider's own profile (`AppRepository.appLabelFor`), since the
  personal `PackageManager` cannot see a work-only app. Android only returns a Work Profile's providers to the personal launcher for
  packages the work admin has allowed (`addCrossProfileWidgetProvider`), so an unmanaged work profile contributes none.
  The picker (the Hub's and the Home clock page's) splits the list by profile: when a Work Profile has widgets it shows a Personal | Work
  tab row (`ProfileTabRow`, shared with the app drawer) and each tab lists only its own widgets (`pickerState`); with none there are no
  tabs. The widgets Facet draws itself are on the Personal tab.

## 2. Add a widget (`HubWidgetPickerViewModel`)

```mermaid
sequenceDiagram
    autonumber
    participant P as HubWidgetPickerScreen
    participant VM as HubWidgetPickerViewModel
    participant AWR as AppWidgetRepository
    participant SYS as AppWidgetManager / Host
    participant UC as PlaceWidgetUseCase
    participant WPR as WidgetPlacementRepository
    P->>VM: onProviderSelect(option)   (a widget Facet draws itself takes onNativeWidgetSelect(type) instead, with no bind or configure, see 20)
    VM->>WPR: observeAll().first()  (existing.size ≥ HUB_MAX_WIDGETS → AddFailed(HUB_FULL))
    VM->>AWR: allocateAppWidgetId()
    AWR->>SYS: host.allocateAppWidgetId()
    VM->>AWR: bindAppWidgetIdIfAllowed(id, provider, userHandle)
    alt bind allowed (Facet is default launcher / previously granted)
        AWR-->>VM: true
    else needs user consent
        AWR-->>VM: false
        VM-->>P: HubAddWidgetEvent.LaunchBindPermission(createBindIntent(...))
        P->>VM: onBindResult(granted)   (false → failAndRelease)
    end
    VM->>VM: proceedAfterBind(id)
    VM->>AWR: createConfigureIntent(id, info)
    alt provider has a configure activity
        VM-->>P: HubAddWidgetEvent.LaunchConfigure(intent)
        P->>SYS: WidgetConfigureActivity → startConfigureActivity → host.startAppWidgetConfigureActivityForResult
        P->>VM: onConfigureResult(ok)   (false → failAndRelease)
    end
    VM->>VM: finishPlacing(id, providerPackage, providerClass)
    VM->>AWR: defaultSpanFor(info) → (cols, rows) from targetCellWidth/Height or minWidth/Height, coerced to grid
    VM->>UC: PlaceWidgetUseCase(existing, colSpan, rowSpan) → Placed(row, col) | HubFull
    VM->>WPR: upsert(WidgetPlacementEntity(id, provider, row, col, colSpan, rowSpan, profile, userId))
    VM-->>P: HubAddWidgetEvent.WidgetAdded
    Note over VM,AWR: any failure path → failAndRelease: deleteAppWidgetId(id) + AddFailed(reason)
```

**Listing.** The picker opens at once with its header and search field and a spinner (`HubWidgetPickerUiState.loading`) in place of the list. The first collection of `uiState` starts one `loadPickerOptions` call on `@IoDispatcher`, which reads every installed provider's label, span and preview (`AppWidgetRepository.getWidgetProviderOptions()`) and drops vaulted apps. The result is cached while the picker is open and dropped by `refresh()`, which the overlay calls on each open, so installs and uninstalls show up and the list is read behind the spinner, never during the slide-out (`reset()` on close clears only the search and tab). `ClockWidgetPickerViewModel` shares the same loader and state.

**Configure** always goes through `WidgetConfigureActivity`, an invisible in-app trampoline: the only public way to open a
provider's configure activity is `AppWidgetHost.startAppWidgetConfigureActivityForResult`, which needs an Activity and a
request code, and it is the only way that reaches a Work Profile provider or an unexported configure activity. The trampoline
returns the provider's result (`RESULT_CANCELED` if it couldn't start). The Widget stack's add, replace and Configure, and
backup restore, use the same intent.

`PlaceWidgetUseCase` is pure: it scans rows top-down, columns left-right for the first
rectangle that doesn't overlap an existing placement; with `preferredRow/Col` (backup restore) it
tries that slot first.

## 3. Move, resize, delete (`HubViewModel`)

```mermaid
flowchart TB
    G["HubGrid gesture\n(detectGrabOrResizeGesture in WidgetGrabGesture.kt / WidgetResizeHandle)"]
    G -- "onWidgetDrop(id, row, col, colSpan, rowSpan)" --> RD["ResolveWidgetDropUseCase\nmove target; push each overlapped widget\nright-then-down; null if anything can't fit"]
    G -- "onWidgetResize(id, row, col, colSpan, rowSpan)" --> RR["ResolveWidgetResizeUseCase\nresize target; cascade-push overlapped widgets\nstraight down; null if past HUB_MAX_ROWS"]
    G -- "onWidgetDroppedOnTrash(id)" --> DEL["DeleteWidgetUseCase\nwidgetPlacementRepository.deleteById(id)\nappWidgetRepository.deleteAppWidgetId(id)\n(skipped for a native widget, id below 0)"]
    RD --> M["mergeResolved(current, resolved)"]
    RR --> M
    M --> C["CompactWidgetsUseCase\nevery widget floats up until it rests on another"]
    C --> COMMIT["commitPlacements → upsert × n"]
    DEL --> C2["CompactWidgetsUseCase(remaining) → commitEntities"]
    COMMIT --> ROOM[(widget_placements)]
    C2 --> ROOM
    ROOM --> UC["ObserveHubStateUseCase re-emits"]
    TILE["HubWidgetTile onSizeChanged"] -- "updateWidgetSize(id, wDp, hDp)" --> OPT["AppWidgetManager.updateAppWidgetOptions\nOPTION_APPWIDGET_MIN/MAX_WIDTH/HEIGHT"]
```

- **Long-press then drag** moves a widget; **long-press released in place** turns on resize mode and opens
  the widget's menu (Configure widget for a widget with settings, Remove widget) together, in portrait and
  landscape. An orphaned widget gets only the menu. The menu is not focusable (`HUB_WIDGET_MENU_PROPERTIES`),
  so a touch on a handle reaches it: the drag closes the menu and resizes. Back closes the menu and resize mode;
  a tap anywhere else in the grid closes both.
- **While a resize handle is dragged** the widget's box and its handles follow the finger exactly
  (`HubResizeGrid.freeRect` in `HubResizeGeometry.kt`: never below the widget's smallest size or past the
  grid), and an outline (`hub_resize_target_preview`) shows the cells it will take (`snappedSpan`, each
  dragged edge to its nearest cell boundary). The provider is only told the snapped size, so it redraws
  once per boundary, not every frame. On release the box glides from where the finger left it into those
  cells (`RESIZE_SETTLE_SPEC`, no bounce) and holds them until the saved row changes, or for
  `RESIZE_SAVE_GRACE_MS` if nothing was saved, so it never flashes back to the old size first. Landscape
  does the same with its one handle.
- **Handles** are arcs on the corners of a rounded outline (`WidgetResizeHandle.kt`, drawn by `ui/components/ResizeOutline.kt`), with a thinner inner line on the corner being pulled.
  Portrait has all four; a drag changes width and height together, and the opposite corner stays put. The grid
  only auto-scrolls once a corner is pulled outward vertically.
- A drop or resize that can't be resolved (`null` from the use case) is silently rejected — the
  tile snaps back; nothing is written.
- Every successful mutation ends with `CompactWidgetsUseCase` so the grid never keeps a gap
  above a widget.
- `updateWidgetSize` tells the provider its real rendered size so responsive widgets
  (`targetCellWidth` aware) lay out correctly. The Home clock-widget tile pushes its committed
  size through the same call, from the view `update` receives (not a remembered reference).
- `createHostView`/`createPreviewHostView` set the host view's padding to 4dp
  (`WIDGET_HOST_PADDING_DP`), replacing the platform's 8dp default for Hub and Home alike. The
  size pushed to the provider is the outer box, so its content area is 8dp smaller each way.

## 4. Persistence & recovery matrix

| Event | System binding | `widget_placements` row | What the user sees |
|---|---|---|---|
| Add completes | created | created | tile |
| Add fails at bind/configure/placement | released (`deleteAppWidgetId`) | none | `AddFailed(reason)` snackbar |
| Delete (trash / orphan Remove) | released | deleted | gone |
| Provider app uninstalled | binding invalid | row kept | `OrphanedWidgetTile` (Remove / Keep space) |
| Work Profile removed | bindings gone | rows kept (`userId` still set) | orphan tiles |
| Facet data cleared / reinstalled | **kept** (host id 1024 is stable) | gone | nothing — the bindings leak until the system GCs them |
| Backup restore | new ids allocated per widget | re-created via the picker state machine | interactive re-bind list (see 09 §3) |

## 5. Landscape layout

In a landscape-layout window (see [17](17-flow-home-layout.md) §1) the Hub shows `HubLandscapeGrid`
instead of `HubGrid`. Same widgets, same sizes, a different arrangement:

- **No idle scroll.** The grid's 16dp side padding is inside its scroll area, so the content floor is the window width less that padding; otherwise the grid scrolls by twice the padding with nothing in it, and the swipe that pulls the Hub in shifts every widget left.
- **Fixed cells.** Each cell is `HUB_LANDSCAPE_CELL_SIZE` (64dp, 4dp gaps), so a widget has the same size
  on any window, as the app grid's cells do. The grid has as many rows as fit the height
  (`hubLandscapeRows`, at least 2) and grows to the right, scrolling sideways.
- **Flow, not free placement.** Positions are not stored. `LandscapeHubUseCase.layout` orders the widgets
  (`OrderWidgetsForLandscapeUseCase`: those with a saved `landscapeOrder` first, lowest first, then the rest
  in portrait reading order) and packs them with `FlowPackWidgetsUseCase`: down each column, then across,
  each widget at the first free spot at or after the previous one, so the visual order always matches the
  list order. A widget taller than the rows is clamped to the rows on screen only.
- **`HubViewModel`** gets the row count from the screen (`onLandscapeRowsChange`) and exposes
  `HubUiState.landscapeWidgets`, empty until it has.

```mermaid
flowchart TB
    G["HubLandscapeGrid gesture"]
    G -- "onLandscapeWidgetDrop(id, dropRow, dropCol)" --> O["LandscapeHubUseCase.ordersAfterDrop\ncount the other widgets before the drop cell\nthen ReorderLandscapeWidgetUseCase renumbers all"]
    O --> S["upsert landscapeOrder on each changed row"]
    G -- "onLandscapeWidgetResize(id, colSpan, rowSpan)" --> R["onWidgetResize(id, portraitRow, portraitCol, ...)\nResolveWidgetResizeUseCase + CompactWidgetsUseCase"]
    G -- "Remove" --> D["onWidgetDroppedOnTrash"]
    S --> ROOM[(widget_placements)]
    R --> ROOM
```

- **Move** is a reorder: the dragged widget goes to the place in the flow where its top-left corner lands
  (landing on another widget's cell puts it just before that widget). It writes only `landscapeOrder` and
  renumbers every widget, so portrait positions are untouched.
- **Resize** has a bottom-right handle only (the top-left is where the flow put it). The size is shared
  with portrait, so it goes through portrait's own resolution, anchored on the widget's portrait cell, and may
  push portrait neighbours down. Portrait can therefore change from a landscape resize; landscape never
  changes portrait positions otherwise.
- **Add** (the picker) is unchanged and leaves `landscapeOrder` null, so a widget added later follows the
  ordered ones; before any landscape reorder it sits where portrait's reading order puts it.
- **Delete** renumbers nothing: the order is relative.
- **Backup:** `BackupWidgetPlacement.landscapeOrder` is optional (null for older files) and restored onto the
  re-added widget (see [09](09-flow-backup-restore.md) §3). No `CURRENT_BACKUP_VERSION` bump: it is additive.
