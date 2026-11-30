# Facet Launcher — Built Capabilities

A snapshot of what the app actually does today, written to support designing a first-run /
onboarding flow. Sourced from [`IMPLEMENTATION_PLAN.md`](IMPLEMENTATION_PLAN.md), the
[PRD](<Android launcher design planning/design_handoff_minimal_launcher/PRD.md>), the
[design handoff](<Android launcher design planning/design_handoff_minimal_launcher/README.md>),
and the code as of this branch.

- **Stack:** Kotlin + Jetpack Compose, single `:app` module, MVVM (composables → ViewModels →
  Repositories → `domain/` use cases), Hilt, Room, DataStore, Coroutines/Flow.
- **Min SDK 33 (Android 13), target SDK 36.** Primary test device: Samsung Galaxy M15 5G; dev
  emulator `Medium_Phone_API_36.1`.
- **Nav:** one `NavHost` (`ui/navigation/FacetNavHost.kt`). Home + App Drawer are a single route
  with a follow-finger transition; every other screen is a normal destination.
- **Phases 0–10 are essentially complete.** The two remaining unchecked items in the plan are
  **the first-run flow** and **the accessibility pass** (Phase 8), plus a handful of small tracked
  gaps noted per-section below.

---

## 1. What exists at launch today (no onboarding)

`LauncherActivity` (`HOME`/`DEFAULT`/`LAUNCHER` intent filter, `singleTask`) → `FacetNavHost`
starting at `HOME`.

- **`LauncherViewModel`** gates a real `isLoading` state: the screen renders nothing (wallpaper
  shows through the transparent window) until the first settings + installed-apps emission lands,
  with a 3 s timeout safety net.
- **`EnsureActiveFacetUseCase`** runs on every start: if there's no valid active facet, it
  adopts the first existing one or **creates "Facet 1" automatically**. So the app is always in
  a usable one-facet state on first launch — there is no "zero facets" state to design around.
- **`CleanUpUninstalledAppsUseCase`** runs for the process lifetime, hard-deleting favorites/dock
  rows for uninstalled packages.
- **No first-run detection exists.** There is no "has completed onboarding" flag, no
  `RoleManager`/`ACTION_HOME_SETTINGS` prompt, no gated first-launch screen. First launch drops
  the user straight onto Home. Adding onboarding means adding both the gate (a persisted flag) and
  the entry point.
- **Default-launcher status** is only surfaced in Settings (read via `DefaultLauncherRepository`,
  deep-links out via `ACTION_MANAGE_DEFAULT_APPS_SETTINGS`). Nothing prompts for it proactively.

---

## 2. Home surface

| Capability | Where | Notes |
|---|---|---|
| Custom clock widget | `ui/home/ClockBlock.kt`, `ui/home/clock/ClockTemplates.kt` | ~39 templates (`ClockTemplateId`) — typographic + shape-based, including Echo, Day Line (midnight to midnight) and Liquid Hour (the hour fills with the accent colour as it passes). Ticks off `ACTION_TIME_TICK` (no polling). 12/24h. Per-template accent color, meridiem, date style (Full/Condensed). |
| Clock style gallery | `ui/home/clock/ClockStyleGalleryScreen.kt` | Picks the style of the clock that was pressed (its own settings, per facet); templates scroll in a row at the top, which opens already scrolled so the applied style is in the middle. Calendar settings is a bottom sheet from the same long-press sheet, and so is the *Clock accessories* row (alarm, battery, weather). Includes Phase 10 "advanced" templates (Roboto Flex Wide/Narrow/Tech). |
| Widget position + size | `ui/home/ClockZoneHandle.kt`, `ClockCornerHandle.kt`, `HomeSheets.kt`, `ClockAdjustToolbar.kt` | Long-press a widget (the clock, its events, a Facet widget or a hosted one) → that widget's bottom sheet (`ThemedModalBottomSheet`) → "Adjust widget size & position": height handle (drag vertical zone), corner-drag resize (the clock's size is saved as a dp box, free width and height, in portrait and landscape, with the text sized to the tighter side (a background panel follows the box, not the text, and a long-press anywhere in the box opens the clock's sheet); unsized it draws at 0.8×), and an "Alignment" pill (left / center / right) just below the handle — dims to 25% and disables while dragging, no Done button (tap the widget or empty space to exit). The same sheet has the widget's settings (Clock styles and Calendar settings for the clock, "<Widget> settings" for Weather and Agenda), then the Widget stack, Replace and Remove. Per-facet. |
| Custom widget in place of the clock | `ui/home/ClockWidgetFacetController.kt`, `ClockWidgetHostController.kt`, `domain/SwitchFacetToNativeClockUseCase.kt` | Long-press sheet → "Use custom widget" swaps a clock-stack page (the native clock) for **any widget** (not limited to clock widgets), per facet, **free** (own `AppWidgetHost` id, own saved size). Switching back to the native clock releases the widget id. Replacing a page, removing and reordering never need Pro. |
| Widget stack (clock stack) | `ui/home/stack/ClockStackScreen.kt`, `data/ClockStackRepository.kt`, `domain/AddClockStackItemUseCase.kt`, `ReplaceClockStackItemUseCase.kt` | A facet's clock area holds several swipeable pages (the native clock plus hosted widgets), with page dots during and just after a swipe; reorder, configure, remove and add on the Widget stack screen. Each facet remembers its last page. **Pro:** free keeps one page, Pro allows up to 5; only *adding* past the limit is gated (Pro pill opens Facet Pro). After a lapse the stack stays saved but Home shows only the first page. See `docs/architecture/16-flow-billing.md`. |
| Landscape / large-screen Home | `ui/home/HomeLayoutMode.kt`, `HomeContent.kt`, `HomeLandscapeLayout.kt`, `HomeClockGeometry.kt`, `data/model/LandscapeOverrides.kt` | Portrait when the window is taller than wide or under 600dp, else landscape (clock pane, apps pane, dock; compact or roomy by height). "Allow landscape mode" (a facet's Orientation & alignment screen, with the apps list's alignment) off locks everything to portrait. Landscape has its own clock alignment, divider width, scale, hosted-widget size and list alignment, each falling back to portrait until set, at both launcher and facet level. See `docs/architecture/17-flow-home-layout.md`. |
| Clock alignment | `ClockAlignment` (LEFT/CENTER/RIGHT) | One value governs the clock (or hosted widget) and the calendar strip, except that with a background panel on a centred clock the events stay left-aligned. Per-facet (with the divider height; the clock's size is its own dp box). Set from adjust mode's Alignment pill. |
| Calendar events on clock | `ClockBlock.kt` + `ui/home/clock/CalendarEventsBlock.kt` | Real `CalendarContract` query. Event rows below the date, accent rule on next upcoming, tap → opens calendar app at that event. All-day toggle, per-calendar accent colors, per-calendar selection. **Gated on `READ_CALENDAR`** — shows a dashed permission strip when denied. |
| App list (Favorites / Recents / Most Used) | `ui/home/HomeSlots.kt`, `HomeAppList.kt`, `domain/ObserveHomeScreenStateUseCase.kt` | Per-facet `ListContentMode`. Section heading is dynamic (FAVORITES/RECENTS/MOST USED). |
| — Favorites | `data/FavoriteAppRepository.kt`, `DefaultFavoriteAppRepository.kt` | Up to 8. Global **Default favorites** list + per-facet override (`overridingFavorites`). Uninstall-collapse + hard delete. Reorder in Settings, not the picker. |
| — Recents / Most Used | `data/UsageStatsRepository.kt` | `UsageStatsManager`, 30-day window. **Gated on `PACKAGE_USAGE_STATS`** (special access). Shows a dashed strip + "Open settings" when ungranted; strip dismisses on tap. |
| App list layout | `AppRowPosition` (LEFT/RIGHT), `AppRowPresentation` (ICON_ONLY / ICON_AND_TEXT / TEXT_ONLY), `AppListVerticalAlignment` (TOP/BOTTOM), grid display (Icons / Text / Icons and text) | Per-facet overridable. |
| Shrink list to fit | `AppListShrinkToFit` (`ui/settings/DockAppsAppearanceScreen.kt`, `ui/home/HomeFrame.kt`) | List layouts only, off by default: a long Home list scrolls; on, it drops to Compact rows when Regular ones wouldn't fit. Per-facet overridable. |
| Dock | `data/DockAppRepository.kt`, `ui/home/DockIcon.kt`, `HomeContent.kt` | 0–5 apps, **shared by default, with a per-facet override** (`overrideDock`) — a facet inherits the launcher-wide dock until it opts to set its own. Icons, Text, or Icons and text display mode; never shrinks with the app list. Omitted entirely when empty. Reorder in Settings. |
| Notification badges | `data/FacetNotificationListenerService.kt`, `NotificationBadgeRepository.kt` | Dot or Count (capped `9+`) on favorites list, dock, and drawer. Respects system silent-channel suppression, filters group summaries. **Gated on notification listener access** (special access). |
| App launch | `LauncherActivity.launchApp` | `ACTION_MAIN`/`CATEGORY_LAUNCHER` component intent. |
| App long-press context menu | `ui/components/AppContextMenu.kt`, `data/AppShortcutRepository.kt` | App info, Uninstall (`REQUEST_DELETE_PACKAGES`), and the app's own published shortcuts (App Shortcuts API — requires Facet to be default launcher; silently omitted otherwise). Rename is **not** built (deferred to icon-pack work). |
| Home ↔ Drawer gesture | `ui/launcher/HomeDrawerRoute.kt` | Swipe up opens drawer (follow-finger, velocity + distance commit). |
| Home press / Home gesture | `LauncherActivity.onNewIntent` → `LauncherViewModel.homePressedEvent`; `ui/components/DismissOnHomePress.kt`, `ThemedModalBottomSheet.kt` | Collapses everything to bare Home: Drawer/Hub/carousel close (each close in its own job — an interrupted animation must never end the collector), clock sheet + widget picker reset, every sheet/dialog dismisses. Samsung's swipe-up gesture injects `KEYCODE_HOME`, so it takes the same path. |
| Swipe down → notification shade | `data/NotificationShadeRepository.kt` | Wired in `HomeDrawerRoute`; `EXPAND_STATUS_BAR`. Not fully verified on-device per the plan. |
| Swipe left → Switch Facets | `ui/facets/FacetCarouselScreen.kt` | Opens the facet carousel (swipe right opens the Hub). A long-press on empty space opens a sheet with Facet settings and Launcher settings (and Add widget and Widget stack while the stack is empty); a long-press on a widget opens that widget's own sheet instead. |
| Return-to-home on HOME intent | `LauncherActivity.onNewIntent` → `LauncherViewModel.onHomePressed` | Pops nav back to Home. Marked "not yet tested" in the plan (Phase 7). |
| Live wallpaper behind UI | `res/values/themes.xml` | `windowShowWallpaper=true` + transparent window background — OS composites the real wallpaper. No `WallpaperManager` code. `values-v29/themes.xml` also turns off the system status/nav contrast scrims. |

---

## 3. App Drawer

| Capability | Where | Notes |
|---|---|---|
| List presentation | `ui/drawer/AppDrawerScreen.kt` | Letter section headers, `DrawerListItemSize` (Compact/Regular/Spacious). |
| Grid presentation | same | `LazyVerticalGrid`, `DrawerGridSize` 4×4 / 4×5 / 5×5 / 5×6. Flat grid, no headers. |
| Show icons / show labels | `showDrawerIcons`, `showDrawerLabels` | Conditional on List vs Grid. |
| Alphabet rail (right + left edge) | `ui/drawer/AlphabetRail.kt`, `domain/GroupAppsByLetterUseCase.kt` | Locale-correct bucketing via `android.icu.text.AlphabeticIndex`. Left-edge access always on. Forgiving 90%-height touch zone. |
| Search (apps) | `ui/drawer/DrawerViewModel.kt`, `domain/RankBySearchRelevanceUseCase.kt` | Type-to-filter, starts-with ranks above contains. Search bar Top or Bottom. |
| Search (contacts) + quick actions | `data/ContactRepository.kt`, `ui/drawer/ContactConnectionsSheet.kt` | **Gated on `READ_CONTACTS`** (toggle in App Drawer settings triggers the request; denial reverts). Contacts section omitted when ungranted. Tap a contact → bottom sheet with Call / Message / Email / WhatsApp + dynamically-discovered third-party connections (via `ContactsContract.Data` + `AccountManager`). Multi-number disambiguation page. |
| Overflow menu → Launcher settings | `AppDrawerScreen.kt` | 3-dot menu in the search bar. |
| Hidden apps (per facet) | `ui/hidden/`, `data/HiddenAppRepository.kt` | A facet leaves chosen apps out of its drawer, search and Home. Long-press → Hide; manage from the 3-dot menu (active facet) or facet settings. No PIN, placements kept. |
| Drawer opacity | `drawerOpacity` (default 0.6) | Translucent overlay on `SurfaceContainer`. |
| Live app-list refresh | `data/AppRepository.observeInstalledApps()` | `LauncherApps.Callback` — install/uninstall/update reflected without restart. |

---

## 4. Facets

- **1 facet by default, max 3** (`FacetRepository.MIN_FACETS`/`MAX_FACETS`). The last remaining
  facet can't be deleted.
- **Switch Facets** (`FacetCarouselScreen`) — swipe left on Home. Translucent overlay over Home.
  Swipe to browse, **tap any card (centered or peeking) to apply immediately**. Live preview
  cards render each facet's real clock + favorites + dock (that facet's own if overridden,
  otherwise the shared default) + calendar events. Right-aligned "Reorder" button → Manage Facets.
- **Manage Facets** (`ManageFacetsScreen`) — Settings → Facets. A Facet automation card at the top, then a drag-to-reorder list, per-row
  overflow (Facet settings / Delete), pinned "Add facet" row (capped at 3).
- **Add facet** — a new facet is named `Facet N` and **inherits the launcher-wide defaults**
  (default favorites and dock) until it overrides them; its clock starts from the built-in defaults. It does not copy
  another facet's settings.
- **Delete facet** — `ConfirmDialog` required; blocked at 1 remaining.
- **Facet settings** (`FacetSettingsScreen`) — Activate (header), a Rename row, a Home card
  (Widgets, Dock & Apps appearance), and an Apps and folders card
  with one destination per other overridable area: Apps list, Dock. A clock's style and calendar
  are its own, set from the clock's long-press sheet. Laid out like the main
  Settings screen. Each destination
  has its own Inherit/Override switch, so a facet only stores what differs from the defaults.
- **Per-facet widget in the clock slot** — a facet can replace its native clock with any hosted widget (own
  `AppWidgetHost` id, released on delete or when switched back to the native clock).

### Automation (shortcuts + deep link)

- **One dynamic app shortcut per facet**, labelled `Switch to <facet name>`
  (`data/FacetShortcutRepository.kt`), so automation apps that list and run app shortcuts can
  switch the active facet without opening Facet's UI. Kept in sync with the live facet list by
  `SyncFacetShortcutsUseCase` (add / rename / reorder / delete).
- **Deep link** `facetlauncher://facet/{id}` for tools that launch links (the id is the facet's
  stable row id, not shown in the UI).
- Both funnel into `ActivateFacetByIdUseCase`. The trigger is keyed on the facet id, so **renaming
  a facet only changes the shortcut label — existing automations keep working**. A stale shortcut
  or a bad id is a no-op.
- Not yet verified against specific automation apps (Samsung Modes & Routines, Tasker); the code
  documents them as the intended targets.

### What's new (in-app release notes)

`ui/settings/WhatsNewScreen.kt` + `WhatsNewViewModel.kt`, reached from Settings → About → **What's new**. One card per release,
newest first, with the installed version marked; each release lists its **New** and **Improved** bullets. The content is bundled
as `app/src/main/assets/whats_new/<version>.md` and read by `data/ReleaseNotesRepository.kt` (parsed by `ReleaseNotesParser.kt`).
`scripts/release.sh` drafts the file for each release before the build and pauses for sign-off (see `CLAUDE.md`); it is separate
from the `release_notes/` change log. English only. Backfilled from 0.1.10.

### Facet automation (built-in rules)

`ui/settings/automation/` + `domain/` + `data/`. Settings → **Facet automation**, or the card at the top of Manage Facets. See
[`docs/architecture/15-flow-facet-automation.md`](docs/architecture/15-flow-facet-automation.md).

- **Rules switch the active facet by themselves.** A rule is a target facet, one trigger, and an end
  behavior (return to the previous facet, switch to another, or stay). Triggers: a **schedule** (days and
  a From/Until window, to the minute, overnight allowed) and, with Pro, **Bluetooth device**, **Wi-Fi**
  (any network or a named one), **headphones**, and **battery** (charging or not, below or above a level in
  5% steps). Device triggers can be "while connected" or "while not connected".
- **Manual wins.** Choosing a facet yourself, or with a shortcut or deep link, pauses any rule that is
  already running until it ends. The automation screen says why Home looks the way it does.
- **Evaluated when you look at the phone** (screen on, unlock, Home press, startup, device changes),
  never with alarms, so nothing switches under you mid-use. No toast on an automatic switch.
- **Permissions only when needed:** `BLUETOOTH_CONNECT` when you pick a Bluetooth rule, location when you
  pick a *named* Wi-Fi network (Android needs it to read a network name). Refusing keeps the previous
  trigger and offers "Open settings". A rule whose permission is later revoked is paused, not deleted.
- **Free vs Pro.** Free: 2 schedule rules. Pro: more rules and every device trigger. A lapsed plan pauses
  the extra rules (first two schedule rules stay), never deletes them. Everyone is entitled until billing
  exists; the Facet Pro screen (Settings → Facets → Facet Pro, and wherever a Pro limit is hit) shows what Pro gives, the Play price, Buy and Restore purchases. Purchases need a Google Play build; a debug build has a Force Pro / Force Free switch in Settings.
- Nothing leaves the device; rules are stored in the local database. Not included in backup/restore yet.

---

## 5. Launcher Hub (widgets)

`ui/hub/` + `data/widget/`. Swipe right from Home.

- Add via system widget picker → allocate/bind/configure flow (`HubWidgetPickerScreen`), handles
  bind-permission dialog and configure activities.
- Fixed 5-column grid (`HUB_COLUMNS`), grows vertically to 50 rows, **20-widget cap** with a real
  at-capacity strip.
- Drag to reposition (displaces neighbors), corner-resize (cascade push-down), remove
  (`deleteAppWidgetId`).
- Orphaned-widget tile (provider uninstalled) with Remove / Keep space.
- Placement persisted in Room (`WidgetPlacementEntity`) — survives process death by construction.
- Sets `OPTION_APPWIDGET_SIZES` + prefers `targetCellWidth/Height` for span (One UI fixes).
- **Known open issues:** `HubGestureTest.movingAWidgetAfterResizingIt...` and
  `HubScreenTest.removingAnOrphanedWidget...` time out (real, pre-existing, unfixed).

---

## 6. Appearance & theming

| Capability | Where | Notes |
|---|---|---|
| Light + dark scheme | `ui/theme/Theme.kt` | `ThemeMode` LIGHT / DARK / SYSTEM (default). |
| Status bar icons | `SystemBarIconStyle`, `ui/theme/SystemBars.kt` | Default (matches the theme) / Light / Dark for status + 3-button nav icon color over the wallpaper (Home, Hub, carousel, Drawer). Opaque screens always follow the theme; Private Space is always light. Global; in backups. The gesture pill adapts by itself. |
| Accent color | `accentFromSystem` (default true) | Material You from wallpaper (`WallpaperAccentRole` primary/secondary/tertiary) OR a fixed `AccentSwatch` picker. |
| Icon render mode | `IconRenderMode` | System default OR monochrome overlay (tints via `Icon.getMonochrome()` or a bitmap transform with the accent). Global, not per-app. An applied icon pack stands in for it. |
| Launcher font | `LauncherFontOption` | Base font for all text roles except clock/calendar (which have their own picker + a "Default launcher font" option). |
| Font weight | `homeAppsFontWeight`, `calendarFontWeight` | `FontWeightOption` (6 stops). Home-apps weight scopes to app list + dock + drawer labels. Calendar weight is facet-overridable. |
| App label color | `appLabelColorOption` (`ClockColorOption`) | THEME (Follow theme) / LIGHT / DARK / ACCENT_PRIMARY / ACCENT_SECONDARY. |
| Icon shape | `IconShape` (SQUIRCLE default, ROUNDED, CIRCLE, SQUARE) | Global outline for app icons, picked in Appearance with each option drawn in its own shape; the selected one gets an accent ring with a gap. An applied icon pack's shape wins for the icons it draws. |
| Icon size | `iconScalePercent`, `AppIconSize` + `LocalIconScale` (`ui/components/AppIcon.kt`) | One size for every app icon on Home, the dock, the drawer, folders and Private Space (44dp at 100%; Compact rows 36dp), scaled 80–120% in 1% steps from the Icons screen. Settings screens and pickers stay fixed. Global. |
| Live preview card | `AppearanceSettingsScreen.kt` | Wallpaper-backed sample of app rows + dock icon. |
| Appearance screen order | `AppearanceSettingsScreen.kt` | Preview, then Dock & home (one "Dock & Apps appearance" row), Notifications (a "Notifications and media" row) and General (one "Fonts, themes and icons" row). Launcher-wide only; there is no Clock & calendar section (a clock's settings live on the clock). |
| Per-app label rename | **Not built.** | |
| Third-party icon packs | `data/iconpack/`, `ui/settings/IconsScreen.kt` (see [19](docs/architecture/19-flow-icon-packs.md)) | Free. Installed packs (Nova/ADW/Apex/GO theme intents) shown by their own app icon under "External"; one applies launcher-wide in place of the built-in style. Exact activity then package lookup, `iconback`/`iconmask`/`iconupon` theming for missed apps ("Match pack") or their own icon ("Keep default"), calendar packs dated by day, Open pack, Get more / Find icon packs (Play Store search). Unapplied if the pack is uninstalled or missing after a restore. Backed up. |

---

## 7. Settings map (all built unless noted)

`SettingsScreen.kt` opens with the Facet Pro card (upgrade prompt, or a "Pro is active" row), then
four sections, each a card of icon-badge rows:

- **Facets**
  - Facets → Manage Facets
  - Facet automation → `FacetAutomationScreen` (rules that switch facets by schedule or device
    trigger; one card with an icon, a message and an "Add rule" row when empty)
- **Appearance**
  - Change wallpaper → the wallpaper screen: *Choose an image for Facet* (Photo Picker, pan and zoom fit step, set as the system wallpaper and kept as the copy glass panels sample) or *Set a system wallpaper* (`ACTION_SET_WALLPAPER`, as before); see `docs/architecture/21-flow-wallpaper-glass.md`
  - Appearance → `AppearanceSettingsScreen` (Dock & home → "Dock & Apps appearance" → `DockAppsAppearanceScreen`
    (dock style, app list layout, position, presentation, alignment; both scopes; live preview);
    Notifications section with a "Notifications and media" row → `NotificationSettingsScreen`
    (badges on/off + Dot/Count style, and the Home media player: on/off, skip buttons, Flat/Wavy
    progress; routes to the access explanation screen if not granted); General → "Fonts, themes
    and icons" → `FontsThemesIconsScreen` (theme, status bar icons, accent, icon style and shape,
    launcher font, font color/size/weight; global only; live preview); live preview on the hub)
- **Apps and folders**
  - Dock → `DockSettingsScreen` (display style, pick apps, reorder)
  - Home Apps List → `HomeAppsListSettingsScreen` (position, presentation, default content mode,
    apps to show, default favorites + reorder)
  - App Drawer → `AppDrawerSettingsScreen` (presentation, grid/list size, show icons/labels,
    search contacts, search bar position, drawer opacity)
  - Folders → `FoldersSettingsScreen` / `FolderDetailScreen` (create, rename, reorder, delete)
- **System**
  - Permissions → `PermissionsScreen` (Calendar, Contacts, Usage access, Notification access,
    Bluetooth, Location — a row that still needs a permission is tappable across its width)
  - Backup & restore → `BackupRestoreScreen` (full-settings JSON export/import via SAF; destructive
    import with confirm; guided widget re-add)
  - Set as default launcher → status + the system role picker
  - Work profile status row (when a Work profile exists), About (version, **What's new**, check for updates, Discord)

**Look and feel (shared across the settings screens, per-facet settings, the Home long-press
sheet and the carousel's Launcher settings row):** rows are grouped in tonal `SettingsCard`s
(28dp, no shadow or border) on a dimmer page; each navigation row has an icon badge tinted by its
section (Facets blue, Appearance violet, Apps and folders teal, System slate), with no chevron; a
pressed row's highlight spans the card. Every button is a pill. Dropdown and switch rows react
only on their control, not across the row. Section and screen titles are sentence case.

Every non-root screen has an on-screen back button (convention).

---

## 8. Permissions — the core of onboarding design

**Principle (PRD §7, implemented): just-in-time, never bundled upfront.** Each feature requests
its own permission when the user enables it, and every gated surface degrades to a dashed strip
("[feature] needs [permission]" + a fix action) rather than breaking or showing empty.

| Permission | Type | Feature | Current request point | Repository / grant check |
|---|---|---|---|---|
| `READ_CALENDAR` | Runtime | Calendar events on clock | Calendar settings "Turn on"; Permissions screen row | `CalendarPermissionRepository` |
| `READ_CONTACTS` | Runtime | Drawer contact search + actions | App Drawer settings "Search contacts" toggle; Permissions row | `ContactPermissionRepository` |
| `PACKAGE_USAGE_STATS` | Special access (Settings redirect) | Recents / Most Used home list | Home strip "Open settings"; Permissions row → `UsageAccessExplanationScreen` | `UsageAccessRepository` (AppOps) |
| Notification listener access | Special access (Settings redirect) | Notification badges | Notification settings toggle → `NotificationAccessExplanationScreen`; Permissions row | `NotificationAccessRepository` |
| `QUERY_ALL_PACKAGES` / `<queries>` | Manifest | App list visibility | build-time, no prompt | — |
| `EXPAND_STATUS_BAR` | Normal (auto) | Swipe-down shade | — | — |
| `REQUEST_DELETE_PACKAGES` | Normal (auto) | Context-menu Uninstall | — | — |

- **Special-access explanation screens already exist** (`UsageAccessExplanationScreen`,
  `NotificationAccessExplanationScreen`) — they explain, redirect to the system Settings screen,
  and auto-dismiss when the grant flips true on resume. An onboarding flow could reuse this
  pattern.
- **"Asked before" tracking:** `calendarPermissionRequested` / `contactsPermissionRequested`
  flags in `LauncherSettings` disambiguate "never asked" from "permanently denied" so a row can
  route to App Info instead of firing a no-op request.
- **Revocation handling** is per-feature: a revoked permission makes the feature hide itself + show
  the strip, re-checked on `ON_RESUME`.
- **Nothing is requested at first launch today.** The default state: badges setting defaults `on`
  but access isn't granted (so no badges show); calendar/contacts/usage all off/denied.

---

## 9. Persistence

- **DataStore** (`SettingsRepository` → `LauncherSettings`): every launcher-wide toggle/enum —
  24h time, dock display, drawer presentation/grid/opacity/item size, badge on/off + style,
  search bar position, active facet id, calendar selection + colors + all-day, contacts search,
  theme mode, accent source + swatch + wallpaper role, icon render mode, launcher font, app label
  color, permission-requested flags, app row position/presentation, list content mode, apps-to-show,
  clock template/font/color/accent/meridiem/date style/alignment/scale/zone height, calendar
  font/weight/color/alignment, home-apps font weight, app list vertical alignment.
- **Room** (`FacetDatabase`, v25): `FacetEntity` (+ many per-facet override columns),
  `FavoriteAppEntity`, `DefaultFavoriteAppEntity`, `DockAppEntity`, `WidgetPlacementEntity`.
  Real migrations for recent versions; older bumps used destructive fallback (pre-release).
- **In-memory only:** notification badge counts (`NotificationBadgeRepository` — recomputed from
  `activeNotifications` on every listener callback).
- **Backup bundle** excludes: `activeFacetId` (stored as index), `selectedCalendarIds` /
  `calendarColors` (device-specific), permission-requested flags, widget `appWidgetId`s.

---

## 10. Gaps relevant to building onboarding

1. **No first-run gate.** Need a persisted "onboarding complete" flag (DataStore) and a
   conditional start destination or overlay in `FacetNavHost` / `LauncherActivity`.
2. **No set-as-default prompt.** Only a passive Settings row. The design spec (`4h`) wants a
   bottom sheet with "Set as default" / "Later"; consider `RoleManager.createRequestRoleIntent(ROLE_HOME)`
   (API 29+) for an in-place dialog instead of the Settings deep-link.
3. **First-run favorites picker (`4g`)** — no dedicated onboarding variant exists, but
   `FavoritesPickerScreen` / `FavoritesPickerViewModel` (checkbox list, search, cap-8, writes to
   the default favorites list with no `facetId`) is directly reusable.
4. **"What this is" intro screen (`4f`)** — not built at all.
5. **Permissions must stay just-in-time** — onboarding should *not* request `READ_CALENDAR` /
   `READ_CONTACTS` / usage / notification access. The plan's own test bar: "first-run does not
   request any runtime permission."
6. **Accessibility pass still open** (Phase 8) — TalkBack labels on icon-only UI, large font-scale
   layout. Onboarding copy/controls should be built to that bar from the start.
7. **Empty states** for a fresh facet with no favorites already exist as a strip
   ("Nothing here yet — pick up to 8 apps" / "Add apps") — onboarding can lean on these as the
   post-onboarding fallback rather than forcing favorite selection.
8. **Design reference:** screens `4f`–`4h` in the handoff, `screenshots/light-turn4-hub-onboarding-pickers.png`.
