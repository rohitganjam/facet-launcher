# 20 — Flow: widgets Facet draws itself (Hub and Home stack)

A *native widget* is a widget the app draws in Compose, as opposed to an `AppWidgetHost` widget from an installed
app (see [10](10-flow-hub-widgets.md)). There are ten, `NativeWidgetType`: `WEATHER`, `AGENDA`, `NOW_PLAYING`, and the five activity widgets `STEPS`, `SCREEN_TIME`, `UNLOCKS`, `WATER`, `PULSE` (§5a), `COUNTDOWN` (§5b) and `NOTE` (§5c).
They sit in the same two places hosted widgets do and behave the same way there: the Hub grid and Home's clock stack.

## 1. Storage

| Where | Row | How a native widget differs |
|---|---|---|
| Hub | `widget_placements` | `nativeWidgetType` set, `appWidgetId` a **negative** id of our own (`WidgetPlacementRepository.nextNativeId`: one below the lowest stored, so it never meets a host-issued id), provider names empty |
| Home stack | `clock_stack_items` | `kind = NATIVE_WIDGET`, `nativeWidgetType` set, `appWidgetId` null |

`FacetDatabase` v38 adds both nullable columns (`Migrations.MIGRATION_37_38`). Everything that moves, resizes,
compacts, orders (landscape) or removes a placement works on the row, so it needed no change; the places that assumed
"has an `appWidgetId` means a provider" were changed: `ObserveHubStateUseCase` never calls `getAppWidgetInfo` for a
native row (no orphan state), `DeleteWidgetUseCase` releases no host id for a negative id.

## 2. One layout contract

```mermaid
flowchart LR
    HUB["Hub tile\nDpSize(tileWidth, tileHeight)"] --> NW
    HOME["Home clock page\nDpSize(page width, height)"] --> NW
    NW["NativeWidget(type, size, state, actions)"] --> T["type.tierFor(w, h)\nSMALL | MEDIUM | LARGE"]
    T --> C["WeatherNativeWidget / AgendaNativeWidget / NowPlayingNativeWidget"]
```

`NativeWidget` takes only a type and a dp box, so a size gives the same widget on either surface. The tier comes from
`domain/NativeWidgetSizing.kt` (`tierFor`, pure and unit-tested). Its thresholds are tuned to the sizes Hub cells make
(about 72dp per cell and 4dp gaps on a 411dp phone) but are plain dp, which is what Home hands in. The same file holds each
type's minimum and default span (`minSpan`, `defaultSpan`) and their dp equivalents (`minSizeDp`, `defaultSizeDp`).
Structure changes only at a tier boundary and cross-fades (`Crossfade`); within a tier, counts (hours, days, events)
follow the room.

| Type | Small | Medium | Large | Min span | Default span |
|---|---|---|---|---|---|
| Weather | icon, temperature | + condition, high/low, place | + hourly strip, then day rows as height allows | 1×1 | 2×2 |
| Agenda | as many one-line events as fit (time then title, 4dp above and below), no headings | an "Agenda" heading, then a scrolling list of up to 20 events under a heading per day (Today, Tomorrow, then dates), each with its room under the title | larger rows | 2×1 | 3×2 |
| Now playing | six layouts from `nowPlayingLayoutFor` (the box inside the inset), not the tier: tile (width < 100dp), compact (height < 100dp, < 190dp wide: cover, title, play/pause), strip (short, wider: Home's media row, cover then title and transport on one line, the progress line under the text), cover card (at least 100 each way, i.e. 116dp outside the inset, so a 2×2 is always one and a 1×1 a tile, and < 200dp wide: cover with a title/play scrim), card (cover left, title, progress, transport right), full (≥ 180dp tall: big cover with the title beside it, or below it when the cover would pass half the width, then progress, transport) | same | same | 1×1 | 4×1 |
| Steps, Screen time, Unlocks, Water | the icon and the number | a ring (filled to the goal for Steps and Water, none for the other two) around the icon and number, the name under it | the ring or icon beside the name, a big number and, for Steps and Water, the goal line (`activityTier`: ≥ 140dp each way, ≥ 220 × 140) | 1×1 | 2×2 |
| Pulse | all four numbers in a 2×2 grid (below 220dp wide) | same | one row of four (≥ 220dp wide) | 2×2 | 4×2 |
| Countdown | the days and "days left" or "days ago" (beside the note or date in a short, wide box) | the same, larger, with the note | the number beside the note and the full date (`activityTier`) | 1×1 | 2×2 |
| Note | the title or first line, then items left or the next line | as many lines as fit | the whole note, scrolling (≥ 220 × 140) | 2×1 | 2×2 |

The agenda's room line is `CalendarEvent.location` (`EVENT_LOCATION`, read with the other instance columns, no new permission),
shortened by `roomLabel`: a Workspace room such as `BLR-Innovate-2-Marie Curie (4)` shows as `Marie Curie (4)`; a plain
location is left as typed. Small never shows it, and a row with a room counts as taller when working out how many fit.

The widget draws its own backing, a `GlassStyle` panel (`Modifier.glassBackground`, `MaterialTheme.shapes.large`) so it reads over the wallpaper like a
hosted tile, and insets its content by 8dp. The style is the widget's own (§3a); it defaults to Light frost (`NativeWidgetConfig.DEFAULT_GLASS`), and Off draws none. Widgets also offer three non-glass fills at 60% opacity (`GlassStyle.THEME`, the theme's surface, and the fixed `SOLID_LIGHT` and `SOLID_DARK`); the other glass pickers do not (`GlassStyle.glassOnly`, `GlassBackgroundRow(includeSolid)`). The widget's text colours (`Ink`, `Muted`) follow the theme's light or dark, except on Home and the Hub, where they follow the wallpaper (on the Hub, its frosted picture) seen through the widget's panel ([21](21-flow-wallpaper-glass.md)); `WidgetTextTheme` (Automatic, Light text, Dark text) forces either by providing `LocalIsDarkTheme` over the widget's content only, not the panel; on Solid light and Solid dark the text takes the tone that reads on the fill unless one is chosen.

## 3. Data

No new repository. A widget reads `NativeWidgetState` (`ui/nativewidget/NativeWidgetState.kt`): the full `WeatherUiState`
(forecast, resolved units, icon style), Home's `HomeCalendarState` and `HomeMediaState`. `toHomeScreenState` builds it
(`HomeScreenState.nativeWidgets`), so Home, the facet carousel and every Appearance preview see the same widgets Home would;
`HomeDrawerRoute` passes the same value to `HubScreen` as a `NativeWidgetEnvironment` (state plus actions: open the weather
sheet, open an event, the media buttons). Tapping a widget does what the equivalent Home element does.

Times in the Agenda widget, the Weather widget and the weather sheet follow the active facet clock's 24-hour switch, so they
change with a facet switch or an edit to that switch. The builder sets it on `HomeCalendarState` and `WeatherUiState`; the
sheet, which reads `WeatherViewModel`, takes it from the facet in `WeatherUiState.inClockStyle`. The launcher-wide
`use_24_hour_time` key plays no part.

### 5a. The activity widgets

`STEPS`, `SCREEN_TIME`, `UNLOCKS`, `WATER` and `PULSE` (all four) draw `ActivityNativeWidget` from `NativeWidgetState.activity`
(`ActivityWidgetState`). They read the same data as the clock's activity items, through `ObserveClockAccessoriesUseCase`: a placed widget
(on the Hub or in a facet's clock stack) raises `ExtraAccessoryDemand` through `NativeWidgetType.readsSteps/readsUsage/readsWater`, so the
step sensor, the usage events and the water tally are read only while a clock item or a widget wants them, and the clock row still
shows only what its own switches allow. Goals are launcher-wide, kept in `facet_activity` (`steps_goal`, default 8,000, 1,000 to 50,000 in
steps of 500; `water_goal`, default 8, 1 to 30) and set from the widget's own settings sheet (`GoalStepperRow`, Steps, Water and Pulse) and from
the Clock accessories screen while the item is on; the Water and Pulse sheets add a line saying how to log a glass (tap and double tap, or the Today sheet's buttons). Layouts grow with the tier: Water is a filling glass (small), plus a plus button (2 x 2), plus one droplet per goal glass (wide: the droplets wrap onto more lines, and only when even the wrapped block doesn't fit the widget's height (`dropletBlockHeight`) does the plus return);
Screen time shows the total over an hour-by-hour strip; Pulse is two concentric rings (steps outer, water inner) with an icon-and-count
grid (square) or a legend (wide). **Taps:** Water adds a glass (`onAddWater`) and a double tap takes one back (`onRemoveWater`, so the single tap
waits out the double-tap window); Steps, Unlocks and Pulse open a detail sheet (`ActivitySheet`, a `ThemedModalBottomSheet` held in the widget's
own state): Steps has the count, the percent of goal with an approximate stride-based distance (km or miles by locale), the hourly bars with the
running total against a dashed goal line and the most active hour; Unlocks the hourly bars and first and last unlock; Pulse ("Today") steps, water (with minus and plus buttons that take back or add a glass, and droplets that wrap in the sheet),
the screen-time hours with an **Open Digital Wellbeing** link, and unlocks. Screen time opens Digital Wellbeing (the Usage access page where it
is absent). Every chart has vertical axis labels (`HourChart`). The long press stays the Hub's (resize, configure, remove). The hourly numbers
are today only: `ClockAccessoryState` carries `stepsByHour` (`StepsRepository.observeHours`: the gain between sensor readings added to the hour
it was read, kept in `facet_activity` and reset at midnight, so counted only while a Steps or Pulse widget is placed) and `usageDetail`
(`UsageRepository.observeDetail`: unlocks and screen minutes per hour, first and last unlock, from the same events as `UsageSummary`). Without
the step permission (`NativeWidgetAccess.stepsMissing`, only on a phone with a step counter) or Usage access (`usageMissing`) the widget
shows an **Allow** prompt (`onRequestActivityAccess` runtime request, `onRequestUsageAccess` the Usage access settings page).

### 5b. Countdown

A Countdown counts whole days to a date (or since it: "Today" on the day, then "days ago"), with a note of up to 40 characters.
Both are the widget's own (`CountdownSetting` in `NativeWidgetConfig`, stored as `countdownNote` and `countdownDay`, an epoch day);
there is no launcher-wide value, no permission and no repository. It reaches the widget through the override map (§3a) as
`NativeWidgetState.countdown`, and the day count is worked out where it is drawn from `rememberTickingNow`, so it moves at
midnight. A tap opens its settings (`CountdownConfig`: the note, and a Material date picker). The note and date travel in a backup.

### 5c. Note

One note per widget (`NoteContent` in `NativeWidgetConfig`, stored as `noteTitle` and `noteBody`), with no permission or
repository of its own. A body line starting `☐ ` or `☑ ` is a checklist item (`domain/NoteLines.kt`), so a note stays one
string: the widget's boxes tick in place, and the editor continues a list on Enter. An empty widget opens the editor on a
tap anywhere, a filled one only from its pencil button. `NoteEditorSheet` (half the screen, growing with the note up to 92%; the keyboard comes up by itself only for a new note) is held by `NativeWidget`, outside the widget's
light or dark override, and saves on every keystroke through `NativeWidgetActions.onNoteChange` →
`NativeWidgetAccessViewModel.saveNote` → `SetNoteUseCase` (one write at a time). Adding one opens no settings; its
settings sheet has only Background and Text. Removing or replacing a widget with a filled note asks first
(`NoteRemovalGuard`, used by the Hub, Home's widget sheet and the stack screen); deleting a facet takes its notes with it
under the facet's own confirmation. The note travels in a backup as readable text.

Now playing: a placed widget works with no setting, but it is configurable at any size (its default player, below), so adding one opens its settings like the others. `ObserveHomeScreenStateUseCase` listens for sessions while a facet shows the
media row **or** a Now playing widget is on the Hub or in any facet's clock stack, and the state builder hands the widget the
track even where the facet's media row is off. The widget follows none of the row's settings: its layout alone decides
whether previous and next show (strip, card and full do, tile, compact and cover card don't). Notification access is still required (Android ties media sessions to it);
without it the widget asks for it (below).
A widget can also be given a **default player** in its settings sheet (`DefaultPlayerRow`, `NativeWidgetConfig.mediaPlayer`, stored as `playerPackage` and `playerLabel`; the list is `MusicAppRepository.musicApps()`, the apps with a media browser service, hence the `<queries>` entry). It matters only while nothing is playing: the widget then says "Tap to open <app>" and the whole box opens it (`HomeMediaActions.onOpenApp`, `MediaSessionRepository.openApp`). With a session playing nothing changes, and with no app chosen it says "Nothing playing". The choice travels as `NativeWidgetOverride.mediaPlayer` into `HomeMediaState.defaultPlayer`.

Weather: `HomeDrawerRoute` keeps the forecast fresh while the clock's weather accessory is on **or** a weather widget is on a
Home page (`HomeUiState.showsNativeWeather`) **or** on the Hub (`HubViewModel.hasNativeWeather`). It goes through the same
refresh gate and location rules as the accessory ([18](18-flow-weather.md)); nothing is requested while none of the three is on.

### 3a. Per-widget settings (Hub and Home)

A Weather or Agenda widget can be set to its own calendars or location instead of the launcher-wide setting, wherever it is placed: on
the Hub (`widget_placements.nativeWidgetConfig`) or as a Home clock page (`clock_stack_items.nativeWidgetConfig`). Both go through one
path, keyed by `NativeWidgetRef` (`Hub(appWidgetId)` or `Home(itemId)`):

- `NativeWidgetConfig` (JSON, a field left out while it follows the launcher; a value that does not parse follows the launcher) stores it: Agenda's chosen calendar ids and all-day choice (an Agenda never follows the launcher: `null` ids mean every calendar,
  calendars added later included, and `null` all-day means shown, so a new Agenda starts on every calendar), Weather's current location or a saved
  city (`null` follows the launcher's Weather settings); and, for all three widgets, `glass` (its background; `null` is the default, Light frost, and counts as following the launcher) and `textTheme` (`null` is Automatic, also following the launcher). `SetNativeWidgetConfigUseCase` writes either store and
  `ObserveNativeWidgetSettingsUseCase` reads it back.
  The config also has a `clock` section (`ClockWidgetConfig`: look, accessories, weather location, and the calendar under it) for the clock page of the
  stack (see `docs/proposals/clock-as-facet-widget.md`): Home, the previews and the clock settings screens read and write it through `resolveFacetStyle` and
  `UpdateClockConfigUseCase` ([13](13-flow-facets-theme-notifications-onboarding.md) §1b). It is not a `NativeWidgetType`: that enum is the card widgets.
- `ObserveNativeWidgetOverridesUseCase` turns every widget with a setting (Hub placements and the active facet's Home pages) into a
  `NativeWidgetOverride` (its events, its `WeatherState`, or just its `glass` and `textTheme` for a widget that only chose a look) through `NativeWidgetOverrideResolver`, re-derived every five minutes.
  `NativeWidgetAccessViewModel` exposes the map; `HomeDrawerRoute` puts it in `NativeWidgetState.overrides`, and `NativeWidget` reads
  its own entry by its `ref`.
- An Agenda's calendar list has a select-all checkbox in its header (`hub_widget_config_select_all_calendars`), indeterminate while only some are chosen, like Calendar settings. It also offers the Work Profile's calendars, read through Android's cross-profile (enterprise) calendar API
  (`CalendarRepository.getWorkCalendars`, `ENTERPRISE_CONTENT_URI`): they work only when the work admin allows this app
  (`setCrossProfileCalendarPackages`) and the user has turned on showing work events, and Android hides their names, so each is listed as
  "Work calendar" (numbered when there are several) with an id prefixed `work:`. Android also blocks their account and every other identifying column
  (checked against the enterprise provider: only `_id`, colour and `visible` come through), so `CalendarInfo.sampleTitles` carries up to three distinct event
  titles from the next 14 days and `calendarSubtitle` shows "Work · Client call, Team lunch, ..." under the title. They are never ticked by default. Their colours (and every calendar's) are assigned by `EnsureCalendarColorsUseCase`, collected for the app's life from `FacetApplication`, so a calendar added on the phone has its swatch before any screen opens, and only while calendar access is granted (revoking it unregisters the observer and clears the stored colours); the same stable swatch is the dot in the sheet and the Agenda's event bar. The launcher's own Appearance > Calendars to display lists them too (`CalendarRepository.getSelectableCalendars`), so the default clock's events can include a ticked work calendar; one rule, `Set<String>?.selectsCalendar`, decides what a selection includes everywhere (no selection = every personal calendar, never a work one).
- Forecasts are shared by place: `WidgetWeatherRepository` holds one in-memory forecast per place behind the same `WeatherRefreshPolicy`
  gate, so widgets on one city make one request, and a place equal to the launcher-wide one reads the launcher's own stored forecast and
  makes none. "Current location" while the launcher already follows the position is the launcher's forecast too.
- A widget's settings are opened from its long-press menu, not a button on it. On Home the widget sheet has "Agenda settings" or "Weather
  settings" or "Now playing settings" (`HomeClockActions.onConfigureNativeWidget`); on the Hub the context menu has Configure widget (`hub_grid_configure_widget`).
  Every native widget has the sheet, whose first rows are its Background (`hub_widget_config_glass`) and Text (`hub_widget_config_text`) dropdowns. Both call `onConfigure(ref)`, and `HomeDrawerRoute` opens `NativeWidgetConfigSheet(ref)` (`HomeOverlayState.configureRef`).
  A **Weather** widget also opens its own weather sheet when tapped (`NativeWidgetActions.onOpenWeather(ref)`, which shows that widget's
  forecast), with a 3-dot button to the right of the rain summary that calls the same `onConfigure(ref)`.
- On adding a Weather or Agenda widget (one that has settings at its default size), from the Hub picker or to a Home page, the picker emits
  `HubAddWidgetEvent.NativeWidgetAdded(ref)` (`Hub(id)` or `Home(itemId)`, the latter from `AddClockStackItemUseCase`'s `AddedPage`) and the
  route, or the widget stack screen when the add started there, opens the sheet for it.
- Backup: a Weather widget's own location travels (`BackupWidgetPlacement.nativeWidgetConfig`, `BackupNativeStackPage.nativeWidgetConfig`);
  an Agenda widget's calendar ids are left out, since they belong to the device (its all-day choice travels). Replacing a Home page resets its setting.

### 3b. Missing permissions

A Weather widget does not depend on the launcher's own Weather (the clock accessory) being on. `NativeWidgetOverrideResolver.weatherFor` leaves a widget
without an entry (it follows the launcher's state) only while the launcher's Weather is on and points at the same place; otherwise it resolves the place
itself (the position, which needs location access, or the chosen or the launcher's city) and fetches through `WidgetWeatherRepository`. Without the position it
is marked `locationMissing`, which is what shows the Allow prompt below.

An Agenda widget without `READ_CALENDAR`, and a Weather widget for the current position without location, show "Calendar access is off" /
"Location access is off" with an **Allow** button in place of their empty text. `NativeWidgetAccessViewModel` reads these permissions (re-read
on resume, since none has a grant-change callback) and `HomeDrawerRoute` puts the result in `NativeWidgetState.access` for Home pages and the
Hub; Allow runs the runtime request (`READ_CALENDAR`, `ACCESS_COARSE_LOCATION`). A Hub widget set to its own location asks for location only when
its own setting is the current position (`NativeWidgetOverride.locationMissing`). If Android no longer shows the dialog, the button does nothing
visible; the Permissions screen in Settings still works.
A Now playing widget without notification access (`NativeWidgetAccess.notificationsMissing`) shows "Notification access needed" with
**Allow**, which opens the notification access explanation screen (the disclosure comes before the system settings). `HomeDrawerRoute` adds that
navigation to `NativeWidgetAccessControls.requestNotificationAccess`. The prompt fits its box: stacked when there is room, beside each other in
a short one, the button alone (the message as its content description) in a narrow one.

While a launcher-wide weather refresh runs and a Weather widget has no forecast yet, it shows a loader (`weather_loading`) instead of the prompt or its empty
text: `HomeScreenContent.weatherRefreshing` carries `WeatherViewModel`'s `isRefreshing` into `NativeWidgetState.weather`. A widget set to a place of its own
still shows its empty text while that place loads.

## 4. Adding, replacing, removing

- **Pickers.** Both `HubWidgetPickerContent` screens list a "Facet widgets" section (`NativeWidgetPickerSection`: one header with a count, then a bordered tile per type like an installed widget's, its sample scaled to fit and its name below, two tiles per row as in the app groups). The Home picker (`ClockWidgetPickerScreen`) also offers the **Clock** first in that section while the facet has none (`clockAvailable`, from `HomeDrawerRoute`), through `ClockWidgetPickerViewModel.onClockSelect` (replace the page with the clock, or append it); the Hub picker never does.
  The section sits above the installed apps' widgets, each sample drawn at its default size with sample data.
- **Hub.** `HubWidgetPickerViewModel.onNativeWidgetSelect` places it at `defaultSpan` through `PlaceWidgetUseCase` with
  `nextNativeId()`; there is no bind or configure step. The 20-widget cap still applies.
- **Home stack.** `ClockWidgetPickerViewModel.onNativeWidgetSelect` goes through `AddClockStackItemUseCase.addNativeWidget` or
  `ReplaceClockStackItemUseCase.withNativeWidget`, so the plan's stack limit applies exactly as for hosted pages.
  `ClockStackRepository.replaceWithNativeWidget` clears the page's size (the old size fits the old page) and hands back any host id to release.
- **Resize and move.** Hub: the usual handles, floored at `minSpan` (`resizedSpan(…, minSpan)`). Home: adjust mode, with
  `HomeClockWidgetState.minWidthDp/minHeightDp` from `minSizeDp`. A native page's state carries a negative `appWidgetId` derived from
  its item id, so the existing "this page is a widget" logic (size, alignment, no calendar block) applies; only the leaf
  (`ClockBlock`) branches on `nativeType`, drawing `NativeWidget` instead of `ClockWidgetTile`. A long press anywhere on the page opens the clock menu: the widgets have no long-press action, so `longPressFallback` (`LongPressFallback.kt`) runs Home's. It watches before the children, which would otherwise consume the touch with their own tap handlers, and takes the rest of the touch once it fires so the tap does not also run.
  Tapping a Work Profile event opens the work Calendar app (`openCalendarEvent` in `CalendarEventOpener.kt`, via `LauncherApps.startMainActivity` for the default calendar package in the work profile): its event id means nothing to the personal app. It opens the app, not the event.
- **Copy from facet.** The stack screen's last row replaces the stack with another facet's (`CopyFacetWidgetsUseCase`, `ClockStackRepository.appendCopy`): native pages keep their size, alignment and `nativeWidgetConfig`; hosted ones are re-bound. See [13](13-flow-facets-theme-notifications-onboarding.md#copy-from-facet).
- **Remove.** Hub trash and the stack screen's Remove. `ClockStackScreen` labels the row with the widget's name and offers no Configure.

## 5. Backup

Additive, no `CURRENT_BACKUP_VERSION` bump. `BackupWidgetPlacement.nativeWidgetType` and `BackupFacet.nativeStackPages`
carry the types with their sizes and alignments. Import writes the native Hub placements straight back
(`deleteAllNative()` first, then new negative ids) instead of putting them in the re-add queue, and appends the native
pages after a restored facet's launcher clock (`ClockStackRepository.restoreNativeWidgets`, up to the stack limit).
A Weather widget's own location (`BackupWidgetPlacement.nativeWidgetConfig`) travels too; an Agenda widget's calendar ids are left out, since they belong to the device (its all-day choice travels). An unknown type from a newer backup is skipped. Hosted widgets are unchanged.

## 6. Tests

`NativeWidgetSizingTest` (tiers at Hub spans and Home sizes), `NativeWidgetConfigTest`, `NoteLinesTest`, `NoteRemovalGuardTest`, `ClockStackRepositoryTest`, `WidgetPlacementRepositoryTest`,
`ObserveHubStateUseCaseTest`, `DeleteWidgetUseCaseTest`, `AddClockStackItemUseCaseTest`, `ReplaceClockStackItemUseCaseTest`,
`HubWidgetPickerViewModelTest`, `ClockWidgetPickerViewModelTest`, `HomeScreenStateBuilderTest`, `ImportBackupUseCaseTest`,
`BackupCoverageTest`, `FacetDatabaseMigrationTest.migration37To38…`, and the Compose tests in `ui/nativewidget/`.
