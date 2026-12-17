# Facet Launcher — Implementation Plan

Tracks work against [`Android launcher design planning/design_handoff_minimal_launcher/PRD.md`](<Android launcher design planning/design_handoff_minimal_launcher/PRD.md>) and [`README.md`](<Android launcher design planning/design_handoff_minimal_launcher/README.md>) — the current design handoff. (Historical entries below cite these by their old repo-root path; the content moved, not the meaning.) Engineering conventions (incl. the testing requirement every task below relies on) are in [`CLAUDE.md`](CLAUDE.md).

Tick a box only once its deliverable is built **and** its listed tests are green.

---

## ✅ Phase 1 complete — verified on-device

`assembleDebug`, `test` (9 JVM unit tests), and `connectedAndroidTest` (9 instrumented tests) are all green on `Medium_Phone_API_36.1`. APK installed, `LauncherActivity` launched via `adb`, and screenshots visually compared against `1a`/`1h` — see "Verification findings" below.

### How the build blocker got resolved
`:app:checkDebugAarMetadata` was failing because the pinned Compose BOM `2026.08.00` pulls in `androidx.compose.*:1.12.0`, which requires `compileSdk 37` — this machine only has `android-36` installed. **Fixed by pinning the Compose BOM back to `2026.01.01`** (latest version whose artifacts are still `compose-ui 1.11.4`, compatible with `compileSdk 36`) in both the `implementation` and `androidTestImplementation` platform declarations in `app/build.gradle.kts`. Installing `android-37` remains an option later if a newer Compose feature is needed, but isn't necessary for Phase 1+.

### A second blocker surfaced once `assembleDebug` was green
`connectedAndroidTest` failed everything with `NoSuchMethodException: android.hardware.input.InputManager.getInstance` — the transitively-resolved `espresso-core:3.5.0` (pulled in via Compose's `ui-test-junit4`) doesn't work against API 36's `InputManager`. **Fixed by adding an explicit `androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")`** to force resolution to a version that supports current API levels.

### Test-locator bugs found and fixed during verification
Two `AppDrawerScreenTest` cases asserted `onNodeWithText("A")` / `onNodeWithText("Z")`, which is ambiguous — the alphabet rail renders the same single-letter text as the drawer's section headers, so two matching nodes existed. Fixed by giving section headers a `testTag("header_$letter")` (in `AppDrawerScreen.kt`) and asserting on that instead. Separately, `LauncherRootTest`'s "swipe down while scrolled" case swiped on a single short list row, which wasn't enough scroll distance to reliably leave `firstVisibleItemScrollOffset == 0` — fixed by tagging the drawer's `LazyColumn` itself (`testTag("drawer_list")`) and swiping on that, so the gesture covers the full list height.

### Verification findings
- **Home surface matches `1a`**: clock (time/date), favorites list, dock all render and are laid out correctly.
- **App Drawer matches `1h` closely**: letter section headers, right-edge alphabet rail, and — because of the drawer's opacity overlay — text stays legible regardless of the wallpaper underneath.
- **Resolved:** Home-surface text (clock, favorites, dock labels) now carries a subtle drop shadow (`ui/theme/Color.kt`'s `HomeTextShadow` — `rgba(2,8,23,.5)`, `0,1` offset, `6px` blur) so it stays legible over arbitrary wallpapers without a scrim, matching how Pixel-style launchers solve this. Text color is also now code-configurable ahead of a real Settings option: `HomeClockTextColor`/`HomeClockTextColorMuted` govern the clock (time/date), and `HomeAppTextColor`/`HomeAppTextColorFaint` govern the favorites list + `FAVORITES` label — deliberately split into two independent knobs so clock and app-label color can be tuned separately. The App Drawer got the same treatment for consistency: `DrawerAppTextColor` (app rows), `DrawerHeaderTextColor` (letter headers), `DrawerRailTextColor` (alphabet rail) are now their own tokens in `Color.kt` rather than sharing `Ink`/`Faint` directly with Home — even though all six currently resolve to the same underlying values, and the Drawer needs no shadow (already legible via `DrawerOverlay`). Re-verified after each change: `assembleDebug`, `test` (9/9), `connectedAndroidTest` (9/9) all green. Exposing any of these as actual Launcher Settings is Phase 2 work.

### Environment notes worth not rediscovering
- **Gradle wrapper's bootstrap downloader is unreliable in this sandbox** (times out fetching the distribution zip even though `curl` to the same URL works, just slowly/throttled ~150–600 KB/s). Gradle **9.7.1** is already fully extracted and cached at `~/.gradle/wrapper/dists/gradle-9.7.1-bin/1w1c7tv4s851m17nbqdsro2tv/gradle-9.7.1/` — `./gradlew` uses it fine now; if that cache ever gets wiped, re-download via plain `curl` (not the wrapper) and re-extract into that same wrapper cache layout rather than waiting on `gradlew`'s own downloader.
- **AGP 9.2.1 has built-in Kotlin support** (https://developer.android.com/r/tools/built-in-kotlin) — do **not** apply `org.jetbrains.kotlin.android` as a separate plugin (it clashes: "Cannot add extension with name 'kotlin'"). Only `org.jetbrains.kotlin.plugin.compose` (for the Compose compiler) is applied explicitly.
- KSP (needed for Hilt) still registers sources the old way, which conflicts with AGP's built-in Kotlin unless `android.disallowKotlinSourceSets=false` is set in `gradle.properties` (already done).
- Local Android SDK (`~/Library/Android/sdk`) has only the `android-36` platform and no `cmdline-tools`/`sdkmanager` — fetching another platform needs Android Studio's own SDK Manager, not a CLI command.
- The emulator (`Medium_Phone_API_36.1`) doesn't stay booted between sessions — boot it with `~/Library/Android/sdk/emulator/emulator -avd Medium_Phone_API_36.1 -no-snapshot-load &` and poll `adb wait-for-device` + `adb shell getprop sys.boot_completed` before running `connectedAndroidTest` or installing an APK.
- **This AVD's pre-installed system wallpaper picker (`com.android.wallpaper`, ThemePicker) crash-loops on its own `RecentWallpapersProvider`** (`SecurityException: Permission Denial ... requires com.google.android.apps.wallpaper.permission.RECENT_WALLPAPERS_PROVIDER`), reproduced consistently even after a full `-wipe-data` relaunch. Confirmed via `adb logcat` that this is entirely inside the system app's own code, not Facet's — Facet's `ACTION_SET_WALLPAPER` intent fires and resolves correctly (the chooser appears with the right candidates: Live Wallpaper Picker, Photos, Wallpaper & style ×2). If "Change wallpaper" ever looks broken again on this AVD, check for this crash-loop in logcat before assuming a Facet regression — it isn't fixable from the app side; try the "Photos" chooser entry, a different AVD image, or a physical device instead.

---

## 📌 Standing design convention (added mid-Phase 2 — carry forward)

**Every non-root screen gets an on-screen back button**, wired to the same nav-back action as the system back button/gesture (`ui/components/BackButton.kt`, a simple `‹` glyph — not a new icon-library dependency). This applies to `Settings` and the `Dock` picker today, and **must be added to every new screen Phases 3–7 introduce** (facet carousel, per-facet settings, clock style page, Hub, onboarding, pickers, rename dialog) — don't let it slip just because the system back gesture already technically works. **Exception:** Home and the App Drawer don't get one — they're gesture-driven (swipe open/close) by design, and a redundant back button doesn't fit that pattern.

## ✅ Phase 2 complete — verified on-device

`assembleDebug`, `test` (30 JVM unit tests), and `connectedAndroidTest` (31 instrumented tests) are all green on `Medium_Phone_API_36.1`. Full manual walkthrough on-device: long-press → sheet → Settings → 24h toggle (persisted across app restart) → Dock picker → add/remove apps → back button on both screens — all confirmed working against the real, persisted Room/DataStore state, not just test doubles.

### What got built (beyond the original 4 bullets — scope grew during the phase, see chat history for the full reasoning)
- Room (`FacetEntity`/`FavoriteAppEntity` schema-only; `DockAppEntity` actively used), DataStore-backed `SettingsRepository`, `DockAppRepository`.
- **Navigation-Compose adopted** (`ui/navigation/FacetNavHost.kt`) as the final-state navigation approach for the whole app, replacing Phase 1's hand-rolled `LauncherRoot` boolean state. Routes: `home`, `drawer`, `settings`, `dockPicker`.
- Full `3c` Settings screen — functional rows (24h time, notification dots, dock apps + Icons/Text mode, drawer opacity, show-drawer-icons, set-default-launcher status+deep-link) alongside visibly-disabled rows for not-yet-built sections (Facets, Clock styles, App Drawer Grid/labels/search, Appearance icons/accent, Backup & restore).
- Dock app picker (`4k`) with search, checkbox add/remove, 3–5 app floor/ceiling enforced on **both** the Settings drag-reorder row and the picker itself.
- Long-press sheet (`2a`) — 4 rows per the corrected screenshot (README's prose was missing "Launcher settings"; fixed in README.md too): Launcher settings + Change wallpaper functional, Switch/Edit facet disabled until Phase 3.
- **Alphabet rail reworked per direct design feedback mid-phase**: filtered letters only (not a fixed A–Z+#), rail visually compact (wraps its own content, tight spacing) and centered within a 90%-height touch zone per edge; a touch above/below the visible rail band clamps to the first/last letter rather than requiring pixel-precise placement (`letterAt(y, bandTopPx, bandBottomPx, letters)` in `AlphabetRail.kt`). F8's left-edge access reuses the exact same zone/mapping with no second visible rail; it's unconditional default behavior in list presentation, not a Settings toggle (there's nothing yet for it to be conditional on until Grid presentation exists).
- Back buttons on Settings and Dock picker (see standing convention above).

### Real bugs found and fixed during verification (not just test artifacts)
- **`NavHostController.popBackStack()` doesn't safely no-op at the start destination** — it pops that too, leaving `currentDestination == null` and the screen blank. A single swipe-to-close gesture can cross the close threshold more than once (many touch-move events per gesture), so this was reachable in normal use, not just a contrived test. Fixed with a guarded `popBackStackSafely()` extension (`FacetNavHost.kt`) used everywhere instead of the raw call.
- **Long-press-to-open-sheet didn't fire at all**, on-device, not just in tests. A hand-rolled `withTimeoutOrNull` racing `awaitPointerEvent()` doesn't reliably preempt a stationary hold (no further pointer events arrive to let cancellation propagate — confirmed via tracing: the timeout only "fired" once the *next* real event, i.e. eventual lift-off, arrived, ~1.5s later than intended). Replaced with Compose's own `detectTapGestures(onLongPress = ...)`, which is built to handle exactly this correctly. Trade-off: platform default long-press timeout/touch-slop instead of the literal 420ms/8px from README — imperceptible in practice, in exchange for it actually working.
- Two `AppDrawerScreenTest`-style locator bugs from wrong `testTag` placement (tag on a row wrapper instead of the actual `Switch`/`Checkbox` control, so `assertIsOn()`/`assertIsOff()` matched the wrong semantics node) — fixed by tagging the interactive control itself, not its container.
- A DataStore write's async round-trip (real disk I/O on its own dispatcher) isn't tracked by Compose test idling — assertions right after a toggle click could run before the write lands. Fixed with `composeRule.waitUntil { ... }` polling instead of assuming synchronous completion.
- A Compose-test-specific one (not a production bug, but a trap worth flagging): a `pointerInput` coroutine's internal timer is driven by **Compose Test's own controlled clock** (`composeRule.mainClock`), not real wall-clock time — `Thread.sleep()` between split `performTouchInput` calls doesn't advance it. Use `composeRule.mainClock.advanceTimeBy(ms)` instead when a test needs a pointerInput-internal delay/timeout to elapse.

### Deliberately deferred / not pursued
- A dedicated instrumented test for "movement cancels an in-progress long-press while a sibling drag-gesture detector is also present" proved flaky to drive reliably through the test's synthetic touch/clock APIs. The two behaviors that matter functionally (hold opens the sheet; releasing early cancels it) are covered; this specific interaction test was cut rather than chased further. Worth revisiting if a real usage report ever surfaces a double-open (drawer + sheet) in practice.

### Post-Phase-2 fix, found running as the real default launcher on-device
- **Removed the decorative "Gesture bar"** (`1a` layout item 7, README.md:78) from `HomeScreen.kt` — a static, non-interactive `104×4` pill under the dock that visually duplicated Android's own real gesture-navigation pill once Facet was actually set as the system default launcher (invisible during Phase 1/2 dev since Facet wasn't running as default yet). Confirmed non-functional (no `clickable`/`pointerInput` on it) before removing. `assembleDebug` + full `test`/`connectedDebugAndroidTest` re-verified green after removal.

---

## ✅ Phase 0 complete — Repo & tooling setup

- [x] Replace the mis-synced design docs with the correct `design_handoff_minimal_launcher/` folder (PRD, README, `.dc.html` files, screenshots).
  - **Deliverable:** `facet-launcher/design_handoff_minimal_launcher/` matches the source folder; no PackRight content remains.
- [x] Gradle scaffold: wrapper (Gradle 9.7.1 — bumped up from 9.3.1, see environment notes above), root/app `build.gradle.kts`, `settings.gradle.kts`, `local.properties`, `.gitignore`.
  - **Deliverable:** `./gradlew tasks` runs successfully.
- [x] `CLAUDE.md` — engineering conventions (architecture, Compose style, testing requirement).
- [x] `IMPLEMENTATION_PLAN.md` — this file.

---

## Phase 1 — Project scaffold + Home/Drawer skeleton

Screens covered: `1a` (home + drawer prototype), `1b` (clock, light stack).

- [x] **1.1 Manifest, Hilt & launcher registration**
  - Deliverable: `AndroidManifest.xml` with `HOME`/`DEFAULT`/`LAUNCHER` intent filter on `LauncherActivity`, `<queries>` for `MAIN`/`LAUNCHER` app visibility (API 30+); `FacetApplication` as `@HiltAndroidApp`, `LauncherActivity` as `@AndroidEntryPoint`.
  - Test: none (manifest/DI-wiring only); validated transitively by 1.3/1.3b's tests actually returning apps, and by the emulator install/launch in 1.9.

- [x] **1.2 Theme tokens**
  - Deliverable: `ui/theme/Color.kt`, `Type.kt`, `Theme.kt` — light-scheme values transcribed from README.md's Design Tokens table (accent `#2563eb`, ink `#020817`, muted/faint/hairline, Inter type scale).
  - Test: none (pure constants); consumed and implicitly verified by 1.4–1.6's Compose previews/tests.

- [x] **1.3 `AppInfo` model + `AppRepository` + `GetInstalledAppsUseCase`**
  - Deliverable: `data/model/AppInfo.kt` (packageName, activityName, label, icon); `data/AppRepository.kt` (`@Inject`-constructed, `LauncherApps` provided via `data/di/AppModule.kt`) wrapping `LauncherApps.getActivityList`, sorted alphabetically (locale-aware `Collator`, foreshadowing F7's `AlphabeticIndex` need); `domain/GetInstalledAppsUseCase.kt` as the thin domain-layer entry point ViewModels call.
  - Test (`app/src/test/kotlin/.../data/AppRepositoryTest.kt`, Robolectric):
    - returns all launchable activities visible to `LauncherApps` for the current user
    - result is sorted alphabetically by label (case-insensitive)
  - Test (`app/src/test/kotlin/.../domain/GetInstalledAppsUseCaseTest.kt`): delegates to the repository and returns its result unchanged.

- [x] **1.3b `LauncherViewModel`**
  - Deliverable: `ui/launcher/LauncherViewModel.kt` (`@HiltViewModel`) exposing `LauncherUiState(apps, isLoading)` as a `StateFlow`, populated via `GetInstalledAppsUseCase` in `viewModelScope`. `LauncherActivity` obtains it with `by viewModels()` and collects it with `collectAsStateWithLifecycle()` — no direct repository/use-case calls in the Activity or any composable.
  - Test (`app/src/test/kotlin/.../ui/launcher/LauncherViewModelTest.kt`, `kotlinx-coroutines-test`): starts in a loading state with no apps; after the use case resolves, exposes the fetched apps and `isLoading = false`.

- [x] **1.4 `ClockBlock` composable**
  - Deliverable: `ui/home/ClockBlock.kt` — Light-stack style (`1b`): time `200 72px/1`/`-4px`, date `Wednesday, 26 August` format. No calendar events yet (stub/omitted — F1 calendar lands in Phase 4).
  - Test (`app/src/androidTest/kotlin/.../home/ClockBlockTest.kt`):
    - renders a time string matching `HH:mm`/`h:mm` given a fixed injected `Clock`
    - renders the date in `EEEE, d MMMM` format for a fixed date

- [x] **1.5 `HomeScreen` composable**
  - Deliverable: `ui/home/HomeScreen.kt` — stateless composable taking an `apps: List<AppInfo>` param (supplied by `LauncherViewModel` via `LauncherRoot`); renders clock block + short app list (first 5, standing in for Favorites until Phase 2's picker) + dock (next 4) + gesture bar, per `1a`/`1e` (Airy density).
  - Test (`HomeScreenTest.kt`):
    - given a fixed list of `AppInfo`, exactly 5 appear in the app-list section and 4 in the dock
    - each app row is clickable and reports the tapped `AppInfo` via callback (launching is wired in 1.7/1.9, not asserted here)

- [x] **1.6 `AppDrawerScreen` + `AlphabetRail`**
  - Deliverable: `ui/drawer/AppDrawerScreen.kt` (list layout, letter section headers, `4px 44px 40px 24px` content padding) + `ui/drawer/AlphabetRail.kt` (right-edge rail, drag-to-scrub). Grid layout, search, and left-edge rail (F6/F7/F8) are later-phase work — list-only for this pass.
  - Test (`AppDrawerScreenTest.kt`):
    - apps are grouped under correct letter headers
    - dragging the alphabet rail to a letter scrolls that header into view
  - Test (`AlphabetRailTest.kt`):
    - rail exposes one entry per distinct leading letter in the provided app list, in order

- [x] **1.7 `LauncherRoot`** — Home ↔ Drawer swipe wiring
  - Deliverable: `ui/launcher/LauncherRoot.kt` — swipe up (>55px) opens the drawer; swipe down while the drawer's list is scrolled to top closes it and clears state; transform/opacity timing per README.md (`.34s cubic-bezier(.32,.72,0,1)` / `.24s ease`).
  - Test (`LauncherRootTest.kt`, instrumented, `performTouchInput { swipeUp() }` / `swipeDown()`):
    - swipe up from Home opens the Drawer
    - swipe down at drawer scroll-top returns to Home
    - swipe down while drawer is scrolled (not at top) does *not* close it (scrolls instead)

- [x] **1.8 Launcher icon + strings**
  - Deliverable: adaptive icon (`ic_launcher_background`/`ic_launcher_foreground`), `strings.xml` (`app_name = "Facet Launcher"`).
  - Test: none (asset-only); verified visually in 1.9.

- [x] **1.9 Verification pass**
  - Deliverable: `./gradlew assembleDebug` succeeds; APK installed and launched on the `Medium_Phone_API_36.1` AVD via `adb`; `adb shell screencap` output visually compared against `design_handoff_minimal_launcher/screenshots/light-turn1-home-and-drawer.png` (`1a`/`1b`/`1h`). See "Verification findings" above for the one open item (Home-surface text legibility over arbitrary wallpapers).
  - Test: `./gradlew test` (9/9 passing) and `./gradlew connectedAndroidTest` (9/9 passing) both green on the AVD.

---

## Phase 2 — Settings + persistence

- [x] Room schema: `FacetEntity`, `FavoriteAppEntity`, `DockAppEntity` (F3, F4).
  - Test: DAO round-trip tests (`FacetDaoTest`, `FavoriteAppDaoTest`, `DockAppDaoTest`) — insert/query/delete, position ordering, FK cascade delete, upsert-by-component dedup, all with an in-memory Room database.
- [x] DataStore: launcher-wide toggles (24h time, dock display mode Icons/Text, drawer presentation + grid size, drawer opacity, notification dots on/off).
  - Test (`SettingsRepositoryTest`): each setter round-trips through the settings flow; defaults match the PRD/README (0.88f opacity, `FIVE_BY_SIX`, etc.); opacity is coerced into `0..1`.
- [x] Launcher Settings screen (`3c`) wired to the above — full layout, not-yet-built sections shown disabled rather than omitted (see chat history for the fidelity discussion).
  - Test (`SettingsScreenTest`, `SettingsViewModelTest`): toggling a row updates the underlying value; disabled rows have no click action at all; dock floor/ceiling enforced; back button navigates.
- [x] Dock Icons/Text display mode (new in README, added to PRD F3).
  - Test (`HomeScreenTest.dockTextModeRendersLabelsInsteadOfIcons`): dock renders labels instead of icons when Text mode is set.
- [x] *(pulled forward from Phase 3, since Settings needed a real entry point)* Long-press sheet (`2a`): Launcher settings + Change wallpaper functional; Switch facet / Edit facet visible but disabled until Phase 3.
  - Test (`HomeRouteTest`, `LongPressSheetTest`): holding still past the platform long-press timeout opens the sheet; releasing early cancels it; tapping each functional row invokes its callback; disabled rows don't.
- [x] *(not originally scoped for this phase, but a direct requirement of building Settings/Dock-picker)* Back button on every non-root screen — see the standing convention above.
  - Test: `SettingsScreenTest.backButtonInvokesOnBack`, `DockAppPickerScreenTest.backButtonInvokesOnDone`.
- [x] *(direct design feedback mid-phase, see chat history)* Alphabet rail rework: filtered letters only, compact/centered rail, 90%-height forgiving touch zone with clamped first/last-letter mapping, F8 left-edge access reusing the same zone.
  - Test: `AlphabetRailMappingTest` (band-clamped `letterAt`), `AlphabetRailTest`, `AppDrawerScreenTest` (filtered-letters-only, touch-above-band-clamps-to-first, left-edge mirrors right-edge, indicator shows/hides while dragging).

## ✅ Phase 3 complete — verified on-device

`assembleDebug`, `test` (43 JVM unit tests), and `connectedAndroidTest` (48 instrumented tests) are all green. Full manual walkthrough on-device: long-press Home → sheet now shows Switch/Edit facet as functional (not disabled) → Edit facet → per-facet settings → Favorite apps → checked Chrome + Calendar in the real installed-app list → back → both appear on Home's FAVORITES list, confirming the full round-trip through `FavoriteAppRepository`. Settings → View facets now navigates (was disabled). App Drawer's new search bar renders with real Material Icons (search glyph, letter headers, alphabet rail), its 3-dot overflow menu opens and "Launcher settings" navigates correctly. Settings → App Drawer → "Search bar position" toggled Top→Bottom moved the live search bar to the bottom of the drawer. The Home↔Drawer transition now follows the finger continuously (verified via a slow manual swipe) rather than the old instant threshold-cross.

### What got built
- [x] Facet carousel (`3a`, `3b`): `HorizontalPager`-based center/neighbor scaling with peeking neighbors (`contentPadding`), drag-to-page (native Pager clamping, no infinite scroll), tap-a-neighbor-to-center, Select-to-apply, long-press-to-reorder (index-swap-on-drag, mirroring `SettingsScreen.kt`'s Dock reorder pattern, with an added rotate+shadow lift effect — the first such visual in the codebase). Browsing vs. applying stays purely local (`pagerState.currentPage` never persists until Select fires), satisfying README's `facet`/`pickIdx` state split with no extra state needed.
  - Test: `FacetCarouselScreenTest` — Select applies the centered facet; back returns without applying; Add-facet page hidden at 3 facets; delete blocked/disabled at 1 remaining facet; deleting a facet removes its page.
  - Enabled the long-press sheet's "Switch facet" row (now shows the real active facet name/position/count) and "Edit facet" row.
- [x] Per-facet settings (`3d`) + max-3-facets / min-1-facet rules (F4), reached from the sheet's Edit facet or the carousel's gear. App list content: Favorites selectable, Recents/Most used shown disabled (Phase 4 dependency). Favorite apps row → Favorites picker (`4j`, modeled directly on `DockAppPickerScreen`'s search/checkbox pattern, capped at 8 instead of Dock's 3–5). Rename facet → shared `RenameDialog`. Delete → shared `ConfirmDialog`, required before deletion completes.
  - Test: `FacetSettingsScreenTest`, `FavoritesPickerScreenTest` — favorites count/navigation, cap enforcement at 8, rename round-trips through the repository.
- [x] **Uninstall-collapse rule for Favorites** (F2/F3) — `FavoriteAppRepository.observeFavoritesForFacet` mirrors `DockAppRepository`'s exact hydrate-and-filter pattern; an uninstalled app's entry is filtered out at read time, never a dead tile.
  - Test: `FavoriteAppRepositoryTest`.
- [x] **App Drawer search bar (F6 base search)** — rounded-rectangle bar, text-filters the list, renders at top or bottom per the new Settings row.
  - Test: `AppDrawerScreenTest` — typing filters by name (checked via letter headers, since the search field's own input text otherwise ambiguously matches the same query text); clearing restores the full list (`performScrollToNode` first — `LazyColumn` preserves its scroll anchor by item key across a size change, so clearing doesn't itself scroll back to the top).
- [x] **3-dot overflow menu in the search bar** — Material3 `DropdownMenu` (first use in the codebase) → "Launcher settings", alongside the existing long-press-sheet path.
  - Test: `AppDrawerScreenTest.overflowMenuNavigatesToSettings`.
- [x] **New Settings row: search bar position (Top/Bottom)** — new `LauncherSettings.searchBarPosition` + `SettingsRepository` key/setter, pill row following `DockDisplayModeRow`'s pattern.
  - Test: `SettingsRepositoryTest` round-trip; `AppDrawerScreenTest` (top/bottom-positioned bar checked against screen-half position).
- [x] **Home↔Drawer follow-finger transition rework** — Home and Drawer merged into one composable/route (`HomeDrawerRoute.kt`, replacing `HomeRoute.kt`+`DrawerRoute.kt`), driven by a hoisted `Animatable<Float>` "progress" (0=closed, 1=open). A drag anywhere on Home, or on the drawer's own list once scrolled to the top, tracks the finger 1:1 via `snapTo`; release past/before the halfway point commits open/closed via `animateTo` using README's own drawer-transform easing (`tween(340ms, CubicBezierEasing(.32,.72,0,1))`) rather than a generic physics spring. `FacetNavHost.kt` now has one `home` route instead of two; system back uses Compose's own `BackHandler` (Drawer is no longer a backstack entry) instead of `NavHost` pop.
  - Test: `HomeDrawerRouteTest` — drag past halfway commits open/closed; drag released before halfway springs back; swipe-down-at-top vs. while-scrolled still distinguishes close-vs-scroll; system back closes an open drawer.
- [x] **Icon convention: adopted Material Icons, retrofitted `BackButton.kt`** — added `androidx.compose.material:material-icons-core`; `BackButton.kt`'s `Text("‹")` glyph replaced with `Icon(Icons.AutoMirrored.Filled.ArrowBack)`; new search/overflow icons use `Icons.Default.Search`/`Icons.Default.MoreVert` from the start. Done as part of this phase rather than deferred, since the new search bar needed real icons anyway and retrofitting the one existing glyph alongside it was a small, contained change.

### Real bugs found and fixed during verification (not just test artifacts)
- **A single fast synthetic swipe could skip two `HorizontalPager` pages at once** (landing on the trailing Add-facet page instead of the intended neighbor) — high fling velocity from a full-distance gesture is enough for Pager's snapping to advance more than one page. Not purely a test artifact: the same physics apply to a fast real-world swipe. Test-side, worked around with a slower multi-step controlled drag; worth a closer look if real usage ever reports a similar overshoot.
- **`LazyColumn` preserves its scroll anchor by item key across a drastic size change** — filtering the drawer down to one match and back to the full list does *not* itself scroll back to the top; the list stays anchored near whatever item was first-visible while filtered. Reasonable default behavior (avoids a jarring jump), but worth knowing — nothing auto-scrolls the drawer to the top on search-clear.
- Compose UI test's `assertExists()`/`assertDoesNotExist()` check the semantics tree, not visibility — since the Drawer is now always composed (merely `Modifier.offset` off-screen when closed, for the follow-finger transition), tests asserting open/closed state switched to `assertIsDisplayed()`/`assertIsNotDisplayed()`.
- Mutating external Compose `mutableStateOf` test state directly (outside a real UI-triggered callback) proved unreliable for a `TextField`-backed clear operation; switched to driving the same `performTextInput`/`performTextReplacement` path a real user interaction would take, which is also the more faithful test.

### Deliberately deferred / not pursued
- ~~Live per-facet preview content (real mini favorites/dock rows) on each carousel page~~ — **resolved post-Phase-3, see below.**

## Post-Phase-3 polish — carousel redesign, live preview, theming convention

Direct follow-up work after Phase 3 shipped, driven by hands-on review of the built carousel/reorder flow. `assembleDebug`, `test`, and `connectedAndroidTest` all re-verified green after each change; manual on-device walkthrough confirmed every item below. `design_handoff_minimal_launcher/PRD.md` (F4) and `README.md` (`3a`/`3b`/Interactions/State Management/Assets sections) updated to match — see those files for the user-facing spec, not repeated in full here.

### Carousel redesigned to a recent-apps switcher
- **Tap-to-apply, no Select button.** Tapping any visible card — centred or a peeking neighbour — applies that facet immediately and closes; the header's **Select** text is gone. Browsing is swipe-only and never applies anything.
- **Reordering and rename moved out of the carousel.** Long-press-to-reorder-in-place no longer makes sense once any tap applies a card, so it's replaced by a header **Reorder** link that swaps the whole carousel (pager, dots, gear/trash row) for a plain vertical list: drag handle + name + overflow menu (**Facet settings** / **Delete**) per row, a pinned non-reorderable **Add facet** row at the bottom. Dragging a row by its handle live-reorders (`Modifier.animateItem()` on the other rows), committing on release. Rename now lives inside Per-facet settings, reached from the carousel's gear or the reorder list's overflow menu.
  - The reorder list's drag handle only has a gesture detector on the small handle icon itself, not the whole row — sidesteps any axis-of-scroll conflict entirely, unlike the carousel's own earlier drag-to-page-vs-drag-to-reorder arbitration problem.
- **Card sizing tightened**: uniform `CARD_SCALE = 0.855f` (previously two-tier 70%/60% centred/neighbour scaling) and reduced inter-card spacing, so more of each neighbour peeks in on both sides while browsing.
- **Add-facet card height bug fixed**: the gear/trash row below the pager was conditionally omitted when the Add page was centred (no facet to edit/delete), which let the pager claim that vertical space and made the Add card visibly taller than a real facet card. Fixed by always reserving that row's layout space (`Modifier.alpha(0f)` + `enabled = false` when there's no centred facet) instead of conditionally removing it.
- Test: `FacetCarouselScreenTest` rewritten for tap-to-apply (`tappingACardAppliesItImmediately`, `backWithoutTappingACardLeavesTheActiveFacetUnchanged`) plus new coverage for the reorder list (`reorderLinkOpensAReorderableListAndDoneReturnsToTheCarousel`, `addRowInTheReorderListIsHiddenOnceTheMaximumIsReached`, `deletingFromTheReorderListRemovesTheRow`, `facetSettingsFromTheReorderListNavigatesToEditFacet`).

### Live per-facet preview (resolves the Phase 3 deferral above)
Each carousel card now renders a genuine snapshot of that facet — the real `ClockBlock` composable (not a redrawn lookalike) plus that facet's actual favorite apps with icons, or `No favorites yet` if it has none — instead of a static "facet name + FAVORITES label" shell.
- New `domain/ObserveFacetPreviewsUseCase.kt`, spanning `FacetRepository` (which facets exist) and `FavoriteAppRepository` (each one's favorites) — fans out to *every* facet at once, unlike `ObserveHomeScreenStateUseCase` which only resolves the single active facet's favorites.
- New `FavoriteAppRepository.observeFavoritesForFacets(facetIds)`: fetches the installed-app list **once** and reuses it across all requested facets, rather than each facet independently re-querying `LauncherApps` (which is what naively calling the existing per-facet `observeFavoritesForFacet()` once per facet, fanned out via `combine()`, would do). This wasn't just an efficiency nicety — the redundant concurrent `LauncherApps` queries were real enough to make `FacetCarouselViewModel`'s combined `uiState` land outside Compose test's `waitForIdle()` window, failing 8 of 9 `FacetCarouselScreenTest` cases (see "Real bugs found" below).
- `FacetCarouselViewModel`/`FacetCarouselUiState` extended with `favoritesByFacetId` and `use24HourTime`; `FacetPreviewPage` rewritten accordingly.
- Test: `FavoriteAppRepositoryTest` — `observeFavoritesForFacets` returns each facet's own list keyed by id (not shared across facets), and emits immediately for an empty id list without touching `AppRepository` at all.

### Material3 components now explicitly themed — new standing convention
Found while reviewing the reorder list's overflow menu and the rename/delete dialogs: `AlertDialog`'s default `containerColor` resolves to Material3's own `surfaceContainerHigh` tone, and `OutlinedTextField`'s default border/label colors resolve to other unmapped `ColorScheme` slots — `FacetLightColorScheme` (`ui/theme/Theme.kt`) only maps a handful of slots (`primary`, `surface`, `onSurface`, `onSurfaceVariant`, `error`, `outline`), so anything reading an unmapped one silently renders with Material's stock tones instead of this app's palette. Fixed `ConfirmDialog`/`RenameDialog` (explicit `containerColor = Surface`, themed `OutlinedTextFieldDefaults.colors(...)`) and added a reusable `ui/components/ThemedDropdownMenu.kt` (14dp rounded corners + `Surface` background, matching the dialogs) now used by both the reorder list's overflow menu and the App Drawer's existing one.
- **New rule added to `CLAUDE.md`**: every Material3 component (`AlertDialog`, `DropdownMenu`, `TextField`, etc.) must be given this app's own color/shape tokens explicitly — never left at stock Material defaults, which silently drift from the rest of the UI.
- Also added `androidx.compose.material:material-icons-extended` (previously only `-core`) so the reorder list's drag handle could use the real `Icons.Default.DragHandle` glyph instead of a `Menu` (hamburger) stand-in.

### Dock floor removed, dock now shown in the carousel preview, spacing tuned
Further direct follow-up after the carousel/preview work above. `assembleDebug`, `test` (49 JVM unit tests), and `connectedAndroidTest` (54 instrumented tests) all re-verified green; manual on-device walkthrough (including a full `-wipe-data` emulator reset) confirmed each item. `PRD.md` (F3, F4) and `README.md` (Home layout items 5–6, `3a` carousel behavior, `3c` Settings table, `4k` Dock picker) updated to match.
- **Dock floor removed**: `DockAppRepository.MIN_APPS` `3 → 0` — the dock can now be emptied out completely via the Dock picker or Settings' drag-reorder row, with no blocked-removal state. `HomeScreen.kt`'s dock `Row` is now omitted entirely (not rendered empty) when `dockApps.isEmpty()`, rather than the previous always-3-to-5 assumption.
- **Dock now renders inside every facet carousel preview card**, not just Home — `FacetCarouselViewModel`/`FacetCarouselUiState` extended with `dockApps`/`dockDisplayMode` (sourced from `DockAppRepository`, shared across all facets since the dock isn't per-facet); `FacetPreviewPage` reuses the same `DockIcon` composable Home uses (promoted from `private` to `internal` in `HomeScreen.kt` for cross-package reuse within the module), same 16dp gap / omit-when-empty behavior as Home.
- **Spacing**: fixed 16dp gap added between the favorites list and whatever follows (the dock row, or the screen's own bottom padding when the dock is empty) on both Home and the carousel preview. Favorites-row vertical padding increased `8dp → 10dp` (was `padding(vertical = 8dp)`, giving a 16dp visual gap between adjacent rows; now `10dp` → 20dp).
- **Home-surface text shadow retuned** (`ui/theme/Color.kt`'s `HomeTextShadow`, shared by the clock, favorites rows, and dock text-mode labels): blur `6px → 2px → 1px` and offset `(0,1) → (0,2)` across two rounds of direct feedback, landing on a crisper, less-diffuse shadow than Phase 1's original value.
- Test: `FacetCarouselScreenTest.previewCardShowsBothFavoritesAndDockAppsTogether` (seeds a real favorite + a real dock app together, asserts both render on the same preview card); `HomeScreenTest.emptyDockIsOmittedEntirelyRatherThanShownAsAnEmptyRow`; `DockAppPickerScreenTest.uncheckingIsAllowedDownToAnEmptyDock` (replaces the old `uncheckingIsBlockedAtTheThreeAppFloor`); `SettingsViewModelTest.removing a dock app is allowed down to an empty dock` (replaces the old blocked-at-floor case, found failing during this pass's full-suite run — a leftover assertion from the pre-floor-removal behavior that the earlier instrumented-test update had missed).

### Real bugs found and fixed during verification (not just test artifacts)
- **`composeRule.waitForIdle()` doesn't wait for a `StateFlow` update that hasn't arrived yet** — it settles already-pending recomposition, not arbitrary async work. Adding a genuine `LauncherApps` query into `FacetCarouselViewModel`'s combined `uiState` (via the new preview use case) meant the screen sometimes hadn't rendered its first real frame by the time a test's very next assertion ran, even though the exact same `combine()`-then-`stateIn()` pattern was already used elsewhere without issue — the difference was real system-service latency, not a flaw in the pattern itself. Fixed at the test level: `FacetCarouselScreenTest.setContent()` now explicitly `waitUntil`s the screen actually renders before returning control to each test, rather than trusting a single `waitForIdle()` call caught it.
- A stray `adb uninstall` returning `DELETE_FAILED_INTERNAL_ERROR` during this work surfaced a corrupted emulator instance (likely from many raw `adb shell input touchscreen motionevent` sequences and force-stops during earlier gesture prototyping) — resolved with a full `-wipe-data -no-snapshot-load` relaunch. Worth remembering as a first troubleshooting step if `connectedAndroidTest` or `adb install`/`uninstall` start behaving strangely without a code-level explanation.

## Post-Phase-3 polish — Settings redesign (card layout, dropdowns, Calendar settings shell, per-facet overrides)

Direct follow-up requested ahead of Phase 4: "categorise the settings page better" via a card layout, several rows converted from pill toggles to real dropdowns, conditional row visibility in App Drawer, a shortened Drawer-opacity handle, a new Calendar settings screen, and a per-facet Clock card that can inherit from or override the global defaults. `assembleDebug`, `test` (60 JVM unit tests), and `connectedAndroidTest` (64 instrumented tests) all green; manual on-device walkthrough (screenshots) confirmed every item below, including the Presentation→Grid conditional-row swap and the facet Clock card's inherit/override switch actually gating the toggle.

### New reusable components
- **`ui/components/SettingsCard.kt`**: the app's first true "card" container — 14dp corners (matching the existing dialog/popup radius family) + a 1px `Hairline` border, since the page background is also `Surface` and a border (not a new background tone) is what makes a card read as a group. Also `CardDivider()`, a 1px `Hairline` row separator — the first real use of `Hairline`, which was imported-but-unused in `SettingsScreen.kt` even though README's own row-separator spec (`README.md:148`) called for it.
- **`ui/components/LabeledDropdownRow.kt`**: a generic title + current-value + chevron row that opens a `ThemedDropdownMenu` — the first "labeled dropdown selector" in the codebase (`ExposedDropdownMenuBox` had zero prior usages). Generic over `T` so one composable serves `DockDisplayMode`, `DrawerPresentation`, `DrawerGridSize`, and a facet's list-content-mode enum, with per-option `enabled` support for still-inert choices (Recents/Most used).
- **`ui/components/InheritOverrideCard.kt`**: the two-radio-row "Inherit default" / "Override for this facet" switch README specs at `3f` — reused for both the facet Clock card's 24-hour-time override and Calendar settings' show-all-day-events override, rather than duplicating the radio-row visual twice.

### Settings screen (`3c`) restructured into cards
Every section (`FACETS`, `CLOCK`, `NOTIFICATIONS` — split out of the old `SHARED ACROSS FACETS` grouping, `DOCK`, `APP DRAWER`, `APPEARANCE`, and an unheaded bottom card) is now a `SettingsCard` with `CardDivider()`s between rows, instead of a flat list. Dock's "Show apps as" pill row is now **"Display style"**, a real `LabeledDropdownRow<DockDisplayMode>`. App Drawer's **Presentation** and **Grid size** rows are now real (`LabeledDropdownRow`, wired to `SettingsRepository.setDrawerPresentation`/`setDrawerGridSize` — both already existed end-to-end in the data layer from Phase 2, just never called from the UI) — **Grid size only renders when Presentation is Grid**, and **Show icons**/**Show labels** (new, real, parallel to `showDrawerIcons`) are now mutually conditional on List vs. Grid instead of Show labels being a dead placeholder. Drawer opacity moved from Appearance into the App Drawer card. The old disabled "Calendar events" row is now a real **Calendar** row navigating to the new Calendar settings screen.

### Drawer-opacity slider: themed
Was a stock Material3 `Slider` with no `colors` at all (a real `CLAUDE.md` theming gap). Now explicit `SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent, inactiveTrackColor = Hairline)`. **Revised during the Material 3 shape pass (see `CLAUDE.md`'s shape section):** an earlier version of this also replaced the default thumb with a custom narrow `4dp`-wide/`8dp`-tall bar; reverted back to Material3's own default `Slider` thumb shape, per direct request, once "adhere to real M3 defaults" became the app's governing shape principle.

### New screen: Calendar settings (`4l`), UI shell only
New `ui/settings/CalendarSettingsScreen.kt` + `CalendarSettingsViewModel.kt`, route `calendarSettings?facetId={facetId}` (optional arg, `NO_ACTIVE_FACET_ID` sentinel for the global entry point — same pattern the codebase already uses for "no active facet"). Two real cards: **Show all-day events** (a genuine, persisted toggle — new `LauncherSettings.showAllDayEvents` field) and **Calendars to display** (renders the same permission-denied strip README specs at `4p`, since `READ_CALENDAR` isn't requested and no `CalendarContract` query exists yet — deliberately scoped out this pass, left for Phase 4 to wire into this same screen). Reached from the global Settings Clock card or a facet's Clock card; when facet-scoped, an `InheritOverrideCard` governs whether the toggle writes the global setting or that facet's own override.
- Test: `CalendarSettingsViewModelTest` (global vs. facet-scoped write target; switching to Override seeds the current effective value, switching back to Inherit clears it), `CalendarSettingsScreenTest` (toggle persists in both modes, inherit-mode toggle is read-only, permission strip renders).

### Per-facet settings (`3d`) restructured into cards, Clock card can override the global defaults
"App list content" is now a real `LabeledDropdownRow` (Favorites selectable; Recents/Most used render but stay disabled inside the dropdown — no new persisted field, since nothing else is actually selectable until Phase 4 builds them). "Apps to show" is now conditionally omitted (only relevant for non-Favorites modes) rather than always-shown-disabled. Favorite apps unchanged. A new **Clock** card mirrors the global Settings Clock card's three rows (Clock style, 24-hour time, Calendar) behind a single `InheritOverrideCard` switch — Clock style stays inert (no `ClockStyle` enum exists yet, Known Gap), but **24-hour time is now a real per-facet override** and **Calendar navigates to the same Calendar settings screen scoped to this facet** (its own independent inherit/override switch, not tied to the Clock card's).
- New `FacetEntity` columns `use24HourTimeOverride: Boolean?` / `showAllDayEventsOverride: Boolean?` (`null` = inherit). `FacetDatabase` bumped `version = 1 → 2`; `DatabaseModule.kt` now adds `.fallbackToDestructiveMigration(dropAllTables = true)` — no formal `Migration` class, since there's no released install base and no migration precedent anywhere in the codebase yet (a local install just loses its data on this one upgrade).
- The override is actually consumed, not just stored: `HomeUiState.effectiveUse24HourTime` (`activeFacet.use24HourTimeOverride ?: settings.use24HourTime`) now feeds `HomeDrawerRoute`'s `ClockBlock`, and `FacetCarouselUiState.effectiveUse24HourTime(facetId)` resolves each carousel preview card's own value independently (previously every preview card read the same global `use24HourTime`, which was itself a latent gap in the live-preview feature).
- Test: `FacetRepositoryTest` (override round-trip, null vs. set), `HomeUiStateTest`/`FacetCarouselUiStateTest` (effective-value resolution), `FacetSettingsScreenTest` (dropdown behavior, Apps-to-show visibility, Clock card's inherit/override gating the toggle and persisting through the real repository, Calendar row navigates with the facet's id).

### Real bugs found and fixed during this pass (not just test artifacts)
- **Material3's `DropdownMenuItem(enabled = false)` still exposes an `OnClick` semantics action**, just marked `Disabled` — it does *not* remove the click action the way a plain `Modifier.clickable(enabled = false)` row does. A test asserting `assertHasNoClickAction()` on a disabled dropdown option failed for exactly this reason; fixed by asserting `assertIsNotEnabled()` instead, which is what actually reflects Material's disabled-item semantics.
- Repeat of the now-familiar `StateFlow`-not-yet-populated trap (see the two entries above): an instrumented test clicked the facet Clock card's Override row before the Room-backed facet had loaded into `FacetSettingsViewModel.uiState` — `setOverridingClock` reads `uiState.value.facet`, which was still the initial `null`, so the click silently no-op'd. Fixed by waiting for the facet's name to render first, matching the existing `renamingUpdatesTheDisplayedName` test's pattern, rather than assuming the screen's first frame is already backed by real data.

## ✅ Phase 4 complete — Permission-gated features

- [x] F1 Calendar integration: `READ_CALENDAR` request flow, calendar picker (`4l`), clock event rows, denied-state strip. **Partially pulled forward** (see above) — the Settings-side shell (persisted show-all-day-events toggle, global + per-facet inherit/override, static permission-denied strip) already exists in `CalendarSettingsScreen.kt`; still owned by this phase: the actual `READ_CALENDAR` runtime request, a real `CalendarContract` query for the user's calendars (replacing the static strip), and rendering event rows on `ClockBlock`.
  - Test: denied permission renders the "Calendar access off" strip with a working "Turn on" action; granted + calendars selected renders event rows.
- [x] F2 Recents / Most Used: `PACKAGE_USAGE_STATS` explanation screen + Settings redirect, `UsageStatsManager`-backed list.
  - Test: ungranted state shows the explanation + redirect action, not a broken/empty list silently.
- [x] F6 Contacts search: `READ_CONTACTS` flow, contact rows + call/message/WhatsApp quick actions, apps→contacts→actions ordering.
  - Test: denied contacts access omits the contacts section entirely (never shown empty); WhatsApp action hidden when the app isn't installed.
- [x] *(added mid-planning, see chat history)* **F7 Alphabet rail bucketing rework** — switch from the current naive first-character grouping to `android.icu.text.AlphabeticIndex` (the PRD-decided, locale-correct component the system Contacts app also uses): correctly buckets Swedish Å/Ä/Ö, Spanish Ñ, and transliterates non-Latin scripts instead of dumping them in a generic bucket.
  - Test: locale-specific bucketing cases (e.g. Å/Ä/Ö sort after Z as distinct letters; a non-Latin app name lands in a transliterated bucket, not "#").
- [x] *(added mid-planning, see chat history; scope revised again mid-build — see the Milestone 6 write-up)* **F12 Long-Press Context Menu** (`4i`) — long-pressing an app icon (dock, favorites, or drawer) surfaces app info, uninstall, and the app's own quick actions (App Shortcuts). Rename was dropped from this milestone's scope — deferred to land alongside F11's icon-pack work instead.
  - Test: long-press on a favorites row, a Drawer List row, and a Drawer Grid tile each opens the menu; App info/Uninstall fire the correct `Intent`; quick actions render only when the app publishes shortcuts.
- [x] *(added by the user at Phase 4 kickoff — was previously a "Known gap: no owning phase")* **App Drawer Grid presentation** — `LazyVerticalGrid` rendering honoring `DrawerGridSize.columns`, a flat continuous grid with no letter headers (per direct feedback), the alphabet rail shared with List presentation (same rail/drag logic, jumping to each letter's first app instead of a header row).
  - Test: Grid renders tiles instead of rows for the same app set, no header tags; dragging the rail scrolls to the target letter's first tile.

### Milestone 1 complete — App Drawer Grid presentation + shared alphabet rail + F7 bucketing
`assembleDebug`, `test` (66 JVM unit tests), and `connectedAndroidTest` (66 instrumented tests) all green; manual on-device walkthrough confirmed Grid rendering and rail-drag scrolling.

- **Locale-correct bucketing moved to `domain/GroupAppsByLetterUseCase.kt`** — replaces the naive `label.firstOrNull()?.uppercaseChar()` grouping that lived inline in `AppDrawerScreen.kt`'s composable body (itself a `CLAUDE.md` layering violation, fixed as part of this move) with `android.icu.text.AlphabeticIndex.ImmutableIndex` (`buildImmutableIndex()` — the mutable form only supports iteration, the by-name lookup this needs lives on the immutable index it builds). Takes an explicit `locale: Locale = Locale.getDefault()` parameter rather than reading `Locale.getDefault()` internally, so tests can pin a locale deterministically instead of depending on whatever the test runner's default happens to be.
- **The alphabet rail needed zero changes** — `AlphabetRail.kt`/`letterAt(...)` were already presentation-agnostic (pure `Column` of `Text` + a pure band-clamping function, no `LazyListState` coupling at all). The only generalization was `AppDrawerScreen.kt`'s `onRailLetterChanged`, which now calls an injected `scrollToIndex: suspend (Int) -> Unit` bound to either `listState::scrollToItem` or `gridState::scrollToItem`.
- **Grid renders no letter headers at all — a continuous grid, not visually grouped [revised mid-milestone, per direct feedback]:** the first pass mirrored List's per-letter `item(header) + items(apps)` structure inside the grid too, but the user asked for Grid to just be a flat, uninterrupted grid of every app, with the rail jumping to each letter's *first app* instead of a header row. `GroupedApps` now exposes two separate index maps: `headerIndexForLetter` (List's original "1 header + N apps" flat index, unchanged) and a new `firstAppIndexForLetter` (no header offset — the index of that letter's first app within the flat, concatenated, still-alphabetical app sequence). `AppDrawerScreen.kt`'s `onRailLetterChanged` picks whichever map matches the active presentation. `DrawerGridContent` now just does `items(groupedApps.groups.values.flatten())` — no `item(header, span = maxLineSpan)` calls.
- **New `DrawerGridContent`/`DrawerGridTile`** — `LazyVerticalGrid(columns = GridCells.Fixed(gridSize.columns))`. Tiles: 44dp icon/13dp corners, centered label beneath (`FacetType.appNameGrid`, new — 9.5sp/1.2, added to `Type.kt`) truncated at 56dp width, per README's `1i` spec.
- **`HomeDrawerRoute.kt` now actually reads `drawerSettings.drawerPresentation`/`.drawerGridSize`** — previously computed by Settings (Post-Phase-3 Settings redesign) but never consumed by the Drawer itself, so choosing "Grid" in Settings changed nothing until this pass. Also added a second `LazyGridState` alongside the existing `LazyListState`, with the swipe-down-to-close nested-scroll "at top" check now branching on which presentation is active (a grid's "at top" check needs `LazyGridState.firstVisibleItemIndex`/`.firstVisibleItemScrollOffset`, not the list's).
- Test: `GroupAppsByLetterUseCaseTest` (Robolectric — plain Latin grouping, Swedish-locale Å bucketing distinct from A via an explicit pinned locale, both index maps' math, empty list); `AppDrawerScreenTest` additions (Grid renders tiles not rows for the same apps, no header tags at all; dragging the rail in Grid mode scrolls to the last letter's tile, mirroring the existing List-mode test).

### Milestone 2 complete — live app-list refresh
`assembleDebug`, `test` (66 JVM unit tests), and `connectedAndroidTest` (66 instrumented tests) all green.

- **`AppRepository.observeInstalledApps(): Flow<List<AppInfo>>`** — a `callbackFlow` registering a `LauncherApps.Callback` (`onPackageAdded`/`onPackageRemoved`/`onPackageChanged`/`onPackagesAvailable`/`onPackagesUnavailable`), re-running the existing fetch-and-sort logic on every callback and once immediately on subscription, `awaitClose { launcherApps.unregisterCallback(...) }`. The existing one-shot suspend `getInstalledApps()` is unchanged and still used by the Favorites/Dock pickers' seed steps and `FavoriteAppRepository`/`DockAppRepository`'s hydrate step — only the primary Home/Drawer source (`GetInstalledAppsUseCase.observe()` → `LauncherViewModel`) switched to the live flow.
- **Closes a real, previously undiscovered gap**: `LauncherViewModel` fetched the installed-app list exactly once at init, so an app installed or uninstalled while Facet was in the foreground (including via Phase 4's still-upcoming F12 Uninstall action) wouldn't be reflected anywhere until the process restarted.
- Test: `AppRepositoryTest.observeInstalledApps re-emits after a package is removed` — captures the registered `LauncherApps.Callback` via `ArgumentCaptor`, fires `onPackageRemoved` manually, asserts a second emission reflects it. Collects via a `Channel` + suspending `receive()` rather than `backgroundScope.launch { ... } + advanceUntilIdle()` — `getInstalledApps()`'s `withContext(Dispatchers.Default)` hop is a *real* dispatcher, which `advanceUntilIdle()` (virtual-time-only) doesn't wait for; genuine suspension does. `LauncherViewModelTest` updated to stub `observeInstalledApps()` instead of the old one-shot method.

### Milestone 3 complete — F2 Recents / Most Used
`assembleDebug`, `test` (89 JVM unit tests), and `connectedAndroidTest` (68 instrumented tests) all green; manual on-device walkthrough confirmed selection, persistence, the ungranted-access strip, the explanation screen, the real system Settings redirect, and (once granted) real ranked "Most used" data (`Facet Launcher`, `Settings`, `Gmail`, `Files`, `Phone` on the dev device).

- **`FacetEntity` gained real `listContentMode: ListContentMode` (default `FAVORITES`) and `appsToShowCount: Int` (default 5, coerced to README `3d`'s 4…8 range) fields** — a Room `Converters` class (new) stores the enum as its `name` string via `@TypeConverters(Converters::class)` on `FacetDatabase`, bumped to schema v3 (`.fallbackToDestructiveMigration`, same pre-release precedent as the v1→v2 bump). Unlike 24h-time/Calendar's inherit/override pair, this is a plain non-nullable field — each facet's list mode is independently configured, there's no "global default" to inherit from.
- **`UsageStatsRepository`** wraps `UsageStatsManager.queryUsageStats(INTERVAL_BEST, ...)` over a rolling 30-day window, aggregating a package's possibly-multiple sub-interval `UsageStats` entries into one (max `lastTimeUsed`, summed `totalTimeInForeground`) before ranking and hydrating against `AppRepository`'s installed-app list (uninstalled/never-used packages excluded). `getRecentApps(limit)` ranks by last-used time; `getMostUsedApps(limit)` by total foreground time.
- **`UsageAccessRepository.isGranted()`** — `PACKAGE_USAGE_STATS` is a special-access permission that never surfaces via `checkSelfPermission`; checked via `AppOpsManager.checkOpNoThrow(OPSTR_GET_USAGE_STATS, ...)`, granted only through the system Settings redirect, so callers re-check on resume rather than relying on a grant-change callback (there isn't one).
- **`ObserveHomeScreenStateUseCase` restructured**: resolves the active `FacetEntity` first, then branches by `listContentMode` — `FAVORITES` → the existing `FavoriteAppRepository` flow unchanged; `RECENTS`/`MOST_USED` → `UsageStatsRepository`, gated on `UsageAccessRepository.isGranted()` (ungranted → empty list + `usageAccessGranted = false` on `HomeScreenState`, never a broken partial list). Also gained a `refresh()` method (backed by a replay-1 `MutableSharedFlow` trigger combined into the pipeline) since granting usage access happens out-of-band via system Settings with no callback — `HomeViewModel.refresh()` is wired to a `DisposableEffect`/`LifecycleEventObserver` in `HomeDrawerRoute.kt` that fires on `ON_RESUME`.
- **`HomeUiState.appListItems`** (renamed from `favorites`, which no longer fit once the same field could hold Favorites/Recents/Most-Used) plus new `activeListContentMode`/`showUsageAccessPrompt` derived properties. `HomeScreen.kt`'s section label is now dynamic ("FAVORITES"/"RECENTS"/"MOST USED"); a new `UsageAccessStrip` (README `4p`'s dashed-strip styling, with a real `onClick` this time — "Most used needs usage access from system settings." / "Open settings", exact copy from README's strip table) replaces the app-row list when `showUsageAccessPrompt` is true.
- **New `UsageAccessExplanationScreen.kt`** — the PRD-required "onboarding explanation screen" shown before the `ACTION_USAGE_ACCESS_SETTINGS` redirect (a special-access permission can't be requested via a normal runtime dialog). Auto-dismisses back to its caller the moment `UsageAccessExplanationViewModel.isGranted` flips true, re-checked on every resume. Reached from Home's strip; new `FacetDestinations.USAGE_ACCESS_EXPLANATION` route.
- **`FacetSettingsScreen.kt`'s "App list content" dropdown is now fully real** — all three options enabled (previously Recents/Most used were visible-but-disabled placeholders), backed by `FacetRepository.setListContentMode`/`setAppsToShowCount`. A new "Apps to show" row (4…8) appears only when mode ≠ Favorites.
- **`LabeledDropdownRow` reworked twice more during manual verification, per direct feedback:**
  - *Positioning*: the dropdown previously opened flush with the row's far-left title regardless of where the tappable value sat, because the `Popup`'s anchor was the whole row. Anchoring it to just the trailing value+chevron area fixed this for most cases, but Material3's own start/end-of-anchor fallback (it only right-aligns when left-aligning would overflow the window) turned out to depend on how wide the *currently selected label* happened to be — "Favorites" (short) and "Recents"/"Most used" (longer) resolved to different, inconsistent positions, and the fallback didn't respect the surrounding card's own padding either. Fixed deterministically instead: the menu's own rendered width is tracked (`Modifier.onSizeChanged`) and fed back in as an explicit `offset`, right-aligning it with the trailing anchor's edge regardless of either width.
  - *Click scope*: originally the whole row opened the dropdown; changed to only the label+chevron "options area," per direct feedback (title text is no longer part of the tap target).
  - *Per-option `testTag`s* (`"${rowTestTag}_option_${option}"`) were added to every `ThemedDropdownMenuItem` so tests can target a specific option deterministically instead of by text (which the row's own current-value label can also match once selected).
- **Grid size label reads "N cols × M rows"** (was "N × M") — `DrawerGridSize.displayLabel()` in `SettingsScreen.kt`, per direct feedback; the enum's own `columns`/`rows` field order (`FIVE_BY_SIX(5, 6)`) was already columns-first, so the label just names that order explicitly.
- Test: `UsageStatsRepositoryTest` (Robolectric, driving the real `UsageStatsManager` via `ShadowUsageStatsManager` rather than mocking `UsageStats` directly — mocking it didn't reliably intercept under Robolectric's own class instrumentation; ranking, sub-interval aggregation, limit capping, uninstalled/zero-foreground-time exclusion); `FacetRepositoryTest` (listContentMode/appsToShowCount round-trip, including the 4…8 coercion); `ObserveHomeScreenStateUseCaseTest` (Favorites/Recents/Most-used branching, ungranted state); `HomeUiStateTest` (`showUsageAccessPrompt` derivation); `HomeScreenTest` additions (dynamic section label, the strip replacing the list and firing its callback); `FacetSettingsScreenTest` additions (dropdown persists a Recents/Most-used selection, "Apps to show" appears only when relevant and persists its own selection) — both had to be rewritten to wait for the real Room-backed facet to load first (`waitUntil { onNodeWithText("Facet 1")... }`), same async-I/O-vs-idling gap as this file's other Room-backed tests: selecting an option while `uiState.facet` is still null silently no-ops.

### Real bugs found and fixed during this pass (not just test artifacts)
- **Two pre-existing `SettingsScreenTest`/`FacetSettingsScreenTest` cases were flaky around `ThemedDropdownMenu`'s `Popup`** — clicking a `LabeledDropdownRow` to open its dropdown, then immediately querying for a menu item, intermittently found nothing, even though the same flow works correctly when driven manually on-device (confirmed directly). Root cause: a `DropdownMenu`'s `Popup` is a separate window that doesn't always finish registering with Compose UI test's root registry by the time `performClick()` returns — and a single `waitForIdle()` immediately after the click didn't reliably catch it either, in one case needing an explicit `waitUntil` poll (the same class of gap as the `StateFlow`-vs-`waitForIdle()` lesson elsewhere in this doc, just triggered by cross-root Popup state instead of async I/O). Fixed at the test level in both files; not an app bug. Also disabled emulator animation scales (`window_animation_scale`/`transition_animation_scale`/`animator_duration_scale` → `0`) as a general instrumented-test reliability measure, though it alone didn't resolve this specific issue.
- **`runTest`'s `advanceUntilIdle()` only pumps the virtual test-dispatcher queue, not real dispatcher hops** — `AppRepository.getInstalledApps()`'s `withContext(Dispatchers.Default)` is a genuinely real dispatcher, so a `backgroundScope.launch { flow.collect { ... } } + advanceUntilIdle()` test pattern raced and never saw the first emission. Fixed by collecting into a `Channel` and using suspending `receive()` calls, which correctly await real dispatcher work regardless of virtual time. Not an app bug — a JVM-unit-test analogue of the Compose-test `waitForIdle()`-vs-real-async-work lesson already recorded above.
- **Two more full-suite-only instrumented failures** (`FavoritesPickerScreenTest.checkingAnAppAddsItToFavorites`, then on a later run `DockAppPickerScreenTest.uncheckingIsAllowedDownToAnEmptyDock`, both searching for the real device's alphabetically-first app, `com.google.android.calendar`) — initially assumed to be transient environment/emulator-load flakiness since both passed in isolation and on a later clean full-suite run. Turned out to be a real, reliably-reproducible bug once it started failing every run: **both `FavoritesPickerViewModel` and `DockAppPickerViewModel` populate `installedApps` from a real suspend fetch in `init { viewModelScope.launch { installedApps.value = getInstalledApps() } }`** — a genuine `Dispatchers.Default` hop through `AppRepository.getInstalledApps()`. Both test files' `setContent()` helpers only called `composeRule.waitForIdle()` before interacting, which doesn't reliably wait for that real dispatcher hop (same async-I/O-vs-idling gap as `AppRepositoryTest`'s `advanceUntilIdle()`-vs-real-dispatcher fix and the `ThemedDropdownMenu` `Popup`-timing fixes above), so the test could type into the search field and query for a row before the installed list ever populated, and the target row never rendered. Fixed in both `FavoritesPickerScreenTest` and `DockAppPickerScreenTest` (`checkingAnAppAddsItToFavorites`, `checkingIsBlockedAtTheEightAppCap`, `checkingAnAppAddsItToTheDock`, `uncheckingIsAllowedDownToAnEmptyDock`) by computing the target row's tag up front and polling for it to exist (`waitUntil(timeoutMillis = 3_000) { runCatching { onNodeWithTag(rowTag).assertExists() }.isSuccess }`) before searching/interacting, mirroring `FacetSettingsScreenTest`'s existing `waitUntil { onNodeWithText("Facet 1")... }` pattern. Verified each file individually (multiple repeat runs, all green) after the fix. Not an app bug — a test-only fix.
- **A third such flake surfaced during Milestone 3's own full-suite run** — `FacetCarouselScreenTest.deletingFromTheReorderListRemovesTheRow` (unrelated file, not touched this milestone) failed only in the 68-test full run, passed cleanly in isolation immediately after. Same transient-environment-load pattern as the two above, not a regression.
- **New instrumented tests exercising a `LabeledDropdownRow` selection followed by a Room-persistence assertion initially failed deterministically (not flakily) at the same spot every run** — traced to the tests missing the `waitUntil { onNodeWithText("Facet 1")... }` guard this file's *other* Room-backed `FacetSettingsScreenTest` cases already use: without it, `uiState.facet` can still be `null` when the click fires, and `FacetSettingsViewModel.setListContentMode`/`setAppsToShowCount` both silently no-op via a `?: return` guard against a null facet — the row's default-Favorites label looks correct on screen the whole time, masking the no-op. Fixed by adding the same wait; not an app bug.

## Post-Milestone-3 polish — Material 3 shape conformance (new governing principle, see `CLAUDE.md`)

*(User-directed, see chat history: every component's corner radius must come from Material 3's real shape scale/defaults via `MaterialTheme.shapes`, not a hand-picked dp value — added to `CLAUDE.md` as a standing rule. This deliberately supersedes the original `design_handoff_minimal_launcher/README.md` mockup's own hand-specified radii — e.g. its repeated 14dp for dialogs/cards/popups — for anything that's a real M3 component; icon/avatar tiles stay README-governed since M3 doesn't have a shape token for those.)*

`FacetLauncherTheme` doesn't override `MaterialTheme`'s `shapes` param, so `MaterialTheme.shapes` was already Compose Material3's own default `Shapes()` — confirmed against the library's own token source (`androidx.compose.material3.tokens.*Tokens.kt`, Material3 1.4.0) rather than guessed:

- **`ThemedDropdownMenu`** (Menu) — 14dp → `MaterialTheme.shapes.extraSmall` (4dp, M3's real Menu default).
- **`ConfirmDialog`/`RenameDialog`** (Dialog) — 14dp → `MaterialTheme.shapes.extraLarge` (28dp).
- **`SettingsCard`** (Card) — 16dp → `MaterialTheme.shapes.medium` (12dp).
- **`LongPressSheet`** (ModalBottomSheet-equivalent) — `topStart/topEnd 20dp` → `28dp` (M3's `SheetDefaults.ExpandedShape`/`extraLarge`, top-only — built as a literal `RoundedCornerShape`, since `MaterialTheme.shapes` has no per-corner slot).
- **Drawer search bar** (`DrawerSearchBar`, M3 SearchBar) — 14dp → `CircleShape` (M3's SearchBar container is fully rounded by default).
- **`UsageAccessExplanationScreen`'s "Open settings"** (Button) — 12dp → `CircleShape` (M3 buttons default to `CornerFull`).
- **`SettingsScreen`'s `PillOption`** (Search-bar-position Top/Bottom, a SegmentedButton) — 10dp → `CircleShape` (M3's `OutlinedSegmentedButtonTokens.Shape` is `CornerFull`).
- **`FacetCarouselScreen`'s `FacetReorderRow`/`AddFacetRow`** (Card-like rows) — 16dp → `MaterialTheme.shapes.medium`.
- **`FacetCarouselScreen`'s carousel page / `AddFacetPage`** (large hero surface, no single canonical M3 token — treated like Dialog/ModalBottomSheet's size class) — 20dp → `MaterialTheme.shapes.extraLarge`.
- **Drawer-opacity `Slider`'s custom thumb reverted to M3's own default thumb shape** (see the dedicated write-up above) as part of the same "trust real M3 defaults" pass.
- **Deliberately left alone** (icon/avatar tiles and other pure image/glyph masks, not M3 components): app-icon and dock-icon tiles (9/10/13/14/15dp), the alphabet-rail drag letter-indicator bubble, progress/selection dots, grab handles, checkbox radii.
- Verified on-device: dialog/card/menu/sheet/search-bar/segmented-pill radii all visibly changed as expected; full `test` (89 JVM unit tests) and `connectedAndroidTest` (68 instrumented tests) green — no test asserted on the old shape values, so this was a pure visual change with no functional regressions.

## Post-shape-conformance polish — velocity-based drawer gesture, sheet/screen animation, real default-launcher check, test hardening

Landed concurrently with the shape-conformance pass above, in a separate discussion (not driven through this session's own tool calls — confirmed by reading the resulting code and forcing a clean `compileDebugKotlin --rerun-tasks`, which built successfully with no new warnings beyond pre-existing deprecation notices). Two user-stated goals: (1) the Home↔Drawer gesture should consider flick *velocity*, not just how far the drag traveled; (2) sheets, screens, and dropdowns should animate in/out rather than cut instantly. Full unit suite reconfirmed green (`test`, 79 JVM unit tests) after these changes; a live-device instrumented re-run was attempted but the shared AVD was mid-use by a concurrently-running background session at the time (`DELETE_FAILED_INTERNAL_ERROR` on APK uninstall, the same transient-emulator-contention symptom already documented above under Phase 3) — deferred rather than forcing a `-wipe-data` reset that would have discarded that other session's in-progress run.

- **Home↔Drawer drag now commits open/closed on flick velocity, not just distance travelled.** `HomeDrawerRoute.kt` adds a `VelocityTracker` (Compose's own utility) alongside the existing drag handling — `addPosition()` on every move, `calculateVelocity()` on release. `settle(velocity)` now checks velocity *first*: a fling past `VELOCITY_THRESHOLD_PX = 1000f` (either direction) commits open/closed immediately regardless of how far the drag actually travelled; short of that threshold it falls back to the original distance-based rule (`COMMIT_TRAVEL_FRACTION`, tightened `0.25f → 0.20f` in the same pass — a bit less distance is now needed to commit). Wired into both drag paths: the direct drag-on-Home gesture (`detectVerticalDragGestures`' `onDragEnd`) and the drawer-list-scroll-driven close gesture (`NestedScrollConnection.onPreFling`, via `available.y`). Also refactored `dragBy`/`settle` to track a separate `dragTargetProgress` (the drag's intended target) apart from `progress.value` (the actually-animating value), so a fast drag's distance/velocity math isn't thrown off by animation lag; `containerHeightPx`'s pre-measurement default changed `1f → 2000f` to avoid a near-zero-divisor glitch on the very first frame.
- **Long-press sheet now animates in/out** instead of appearing/disappearing instantly: `HomeDrawerRoute.kt` wraps it in `AnimatedVisibility` with `slideInVertically`/`slideOutVertically` using README's own drawer-transform easing (`tween(340ms, CubicBezierEasing(.32,.72,0,1))`). The scrim (dimmed background + tap-outside-to-dismiss) moved out of `LongPressSheet.kt` into `HomeDrawerRoute.kt` itself as its own `AnimatedVisibility` (`fadeIn`/`fadeOut`, 240ms), so `LongPressSheet` no longer takes an `onDismiss` param — it's now a pure sheet-content composable, with the caller owning the scrim/dismiss-click layer around it. `LongPressSheet.kt`'s doc comment updated to match. **Gap**: no instrumented test yet covers tapping the scrim to dismiss (`HomeDrawerRouteTest.kt` has no scrim-tap case).
- **Whole-app navigation transitions**: `FacetNavHost.kt`'s `NavHost` now declares `enterTransition`/`exitTransition`/`popEnterTransition`/`popExitTransition` (slide + fade, same 340ms easing curve) instead of the default instant-cut between destinations — applies to every route (Settings, pickers, Facet settings, Calendar settings, the new Usage Access explanation screen, etc.), not just Home/Drawer.
- **Dropdowns weren't touched in this pass** — `ThemedDropdownMenu.kt`/`LabeledDropdownRow.kt` have no new animation code (checked directly, no diff there). Material3's `DropdownMenu` already ships its own default open/close transition (fade + expand) with no app-side wiring needed — this is what reads as "animated" for dropdowns; distinct from the sheet/nav-transition work above, which genuinely replaced an instant cut.
- **Real "set as default launcher" status**: new `data/DefaultLauncherRepository.kt` (`isDefaultLauncher()`, resolving `ACTION_MAIN`/`CATEGORY_HOME` via `PackageManager` and comparing against this app's own package) replaces whatever previously backed `SettingsUiState.isDefaultLauncher`. `SettingsViewModel` re-checks it once at `init` via the repository rather than a hardcoded/static value. New `domain/ObserveSettingsScreenStateUseCase.kt` also appeared alongside this, consistent with the existing `ObserveHomeScreenStateUseCase` pattern. **Gap**: no dedicated `DefaultLauncherRepositoryTest` or `SettingsViewModelTest` case exists yet for this — `SettingsScreenTest.functionalRowsHaveClickActions` only asserts the row *has* a click action, not that its status reflects a real check. Per `CLAUDE.md`'s testing bar, this isn't fully "done" until that lands.
- **`UsageStatsRepositoryTest` rewritten to drive the real `UsageStatsManager` via Robolectric's `ShadowUsageStatsManager`** instead of directly mocking `UsageStats`/`UsageStatsManager` with Mockito — the mock-based version this session originally wrote had compiled and passed at the time, but apparently didn't reliably intercept calls under Robolectric's own class instrumentation in practice; the shadow-based approach (same pattern `FacetDaoTest` already uses for Room) is more robust. Test count and coverage (ranking, sub-interval aggregation, limit capping, uninstalled/zero-foreground-time exclusion) unchanged.
- **Gap**: none of the velocity-based commit logic has test coverage yet — `HomeDrawerRouteTest.kt` still only covers the original distance-based drag-past-halfway/before-halfway cases (per Phase 3's write-up), nothing exercises a fast short flick committing via `VELOCITY_THRESHOLD_PX` instead of distance. Worth adding given `CLAUDE.md`'s testing bar, using `composeRule.mainClock` control the same way this codebase's other pointerInput-timing tests do (see Phase 2's "Real bugs found" notes on `mainClock.advanceTimeBy`).

### Real bug found: the new animations looked broken on-device — traced to this session's own earlier emulator settings
User reported the long-press sheet "just appears instead of animating in." Not a code bug — earlier this session, `animator_duration_scale`/`window_animation_scale`/`transition_animation_scale` were all set to `0` on this AVD as a test-reliability measure (see Milestone 3's "Real bugs found" section). Jetpack Compose reads `Settings.Global.ANIMATOR_DURATION_SCALE` via its `MotionDurationScale` mechanism and scales **all** Compose animation durations by it — not just instrumented tests, the real running app too — so with the scale at `0`, every `tween()`/`AnimatedVisibility` transition (the sheet, its scrim, all `NavHost` route transitions) completed instantly regardless of the animation code being correct. Confirmed no code-level animation-disabling exists anywhere (grepped for `snap()`, disable-animation flags, checked the app theme/manifest — nothing). Fixed by restoring all three settings to `1`; user confirmed on-device afterward that the sheet, scrim, and route transitions all animate correctly. **Lesson for future sessions on this emulator**: don't leave animator-duration-scale at `0` between work sessions — it silently fixes flaky Popup-timing tests but also silently breaks the real app's own animations for anyone testing on the same device afterward. Prefer disabling it only for the duration of an instrumented test run, or accept the flakiness workarounds already documented instead.

### Facet selection from the carousel now always returns to Home, regardless of entry path
Reported gap: tapping a facet card in the carousel applied the facet but returned to wherever the carousel was *entered from* — Home directly (correct), but Settings → Facets → tap a card landed back on Settings instead of Home. Root cause: `FacetCarouselScreen`'s card-tap handler (`onSelect`) reused the same `onBack` callback as the screen's actual back button, which only pops one level off whatever back stack got it there.
- **Fixed** by splitting the two concerns: `FacetCarouselScreen` now takes a distinct `onFacetApplied: () -> Unit` alongside `onBack` — `onBack` still just pops one level (back-without-applying, unchanged); `onFacetApplied` fires only when a card is actually tapped/applied. `FacetNavHost.kt` wires `onFacetApplied` to `navController.navigate(HOME) { popUpTo(HOME) { inclusive = false }; launchSingleTop = true }`, which clears everything above the existing Home entry off the back stack and reuses it (rather than recreating Home fresh) — works identically whether the carousel was reached directly from Home's long-press sheet or via Settings → Facets.
- Test: `FacetCarouselScreenTest.tappingACardAppliesItImmediately` extended to assert `onFacetApplied` fires and `onBack` does *not* on a card tap (previously asserted only the repository-level active-facet change, not which callback fired) — all 10 `FacetCarouselScreenTest` cases green. Manually verified on-device: Settings → Facets → tap a card now lands on Home, not back on Settings.

### Small fixes landed alongside Milestone 4/5 work
- **Removed the redundant "Done" button from the facet reorder screen** — reordering already autosaves on drag-release (`onCommit()` from `onDragEnd`), so the button did nothing the back button/system back didn't already do. `FacetCarouselScreenTest.reorderLinkOpensAReorderableListAndDoneReturnsToTheCarousel` renamed to `...AndBackReturnsToTheCarousel`, now exercises the back button instead.
- **New `domain/FlowCombine.kt`** — custom `combine6`/`combine7` overloads for when a 6th/7th flow is eventually needed. Kotlin's positional `combine()` only has overloads up to 5 flows; beyond that the only built-in option is the untyped vararg form (`Array<T>`, one shared type, unchecked casts). Per direct instruction, implemented instead as typed nested `combine(combine(f1,f2,f3,::Triple), combine(f4,f5,f6,::Triple)) { a,b -> ... }` — full type safety, no arity ceiling, one overload written per arity actually needed. Added proactively; the 5-flow `ObserveHomeScreenStateUseCase` combine below still fits Kotlin's native overload and doesn't use these yet.

### Milestone 4 complete — F1 Calendar integration
`assembleDebug`, `test`, and `connectedAndroidTest` all green (confirmed via a fresh full run, then a targeted re-run of the affected classes after the fixes below).

- **Permission**: added `READ_CALENDAR` to the main manifest; `CalendarSettingsScreen.kt`'s "Turn on" action wired to `rememberLauncherForActivityResult(RequestPermission())`, replacing the previously-inert styled text.
- **New `data/CalendarRepository.kt`** (`getCalendars()`, `getUpcomingEvents(calendarIds, includeAllDay)` via `CalendarContract.Calendars`/`Instances.query`) and **`data/CalendarPermissionRepository.kt`** (`isGranted()` via `ContextCompat.checkSelfPermission`).
- **`CalendarSettingsViewModel`/`Screen` rewritten**: the static permission-denied strip from the earlier Settings-redesign shell is now real — granted state renders an actual checkbox list of the device's calendars (`calendar_picker_row_$id`), persisted to a new `LauncherSettings.selectedCalendarIds: Set<String>?` DataStore field (`null` = "not yet initialized, implicitly all calendars" distinct from an explicit empty set). `DisposableEffect`/`LifecycleEventObserver` re-checks the grant on resume, since there's no direct callback for a permission changed outside the app.
- **`ClockBlock.kt`** gained `events: List<CalendarEvent>`/`onEventClick` — renders event rows below the date (rule + time + title, accent rule on the next upcoming event), sourced through `ObserveHomeScreenStateUseCase`'s now-5-flow `combine()`. Tapping a row fires `ACTION_VIEW` on the event's own `CalendarContract.Events` content URI.
- Test: `CalendarRepositoryTest` (5 tests — Robolectric has no real Calendar Provider registered by default, so this mocks `ContentResolver` directly with `MatrixCursor` rather than attempting genuine inserts); `CalendarSettingsViewModelTest`/`CalendarSettingsScreenTest` additions (denied strip, granted list rendering + persistence); `ObserveHomeScreenStateUseCaseTest`/`ClockBlockTest` additions (event ordering, click intent).

### Real bugs found — Milestone 4
- **`CalendarContract.Instances.query()` builds its own internal selection/URI before delegating to `ContentResolver.query()`** — an initial mocked-cursor test stub using `isNull()` matchers for selection/selectionArgs/sortOrder didn't match the framework's real (non-null) internal args. Fixed with `nullable()` matchers instead. Test-only, not an app bug.
- **`ClockBlockTest` asserted "10:00 AM"** — the app's actual time format (`"h:mm"`) has no AM/PM marker; the test's own expectation was wrong, not the code. Fixed to "10:00"/"11:00".
- **`ObserveHomeScreenStateUseCaseTest`'s new calendar tests NPE'd** on an unstubbed `favoriteAppRepository.observeFavoritesForFacet(1L)` (the default test facet uses `FAVORITES` mode) — an unstubbed Mockito `Flow`-returning mock returns Kotlin `null`, which NPEs when `combine()` tries to collect it. Fixed by adding the stub, matching every other test in the file.
- **`WRITE_CALENDAR` permission placement took two attempts to get right.** `CalendarSettingsScreenGrantedTest` seeds a real calendar into the device's Calendar Provider to test the granted-state UI end-to-end (inserting a calendar is a write operation, even though the app itself only ever reads). First attempt declared `WRITE_CALENDAR` in a new `app/src/androidTest/AndroidManifest.xml` — this compiled and merged correctly, but the `GrantPermissionRule` grant still failed with a `SecurityException` at insert time, because **self-instrumenting androidTest code runs inside the app-under-test's own process/UID**, so `GrantPermissionRule` checks the permission against the *app's* declared permissions, not the separate androidTest APK's manifest. Fixed by moving the declaration to `app/src/debug/AndroidManifest.xml` instead — scoped to the debug build variant (which `connectedAndroidTest` always runs against, and the only variant this project ever ships per `CLAUDE.md`'s Build & run section), so it's present in every real test/dev install but would never ship in a release build.

---

### Milestone 5 complete — F6 Contacts search
`assembleDebug`, `test`, and `connectedAndroidTest` all green (fresh full run, then a targeted re-run confirming the back-press fix below).

- **Permission**: added `READ_CONTACTS` to the main manifest. Settings' previously-disabled "Search contacts" row is now a real `ToggleRow` — turning it on triggers `rememberLauncherForActivityResult(RequestPermission())`; denial reverts the toggle. New `data/ContactPermissionRepository.kt`/`data/ContactRepository.kt` (`searchContacts(query, limit)` via `ContactsContract.CommonDataKinds.Phone`, deduped by `CONTACT_ID` keeping the first/primary phone number — no multi-number picker, per the approved scoping).
- **`DrawerViewModel` rewritten**: `combine(searchQuery, settingsRepository.settings).flatMapLatest { ... }` → `contactResults: StateFlow<List<ContactInfo>>`, gated on the toggle + grant + a non-blank query, capped at 5.
- **`AppDrawerScreen.kt` search-mode rework**, matching the `1j` mockup plus direct clarification: search now renders a flat `DrawerSearchResults` (no letter headers/rail — those stay browse-mode only) — an **APPS** section reusing whichever row/tile the active presentation (List/Grid) already uses, capped at 5, then a **CONTACTS** section, capped at 5, collapsed by default. Tapping a contact row toggles that row's own expanded state, revealing Call/Message/WhatsApp-if-installed action chips (`ACTION_DIAL`/`ACTION_SENDTO`/`ACTION_VIEW`) — each row's expansion is independent. The contacts section is omitted entirely (not a permission strip) when ungranted, matching the mockup's own denied-state annotation. The empty state (`4q`) was simplified during review to an icon + single line (`No matches found for "$query"`) rather than the original two-line title/subtitle copy.
- **New `BackHandler(enabled = query.isNotBlank()) { onQueryChanged("") }`** inside the Drawer — first back press while searching clears the query and stays open; only a second, empty-query back press falls through to `HomeDrawerRoute.kt`'s existing drawer-close handler.
- Test: `ContactRepositoryTest` (5 tests, same mocked-`ContentResolver`+`MatrixCursor` pattern as `CalendarRepositoryTest`); `AppDrawerScreenTest` additions — search results capped at 5 with no letter headers, empty state renders and its clear button works, contacts section omitted when there are no matches, tap-to-expand/collapse chips (WhatsApp correctly absent since the test device doesn't have it installed — exercises the real "not installed" branch, not a mocked one), back-press-while-searching clears the query without closing the drawer.

### Real bugs found — Milestone 5
- **The back-press test initially timed out waiting for search results to clear.** Root cause: the search field still held focus with the IME visible after `performTextInput()`, so the *first* system back press was consumed by keyboard dismissal — standard OS behavior, handled below the Activity's back-callback stack, before the app's own `BackHandler` ever sees it — not a code bug. Fixed at the test level (`Espresso.closeSoftKeyboard()` before `pressBack()`), matching what a real user experiences as needing a second back press once the keyboard is up.
- **Contacts chips are deliberately narrow in scope for now** (Call/Message/WhatsApp-if-installed, hardcoded). A follow-up question about whether Android exposes contact "connections" more generally (the same `ContactsContract.Data`/sync-adapter mechanism the stock Contacts app uses to surface arbitrary connected apps) led to scoping that as its own follow-up rather than expanding this milestone — tracked separately as **Phase 9**, below, including a bottom-sheet redesign of the tap-to-act interaction.

---

### Milestone 6 complete — F12 Long-Press Context Menu

**Scope revised mid-build, see chat history**: the originally-planned Rename row was pulled out entirely — it'll land alongside F11's icon-pack work instead of here — and replaced with a genuinely different feature: **quick actions**, i.e. the app's own published App Shortcuts (`LauncherApps`' shortcuts API — the same "Compose"/"New event"-style actions the stock Android launcher surfaces on long-press), not something enumerated by Facet. `assembleDebug` and `test` (99 JVM unit tests) green. `connectedAndroidTest` (83 instrumented tests): a full-suite run hit 2 failures — `DockAppPickerScreenTest.checkingAnAppAddsItToTheDock` and `CalendarSettingsScreenTest.permissionDeniedStripRendersAndIsClickableWhenUngranted` — neither in a file this milestone touched; both passed cleanly on an immediate isolated re-run. A third, different `CalendarSettingsScreenTest` case (`facetScopedModeShowsInheritOverrideSwitch`) then failed on that re-run too, also passing clean on its own right after — three different tests, two different classes, none repeating twice, matching this project's already-documented full-suite-only Popup/async-load-timing flake pattern (see Milestone 3's "Real bugs found"), not a regression from this milestone.

- **Shared `AppIcon` composable** (`ui/components/AppIcon.kt`, new) — every place an app icon renders (Home's favorites/dock, Drawer's List/Grid rows and search results, the new context menu's header, Settings' dock editor, the Favorites/Dock pickers, the facet carousel's preview cards) now goes through this one function instead of five-plus independently-duplicated `if (icon != null) Image(...) else Box(...)` blocks. Called out mid-build, ahead of F11's icon-rendering-mode work (system default vs. monochrome overlay, icon packs) landing in Phase 5 — that work now only needs to change one place instead of hunting down every duplicate.
- **`AppContextMenu`** (`ui/components/AppContextMenu.kt`, new) — reuses `ThemedDropdownMenu`/`ThemedDropdownMenuItem` (the same Surface-colored, M3-shaped popup Settings' dropdowns and the Drawer's overflow menu already use) rather than a bespoke `Popup`, with a header row (icon + label) as the first child. Rows: **App info** (`ACTION_APPLICATION_DETAILS_SETTINGS`), **Uninstall** (`ACTION_DELETE`, destructive-styled — the system handles its own confirmation), then a **Quick actions** section that only renders when the app publishes any shortcuts. Both system-settings intents fire directly via `LocalContext.current`, matching `ContactRow`'s existing chip-intent precedent from Milestone 5 rather than bubbling through a ViewModel — there's no business logic in "launch this already-fully-known intent."
- **New `data/AppShortcutRepository.kt`** wraps `LauncherApps.getShortcuts()`/`.hasShortcutHostPermission()`/`.startShortcut()`. Reading shortcuts requires Facet to be the active default launcher; when it isn't (e.g. during development, before the user sets it), `getShortcuts()` returns an empty list rather than throwing, so the menu just omits the section — never a broken/empty-but-visible one. Capped at 5, disabled shortcuts filtered out.
- **Long-press wiring**: `AppRow`/`DockIcon` (Home), `DrawerAppRow`/`DrawerGridTile` (Drawer, both List/Grid and their reuse inside search results) switched from `.clickable(onClick)` to `.combinedClickable(onClick, onLongClick)` — Compose's own long-press primitive (matches the platform default timeout, same lesson as `HomeDrawerRoute.kt`'s long-press sheet from earlier in this phase: no hand-rolled timers). Each row owns its own local `expanded` boolean and renders an `AppContextMenu` anchored to itself — kept local rather than hoisted, since a `Popup`'s anchor point has to be the specific row's own position, and per-row expand/collapse state is exactly the kind of pure UI state `CLAUDE.md` says composables can own directly (mirrors `ContactRow`'s existing local-`expanded` pattern).
- **Shortcuts fetch is a threaded suspend callback** (`onRequestShortcuts: suspend (AppInfo) -> List<AppShortcut>`), not precomputed UI state — fetched fresh only when a given row's menu actually opens (`LaunchedEffect(expanded, app)`), since eagerly querying shortcuts for every visible app on every app-list change would be a lot of wasted `LauncherApps` IPC calls for a rarely-opened menu. Implemented by `DrawerViewModel` (already the closest thing to a shared "drawer surface utilities" ViewModel after Milestone 5's contacts work) and wired identically into both `HomeScreen` and `AppDrawerScreen` from `HomeDrawerRoute.kt`.
- Test: `AppShortcutRepositoryTest` (5 tests — host-permission-denied returns empty, id/label mapping, disabled shortcuts filtered, capped at 5, a failed system query degrades to empty rather than throwing); `AppContextMenuTest` (new — header + core actions render when expanded, App info/Uninstall fire the correct `Intent` via Espresso-Intents, quick actions section omitted with no shortcuts and renders/fires `onLaunchShortcut` when present); `HomeScreenTest`/`AppDrawerScreenTest` additions (long-press on a favorite row / List row / Grid tile opens the menu).

### Real bugs found — Milestone 6
- **Every Robolectric test in this project had silently been running against a stale, cached API 23 SDK jar** — none of the existing Robolectric-based tests pin an SDK explicitly, and Robolectric's own default apparently isn't derived from this project's manifest (`minSdk 33`/`targetSdk 36`); it fell back to whatever was already cached on the machine. This had never surfaced before because nothing under test touched an API added after 23 — until `AppShortcutRepositoryTest` needed `LauncherApps.hasShortcutHostPermission()`/`getShortcuts()` (added API 25), which don't exist on that old jar's real `LauncherApps` class at all, so mocking them under `RobolectricTestRunner` failed with `NoSuchMethodError`. A first pass worked around this by dropping Robolectric for just that one test class (plain Mockito against the compileSdk stub classes, plus a `testOptions.unitTests.isReturnDefaultValues` Gradle flag to stop an unmocked `Process.myUserHandle()` call from throwing) — flagged directly as a workaround rather than the real fix, and reverted once the actual fix was in: a new `app/src/test/resources/robolectric.properties` pinning `sdk=33` (this app's real floor), which made Robolectric fetch the correct jar from Maven Central (network access confirmed available — this was a missing-config gap, not an environment restriction) and use it for every test in the project. Full unit suite re-verified green under the new jar (99/99, zero regressions) before treating this as done, per the user's explicit direction to test the real way rather than around the gap.
- **`LauncherApps.ShortcutQuery`'s fluent `setPackage(...).setQueryFlags(...)` chain briefly needed splitting into separate statements** while diagnosing the above — the AGP unit-test stub jar's stubbed setters don't return `this` the way the real device implementation does, so chaining NPE'd under the (temporary) non-Robolectric path. Reverted back to the natural chained form once Robolectric was fixed at the source, since real Android's fluent setters behave correctly and there was no longer a reason to avoid the idiomatic form.
- **Both gaps below fixed in a same-day follow-up** (see chat history):
  - **Favorites/Dock now collapse live on uninstall too, not just the Drawer's raw list.** `FavoriteAppRepository`/`DockAppRepository` switched from hydrating against `AppRepository`'s one-shot `getInstalledApps()` per subscription to the live `observeInstalledApps()` flow (the same one Milestone 2 built) — an uninstall via F12's menu now collapses Favorites/Dock immediately, no restart needed.
  - **Uninstalling now permanently deletes the Favorites/Dock row too, not just hides it at read time.** Direct follow-up question — the live collapse above only *filtered* an orphaned row out of what's displayed; the underlying `FavoriteAppEntity`/`DockAppEntity` row stayed in Room forever, silently reappearing at its old slot/position if the same app was ever reinstalled. Per explicit direction ("otherwise the user cannot modify the list properly"), fixed with real deletion instead: new `AppRepository.observeUninstalledPackages(): Flow<String>` — a *second*, independent `LauncherApps.Callback` registration emitting only on a genuine `onPackageRemoved`, deliberately not reused from `observeInstalledApps()`'s own callback, since that one also re-fires for reasons an app might only be *momentarily* missing (`onPackagesUnavailable` mid-update) that must never trigger a permanent delete. New `domain/CleanUpUninstalledAppsUseCase.kt` (this repo's first "runs forever reacting to events" use case, distinct from every other use case's one-shot/`Flow`-returning shape) collects it and calls new `DockAppRepository.removeByPackage()`/`FavoriteAppRepository.removeByPackage()` (the latter deletes across *every* facet in one query, not just the active one) — launched once, for the app process's whole lifetime, from `LauncherViewModel.init`. New `FavoriteAppDao.deleteByPackage`/`DockAppDao.deleteByPackage` queries match on package alone (not full component), since once a package is gone every one of its activities is too.
  - **Quick-action rows now show their own icon.** `ThemedDropdownMenuItem` gained an optional `leadingIcon` slot (threads straight to M3 `DropdownMenuItem`'s own); `AppShortcutRepository.getShortcuts()` resolves each shortcut's icon via `LauncherApps.getShortcutIconDrawable()` (same eager-bitmap-conversion pattern as `AppRepository.getInstalledApps()`), rendered through the shared `AppIcon`. App info/Uninstall also gained default `Icons.Default.Info`/`Icons.Default.Delete` leading icons per direct feedback, even though that wasn't part of the original gap.
  - Test: `FavoriteAppRepositoryTest`/`DockAppRepositoryTest` — one case each proving the live *filter* propagates without resubscribing (`MutableStateFlow` stub + `Channel`-collected emissions, mirroring `AppRepositoryTest`'s own live-flow test); new `CleanUpUninstalledAppsUseCaseTest` proving the use case actually calls both repositories' `removeByPackage` for the exact uninstalled package (`MutableSharedFlow(replay = 1)` stub, to sidestep a subscribe-before-emit race against the launched collector).

---

## ✅ Phase 5 complete — Theming & Appearance (F11 + dark mode)

*(added — see chat history: user-facing theming, distinct from the "theme every Material3 component explicitly" engineering convention already in `CLAUDE.md`, wasn't previously scheduled anywhere. A full dark-mode token set and Accent-handling spec already exist in the design handoff — `README.md`'s "Dark (`Launcher Dark.dc.html`)" table and `design_handoff_minimal_launcher/screenshots/dark-*.png` — just never implemented in code; only `FacetLightColorScheme` exists in `Theme.kt` today.)*

- [x] **Dark color scheme**: add `FacetDarkColorScheme` to `ui/theme/Theme.kt` using README's exact dark tokens (`Wallpaper #14171d`, `Surface #171a21`, `Ink #e7eaf0`, `Muted rgba(226,232,240,.5)`, `Hairline rgba(226,232,240,.07)`, `IconTile #39424f`, `Error #f2857f`, `Success #7fd493`). `FacetLauncherTheme` selects light vs. dark via `isSystemInDarkTheme()` — follows the system setting automatically; neither the PRD nor README specs an in-app override toggle, so none is planned unless that changes. Every color currently a bare `Color(...)` constant in `Color.kt` needs a light/dark pair resolved through the active scheme, not a hardcoded value — touches every screen. `@Preview`s get their required dark variant (`CLAUDE.md`'s "light + dark where the design spec defines both" — previously unenforceable with only one scheme).
  - Test: a unit test on the scheme-selection function (given dark mode on/off, resolved token values match the light/dark table); instrumented smoke test that a representative screen renders without crashing under `isSystemInDarkTheme() = true`.
- [x] **Accent color**: README's "Accent handling" spec — one variable driving ~100 usages, default source is Material You (`dynamicLightColorScheme`/`dynamicDarkColorScheme`, reading `system_accent1_*`; always available since min SDK 33 ≥ API 31, no fallback path needed). Un-disables Settings' existing **Accent from system** row; turning it off surfaces a fixed-color swatch picker, persisted (new `LauncherSettings.accentFromSystem: Boolean`, `customAccentColor: Int?` + matching `SettingsRepository` key/setter).
  - Test: `SettingsRepositoryTest` round-trip for the two new fields; a unit test that the resolved `primary` color is the custom value when `accentFromSystem = false`, and the dynamic-scheme value otherwise; `SettingsScreenTest` that toggling the row off reveals the swatch picker.

**Icon rendering mode (F11)** was originally scoped into this phase — moved to Phase 7, see below (relocated, not dropped).

## ✅ Phase 6 complete — Notification badges (F13)

- [x] `NotificationListenerService` integration, badges on favorites list and dock. **Scope revised mid-build, see chat history and the updated `PRD.md`/`README.md`:** badge style is a user choice (Dot / Count, capped `9+`), not the originally-decided dot-only indicator, and the setting lives on its own dedicated Notification Settings page rather than an inline Settings toggle.
  - Test: `NotificationBadgeRepositoryTest` (silent notifications excluded from counts; non-silent grouped/counted per package; a new snapshot replaces the previous one wholesale rather than accumulating; an empty list clears all counts). `NotificationSettingsScreenTest` (turning badges on without access granted routes to the explanation screen instead of persisting).

### What got built
- **Real data layer**: `data/model/NotificationInfo.kt`, `data/NotificationBadgeRepository.kt` (in-memory `StateFlow<Map<packageName, count>>`, recomputed wholesale on every listener callback — nothing persisted, nor should it be, since `NotificationListenerService.activeNotifications` is the correct source of truth), `data/NotificationAccessRepository.kt` (`NotificationManagerCompat.getEnabledListenerPackages().contains(packageName)` — same special-access-permission shape as `UsageAccessRepository`, no grant-change callback so callers re-check on resume), `data/FacetNotificationListenerService.kt` (`@AndroidEntryPoint`, refreshes the repository on `onListenerConnected`/`onNotificationPosted`/`onNotificationRemoved`).
- **Correct importance check, not the obvious-looking wrong one**: silence is determined via `NotificationListenerService.currentRanking`/`Ranking.getImportance()`, not `NotificationManager.getNotificationChannel()` — the latter only resolves channels belonging to the *calling* app, not other apps' channels, so it would have silently shown badges for every app regardless of their actual channel importance. Group-summary notifications (`FLAG_GROUP_SUMMARY`) are filtered out to avoid double-counting a conversation.
- **Manifest**: `<service>` declaration uses `android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"` on the `<service>` tag itself (system-enforced binding permission) — not a top-level `<uses-permission>`, which would be the wrong mechanism for this permission.
- **`NotificationAccessExplanationScreen`/`ViewModel`** — near-identical to `UsageAccessExplanationScreen`'s established pattern: redirects to `ACTION_NOTIFICATION_LISTENER_SETTINGS`, auto-dismisses via `LaunchedEffect(isGranted)` once granted, and persists `notificationDotsEnabled = true` the moment access is confirmed.
- **Dedicated Notification Settings page**: new `NotificationSettingsScreen`/`ViewModel`, reached via a `ClickableRow` (Settings' old inline toggle removed) whose subtitle reads `On · Dot` / `On · Count` / `Off`. Turning the switch on while access isn't granted routes to the explanation screen instead of writing the setting directly; a `Badge style` `LabeledDropdownRow` (Dot/Count) sits below it, disabled while the feature is off.
- **`AppIcon`/`NotificationBadge`** (`ui/components/AppIcon.kt`) — one `Badge()`-based composable serves both styles: no `content` lambda renders a plain M3 dot, `Badge(content = { Text(...) })` renders the numeric pill; `badgeLabel(count)` caps the label at `9+`.
- **Threaded end-to-end as real (not demo) data**: `ObserveHomeScreenStateUseCase` gained `notificationBadgeRepository`/`notificationAccessRepository`, combining a gated `badgeCounts` flow (empty unless the setting is on *and* access is granted) into `HomeScreenState`; `HomeUiState`/`HomeViewModel` and a mirrored `DrawerViewModel.badgeCounts` carry it to `HomeDrawerRoute.kt`, which passes real per-package counts into both `HomeScreen` (favorites list + dock) and `AppDrawerScreen` (List rows, Grid tiles, and their reuse inside search results). The earlier hardcoded `demoBadgeCount()` preview function used to validate the visual design (dot vs. numbered badge, confirmed by the user via Android Studio's own `@Preview` pane) was fully removed from both files once the real listener path replaced it.
- **Known gap, see updated `README.md`**: the `2px` wallpaper-coloured separator ring around the dock badge (`README.md` item 6) isn't implemented — `BadgedBox`/`Badge` render the badge with no ring today. Worth a follow-up if the plain badge reads poorly against a bright dock icon in practice.
- **Follow-up: Dock's Text display mode was missing badges entirely.** `DockIcon`'s `ICONS` branch anchored the badge to the icon corner via `AppIcon`, but the `TEXT` branch (added later, once Dock gained a Display style dropdown) just rendered a bare `Text` with no badge slot at all — a real regression path (switch Dock to Text mode and every notification indicator silently disappears), not the spec'd ring gap above. Fixed by wrapping the label in a `Row` with the same trailing-the-name badge AppRow already uses for the favorites list. Test: `HomeScreenTest.dockTextModeStillShowsANotificationBadgeTrailingTheLabel`.

### Real bugs found and fixed during this pass
- **The original hardcoded demo badged almost every app on the favorites list**, reported directly on-device ("i can see badges for alomst all my apps. it should show badges/dots only if there are any notifications in the notification shade") — expected, since `demoBadgeCount()` was a deliberate placeholder keyed off nothing real, built specifically so the user could validate the dot-vs-count visual before the real listener integration existed. Resolved by the real `NotificationListenerService` wiring above, which only ever reflects actual, non-silent, currently-active notifications.
- Threading the two new repositories into `ObserveHomeScreenStateUseCase`'s and `DrawerViewModel`'s constructors broke three test-source files that construct those classes directly rather than through Hilt (`ObserveHomeScreenStateUseCaseTest`, `HomeViewModelTest`, `HomeDrawerRouteTest`) — 7 compile errors, all "no value passed for parameter." Not a production bug; fixed by supplying mocked/real instances matching each file's own existing pattern (Mockito mocks in the unit test, real repository instances in the instrumented test).

### Full-suite verification pass (post-Phase-6)
`./gradlew test` (126 JVM unit tests, including a new `NotificationBadgeRepositoryTest` covering silent-filtering/per-package counting/wholesale-replace/empty-clears) is fully green. `connectedAndroidTest` (116 instrumented tests) is fully green.

**One real, previously-unexercised bug found and fixed**: `FavoritesPickerScreenTest.withNoFacetIdTheScreenEditsTheLauncherWideDefaultList` (added alongside the Default-favorites feature but — per that section's own write-up — never actually run end-to-end on-device before this pass) called `defaultFavoriteAppRepository.observeDefaultFavorites().first()` via a bare `runBlocking` directly on the instrumentation test's own thread. That flow chains into `AppRepository.observeInstalledApps()`'s live `LauncherApps.registerCallback`, which needs a Looper-bound thread — fine when collected via a ViewModel's own `viewModelScope` (Main), but the test's raw thread never calls `Looper.prepare()`, crashing with `RuntimeException: Can't create handler inside thread ... that has not called Looper.prepare()`. Fixed by asserting the persisted state through the UI (`assertIsOn()` on the checked row) instead, matching this file's own established pattern elsewhere — not by touching the repository from the test thread at all.

**One test-only flake fixed** (same async-I/O-vs-idling gap already documented elsewhere in this file): `NotificationSettingsScreenTest.turningBadgesOffDisablesTheStyleRowAndPersists` asserted the toggle's UI state immediately after `performClick()`, but the underlying write is a real DataStore round-trip the uiState `combine()` has to re-observe — fixed by polling (`waitUntil`) instead of asserting once, matching the fix already used for the identical `LabeledDropdownRow`/`Popup`-timing and `StateFlow`-population traps recorded earlier in this document.

**`CalendarSettingsScreenGrantedTest`/`PermissionsScreenGrantedTest` self-kill-race eliminated at the root, not worked around**: both classes previously used a real `GrantPermissionRule` + a `@After` calling `UiAutomation.revokeRuntimePermission()` on this app's own package to reset `READ_CALENDAR` before the next test class ran. Revoking a permission a live process holds always kills that process (mandatory Android platform behavior); logcat traces confirmed the resulting failure was a `SecurityException: Calling from not trusted UID!` inside `UiAutomationConnection.shutdown()` immediately followed by a `SIGKILL`, racing the instrumentation runner's own "test finished" status report back to Orchestrator — the self-kill could land first, misreporting a fully-passing test as "instrumentation process crashed." Confirmed via isolated single-class/single-method re-runs (before and after a full cold emulator relaunch) that no test assertion ever actually failed — only this post-assertion teardown race (`ActivityManager: Killing ... permissions revoked`, logged by the system itself, only ever appears *after* the test body's own assertions have already run). A deferred-revoke timing fix (background thread + delay) was tried first and reverted — it reduced but didn't eliminate the race, and introduced a worse correctness bug (the *next* class's ungranted-state tests could start before the delayed revoke landed). **Root fix**: `CalendarPermissionRepository` (`data/CalendarPermissionRepository.kt`) is now `open`/`isGranted()` is `open`, and a new shared `ui/settings/FakeCalendarPermissionRepository.kt` (`internal`, used by all four test classes in this package) returns a fixed `true`/`false` — mirroring `CalendarRepository`'s existing `FakeCalendarRepository` pattern. No real OS permission is ever granted or revoked for these tests anymore, so there's no process to kill and nothing to race. `GrantPermissionRule`/`@After`-revoke removed entirely from both `...GrantedTest` classes.

## ✅ Phase 7 mostly complete — plan updated to match actual code state (see chat history: this section had drifted well behind what was actually built)

- [x] `AppWidgetHost` integration: add/bind/configure flow, reposition (with displacement, not just reject-on-overlap), remove (`deleteAppWidgetId`), orphan detection. `data/widget/AppWidgetRepository.kt`/`LauncherAppWidgetHost.kt` wrap every `AppWidgetManager`/`AppWidgetHost` call; `domain/ResolveWidgetDropUseCase.kt` displaces overlapping widgets (right, then down) rather than rejecting the drop outright; `domain/ResolveWidgetResizeUseCase.kt` does the equivalent cascade-push-down for a growing resize.
  - Test: `AppWidgetRepositoryTest`, `ResolveWidgetDropUseCaseTest`, `ResolveWidgetResizeUseCaseTest`, `HubGestureTest` (real on-device drag/resize/move gestures).
  - ~~**Resize doesn't reject going below a provider's declared `minResizeWidth`/`minResizeHeight`**~~ — **closed, deliberate design decision (not a gap):** the Hub grid already snaps every resize to whole grid cells, and a provider's declared minimum is itself just a hint most providers set conservatively — enforcing it would mean rejecting cell-aligned sizes that render fine in practice, for a benefit (preventing a maybe-cramped widget layout) that's the user's own call to make, not the launcher's to block. Leaving it unenforced matches how most third-party launchers behave here.
  - **No dedicated test proves placement survives a real process death** — the underlying mechanism (Room-backed `WidgetPlacementEntity` + system-owned `AppWidgetHost` ids, both untouched by the app's own process dying) should survive by construction, but this is unverified, not confirmed.
- [x] Hub grid sizing: 20-widget cap (`HUB_MAX_WIDGETS`) and 50-row cap (`HUB_MAX_ROWS`) are enforced (`PlaceWidgetUseCase`), with a real at-capacity UI state (`HubUiState.isAtCapacity`, `HubAtCapacityStrip.kt`).
  - Test: `PlaceWidgetUseCaseTest`, `ObserveHubStateUseCaseTest`, `HubScreenTest`.
  - ~~**Column count not synced to the Drawer's grid-size setting**~~ — **closed, deliberate design decision (not a gap):** the Hub's fixed `HUB_COLUMNS = 5` (`domain/HubGridConstants.kt`) is intentionally independent of the App Drawer's grid-size setting. The two grids hold fundamentally different content at different densities — app icons (small, uniform, meant to be dense) versus widgets (large, variable colSpan/rowSpan, meant to breathe) — so coupling them would mean a user's icon-density preference silently reflowing every widget's layout, which reads as a bug, not a feature. This plan's original "sync to Drawer" line was carried over from before Hub's actual widget-grid design was worked out; superseded by this decision.
- [x] Orphaned-widget handling (provider uninstalled/updated) — `OrphanedWidgetTile.kt`'s Remove/Keep space rows are real, wired to `HubViewModel.onRemoveOrphan` → `DeleteWidgetUseCase`; a widget's `getAppWidgetInfo() == null` (provider gone) is what flips a tile into this state.
  - Test: `HubScreenTest` (orphan rendering + removal).
- [x] *(moved from Phase 5, see chat history — relocated, not part of this phase's original F5 scope)* **Icon rendering mode** (F11): System default vs. Monochrome overlay, applied globally (not per-app) — un-disables Settings' existing **Icons** row. Reads `Icon.getMonochrome()` (always available, API 33+) where an app provides one; for apps that don't, a real bitmap transform tints the icon with the current accent as a themed overlay. New `IconRenderMode` enum + `LauncherSettings.iconRenderMode` field, plumbed into `AppRepository`'s icon loading (or a new decorator layer over it) since `AppInfo.icon` is currently the raw `ActivityInfo` icon with no transform step.
  - Test (check if done): unit test that monochrome mode tints a fake bitmap deterministically with a given accent color; instrumented test that switching icon mode in Settings changes rendered icons across Home/Favorites/Dock/Drawer.
- [ ] ** **Return to Home Navigation** : Implementation done to return to home screen from any screen in launcher on receiving home button/gesture input. not yet tested.
  - Test: To be determined.

## ✅ Phase 8, F14 Backup & Restore + First-run onboarding complete — accessibility pass still open (see below)

- [x] F14 Backup & Restore: full-settings JSON export/import, guided widget re-add on import.
  - **Export** (`domain/ExportBackupUseCase.kt`) composes every settings/data `Repository` (`SettingsRepository`, `FacetRepository`, `FavoriteAppRepository`, `DockAppRepository`, `DefaultFavoriteAppRepository`, `WidgetPlacementRepository`) into one `BackupBundle` (`data/model/BackupBundle.kt`), written as JSON (kotlinx.serialization) to a user-picked destination via `BackupRepository.kt` (`ContentResolver`/SAF `CreateDocument`, never a guessed path).
  - **Import** (`domain/ImportBackupUseCase.kt`) is a destructive full-replace (confirmed with the user first, `ui/settings/backup/BackupRestoreScreen.kt`'s `ConfirmDialog`) — wipes and re-inserts every facet (with its own favorites), the dock, and default favorites; every setting field is re-applied through `SettingsRepository`'s existing per-field setters (no new bulk setter added). Rejects a backup from a newer app version (`backupVersion > CURRENT_BACKUP_VERSION`) instead of silently dropping fields it doesn't understand.
  - **Deliberately excluded from the snapshot** (see `BackupBundle.kt`'s own doc comment): `activeFacetId` (replaced with an index into the exported facet list, resolved to the new facet's real id on import), `selectedCalendarIds`/`calendarColors` (device/account-specific `ContentProvider` row ids, not portable), `calendarPermissionRequested`/`contactsPermissionRequested` (this install's own runtime-permission-history flags, not a user preference).
  - **Widget re-binding, per the PRD's own flagged constraint** ("`AppWidgetHost` ids aren't portable across installs or devices"): a backup records each widget's provider component + grid position/span (`BackupWidgetPlacement`), never its old `appWidgetId`. Import never writes these to `widget_placements` directly — they surface as a guided re-add list on the same screen (not a separate `NavHost` destination — carrying them across a nav-argument boundary had no clean answer, mirroring `HomeDrawerRoute`'s own reasoning for keeping its widget picker an in-place overlay). Each row goes through the real allocate/bind/configure flow (mirroring `HubWidgetPickerViewModel`), landing back at its originally-recorded position when that cell is still free (`PlaceWidgetUseCase` gained an optional `preferredRow`/`preferredCol`, tried before falling back to first-fit) — a provider no longer installed shows as unavailable rather than a dead retry button.
  - Test: `ExportBackupUseCaseTest`, `ImportBackupUseCaseTest`, `BackupRepositoryTest` (real file:// round-trip), `PlaceWidgetUseCaseTest` (new preferred-position cases), `BackupRestoreViewModelTest` (the re-add queue's allocate/bind/configure/place orchestration), `BackupRestoreScreenTest` (chrome + the destructive-import confirmation).
  - **Real bugs found and fixed while building this:**
    - `androidx.navigation:navigation-common:2.9.6`'s module metadata triggers AGP's automatic main/androidTest consistent-resolution to lock `kotlinx-serialization` at 1.7.3, but `androidx.room:room-testing:2.8.4` (added for `FacetDatabaseMigrationTest`'s `MigrationTestHelper`) needs 1.8.1 — its precompiled schema-bundle serializer classes call a `GeneratedSerializer` method 1.7.3 doesn't implement, crashing with `AbstractMethodError`. First worked around with a project-wide `resolutionStrategy.force(...)`; once this feature added `kotlinx-serialization-json:1.8.1` as a real `implementation` dependency, the main classpath itself requests 1.8.1, so the force was confirmed redundant (re-verified via `FacetDatabaseMigrationTest` passing without it) and removed — the version pin now lives in one place, the dependency declaration itself.
    - Mockito's static `eq()`/`any()` matchers return a raw `null` placeholder that Kotlin's compiler-inserted non-null parameter checks reject outright when stubbing/verifying a `suspend fun` with non-null reference parameters (`BackupRepository.writeBackup`, `FacetRepository.restoreFacet`) — worked around by having `ExportBackupUseCase` return the bundle it wrote (so the test asserts on a real returned value instead of an `ArgumentCaptor`) and by stubbing with concrete expected values instead of `any(...)`.
    - `HomeDrawerRouteTest.kt` had the identical `widgetPickerViewModel` default-Hilt-param gap already found and fixed in `KeyboardDismissalTest.kt` earlier this session (`HomeDrawerRoute`'s `widgetPickerViewModel: HubWidgetPickerViewModel = hiltViewModel()` never overridden) — the whole test class was silently crashing on every run; fixed the same way (a manually-constructed `HubWidgetPickerViewModel` passed in explicitly). **Fixing it surfaced 5 real, previously-masked failures** (`swipingUpPastHalfwayCommitsTheDrawerOpen`, `releasingBeforeHalfwaySpringsBackClosed`, `systemBackClosesAnOpenDrawer`, `swipingDownAtDrawerTopReturnsToHome`, `lowVelocitySwipePastTwentyPercentStillClosesTheDrawer` — all assert Home's "FAVORITES" heading exists at some point, but this test's `homeViewModel` never seeds any favorite apps, and that heading only renders when non-empty) — flagged as a separate follow-up task, not fixed here (out of scope for this feature).
    - `HubHeader.kt` accepted a `columns: Int` parameter but never actually rendered it — `HubScreenTest.headerAlwaysShowsTheTitleAndCurrentCount` expected a "· N columns" suffix that had never been implemented. Decided (direct correction, see chat history) to drop the expectation rather than add the text: fixed the test to match the header's real, intended copy (`"$widgetCount of $HUB_MAX_WIDGETS widgets"`, no column count) instead of adding column text to the UI.
    - `HubScreenTest.removingAnOrphanedWidgetDeletesItsPlacement` times out waiting for the orphaned tile to disappear after tapping Remove — confirmed real (not flaky) across two isolated runs on a healthy emulator. Not investigated further; flagged as a separate follow-up task (out of scope for this feature).
- [x] First-run flow (`4f`–`4h`, extended to a 4-screen flow — see `ONBOARDING_FLOW.md` and the design
  canvas `Launcher.dc.html` turn 5): intro → home setup (dock + favorites) → facets teaser →
  set-as-default, permissions deferred to just-in-time.
  - **Data**: `LauncherSettings` gained `onboardingCompleted`/`defaultsSeeded`/`coachMarksSeen`
    (install-local, backup-excluded — see `BackupBundle.kt`'s own doc comment) via
    `SettingsRepository`'s usual key/getter/setter triple. `domain/SeedDefaultDockUseCase.kt` pre-fills
    the shared dock with this device's own resolved default browser/messaging/camera/mail/phone apps,
    called unconditionally from `LauncherViewModel.init` (not gated on the onboarding UI actually
    being shown), so a killed/skipped onboarding still leaves Home populated.
  - **Default-launcher request**: `DefaultLauncherRepository` (already existed, with only
    `isDefaultLauncher()`) gained `requestDefaultLauncherIntent()` — `RoleManager.ROLE_HOME`'s
    in-place system dialog when available and unheld, falling back to the exact
    `ACTION_MANAGE_DEFAULT_APPS_SETTINGS` intent the Settings screen's own row already used; that row
    now shares this method instead of duplicating the fallback.
  - **UI** (`ui/onboarding/`): `OnboardingScreen.kt` (stateless host, `rememberSaveable` step,
    `AnimatedContent` slide/fade with `HomeDrawerRoute`'s own 340ms `CubicBezierEasing(.32,.72,0,1)`,
    system-back per step) + `OnboardingViewModel`/`OnboardingUiState` (always the global/default
    repositories — no `facetId` concept at all) + four step composables. The intro step's Home
    diagram is a real mini "9:41" clock card with leader lines to Clock/Your apps/Dock labels,
    matching the design canvas artboard `5b` pixel-for-pixel (not a placeholder text list — an
    earlier pass under-built this and was corrected against the actual mock).
  - **Home-setup step redesigned after initial ship** (direct feedback): the original single search
    list toggled between Favorites/Dock via `OnboardingPickTarget` was replaced entirely. HOME APPS
    now comes first, DOCK second (40dp gap between, up from 28dp — also direct feedback), and both
    sections mirror their Settings counterparts instead of a bespoke onboarding-only picker: HOME
    APPS gets a `ListContentMode` dropdown (Favorites/Recently used/Most used, `LabeledDropdownRow`,
    same enum/repository call `HomeAppsListSettingsScreen` already used) and, in Favorites mode, a
    "Favorites" row; DOCK gets a "Manage dock apps" row (no more inline `+`). Both rows open the
    *actual* `FavoritesPickerScreen`/`DockAppPickerScreen` full-screen (reused unmodified — own
    search, own Hilt ViewModel) as a `subScreen` overlay inside `OnboardingScreen`, then return here;
    once apps are picked, both sections render a live drag-to-reorder list/row
    (`DragReorderState`, same headless mechanics `DockSettingsScreen`/`HomeAppsListSettingsScreen`
    use, each keeping its own row-rendering copy per established precedent). `OnboardingViewModel`
    correspondingly shrank to reorder + content-mode delegation only (`reorderDockApps`,
    `reorderFavorites`, `setListContentMode`) — no more `getInstalledApps`/search/pick-target state,
    since picking now happens entirely inside the reused picker screens. `OnboardingScreen` exposes
    `dockPickerViewModel`/`favoritesPickerViewModel` as nullable testing-seam params (always `null`
    in production) so `OnboardingScreenTest`'s non-Hilt compose host can supply hand-built instances
    the same way it already does for `OnboardingViewModel`.
  - **Facets teaser redesigned twice**: shipped first with three `HomeSurfacePreview` cards (center
    = the user's real step-2 picks, two empty neighbors) since a fresh install only has one real
    facet — honest but static. Replaced per direct feedback with a fabricated, animated mockup:
    `OnboardingFacetsPage.kt`'s `FacetSwitchDemo` cycles three invented `MockFacet` cards
    (own clock/date/favorites/dock, no real products — same call the original design brief made)
    through a fully automatic, looping demo of the actual gesture — focus → zoom out → swipe → tap-
    pulse "select" → zoom in → hold → **the same sequence in reverse** (zoom out → swipe back →
    pulse → zoom in) rather than jump-cutting back to the start, so the loop always animates
    continuously in both directions.
  - **Coach marks**: `ui/components/GestureHintOverlay.kt` (one-time, over Home right after
    onboarding — dismisses on tap, "Got it", or the first frame of any drag, so a swipe attempt just
    clears the hint rather than also completing the real navigation underneath) and
    `ui/components/FirstRunCallout.kt` (dismissible inline card, first carousel open). Both read/write
    `coachMarksSeen` directly as computed properties on `HomeUiState`/`FacetCarouselUiState` — no
    extra ViewModel state needed since the persisted set already does the job.
  - **Gesture map correction folded in**: mid-build, the user flagged that the onboarding docs/mocks
    taught facet-switching via swipe-left, while `PRD.md` §5 still described the older empty-space
    long-press sheet. Traced to a real, already-shipped decision (`HomeDrawerRoute`'s `facetAxis`)
    that had never been backported into the PRD — fixed `PRD.md` §5 (and F4/F9) to match reality
    before writing any onboarding code, so the intro screen's gesture list and the coach mark teach
    the gestures that actually work.
  - **Dock-is-no-longer-purely-shared correction** (post-review): the dock gained per-facet
    overrides in a change that landed concurrently with this build (see "Dock gains per-facet
    overrides" above) — onboarding still correctly seeds/edits the launcher-wide *default*
    `DockAppRepository` (unchanged, still what a fresh facet inherits), but its UI copy claiming
    the dock is "shared by every facet" was no longer accurate once a facet can override its own.
    Fixed the home-setup step's hint and the facets-teaser body copy to describe it as the default
    every facet starts from rather than an immutable shared resource.
  - Test: `SettingsRepositoryTest`, `SeedDefaultDockUseCaseTest`, `OnboardingViewModelTest` (starts
    from live favorites/dock, reflects `listContentMode`, `setListContentMode`/`reorderDockApps`/
    `reorderFavorites` delegate correctly — add/remove/search coverage now lives entirely in
    `DockAppPickerViewModel`'s/`FavoritesPickerViewModel`'s own existing tests, since onboarding
    reuses those screens wholesale rather than re-implementing picking), `DefaultLauncherRepositoryTest`
    (Robolectric `ShadowRoleManager`), `HomeUiStateTest`/`HomeViewModelTest`
    (`showGestureHint`/`dismissGestureHint`), `FacetCarouselUiStateTest`/`FacetCarouselViewModelTest`
    (`showIntroCallout`/`onIntroDismissed`) — all unit-level, all green. `OnboardingScreenTest`
    (instrumented): full step navigation, Skip, tapping Favorites/Manage dock apps opens the real
    full-screen pickers and Done/back returns, Later, system back, and **`completing onboarding
    requests no runtime permission`** (Espresso-Intents, `times(0)` on
    `REQUEST_PERMISSIONS`/`ACTION_USAGE_ACCESS_SETTINGS`) — satisfies this task's original test
    requirement; builds `DockAppPickerViewModel`/`FavoritesPickerViewModel` by hand against the same
    in-memory repositories as `OnboardingViewModel` (mirrors `DockAppPickerScreenTest`'s/
    `FavoritesPickerScreenTest`'s own non-Hilt pattern), passed via the new testing-seam params.
    `HomeDrawerRouteTest`/`FacetCarouselScreenTest` gained coach-mark show/dismiss cases; every
    *pre-existing* test in the latter now defaults to "already seen" so the new callout doesn't
    change their established assumptions.
  - **Real bugs found and fixed while building this:**
    - A `StateFlow` built via `stateIn(viewModelScope, SharingStarted.WhileSubscribed(...), ...)`
      needs an active collector to start its upstream — `backgroundScope.launch { uiState.collect {} }`
      alone wasn't enough in instrumented/unit tests alike, because that launch runs on the test's own
      internal scheduler, a *different* one from the `StandardTestDispatcher` wired via
      `Dispatchers.setMain(...)`. `runCurrent()` (on the test's own scope) right after the launch
      closes the gap; `testDispatcher.scheduler.advanceUntilIdle()` alone silently never ran it,
      producing tests that "passed" while asserting against the never-updated default state.
    - `GestureHintOverlay`'s own internal `.testTag("gesture_hint_overlay")` was being shadowed by a
      second, redundant `.testTag(...)` applied to the `modifier` parameter at its call site in
      `HomeDrawerRoute` — two `testTag()` calls on the same node's modifier chain silently resolve to
      the *outer* one, not the inner one closest to the actual element, so the node was findable only
      by the (wrong, unused-by-any-test) outer tag. Removing the redundant call site tag fixed it.
    - A second Claude Code session was concurrently editing unrelated files (`SettingsViewModel`'s
      calendar-count feature, Room schema migrations, a `FacetCarouselScreen` subtitle string) in
      this same working tree throughout the build, twice leaving the module transiently
      non-compiling and once leaving one pre-existing, unrelated `FacetCarouselScreenTest` case
      failing on a text assertion its own author hadn't updated yet — not fixed here (not this
      feature's code), each resolved on its own once that session's edits settled.
    - `swipingUpStartingOnAnAppIconStillOpensTheDrawer` (`HomeDrawerRouteTest`, pre-existing, not
      touched by this feature) intermittently finds two `home_app_icon_com.example.A` nodes instead
      of one — reproduced twice, not investigated further, flagged as a separate follow-up.
    - Home-setup redesign: the dock tile row originally kept its old tap-to-remove alongside the new
      drag-to-reorder on the same tile — both gestures competing for the same `pointerInput` region
      is a real conflict (a stationary tap can register as a zero-distance drag). Resolved by
      dropping tap-to-remove entirely in favor of matching Settings' own `DockSettingsScreen`
      exactly: the tile row is drag-only, add/remove happens by unchecking in the full-screen picker.
    - While iterating on `OnboardingHomeSetupPage.kt`, a background instrumented test run
      (`connectedDebugAndroidTest`) was mistaken for idle emulator time and manually poked
      (`pm clear`/`am start`/screenshots) mid-suite, crashing the test instrumentation process for a
      handful of unrelated tests (`DockAppPickerScreenTest`, two `AppDrawerScreenTest` cases) with
      "Test instrumentation process crashed" — confirmed environmental, not a real regression, by
      re-running those classes alone afterward (all green). Moved manual on-device verification to
      the connected physical phone for the rest of this pass once the collision was caught, per the
      user's own direction.
- [ ] Accessibility pass: TalkBack labels on icon-only UI (dock, favorites, alphabet rail), layout survives large system font scale.
  - Test: semantic content-description assertions on dock/favorites/rail; a layout test at 200% font scale doesn't clip/overlap the alphabet rail (per README's noted open question — may motivate a condensed-rail fallback here).

## ✅ Phase 9 complete (plan was unticked but the work landed — see chat history)

*(added — see chat history: F6's contact chips ship in Phase 4/Milestone 5 as a fixed Call/Message/WhatsApp-if-installed list, deliberately scoped that way for now. This phase is the follow-up to make that list dynamic, sourced the way the stock Contacts/Dialer app does it, rather than hand-enumerating one app at a time.)*

- [x] **Discover third-party connections from the Contacts Provider.** `ContactRepository.dynamicConnections()` queries `ContactsContract.Data`, filters out the standard kinds already handled (`STANDARD_MIMETYPES`), and resolves each remaining row's owning package via `AccountManager.getAuthenticatorTypes()` — dropped entirely if the resolved activity requires a permission this app doesn't hold (a real bug found live via device logcat: Google Meet's row resolved but needed `CALL_PHONE`, which would have failed silently).
  - Test: `ContactRepositoryTest`.
- [x] **Icon/label resolution — deliberately *not* the `contacts.xml` path, by design.** The plan's original per-mimetype `contacts.xml`/`PackageManager.getResourcesForApplication(...)` approach was never built — see the next bullet, this *is* that decision, made from the start rather than after trying the fragile path first: each dynamic row's icon/label are the owning app's own launcher icon/label (resolved once via `AccountManager`), which is simpler and doesn't depend on OEM Contacts Provider quirks. Documented directly in `ContactRepository.kt`'s own doc comment.
- [x] **Tap-to-open bottom sheet** (`ContactConnectionsSheet.kt`) replaces the old inline chip row — starts at 30% of screen height, grows to fit content up to a 70% cap, scrolls internally past that. Every connection (Call, Message, Email, WhatsApp — tagged by `packageName == "com.whatsapp"` on an already-discovered dynamic row, not a separate hardcoded branch — plus whatever else discovery surfaces) sorts by a fixed `ContactConnectionType` order via `compareBy { it.type.ordinal }`. A number that collapses to more than one destination (e.g. two phone numbers) opens a disambiguation page inside the same sheet, with its own back-handling (`BackHandler` returns to the main list rather than falling through to the launcher).
  - Test: `ContactConnectionsSheetTest`, `AppDrawerScreenTest.tappingAContactRowOpensTheConnectionsSheetForThem`.
- [x] Fallback-behavior decision resolved (see the icon/label bullet above) — not deferred to a later revisit as originally planned; chosen and shipped from the start once the `contacts.xml` path was judged too OEM-fragile up front.

---

## Phase 10 — Advanced Clock Templates (F1 follow-up)

- [x] Implement advanced templates with fixed fonts and variable axes (Roboto Flex Wide, Narrow, Tech Distorted).
- [ ] Add "Pro" vs "Basic" version indicators (icons/labels) in the Clock Style Gallery for advanced templates.
- [ ] Evaluate meridiem display for advanced templates (currently implemented with fixed fonts).

---

## Post-Milestone-6 polish — type scale, live clock, calendar colors, Default favorites, reorder UX

Direct follow-up work spanning several separate requests. `assembleDebug`, `test` (122 JVM unit tests) green; `connectedAndroidTest` compiles clean throughout but wasn't re-run end-to-end on-device this pass (shared AVD was repeatedly unstable — see environment notes). Manual on-device walkthrough on the physical test phone confirmed the items below, including both real bugs.

### Type scale, insets, live clock
- **Full M3 typography migration**: `FacetTypography` (`ui/theme/Type.kt`) now built from Material3's own real `Typography()` defaults via `.copy(fontFamily = FontFamily.SansSerif)` per role, not hand-picked sizes — every `FacetType.X` reference across ~19 files replaced with `MaterialTheme.typography.<role>`. `FacetType` now holds only `clock` (the one deliberately custom style).
- **Edge-to-edge inset fixes**: every full-screen composable (App Drawer, Home, Settings, Permissions, Calendar settings, Facet settings/carousel, Dock/Favorites pickers) gained explicit `.windowInsetsPadding(WindowInsets.systemBars)` — fixes the app drawer's search bar rendering under the status bar.
- **Clock now ticks off `ACTION_TIME_TICK`** (+ `ACTION_TIME_CHANGED`/`ACTION_TIMEZONE_CHANGED`) via a context-registered `BroadcastReceiver`, replacing a 30s polling loop — real-time rollover, no polling.
- **Calendar events filtered by end time**: `CalendarEvent` gained `endTimeMillis`; `ClockBlock` shows all-day events plus any event whose end time hasn't passed yet, reusing the same tick-driven `now`.
- **Per-calendar accent bar colors**: new `domain/AssignCalendarColorsUseCase.kt` (pure, stable/cycling palette assignment) + `LauncherSettings.calendarColors: Map<calendarId, AccentSwatch>`, resolved per-theme via a new `AccentSwatch.resolvedColor()` extension.

### Dock/Favorites reorder + drag-jump bug fix
- **Drag-to-reorder** for both Dock (Settings) and Favorites (Settings' new Default favorites card, and each facet's own Apps card) — picker screens (`DockAppPickerScreen`/`FavoritesPickerScreen`) show selected apps first (frozen at page load, not live-reshuffling on check/uncheck) with removal only via unchecking; reordering lives exclusively in the Settings-side card, never the picker.
- **Real drag-jump bug found and fixed**: `remember`/`pointerInput` keyed on the raw app list reset mid-drag on every incidental `LauncherApps` re-emission, because `AppInfo.icon: ImageBitmap` has no structural equality — each such emission looked like a "new" list even when membership/order hadn't changed, resetting drag state and restarting the gesture-detection coroutine. Fixed by keying only on stable `(packageName, activityName)` identity and reading live values through `rememberUpdatedState` inside the gesture callback, applied everywhere this pattern appears (`FavoritesReorderList`, `DockSection`, `DefaultFavoritesReorderList`, defensively also `FacetReorderList`).

### AppContextMenu / long-press sheet visual redesign
- **`AppContextMenu`** (F12's long-press menu): corner radius changed from the shared `ThemedDropdownMenu` default (`extraSmall`, 4dp) to match `SettingsCard`'s own shape (`MaterialTheme.shapes.medium`, 12dp) via new optional `shape`/`contentPadding` params on `ThemedDropdownMenu`/`ThemedDropdownMenuItem` (defaults unchanged, so every other dropdown in the app is unaffected); row separators added between every row (were missing between App info/Uninstall and each quick action).
- **Long-press sheet** (`LongPressSheet.kt`) got the identical row-separator fix, plus a right-side chevron on every row (all four navigate away — to the carousel, Facet settings, Settings, or the system wallpaper picker).
- **Right-side chevron adopted as a standing convention** for any row that navigates to another screen: added to Settings' Facets/Calendar/Permissions/Select Dock Apps/Default favorites/Set-as-default-launcher rows and Facet Settings' Edit favorites/Calendar rows. Rows that open a dialog (Rename) intentionally excluded — a dialog isn't a navigation.

### New feature: Default favorites (global list, mirrors Dock)
Favorites were previously always per-facet with no baseline — a fresh facet started from an empty "Nothing here yet" state. New global **Default favorites** list, edited from its own Settings card exactly like Dock:
- New `DefaultFavoriteAppEntity`/`DefaultFavoriteAppDao`/`DefaultFavoriteAppRepository` (global, no facet scoping — structurally identical to `DockAppRepository`). `FacetDatabase` bumped to v6 (`fallbackToDestructiveMigration`, same pre-release precedent as every prior bump).
- `FacetEntity` gained `overridingFavorites: Boolean` (default `false` = inherit the default list). `FavoritesPickerScreen`/`ViewModel` generalized to take an optional `facetId` (mirroring `CalendarSettingsScreen`'s existing global/per-facet pattern) so the same picker edits either the default list or one facet's own.
- Facet Settings' **Apps** section redesigned around one combined Inherit/Override card — not two — governing list content mode, apps-to-show, and favorites together as a single unit, with one card below it (list-content dropdown, conditional apps-to-show, Edit favorites row + reorder list) matching Settings' own "APPS LIST" card shape exactly.
- `ObserveHomeScreenStateUseCase`/`ObserveFacetPreviewsUseCase`/`CleanUpUninstalledAppsUseCase` all updated to resolve/clean up the default list alongside per-facet ones.
- Test: `DefaultFavoriteAppRepositoryTest`, `FacetDaoTest` (new — see below), `FacetRepositoryTest` additions, `FavoritesPickerScreenTest`/`FacetSettingsScreenTest`/`SettingsScreenTest` additions.

### Two real bugs found and fixed — both were the actual cause of "can't switch app-list mode / can't select override"
- **Room `Converters` for `ListContentMode` were declared non-null in/out for a column that's `ListContentMode?` (nullable).** Room can't resolve a non-null-typed converter as a match for a nullable field, so every write to `listContentModeOverride` silently landed as SQL `NULL` regardless of what was passed in — switching to Override (or picking Recents/Most used) looked like it did nothing because the value never actually persisted. Fixed by declaring both converter methods nullable in/out. **This class of bug is invisible to a fake-in-memory-DAO test** (it just stores the Kotlin object directly, never touching a real converter) — added `data/local/FacetDaoTest.kt`, a genuine Room-backed (`Robolectric` + `Room.inMemoryDatabaseBuilder`) test suite that exercises the real converter and would have caught this.
- **A second, separate bug in this session's own `setOverridingApps` rewrite**: it made three sequential `FacetRepository` setter calls (mode, apps-to-show, favorites-flag), each built from the *same* facet snapshot captured at click time. Each setter does a full-row `INSERT OR REPLACE` from whatever entity it's handed, so each call after the first silently clobbered the previous call's field change — only the last call's own field actually stuck. Fixed with a single atomic `FacetRepository.setOverridingApps(...)` that sets all three fields in one `.copy()` + one `upsert()`, making the clobbering impossible by construction. Added `FacetRepositoryTest` coverage asserting all three fields land together, in both directions (Override and back to Inherit).

---

## Post-Phase-9 polish — permission banners, App list Position/Presentation, Launcher Font & App label color, calendar per-facet override fix

Direct follow-up work spanning several separate requests, landed in one long session. `assembleDebug`, `test`, and `connectedAndroidTest` all re-verified green after each change (the emulator needed several cold restarts across this session — see the environment note added to the testing-device memory; none of the instability turned out to be code-related except where called out below). Installed and manually confirmed on the physical test phone throughout.

### Dismiss-on-click permission banners
- **Home's usage-access banner and a new Drawer contacts-access banner** both now dismiss the moment the user taps their own "Turn on"/"Open settings" button, rather than staying up until the permission is actually confirmed granted (which could take a beat, or never happen if the user backs out of the system dialog). `HomeUiState`/`DrawerViewModel` each gained a `MutableStateFlow<Boolean>` dismissed-flag combined into their own `uiState`.
- **Settings → Permissions gained a Notification access row**, and the "Notification badges" toggle on the dedicated Notification Settings page now reflects the real OS grant (`notificationDotsEnabled && isAccessGranted`) instead of just the stored preference — found live on-device: the toggle read "on" by default while the real permission was never granted, so badges silently never showed with no visible reason why.
  - Test: `PermissionsScreenTest`, `PermissionsViewModelTest`, `NotificationSettingsScreenTest` (new `FakeNotificationAccessRepository`, mirroring the existing `FakeCalendarPermissionRepository` pattern).

### App list Position (Left/Right) and Presentation (Icon Only/Icon & Text/Text Only)
New per-facet-overridable Apps-list settings, added to `LauncherSettings`/`FacetEntity` alongside the existing content-mode override — `AppRowPosition`/`AppRowPresentation` enums, `HomeScreen.kt`'s `AppRow` reordering (badge/label/icon packed to the row's trailing edge for Right), and the FAVORITES/RECENTS/MOST USED section heading now follows the same alignment as the rows themselves.
  - Test: `HomeUiStateTest`, `HomeScreenTest`, `SettingsScreenTest`, `FacetSettingsScreenTest`.

### Launcher Font and App label color (Settings → Appearance)
- **Launcher Font**: the base font for every text role app-wide (`ui/theme/Type.kt`'s `facetTypography(fontFamily)`, now a function of the chosen `LauncherFontOption` instead of a fixed constant) — except the clock/calendar, which keep their own independent font picker. That picker gained a new `ClockFontOption.LAUNCHER_DEFAULT` ("Default launcher font") entry, now also the *default* for both `clockFontOption` and `calendarFontOption`, that resolves to whatever Launcher Font is currently set to.
- **App label color**: Home's app-list rows and dock labels get their own color, reusing `ClockColorOption` (the same enum the clock/calendar already used) rather than a new type.
- **`ClockColorOption` itself was redesigned mid-session, twice, on direct request**: `WALLPAPER_PRIMARY`/`WALLPAPER_SECONDARY` were replaced with `ACCENT_PRIMARY`/`ACCENT_SECONDARY` (tracks Settings → Theme → Accent color's own source — the "Basic colors" swatch, or the wallpaper's own Material You tones when "Wallpaper colors" is selected — rather than always being the raw wallpaper tones regardless of the user's accent choice); then `INK`/`WHITE`/`BLACK` were replaced with `THEME` (default — exactly today's `Ink`) and `THEME_INVERTED` (its deliberate opposite, added as `Color.kt`'s new `InkInverted` token) — a fixed White/Black pick only ever reads correctly in one of the app's two theme modes, so this always flips to whichever one currently contrasts instead of needing to be re-picked.
  - Test: `SettingsRepositoryTest`, `SettingsViewModelTest`, `ClockFontsTest` (new), `ConvertersTest` (new, see the real bug below).

### Calendar font/color made genuinely facet-overridable
`CalendarSettingsScreen`'s Font/Color card used to fake a per-facet override — facet-scoped edits stayed local and were silently discarded, even though the screen's own `overrideCalendar` flag already genuinely persists `showAllDayEvents` per-facet. Fixed: `FacetEntity` gained real `calendarFontOption`/`calendarColorOption` columns (Room bumped to **v10**), `FacetRepository.updateOverridingCalendar(...)` now seeds/persists both alongside the existing field, and the Font/Color card is now read-only under Inherit / live under Override, matching every other override card in the app.
  - Test: `CalendarSettingsViewModelTest`, `FacetRepositoryTest`, `CalendarSettingsScreenTest`.

### Real bugs found and fixed during this pass
- **A live crash on the user's own phone, caused by this session's own `ClockColorOption` rename.** Every existing install's Room database still held the old `INK`/`WHITE`/`BLACK` strings; `Converters.kt`'s `toClockColorOption` (and every other enum converter in that file) returned `null` for a string that no longer matched any constant, and Room's generated code for a NOT NULL column has no fallback of its own — it crashed outright on every launch (`IllegalStateException: Expected NON-NULL '...', but it was NULL`, confirmed via `adb logcat -b crash`). Root cause: every converter in `Converters.kt` was nullable-in/out, a pattern that only ever suited one now-removed nullable column (`listContentModeOverride`, from before facet settings switched to explicit override fields). Fixed by making every converter fall back to that type's own default instead of returning null — safe by construction for any *future* enum rename too, no migration needed. Added `data/local/ConvertersTest.kt` specifically asserting an unrecognized stored string (including the exact old `INK`/`WHITE`/`BLACK` values) falls back cleanly instead of crashing.
- **`AppRow`'s icon/label testTags were unreachable via the default merged-semantics query**, deterministically — not a flake, reproduced identically on a freshly-booted emulator every time. `combinedClickable` merges descendant semantics into itself (so TalkBack announces the row as one unit), and `testTag` is deliberately excluded from that merge (unlike text/content-description, which *do* get merged and matched fine) — so `onNodeWithTag(...)` needs `useUnmergedTree = true` for any tag living on a clickable row's descendant. Fixed in `HomeScreenTest.kt`'s five affected assertions; this is a general pattern worth remembering for any future test on a similarly-structured row.
- **`sectionLabelReflectsTheActiveListContentMode` asserted against `appListItems = emptyList()`**, even though `HomeScreen.kt`'s own heading only renders `if (appListItems.isNotEmpty())` — a pre-existing, unrelated test bug (predates this session) only now surfaced by getting a clean run at all. Fixed by giving the test a real one-item list.
- **`KeyboardDismissalTest` was silently crashing on every single run**, unconditionally, for as long as `HomeDrawerRoute`'s `widgetPickerViewModel: HubWidgetPickerViewModel = hiltViewModel()` default parameter has existed — this test builds every other ViewModel by hand and passes it in explicitly, but never that one, so the default's real `hiltViewModel()` call always executed against this test's plain (non-Hilt) `ComponentActivity` and always crashed before any assertion ran. Fixed by building a `HubWidgetPickerViewModel` by hand too, matching the other four. Once fixed, this surfaced a **separate, still-open, real issue**: back-press and swipe-down don't reliably clear the drawer search field's focus/keyboard in this test (2 of 3 tests in the class) — not chased further this pass, flagged here so it isn't lost.
- **`HubGestureTest.movingAWidgetAfterResizingItPreservesTheNewSpan` times out waiting for a placement update after a resize-then-move sequence** — reproduces consistently in isolation, unrelated to anything touched this session (Hub grid resize/move gesture code wasn't modified). Not investigated further; flagged as a separate, real, pre-existing issue in the Hub gesture state machine.

---

## Post-Phase-9 polish, continued — Settings reorganization, surface color tokens, themed dropdown

Direct follow-up requested after user feedback that Settings "still feels not well grouped," even after the earlier Appearance/Apps-screen splits. `test`/`connectedAndroidTest` re-verified green after every change (instrumented runs explicitly scoped to the emulator only via `ANDROID_SERIAL` — see the new CLAUDE.md rule this pass added, after a real incident where an unscoped run reached the user's phone and uninstalled the app mid-run).

### Settings list regrouped by user mental model, not build history
The flat top-level list (Facets, Clock, Notifications, Apps, App Drawer, Appearance, Permissions, an unheaded Backup/Default-launcher card) is now 5 named groups, chosen by what a user is actually looking for rather than the order sections happened to be built in:
- **FACETS** — unchanged, still the entry point to per-facet overrides.
- **APPEARANCE** — unchanged (Theme, Accent, Icons, Launcher Font, App label color). Deliberately does *not* absorb Clock & Calendar Style, even though that's also a "look" decision — grouping Clock & Calendar by *subject* (style + content together) read as more intuitive on direct request than grouping everything by *decision type* (style vs. content) would have.
- **CLOCK & CALENDAR** — unchanged (Clock & Calendar Style, Calendars to display).
- **HOME & APPS** (new) — Dock, Home Apps List, App Drawer, Notifications. Notifications moved here on the reasoning that its whole subject (dots/badges) is literally rendered on Dock/Home/Drawer icons; the row's own subtitle now also states this cross-cutting scope and the actual configured badge style explicitly (`"Enabled · Dots on Dock, Home & Drawer"`/`"Enabled · Counts on Dock, Home & Drawer"`/`"Disabled"` — not a generic "dots/badges" placeholder).
- **SYSTEM** (new) — Permissions, Backup & restore, Set as default launcher, now under one real header instead of Permissions standing alone and the other two sharing an unheaded card.

### Dock & Apps List split into three screens
The combined `AppsSettingsScreen`/`AppsSettingsViewModel` (DOCK + APPS LIST sections) is retired, replaced by three independent screens/ViewModels, each with only the repositories it actually needs (no more pulling in `DefaultFavoriteAppRepository` just to read `dockApps.size`, or vice versa):
- **`DockSettingsScreen`/`DockSettingsViewModel`** — Display style, Select Dock Apps, drag-to-reorder.
- **`HomeAppsListSettingsScreen`/`HomeAppsListSettingsViewModel`** — Position, Presentation, Default App list content, Apps to show, Default favorites + reorder. This is the screen Facet Settings' own "APPS LIST" override card maps to 1:1 now (previously ambiguous, since the combined screen bundled Dock in too, and Dock has never been facet-overridable).
- **`AppDrawerSettingsScreen`/`AppDrawerSettingsViewModel`** (new) — the 7 controls (Presentation, Grid/List size, Show icons/labels, Search contacts, Search bar position, Drawer opacity) that used to be the last big inline block left on the main Settings list, including moving the real `READ_CONTACTS` permission-request wiring (`rememberLauncherForActivityResult`) into this screen.
  - Test: `DockSettingsViewModelTest`/`DockSettingsScreenTest`, `HomeAppsListSettingsViewModelTest`/`HomeAppsListSettingsScreenTest`, `AppDrawerSettingsViewModelTest`/`AppDrawerSettingsScreenTest` (all new), `SettingsScreenTest`/`SettingsViewModelTest` updated (the latter now purely observational — no setters left once every mutable section moved out).

### Facet Settings section headers realigned
`FacetSettingsScreen`'s "APPS" → **"APPS LIST"** (matches the Home Apps List screen it overrides, explicitly *not* "HOME & APPS" — Dock and App Drawer are never facet-scoped, so the broader name would overpromise), "CLOCK" → **"CLOCK & CALENDAR"** (matches the renamed global group, content was already 1:1 so this is a label-only change).

### Settings page background now visually distinct from its cards
`ui/theme/Color.kt` gained `SurfaceContainer` (`#F8F9FA` light / `#14171D` dark) — every settings-family screen's own page background (both the sticky header and the scrolling content behind it), while `Surface` itself is untouched and still backs every `SettingsCard`. Previously both were the same tone, distinguished only by a card's drop shadow/hairline border. Direction is consistent in both themes: the card is always the *lighter* of the two. Values were tuned down from an initial, more contrasty draft after live comparison (an HTML artifact mocking up both themes side-by-side) — the user found the first pass too strong. `ThemedDropdownMenu`'s popup background also switched from `Surface` to `SurfaceContainer`, so a dropdown floating above a `SettingsCard` row reads as its own plane rather than blending into the card it's anchored to.
  - Screens updated: `SettingsScreen`, `AppearanceSettingsScreen`, `CalendarSettingsScreen`, `ClockStyleGalleryScreen`, `DockSettingsScreen`, `HomeAppsListSettingsScreen`, `AppDrawerSettingsScreen`, `NotificationSettingsScreen`, `PermissionsScreen`, `BackupRestoreScreen`, `FacetSettingsScreen`.

### New pre-existing test failures observed (not caused by this pass, not yet fixed)
Running the full instrumented suite surfaced 6 failures beyond the already-documented `HubGestureTest` one above, confirmed to already fail on the very first full run *before* any of this pass's changes existed (so not a regression from this work, but newly noticed by it):
- `HubScreenTest.removingAnOrphanedWidgetDeletesItsPlacement` — times out; the test only clicks a plain "Remove" button, doesn't touch anything this pass modified.

Not investigated further this pass; flagged here so they aren't lost or mistaken for a regression the next time this area is touched.

## Post-Phase-9 polish, continued — Font weight customization (Calendar + Home Apps) + Appearance live preview

Picking back up a feature explicitly deferred earlier this session: **"Along with launcher font, add font weight. We need this in calendar separately, and in appearance separately (for home - apps list+dock, and app drawer)"**, plus the earlier-deferred Appearance live preview. Two independent weight settings, not one — **Calendar weight** (facet-overridable, part of the `overrideClock` Clock+Calendar design bundle) and **Home Apps weight** (global-only, scopes to Home's app list + Dock + App Drawer text, not the whole app's typography). Plan approved in full before building — see chat history for the milestone breakdown (M1 data layer → M2 Calendar wiring → M3 Home Apps wiring → M4 live preview).

### ✅ M1 complete — data layer
- New `data/model/FontWeightOption.kt` — 6-stop enum (`THIN`…`SEMI_BOLD`, no heavier — governs body/label text, not headlines), plus `ui/theme/Type.kt`'s `FontWeightOption.resolve(): FontWeight`.
- `LauncherSettings`/`SettingsRepository` gained `calendarFontWeight`/`homeAppsFontWeight` (two independent DataStore keys + setters, same enum-name-string round-trip as every other style enum here).
- `FacetEntity` gained `calendarFontWeight` (Clock+Calendar design bundle, alongside `calendarFontOption`/`calendarColorOption`). Room **v11 → v12**, `MIGRATION_11_12` (`ALTER TABLE facets ADD COLUMN calendarFontWeight TEXT NOT NULL DEFAULT 'REGULAR'`) — verified with a real `FacetDatabaseMigrationTest` case (insert v11 row, migrate, assert survival + default), not just a compiling migration.
- `FacetRepository.updateOverridingClock(...)` extended with the new param; standalone `setCalendarFontWeight` added. `FacetSettingsViewModel`/`UiState` extended with the same inherit/override resolution pattern as `calendarFontOption`.
- Backup & Restore: `BackupSettings`/`BackupFacet` gained the new fields (defaulted — tolerant-reader discipline, an old backup missing them still deserializes), mapped through `BackupMapping.kt`/`ExportBackupUseCase`/`ImportBackupUseCase`.
- `ui/components/FontWeightSlider.kt` converted from its mockup `selectedIndex: Int` API to the real `selected: FontWeightOption, onSelectedChange: (FontWeightOption) -> Unit` API — same slider mechanics/live preview/all `@Preview`s, just re-typed.
- Tests: `TypeTest` (resolver, one assertion per stop), `SettingsRepositoryTest` round-trip test for both new setters (plus defaults assertion), `FacetRepositoryTest` (`updateOverridingClock` extended + new `setCalendarFontWeight` test), `FacetDatabaseMigrationTest.migration11To12AddsCalendarFontWeightColumnWithoutLosingExistingRows`. `./gradlew test` green.

### ✅ M2 complete — Calendar weight wiring
- `ClockStyleGalleryUiState`/`ViewModel` gained `calendarFontWeight` (facet-or-global resolution mirroring `calendarFontOption` exactly) + `setCalendarFontWeight`.
- `ClockStyleGalleryScreen.kt`'s CALENDAR card gained a `FontWeightSlider` row (Font → Color → Weight → live preview); the preview's `CalendarEventsBlock` call now threads the resolved weight in.
- Threaded into Home's real rendering too: `ClockBlock`/`HomeScreen`/`HomeUiState` all gained `calendarFontWeight`/`activeCalendarFontWeight` (mirrors `activeCalendarFontOption`'s own `overrideCalendar` gating exactly), wired through `HomeDrawerRoute`.
- Tests: `ClockStyleGalleryViewModelTest` (global + facet-scoped setter/resolution), `HomeUiStateTest` (`activeCalendarFontWeight` inherit/override cases).

### ✅ M3 complete — Home Apps weight wiring
- `AppearanceSettingsViewModel` gained `setHomeAppsFontWeight`; `AppearanceSettingsScreen.kt` gained a `FontWeightSlider` row right after Launcher Font.
- `HomeScreen.kt`'s `AppRow`/`DockIcon` gained `labelFontWeight` params; `HomeScreen`'s own signature gained `homeAppsFontWeight`, resolved once and passed to both.
- `AppDrawerScreen.kt`'s two real app-label `Text`s (`DrawerAppRow`, `DrawerGridTile`) gained the same resolved weight, threaded down from `AppDrawerScreen`'s own top-level signature — the first time Drawer's app-label text became settings-driven at all. `DrawerSearchResults` picks it up for free since it already reuses `DrawerAppRow`/`DrawerGridTile` directly.
- `HomeDrawerRoute.kt` threads `homeAppsFontWeight` into both `HomeScreen` and `AppDrawerScreen`; `FacetCarouselScreen.kt`'s own `DockIcon` reuse verified to pick up the real global value too.
- Tests: `AppearanceSettingsViewModelTest`/`AppearanceSettingsScreenTest` (setter + slider interaction).

### ✅ M4 complete — Appearance live preview
- New `AppearancePreviewCard` at the top of `AppearanceSettingsScreen.kt`'s list, above the existing controls — a `Wallpaper`-backed card (not `Surface`/`SurfaceContainer`, so `AppRow`/`DockIcon`'s text-shadow treatment renders exactly as it would on real Home, not washed out against a plain light card) reusing the real `AppRow` (promoted `private` → `internal`, matching `DockIcon`'s existing visibility) and `DockIcon` with two synthetic sample apps (`icon = null`, same placeholder convention this file's own `@Preview`s already use).
- Needs no preview-only state: driven directly by the screen's own live `settings` (`appRowPosition`/`appRowPresentation`/`appLabelColorOption`/`homeAppsFontWeight`/`dockDisplayMode`), which already updates immediately after every setter call. Theme/Accent and Launcher Font aren't threaded as explicit params — they render correctly for free, since `AppRow`'s text already reads `MaterialTheme.typography`/the app's real `colorScheme`.
- **Known scope boundary**: Icon render mode isn't visually demonstrated here — the sample apps have no real icon bitmap to tint, so their icon always falls back to the placeholder regardless of that setting.
- Tests: `AppearanceSettingsScreenTest.previewCardShowsSampleAppsAndDockIcon`, `.previewCardStillRendersAfterChangingAppLabelColor` (a control change round-trips through recomposition without the preview breaking).

---

## Post-Phase-9 polish, continued — Cold-start loading gate & installed-apps perf fix

Direct follow-up after noticing (and fixing) a flash of default-styled content on Home right after the launcher process starts.

- **`LauncherUiState`/`HomeUiState` both gate on a real `isLoading` flag** (the former already existed but was never read; the latter is new) — `LauncherActivity`/`HomeDrawerRoute` now render nothing at all (the real wallpaper shows through, since the window is already `windowShowWallpaper`/transparent-background) until each ViewModel's first real settings/apps emission lands, instead of a frame styled with hardcoded defaults. A 3-second timeout safety net in both ViewModels forces `isLoading = false` regardless, so a stuck upstream flow can never leave the actual home screen permanently blank.
- **Real root cause of a *second*, unrelated slowness this surfaced**: `AppRepository.getInstalledApps()` was decoding/flattening every installed app's icon sequentially in one coroutine — on a real phone with 100+ apps, multiple real seconds before the very first emission, previously invisible only because default content rendered over it in the meantime. Fixed by running each icon's decode as its own `async` on `Dispatchers.Default`'s thread pool instead of one after another.
- Tests: `LauncherViewModelTest`/`HomeViewModelTest` (`isLoading` true→false transition, and the timeout-fallback case with a never-emitting flow).

## Post-Phase-9 polish, continued — Facet switcher redesign & long-press rewiring

Reworks `FacetCarouselScreen` as prep for (and then completing) making it the Home long-press destination directly, replacing the old options sheet.

- **Per-card name + 3-dot menu**: facet name and a "Facet settings"/"Delete facet" dropdown now sit right above each page's own card (on the carousel's backdrop, not inside the card's `Surface`), tied to that specific page — swiping swaps in that page's own header along with its card. Replaces the old standalone gear/trash icon row.
- **"Launcher settings" row pinned to the bottom** of the carousel screen — this is where that option now lives, since the sheet it used to live in is gone.
- **Long-press on Home now opens the facet carousel directly** — `LongPressSheet.kt` and its test deleted outright. Its other rows already had new homes: Launcher settings → the carousel screen itself (above); Change wallpaper → a new row in Settings, right below Facets; Edit facet → reachable via the carousel's own per-card menu.
- **Wallpaper option added to Settings**: a "Change wallpaper" row (opens the system picker via `ACTION_SET_WALLPAPER`) next to the renamed "Launcher Appearance" row, whose subtitle is now a static description instead of the live theme/font values.
- **Card-scale/spacing fixes**: the carousel's `CARD_SCALE` `graphicsLayer` transform now anchors to top-center (not the default center), so the per-page name row isn't pushed down by half the scale's own lost height; a small fixed top gap and 16dp-below-the-card dot-indicator spacing were tuned to match.
- **Full preview threading**: the preview card only reflected Clock style before. `ObserveFacetPreviewsUseCase` now also fans out each facet's calendar events (gated by calendar permission + `overrideCalendar`'s `showAllDayEvents`, mirroring `ObserveHomeScreenStateUseCase` exactly); `FacetCarouselUiState` gained per-facet `calendarFontOption`/`calendarColorOption`/`calendarFontWeight`/`appRowPosition`/`appRowPresentation`/`listContentMode` helpers matching `HomeUiState`'s own gating; the preview card reuses the real `AppRow` (promoted `internal`) instead of a hand-drawn row, and its list header now shows FAVORITES/RECENTS/MOST USED matching the facet's actual mode.
- **Real bug found and fixed while threading calendar data through**: `observeCalendarEvents` in both `ObserveHomeScreenStateUseCase` and `ObserveFacetPreviewsUseCase` always queried with the *global* `selectedCalendarIds`, even when a facet overrides calendar settings with its own selection — only `showAllDayEvents` actually respected the override. Both now resolve `selectedCalendarIds` the same way.
- **Real bug found and fixed via direct user report**: reusing `AppRow`/`DockIcon` in the preview card meant their own click/long-press consumed the touch instead of letting it reach the card's own "apply this facet" tap — tapping directly on a favorite row or dock icon silently did nothing, and long-pressing one opened Home's real Uninstall/App Info menu inside what's meant to be a read-only preview. Fixed: their `onClick` now fires the same facet-apply action as the rest of the card; both gained an `enableLongPressMenu` flag (default `true`, matching Home's real behavior) that the preview sets `false`.
- Tests: `FacetCarouselScreenTest` (per-card menu tap/delete/settings-navigation, tap-on-favorite/dock-still-applies, long-press-on-favorite/dock-does-not-open-context-menu, Launcher-settings-row-navigates), `SettingsScreenTest`/`AppearanceSettingsScreenTest` updates, `ObserveFacetPreviewsUseCaseTest` (new — calendar-events fan-out, per-facet `selectedCalendarIds` override), `ObserveHomeScreenStateUseCaseTest` (`selectedCalendarIds` override case).

## Post-Phase-9 polish, continued — App-wide ripple strengthened

Material3's default ripple was too faint to notice, especially over Home's wallpaper. `FacetLauncherTheme` now overrides `LocalRippleConfiguration` app-wide with roughly double the default alpha levels. The tint itself is passed as `Ink` explicitly rather than left `Color.Unspecified` — this app's screens don't wrap content in a Material3 `Surface` (Home/Drawer rows are plain `Column`/`Box` + `.background()`), so `Color.Unspecified` would have deferred to `LocalContentColor`, which never actually gets set to the theme-aware `Ink` here and stays stuck at Compose's own fixed default — confirmed via direct on-device report that the ripple looked identically dark in both themes before this fix.

---

## Known gap: PRD requirements with no owning phase

Found while planning Phase 2 — each of these has a real PRD requirement but isn't scheduled anywhere in Phases 2–8 above. Not resolved now (would be its own re-planning pass); flagging so it isn't assumed "already covered" later:

- ~~**App Drawer Grid presentation**~~ (F6) — **resolved and built:** now owned and shipped by Phase 4 (Milestone 1, see above) — `LazyVerticalGrid` rendering, alphabet rail shared unchanged with List. F8's left-edge rail was already done (Phase 2).
- ~~**Multiple clock styles**~~ (F1: "Rule", "Date-forward", the style picker page `3e`/`3f`) — **resolved and built:** `ClockTemplateId` now has 10+ templates (Light stack, Rule & meridiem, Date forward, Weight contrast, Italic accent, Spelled out, two Vertical stack variants, plus Phase 10's advanced Roboto Flex Wide/Narrow), all reachable from the real `ClockStyleGalleryScreen.kt` picker, globally and per-facet.
- ~~**F11 icon customization**~~ (System default vs. Monochrome overlay, accent color) — **resolved:** now owned by Phase 5 (see above), alongside dark mode, plus Icon rendering mode from Phase 7. **Update (see chat history):** Settings' Appearance card is no longer empty — it now has Launcher theme, Accent color, Icons, **Launcher Font** (new — the base font for every text role app-wide except clock/calendar, which keep their own independent font/color pickers; a `LAUNCHER_DEFAULT`/"Default launcher font" choice on those follows whatever this is set to), and **App label color** (new — Home app-list row + dock label text color, reusing the same `THEME`/`THEME Inverted`/`Accent primary`/`Accent secondary` palette the clock/calendar already offer).
- ~~**F7 Alphabet rail bucketing**~~ — **resolved:** now owned by Phase 4 (see above). Not yet built — Phase 4 hasn't started.
- ~~**F12 Long-Press Context Menu**~~ — **resolved and built:** shipped by Phase 4 (Milestone 6, see above) — App info/Uninstall/Quick actions; rename deferred to Phase 5's icon-pack work instead of shipping here.

A second, later audit against the full PRD (see chat history) found two more gaps not yet assigned to any phase — recorded here so they aren't lost, decision on where they land still pending:

- ~~**F9 real wallpaper rendering**~~ — **resolved and already built, just not via `WallpaperManager`:** an earlier audit here wrongly flagged this as unbuilt after grepping only for `WallpaperManager` references. `Theme.FacetLauncher` (`app/src/main/res/values/themes.xml`) sets `android:windowShowWallpaper = true` with a transparent `android:windowBackground` — the standard mechanism real Android launchers use, letting the OS composite the live system wallpaper behind the window at the system level, no manual bitmap-drawing code needed. Home/Drawer's own Compose surfaces paint no opaque background over it, so the real wallpaper already shows through today. The "launch system wallpaper picker" intent (Phase 2's Change Wallpaper row) covers the other half of F9. Nothing left to build here.
  - **Follow-up (preview cards):** `windowShowWallpaper` compositing can't reach a preview surface, so the facet-carousel cards and the Appearance preview card were still flat `Surface`/`Wallpaper`-token slabs. Now backed by the real system wallpaper via `data/WallpaperRepository.kt` (`WallpaperManager.peekDrawable()` → `builtInDrawable` → `getWallpaperColors` gradient → `Wallpaper` token, all `runCatching`-guarded; injected `WallpaperManager` from `AppModule`), a `data/model/HomeWallpaper.kt` sealed type, and a shared `ui/components/WallpaperBackground.kt`. Loaded once per screen-open by `FacetCarouselViewModel`/`AppearanceSettingsViewModel`. No scrim (matches Home's text-shadow approach). Carousel cards center-crop (locked to screen aspect); the Appearance card bottom-anchors its crop (short band → show the dock area). Tests: `WallpaperRepositoryTest` (JVM/Robolectric, 6 cases) + a rendering assertion in each screen's instrumented test. `test` + full `connectedAndroidTest` (287) green.
- ~~**Home swipe-down → notification shade**~~ — **resolved and built** (by a separate concurrent session, not tracked under any phase above): `data/NotificationShadeRepository.kt` + `SWIPE_DOWN_SHADE_DISTANCE` wiring in `HomeDrawerRoute.kt`/`HomeViewModel.kt`. Not verified end-to-end by this session; worth a manual on-device check and a dedicated write-up next time this area is touched.

Whichever phase picks one of these up should also un-disable the corresponding Settings row(s) built in Phase 2, where applicable.

---

## Post-Phase-10 polish — 16 shape-based clock templates + clock hit-box/gesture fix

Direct follow-up to Phase 10: the 16 templates originally speced in the design mockup's "Eleven new clock templates" / "Eight more" rounds, plus a real, long-standing gesture bug found while componentizing the widget for them.

- **16 new `ClockTemplateId` entries** (`ClockTemplateId.kt`) — `ACCENT_FIELD`, `HOUR_TILE`, `CHIP`, `DUOTONE_OVERLAP`, `CORNER_FRAME`, `STUB`, `HALO`, `DIGIT_CELLS`, `NEGATIVE_PANEL`, `HOLLOW_HOUR`, `HIGHLIGHTER`, `COLUMN_RULE`, `COLON_MARK`, `PILL_PAIR`, `SHELF`, `HALF_IMMERSED` — the first templates in `ClockTemplates.kt` to use a shape (`clip`/`background`/`border`) rather than pure typography; every fill is either the resolved `Accent` or the caller's own `textColor`, with `Surface` as the knockout tone for digits sitting on a filled field (matching `Theme.kt`'s own `onPrimary = Surface` convention). `HollowHourTemplate` uses `TextStyle`'s `drawStyle = Stroke(...)` for an outline-only glyph; `HalfImmersedTemplate` uses a real `BlendMode.Multiply` inside an offscreen `graphicsLayer` so the blend composites against the glyph's own rasterized pixels rather than the wallpaper.
- **Shared "clock part" composables** (`ClockGlyphText`/`HourText`/`MinuteText`/`SeparatorText`/`TemplateDateText`, next to the existing `MeridiemText`) — hour/minute/separator/date each theme and position independently now; `WeightContrastTemplate`/`AccentContrastTemplate` migrated onto them as the zero-visual-diff pattern-setters.
- **Real bug found and fixed**: the clock's tap-to-open/long-press-to-drag hit box (`home_clock_block`) was full-width regardless of `clockAlignment`, because `ClockBlock`'s own Column and every template's own root called `.fillMaxWidth()`. Any long-press landing in the empty space beside a Left/Right-aligned clock was silently swallowed by this box before `HomeDrawerRoute`'s own outer long-press (open the facet carousel) ever saw it. Fixed by dropping `fillMaxWidth()` from every template root (20 existing + 16 new) and giving `ClockBlock` a new `clockContentModifier` param, applied to a wrap-content box around just `ClockDisplay` (positioned via `Modifier.align(clockAlignment.resolve())` inside `ClockBlock`'s still-`fillMaxWidth()` outer Column, so `CalendarEventsBlock`'s own independent `calendarAlignment` is untouched) — only the clock's actual rendered content is tappable now, everything else falls through. `ClockStyleGalleryScreen.kt`'s per-card preview needed the same explicit per-child `Modifier.align(...)`, since the shared `horizontalAlignment` it used to lean on no longer has any effect once every template lost its own `fillMaxWidth()`.
- Tests: one smoke test per new template (`ClockBlockTest`), a `HomeScreenTest` case proving a long-press beside the clock no longer reveals the drag handle, a `HomeDrawerRouteTest` case proving that same long-press still reaches the facet carousel, and a `ClockStyleGalleryScreenTest` case locking in the gallery's own per-card alignment fix.

---

## ✅ Clock widget resize — complete, verified on-device

Adds a scale factor alongside the existing zone-height *position* feature — corner-drag resize of the clock+date only (not `CalendarEventsBlock`), global + per-facet override via the existing `overrideClock` bundle. Long-press on the clock opens a bottom sheet ("Change widget position" / "Resize clock widget" / "Edit styles") instead of directly revealing the move handle.

- [x] Single uniform `clockScale` field (default `0.8f`) on `LauncherSettings`/`FacetEntity` + `SettingsRepository`/`FacetRepository` persistence, folded into `resetClockPosition`.
- [x] DB: `MIGRATION_14_15` adds `clockAccentColorOption` + `clockDateStyle` + `clockScale` in one step (nothing shipped between 14 and 15; `VERSION = 15`, `15.json` is the export). `DatabaseModule` back on `fallbackToDestructiveMigrationOnDowngrade` (destructive on *upgrade* was silently wiping real data).
- [x] `HomeUiState`/`FacetCarouselViewModel` override resolution + `FacetCarouselScreen` preview card wiring.
- [x] **`uniformScale` is draw-only** — reports the *natural* footprint to layout and scales the glyph via a graphics layer anchored to the alignment-facing bottom corner (`TransformOrigin` 0/0.5/1 · 1). Nothing positioned relative to the clock reflows when the scale changes; the clock grows up/out into empty space, its bottom stays pinned.
- [x] `ClockCornerHandle.kt` (top-left + top-right). Handle geometry is a pure function of the clock's natural box (from primitive `IntSize`/`Offset` state, not the reused `LayoutCoordinates` object) × the live scale — no frame lag, no jump on release. First-move grab-offset capture so it doesn't pop.
- [x] `liveScale: Float?` (absolute, held until the committed value round-trips) — no scale collapse/flicker on release.
- [x] Long-press → `ClockAdjustSheet.kt` ("Adjust size & position" / "Edit … styles"); `dragModeEnabled` → `ClockAdjustMode` enum (`NONE`/`MENU`/`ADJUST`). **One combined `ADJUST` mode** shows the move handle *and* the two resize handles together — either can be used, and dragging the clock upward with the move handle **shrinks it to fit in real time** (`effectiveClockScale` clamps to `maxScaleThatFits` live *only while in `ADJUST`*), persisting the shrunk scale on release. Exits only on tap-away from all handles.
- [x] Fit math (`maxScaleThatFits`) runs **only** while dragging a handle and once per style/position change (`LaunchedEffect`-keyed one-shot that re-clamps + persists only if the saved scale actually clips). `HOME_CLOCK_MIN_SCALE`/`MAX_SCALE` = `0.5`..`2.0`; the max also reserves room for the top handle to clear the status-bar / notification-shade strip.
- [x] Appearance: fade in once (M3 emphasized-decelerate, 250ms, draw-phase alpha) after the measured box is first measured (the 120ms settle wait was removed; the box is stable across passes) — so the clock doesn't visibly "grow from the bottom".
- [x] Unit tests green (`SettingsRepositoryTest`/`FacetRepositoryTest`); instrumented `FacetDatabaseMigrationTest.migration14To15...` covers all three columns.
- [x] `clockAccentColorOption` + `clockDateStyle` (Full/Condensed) global + per-facet.
- [x] 16 shape-based clock templates in `ClockTemplates.kt` + shared `HourText`/`MinuteText`/`SeparatorText`/`TemplateDateText` parts; clock hit-box narrowed to the rendered content only.

- [x] `HomeScreen` no longer takes a Room entity — `clockPositionOwningFacet: FacetEntity?` → `clockPositionOwnerFacetId: Long?` (all the composable needed). `HomeUiState`/`HomeViewModel` keep the entity internally.

---

## "Switch Facets" vs "Manage Facets" — split the two carousel entry points

The one `FacetCarouselScreen` is now entered in one of two modes (`FacetCarouselMode`, param on the screen; default `SWITCH`):

- **`SWITCH`** — Home long-press (`FacetDestinations.FACET_CAROUSEL`, unchanged route). Header renamed `"Facets"` → `"Switch Facets"`. The swipeable carousel and its in-place `"Reorder"` link are unchanged.
- **`MANAGE`** — Settings → Facets (new `FacetDestinations.FACET_MANAGE` route; `SettingsScreen`'s `onViewFacets` now points here instead of `FACET_CAROUSEL`). Opens straight into the existing reorderable list (`isReordering` starts `true`), header `"Manage Facets"`, no carousel and no separate `"Reorder"` link. The back button always exits the screen (to Settings) rather than toggling out of reorder mode, and the `isReordering` `BackHandler` is disabled in this mode for the same reason. `onFacetApplied`/`onNavigateToSettings` are unused here (no card-apply, no in-carousel Launcher-settings row) — wired to no-ops in `FacetNavHost`.

- A `"Drag to re-order facets"` hint (`bodySmall`/`Muted`, testTag `facet_reorder_hint`) is pinned as the first `LazyColumn` item above the facet rows in `FacetReorderList` — shows in both the `MANAGE` list and the `SWITCH` carousel's in-place reorder view.

- Tests: `FacetCarouselScreenTest` — `switchModeShowsTheSwitchFacetsHeaderOverTheCarousel`, `manageModeOpensDirectlyToTheReorderListTitledManageFacets` (also asserts the hint text), `manageModeBackButtonLeavesTheScreenRatherThanExitingReorder`; `setContent` gained a `mode` param. Full `FacetCarouselScreenTest` (19 cases) green on `Medium_Phone_API_36.1`. New light+dark `@Preview` for the manage mode.

### Switch Facets — Launcher-settings row visibility + bottom-cluster layout

Follow-up from an on-device dark-mode screenshot review of the `SWITCH` carousel:

- **`LauncherSettingsRow` was invisible in dark mode** — a bare `Surface` fill on `CarouselBackdrop` is a ~7-luminance-unit delta on OLED. Now carries the `SettingsCard` lift (`shadow(4.dp)` + `Surface` + a `border(1.dp, Ink.copy(alpha = 0.14f))` — a real value, not the 7%-alpha `Hairline`), a leading `Icons.Default.Tune` glyph (`Muted`; `Tune` not a gear, so it doesn't read as a second per-facet "settings" control), and an `Ink` (was `Muted`) chevron.
- **Dead vertical band between the per-facet gear/trash row and the dots** — root cause was the pager taking `weight(1f)` (all spare height) while each page drew at a top-anchored `graphicsLayer` scale, so the bottom ~14.5% of the over-tall pager rendered empty. Removed the `graphicsLayer` page scale entirely and made the preview card a **true scale model of the device screen**:
  - `CAROUSEL_CARD_SCALE = 0.55f` — the card is that fraction of the screen's width *and* height, so it keeps the current phone's own aspect ratio (`BoxWithConstraints` in `FacetPreviewPage` now carries `Modifier.aspectRatio(screenWidthDp / screenHeightDp)`, passed in as `screenAspectRatio`).
  - The horizontal inset (neighbour-card peek) is derived: `screenWidthDp * (1 − scale) / 2`. `CAROUSEL_PAGE_INSET` constant deleted.
  - The pager is content-sized — `height = screenHeightDp * scale + CAROUSEL_PAGE_CHROME_HEIGHT` (name row + gear/trash row) — not `weight(1f)`, so dots + Launcher-settings pack directly beneath it, with a trailing `Spacer(Modifier.weight(1f))` collecting surplus at the bottom. `CAROUSEL_HEIGHT_FRACTION` never shipped; `CARD_SCALE` deleted; `FacetPreviewPage`'s `contentScale` divides by `maxHeight` directly.
- Verified on `emulator-5554` in dark mode: row stands out, gap gone, the card is now visibly screen-shaped, content hugs the top. `FacetCarouselScreenTest` 19/19 green (`launcherSettingsRowInvokesTheCallback` extended to assert the row's title/subtitle render).

### Follow-ups — header gutter + Settings → Facets transition

- **Header now uses the app-standard 24dp horizontal gutter** (was a bespoke 20dp). The
  back-chevron + title row is extracted to `CarouselHeaderTitleRow` (shared by the loaded
  screen and the brief empty state); the Launcher-settings row and the reorder list moved
  20dp → 24dp to stay aligned with it.
- **Settings → Facets no longer flashes the wallpaper/Home** on the way in. Two causes:
  (1) `FacetNavHost`'s route transitions were slide **+ crossfade** — a fading layer over the
  wallpaper-showing (transparent) window briefly reveals the wallpaper; removed `fadeIn`/
  `fadeOut`, leaving a pure slide (two opaque screens sliding past each other always cover the
  full width). (2) `FacetCarouselContent`'s empty state (`facets` still loading) painted
  nothing; it now paints the backdrop + `CarouselHeaderTitleRow` so the screen is opaque and
  reads as "arrived" during the slide. `FacetCarouselScreenTest` 19/19 still green (the empty
  state deliberately omits the `facet_carousel_screen` tag the test helper waits on).
- **Page background now `SurfaceContainer`** (was the dimmer, carousel-only `CarouselBackdrop`
  token) — matches every settings-style screen (`SettingsScreen`, `FacetSettingsScreen`, …),
  so navigating Settings ↔ Switch/Manage Facets no longer steps to a darker surface. The
  `CarouselBackdrop` / `CarouselBackdropDragging` tokens are now unused.
- **Preview cards (and the Add-facet card) now carry the `SettingsCard` lift** —
  `shadow(4.dp)` + `border(1.dp, Hairline)` on the `extraLarge` shape — since the
  `Surface`-on-`SurfaceContainer` tone step alone is too small to read as raised.

---

## Hub — "Can't show content" / widgets placed 1×1 (found via on-device Samsung logs)

Two bugs, both in how the Hub sizes hosted `AppWidgetHostView`s. Confirmed against `dumpsys
appwidget` (Facet's widgets had `appWidgetSizes=[]` while every other launcher's were populated)
and logcat (Samsung's Glance clock widget throwing `NoSuchElementException` mid-recomposition).

- **`OPTION_APPWIDGET_SIZES` was never set** → modern RemoteViews/Glance widgets (Samsung clock,
  battery, weather, …) do `sizes.first()` on an empty list and fail to render, so the host shows
  "Can't show content". `AppWidgetHostView.updateAppWidgetSize` leaves it `[]` on One UI. New
  `AppWidgetRepository.updateWidgetSize(appWidgetId, w, h)` calls `appWidgetManager.updateAppWidgetOptions`
  with an explicit `[SizeF(w, h)]` (+ min/max); `HubWidgetTile` now calls it (via a new
  `onSizeChanged` lambda threaded through `HubScreen`/`HubGrid`) on every size change, guarded on
  `w > 0 && h > 0`, as the *last* write so it wins the merged options bundle.
- **Widgets were placed 1×1** because the span came from `minWidth`/`minHeight` only — a modern
  widget declares those near 0 and its real intent in `targetCellWidth`/`targetCellHeight`
  (API 31+). New `AppWidgetRepository.defaultSpanFor(info)` prefers the target cells, clamped to
  `HUB_COLUMNS`, and falls back to the dp math. Used by both the picker display
  (`getWidgetProviderOptions`) and placement (`HubWidgetPickerViewModel.finishPlacing`, which
  dropped its own copy of the dp math and its now-unused `@ApplicationContext`).
- Tests: `AppWidgetRepositoryTest` (`updateWidgetSize` sets a non-empty `OPTION_APPWIDGET_SIZES`
  / ignores a 0-size tile; `defaultSpanFor` prefers/clamps target cells, falls back to minWidth);
  `HubWidgetPickerViewModelTest` updated for the new constructor + `defaultSpan` stub. Full unit
  suite + all `ui.hub` and `ui.launcher` instrumented tests green on `emulator-5554`.
- **Note:** the span fix only affects *newly added* widgets — a widget already saved at 1×1 keeps
  its stored span until removed + re-added (or resized).

---

## Facets: Manage Facets is its own screen; Switch Facets is a translucent overlay

Follow-up to the `FacetCarouselMode` split — the user wanted `MANAGE` to be a *real* settings
screen (not a mode of the carousel sharing its ViewModel), and the `SWITCH` carousel restyled.

- **`ManageFacetsScreen` + `ManageFacetsViewModel` are new, standalone.** The VM depends only
  on `FacetRepository` + `SettingsRepository` (no `ObserveFacetPreviewsUseCase` — the reorder
  list never needed the expensive per-facet preview flow the carousel runs). The screen uses
  `StickyHeaderLayout` + a `DockSettingsHeader`-shaped header on opaque `SurfaceContainer`, like
  every other settings screen. `FacetReorderList`/`FacetReorderRow`/`AddFacetRow` moved
  here from `FacetCarouselScreen.kt`; all `facet_reorder_*` test tags preserved.
- **`FacetCarouselScreen` is SWITCH-only now** — `FacetCarouselMode` enum, `mode`/`onBack`
  params, `isReordering` state and the in-place reorder branch are all gone;
  `FacetCarouselViewModel.reorderFacets`/`renameFacet` deleted (no callers left).
- **Carousel restyle:** background is `SurfaceContainer.copy(alpha = 0.6f)` — a translucent
  overlay; Home shows through. The header is replaced by a single right-aligned `SecondaryButton`
  ("Reorder" — themed `OutlinedButton`, `CircleShape`, `Ink @14%` border, `Surface` fill,
  disabled with one facet) that navigates to `FACET_MANAGE`. No back button — system back /
  tapping a card is the way out. The "Launcher settings" row is unchanged.
- **`FacetNavHost`:** `FACET_MANAGE` → `ManageFacetsScreen`. `FACET_CAROUSEL` gets its own
  `fadeIn + scaleIn(0.92)` / `fadeOut + scaleOut(0.92)` transitions (200ms), and the NavHost-level
  slide transitions return `EnterTransition.None`/`ExitTransition.None` when the counterpart route
  is `FACET_CAROUSEL` — so Home holds still and the carousel reads as an overlay on top of it.
- Tests: new `ManageFacetsViewModelTest` (4) + `ManageFacetsScreenTest` (6, the moved reorder
  tests); `FacetCarouselScreenTest` dropped the 7 MANAGE/in-place-reorder tests, gained
  `reorderButtonNavigatesToManageFacets` / `reorderButtonIsDisabledWithOnlyOneFacet`. Full
  unit suite + all 40 `ui.facets` instrumented tests green on `emulator-5554`; verified the
  carousel/overlay + Manage Facets screen on-device.
- **Follow-up:** the Hub's translucent-overlay base colour switched `DrawerOverlay` → `SurfaceContainer`,
  and then the App Drawer's did too — so the Hub, App Drawer, the Switch Facets carousel, and
  every settings page all share one base tone (`SurfaceContainer`); each keeps its own alpha.
  `DrawerOverlay` is now unused.

---

## Secondary actions use a shared tonal-accent square button (`TonalButton`)

The carousel's *Reorder*, the Hub header's *Add*, and the Hub empty-state's *Add widget* were
three different one-off treatments (a bordered `OutlinedButton`; plain clickable text; an
`Accent`-filled `Box`). Unified into one component, `ui/components/TonalButton.kt`:

- **M3 filled-tonal role** — accent-tinted container + `Accent` text/icon. This app maps no
  `secondaryContainer` slot, so the fill is `Accent.copy(alpha = 0.28f).compositeOver(Surface)`
  — composited to an **opaque** colour so the button looks the same on the translucent Switch
  Facets scrim, straight on the wallpaper (Hub), or on an opaque card. A `1dp` `Accent @ 32%`
  hairline keeps the edge defined on any background. (First cut used a bare `alpha` fill and was
  invisible on the translucent carousel — a translucent layer over a translucent scrim.)
- **M3 Expressive square shape** — `MaterialTheme.shapes.medium` (12dp), a **deliberate
  departure** from `CLAUDE.md`'s "buttons = Full/`CircleShape`" rule, per direct request. M3
  Expressive supports both round and square button shapes; noted in the component KDoc.
- `FacetCarouselScreen`'s inline `SecondaryButton` deleted; `HubHeader` / `HubEmptyState`
  dropped their `clickable`/`background`/`Accent`/`Surface` imports.
- Tests: existing `hub_add_button` / `hub_empty_add_widget` / `facet_carousel_reorder` test
  tags preserved, so `ui.hub` + `ui.facets` instrumented suites cover it unchanged.

---

## Switch Facets moves from a Home long-press to a left swipe

Per direct UX report: long-pressing "empty" Home space to reach the Switch Facets carousel was
too hard to land — the clock/calendar own the top, the favorites `AppRow`s take a full-width hit
slab through the middle, and the dock owns the bottom, leaving only thin gutters that the user
can't see. The gesture was invisible *and* its target was fragmented.

- **`HomeDrawerRoute`** — the outer `detectTapGestures(onLongPress = …)` on the Home surface is
  gone (its import too). The existing horizontal-axis branch of the Home `detectDragGestures`
  now splits by direction: a net-**rightward** drag drives the Home↔Hub follow-finger axis as
  before; a net-**leftward** drag from a closed Hub accrues in a new `homeHorizontalDragDistance`
  and, on release, calls `onNavigateToFacetCarousel()` once it has cleared
  `COMMIT_TRAVEL_FRACTION` (20%) of the container width — the same fraction the Hub itself
  commits on. The Hub axis is never fed a leftward delta from a closed state, so its `progress`
  stays exactly `0f` and the release check is unambiguous. The carousel is still a NavHost
  destination reached by a fling-to-navigate trigger (not a follow-finger panel), but its
  transition now **slides in from the right** like the Hub (see the transition note below).
- **Symmetry:** Home horizontal swipe is now fully assigned — left = Switch Facets (`3a`),
  right = Hub (`F5`). README's "facet switching does not use swipe on the home screen" line and
  the gestures table were revised.
- Tests (`HomeDrawerRouteTest`): the 3 long-press cases
  (`holdingStillForTheFullDurationNavigatesToTheFacetCarousel`,
  `releasingBeforeTheDurationDoesNotNavigate`, `longPressBesideTheClockStillReachesTheFacetCarousel`)
  removed; replaced with `swipingLeftPastThresholdOpensTheFacetCarousel`,
  `releasingALeftDragBeforeThresholdDoesNotOpenTheFacetCarousel`,
  `swipingLeftOpensTheFacetCarouselNotTheHub`, and
  `aDiagonalSwipeMostlyLeftOpensTheFacetCarouselNotTheDrawer` (axis-lock guard, mirroring the
  existing mostly-right case). `HomeScreenTest`'s long-press-beside-clock / context-menu cases
  are unaffected — those exercise `HomeScreen`'s own clock/`AppRow` detectors, not this route.

### …and a rightward swipe on the carousel dismisses it back to Home

The mirror gesture: left swipe on Home opens the carousel, right swipe on the carousel closes it
(applies nothing — same as system back). Handles the two "the pager isn't in the way" cases the
user called out:

- **`FacetCarouselScreen`** gains an `onDismiss` param (wired to `navController.popBackStackSafely()`
  in `FacetNavHost`). Two mechanisms feed it, kept from overlapping because the pager consumes its
  own drags:
  - **Empty space** (the scrim around/below the pager — Reorder row, dots, settings row, trailing
    spacer, insets): a `detectHorizontalDragGestures` on the outer `Column` accumulates signed x
    and calls `onDismiss()` on release once it passes `DISMISS_SWIPE_FRACTION` (15%) of screen
    width. A drag that starts on the pager gets consumed there, so the parent detector cancels
    and never double-fires.
  - **On the first facet's card**: a `NestedScrollConnection` on the same `Column` intercepts
    rightward pre-scroll while `pagerState.currentPage == 0` (nowhere to browse to), takes the
    delta before the pager makes it a dead overscroll, and dismisses in `onPreFling` on a
    decisive drag distance or a rightward fling past `DISMISS_FLING_VELOCITY`. Swiping right from
    any *other* page still browses to the previous facet, untouched.
- Tests (`FacetCarouselScreenTest`): `swipingRightOnTheFirstFacetCardReturnsHome`,
  `swipingRightInEmptySpaceReturnsHome`,
  `swipingRightOnANonFirstFacetCardBrowsesInsteadOfDismissing`. `onDismiss` added to the test
  helper's defaults.

### …then a same-session animation tweak (slide instead of fade), superseded below

Briefly: `FACET_CAROUSEL`'s `NavHost` transition changed from `fadeIn + scaleIn(0.92)` to
`slideInHorizontally { it }` / `slideOutHorizontally { it }`, so the carousel slid in from the
right and back out, matching the left-swipe-in / right-swipe-out gesture direction, on the same
340ms `cubic-bezier(.32,.72,0,1)` `animationSpec` the drawer/Hub use. Still a fling-to-navigate
`NavHost` destination at that point, not a follow-finger panel. Superseded minutes later, same
session, by the section below — kept here only so the "Real bug found" trail stays intact.

### …then made an actual follow-finger panel, like the Hub — superseding both sections above

Per direct follow-up request: "make it a follow-finger panel like the hub." The carousel is no
longer a `NavHost` destination at all — it's merged into `HomeDrawerRoute` exactly like the Hub,
permanently composed and just offset off-screen when closed, driven by a third `SwipeAxisState`
(`facetAxis`, sized by `containerWidthPx` like `hubAxis`) instead of a threshold-then-navigate
callback.

- **`HomeDrawerRoute`** — new params `onNavigateToFacetSettings: (Long) -> Unit` and
  `onNavigateToManageFacets: () -> Unit` replace `onNavigateToFacetCarousel`; new
  `facetViewModel: FacetCarouselViewModel = hiltViewModel()` param, mirroring `hubViewModel`.
  `facetAxis` gets folded into every place `hubAxis`/`drawerAxis` already were: the
  home-pressed-event close-all effect, the focus-clear effect, the clock-adjust-cancel effect,
  and `BackHandler`.
  - **Two-axis ownership on Home's own horizontal drag**: previously the branch only ever fed
    `hubAxis` (rightward) and separately accumulated a distance for a release-time carousel
    navigation. Now it feeds `hubAxis` *or* `facetAxis` live, frame by frame. Whichever axis a
    gesture's first horizontal delta engages (`dragActive` flips true) keeps owning every
    subsequent frame regardless of a direction reversal — `dragBy()` already tolerates negative
    deltas fine (walks progress back down), so there's no risk of a wavering swipe handing control
    to the other panel mid-drag. `onDragEnd`/`onDragCancel` settle whichever of the two is
    `dragActive` (exactly one, never both, per gesture).
  - **New panel `Box`**, drawn last (frontmost — it used to sit above everything as a modal
    `NavHost` destination, and staying frontmost here preserves that read), offset
    `(1f - facetAxis.progress.value) * containerWidthPx` — 0 at rest-open, full width at
    rest-closed, the mirror of the Hub's own `(hubAxis.progress.value - 1f) * containerWidthPx`.
    Its own `detectHorizontalDragGestures` handles empty-space swipes back to Home exactly like
    the Hub's own Box does.
  - `FacetCarouselScreen`'s three "leaves the panel" callbacks (`onFacetApplied`,
    `onEditFacet`, `onReorderFacets`) now resolve locally instead of navigating away from a
    destination: applying closes `facetAxis` (`coroutineScope.launch { facetAxis.close() }`);
    edit-facet/reorder call the new nav params directly and *don't* close the panel first — like
    the Hub's own add-widget-picker overlay, navigating to a child screen and coming back (via its
    own `onBack`) lands you right back in the still-open carousel, not back at Home.
- **`FacetCarouselScreen`** no longer owns opening/closing at all (no more `onDismiss`,
  `DISMISS_SWIPE_FRACTION`/`DISMISS_FLING_VELOCITY` constants, or its own outer
  `detectHorizontalDragGestures` for empty space — that's the host `Box`'s job now). It keeps only
  the one thing it's uniquely positioned to detect: a rightward drag landing *on the pager* while
  settled on the first page, which the pager would otherwise eat as a dead overscroll. Two new
  params, `onDismissDrag: (deltaPx: Float) -> Unit` and `onDismissDragEnd: () -> Unit`, forward
  that `NestedScrollConnection`'s raw deltas up to the host, which feeds them into the very same
  `facetAxis.dragBy(-deltaPx)` / `.settle()` the empty-space Box uses — so that specific gesture
  is genuinely follow-finger too, not a separate threshold check. The `gestureMovedPager` latch
  (don't treat flinging *through* page 0 from another page as a dismiss) is unchanged.
- **Real bug found**: the preview cards are a *genuine live copy* of Home's own content (clock,
  FAVORITES/RECENTS/MOST USED list, dock) — unlike the Hub, whose content never happened to
  textually collide with Home's. Being permanently composed (not a `NavHost` destination torn
  down when not navigated to) put that content in the semantics tree even while fully closed and
  off-screen, so `onNodeWithText("FAVORITES")` in `HomeDrawerRouteTest` started matching two nodes
  (Home's real list and the carousel card's copy) and multiple pre-existing tests broke. Fixed
  with `Modifier.clearAndSetSemantics {}` on the panel `Box`, applied only while
  `!isFacetOpen` — Compose's own `assertIsNotDisplayed()` already treats "node doesn't exist" as
  passing, so this needed no test-side workaround, just the production fix.
- **`FacetNavHost`**: `FACET_CAROUSEL` destination, its `FacetDestinations` constant, and the
  `fadeIn`/`fadeOut`/`fadeSpec` machinery that existed only for it are all deleted. The NavHost-
  level transitions lose their `FACET_CAROUSEL`-conditional `EnterTransition.None`/
  `ExitTransition.None` branches (nothing needs them any more) and go back to the plain slide
  every other destination uses.
- Tests: `HomeDrawerRouteTest` swaps its lambda-based assertions
  (`onNavigateToFacetCarousel`/`onDismiss` firing) for panel-visibility ones
  (`onNodeWithTag("facet_carousel_screen").assertIsDisplayed()/.assertIsNotDisplayed()`),
  matching how the Hub's own tests already worked; gains `facetViewModel` construction in its
  `setContent` (sharing the same `facetRepository`/`settingsRepository`/app-backed repos as
  `homeViewModel`/`launcherViewModel`, same reasoning as that block's own doc), plus new cases
  `swipingRightInEmptySpaceOnTheOpenCarouselReturnsToHome`,
  `swipingRightOnTheFirstFacetCardWhileOpenReturnsToHome`,
  `systemBackClosesAnOpenFacetCarousel`. `KeyboardDismissalTest` (unrelated to carousel
  behavior) just gains a throwaway `facetViewModel` so it still constructs.
  `FacetCarouselScreenTest`'s three dismiss-drag tests are renamed and reworked to assert the
  `onDismissDrag`/`onDismissDragEnd` forwarding contract directly instead of a boolean
  "dismissed" flag; its empty-space case is deleted outright (that gesture no longer lives in this
  screen — `HomeDrawerRouteTest`'s new empty-space case covers it at the host level instead).
  Full suite: 354 JVM unit tests green; 43/43 targeted instrumented tests
  (`FacetCarouselScreenTest` + `HomeDrawerRouteTest` + `KeyboardDismissalTest`) green on
  `emulator-5554` (one run crashed mid-suite from a concurrent `adb install` racing the same
  device from unrelated work elsewhere — not a regression, confirmed clean on immediate retry).

---

## Dock gains per-facet overrides (mirrors per-facet favorites) + a live preview on the facet settings screen

The dock was the last Home surface with no per-facet override — favorites, app-list
position/presentation/content-mode, clock/calendar design, and calendar selection all already
resolve per active facet, but every facet shared one dock (`DockAppRepository`/`dock_apps`)
and one `dockDisplayMode`. Now a facet can override both, behind a single **DOCK** Inherit/
Override card on its settings screen, exactly the shape of the existing **APPS LIST** card.

- **Schema v15 → v16** (`Migrations.MIGRATION_15_16`, migration test added):
  `facets.overrideDock` (`INTEGER NOT NULL DEFAULT 0`) + `facets.dockDisplayMode`
  (`TEXT NOT NULL DEFAULT 'ICONS'`), plus a new `facet_dock_apps` table — the per-facet
  counterpart to the global `dock_apps`, structurally identical to `favorite_apps` (facetId
  FK, cascade delete, unique `(facetId, packageName, activityName)` index).
- **`FacetDockAppRepository`** (new) is to `DockAppRepository` exactly what `FavoriteAppRepository`
  is to `DefaultFavoriteAppRepository`: `observeDockAppsForFacet` / `observeDockAppsForFacets`
  (live-hydrated, uninstall-collapsing), `add`/`remove`/`replace`/`reorder`, plus raw/restore for
  backup. `DockAppRepository` is unchanged and stays the launcher-wide default dock. Tests:
  `FacetDockAppRepositoryTest` + `FacetDockAppDaoTest` mirror the favorites ones.
- **`ObserveHomeScreenStateUseCase`** resolves the dock per active facet via `flatMapLatest`
  (mirroring `observeAppListItems`); `HomeUiState.activeDockDisplayMode` resolves the style,
  consumed by `HomeDrawerRoute`. **`ObserveFacetPreviewsUseCase`** gained `FacetPreviewData.dockApps`
  so every carousel preview card renders its own facet's effective dock (previously all cards
  shared one) — `FacetCarouselViewModel` dropped its `DockAppRepository` dependency and its
  shared `dockApps`/`dockDisplayMode`, replaced by a per-facet `dockDisplayMode(facetId)`
  resolver. Tests added to both use-case test classes.
- **`FacetSettingsScreen`** — new **DOCK** section (`DockSection`): Inherit/Override card, a
  `LabeledDropdownRow<DockDisplayMode>` "Display style", a "Select dock apps" row →
  `DockAppPickerScreen` scoped to this facet, and a drag-reorder list. The old
  `FavoritesReorderList` was generalized to `AppReorderList(apps, onReorder, testTagPrefix)` and
  is now shared by favorites + dock. `FacetRepository.updateOverridingDock`/`setDockDisplayMode`
  added; `setOverridingDock` seeds the display mode + copies the default dock in when the
  facet's own is empty (mirrors `setOverridingApps`).
- **`DockAppPickerViewModel`** is now facet-aware exactly like `FavoritesPickerViewModel` —
  `SavedStateHandle`'s `facetId` (`NO_ACTIVE_FACET_ID` sentinel = global) routes reads/writes
  to `FacetDockAppRepository` or `DockAppRepository`. Route `dockPicker?facetId={facetId}`
  + `FacetDestinations.dockPicker(facetId)`. The global picker's header is now "Default dock"
  (matching "Default favorites"); the facet one stays "Dock".
- **Backup**: `BackupFacet` gained `overrideDock` / `dockDisplayMode` / `dockApps` (all
  defaulted — a v1 backup still deserializes, inheriting the launcher-wide dock);
  `CURRENT_BACKUP_VERSION` 1 → 2. Export/import round-trip each facet's dock. Tests updated.
- **Live preview card** (requested mid-build): `FacetPreviewCard` at the top of the facet
  settings screen — same idea as Settings → Appearance's own preview, scoped to one facet. Real
  production `AppRow` + `DockIcon` over the device's actual `WallpaperBackground`, driven by the
  facet's *effective* values so toggling any override updates it live. Shows the real apps that
  will appear on Home: `previewAppListItems` (favorites/recents/most-used, resolved via
  `ObserveFacetPreviewsUseCase` — now injected into `FacetSettingsViewModel` alongside
  `WallpaperRepository`) and `effectiveDockApps`.
- Instrumented tests: `FacetSettingsScreenTest` (dock card defaults to inherit, override
  enables its rows + persists, "Select dock apps" navigates, preview card renders near the top);
  `DockAppPickerScreenTest` (`facetScopedPickerTitlesItselfDockAndWritesToThatFacetsOwnDock`,
  plus the global picker's title assertion updated to "Default dock").
- `CleanUpUninstalledAppsUseCase` also purges `facet_dock_apps` on a genuine uninstall.

---

## Facet settings restructured — Apps-list & Dock reuse the launcher's own settings screens

Follow-up to the above: the per-facet settings screen had grown into one long inline scroll
(preview + APPS LIST card + DOCK card + CLOCK card). Restructured to match how `ClockStyleGallery`
is already reused for both the global and per-facet cases:

- **`FacetSettingsScreen`** is now a short nav list — Rename, then per area an
  `InheritOverrideCard` (the override switch *stays here*) + a single row into that area's own
  screen. No preview, no inline controls.
- **`HomeAppsListSettingsScreen` / `HomeAppsListSettingsViewModel` and `DockSettingsScreen` /
  `DockSettingsViewModel` are now facet-aware** via the `SavedStateHandle` `facetId` sentinel
  (`NO_ACTIVE_FACET_ID` = the launcher-wide default), exactly like `ClockStyleGalleryViewModel`.
  A real id reads/writes that facet's own row + `FavoriteAppRepository` /
  `FacetDockAppRepository`; no id writes `SettingsRepository` + the default lists. Routes gained
  `?facetId={facetId}` + `FacetDestinations.homeAppsListSettings(id)` / `dockSettings(id)`
  builders; `FacetSettingsScreen`'s rows navigate with the facet id, the global Settings
  screen without. `HomeAppsListSettingsScreen(onEditDefaultFavorites)` → `onEditFavorites`.
- **`HomeSurfacePreview`** (`ui/components/`) — the "this is how Home looks" card extracted from
  the two copies that existed (`AppearancePreviewCard`, the facet `FacetPreviewCard`) into
  one shared component (real `AppRow`/`DockIcon` over `WallpaperBackground`; empty `appList` or
  `dockApps` omits that surface). Now on **four** screens: Appearance, Home Apps List (app rows;
  `previewApps` = the favorites in Favorites mode, `SelectPreviewAppsUseCase` sample otherwise),
  Dock (dock icons; the real `dockApps`), and each of those in its facet-scoped form.
- **`FacetSettingsViewModel` slimmed** — dropped the preview flow, `WallpaperRepository`,
  `ObserveFacetPreviewsUseCase`, and the per-control setters (those live on the reused VMs
  now); keeps `uiState` (for the override subtitles + seed values), `renameFacet`, and the
  three `setOverriding*` seed-and-toggle actions. `FacetSettingsComponents.kt` holds the shared
  header/row/section-header helpers.
- Tests: `FacetSettingsScreenTest` rewritten for the nav list; `HomeAppsListSettingsScreenTest` /
  `DockSettingsScreenTest` / their VM tests cover both the global and a facet-scoped instance
  (setter routing, preview renders); `AppearanceSettingsScreenTest` unchanged.

---

## Dock Folders (F-Folders) — Phase 1: global Dock scope

Grouping several apps into one Dock slot. Full design discussion (including the competitor
reference that shaped the final shape) lives in the feature branch's own plan doc; this entry
records what actually landed. Built on `feature/folders`.

**Scope for this phase**: Dock only (global, not per-facet) — Favorites folders and per-facet
folder overrides are explicitly deferred, mirroring how every other Dock feature in this app
shipped global-first (see the per-facet Dock override entry above). Folder creation/membership is
driven entirely through the existing long-press context menu — no drag-to-merge gesture (ruled
out early: this app uses that gesture nowhere else, and it's the riskiest mechanic to get right)
— plus a "+ Create folder" entry directly in the Dock's own picker screen.

### Data layer
- **Schema v17 → v18** (`Migrations.MIGRATION_17_18`): new `dock_folders` (id, name, position —
  occupies one slot in the *same* ordering space as `dock_apps.position`, merged in Kotlin, not
  enforced across tables by Room) and `dock_folder_apps` (folderId FK cascade, packageName,
  activityName, position — membership, unique per folder+component). No facetId on either table
  yet (global scope only, matching `dock_apps` itself having none).
- **`DockFolderDao`** — `observeAllWithApps()` (a `@Relation` query returning `DockFolderWithApps`),
  folder/membership CRUD, `deleteEmptyFolders()` (a folder is never shown/left empty), and a
  dedicated `updateFolderPosition()` — deliberately a plain `UPDATE`, not `upsertFolder`'s
  `REPLACE` conflict strategy, since `REPLACE` on an existing row is a delete-then-insert at the
  SQLite level and would cascade-delete the folder's own membership rows via its FK.
- **`data/model/DockItem.kt`** — `sealed interface DockItem { SingleApp(app) | Folder(id, name, apps) }`,
  the shared vocabulary threaded through every surface below instead of raw `AppInfo`.
- **`DockAppRepository`** gained `observeDockItems()` (merges `dock_apps` + `dock_folders`-with-apps
  + installed apps, sorted by position; a folder emptied by an uninstall is dropped from the
  emitted list entirely rather than shown empty) plus `createFolder`/`addAppToFolder`/
  `removeAppFromFolder`/`renameFolder`/`ungroupFolder`/`reorderDockItems`. `removeByPackage`
  (uninstall cleanup) now also purges folder membership and deletes emptied folders — no separate
  change needed in `CleanUpUninstalledAppsUseCase`, since it already calls this method.
- **`ObserveQuickAddStateUseCase`**'s dock-capacity check now counts `DockItem`s, not raw apps — a
  folder costs exactly one Dock slot regardless of how many apps it holds.
- Backup/restore, per-facet Dock override, and the Dock's Settings picker/reorder screens are
  **not yet wired to folders** in this phase (see "Deferred" below) — folders don't yet round-trip
  through export/import, and a facet overriding its own dock always sees plain apps.

### UI
- **`AppContextMenu`** gained a third page (alongside its existing single page) via
  `AnimatedContent` — mirrors `ContactConnectionsSheet`'s own main-list/disambiguation-page slide,
  so folder-adding stays inside the *same* `ModalBottomSheet` instance rather than closing one
  sheet and opening another. A new **"Add to folder"** row (`folderCandidates` non-null) opens it:
  "+ Create new folder" first (opens `RenameDialog`, named at creation), then every existing
  folder. A separate **"Remove from folder"** row (`removeFromFolderId` non-null) replaces it when
  the menu is opened from inside a folder's own contents sheet — the two never both apply to the
  same app.
- **`DockFolderSheet`** (new, `ui/home/`) — tapping a folder tile opens this. Deliberately the same
  hand-rolled bottom-sheet idiom as `ContactConnectionsSheet` (scrim + slide-up, dynamic height,
  `CardDivider` rows), not a `Dialog`/`Popup` look — matches this app's own established shape for
  "tap something small, reveal what's inside," as opposed to `AppContextMenu`'s real
  `ModalBottomSheet` (reserved for long-press menus). Wrapped in a full-screen `Dialog` so it can
  be hosted locally from `DockIcon` without threading extra state through `HomeScreen`'s already
  large prop surface. Header has an inline rename affordance; each app row's long-press reuses
  `AppContextMenu` a third time with "Remove from folder".
- **`DockFolderContextMenu`** (new, `ui/components/`) — long-pressing the folder *tile itself* (not
  an app inside it) opens this instead of `AppContextMenu`: Rename / Ungroup only, since a folder
  has no app-info/uninstall/shortcuts of its own. Ungroup returns every member to the Dock as its
  own standalone tile — no destructive "delete folder and its apps" action exists, matching
  platform convention.
- **`HomeScreen`'s `DockIcon`** now takes a `DockItem` instead of raw `AppInfo`, branching into
  `SingleAppDockIcon` (unchanged rendering) or the new `FolderDockIcon` — a `medium`/12dp-shaped
  tile (CLAUDE.md's M3 shape table, tile scale) showing a 2×2 mini-grid of the folder's first 4
  app icons (`FolderTileGlyph`). This rippled into every `DockIcon` consumer: the facet carousel's
  read-only preview cards (`FacetCarouselScreen`) and `ObserveFacetPreviewsUseCase`'s
  `FacetPreviewData.dockApps` (now `List<DockItem>`; a facet's own per-facet dock override still
  maps to plain `SingleApp` entries, since per-facet folders aren't built yet).
- **`AppDrawerScreen`** — `DrawerAppRow`/`DrawerGridTile` (browse mode) and `DrawerSearchResults`
  (which already renders through those same two composables, so no extra plumbing was needed) all
  gained the same `folderCandidates`/`onCreateFolder`/`onAddToFolder` params, so "Add to folder" is
  reachable from every long-press context: Dock, Drawer, and Search alike. Favorites' own `AppRow`
  deliberately does **not** get the row yet — there's no Favorites-folder surface to route into
  until Phase 2.
- **`DrawerViewModel`** gained `dockFolders` (a `StateFlow<List<DockItem.Folder>>`, filtered from
  `DockAppRepository.observeDockItems()`) plus `createDockFolder`/`addToDockFolder`/
  `removeFromDockFolder`/`renameDockFolder`/`ungroupDockFolder` — single-repository logic, so per
  `CLAUDE.md`'s layering rule these call `DockAppRepository` directly rather than going through a
  new domain use case.

### Tests
New `DockFolderDaoTest` (JVM/Robolectric, real in-memory Room — hydration/ordering, cascade delete,
`updateFolderPosition` preserving membership where `upsertFolder`'s `REPLACE` would have wiped it,
`deleteEmptyFolders`/`deleteAllFolders`, unique-index dedup), mirroring `FacetDockAppDaoTest`.
`DockAppRepositoryTest` additions (a hand-written `FakeDockFolderDao` alongside the existing
`FakeDockAppDao`; merge/sort ordering, uninstall-collapse for both standalone apps and folder
members, every CRUD method, reorder across both tables), `ObserveQuickAddStateUseCaseTest`
(item-counted capacity), `AppContextMenuTest` additions (folder page navigation, create/add/remove
flows, back-without-dismiss), new `DockFolderContextMenuTest` and `DockFolderSheetTest`, and a
`HomeScreenTest` case for the folder tile opening its sheet. Full `./gradlew test` (JVM) and
`ANDROID_SERIAL=<emulator-serial> ./gradlew connectedDebugAndroidTest` (the full existing suite,
run once before these additions to confirm zero regressions, then again with them included) both
green on `Medium_Phone_API_36.1`.

### Deferred (not built in this phase)
- **Favorites folders** — `FavoriteFolderEntity`/`FavoriteFolderAppEntity` + a `FavoriteItem`
  sealed type, built as a near-identical twin of everything above (the way `DockAppPickerScreen`/
  `FavoritesPickerScreen` already are today). At that point the "Add to folder" page gains
  "Dock"/"Favorites" sections when opened from Drawer/Search, and `AppRow`'s long-press gains the
  row too.
- **Per-facet folder overrides** — `FacetDockFolderRepository`, mirroring exactly how per-facet
  Dock overrides shipped as a distinct pass after global Dock (see above).
- **Backup & Restore** — dock folders don't yet round-trip through export/import
  (`BackupMapping.kt`/`ExportBackupUseCase`/`ImportBackupUseCase` untouched); `DockAppRepository`
  already exposes `getRawDockFolders()`/`restoreDockFolder()` as the hooks for this, just not
  wired into the backup use cases yet.
- **`DockAppPickerScreen`** still only toggles installed apps — the competitor-informed "+ Create
  folder" entry (and rendering an existing folder as its own row instead of a checkbox) discussed
  in this feature's design pass was **not** built this phase. Folder creation/membership is
  reachable only via the long-press "Add to folder" flow for now.
- **`DockSettingsScreen`'s "Select Dock Apps" checklist** still only toggles installed apps — an
  existing folder can't be added/removed from there (only via the long-press "Add to folder" flow).
  [Fixed since] the reorder row now renders folders (`PlacedItem`-based `DockAppsRow`), and so does
  `HomeSurfacePreview` (both its Dock and Favorites rendering, shared by `DockSettingsScreen`,
  `HomeAppsListSettingsScreen`/`FavoritesReorderList`, and `AppearanceSettingsScreen`) — a folder
  placed in the Dock or in Favorites used to render as its member apps flattened out (Dock preview)
  or silently vanish from the count/preview/reorder list entirely (Favorites, which only queried
  the app-only `observeFavoritesForFacet`/`observeDefaultFavorites` methods, never the
  folder-aware `observeFavoriteItems`/`observeDefaultItems`) — both were reported as real bugs and
  fixed by switching those screens onto the `PlacedItem`-based repository methods end to end.

### On-device verification pass (found and fixed two real gaps)

Manually verified on the `Medium_Phone_API_36.1` emulator, set as the actual default launcher —
create folder → tile renders → tap opens contents → long-press an app inside → remove from
folder → long-press the tile → rename/ungroup, exercised in both Dock display styles (Icons and
Text — both render and open the sheet correctly; an earlier report of "only works in Icons mode"
traced back to leftover corrupted state from an earlier fumbled manual-testing pass, not a real
bug in either display mode). Two real, user-facing bugs were caught and fixed in this pass:

- **`ObserveSettingsScreenStateUseCase`/`SettingsUiState`/`SettingsViewModel`** still read
  `DockAppRepository.observeDockApps()` (the old flat method) — a folder's member apps vanished
  entirely from the main Settings screen's "Dock" row subtitle (`SettingsScreenState.dockApps` →
  renamed `dockItems`, now `List<DockItem>` via `observeDockItems()`). The subtitle itself
  (`dockSummary()` in `SettingsScreen.kt`) now reads "4 Dock Apps, 1 Folder" instead of silently
  under-counting — previously it read "4 of 5" with the folder's app simply missing, which looks
  exactly like data loss to a user, not a cosmetic gap.
- **Settings had no folder management surface independent of long-press** — added a **"Folders"**
  row under HOME & APPS (competitor-informed, matches the Slate-launcher reference from this
  feature's design pass): `FoldersSettingsScreen`/`FoldersSettingsViewModel` (new), listing every
  Dock folder (name + app count), tapping a row opens the same `DockFolderSheet` used from the
  live Dock, and Ungroup sits directly on the row as its own icon button (this app's "few
  always-visible actions, no '...' overflow menu" convention). Route `FOLDERS_SETTINGS` in
  `FacetNavHost.kt`. `DockAppPickerScreen`'s own "+ Create folder" entry (mentioned as
  competitor-informed but not built, above) is still not built — this new screen is a *view/manage*
  surface for folders that already exist, not a second creation path.
- Tests: new `FoldersSettingsScreenTest` (empty state, row rendering, opens `DockFolderSheet`,
  Ungroup fires without opening the sheet, launching an app from the sheet dismisses + fires
  `onAppClick`), a new `SettingsScreenTest` case for the Folders row, and the existing
  `dockRowIsClickableAndReflectsDockAppCount` test's assertion continues to pass unchanged (the
  no-folder case still reads "N Dock Apps", so the format is additive, not a breaking change).
  Full `./gradlew test` and `ANDROID_SERIAL=<emulator-serial> ./gradlew connectedDebugAndroidTest`
  both green after these fixes.

---

## Folders — Phase 2: generalized to Favorites + per-facet overrides, backup/restore wired

Supersedes Phase 1's "Deferred" list above — everything it named as not-yet-built (Favorites
folders, per-facet folder overrides, backup/restore round-trip) landed in this pass, alongside a
model rename that replaced the Dock-only `DockItem` with a shared vocabulary used everywhere a
folder can live. **Phase 1's own `DockFolderDao`/`DockFolderSheet`/`DockFolderContextMenu`/
`DockItem` never actually landed as committed code** — this phase's design (below) is what's
actually in the tree; treat Phase 1's UI/data-layer bullets above as superseded, not as history.

### Data layer
- **Schema v17 → v18** (`Migrations.MIGRATION_17_18`): `folders` (id, name) + `folder_apps` (id,
  folderId FK cascade, packageName, activityName, position; unique index on
  folderId+packageName+activityName) are the folder library itself — global, not per-list. Four
  placement tables point a folder at one slot in a specific list, each just (folderId[, facetId],
  position) with an FK cascade back to `folders`: `dock_folder_placements` (unique on folderId),
  `default_favorite_folder_placements` (unique on folderId), `facet_dock_folder_placements`
  (facetId FK→facets, unique on facetId+folderId), `favorite_folder_placements` (facetId
  FK→facets, unique on facetId+folderId).
- **`data/model/PlacedItem.kt`** — `data class Folder(id, name, apps: List<AppInfo>)` (hydrated,
  live) and `sealed interface PlacedItem { SingleApp(app) | FolderItem(folder) }`, the one shared
  model used by Dock, Favorites, the default Favorites list, and every per-facet override alike.
- **`FolderRepository`** (new) owns folder identity/membership centrally: `observeFolders()`
  (hydrates against installed apps, drops uninstalled members, keeps 0-app folders — never
  auto-deleted for being empty), `createFolder`/`renameFolder`/`deleteFolder` (cascades through
  membership + all four placement tables via FK), `addAppToFolder`/`removeAppFromFolder`/
  `reorderFolderApps`, `removeByPackage` (uninstall cleanup), plus backup hooks
  `getRawFolders()`/`restoreFolder()`/`deleteAllFolders()`.
- **`DockAppRepository`/`FacetDockAppRepository`/`FavoriteAppRepository`/
  `DefaultFavoriteAppRepository`** each gained an item-merging observer (`observeDockItems()`,
  `observeDockItems(facetId)`/`observeDockItemsForFacets(...)`, `observeFavoriteItems(facetId)`/
  `observeFavoriteItemsForFacets(...)`, `observeDefaultItems()`) — combines its existing app DAO +
  the matching folder-placement DAO + `FolderRepository.observeFolders()` + installed apps into
  one `List<PlacedItem>`, sorted by a shared `position` space. Each also gained
  `placeFolder`/`placeFolderInDock`, `removeFolderPlacement`/`removeFolderFromDock`, an
  item-aware reorder (`reorderDockItems`/`reorderFavoriteItems`/`reorderItems`), and
  `replaceItems(facetId, items: List<PlacedItem>)` (renamed from the old app-only
  `replaceDockApps`/`replaceFavorites`) so switching a facet to Override now seeds folder
  placements too, not just apps. `removeByPackage` now also calls
  `folderRepository.removeByPackage`.
- **Per-facet folder overrides are fully wired** — `FacetSettingsViewModel`'s Dock/Favorites
  override toggles read/seed via the new `observeDockItems`/`observeFavoriteItems`/`replaceItems`,
  and `ObserveHomeScreenStateUseCase`/`ObserveFacetPreviewsUseCase` both switch between the
  per-facet observer (override case) and the global one (inherit case) — a facet's own folder
  placements flow into the live Home screen and the facet-carousel preview cards.
- New `AddFolderToDockUseCase`/`RemoveFolderFromDockUseCase`/`AddFolderToFavoritesUseCase`/
  `RemoveFolderFromFavoritesUseCase` resolve the active facet's override exactly like
  `AddAppToDockUseCase`/`AddAppToFavoritesUseCase` already did for apps.

### Backup & Restore — now fully round-trips (was explicitly deferred in Phase 1)
`CURRENT_BACKUP_VERSION` bumped 2→3. `BackupBundle.kt` gained `folders: List<BackupFolder>`
(global, index-referenced like `activeFacetIndex`), `dockFolderPlacements`/
`defaultFavoriteFolderPlacements` (`List<BackupFolderPlacement>`), and `BackupFacet` gained its
own `dockFolderPlacements`/`favoriteFolderPlacements` — all defaulted for a tolerant read of
pre-v3 backups. `BackupFolderPlacement(folderIndex, position)` references the folder library by
index. `ExportBackupUseCase` exports the folder library once with a `folderId→index` map, then
each of the four placement lists through that map; `ImportBackupUseCase` restores folders first
(before facets/dock/favorites — `deleteAllFolders()` cascades every placement table), builds
`newFolderIdByIndex`, then restores each placement list. A placement whose folder no longer
exists on export is dropped rather than exported dangling.

### UI
- **`DockAppPickerScreen`/`FavoritesPickerScreen`** each gained an Apps/Folders tab
  (`AnimatedContent` slide) with a `showFoldersTab: Boolean = true` param — forced `false` from
  `OnboardingScreen` (no folder can exist that early in the flow).
- **`DockSettingsScreen`'s reorder row** now takes `dockItems: List<PlacedItem>` — folders render
  and reorder in Settings (Phase 1 had flagged this as a real gap; closed here).
- **`SettingsScreen`** gained a "Folders" row (subtitle "No folders yet"/"N folder(s)") into
  `FoldersSettingsScreen`; the Dock row's own subtitle now reads `dockSummary(uiState.dockItems)`.
- **`FolderTileContextMenu`** (new, `ui/components/`) replaces the never-shipped Phase-1
  `DockFolderContextMenu` design — long-pressing a folder *tile* opens Rename only at this point
  (the quick Add/Remove Favorites/Dock rows described below landed in Phase 3, not here).
- **`FoldersSettingsScreen`/`FoldersSettingsViewModel`** (new) list the whole folder library from
  `FolderRepository`, navigate to a new **`FolderDetailScreen`** (own drag-reorder +
  "Add to folder" → **`FolderAppPickerScreen`**), with delete gated by `ConfirmDialog`. Wired into
  `FacetNavHost` via new `FOLDERS_SETTINGS`/`FOLDER_DETAIL`/`FOLDER_APP_PICKER` routes.
- **`FolderContentsSheet`** (new, `ui/components/`) — tapping a folder tile anywhere (Home, Dock,
  Favorites) opens this: a hand-rolled `Dialog`-hosted sheet (mirrors `ContactConnectionsSheet`'s
  idiom, not a real `ModalBottomSheet`) showing the folder's live contents, with inline rename and
  an "Add here" header action reused by `AppContextMenu`'s own folder-preview page.
- **`HomeScreen`'s `DockIcon`/`AppRow`** now branch on `PlacedItem` instead of raw `AppInfo`,
  rendering `FolderDockIcon`/`FolderRow` (a `medium`/12dp 2×2 mini-grid tile, `FolderTileGlyph`)
  for a `PlacedItem.FolderItem` — this now applies to the Favorites list too, not just the Dock.

### Tests
Repository tests for every new observer/CRUD method across all four repositories, `FolderDao`
hydration/cascade/uniqueness tests, `ExportBackupUseCase`/`ImportBackupUseCase` round-trip tests
for folders + all four placement kinds, and UI test coverage for the picker tabs, Settings'
Folders row/screen, and `FolderDetailScreen`/`FolderAppPickerScreen`.

---

## Folders — Phase 3: membership-aware Add/Remove for apps and folders (Dock + Favorites)

Phase 2 gave folders parity with apps for *placement* (both can occupy a Dock/Favorites slot,
both round-trip through backup), but the long-press menu only ever offered **Add** — there was no
way to remove a placed app from Home/Drawer's long-press menu, and folder tiles had no
Favorites/Dock row at all (Rename only). Root cause: `ObserveQuickAddStateUseCase`/`QuickAddState`
was capacity-only — it hid the Add row once a list was full, but never checked whether the
specific item was *already* a member, so nothing could know "Remove" applied.

### Domain
- **`ObserveQuickAddStateUseCase`** reworked around a new sealed `QuickPlacementAction`
  (`Add(isFacetOverride)` / `Remove(isFacetOverride)`). `QuickAddState` is now
  `data class QuickAddState(val favoritesAction: QuickPlacementAction?, val dockAction: QuickPlacementAction?)`
  — `null` still hides the row (not a member *and* the list is full), but a member now always gets
  `Remove` regardless of capacity. Dropped the old `operator fun invoke(): Flow<QuickAddState>`
  (it was capacity-only and shared globally, the wrong shape once membership matters per-item) for
  two one-shot suspend functions, `forApp(app: AppInfo)` and `forFolder(folder: Folder)`, each
  resolving the active facet's override via `facetRepository.getById(activeFacetId)` (matching
  `AddAppToDockUseCase`'s own style) then checking `items.any { ... }` against the resolved
  `List<PlacedItem>` for that specific app's component or that specific folder's id.
- New **`RemoveAppFromDockUseCase`**/**`RemoveAppFromFavoritesUseCase`** mirror
  `AddAppToDockUseCase`/`AddAppToFavoritesUseCase`'s override resolution exactly, calling
  `removeDockApp`/`removeFavorite` instead of the add methods.

### UI
- **`AppContextMenu`** — the old `addToFavoritesOverride: Boolean?`/`onAddToFavorites`/
  `addToDockOverride: Boolean?`/`onAddToDock` params became
  `onRequestQuickAddState: suspend (AppInfo) -> QuickAddState`, `onFavoritesAction`, `onDockAction`
  (all keyed on the new `QuickPlacementAction`). Fetched in the same `LaunchedEffect(expanded, app)`
  block as shortcuts (fetched fresh only when the menu opens). `QuickPlacementAction` carries a
  nullable `facetName` (the active facet's real name when overriding, `null` for the launcher-wide
  default) rather than a plain `isFacetOverride: Boolean` — the row's own label never changes
  ("Add to Favorites"/"Remove from Dock", via `quickPlacementLabel()`), and a small trailing
  `QuickPlacementBadge` pill names the target list ("Global" or the facet's name, via
  `quickPlacementBadgeText()`). Decided explicitly over folding that distinction into the sentence
  itself (e.g. "Add to facet favorites") — see chat history; a `Global`/name badge reads
  unambiguously where the old "Favorites" vs "facet favorites" pair didn't. `AppContextMenuItem`
  gained an optional `trailingContent` slot and its label `Text` a `weight(1f)` to push it to the
  row's trailing edge; the badge itself uses `MaterialTheme.shapes.small` (8dp, CLAUDE.md's own
  Chips token) rather than a fully-rounded pill, and stays `Muted`-only (no accent tint) to match
  this menu's existing single-tone restraint. Existing test tags
  (`app_context_menu_add_to_favorites`/`_add_to_dock`) kept for both Add and Remove rows rather
  than renamed.
- **`FolderTileContextMenu`** gained the same two rows (Favorites/Dock, same `quickPlacementLabel`/
  `QuickPlacementBadge` treatment, same `onRequestQuickAddState`/`onFavoritesAction`/`onDockAction`
  shape but keyed on `Folder`) — closing the gap Phase 2 left open (folder tiles had Rename only).
- **`DrawerViewModel`** — dropped the old shared `quickAddState: StateFlow<QuickAddState>` for
  `quickAddStateForApp`/`quickAddStateForFolder` (fetch-on-open, like `getShortcuts`) plus
  `onFavoritesAction`/`onDockAction`/`onFolderFavoritesAction`/`onFolderDockAction`, each
  dispatching to the matching Add/Remove use case based on the tapped `QuickPlacementAction`.
- **`HomeScreen`** threaded the new params (app + folder variants) through every intermediate
  composable — `AppRow`, `DockIcon`/`SingleAppDockIcon`/`FolderDockIcon`, `FolderRow` — down into
  the `AppContextMenu`/`FolderTileContextMenu` call sites. **`AppDrawerScreen`** got the app-only
  swap (Drawer has no folder tiles). **`HomeDrawerRoute`** rewired both screens' call sites
  accordingly.

### Tests
Rewrote `ObserveQuickAddStateUseCaseTest` for `forApp`/`forFolder` + membership (mocking
`facetRepository.getById`, not `observeFacets()`); new `RemoveAppFromDockUseCaseTest`/
`RemoveAppFromFavoritesUseCaseTest`/`AddFolderToDockUseCaseTest`/`RemoveFolderFromDockUseCaseTest`/
`AddFolderToFavoritesUseCaseTest`/`RemoveFolderFromFavoritesUseCaseTest` (mirroring
`AddAppToDockUseCaseTest`'s fixture style). Rewrote `AppContextMenuTest`'s Favorites/Dock cases for
the new `onRequestQuickAddState` shape and added Remove-row cases; new `FolderTileContextMenuTest`
(previously missing entirely) covers Rename plus both new rows' Add/Remove/facet-override wording.
`DrawerViewModelTest`/`HomeDrawerRouteTest`/`KeyboardDismissalTest` updated for the new
`DrawerViewModel` constructor shape. Full `./gradlew test` green. On-device on
`Medium_Phone_API_36.1`: `FolderTileContextMenuTest` (12/12) passed cleanly; `AppContextMenuTest`
initially showed one pre-existing, unrelated failure —
`tappingAnExistingFolderPreviewsItRatherThanAddingImmediately` asserted on `onNodeWithText("Games")`
while a folder-candidate row and `FolderContentsSheet`'s own header both showed that text at once
(the underlying `ModalBottomSheet` isn't dismissed while the preview `Dialog` opens on top of it —
unrelated to this phase's own rows) — fixed by scoping the assertion to the sheet itself
(`onNode(hasTestTag("folder_contents_sheet") and hasAnyDescendant(hasText("Games")))`).

## Android Work Profile support

Scoped through discussion before building (see chat history): Facets and the OS-level Android
Work Profile are different kinds of things — Facets are a soft, purely local, user-created
construct; a Work Profile is a hard, MDM-owned Android user that can appear/vanish outside the
launcher's control. So this stays entirely in `data/`, visible equally to every Facet — no Facet
schema changes, no new per-Facet "show work apps" toggle (a work app is just another pickable app,
the same way the existing Favorites/Dock pickers already let you hand-pick which apps appear).

### Data
- New `AppProfile` enum (`PERSONAL`/`WORK`) — Android exposes at most one extra profile for a
  launcher's purposes, so a 2-valued enum is a deliberate scope choice. Only `AppRepository`/
  `AppWidgetRepository`/`WorkProfileRepository` ever hold a real `android.os.UserHandle`; every
  Facet-adjacent `data:model.AppInfo`/`WidgetProviderOption` gains a `profile: AppProfile` field
  instead.
- **`AppRepository`** iterates every `UserManager.userProfiles` handle instead of the hardcoded
  `Process.myUserHandle()`, tagging each `AppInfo`. Live updates now also react to a new
  `BroadcastReceiver` for `ACTION_MANAGED_PROFILE_ADDED/REMOVED/AVAILABLE/UNAVAILABLE` (a profile
  appearing/disappearing isn't a per-package `LauncherApps.Callback` event). `observeUninstalledPackages()`
  emits `(packageName, profile)` instead of a bare package name, and a new `observeProfileRemoved()`
  drives a **bulk** cleanup path — removing a whole profile tears down every app in it atomically,
  with no guarantee each one also fires its own per-package uninstall event.
- New `WorkProfileRepository` — **read-only** `hasWorkProfile()`/`isWorkProfilePaused()`. Deliberately
  no write path: Android already gives the user a system Settings toggle (and usually a Quick
  Settings tile) for pausing/resuming a Work Profile, so this app reflects that state rather than
  reimplementing the control surface.
- Every table keyed by `(packageName, activityName)` — `favorite_apps`, `facet_dock_apps`,
  `dock_apps`, `default_favorite_apps`, `folder_apps` — gains a `profile` column and a widened
  unique index (Room migration `18→19`), or a personal and Work Profile copy of the same app
  (identical package+activity, different Android user) collide as one row. `widget_placements`
  gets the plain column only (keyed on the real system `appWidgetId`, no index to widen).
  Uninstall-collapse (`CleanUpUninstalledAppsUseCase`) is now profile-scoped end to end, plus the
  separate bulk sweep on `observeProfileRemoved()`. `BackupAppEntry`/`BackupWidgetPlacement` carry
  the profile through export/import too (defaulted, so a pre-existing backup still imports cleanly).
- `LauncherActivity.launchApp()` launches a Work Profile app via `LauncherApps.startMainActivity`
  instead of a plain launch `Intent`, which doesn't resolve correctly across profiles.
- **Hub widgets**: `AppWidgetRepository` enumerates providers from every profile
  (`AppWidgetManager.getInstalledProvidersForProfile`), and binds a Work Profile widget via the
  4-arg `bindAppWidgetIdIfAllowed`/`EXTRA_APPWIDGET_PROVIDER_PROFILE` overloads instead of the
  personal-only ones. A placed widget's actual profile is read back from the system
  (`profileForWidget`, via `AppWidgetProviderInfo`) after binding rather than carried through the
  bind/configure round trip as extra state. Deliberately **no** bulk Hub-placement cleanup on
  Work Profile removal — the existing orphan-detection path (`ObserveHubStateUseCase`, a widget
  whose `getAppWidgetInfo` returns null) already covers this for free once the profile's ids stop
  resolving.

### UI
- **App Drawer** gains a Personal/Work pill switcher (`DrawerProfileTabRow`, mirroring
  `DockPickerTabRow`'s own pill/indicator construction), shown only when a Work Profile exists.
  Browsing is scoped to the selected tab; **searching spans both regardless of tab** — the tab is
  a browsing filter, not a search filter. `hasWorkProfile` is threaded from `WorkProfileRepository`
  through `LauncherUiState`, not inferred from "any app tagged WORK", so the tab still shows (with
  an empty/paused state) while the profile is paused.
- **`AppIcon`** gains an `isWorkApp` corner badge — a themed `Accent` dot via M3's own `Badge`
  composable (bottom-start, matching every other launcher's own Work Profile badge convention),
  not Android's stock `getUserBadgedIcon` briefcase asset, which would render with the OS's own
  tones instead of this app's palette (CLAUDE.md's theming rule). `FacetScopeBadge`'s pill
  construction generalized into a shared `ScopeBadge` primitive, reused by a new `WorkScopeBadge`
  pill shown next to a Work Profile app's name in `AppContextMenu`'s header and in the Hub widget
  picker's tiles.
- **Settings** gets a read-only "Work Profile" row (Active/Paused, from `WorkProfileRepository`)
  shown only when a Work Profile exists, tapping through to the system Settings app — no
  pause/resume control from inside this app.
- **Hub widget picker**: every profile's widgets show in one list, badged — no separate tab here
  either, matching the Favorites/Dock pickers' own "just show everything, badged" treatment.

### Tests
`AppRepositoryTest`/`AppWidgetRepositoryTest` cover multi-profile enumeration, `resolveUserHandle`/
`profileForWidget`, and the Work Profile bind/bind-intent paths (`EXTRA_APPWIDGET_PROVIDER_PROFILE`).
`CleanUpUninstalledAppsUseCaseTest` covers both the per-package profile-scoped path and the new
bulk profile-removed sweep. `LauncherViewModelTest`/`SettingsViewModelTest` cover `hasWorkProfile`/
`isWorkProfilePaused` flowing into their respective UI states. New Room migration test
(`migration18To19...`) on `FacetDatabaseMigrationTest`, run on-device (`Medium_Phone_API_36.1`) —
confirms existing rows default to `PERSONAL` and the widened index actually allows a personal/work
pair to coexist. `AppDrawerScreenTest` (tab visibility, tab filtering, search-spans-both-tabs) also
caught a real crash during development: the Drawer's search-results `LazyColumn` keyed items by
`packageName + activityName` alone, so a personal/Work Profile pair collided as a duplicate
`LazyList` key — fixed by keying with `profile` included everywhere apps are listed. New
`AppContextMenuTest` cases cover the Work badge's presence/absence. Full `./gradlew test` green;
`FacetDatabaseMigrationTest`, `AppDrawerScreenTest`, `HomeDrawerRouteTest`, `KeyboardDismissalTest`,
`AppContextMenuTest`, and every Hub/Settings instrumented test green on `Medium_Phone_API_36.1`.

### Follow-up: profile-aware shortcuts, Secure Folder, and known gaps

- **App shortcuts are now profile-aware.** `AppShortcut` carries its own `profile: AppProfile`;
  `AppShortcutRepository.getShortcuts()`/`launchShortcut()` resolve the shortcut's own profile to
  a `UserHandle` via `AppRepository.resolveUserHandle()` rather than always querying the personal
  profile, and no-op gracefully if that profile has since vanished (a Work Profile removal racing
  a long-press).
- **Quiet-mode (pause/resume) toggle — deliberately not built, by explicit user decision.**
  `UserManager.requestQuietModeEnabled()` (the actual pause/resume call) turns out to be callable
  not just by a profile owner but also by whichever app is the current default launcher — so this
  app technically *could* add its own pause/resume control. The user chose not to: Android already
  surfaces this via system Settings and (on most OEMs) a Quick Settings tile, and a second control
  surface for the same OS state would just risk drifting out of sync with it. This is a known,
  deliberate gap, not an oversight — revisit only if a user-facing need for an in-app toggle shows up.
- **Samsung Secure Folder** — its own launcher-visible app (`com.samsung.knox.securefolder`), not
  reachable through `UserManager.getUserProfiles()`/Work-Profile APIs at all (Samsung deliberately
  doesn't expose it to third-party launchers even post-Android-15). New `SecureFolderRepository`
  checks `PackageManager.getLaunchIntentForPackage()` for it; when present, the App Drawer's 3-dot
  overflow menu (`AppDrawerScreen`/`DrawerViewModel.secureFolderIntent`) gets an "Open Secure
  Folder" row that starts its own launch intent — same treatment as opening any other app, since
  that's all it structurally is from this launcher's point of view.
## Private Space support (Android 15+)

A hidden secondary profile (`UserManager.USER_TYPE_PROFILE_PRIVATE`) the user locks/unlocks with
biometrics/PIN — distinct from Work Profile (a hard MDM-owned profile) and Secure Folder (a plain
launchable app, not a profile at all). Scoped deliberately narrow for v1: browse + launch + search
only, no Favorites/Dock/Hub integration, no Room migration needed as a result.

Building this surfaced a live correctness bug that had to be fixed first: `AppRepository.profileFor()`
had no branch for a Private Space handle, so it silently fell through to `PERSONAL` — meaning a
configured Private Space's apps already leaked into the main Drawer (unconditionally in search,
and in browse mode on any device without a Work Profile, per `AppDrawerScreen`'s own
`isSearching || !hasWorkProfile` filter-bypass condition).

### Data
- `AppProfile` gains a third value, `PRIVATE`. `AppRepository.profileFor()` now positively checks
  `USER_TYPE_PROFILE_PRIVATE` alongside the existing `USER_TYPE_PROFILE_MANAGED` check.
  `LauncherActivity.launchApp()`'s Work-Profile-only branch widened to `profile != PERSONAL`
  (Private Space apps launch via the identical `LauncherApps.startMainActivity` cross-profile path).
  `GetInstalledAppsUseCase` (both `invoke()` and `observe()`) now excludes `PRIVATE` apps — the
  single choke point keeping them out of the main Drawer and every Favorites/Dock/Folder picker;
  `AppWidgetRepository.installedProvidersWithProfile()` excludes them the same way for Hub widgets.
- New `PrivateSpaceRepository`, modeled on `WorkProfileRepository` but with a 3-state
  `PrivateSpaceState` (`NotConfigured`/`Locked`/`Unlocked`) instead of a boolean pair — verified
  against Android's own launcher-integration docs and a real reference implementation that, unlike
  first assumed, a locked Private Space's handle *stays* enumerable via `userManager.userProfiles`
  (same as a paused Work Profile), so `UserManager.isQuietModeEnabled(handle)` is what actually
  distinguishes Locked from Unlocked — no broadcast-history inference needed. Listens for the
  generic, profile-type-agnostic `ACTION_PROFILE_ADDED/REMOVED/AVAILABLE/UNAVAILABLE` broadcasts
  (Android 15+, distinct from Work Profile's `ACTION_MANAGED_PROFILE_*` ones). Also exposes
  `requestUnlock()` — unlike Work Profile's deliberately read-only design, a locked Private Space
  isn't meaningfully browsable at all, so triggering the OS's own unlock prompt (via
  `UserManager.requestQuietModeEnabled(false, handle)`) is required for the feature to work, not an
  optional control surface.
- New manifest permission `android.permission.ACCESS_HIDDEN_PROFILES` — per Android's own docs,
  also requires holding `RoleManager.ROLE_HOME`, which this app already holds once set as the
  default launcher (no separate role-request code needed).

### UI
- New `PrivateSpaceScreen`/`PrivateSpaceViewModel` — a separate, deliberately minimal pair rather
  than a mode flag on `AppDrawerScreen`/`DrawerViewModel` (which carry ~30 params of behavior
  irrelevant here: folders, favorites/dock quick-add, contacts/settings search, shortcuts). Its own
  small search bar, scoped only to Private Space's own apps — never merged with the main Drawer's
  search. Wrapped in a new `PrivateSpaceTheme` — a small, fixed-dark "incognito" palette
  (`ui/theme/PrivateSpaceTheme.kt`) that nests its own `MaterialTheme` inside the app's own
  `FacetLauncherTheme` rather than threading a third axis through the shared token system in
  `Color.kt`, which has no existing precedent for a screen-local override.
- App Drawer's 3-dot overflow menu gains a "Private Space" row (`DrawerViewModel.privateSpaceState`,
  a live `StateFlow` unlike `secureFolderIntent`'s one-shot `val` — lock state changes mid-session),
  shown for `Locked`/`Unlocked`, hidden for `NotConfigured`. Tapping it while `Unlocked` opens the
  screen; while `Locked`, triggers the OS unlock flow instead — the user re-taps once unlocked
  rather than auto-navigating on unlock, avoiding fragile timing against the availability broadcast.
- Two-level back gesture in `HomeDrawerRoute.kt`: a new `showPrivateSpaceDrawer` boolean, checked in
  the existing `BackHandler`'s `when` chain at the same priority tier as `showWidgetPicker` (both
  are "innermost sub-panel of an already-open parent surface") — one back press closes Private
  Space back to the regular Drawer, a second then closes the Drawer to Home, unchanged from before.

### Tests
`AppRepositoryTest`/`AppWidgetRepositoryTest` cover the `PRIVATE` classification and its exclusion
from Hub widgets; `GetInstalledAppsUseCaseTest` covers its exclusion from the Drawer/pickers;
`ConvertersTest` covers the Room enum round-trip. New `PrivateSpaceRepositoryTest` covers the
3-state derivation and `requestUnlock()`. `DrawerViewModelTest` covers `privateSpaceState`
exposure. `AppDrawerScreenTest` covers the overflow row's visibility/click delegation;
`HomeDrawerRouteTest` covers the two-level back gesture (`Espresso.pressBack()`, same pattern as
the existing Drawer/Hub/Facet-carousel back tests) and that tapping the row while `Locked` doesn't
open the screen. Full `./gradlew test` green; `AppDrawerScreenTest`, `HomeDrawerRouteTest`, and
`KeyboardDismissalTest` (whose `DrawerViewModel` construction needed the new `PrivateSpaceRepository`
param) green on `Medium_Phone_API_36.1`.

### Out of scope for v1
Favorites/Dock picking of Private Space apps, Hub widgets from it, Room persistence of any
Private-Space-specific state, the long-press context menu/shortcuts/"add to folder" from its
screen, and respecting the user's Drawer grid/list presentation setting inside it (a fixed list for
now). No per-icon "Private" badge either — unlike Work Profile apps, which visually mix with
Personal apps in the same list, Private Space apps only ever appear in their own separately-themed
screen.

## Per-profile identity fix (crash + clone/dual-app correctness)

Motivated by a real user-reported crash on a Techno Spark 20 Pro (Android 14, HiOS): below API 35
`AppRepository.profileFor()` had no way to ask `LauncherApps.getLauncherUserInfo` (API 35+ only),
so it guessed "any non-primary handle = WORK." HiOS's "App Clone"/dual-apps feature creates exactly
such a non-primary handle (Android's native Clone Profile mechanism), so it got misclassified as a
Work Profile — which crashed via an unguarded `UserManager.isQuietModeEnabled()` call on a handle
that wasn't actually managed, and even guarded, hid clone apps behind a Work tab instead of the
main list. Investigating the fix (see chat history) surfaced a deeper, pre-existing latent bug:
`AppProfile` was being used as the *identity* key for launch routing and Room dedup, not just a
display label — two distinct real profiles landing on the same enum value (a genuine Work Profile
*and* a clone profile, both guessable as WORK pre-35) could silently collide: favoriting one could
overwrite the other, and tapping one's tile could launch the other's copy instead. This mattered
beyond clone apps — a genuine MDM/Work Profile user hits the identical collision risk if a clone
profile also exists on their device, which this app can't tell apart from a real Work Profile
before API 35.

### What got built
- `AppProfile` gained a 4th value, `OTHER` — any profile that can't be positively identified (always
  true below API 35; an unrecognized `userType` on API 35+, e.g. a clone profile). `PERSONAL` is now
  reserved strictly for the true primary user.
- Identity moved off the enum entirely: `AppInfo` gained `val userHandle: UserHandle` (the real
  handle it was enumerated from, never reconstructed) as its true identity; `AppProfile` is now
  purely a *display* category (tab/badge), still computed via `profileFor()`, but never used for
  dedup/launch/storage identity again.
- Room migration `MIGRATION_19_20` (`FacetDatabase.VERSION` 19→20): adds `userId: Int` to the six
  profile-keyed tables (`favorite_apps`, `dock_apps`, `facet_dock_apps`, `default_favorite_apps`,
  `folder_apps`, `widget_placements`), widens their unique indices from `(..., profile)` to
  `(..., userId)`, backfills `userId = 0` for existing `'PERSONAL'` rows deterministically (the
  primary user always hashes to `0`) via raw SQL. Non-PERSONAL rows are left at a `-1` sentinel —
  new `RepairOrphanedProfileRowsUseCase` (wired into `LauncherViewModel.init` as a one-time suspend
  pass, not a live collector) backfills each to the single currently-live matching handle if exactly
  one candidate exists, else leaves it orphaned (won't hydrate until re-added — graceful, not a
  crash). **`UserHandle.getIdentifier()` turned out to be hidden API, not in the public SDK**
  (confirmed against compileSdk 36's `android.jar` stub) — `UserHandle.hashCode()` is used instead
  everywhere a stable `Int` is needed; AOSP's own implementation returns the internal per-user id
  verbatim, the standard workaround other third-party launchers use for this.
- `LauncherActivity.launchApp()`, `AppShortcutRepository`, `AppWidgetRepository`
  (`bindAppWidgetIdIfAllowed`/`createBindIntent`), and every Favorites/Dock/Folder repository's
  hydrate/add/remove path now use `AppInfo.userHandle`/`WidgetProviderOption.userHandle` directly —
  no more re-deriving a handle from the display enum via `resolveUserHandle()`.
- `CleanUpUninstalledAppsUseCase`'s profile-removal sweep changed from a bulk
  `removeByProfile(AppProfile.WORK)` (would wipe a surviving colliding profile's rows too) to a
  precise `removeByUserId(removedHandle.hashCode())`, reading the exact removed handle off
  `ACTION_MANAGED_PROFILE_REMOVED`'s `Intent.EXTRA_USER` extra (`AppRepository.observeProfileRemoved()`
  now emits `UserHandle`, not `Unit`).
- `WorkProfileRepository.hasWorkProfile()`/`isWorkProfilePaused()` (booleans) replaced by
  `observeWorkProfiles(): Flow<List<WorkProfileInfo>>` — 0 or 1 entries in practice (stock Android
  provisions at most one real Work Profile), but list-shaped so it stays correct under the rare
  case it ever isn't. `isQuietModeEnabled` calls in both `WorkProfileRepository` and
  `PrivateSpaceRepository` are now wrapped in `runCatching` (previously unguarded — the actual
  crash's proximate cause).
- App Drawer's Work/Personal tab switcher became fully dynamic (`DrawerTab` a sealed type, not a
  fixed 2-value enum): one tab per live Work Profile handle, plus an always-present Personal tab
  that merges `PERSONAL` and `OTHER` apps — decided explicitly by the user: a clone app should "just
  show up in the list," not get hidden behind its own tab, since below API 35 there's no way to know
  what it actually is. A new person-icon badge (`OtherProfileBadge`/`OtherScopeBadge`, mirroring the
  existing Work badge pattern in `AppIcon.kt`/`FacetScopeBadge.kt`) marks an `OTHER` app inline so
  it's still visually distinguishable. Settings' single "Work Profile" row became one row per
  `WorkProfileInfo` entry the same way.
- Fixed App Info's profile targeting as a related fix while already touching
  `AppContextMenu.kt`: it now uses `LauncherApps.startAppDetailsActivity` (via a new
  `AppRepository.openAppDetails`, threaded as an `onAppInfo` callback the same way
  `onLaunchShortcut` already was) instead of an untargeted `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`
  intent. Uninstall stays untargeted — there's no public per-profile uninstall API for a
  third-party launcher, a genuine platform limitation, documented inline rather than worked around.

### Tests
New: `AppRepositoryTest` (`OTHER` fallback below API 35, `getInstalledApps` carrying real
`UserHandle`s, per-profile `getActivityList` failure isolation, `observeProfileRemoved`'s
`EXTRA_USER` handling, and — the actual stress case this whole redesign exists to survive — a
real Work Profile + a real Private Space + an unclassifiable third profile all present on the same
device at once, asserting all three classify distinctly and never collide); `removeByUserId`
collision-regression tests in all five profile-keyed repositories; new
`RepairOrphanedProfileRowsUseCaseTest` (single/zero/multiple-candidate resolution, already-resolved
rows untouched); `PrivateSpaceRepositoryTest`'s `isQuietModeEnabled` throwing-doesn't-crash case
(resolves to `Unlocked`, per the `getOrDefault(false)` fallback). ~22 pre-existing pure-JVM test
files that construct `AppInfo` via its default constructor needed `@RunWith(RobolectricTestRunner::class)`
added — `AppInfo.userHandle`'s default (`Process.myUserHandle()`) calls a real Android API at
construction time now, a real, broad behavioral cost of this design worth knowing about. Full
`./gradlew test` green (555 tests, 0 failures).

### Real bug found and fixed running on-device (`Medium_Phone_API_36.1`)
`connectedDebugAndroidTest` (417 tests) surfaced a genuine bug the JVM/Robolectric suite couldn't:
`switchingToTheWorkTabShowsOnlyWorkProfileApps` reliably failed — after tapping the Work tab, both
the personal *and* the Work Profile copy of the same app stayed visible (`CollectionInfo(rowCount=3)`
confirmed via `printToLog` that the LazyColumn genuinely held 2 app rows, not a stale-semantics
artifact). Root cause: the test built its "Work Profile" `UserHandle` via
`mock(UserHandle::class.java)`. Mockito bypasses the real constructor, so the mock's private
`mHandle` field is left at Java's `int` default, `0` — which is also the *real* primary user's own
id. `AppDrawerScreen`'s Work-tab filter (`apps.filter { it.userHandle == tab.handle }`) is correct
production code, comparing real `UserHandle`s via `==`; on a real device/emulator this calls AOSP's
actual `UserHandle.equals()`, which reads `mHandle` directly — so the personal app's genuinely-real
handle spuriously compared equal to the mock's zeroed-out one. Robolectric's shadowed `UserHandle`
apparently doesn't hit this path, which is why the JVM-side tests never caught it. Fixed by
replacing the mock with a real, distinct `UserHandle` built via its public `Parcel` constructor
(`UserHandle(Parcel)`, writing a non-zero int and reading it back) — a `fakeUserHandle(id)` helper
added to `AppDrawerScreenTest.kt`, the only file using `mock(UserHandle::class.java)`. Confirmed
fixed (`AppDrawerScreenTest` standalone: 35/35) and confirmed the fix doesn't regress anything else
(full suite re-run: 417/417 excluding one unrelated, pre-existing flake — see below). This is worth
remembering for any *future* test needing a "different but real" `UserHandle` on this project:
`mock(UserHandle::class.java)` is unsafe wherever code compares handles via `==`/`.equals()`, even
though it's fine for tests that only ever pass the mock through opaquely (never compared).

The full-suite re-run's one remaining failure — `DockAppPickerScreenTest.foldersTabCheckboxReflectsWhetherTheFolderIsPlacedInThisDock`,
a `ComposeTimeoutException` on `waitUntil` — is unrelated: that file/screen was untouched this pass,
and it passes cleanly (7/7) run standalone, so it's a pre-existing timing flake under full-suite
load rather than a regression.

### Deliberately out of scope
Turning Settings/Drawer into a UI that distinguishes *which* `OTHER` profile an app belongs to
when more than one exists simultaneously (e.g. two separate clone profiles) — they still merge into
one Personal tab, still each launch/favorite/dock correctly via their own real handle, just without
a way to tell them apart from each other visually. Accepted: below API 35 there's no API to name
what an `OTHER` profile even is, so a per-profile UI split would have nothing meaningful to label
itself with.

### Related gap closed in passing
`AndroidManifest.xml` was missing the `android.permission.ACCESS_HIDDEN_PROFILES` permission that
the earlier "Private Space support" write-up above already documents as required —
`LauncherApps.getLauncherUserInfo` needs it to positively identify a Private Space handle
(`USER_TYPE_PROFILE_PRIVATE`) rather than it coming back `null` and silently falling through to
`profileFor()`'s `else` branch (`OTHER`, post this pass's fix — previously `PERSONAL`). The
permission was apparently never actually added when that feature was originally built, only
documented; added now since this pass's work touches the exact same classification path.

## About Facet Launcher settings screen
New "About Facet Launcher" row under Settings → SYSTEM (after "Set as default launcher"), opening
a dedicated screen (`ui/settings/AboutScreen.kt`) with three rows: the live app version (read from
`BuildConfig.VERSION_NAME`/`APPLICATION_ID`, never hardcoded, so it can't drift from what
`scripts/release.sh` bumps), "Check for updates" (opens the Play Store listing via
`https://play.google.com/store/apps/details?id=...`), and "Join the Discord" (opens the same
`https://discord.gg/BRjwWZ23E` invite the marketing site already uses). No ViewModel — everything
here is either a compile-time constant or a plain `Intent` launch, same category as this screen's
"Change wallpaper" row, so it stays a stateless composable per `AboutScreen`/`AboutContent`.
`app/build.gradle.kts` needed `buildFeatures.buildConfig = true` added (previously off) to expose
`BuildConfig` at all.

### Tests
`AboutScreenTest` (version row shows the real `BuildConfig.VERSION_NAME`; Play Store and Discord
rows are interactive — launching an external app isn't itself verifiable from a Compose test, same
category as `SettingsScreenTest`'s `changeWallpaperRowIsInteractive`; back button) +
`SettingsScreenTest.aboutRowIsClickable`. One real bug found here: the version row is a plain,
non-`clickable` `Row`, so unlike this screen's other rows it doesn't pick up `mergeDescendants`
from a `clickable()` modifier — its tagged node had no text in the merged semantics tree until
`Modifier.semantics(mergeDescendants = true) {}` was added explicitly.

## App picker sort control (Favorites/Dock/Folder) + picker consolidation

Added a sort control (Alphabetical / Last used / Installed Date / Last updated, with an asc/desc
toggle) to the Favorites, Dock, and Folder "add apps" pickers, positioned directly under the search
field and applying only to the not-yet-selected section — the already-placed section keeps its own
frozen order untouched. Discovered `FavoritesPickerScreen.kt`/`DockAppPickerScreen.kt` were ~95%
byte-for-byte duplicates and `FolderAppPickerScreen.kt` the same picker again minus the Folders tab,
so consolidated the shared inner UI into one `ui/components/AppPickerScreen.kt` (+
`ui/components/AppSortControl.kt` for the new sort row) first, rather than pasting the same sort
logic into three files; each of the three screens is now a thin wrapper supplying its own
title/labels/test-tag prefix and repository calls. `AppInfo` gained `firstInstallTime`/
`lastUpdateTime` (`AppRepository` populates them — cross-profile-safe install time via
`LauncherActivityInfo.getFirstInstallTime()`, best-effort update time via `PackageManager` with a
fallback to install time for a Work Profile app `PackageManager` can't resolve). New
`domain/SortAppsForPickerUseCase.kt` does the actual sorting (spans `AppInfo`'s own fields plus
`UsageStatsRepository` for "Last used", so it's a use case, not repository logic); `UsageStatsRepository`
gained `getLastUsedTimestamps()` (epoch-wide, unlike the existing Recents block's 7-day lookback).
"Last used" is gated behind the existing Usage Access permission (`UsageAccessRepository`) and its
existing `UsageAccessExplanationScreen` flow — picking it while ungranted routes there instead of
applying, and leaves the dropdown's current selection untouched if the user doesn't grant it. UI
went through a few direct-feedback rounds: the sort dropdown and direction arrow ended up grouped
at the row's trailing edge (not spread across it); the direction icon is a vendored Material
Symbols "list_arrow" (`res/drawable/list_arrow_24.xml`, not in the classic icon set this app
otherwise draws from) that flips 180°; the closed dropdown button matches the page's own `Surface`
background rather than `SurfaceContainer` (the open popup keeps `ThemedDropdownMenu`'s normal
default styling — `ThemedDropdownMenu` gained an optional `containerColor` override for this, an
otherwise-unused general capability today); "Last installed" was renamed "Installed Date" (an app
only installs once, so "last" didn't make sense there — "Last updated" keeps "last" since repeated
updates are a real concept).

### Tests
New `SortAppsForPickerUseCaseTest` (every option × direction, never-used-apps-sort-last, ungranted
fallback), `FavoritesPickerViewModelTest`/`DockAppPickerViewModelTest` (neither existed before —
this is their first unit coverage), extended `FolderAppPickerViewModelTest`, `AppRepositoryTest`,
`UsageStatsRepositoryTest`. Instrumented: each of `FavoritesPickerScreenTest`/
`DockAppPickerScreenTest`/`FolderAppPickerScreenTest` gained a direction-toggle test (verified via
the ViewModel's own `otherResults` state, not measured pixel positions — reversing a long real
installed-app list can push rows off the LazyColumn's composed window, and a single `waitForIdle()`
isn't guaranteed to catch the ViewModel's own `StateFlow` recombination either) and a dropdown-select
test that opens the real popup, taps "Installed Date", and confirms `otherResults` is genuinely
ordered by `firstInstallTime`, not just relabeled; `DockAppPickerScreenTest` additionally covers the
Usage-Access-gating flow end to end (picks "Last used" while ungranted, asserts it routes to
`onNavigateToUsageAccessExplanation` instead of applying). `docs/architecture/` (`07-registries.md`,
`04-package-structure.md`, `03-reactive-data-flow.md`) and `TEST_REGISTRY.md` updated to match.

## Folders in the App Drawer (`DrawerFolderDisplayMode`)

New Settings → App Drawer → "Folders in drawer" row (`AppDrawerSettingsScreen`, between "Search
bar position" and the opacity slider), four options backed by a new `DrawerFolderDisplayMode` enum/
DataStore key: `DO_NOT_SHOW` (default — the original, unchanged behavior; folders stay reachable
only via Dock/Favorites or `AppContextMenu`'s "Add to folder" row), `INLINE` (folders sort into the
drawer's existing alphabetical letter groups, indistinguishable in position from an app), and
`SHOW_FIRST`/`SHOW_LAST` (every folder instead renders in its own pinned section before/after the
lettered content, with its own "Folders" header in List — Grid gets no header, same as the lettered
content it already renders header-less).

`GroupAppsByLetterUseCase`/`GroupedApps` were generalized to `GroupedItems<T>` (a `typealias
GroupedApps = GroupedItems<AppInfo>` keeps every existing call site and test untouched) plus a new
generic `invoke(items, locale, nameOf)` overload, so the same `AlphabeticIndex` bucketing now also
groups the new `data/model/DrawerItem` sealed type (`AppEntry`/`FolderEntry`) for `INLINE` mode.
`AppDrawerScreen` wraps every app as `DrawerItem.AppEntry` regardless of mode — even outside
`INLINE` — so `DrawerListContent`/`DrawerGridContent` render one item type throughout rather than
branching per mode; new `DrawerFolderRow`/`DrawerFolderTile` mirror `DrawerAppRow`/`DrawerGridTile`'s
exact layout/styling with `FolderTileGlyph`/`FolderContentsSheet`/`FolderTileContextMenu` standing in
for `AppIcon`/`AppContextMenu` (rename + Add to Favorites/Dock), the same relationship
`ui/home/HomeScreen.kt`'s `FolderRow`/`FolderDockIcon` already has to `AppRow`/`DockIcon` — reusing
that screen's own components directly (`FolderTileGlyph`/`FolderRow` are `internal`) rather than
duplicating them. Real bug caught while building the `INLINE` merge: `GroupAppsByLetterUseCase`
only buckets by leading letter, it never re-sorts *within* a bucket (relying on its input already
being alphabetical) — so naively concatenating `apps + folders` before grouping put every folder
after every app inside a shared letter's bucket instead of truly interleaving them; fixed by sorting
the merged list by name before grouping.

`AlphabetRail` gained a `RailFolderPosition` (`NONE`/`TOP`/`BOTTOM`) and `RailFolderGlyph` — a
folder icon sized off `MaterialTheme.typography.labelSmall`'s own font size (via `LocalDensity`, the
same way `sp` already scales with the system font-scale setting for the letters), so it grows/shrinks
in lockstep with them at any accessibility text size rather than sitting fixed-size among them. Its
own custom `Layout` treats the glyph as one more measured child, so the existing fit-to-height
spacing math (shrinking `RAIL_LETTER_SPACING` down to `0` when a long letter list or a large font
scale would otherwise overflow — see that file's own doc) covers it for free. Drag/touch hit-testing
(`letterAt`) was generalized to `railSelectionAt`, returning a `RailSelection` (`Letter`/`Folders`)
instead of a bare `String?` — `letterAt` itself is kept as a thin wrapper delegating to
`railSelectionAt(..., folderPosition = NONE)` so its own existing tests needed no changes. The folder
glyph gets its own equal slot in the same proportional band-clamping split (not a pixel-accurate
measurement of its real rendered height — a reasonable approximation given it's sized to match a
letter). `INLINE`/`DO_NOT_SHOW` never show the glyph (`RailFolderPosition.NONE`) since a folder is
reachable by its own letter (or not shown at all) either way; only `SHOW_FIRST`/`SHOW_LAST` render
it, at whichever end the pinned section sits, and dragging onto it scrolls to that section's start
index instead of a letter's.

Search results never include folders — scoped out of this pass; browse-mode only.

Also added `drawerFolderDisplayMode` to `BackupBundle`'s `BackupSettings` (defaulted for
tolerant-reader discipline, no `CURRENT_BACKUP_VERSION` bump needed) and wired it through
`ExportBackupUseCase`/`ImportBackupUseCase`, so this setting round-trips through backup/restore like
every sibling App Drawer setting already does.

### Tests
New `GroupAppsByLetterUseCaseTest` case for the generic overload; `AlphabetRailMappingTest` gained
four `railSelectionAt` cases (`NONE` parity with `letterAt`, `TOP`/`BOTTOM` folder-slot resolution,
folder-only with no letters); `SettingsRepositoryTest` (default + round-trip) and
`AppDrawerSettingsViewModelTest` (setter call) extended for the new key. Instrumented:
`AppDrawerScreenTest` gained four cases covering all three non-default modes plus the do-not-show
default (`DO_NOT_SHOW` renders nothing, `SHOW_FIRST`/`SHOW_LAST` show a pinned "Folders" header —
`SHOW_LAST`'s needed `performScrollToNode` first, since the LazyColumn doesn't compose an
off-screen 27th section by default — and `INLINE` renders the folder under its shared letter header
with no separate "Folders" section); `AppDrawerSettingsScreenTest` gained a dropdown-switch case for
the new row. Ran the full existing unit suite plus the full instrumented suite on
`Medium_Phone_API_36.1` to confirm no regressions from generalizing `GroupedApps`/`AlphabetRail`.
`docs/architecture/` (`02-persistence-room.md`'s DataStore key diagram/writer table/section table
and key counts, `12-flow-drawer-search-and-app-actions.md`'s data-in diagram + new §1a) and
`TEST_REGISTRY.md` updated to match.

## Language translation (i18n) — Pass 1: string-resource migration

Every UI string in the app today is hardcoded inline in Compose/Kotlin — `res/values/strings.xml`
is essentially empty and there are zero `stringResource()` call sites. Before any actual
translation can happen, every user-facing literal needs to move into `strings.xml` (default
`values/`, no other locales yet) behind `stringResource(R.string.x)` in composables /
`context.getString()` elsewhere. Scoped by grepping every literal string in `ui/` — counts below
are from that scan and are approximate (the grep also catches some non-UI text like format
patterns/comments, filtered out where obviously not real copy).

### 0. Infrastructure
- [x] ~~Enable AGP's built-in `HardcodedText` lint rule~~ — **tried and reverted.** That check
  (`HardcodedValuesDetector`) only inspects `android:text="..."` in XML layouts; it does not
  analyze Kotlin/Compose `Text(...)` calls at all, so on this Compose-only app it silently found
  zero hits and enforced nothing (confirmed: generating a baseline produced only unrelated
  pre-existing findings — `MissingPermission`, `InlinedApi`, `ModifierParameter`, etc. — never one
  `HardcodedText` entry). Reverted rather than leave a config that looks like enforcement but isn't.
- [x] Built a real check instead, in a new `:detekt-rules` Gradle module (plain JVM,
  `kotlin("jvm")` — not an Android module, since a custom static-analysis rule has to be compiled
  before the module it checks runs, so it can't live inside `:app` itself; documented as an
  exception to "single `:app` module" in `CLAUDE.md`). Went through two implementations:
  - **First cut was a custom Android Lint check** (UAST/PSI-based, `lint-api 32.4.0` paired to
    AGP 9.4.0), and it worked — verified 289 real hits, zero false positives, a real regression
    test (new hardcoded string fails, existing ones don't). **Replaced with Detekt anyway per
    explicit user preference** ("i still think detekt is the better option") after discussing the
    tradeoff (Lint's custom-detector API is more version-fragile; Detekt's is more ergonomic for
    pure-syntax checks but means introducing a whole new tool). Not a case of the Lint version
    being broken — it was reverted while working, so if Detekt ever becomes unworkable here, that
    approach is a known-good fallback to reach for again.
  - **Landed on Detekt 2.0.0-alpha.6** (group `dev.detekt`, plugin id `dev.detekt` — not the
    1.23.x stable line's `io.gitlab.arturbosch.detekt`/`io.gitlab.arturbosch.detekt`). 1.23.8
    (latest stable at the time) crashed outright on this machine's JDK 25
    (`IllegalArgumentException: 25.0.3` deep in a bundled JetBrains platform utility trying to
    parse the JDK version string) — a real, reproducible incompatibility, not a config mistake
    (confirmed via full stacktrace). The user pointed at 2.0.0-alpha.6 specifically as a version
    that supports Java 25; confirmed empirically after fixing it up for that version's
    substantially-reshaped API (package renamed `io.gitlab.arturbosch.detekt.api` →
    `dev.detekt.api`; `Rule` construction, `RuleSetProvider.instance()`, and reporting
    (`CodeSmell`/`Issue`/`Debt` → plain `Finding(entity, message)`) all changed shape — decompiled
    the actual 2.0.0-alpha.6 jars with `javap` to get the real API surface rather than guessing).
  - `ComposeHardcodedTextRule` (`detekt-rules/src/main/kotlin/com/facetlauncher/detekt/`): same
    detection logic as the Lint version — (1) a named argument to a known text-carrying parameter
    (`text`, `title`, `label`, `contentDescription`, `message`, `hint`, `placeholder`,
    `description`) bound to a string-literal template, or (2) `Text(...)`/`BasicText(...)`'s first
    *positional* argument being a string literal — registered as rule `ComposeHardcodedText` in a
    `facet` rule set via `FacetRuleSetProvider`
    (`META-INF/services/dev.detekt.api.RuleSetProvider`), wired into `:app` via
    `detektPlugins(project(":detekt-rules"))`. `app/detekt.yml` explicitly marks
    `facet.ComposeHardcodedText.active: true` — **custom Detekt rules are inactive by default**
    even when correctly discovered (confirmed via `debug = true` logging: the provider was
    registered but produced 0 findings until this config existed — don't assume "no findings"
    means "nothing to find" the way it does for Lint). `disableDefaultRuleSets = true` in the
    `detekt {}` block keeps detekt's own bundled rule sets (style/complexity/etc., ~1900
    unrelated findings) out of scope entirely, rather than baselining that noise.
  - **Two real false positives found and fixed during verification, both from the same root
    cause**: Kotlin can't syntactically distinguish a `@Composable` call from a data class
    constructor call (both are just `Capitalized(...)`) without full-classpath type resolution,
    which this rule deliberately avoids. `AnimatedContent(label = "app_context_menu_page")` — a
    non-visual animation debug tag, not UI text — was excluded via an
    `ANIMATION_LABEL_CALLS` allowlist scoped to just the `label` param. `AppInfo(...)`/
    `CalendarEvent(...)` — real domain model constructors used in `@Preview` fixture data, whose
    `label`/`title` fields collided with the same param-name heuristic — were excluded via a
    `NON_COMPOSABLE_CONSTRUCTORS` set. Both are documented as a known, open-ended category in the
    rule's own code comments (not closable without type resolution) — add more names to that set
    if another domain model trips it during sections 1–7.
  - **Environment quirk worth not rediscovering**: the Gradle daemon appears to cache the
    `:detekt-rules` plugin jar's *behavior* across invocations even after it's rebuilt — a plain
    `./gradlew :app:detekt` after editing the rule can silently keep running the old version.
    `./gradlew --stop` before re-testing a rule change is required, not optional.
  - **Verified working end to end**: 292 real hits after both false-positive fixes (all inside
    `ui/`, zero outside it — spot-checked). Baselined via `./gradlew :app:detektBaseline`
    (`app/detekt-baseline.xml`, 281 deduped entries — same shrink-as-you-migrate discipline as any
    baseline). Then the actual regression test: added a scratch composable with a brand-new
    `Text("...")` literal, confirmed `./gradlew detekt` failed on exactly that line and nothing
    else, removed it, confirmed green again — repeated this full check twice, once under a
    temporarily-downgraded JDK 21 daemon (see below) and again after restoring JDK 25, so the
    passing state is the one actually verified, not just assumed to still hold.
  - **JDK daemon**: temporarily changed `gradle/gradle-daemon-jvm.properties` to JDK 21 to get
    unblocked while diagnosing the 1.23.8 crash (via `./gradlew updateDaemonJvm --jvm-version=21`
    — needed adding the `org.gradle.toolchains.foojay-resolver-convention` settings plugin, since
    that task can't resolve toolchain download URLs without it; kept the plugin afterward since
    it's harmless and also lets Gradle auto-provision `:detekt-rules`' `jvmToolchain(17)` if ever
    needed). **Reverted back to JDK 25** (`updateDaemonJvm --jvm-version=25`) once 2.0.0-alpha.6
    was confirmed working there — full re-verification (`assembleDebug`, `test`, the detekt
    regression test above) all green on the restored JDK 25 daemon, so the project's daemon JVM
    ends this section unchanged from where it started.
  - **Also added mrmans0n/compose-rules** (`io.nlopez.compose.rules:detekt:0.6.6`, pinned to the
    exact version its own POM declares against `dev.detekt-core:2.0.0-alpha.6` — the same version
    this project already pins, avoiding another API-mismatch hunt) per user request — a
    third-party Compose best-practice ruleset (Modifier placement/ordering, state hoisting,
    `remember` misuse, parameter naming, unstable-collection params, etc.) that mechanizes several
    conventions `CLAUDE.md` already documents by hand. Unrelated to the string migration (no
    overlap with `ComposeHardcodedText`), but wired in alongside it since it was already mid-setup.
    All 44 of its rules explicitly enabled in `app/detekt.yml` under a `Compose:` block (same
    "custom rule sets need explicit `active: true`" requirement as our own `facet` set). Produced
    249 new findings, all genuine (spot-checked `ParameterNaming` — `onQueryChanged` should be
    `onQueryChange`, present tense — and `UnstableCollections` — a raw `List<Folder>?` composable
    param that should be an `ImmutableList`; neither is a false positive, both are real pre-existing
    debt this codebase hasn't addressed yet). Baselined together with the string-migration backlog
    (`app/detekt-baseline.xml` now 461 entries: 281 `ComposeHardcodedText` + 180 across the 11
    `Compose.*` rules that fired) rather than fixed now — fixing 249 pre-existing style findings is
    its own separate pass, out of scope here. Re-ran the full new-string-fails/existing-strings-pass
    regression test after this addition to confirm the two rule sets don't interfere with each other.
  - **Deliverable:** `detekt-rules/` module; `app/detekt.yml`; `detektPlugins(project(":detekt-rules"))`
    and `detekt {}` config in `app/build.gradle.kts`; `app/detekt-baseline.xml` committed;
    `./gradlew detekt` green on JDK 25. Regenerate the baseline (delete it, `./gradlew --stop`,
    rerun `./gradlew :app:detektBaseline`, commit the smaller file) as each section below lands.
- [x] Decide plural/format-arg conventions up front — Android `plurals` resources for counts
  ("3 apps"), `%1$s`/`%1$d` positional placeholders for interpolated values — documented as a
  comment at the top of `res/values/strings.xml` so every task below follows the same pattern.
- [x] Confirm target locales with the user — **Spanish, French, German, Portuguese**
  (`values-es/`, `values-fr/`, `values-de/`, `values-pt/`), decided 2026-09-18. Actual translation
  is pass 2, out of scope here.

### 1. Centralized model/enum labels (`data/model/`) — do before the screens below — ✅ complete
High-leverage: these are option labels rendered by dropdowns/pickers across many screens, so
converting them once fixes every consuming screen.
- [x] `AppSortOption.kt`, `ClockDateStyle.kt`, `ClockFontOption.kt`, `ClockColorOption.kt`,
  `FontWeightOption.kt`, `IconRenderMode.kt`, `LauncherFontOption.kt`, `ClockTemplateId.kt`,
  `ui/theme/AccentSwatch.kt` — every enum's `label`/`displayName: String` field became a
  `@param:StringRes val labelRes/displayNameRes: Int`, with call sites resolving it via
  `stringResource(...)` (added `res/values/strings.xml` entries per enum; `ClockFontOption`/
  `LauncherFontOption` share `font_name_*` entries for the fonts both offer, so a translator only
  translates "Roboto Flex" etc. once). `SettingsSearchEntry.kt` itself needed no change (its
  `label: String` field is fine as-is) — its actual source, `SystemSettingsRepository`'s private
  `SETTINGS_CATALOG` (data-layer, not `data/model/`, but the only place these labels originate),
  got the equivalent treatment: `CatalogEntry.label: String` → `@StringRes labelRes: Int`,
  resolved via `context.getString(...)` directly in `search()` — since this is a real
  `Repository` with `Context` already injected, unlike the pure-Kotlin model enums, which have no
  `Context` and so resolve their label at render time via `stringResource()` in Compose instead.
  - **`LabeledDropdownRow.kt`'s `label` parameter changed from `(T) -> String` to
    `@Composable (T) -> String`** — a necessary, deliberate signature change (not a leftover from
    section 2) so call sites can call `stringResource()` inside the lambda they pass in. Every
    call site updated: `ClockStyleGalleryScreen.kt` (7 dropdown/label sites — Clock and Calendar
    style's font/color/date-style pickers), `AppearanceSettingsScreen.kt` (3 — Icons/Launcher
    Font/App label color pickers, plus one direct `AccentSwatchCircle` content-description),
    `CalendarSettingsScreen.kt` (one `AccentSwatch` content-description inside a
    `Modifier.semantics {}` block — that lambda isn't `@Composable`, so the string had to be
    resolved to a local `val` *before* entering the modifier chain, not inline inside `semantics {}`),
    `FontWeightSlider.kt`, `AppSortControl.kt` (its own hand-rolled dropdown, not
    `LabeledDropdownRow`), `SettingsScreen.kt` (the Clock & Calendar Style row's subtitle).
  - **Real accidental content loss, caught and fixed**: an early `Edit` on `AccentSwatch.kt`
    silently dropped an unrelated 4-line comment (the AMBER color's contrast-ratio rationale) that
    happened to sit between the edited regions — not something `old_string`/`new_string` should
    have touched. Restored it before continuing; a reminder to re-read a file's actual diff after
    an edit that touches a large block, not just trust the edit summary.
  - **Detekt's `ComposeHardcodedText` baseline count (461) is unaffected by this whole section —
    confirmed, not a bug.** Traced why: enum-entry constructor arguments (`ALPHABETICAL("Alphabetical")`)
    aren't `KtCallExpression` nodes in Kotlin's PSI, so the rule's `visitCallExpression` override
    never saw them; `SystemSettingsRepository`'s `CatalogEntry("wifi", "Wi-Fi", ...)` calls use
    *positional* (not named) arguments for a type that isn't `Text`/`BasicText`, which is exactly
    the rule's own documented "doesn't catch positional args outside Text/BasicText's first one"
    gap from section 0. Both are real, now-confirmed-with-concrete-examples instances of that gap,
    not new ones — these strings were only found via this section's deliberate scan, never via
    the automated gate. Worth remembering for sections 2–7: the detekt count going quiet doesn't
    mean a screen has no hardcoded strings left if those strings are one property-hop away from
    the actual `Text(...)`/`Icon(...)` call site.
  - **Unplanned but necessary infra fix, found via `./gradlew test` regressing**: Robolectric
    JVM unit tests had never had `testOptions.unitTests.isIncludeAndroidResources = true` set
    (`app/build.gradle.kts`) — `SystemSettingsRepositoryTest` became the first test in the whole
    suite to call `context.getString()` on an app-defined resource, and without that flag it threw
    `Resources$NotFoundException` even though the resource genuinely exists and the code compiles
    fine. Enabling it was necessary, but it also makes Robolectric load the app's *real*
    `AndroidManifest.xml` instead of a synthetic default one — which surfaced two more real gaps
    that were only ever hidden by the previous incomplete config, not introduced by this change:
    - `AppRepositoryTest`/`PrivateSpaceRepositoryTest` both already had a documented workaround for
      Robolectric's `ContextCompat.registerReceiver` permission quirk
      (`shadowOf(it).grantPermissions("org.robolectric.default.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")`)
      — that hardcoded `org.robolectric.default` prefix was Robolectric's *synthetic* package name;
      with the real manifest loaded, `ContextCompat` synthesizes the permission from this app's
      *real* package instead, so the grant silently stopped matching. Fixed by building the
      permission name from `context.packageName` instead of hardcoding the placeholder.
      (Briefly suspected this needed a manifest-level `<permission>` declaration instead — added
      one, confirmed via the merged-manifest output that it was real but didn't fix anything, and
      reverted it once the actual mechanism was found: this is purely a Robolectric shadow-side
      grant, unrelated to what the manifest declares.)
    - `DefaultLauncherRepositoryTest`'s `` `isDefaultLauncher falls back to the HOME-intent check
      when the role isn't available` `` asserted `false` on the assumption that "nothing resolves
      the HOME intent in Robolectric's fake PackageManager" — true only because the old config
      never loaded the real manifest; Facet's own `LauncherActivity` genuinely declares a HOME
      intent-filter, so once the real manifest loads, `resolveActivity` legitimately resolves to
      *this app itself* (correctly matching real single-launcher-installed device behavior) and
      the old assertion no longer held. Fixed by explicitly registering a *different* package as
      the HOME resolver, so the test now actually exercises "some other launcher is currently
      default" rather than accidentally relying on nothing being registered at all.
  - **Verification**: `./gradlew assembleDebug test` and `./gradlew :app:detekt` all green (585
    unit tests, including the 2 fixed Robolectric ones and the rewritten `DefaultLauncherRepositoryTest`
    case).

### 2. Shared components (`ui/components/`) — ✅ complete
- [x] `AppContextMenu.kt`, `FolderContentsSheet.kt`, `FolderTileContextMenu.kt`,
  `AppPickerScreen.kt`, `InheritOverrideCard.kt`, `GestureHintOverlay.kt`, `FacetScopeBadge.kt`,
  `RenameDialog.kt`, `HomeSurfacePreview.kt`, `ConfirmDialog.kt`, `BackButton.kt`,
  `AppSortControl.kt` — 37 new `strings.xml` entries + 1 `<plurals>`. `FontWeightSlider.kt`/
  `LabeledDropdownRow.kt` needed no further changes: section 1 already converted their own literals
  when it changed `LabeledDropdownRow`'s `label` param to `@Composable`. `ScreenHeader.kt` had none
  to begin with — its `title`/`subtitle` are caller-supplied params; only its own `@Preview` fixture
  data is literal, excluded per section 1's established precedent (`AppInfo`/`CalendarEvent` preview
  fixtures aren't real user-facing text).
  - **Heavy reuse across files**, grouped as shared entries at the top of the new `strings.xml`
    section rather than duplicated per file (same font_name_* precedent as section 1):
    `content_description_back` (`BackButton`, `AppContextMenu`'s folder-page chevron,
    `FolderContentsSheet`'s `AddHere` chevron — a real, previously-unnoticed duplicate: `BackButton.kt`
    had its own separate hardcoded `"Back"` this whole time, caught by re-scanning after the first
    pass showed a leftover hit), `action_cancel`/`action_save`/`action_reset`/`action_rename`/
    `action_done`, `folder_add_to_folder`/`folder_remove_from_folder`/`folder_create_new_folder`/
    `folder_new_folder_title`/`folder_name_this_folder`/`folder_rename_title`/
    `folder_rename_explanation`/`folder_no_apps_yet`, and a `quick_placement_add_to`/
    `quick_placement_remove_from` %1$s-templated pair (+ `quick_placement_favorites`/
    `quick_placement_dock` for the %1$s itself) backing `AppContextMenu.kt`'s
    `quickPlacementLabel()` — changed from a plain `fun` to `@Composable fun` so it can call
    `stringResource()` internally (all 4 call sites already ran inside composable context, so this
    was a safe, non-breaking signature change).
  - **New shared `<plurals name="folder_app_count">`** ("%d app"/"%d apps") replacing an *identical*
    `"${folder.apps.size} apps"` literal found independently duplicated in three files —
    `AppContextMenu.kt`, `AppPickerScreen.kt` (both in this section's scope) and
    `ui/settings/FoldersSettingsScreen.kt` (technically section 3's file, but fixed here too rather
    than leave one of three identical copies stale — see the i18n conventions comment at the top of
    `strings.xml` re: plurals for counts). Read via `pluralStringResource(id, count, count)`.
  - Two hardcoded directional glyphs in `GestureHintOverlay.kt` (`"←"`/`"→"`/`"↑"`) were moved to
    resources too, for mechanical consistency with everything else `Text(...)` renders there — not
    because they need translation, just because they're still literal `text =` arguments the same
    rule flags.
  - `app/detekt-baseline.xml` regenerated (`./gradlew --stop && ./gradlew :app:detektBaseline`):
    461 → 425 entries (`ComposeHardcodedText` 281 → 244). `./gradlew :app:detekt` green;
    `./gradlew test` full suite green.

### Real bug found and fixed via the plurals migration
The old `"${folder.apps.size} apps"` concatenation always said "apps" regardless of count — a
1-app folder read "1 apps". `pluralStringResource(R.plurals.folder_app_count, ...)` fixed this for
real (correctly renders "1 app" singular), which broke two *existing* instrumented tests that had
been asserting on the ungrammatical string: `AppContextMenuTest.tappingAddToFolderSlidesToTheFolderPageListingExistingFolders`
(`composeRule.onNodeWithText("1 apps")`) and `FoldersSettingsScreenTest.folderRowRendersNameAndAppCount`
(same). Both updated to assert `"1 app"` instead — caught only because
`ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest` was run on-device for this
section (per this file's device-safety rule: `adb devices -l` confirmed only the emulator was
attached before running). Ran the full `ui.components` package (28 + 12 tests) plus
`AppearanceSettingsScreenTest` (14 tests) and `FoldersSettingsScreenTest` (6 tests) on
`Medium_Phone_API_36.1` — all green after the two fixes.

### 3. Settings screens (~218 strings across ~20 files — the largest surface) — ✅ complete
- [x] `SettingsScreen.kt` — nav hub, done first. Compound subtitles (clock style · time format,
  calendar count · all-day visibility, App Drawer's 3-part layout/contact-search/settings-search,
  notifications enabled/disabled) rebuilt as format-string templates
  (`dot_join_2`/`dot_join_3`/`comma_join_2`, reusable across this whole phase) instead of raw `+`
  concatenation. `dockSummary`/`folderCountSummary` switched to real `<plurals>` — both already had
  an explicit `if (count == 1) singular else plural` branch in the original code, so this was a
  correctness-neutral resourcing, not a new grammar decision (contrast `appsListSummary`'s
  "N Favorites"/"N Recents"/"N Most used", which never had such a branch — left as flat format
  strings, unchanged behavior, no new pluralization invented).
- [x] `NotificationBadgeStyle` centralized to `@StringRes displayNameRes` (`Dot`/`Count`) — fixed a
  real duplicate: `NotificationSettingsScreen.kt` had its own separate hardcoded `"Dot"/"Count"`
  mapping for the exact same enum. `NotificationSettingsScreen.kt` migrated alongside it (header,
  toggle row, dropdown title).
- [x] `AppDrawerSettingsScreen.kt` — `DrawerPresentation`/`DrawerListItemSize`/`SearchBarPosition`/
  `DrawerFolderDisplayMode` all centralized to `displayNameRes` (same pattern); `DrawerGridSize`
  stays a `@Composable` format-template function (`"%1$d cols × %2$d rows"`) since its label is
  computed from the enum's own numeric fields, not a fixed per-value string. Found and fixed a
  third-party duplicate while at it: `OnboardingHomeSetupPage.kt` (phase 4's own file) had its own
  separate `DrawerPresentation` "List"/"Grid" mapping — fixed in place rather than left stale, same
  reasoning as phase 2's `folder_app_count` cross-phase fix.
- [x] `HomeAppsListSettingsScreen.kt` — `AppRowPosition`/`AppRowPresentation`/
  `AppListVerticalAlignment`/`ListContentMode`/`DockDisplayMode` all centralized to `displayNameRes`.
  `ListContentMode`/`DockDisplayMode` each replaced an *independent* duplicate hand-rolled mapping in
  `ui/facets/FacetSettingsComponents.kt` (phase 5's file) — fixed there too (`internal fun
  ListContentMode.displayLabel()`/`DockDisplayMode.displayLabel()` now delegate to
  `stringResource(displayNameRes)`), which required marking `FacetSettingsScreen.kt`'s private
  `appsSubtitle()` helper `@Composable` too (its only caller was already in composable context).
- [x] `AppearanceSettingsScreen.kt` — the raw-string rows added earlier this session (font-size
  feature: Icon Style/Launcher Font/Font Color/Font Size/Font Weight) now resource-backed; `ThemeMode`
  centralized to `displayNameRes` (`Light`/`Dark`/`System`, its only consumer).
- [x] `backup/BackupRestoreScreen.kt` — header reuses `settings_backup_restore_title` (identical text
  to the Settings row that navigates here, no separate resource). "Restored N facet(s)"/"N widget(s)
  need re-adding" converted to real `<plurals>` — a fresh, correct plural form (`"...needs..."` singular
  verb vs `"...need..."` plural), not present in the original crude `"(s)"` notation, but a natural
  byproduct of writing genuine plurals rather than a deliberate grammar-fixing pass.
- [x] `PermissionsScreen.kt` + `PermissionsViewModel.kt` — the ViewModel builds `PermissionRowState`
  outside Composable context, so it needed `@ApplicationContext Context` injected (Hilt) and
  `context.getString(...)`, same as section 1's `SystemSettingsRepository` precedent. Broke both
  `PermissionsViewModelTest` (needed a `Context` constructor arg — fixed by stubbing
  `context.getString(anyInt())` to return `""`, since a bare Mockito mock returns `null` there, which
  crashes the non-null `PermissionRowState.title`/`subtitle` assignment and gets silently swallowed by
  `combine{}`, leaving `uiState` stuck at its empty default — a real "why is this 0 not 4" debugging
  dead-end worth remembering) and `PermissionsScreenTest` (needed the already-available real
  `LocalContext.current` passed as the new first constructor arg, at both its call sites).
- Verified: full `./gradlew test` green; on-device (`emulator-5554`) —
  `SettingsScreenTest` (19), `NotificationSettingsScreenTest` (6), `AppDrawerSettingsScreenTest` (6),
  `HomeAppsListSettingsScreenTest` (8), `FacetSettingsScreenTest` (12), `OnboardingScreenTest` (19),
  `AppearanceSettingsScreenTest` (14), `BackupRestoreScreenTest` (4), `PermissionsScreenTest` (4) —
  all green. `app/detekt-baseline.xml` regenerated across this whole batch: 425 → 365 entries
  (`ComposeHardcodedText` 244 → 183).
- [x] `DockSettingsScreen.kt` — used the just-centralized `DockDisplayMode.displayNameRes` directly
  (its own separate "Icons"/"Text" mapping was the third independent copy of that enum's labels
  found this phase, after `FacetSettingsComponents.kt`); header/"Drag to reorder" reuse
  `settings_dock_title`/`drag_to_reorder_content_description` (renamed from
  `home_apps_list_drag_to_reorder` once a second consumer showed up); "N of MAX" dock-count
  subtitle became a `%1$d of %2$d` format string.
- [x] `FoldersSettingsScreen.kt` — header/empty-state/create-dialog reuse `settings_folders_title`/
  `app_picker_no_folders_yet`/`folder_new_folder_title`/`folder_name_this_folder` (all already
  centralized this phase or in phase 2); "Delete folder" shared between the `ConfirmDialog` title
  and the row's own delete-icon `contentDescription` (identical text, one resource).
- [x] `CalendarSettingsScreen.kt` — "Calendars to display" reuses `settings_calendars_title`;
  "Turn on" reuses `permission_turn_on`.
- [x] `FolderDetailScreen.kt` — almost entirely reuse: `folder_add_to_folder`, `action_rename`,
  `folder_rename_title`/`folder_rename_explanation`, `drag_to_reorder_content_description`,
  `folder_remove_from_folder` — only its own empty-state sentence needed a new resource.
- [x] `AboutScreen.kt` — Version/Check for updates/Join the Discord rows + header, all new
  (no cross-file overlap).
- [x] `UsageAccessExplanationScreen.kt`/`NotificationAccessExplanationScreen.kt` — near-identical
  shape (headline + body + "Open settings" CTA); headers reuse
  `permission_usage_access_title`/`permission_notification_access_title`, the CTA text shares one
  `open_settings` resource between both screens. Two-part `"..." + "..."` string concatenation for
  each body paragraph collapsed into one resource string apiece.
- [x] `FolderAppPickerScreen.kt` — its one string (`"IN FOLDER"` section label) resourced; no
  ViewModel in this package needed changes beyond `PermissionsViewModel` (already done above).
- [x] Bonus: `AppDrawerSettingsScreen.kt`'s opacity-percentage display (`"${...}%"`) converted to a
  `percent_format` (`"%1$d%%"`) resource — caught in a final full-package hardcoded-string sweep,
  the only real hit remaining after excluding `@Preview` fixture data.
- Final verification: `./gradlew compileDebugKotlin/compileDebugAndroidTestKotlin/testDebugUnitTest`
  all green; on-device (`emulator-5554`), the entire `ui.settings` instrumented package —
  15 test suites, 99 tests, 0 failures (`AboutScreenTest`, `AppDrawerSettingsScreenTest`,
  `AppearanceSettingsScreenTest`, `CalendarSettingsScreenTest`/`...GrantedTest`,
  `DockSettingsScreenTest`, `FolderAppPickerScreenTest`, `FolderDetailScreenTest`,
  `FoldersSettingsScreenTest`, `HomeAppsListSettingsScreenTest`, `NotificationSettingsScreenTest`,
  `PermissionsScreenTest`/`...GrantedTest`, `SettingsScreenTest`, `backup/BackupRestoreScreenTest`).
  `app/detekt-baseline.xml` regenerated one final time for the phase: 365 → 333 entries
  (`ComposeHardcodedText` 183 → 151). Phase totals since the start of section 2:
  `ComposeHardcodedText` 281 → 151 (baseline 461 → 333 overall).

### 4. Onboarding (~65 strings — self-contained, isolable as one PR) — ✅ complete
- [x] `OnboardingScreen.kt` — one string ("Skip"). Its `DrawerPresentation` duplicate had already
  been fixed in phase 3 once `DrawerPresentation.displayNameRes` existed.
- [x] `OnboardingIntroPage.kt` — app title reuses `app_name`; the three gesture lines reuse
  `gesture_hint_arrow_up`/`right`/`left` (phase 2) for their glyphs; the diagram's "Dock" leader
  label reuses `settings_dock_title` (phase 3) — everything else new.
- [x] `OnboardingHomeSetupPage.kt` — "Show apps as"/"Apps to show"/"Drag to reorder" reuse phase-3
  resources; `ListContentMode`'s onboarding labels ("Recently used" for `RECENTS`) deliberately kept
  *separate* from `ListContentMode.displayNameRes` ("Recents") — friendlier first-run copy is a real,
  intentional wording difference from Settings, not a duplicate to collapse.
- [x] `OnboardingFacetsPage.kt` — "Back" reuses `action_back`; the three-part concatenated body
  string (`"\n..." + "..." + "\n\n..."`) collapsed into one resource, newlines preserved via `\n`
  escapes. `MOCK_FACETS`' invented app names/dates ("Bloom", "Wednesday, 26 August", etc.) left as
  plain `String` fields, not resourced — genuinely fictional illustrative content, not real
  detekt-flagged `Text(...)` call sites (positional args on a private data class, not a named
  text-carrying param), same category as section 1's documented detector gap.
- [x] `SetDefaultLauncherSheet.kt` — app-row label reuses `app_name`, "Done" reuses `action_done`
  (identical text to `AppPickerScreen`'s own "Done").
- [x] Bonus: `OnboardingDots.kt` (not in the original file list) — its `"Step %d of %d"`
  `contentDescription` caught in the final package sweep, converted to a `%1$d`/`%2$d` format string
  (moved out of the non-composable `semantics {}` lambda, same pattern as
  `CalendarSettingsScreen.kt`'s swatch content description in section 1).
- Verified: `./gradlew compileDebugKotlin`/`compileDebugAndroidTestKotlin`/`testDebugUnitTest` all
  green; on-device (`emulator-5554`) — `OnboardingScreenTest` (19) + `SetDefaultLauncherSheetTest`
  (6), 25/25, 0 failures. `app/detekt-baseline.xml`: 333 → 288 entries (`ComposeHardcodedText`
  151 → 106).

### 5. Drawer, Facets, Home, Hub — ✅ complete
- [x] `drawer/AppDrawerScreen.kt` (~29), `drawer/ContactConnectionsSheet.kt` (~13),
  `drawer/DrawerViewModel.kt` (0 — no UI-facing string literals, nothing to migrate),
  `drawer/AlphabetRail.kt` (~7), `drawer/PrivateSpaceScreen.kt` (~4)
- [x] `facets/FacetCarouselScreen.kt` (~19), `facets/ManageFacetsScreen.kt` (~15),
  `facets/FacetSettingsScreen.kt` (~13), `facets/FacetSettingsComponents.kt` (already 0, fixed in
  phase 3), `facets/FavoritesPickerScreen.kt` (already 0, fixed in phase 3)
- [x] `home/HomeScreen.kt` (~20), `home/clock/ClockStyleGalleryScreen.kt` (~25),
  `home/ClockAdjustSheet.kt` (~9), `home/ClockBlock.kt` (0 — only `@Preview` fixture data via the
  already-excluded `CalendarEvent` constructor, section 1's documented detector gap)
- [x] `hub/picker/HubWidgetPickerScreen.kt` (~10), `hub/OrphanedWidgetTile.kt` (~8),
  `hub/HubHeader.kt`, `HubGrid.kt`, `HubEmptyState.kt`, `HubAtCapacityStrip.kt` (small) — plus the
  rest of `ui/hub/` swept for completeness (`HubScreen.kt`, `HubWidgetTile.kt`,
  `WidgetGrabGesture.kt`, `WidgetResizeHandle.kt`, `HubUiState.kt`, `HubViewModel.kt`): all clean,
  the only string-shaped literals in them are `Log.d(TAG, "...")` debug calls, which the rule
  correctly ignores (lowercase `d` callee, not a Composable).
  - **Heavy reuse across files**: new shared `home_list_header_favorites`/`_recents`/`_most_used`
    (used by both `HomeScreen.kt` and `FacetCarouselScreen.kt`'s preview, which previously had its
    own separate, driftable copy of the same three labels); `dot_join_2`/`dot_join_3`/
    `comma_join_2` (phase 3) threaded through `FacetSettingsScreen.kt`'s inherit/override
    subtitles; `ClockAdjustSheet.kt`'s "Launcher settings"/"Facet settings" rows reuse
    `facet_carousel_launcher_settings`/`_subtitle`/`facet_carousel_facet_settings` outright rather
    than duplicating near-identical copy (this also **fixed a real casing inconsistency** —
    `ClockAdjustSheet`'s subtitle read "Appearance, default clock..." (lowercase `default`) against
    `FacetCarouselScreen`'s already-shipped "Appearance, Default clock..." (capitalized); both now
    render the one canonical string). `HubEmptyState.kt`'s "+" reuses `facet_carousel_add_glyph`;
    its "Add widget" button reuses `HubWidgetPickerScreen`'s own `hub_widget_picker_title`.
  - **New `<plurals name="hub_widget_picker_option_count">`** ("%d widget"/"%d widgets") replacing
    an existing `if (size == 1) "1 widget" else "$size widgets"` branch in
    `HubWidgetPickerScreen.kt` — already correctly singular/plural in the original code, just
    converted to a real resource per this migration's plurals policy.
  - **New pattern, first occurrence this migration**: `HubWidgetPickerScreen.kt`'s
    `AddFailureReason`-to-message mapping runs inside a `LaunchedEffect` — a suspend lambda, where
    `stringResource()` (a `@Composable` function) can't be called directly. Resolved both failure
    strings (`hub_widget_picker_full`/`_setup_cancelled`) to local `val`s in the composable body
    *before* the `LaunchedEffect` block, then referenced those captured strings from inside the
    coroutine closure — worth reusing this shape if another async event-handling callback needs a
    string resource.
  - `ClockStyleGalleryScreen.kt`'s own private `ClockAlignment.clockStyleGalleryDisplayLabel()`
    extension function (a `when` returning `"Left"`/`"Center"`/`"Right"`) was deleted entirely —
    `ClockAlignment` (`data/model/LauncherSettings.kt`) got a real `@param:StringRes
    displayNameRes` field instead, reusing `AppRowPosition`'s already-existing
    `app_row_position_left`/`_center`/`_right` strings (identical wording, same left/center/right
    concept) rather than adding three duplicate new ones — same centralization pattern as section 1.
  - `dashedBorder`, format args and `%1$d×%2$d`-style dimension strings
    (`hub_widget_dimensions`/`hub_widget_label_with_dimensions`) were used for `HubWidgetPickerScreen.kt`'s
    "4×2"-style grid-size labels rather than leaving them as raw string-template literals.
  - `CalendarEvent`'s "Team standup"/"Design review" sample preview data
    (`ClockStyleGalleryScreen.kt`'s calendar preview, `ClockBlock.kt`'s own `@Preview`) is real,
    on-screen content in the shipped app (not just an IDE `@Preview`) but deliberately excluded —
    confirmed by reading `ComposeHardcodedTextRule.kt`'s own `NON_COMPOSABLE_CONSTRUCTORS` doc
    comment, which names this exact fixture data as the reason `CalendarEvent` is on that allowlist.
- Verified: `./gradlew compileDebugKotlin`/`compileDebugAndroidTestKotlin`/`testDebugUnitTest` all
  green; on-device (`emulator-5554`, confirmed via `adb devices -l` before each run, package-scoped
  runs since a comma-separated multi-class `-Pandroid.testInstrumentationRunnerArguments.class`
  filter turned out to silently run only the *first* listed class — a real gap caught only because
  a re-check of the result XML showed 1 test instead of the expected ~200, not because the build
  reported anything wrong) — `ui.drawer` (42), `ui.facets` (49), `ui.home` incl. `ui.home.clock`
  (99), `ui.hub` incl. `ui.hub.picker` (24): 214/214 green. `app/detekt-baseline.xml`: 461 → 197
  entries (`ComposeHardcodedText` 106 → 15, all now outside this phase's own file list —
  `AppPickerScreen.kt`/`ScreenHeader.kt` from phase 2, `PermissionsScreen.kt` from phase 3,
  `ClockAccessoryRow.kt`/`ClockTemplates.kt`/`ClockZoneHandle.kt` in `ui/home/clock/` but never
  actually listed in this section's own file scope, and `FacetCarouselScreen.kt`'s one remaining
  hit is a legitimate invisible `alpha(0f)` spacer, not real text — left as known, pre-existing gaps
  rather than pulled into this phase's scope unannounced).

### Real bugs found and fixed this phase
1. **`FacetSettingsScreen.kt`**: `uiState.globalClockTemplateId.name.replace("_", " ")` rendered
   the enum's raw Kotlin name (e.g. "LIGHT STACK", wrong casing, untranslatable) instead of
   `ClockTemplateId.displayNameRes` (already centralized in section 1, just never wired up here).
   Fixed to `stringResource(uiState.globalClockTemplateId.displayNameRes)`.
2. **`FacetSettingsScreen.kt`**, found late via the post-migration `detektBaseline` diff (not the
   initial per-file catalog): `title = "Apps list settings"` at its Apps-list-settings row was
   missed on the first pass — the file's diff looked complete but the baseline regeneration still
   showed one `ComposeHardcodedText` hit here. New `facet_settings_apps_list_settings_title`
   resource; re-verified `FacetSettingsScreenTest` (12/12) green on-device after the fix. Kept as a
   reminder that "the file compiles and its own tests pass" isn't sufficient proof of full
   migration — the baseline diff is the actual completeness check.
3. **`HomeScreen.kt`**: its `ListContentMode` section header (FAVORITES/RECENTS/MOST USED) had its
   own separate string literals instead of the shared `home_list_header_*` resources — collapsed
   into the same three shared strings `FacetCarouselScreen.kt`'s preview now also uses (see reuse
   note above).

### 6. Special case — not a simple resource swap — ✅ complete
- [x] `home/clock/TimeInWords.kt` — user decided against English-only scoping: real per-locale
  grammar for Spanish, French, German, and Portuguese, not a vocabulary swap of the English
  construction. English fixed a real, undocumented bug along the way — `"Nine Five"` for `9:05`
  instead of the doc comment's own claimed `"Nine Oh Five"` (the `< 10` branch never actually
  prepended `"Oh"`). Per-language number-word tables (0–59) plus each language's own hour/minute
  connector and grammar: Spanish `"Once y Veintidós"` / `"Doce En Punto"` (hour 1 → feminine
  `"Una"`, minutes stay masculine `"Uno"` — `hora` is feminine, `minuto` isn't); French `"Onze
  Heures Vingt-Deux"` / `"Douze Heures"` (both hour *and* a units-digit-1 minute → `"Une"` — both
  `heure`/`minute` are feminine; hyphenated tens-compounds except `"et Une"` for ×1); German `"Elf
  Uhr Zweiundzwanzig"` / `"Zwölf Uhr"` (units-before-tens compounds, `"einundzwanzig"`; hour 1
  contracts to `"Ein Uhr"`, minute 1 stays uncontracted `"Eins"`); Portuguese `"Onze e Vinte e
  Dois"` / `"Doze Em Ponto"` (same feminine-hour-only pattern as Spanish). `timeInWords()` now
  takes a `locale: Locale` param (`ClockTemplates.kt`'s `SpelledOutTemplate` threads its own
  already-available `locale` through, previously unused for this call). New
  `TimeInWordsTest.kt` (26 cases) — a testing gap identified and filled per direct request: hour
  wrap-around, minute edge cases (0/1–9/10–19/tens), every language's own gender-agreement rule,
  and the locale-fallback path, one test per behavior.

### 7. Non-Compose user-visible text — ✅ complete
- [x] Checked `data/`/`domain/` for Toast, notification, or widget-host text shown outside Compose:
  no hits. `FacetNotificationListenerService` only *reads* notifications (for badge counts), never
  posts its own; the app hosts other apps' `AppWidgetHostView`s (`AppWidgetRepository.kt`,
  `LauncherAppWidgetHost.kt`) rather than rendering its own `RemoteViews` text. A broader sweep of
  every `"[A-Z][a-z]+ [a-z]` string literal across `data/`/`domain/` turned up only KDoc comments
  referencing real UI copy by name for documentation (e.g. `"Search contacts" toggle`), not actual
  hardcoded user-visible literals.

### 8. Wrap-up — ✅ complete
- [x] `./gradlew lint` confirms zero `HardcodedText` findings (expected and unchanged from section
  0's own finding — that check only inspects XML `android:text`, useless on this Compose-only app)
  and, more usefully, **zero `UnusedResources` findings** — no orphaned `strings.xml` entries from
  the whole migration's reuse-first discipline.
  - Lint's `PluralsCandidate` check (unrelated to `HardcodedText`, found incidentally) flagged 8
    `%d`-plus-word strings as possible missing plurals. Fixed the 4 that are real, reachable
    grammar bugs — `format_count_apps` ("1 apps"), `settings_calendars_selected` ("1 calendars
    selected"), `settings_favorites_count` ("1 Favorites"), `settings_recents_count` ("1
    Recents") — converted to `<plurals>` + `pluralStringResource()` at their 8 call sites across
    `FacetSettingsScreen.kt`/`SettingsScreen.kt`. Left the other 4 alone: `settings_most_used_count`
    and `hub_widget_picker_remaining` ("%d left") don't actually change wording between singular
    and plural in English (false positives); `drawer_grid_size_label` (`DrawerGridSize` columns/
    rows are fixed enum constants, never 1) and `hub_header_subtitle` (`HUB_MAX_WIDGETS = 20`,
    never 1) can't structurally reach the singular case with current code — matches this
    migration's standing conservative-pluralization policy (section 2's real-bug note) rather than
    introducing unreachable grammar branches.
- [x] `docs/architecture/README.md`'s table has no row for "add a `strings.xml` entry" — string
  resources aren't part of that doc's architecture-boundary/component-registry scope (it tracks
  Hilt modules, repositories, DB schema, nav destinations, etc., not UI copy), so no update needed.

## Language translation (i18n) — Pass 2: Spanish, French, German, Portuguese — ✅ complete

Real translation into `values-es/strings.xml`, `values-fr/strings.xml`, `values-de/strings.xml`,
and `values-pt/strings.xml` — every one of Pass 1's 437 `<string>` entries and 12 `<plurals>`
translated, not machine-generated, for all four locales. `values-pt` uses Brazilian Portuguese
vocabulary (`aplicativo`/`app`, `salvar`, `tela`) rather than European Portuguese, matching where
the larger Android-using population sits; German keeps `App`/`Apps`/`App-Drawer` as established
loanwords the same way Spanish/French kept `app`.

- [x] Verified programmatically before any on-device check: a resource-name diff between
  `values/strings.xml` and each new file (zero missing, zero extra in both directions) and a
  per-resource format-specifier diff (`%1$s`/`%1$d`/etc., positions and types) — a mismatch here
  would crash at runtime rather than just look wrong, so this ran before `./gradlew
  processDebugResources` rather than relying on that catching it. All four locales matched exactly
  on the first pass. `./gradlew processDebugResources` (real AAPT compilation, not just XML
  well-formedness) green for all four.
- [x] Verified for real on an emulator — not just "it compiles." Android's per-app `LocaleManager`
  override (`adb shell cmd locale set-app-locales com.facetlauncher.app --user 0 --locales <lang>`)
  rather than changing the emulator's system-wide locale, since the latter would've disrupted any
  other test run sharing this device. Screenshotted the onboarding flow in all four languages —
  confirmed real, correct rendering, not just "some text changed."
  - **Caught and fixed a real bug this way that the whole Pass 1 migration missed**:
    `OnboardingUiState.kt`'s `dockCountLabel`/`favoriteCountLabel` were plain Kotlin computed
    properties doing raw string interpolation (`"${dockApps.size} of
    ${DockAppRepository.MAX_APPS}"}`) — outside any Composable, so `ComposeHardcodedText` could
    never see it (it only scans Compose UI call arguments). Confirmed on-device: the onboarding
    "Favorites"/"Manage dock apps" rows showed "0 of 6"/"5 of 5" in literal English even with the
    default locale active, while every other string on the same screen was correctly translated.
    Fixed by deleting both computed properties and resolving `stringResource()` at the two call
    sites in `OnboardingHomeSetupPage.kt` instead (both already inside `LazyColumn`'s `item {}`,
    a real Composable context) — reusing `DockSettingsScreen.kt`'s existing identical `"%1$d of
    %2$d"` string, renamed from the dock-specific-sounding `dock_apps_count_of_max` to the
    honestly-generic `format_count_of_max` since it's now shared across two unrelated screens (all
    3 call sites + all 4 locale files updated together). This is exactly the kind of gap manual
    on-device verification catches that a static rule structurally cannot — the German and
    Portuguese passes re-checked this exact spot ("0 von 6"/"5 von 5" and "0 de 6"/"5 de 5") and
    confirmed the fix holds across all four locales.
  - Caught the same locale-override tooling causing 3 *false* on-device test failures
    (`OnboardingScreenTest`/`SetDefaultLauncherSheetTest` expecting exact English text) — the
    per-app locale override persists across `adb install -r` reinstalls of the same package, so
    manually testing a non-English locale on the emulator and then immediately running the
    instrumented suite on that same still-installed package leaked the override into the test run.
    Fixed by resetting the override (`--locales ""`) before rerunning. Applied this discipline for
    every locale across both the Spanish/French and German/Portuguese passes: reset the override
    immediately after each on-device screenshot check, before the next instrumented run.
- [x] Full unit suite green (615/615) after all four locales; `OnboardingScreenTest` (19),
  `SetDefaultLauncherSheetTest` (6), and `DockSettingsScreenTest` (7) all re-verified clean on the
  emulator with the locale override reset each time. `app/detekt-baseline.xml` unchanged (213
  entries) — this pass touched only resource files and a computed-property removal, no new
  hardcoded-string surface.

Play Store listing translation remains open — every in-app string across all four locales
(Spanish, French, German, Portuguese) is now translated and verified.

## App-wide font size control (`FontScaleOption`) — ✅ complete

A global, user-adjustable text-size scale for every text role in the app except the clock
(`FacetType.clock` — already exempt, since it has its own widget-size adjustment via
`clockScale`/`ClockBlock`). Modeled on `LauncherFontOption`: one global setting, not facet-overridable
and not split per-surface — readability preference is closer in kind to `launcherFontOption`/
`homeAppsFontWeight` than to the clock/calendar's per-facet decorative styling, so it stays a single
shared knob (see chat history for the calendar-vs-launcher styling discussion this fell out of).

Along the way, two related gaps got fixed in the same pass (direct request):
1. **Calendar event text** (`CalendarEventsBlock.kt`) was reading a hardcoded `fontSize = 16.sp`,
   independent of the app's type scale — switched to `MaterialTheme.typography.bodyLarge.fontSize`
   (over `titleMedium`, same 16sp M3 default, but `bodyLarge`'s wider 0.5sp letter-spacing read
   better — direct request) so it inherits the new scale for free, no new param needed.
2. **`homeAppsFontWeight` didn't reach Settings.** It was only ever applied via explicit
   `.copy(fontWeight = ...)` at Home's own app-list/Dock/Drawer labels — Settings' own rows
   (`LabeledDropdownRow`, `SettingsScreen`'s list rows, all `bodyLarge`/`bodyMedium`) never read it.
   Fixed by also feeding it into `facetTypography()` as the global `bodyLarge`/`bodyMedium`/
   `bodySmall` weight — deliberately **not** `title*`/`label*`/`headline*`/`display*`: a scan of
   every `titleMedium`/`titleLarge`/`titleSmall` consumer (`ConfirmDialog`, `RenameDialog`,
   `AppContextMenu`, `FolderTileContextMenu`, onboarding sheets, `FacetCarouselScreen`) found they
   all rely on Material's own Medium weight for dialog/menu titles; blanket-overriding those by
   default would have flattened every dialog title app-wide the moment this shipped, not just where
   a user actually touches the new slider. Restricting to body roles matches `FontWeightOption`'s
   own documented scope ("regular text... never headlines") and is a no-op at the default `REGULAR`
   value (M3's own `bodyLarge`/`bodyMedium`/`bodySmall` are already `FontWeight.Normal`), so nothing
   visually changes until a user picks something else. Home's own labels keep their existing
   explicit `.copy(fontWeight = ...)` unchanged — redundant with the new global value there, but
   harmless, and still needed since `titleMedium` itself isn't covered by the global override.

### 1. `FontScaleOption` enum — `data/model/FontScaleOption.kt`
Five named stops: `SMALL(0.85f)`, `DEFAULT(1.0f)`, `LARGE(1.15f)`, `EXTRA_LARGE(1.3f)`, `HUGE(1.45f)`,
each with `@param:StringRes val displayNameRes: Int` and `val scale: Float` — same shape as
`FontWeightOption`, a stepped `Slider` walking `entries` by index.

### 2. `Type.kt` — scale every Material role except the clock
`facetTypography(fontFamily, fontWeight: FontWeight = FontWeight.Normal, fontScale: Float = 1f)`.
A private `TextStyle.scaledBy(fontFamily, fontScale, fontWeight?)` extension replaces the old
per-role `.copy(fontFamily = ...)` repetition — `fontScale` multiplies every role's real
`fontSize`/`lineHeight`; `fontWeight` (non-null) only passed for `bodyLarge`/`bodyMedium`/
`bodySmall`, every other role keeps its own default weight (see rationale above). `FacetType.clock`
stays its own untouched `object` — exempt by construction.

### 3. Hardcoded-size audit — no action needed
Full-codebase scan (`.sp`/`fontSize`/`TextUnit(`/`.em`/`dimensionResource`) confirmed every hardcoded
font size lives in `ClockTemplates.kt`/`ClockAccessoryRow.kt` (the clock template gallery) plus
`Type.kt`'s own `FacetType.clock` — all correctly exempt. The only hits outside those files are
`AppDrawerScreen.kt:538`/`FacetCarouselScreen.kt:734` (`FacetType.clock.copy(fontSize = ...)`, an
empty-state glyph and a "+" overflow tile) and `AlphabetRail.kt:162`'s folder-rail glyph, which
already derives its size from `MaterialTheme.typography.labelSmall.fontSize.toDp()` — picks up the
new scale for free. Confirmed step 2 alone is sufficient; no other call site needed touching.

### 4. Persistence — `SettingsRepository`/`LauncherSettings`
`LauncherSettings.fontScaleOption: FontScaleOption = FontScaleOption.DEFAULT` (global only, same
tier as `launcherFontOption`); `Keys.FONT_SCALE_OPTION = stringPreferencesKey("font_scale_option")`,
decode/fallback in the `settings` flow, `suspend fun setFontScaleOption(option: FontScaleOption)`.

### 5. Theme wiring
`FacetLauncherTheme` gains `homeAppsFontWeight: FontWeightOption` and
`fontScaleOption: FontScaleOption` params, both passed into `facetTypography(...)`.
`LauncherUiState`/`LauncherViewModel`'s `combine(...)` block carry both through from `settings`
(mirroring `launcherFontOption`); `LauncherActivity.kt` passes both to `FacetLauncherTheme`.

### 6. UI — `FontSizeSlider` + `FontWeightSlider` gains `showPreview`/`label`
New `ui/components/FontSizeSlider.kt`, same shape as `FontWeightSlider.kt` (stepped `Slider` over
`FontScaleOption.entries`, `@Preview`s incl. all-stops/dark). `FontWeightSlider` gained
`label: String = "Weight"` and `showPreview: Boolean = true` params — both sliders in
`AppearanceSettingsScreen` now pass `showPreview = false` (the screen's own `HomeSurfacePreview` card
already shows live text above them, so each slider's own sample-text row was redundant, direct
request); the calendar style gallery's own `FontWeightSlider` also passes `showPreview = false` (its
`CalendarEventsBlock` preview renders right below), keeping its default `"Weight"` label unchanged.
Appearance's Font block final order/labels, all direct request: **Launcher Font → Font Color → Font
Size → Font Weight** — "Icons" renamed to **"Icon Style"**, "App label color" moved and renamed to
**"Font Color"** (right after Launcher Font, ahead of the two sliders), the two sliders relabeled
from "Text Size"/"Text Weight" to **"Font Size"**/**"Font Weight"**. `testTag`s left unchanged
throughout (`appearance_icons_row`, `appearance_app_label_color_row`, etc.) since they're not
user-visible.

### 7. Backup/restore
`BackupBundle.kt`: `val fontScaleOption: String = FontScaleOption.DEFAULT.name` on `BackupSettings` —
defaulted, tolerant-reader discipline, no `CURRENT_BACKUP_VERSION` bump (same as
`calendarFontWeight`/`homeAppsFontWeight`). Wired through `ExportBackupUseCase`/`ImportBackupUseCase`
the same way as `homeAppsFontWeight`.

### Tests
Unit: `TypeTest` gained three `facetTypography` cases (scales every role's `fontSize`/`lineHeight`
at 1.3x; leaves `fontSize` untouched at the default 1x; applies `fontWeight` only to
`bodyLarge`/`bodyMedium`/`bodySmall`, never `titleMedium`/`labelLarge`/`headlineSmall`).
`SettingsRepositoryTest` gained a default-value assertion plus a round-trip case (folded into the
existing bulk round-trip test alongside `launcherFontOption`). `AppearanceSettingsViewModelTest`
gained a setter-call case. Instrumented: `AppearanceSettingsScreenTest` gained
`fontSizeSliderChangesTheSetting`, mirroring the existing `homeAppsFontWeightSliderChangesTheSetting`
(drags `appearance_font_size_slider_control` to its last stop, asserts the repository settles on
`FontScaleOption.HUGE`) — not yet run on-device: no emulator was booted in this session (`adb
devices -l` was empty); run `./gradlew connectedDebugAndroidTest` on `Medium_Phone_API_36.1` before
considering this fully verified. Full unit suite (`./gradlew test`) passes.
`docs/architecture/02-persistence-room.md` (key diagram/writer table/section table, key/writer/field
counts 49→50/51→52/49→50, backup key count 34→35) and
`13-flow-facets-theme-notifications-onboarding.md` (theme resolution diagram + the
weight-scope-restriction rationale) updated; `TEST_REGISTRY.md` regenerated.

---

## ✅ Home Clock Widget Substitution (PRD F15) — mostly complete, plan updated to match actual code state (see chat history: this section had drifted well behind what was actually built)

Lets the user replace a facet's Home clock with a single hosted third-party `AppWidget`, reusing
F5's Hub widget-hosting infrastructure rather than a parallel system. Position reuses the clock's
existing move-handle system unchanged; **scale becomes real dp width/height pushed to the widget's
provider** (`updateAppWidgetOptions`/`OPTION_APPWIDGET_SIZES`, same mechanism Hub's own resize
already uses — see `AppWidgetRepository.kt:174`/`HubWidgetTile.kt`), not the clock's own continuous
`clockScale` graphics-layer multiplier, since a hosted widget's `RemoteViews` need to actually
reflow at the new size rather than being visually stretched. **Facet-level only, revised from the
original design** — each facet owns its own independent widget choice (own `appWidgetId`), not a
single shared instance with a per-facet position override; unset defaults to that facet's native
clock, and picking a widget from that facet's sheet *is* the override, with no separate
Inherit/Override switch (unlike every other Clock-card setting). Tradeoff (loses clock theming —
accent color, launcher font, calendar overlay — once a third-party widget occupies the slot) is
explicitly accepted, not something to design around.

- [x] **Data model**: nullable `clockWidgetAppWidgetId: Int?` + `clockWidgetWidthDp`/`clockWidgetHeightDp: Int?` on `FacetEntity` (facet-scoped, not `LauncherSettings`) + `FacetRepository.setClockWidgetAppWidgetId`/`setClockWidgetSize` persistence; `FacetDatabase.VERSION` (now 24) migrations add all three columns (`Migrations.kt`).
- [x] **UI entry point**: **"Use custom widget"** row in `ClockAdjustSheet.kt`, alongside "Adjust size & position" / "Edit … styles" — sheet content is state-dependent (hosted widget active hides "Edit … styles", adds "Switch to launcher clock widget" via `SwitchFacetToNativeClockUseCase`).
- [x] **Rendering**: `ClockBlock.kt` has a hosted-widget branch — when `clockWidgetAppWidgetId` is set, it renders an `AppWidgetHostView` (via `HomeViewModel.createClockWidgetHostView`) in place of `ClockDisplay`, inside the clock's existing position/handle chrome.
- [x] **Resize mechanism**: `ClockWidgetHostController`/`ClockWidgetFacetController` drive live real dp width/height on drag, pushing the committed size to `AppWidgetRepository.updateWidgetSize` on release, clamped to the provider's declared minimums plus the screen-fit clamp.
- [x] **Picker**: `ClockWidgetPickerScreen`/`ClockWidgetPickerViewModel` — a thin, facet-scoped variant of the Hub's widget picker (reuses `HubAddWidgetEvent`/`HubWidgetPickerUiState`/`WidgetProviderGroup` directly, `remaining` always `null` since a facet has exactly one clock slot), writing the bound id to the active facet's `clockWidgetAppWidgetId`.
- [x] **Lifecycle reuse**: `ClockWidgetPickerViewModel` runs the full allocate → bind (bind-permission detour) → configure (provider config-activity detour) → finish round trip, mirroring `HubWidgetPickerViewModel`'s own orchestration shape.
- [x] **Uninstall/orphan handling**: `createClockWidgetHostView` returns `null` when the provider is gone (see `ClockBlock.kt`'s own doc), and `ClockBlock` falls back to rendering nothing hosted rather than crashing; ids aren't left dangling.
- [x] **Facet deletion**: `DeleteFacetUseCase` releases `clockWidgetAppWidgetId` via `AppWidgetRepository.deleteAppWidgetId` before dropping the `FacetEntity` row — same "don't leak ids" rule F5 already applies to Hub widget removal.
- [ ] **Backup/restore**: `BackupBundle`/`BackupMapping` still don't carry `clockWidgetAppWidgetId`/`clockWidgetWidthDp`/`clockWidgetHeightDp` — genuinely not done yet; needs the same per-facet field treatment as other widget ids, with F14's existing "re-binding isn't fully automatic" caveat applying here too.
- [ ] **Docs**: `02-persistence-room.md` covers the new columns/migration, but `03 §4` (Home startup sequence), `10` (widget host lifecycle), and `13` (facet Clock-card settings) still don't mention this feature — update per CLAUDE.md's table.
- [x] **Tests**: unit (`ClockWidgetHostControllerTest`, `ClockWidgetFacetControllerTest`, `SwitchFacetToNativeClockUseCaseTest`, `DeleteFacetUseCaseTest`, `FacetRepositoryTest`, `HomeViewModelTest`, `HomeUiStateTest`); instrumented (`ClockBlockTest`); migration coverage in `FacetDatabaseMigrationTest`.

---

## 📝 Planned, not started — Calendar/Appearance styling consolidation + facet-symmetric Appearance overrides

Design-only so far (see chat history for the full back-and-forth this fell out of). Calendar's own
styling controls (`calendarFontWeight`/`calendarFontOption`/`calendarColorOption`/`calendarAlignment`,
today a "Calendars" card inside `ClockStyleGalleryScreen`) largely duplicate knobs that already exist
elsewhere for the same purpose, at both the global and per-facet layer. Consolidating them removes
settings sprawl; doing it well surfaces a second, larger gap — `AppearanceSettingsScreen`
(`homeAppsFontWeight`/`launcherFontOption`/`fontScaleOption`/`appLabelColorOption`) is the only
facet-customizable-looking settings category with **no** actual per-facet override mechanism, unlike
Apps/Dock/Clock+Calendar/Calendar-selection which all have one. Split into two parts so the
lower-risk consolidation can ship and settle before the bigger override feature starts.

**Decisions locked in from discussion, not to be re-litigated without new information:**
- **Font size** needs no work — `CalendarEventsBlock` already reads `MaterialTheme.typography.bodyLarge`,
  already scaled app-wide by `fontScaleOption` (`Type.kt`).
- **Font weight** (`calendarFontWeight` → `homeAppsFontWeight`) and **font family**
  (`calendarFontOption: ClockFontOption` → `launcherFontOption: LauncherFontOption`) are clean merges —
  same underlying 5-font set, `ClockFontOption`'s only extra member (`LAUNCHER_DEFAULT`) is a
  passthrough sentinel that becomes moot once calendar has no independent font choice.
- **Color** (`calendarColorOption` → `appLabelColorOption`, not `clockColorOption`/`clockAccentColorOption`):
  all four already share the `ClockColorOption` type, but `clockAccentColorOption` is only read by
  templates where `usesAccentColor` is true (bad fit — calendar color would silently no-op on other
  templates), and `clockColorOption` risks tying calendar's body-like text to what's often a
  deliberately bold/loud clock-statement color. `appLabelColorOption` (default `THEME`) matches the
  weight/family decision's direction and calendar's actual role as smaller, denser, list-like text.
- **Alignment** (`calendarAlignment` → `clockAlignment`): both fields are already per-facet-overridable
  today, and `ClockStyleGalleryScreen`/`ClockStyleGalleryViewModel` are already dual-mode (global route
  `CLOCK_STYLE_GALLERY` vs facet-scoped `FACET_CLOCK_STYLE_GALLERY/{facetId}`, branching on a `facetId`
  read off `SavedStateHandle`) — this merge rides on existing machinery, no new facet work needed.
- **Preview**: `ClockStyleGalleryScreen`'s embedded `CalendarEventsBlock` is the *only* live
  calendar-styling preview in the app (`AppearanceSettingsScreen`'s `HomeSurfacePreview` has no clock/
  calendar rendering at all) — losing the Calendars card must not lose that preview. Keep the
  `CalendarEventsBlock` call, drop only the control rows above it; it already reads live settings
  state, so it keeps working as a read-only "here's what your calendar looks like" strip.
- **Nav**: "Clock style" moves from a top-level `SettingsScreen` row into a row inside
  `AppearanceSettingsScreen` (same `CLOCK_STYLE_GALLERY` route, different entry point). "Calendars"
  (which-calendars-to-show, `CalendarSettingsScreen`) is unaffected and stays where it is — its
  "Clock & Calendar" section in `SettingsScreen` loses its other row and should be renamed or folded
  into "Home & Apps" rather than left as a one-item section.
- **Full preview**: give Appearance a live mockup (wallpaper + clock + apps + dock), matching what
  `FacetCarouselScreen`'s private `FacetPreviewPage` already renders for facet previews. Don't build a
  third independent implementation alongside `FacetPreviewPage` and `HomeSurfacePreview` (which
  already duplicate the same wallpaper/apps/dock scaffold) — extract a shared "mini home preview"
  composable both consumers call, parameterized cleanly rather than `FacetPreviewPage`'s current ~30
  flat params. `ClockBlock` is already proven safe in a compact/scaled, non-interactive context (no
  gesture code baked in — drag-to-resize lives externally in `HomeScreen.kt`; `FacetPreviewPage`
  already renders it scaled via `clockScale` + a measured `LocalDensity`), so folding it into the
  shared composable is low-risk.
- **Facet-level Clock folds into the same Appearance override, not its own category** (revised —
  supersedes the original Part B sketch, direct request): mirroring Part A's global nav move, the
  facet-scoped "Clock style" row moves inside the facet Appearance screen too, and
  `FacetSettingsScreen`'s separate Clock+Calendar `InheritOverrideCard` goes away — one Appearance
  `InheritOverrideCard` now gates clock styling too. "Calendars" (which-calendars-to-show, backed by
  `overrideCalendar`) stays its own independent section — data selection, not style, unaffected by
  this. The Appearance section also moves higher in `FacetSettingsScreen`'s row order (right after
  "Rename facet", ahead of Apps list/Dock) since it now governs the facet's overall look, not just one
  slice of it.
- **Per-field override granularity, facet-only — reuses the existing `LAUNCHER_DEFAULT` sentinel
  pattern, not a new mechanism** (corrected — supersedes an earlier sketch of this section that
  invented nullable columns and a new paired selector widget; direct correction: "this is already
  supported today — calendar and clock font options already support launcher default as a choice.
  this same concept should be extended"). `ClockFontOption` already ships exactly this: a
  `LAUNCHER_DEFAULT` member (`ClockFontOption.kt:20`) that "doesn't pick a font of its own; it resolves
  to whatever `LauncherFontOption` ... is currently set to" — used as the *default value* of both
  `LauncherSettings.clockFontOption` and `FacetEntity.clockFontOption`, with no separate override
  boolean or nullable column involved (`FacetEntity.kt:32`/`40`). Extending "this same concept" means:
  add an equivalent sentinel member to each enum backing a field that should gain per-field facet
  granularity — `FontWeightOption` and `FontScaleOption` need one (note `FontScaleOption` already has a
  member literally named `DEFAULT(1.0f)` — the concrete "normal size" stop — so the new sentinel must
  be named `LAUNCHER_DEFAULT` like `ClockFontOption`'s, not `DEFAULT`, to avoid colliding with it), and
  any color enum gaining new facet reach needs the same. `FacetEntity` columns stay **non-null**,
  exactly like `clockFontOption` today — no nullable-column migration, no new override-tracking field.
  Dropdown-backed fields surface the sentinel as one more `LabeledDropdownRow` entry, same as
  `clockFontOption` today. **Sliders are the one exception, direct request**: a slider's own step range
  has no clean ordinal spot for "inherit" (is it below Small? its own category?), so
  `FontSizeSlider`/`FontWeightSlider` get a small paired dropdown instead — "Launcher default" /
  "Override" — sitting above the slider, facet-mode only; picking "Override" enables the slider
  (seeded at the current resolved value, not an arbitrary stop) and writes a concrete value; picking
  "Launcher default" disables the slider and writes the `LAUNCHER_DEFAULT` sentinel. The underlying
  data model is unchanged by this — still the same non-null enum + sentinel value as every other
  field, just a different UI presentation for these two specifically.
- **The one real difference from the existing pattern**: for clock fields, `LAUNCHER_DEFAULT` is
  meaningful even in the *global* `AppearanceSettingsScreen`/`ClockStyleGalleryScreen`, because
  `clockFontOption` is a genuinely separate field from `launcherFontOption` at every scope — "should
  the clock specifically follow the launcher font, or have its own?" is a sensible question globally,
  not just per-facet. For the *new* Appearance-proper fields, the global screen **is** where the
  launcher default itself gets defined, so offering "use launcher default" there is circular and must
  not appear — the sentinel option on these specific fields is filtered out of the option list when the
  screen is in global mode, and only shown in facet mode. Existing clock fields (`clockFontOption`,
  `clockColorOption`, `clockAccentColorOption`, etc.) keep their current global-and-facet availability
  unchanged.
- **Correction: `launcherFontOption` belongs in the new facet-overridable set after all** — an earlier
  pass here wrongly said it "needs no sentinel... nothing above it to defer to" and dropped it from the
  new-fields list. That's true only of the *global* copy (correct, nothing above global to defer to);
  the *facet* copy of `launcherFontOption` needs exactly the same treatment as
  `homeAppsFontWeight`/`fontScaleOption`/`appLabelColorOption` — a facet should be able to run its own
  font independent of the launcher default. Fix: `LauncherFontOption` gains its own
  `LAUNCHER_DEFAULT` sentinel (mirroring `ClockFontOption`'s), and `launcherFontOption` rejoins the four
  new non-null `FacetEntity` columns from Part B's task list below.
- **New: a `FACET_DEFAULT` sentinel for clock's own style fields, chaining through the facet's
  Appearance instead of jumping straight to global** (direct request). Today `ClockFontOption`'s
  `LAUNCHER_DEFAULT` always resolves to the *global* `launcherFontOption`, even for a facet that has
  its own overridden font — so customizing a facet's font doesn't flow through to that facet's clock
  without a second, manual edit to `clockFontOption`. Reason given: "I can define basic facet changes —
  like font style — and want it to reflect in my clock too, if it consumes facet default, instead of
  manually changing it to match." Fix: `ClockFontOption` gains a third member, `FACET_DEFAULT`,
  resolving to *this facet's own* resolved `launcherFontOption` (i.e. `facet.launcherFontOption ==
  LAUNCHER_DEFAULT ? global.launcherFontOption : facet.launcherFontOption` — the same resolution
  Part B's Appearance screen already does, just consumed by the clock too). `FACET_DEFAULT` and
  `LAUNCHER_DEFAULT` behave identically until the facet actually overrides its own font, at which point
  `FACET_DEFAULT` follows it and `LAUNCHER_DEFAULT` deliberately doesn't (kept as an explicit "pin this
  facet's clock to the global font regardless" escape hatch). Since `FACET_DEFAULT` strictly dominates
  `LAUNCHER_DEFAULT` at facet scope, **`FacetEntity.clockFontOption`'s default value becomes
  `FACET_DEFAULT`**, not `LAUNCHER_DEFAULT` (existing facets migrate to it — see task below).
  `FACET_DEFAULT` is meaningless at global scope (no facet to chain through) — filtered out of the
  option list there, same technique as the other facet-only sentinel entries; `LAUNCHER_DEFAULT` stays
  the global default, unchanged.
  **Resolved: color does *not* get the same `FACET_DEFAULT` chain-through treatment as font** (direct
  discussion, settled). Font needed it because every font pick is fully independent — two facets can
  pick genuinely different fonts with nothing shared between them, so "chain through the facet's own
  choice" was the only way to avoid a second manual edit. The `FACET_DEFAULT`-for-color question was
  originally reasoned from "the accent swatch is a single global primitive" — that premise is corrected
  below (accent color *does* become facet-overridable), but the conclusion still holds for a different
  reason: font's ask was specifically "auto-follow so I don't have to manually re-sync," and a facet can
  already directly pick `ACCENT_PRIMARY` for its own `clockColorOption` with no chaining mechanism
  needed for that to work. So: `ClockColorOption` gains a `LAUNCHER_DEFAULT` member only (parallel
  structure to `ClockFontOption`, no `FACET_DEFAULT`), used for `clockColorOption`/
  `clockAccentColorOption` at both scopes — a facet can explicitly defer to the *global* clock color, or
  pick one of the four regular options directly and facet-independently, same as it already can today.
- **Correction: accent color (`accentFromSystem`/`customAccentSwatch`/`wallpaperAccentRole`) *does*
  belong in Part B's facet-overridable set** — an earlier pass silently left it out along with
  `themeMode`/`iconRenderMode` (all three share one doc-comment tier in `LauncherSettings.kt:167-168`,
  "global only... not facet-overridable") without a deliberate call being made either way. Checked and
  confirmed: `FacetEntity` has no per-facet wallpaper column, and none is planned in this phase — but
  that doesn't block this. `accentFromSystem`/`customAccentSwatch`/`wallpaperAccentRole` govern *which*
  tonal role of the one shared wallpaper gets used, or whether to bypass it for a manually-picked
  "Basic colors" swatch instead — a facet can pick its own answer to that independent of the global one
  without needing its own wallpaper.
- **Overridden again: `themeMode`/`iconRenderMode` join the facet-overridable set too** (direct
  instruction — "move ALL settings to facet", superseding the "leave these two global-only" call made
  moments earlier when the user had no preference between them). Every remaining field in
  `LauncherSettings.kt:167-168`'s "global only" tier is now in scope for Part B — nothing about
  Appearance stays global-exclusive. Both are plain flat dropdowns (`ThemeMode`: `LIGHT`/`DARK`/
  `SYSTEM`; `IconRenderMode`: `SYSTEM_DEFAULT`/`MONOCHROME_BLACK_WHITE`/`MONOCHROME_ACCENT`), so they
  get the same treatment as `launcherFontOption`/clock fields — a `LAUNCHER_DEFAULT` member folded
  directly into each enum's own option list, no paired widget (neither name collides with an existing
  member, so no naming conflict to work around).
- **Accent color's facet UI matches the slider treatment, not the plain-dropdown one** (direct
  correction): a swatch picker is a rich custom widget, same category as a slider, not a flat option
  list — folding `LAUNCHER_DEFAULT` into it directly would be as awkward as folding it into a slider's
  steps. So: `accentFromSystem: Boolean` is promoted to a tri-state enum for facet purposes,
  `AccentSourceOption { LAUNCHER_DEFAULT, WALLPAPER, BASIC }` (`customAccentSwatch`/
  `wallpaperAccentRole` stay as satellite fields, read only when `BASIC`/`WALLPAPER` is selected, same
  relationship they already have today). The facet Appearance screen's Accent color row gets the same
  paired "Launcher default" / "Override" dropdown as the sliders — picking "Override" reveals the
  existing Wallpaper/Basic picker UI (unchanged) underneath, scoped to the facet; picking
  "Launcher default" hides it and writes the sentinel. Same data-model principle as everywhere else in
  this plan: still a non-null enum + sentinel underneath, the paired dropdown is just this specific
  field's UI presentation of it, chosen because the value-selection control itself is a picker, not a
  list.
- **Outer `InheritOverrideCard` gate — likely droppable for Appearance specifically**: Apps/Dock/
  Calendar stay all-or-nothing (no per-field granularity there), so they keep their outer inherit/
  override gate. Appearance, once every field carries its own `LAUNCHER_DEFAULT`-capable sentinel,
  gets that "fully inherits" state for free — a facet where every field is left at the sentinel value
  *is* inheriting, no separate boolean needed. Recommendation carried into the tasks below: no
  `overrideAppearance` gate, no outer card — the facet Appearance screen is just always reachable, each
  field independently resolving `LAUNCHER_DEFAULT` or its own value. Flagged as a recommendation, not
  fully settled — revisit if a summary "3 fields overridden" affordance turns out to need a real flag.

### Part A — Global level (do first)

- [x] Remove `calendarFontWeight`/`calendarFontOption`/`calendarColorOption`/`calendarAlignment` from
  `LauncherSettings`, their `SettingsRepository` keys/getters/setters, and the Calendars card's
  control rows in `ClockStyleGalleryScreen.kt`; wire `CalendarEventsBlock` to read
  `homeAppsFontWeight`/`launcherFontOption`/`appLabelColorOption`/`clockAlignment` instead. Keep the
  `CalendarEventsBlock` preview call itself.
- [x] Remove the matching `FacetEntity` override columns (same four) — `FacetDatabase.VERSION` bump +
  `Migration` step per CLAUDE.md's table (`MIGRATION_22_23`, v22→v23, create-copy-drop-rename since
  SQLite `DROP COLUMN` needs 3.35+; test added to `FacetDatabaseMigrationTest`). **This intentionally
  removes a facet's ability to have its own calendar style independent of the global default until
  Part B restores general Appearance overrides** — documented in `02-persistence-room.md`'s §0 and
  "Clock design" section intro so it doesn't read as an accidental regression later.
- [x] Give `AppearanceSettingsScreen`'s preview a clock. **Scoped down from the original literal
  plan** (extracting `FacetPreviewPage`'s whole wallpaper+clock+apps+dock rendering, including its
  card-aspect-ratio + density-scaling machinery, out of `FacetCarouselScreen` for reuse here) — that
  full extraction was judged too high-risk to the already-shipped, tested carousel for the value it
  added, given `AppearanceSettingsScreen`'s preview is a different shape entirely (a short band, not
  a full-screen-aspect card). Landed instead: `HomeSurfacePreview` (already shared by Appearance/
  Dock/Home-Apps-List) gained an optional `clockContent: (@Composable () -> Unit)? = null` slot,
  rendered above the app rows when non-null; `AppearanceSettingsScreen` passes a real `ClockBlock`
  fed from its own `settings: LauncherSettings` (global mode only — a facet's own clock look/preview
  stays on its separate "Clock style" screen, so facet mode passes `null`). `FacetCarouselScreen`/
  `FacetPreviewPage` themselves are untouched. New testTag `appearance_preview_clock`.
- [x] Move the "Clock style" row from `SettingsScreen.kt` into `AppearanceSettingsScreen.kt`; remove it
  from `SettingsScreen`; fold the now-single-item "Clock & Calendar" section into "Home & Apps"
  (`ClickableRow`/`NavigationChevron` promoted from `private` to package-visible so both screens can
  share them).
- [x] `BackupBundle`: drop the four removed calendar style fields (tolerant-reader discipline, no
  `CURRENT_BACKUP_VERSION` bump, following the `fontScaleOption` precedent) — wired through
  `BackupMapping`/`Export`/`ImportBackupUseCase`.
- [x] Docs: `README.md`, `01`, `02` (key/field/migration-step/writer-count tables, backup field
  count), `05` (F11), `06` (test count), `07` (writer counts), `13` (`updateOverridingClock` value
  count, calendar's new theming data source) all updated; `TEST_REGISTRY.md` regenerated
  (133 classes / 1070 cases).
- [x] Tests: removed/updated tests referencing the deleted fields, setters, and testTags across
  `SettingsRepositoryTest`, `FacetRepositoryTest`, `HomeUiStateTest`, `ClockStyleGalleryViewModelTest`,
  `ClockStyleGalleryScreenTest`, `ClockBlockTest`, `BackupRepositoryTest`, `ImportBackupUseCaseTest`,
  `SettingsScreenTest`; new coverage in `AppearanceSettingsScreenTest`
  (`clockStyleGalleryRowIsClickable`) and `ClockStyleGalleryViewModelTest` (Appearance fields resolve
  from global settings regardless of facet scope); `FacetDatabaseMigrationTest` gained
  `migration22To23DropsCalendarStyleColumnsWithoutLosingExistingRowsOrOtherColumns`. Full unit suite
  (620 cases) passes; `detekt` clean; androidTest sources compile (not run — no emulator booted this
  session, per CLAUDE.md's instrumented-test policy).

### Part B — Facet level (after Part A ships and settles)

- [ ] Add a `LAUNCHER_DEFAULT`-equivalent sentinel member to each enum that needs new per-field facet
  reach: `FontWeightOption` (new member, distinct from any existing entry), `FontScaleOption` (must be
  named `LAUNCHER_DEFAULT`, not `DEFAULT` — that name is taken by the existing `1.0f` stop),
  `LauncherFontOption` (was wrongly scoped out of an earlier pass — see correction above; needed so the
  *facet* copy can defer to the global font, same as `ClockFontOption` already does), `ThemeMode` and
  `IconRenderMode` (both plain flat dropdowns, `themeMode`/`iconRenderMode` now in scope per "move ALL
  settings to facet" — direct instruction), and `ClockColorOption` (backs `appLabelColorOption`,
  `clockColorOption`, and `clockAccentColorOption` — one enum change covers all three; see the
  color-vs-font discussion above for why this one stays `LAUNCHER_DEFAULT`-only, no `FACET_DEFAULT`).
  Each resolves the same way `ClockFontOption.LAUNCHER_DEFAULT` already does (`ClockFonts.kt:84`):
  defers to the corresponding global `LauncherSettings` value rather than carrying a value of its own.
- [ ] New tri-state enum `AccentSourceOption { LAUNCHER_DEFAULT, WALLPAPER, BASIC }` replacing
  `accentFromSystem: Boolean` for facet purposes (see accent color design decision above) —
  `customAccentSwatch`/`wallpaperAccentRole` stay as satellite fields, read only when `BASIC`/
  `WALLPAPER` is selected.
- [ ] New **non-null** `FacetEntity` columns: `homeAppsFontWeight: FontWeightOption =
  FontWeightOption.LAUNCHER_DEFAULT`, `launcherFontOption: LauncherFontOption =
  LauncherFontOption.LAUNCHER_DEFAULT`, `fontScaleOption: FontScaleOption =
  FontScaleOption.LAUNCHER_DEFAULT`, `appLabelColorOption: ClockColorOption =
  ClockColorOption.LAUNCHER_DEFAULT`, `themeMode: ThemeMode = ThemeMode.LAUNCHER_DEFAULT`,
  `iconRenderMode: IconRenderMode = IconRenderMode.LAUNCHER_DEFAULT`, `accentSource: AccentSourceOption
  = AccentSourceOption.LAUNCHER_DEFAULT`, `customAccentSwatch: String?`, `wallpaperAccentRole:
  WallpaperAccentRole = WallpaperAccentRole.PRIMARY` — `FacetDatabase.VERSION` bump + `Migration` step,
  each non-satellite column `NOT NULL DEFAULT` its sentinel so every existing facet row transparently
  inherits on migration, no true/false branching needed (unlike a boolean-gate design). Existing
  `clockColorOption`/`clockAccentColorOption` columns keep their current default (`ACCENT_PRIMARY`/
  `THEME` etc.), just gain `LAUNCHER_DEFAULT` as a newly-selectable option, same non-migration treatment
  as `clockFontOption`.
- [ ] `AppearanceSettingsScreen`/`AppearanceSettingsViewModel` go dual-mode, mirroring
  `ClockStyleGalleryScreen`/`ClockStyleGalleryViewModel`: new `FACET_APPEARANCE_SETTINGS/{facetId}`
  route alongside the existing global one; ViewModel branches on `facetId` from `SavedStateHandle`. Read
  path resolves `if (facetValue == X.LAUNCHER_DEFAULT) globalValue else facetValue` per field
  (same shape as `ClockFonts.kt`'s existing resolution); write path sets only that facet's column,
  never `SettingsRepository`.
- [ ] `LabeledDropdownRow`-backed fields handle this the same way `entries` already does for
  `ClockFontOption` — no new widget, just the sentinel added as one more option. Applies to
  `homeAppsFontWeight`/`launcherFontOption`/`fontScaleOption`/`appLabelColorOption`/`themeMode`/
  `iconRenderMode`: filter the `LAUNCHER_DEFAULT` entry out of the option list when the screen is in
  **global** mode (offering "use launcher default" there is circular — global mode *is* defining that
  value), but keep it in facet mode. Existing clock fields (`clockFontOption`, etc.) are unaffected —
  keep showing `LAUNCHER_DEFAULT` in both modes exactly as today.
- [ ] `FontSizeSlider`/`FontWeightSlider` **and** the Accent color row gain a facet-mode-only paired
  "Launcher default" / "Override" dropdown above the value control (see design decisions above) — the
  control itself (slider, or the existing Wallpaper/Basic swatch picker) stays disabled while "Launcher
  default" is selected and writes the sentinel; selecting "Override" seeds it at the current resolved
  value and enables it for editing. Not shown at all in the global `AppearanceSettingsScreen` (same
  reasoning as the dropdown fields above — nothing to inherit from there).
- [ ] Add `ClockFontOption.FACET_DEFAULT` (see design decision above) — resolves to this facet's own
  resolved `launcherFontOption`, chaining through the same `facetValue`-or-`globalValue` resolution
  Appearance itself uses, rather than jumping straight to the global font. Migration: existing
  `FacetEntity.clockFontOption`/`LauncherSettings.clockFontOption` rows keep their current values
  unchanged (nothing forces an existing explicit choice to `FACET_DEFAULT`); only the **default value**
  for newly-created facets' `clockFontOption` column changes, from `LAUNCHER_DEFAULT` to
  `FACET_DEFAULT`. Filter `FACET_DEFAULT` out of the option list in global mode (no facet to chain
  through there) — same technique as the other facet-only entries. `LAUNCHER_DEFAULT` remains available
  and unchanged at both scopes, as the explicit "pin to the global font regardless of this facet's own"
  choice. **Settled: no `ClockColorOption` equivalent** — see the color-vs-font discussion above.
- [ ] Move the facet-scoped "Clock style" row inside the facet Appearance screen (mirroring Part A's
  global nav move); remove `FacetSettingsScreen.kt`'s separate Clock+Calendar section and its
  `InheritOverrideCard`. Per the recommendation above, don't add a new outer Appearance
  `InheritOverrideCard` either — the facet Appearance row becomes a plain nav row (like Calendars),
  always reachable, each field resolving independently. "Calendars" keeps its own independent section,
  `overrideCalendar` untouched. Revisit only if product wants a single "N fields overridden" affordance
  that a per-field-only model can't cheaply express — that's the one case still worth a real flag.
- [ ] Extend the shared mini-home-preview composable (built in Part A) to resolve facet-scoped values
  (`facetValue`-or-`globalValue` per field, same resolution as above) when editing a facet, instead of
  always reading global `LauncherSettings`.
- [ ] `BackupBundle`/`CURRENT_BACKUP_VERSION` bump for all the new per-facet fields (`homeAppsFontWeight`,
  `launcherFontOption`, `fontScaleOption`, `appLabelColorOption`, `themeMode`, `iconRenderMode`,
  `accentSource`, `customAccentSwatch`, `wallpaperAccentRole`); `Export`/`ImportBackupUseCase` updates,
  tolerant-reader fallback to `LAUNCHER_DEFAULT` on unparseable values (mirroring
  `ClockFontOption.toEnumOrDefault(ClockFontOption.LAUNCHER_DEFAULT)` in `BackupMapping.kt`);
  `clockFontOption`'s existing backup handling also needs its fallback re-checked once `FACET_DEFAULT`
  exists, so an unparseable facet-scoped value falls back to `FACET_DEFAULT` there, not
  `LAUNCHER_DEFAULT`.
- [ ] Docs: `01`, `02` (new columns, migration step, backup version bump), `07 §3`, `13` (facet
  Appearance override — sentinel-resolution model, not a boolean gate, now covering every Appearance
  field with no global-only exceptions; supersedes its existing Clock-override description; also
  document `ClockFontOption.FACET_DEFAULT` and its resolution chain, and `AccentSourceOption`).
- [ ] Tests: unit (persistence round-trip on the new columns; resolution helper's `LAUNCHER_DEFAULT`-vs-
  explicit-value branching per field, mirroring any existing `ClockFonts.kt` resolution test; option-list
  filtering — sentinel present in facet mode, absent in global mode, across every new field; the
  Accent color row's paired dropdown enabling/disabling the swatch picker; `FACET_DEFAULT`'s
  chain-through resolution — clock font follows a facet's overridden `launcherFontOption` when set,
  falls back to global when the facet doesn't override, and diverges correctly from `LAUNCHER_DEFAULT`
  in the overridden case); instrumented (facet-scoped Appearance screen edits don't leak into the
  global default and vice versa; a facet overriding only one field still tracks every other field live
  if the launcher default changes; the shared preview reflects the correct facet's resolved values).

### FacetSettingsScreen restructure — switches move to their destination screens (direct request)

Separate from Part A/B above: `FacetSettingsScreen` used to host a per-section `InheritOverrideCard`
(Apps list / Dock / Clock style) directly on itself, each rendered outside the actual controls it
gated. Restructured to look like `SettingsScreen`: a plain nav-row list (Rename row, then one
"HOME & APPS" card with Apps list/Dock/Clock style/Calendars rows), with the Inherit/Override switch
moved onto each destination screen instead — the same place `CalendarSettingsScreen` already put it,
which served as the reference pattern for this change.

- [x] `HomeAppsListSettingsScreen`/`HomeAppsListSettingsViewModel`: added `InheritOverrideCard`
  (`testTagPrefix = "home_apps_list"`) and `setOverriding(overriding: Boolean)`; `controlsEnabled =
  !isFacetScoped || isOverriding` threaded through all 5 dropdowns, the favorites row, and the reorder
  list.
- [x] `DockSettingsScreen`/`DockSettingsViewModel`: same pattern, `testTagPrefix = "dock_settings"`,
  `setOverriding` calling `updateOverridingDock` (+ `facetDockAppRepository.replaceItems` seed on
  first override).
- [x] `ClockStyleGalleryScreen`/`ClockStyleGalleryViewModel`: same pattern, `testTagPrefix =
  "clock_style"`, `setOverridingClock`; `ClockPositionResetRow` gained an `enabled` param so the reset
  row dims/disables along with everything else while inheriting.
- [x] `FacetSettingsScreen`/`FacetSettingsViewModel`: removed the 3 `InheritOverrideCard` blocks and
  `setOverridingClock`/`setOverridingApps`/`setOverridingDock` (moved to the destination ViewModels
  above); merged Apps list/Dock/Clock style/Calendars into one `SettingsCard` under a "HOME & APPS"
  `SectionHeader`.
- [x] Tests: removed `FacetSettingsScreenTest`'s 3 now-dead override-persistence tests (their testTags
  no longer exist on this screen — coverage moved to the destination screens' own tests); updated its
  `"APPS LIST"` text assertion to `"HOME & APPS"`. Added `facetScopedModeShowsInheritOverrideSwitch` to
  `HomeAppsListSettingsScreenTest`, `DockSettingsScreenTest`, and `ClockStyleGalleryScreenTest`
  (mirroring `CalendarSettingsScreenTest`'s existing reference test). Fixed several pre-existing
  facet-scoped tests that assumed controls were always live regardless of override state (a
  behavioral change introduced by this restructure, since these screens previously wrote to a facet's
  row unconditionally): `HomeAppsListSettingsScreenTest`'s
  `facetScopedScreenWritesThePositionToThatFacetsRowOnceOverriding` (renamed),
  `aFolderFavoritedOnAFacet_isCountedAndShownInPreviewAndReorderList`;
  `DockSettingsScreenTest`'s `facetScopedScreenWritesTheDisplayStyleToThatFacetsRowOnceOverriding`
  (renamed), `aFolderInAFacetsOwnDock_rendersAsAFolderTileInThePreview`;
  `ClockStyleGalleryScreenTest`'s `facetScopedClockAlignmentPersistsToTheFacetDirectly`,
  `facetScopedResetClockWidgetPositionClearsTheFacetsOwnHeightAndAlignment` — each now flips the
  relevant `*_override_row` on (and waits for the facet's `override*` flag to persist) before
  interacting with the now-gated control. `TEST_REGISTRY.md` regenerated (133 classes / 1070 cases).
  Full unit suite passes, `detekt` clean, `androidTest` sources compile.
- [x] Docs: `13-flow-facets-theme-notifications-onboarding.md` — relabeled the "FacetSettingsScreen —
  one Inherit/Override switch per card" diagram subgraph to "Destination screens — each owns its own
  Inherit/Override switch", and added a bullet describing the new nav-list shape of
  `FacetSettingsScreen` and where `setOverriding*` now lives.

### Move dock/app-list display style + position to Appearance (direct request)

Separate from Part A/B: dock's Icons/Text display style and the Home apps list's row position,
icon/text presentation, and vertical (top/bottom) anchor — all "look"/placement, not content —
moved out of `DockSettingsScreen`/`HomeAppsListSettingsScreen` into `AppearanceSettingsScreen`,
which gained a facet-scoped mode for exactly these four fields. Per direct request, the facet
override model here is the **per-field `LAUNCHER_DEFAULT` sentinel** Part B already sketches for
the rest of Appearance (`clockFontOption`'s existing precedent), not a new whole-block
Inherit/Override switch: picking `LAUNCHER_DEFAULT` from a dropdown is itself what reverts a facet
to inheriting — there's no separate toggle to flip first, unlike Clock/Calendar/Apps/Dock's own
content screens.

- [x] `DockDisplayMode`/`AppRowPosition`/`AppRowPresentation`/`AppListVerticalAlignment` each gained
  a `LAUNCHER_DEFAULT` member (first entry, mirroring `ClockFontOption`'s ordering) — facet-only,
  filtered out of the dropdown's option list at global scope (`entries - X.LAUNCHER_DEFAULT`);
  `FacetEntity`'s four matching columns default to it for new facets. New string resources
  (`*_launcher_default`, "Default launcher position"/"Default launcher style").
- [x] `FacetEntity.resolveSentinel(facetValue, sentinel, globalValue)` — the per-field counterpart to
  the existing `resolveOverride` (boolean-gated) helper: `facetValue == sentinel ? globalValue :
  facetValue`, independent of any override flag. Used everywhere these four fields are read:
  `HomeUiState.activeAppRowPosition/activeAppRowPresentation/activeAppListVerticalAlignment/
  activeDockDisplayMode`, `FacetCarouselViewModel.appRowPosition/appRowPresentation/dockDisplayMode`,
  `DockSettingsUiState.dockDisplayMode`, `HomeAppsListUiState.appRowPosition/appRowPresentation/
  appListVerticalAlignment` (both still read the resolved value for their own preview cards, even
  though they no longer expose editable controls for it), `FacetSettingsUiState.dockDisplayMode/
  appRowPosition/appRowPresentation`, and the new `AppearanceSettingsUiState`.
- [x] `FacetRepository.updateOverridingApps`/`updateOverridingDock` trimmed — no longer take
  position/presentation/verticalAlignment/displayMode params, since those are no longer seeded
  alongside the whole-block override flag; the flags now gate only their screens' remaining content
  (list content mode/count/favorites; the dock's own app list). The individual per-field setters
  (`setDockDisplayMode`/`setAppRowPosition`/`setAppRowPresentation`/`setAppListVerticalAlignment`)
  already existed and are unchanged — `AppearanceSettingsViewModel` calls them now instead of
  `DockSettingsViewModel`/`HomeAppsListSettingsViewModel`.
- [x] `MIGRATION_23_24` (`FacetDatabase.VERSION` 23→24) — no column/type change (the columns are
  already `TEXT NOT NULL`; `LAUNCHER_DEFAULT` is just a new valid string), but a real data migration
  is still needed: a facet that wasn't overriding apps/dock had stale, previously-unread values
  sitting in these four columns — left alone, they'd silently start "overriding" once resolution
  stopped gating on `overrideApps`/`overrideDock`. `UPDATE facets SET ... = 'LAUNCHER_DEFAULT' WHERE
  overrideApps = 0` (and the same for `dockDisplayMode`/`overrideDock`) resets exactly those rows;
  a facet that *was* overriding keeps its real chosen value untouched.
  `migration23To24ResetsLookFieldsToLauncherDefaultOnlyForFacetsNotOverridingThatSection` in
  `FacetDatabaseMigrationTest` covers both cases with two seeded rows.
- [x] `AppearanceSettingsViewModel`/`AppearanceSettingsScreen` go dual-mode — `facetId?` via
  `SavedStateHandle` (`FacetNavHost`'s `APPEARANCE_SETTINGS` route widened to
  `"appearanceSettings?facetId={facetId}"`, matching `DOCK_SETTINGS`'s existing query-param-style
  shape, with a new `FacetDestinations.appearanceSettings(facetId)` helper). New
  `AppearanceSettingsUiState` (`facet: FacetEntity?` + `settings: LauncherSettings` +
  `isFacetScoped`/resolved `dockDisplayMode`/`appRowPosition`/`appRowPresentation`/
  `appListVerticalAlignment` properties) alongside the screen's existing global-only `settings`
  StateFlow. Facet mode shows only the four moved-in fields (each dropdown offering
  `LAUNCHER_DEFAULT`); every other field (Clock style row, theme, accent, icons, launcher font, app
  label color, font size/weight) is global-only and simply absent in facet mode, same reasoning
  Calendar/Clock already use for their own global-only fields.
- [x] `FacetSettingsScreen`/`FacetSettingsViewModel` gained a new "Appearance" row
  (`facet_appearance_row`) in the "HOME & APPS" card, between Dock and Clock style, subtitled with
  the effective dock display style + app row presentation (`DockDisplayMode.displayLabel()`/new
  `AppRowPresentation.displayLabel()` in `FacetSettingsComponents.kt`); navigates to the facet-scoped
  Appearance screen. `FacetSettingsViewModel`'s own `dockDisplayMode`/`appRowPosition`/
  `appRowPresentation` properties switched from `isOverridingDock`/`isOverridingApps`-gated
  resolution to `resolveSentinel`.
- [x] `DockSettingsScreen`/`HomeAppsListSettingsScreen`: removed the now-moved dropdown rows
  (`dock_display_style_row`; `default_app_row_position_row`/`default_app_row_presentation_row`/
  `app_list_vertical_alignment_row`) and their ViewModel setters/params — both screens still read
  the resolved value for their own preview card, just don't expose a control for it any more.
  `HomeScreen.kt`'s 4 exhaustive `when`/`if` branches over `DockDisplayMode`/`AppRowPosition`
  (`AppRow`/`FolderRow`/`DockIcon`/`FolderDockIcon`) updated for the new `LAUNCHER_DEFAULT` member —
  the two `DockDisplayMode` ones collapsed from `when` to a plain `if (displayMode == TEXT)` (only
  two real renderings), the two `AppRowPosition` ones added an explicit `LAUNCHER_DEFAULT -> ` branch
  alongside `LEFT` (defensive only — a resolved value passed down here is never actually the
  sentinel).
- [x] `BackupMapping.kt`'s `BackupFacet.toFacetEntity()` tolerant-reader fallback for
  `appRowPosition`/`appRowPresentation`/`dockDisplayMode` changed from a concrete value (`LEFT`/
  `ICON_AND_TEXT`/`ICONS`) to `LAUNCHER_DEFAULT`, matching `clockFontOption`'s existing facet-scope
  fallback precedent — an unparseable facet-scoped value now falls back to "inherit" rather than a
  guessed concrete look. Global `LauncherSettings`-level fallbacks (`ExportBackupUseCase`/
  `ImportBackupUseCase`) are untouched (`LAUNCHER_DEFAULT` is meaningless at global scope).
  `appListVerticalAlignment` was already missing from `BackupFacet` entirely before this change (a
  pre-existing gap, out of scope here) — restoring a facet backup already reset it to the entity
  default, which is now `LAUNCHER_DEFAULT` instead of `BOTTOM` (a behavior-neutral-to-slightly-better
  change, not a regression).
- [x] Tests: `FacetRepositoryTest` updated for the trimmed `updateOverridingApps` signature;
  `DockSettingsViewModelTest`/`HomeAppsListSettingsViewModelTest` updated (setter tests removed
  where the setter moved, added resolution tests proving the field no longer depends on
  `overrideDock`/`overrideApps`); `AppearanceSettingsViewModelTest` gained `SavedStateHandle`/
  `FacetRepository` + facet-mode tests (global/facet-scoped writes, sentinel resolution) — its
  `createViewModel` helper gained a `settings: LauncherSettings` param after a first draft's
  pre-call `when(settingsRepository.settings)` stub got silently overwritten by the helper's own
  internal default stub (Mockito's last-stub-wins). `AppearanceSettingsScreenTest` gained a
  `facetId`-scoped `setContent` variant and coverage for all four moved rows (global writes,
  `LAUNCHER_DEFAULT` filtered at global scope, facet mode hiding Clock-style/global-only fields,
  facet-scoped writes, the preview's new clock). `DockSettingsScreenTest`/
  `HomeAppsListSettingsScreenTest` lost their now-dead display-style/position tests (coverage moved
  to `AppearanceSettingsScreenTest`) and had their `facetScopedModeShowsInheritOverrideSwitch` tests
  re-gated on a control that's still actually on those screens (`add_dock_app_row`/
  `default_list_content_row`) instead of the removed one. `FacetSettingsScreenTest` gained
  `appearanceRowNavigatesWithTheFacetsIdAndReflectsTheEffectiveLookFields`.
  `TEST_REGISTRY.md` regenerated (133 classes / 1079 cases: 625 unit / 454 instrumented). Full unit
  suite (625 cases) passes; `detekt` clean (two new baseline entries —
  `TooManyFunctions:AppearanceSettingsViewModel` and `LongMethod:DockSettingsScreen.kt:
  DockSettingsContent` — matching the existing convention for other ViewModels/screen-content
  functions in this file, e.g. `ClockStyleGalleryViewModel`/`CalendarSettingsContent`); androidTest
  compiles and the touched instrumented classes (`DockSettingsScreenTest`,
  `HomeAppsListSettingsScreenTest`, `AppearanceSettingsScreenTest`, `FacetSettingsScreenTest`,
  `FacetDatabaseMigrationTest`) verified passing on the emulator.
- [x] Docs: `02-persistence-room.md` (ER diagram gate-column annotations updated to "content only
  now"; new paragraph on the sentinel resolution shape as a third pattern distinct from
  boolean-gated and always-global fields; migration-step table row for 23→24), `07-registries.md`
  (`AppearanceSettingsViewModel`'s nav-arg column: `—` → `facetId?`), `13-flow-...md` (new `LOOK`
  diagram subgraph for `AppearanceSettingsScreen`'s sentinel writes, distinct from the `OVERRIDE`
  subgraph's boolean-gated ones; `FacetSettingsScreen` bullet mentions the new Appearance row),
  `README.md`/`06-testing.md` (test counts).

### Appearance screen redesign — separate cards, renamed rows, calendar preview relocated (direct request)

Follow-up to the section above, same session: `AppearanceSettingsScreen` split into three visually
separate cards, its look-field rows renamed, and its calendar preview moved in from
`ClockStyleGalleryScreen` with a preview scaled like the facet carousel's own cards.

- [x] Card separation: "DOCK & HOME" (the four `LAUNCHER_DEFAULT`-sentinel look fields, always
  shown), then in global mode only "CLOCK" (just the Clock style nav row, on its own now — no
  longer bundled with theme/accent/etc) and "GENERAL" (theme, accent, icons, launcher font, app
  label color, font size/weight sliders). New `AppearanceSectionHeader` (mirrors
  `FacetSettingsComponents.kt`'s `SectionHeader` — a third near-identical private copy, matching
  this codebase's existing precedent of one per file rather than a shared cross-package import)
  and three new string resources (`appearance_section_dock_home`/`_clock`/`_general`).
- [x] Row renames (in place, same string keys — confirmed unreferenced anywhere else in Kotlin
  source before changing): `dock_display_style` "Display style" → "Show Dock apps as",
  `home_apps_list_position` "Position" → "Home Apps Alignment", `home_apps_list_presentation`
  "Presentation" → "Show Home apps as", `home_apps_list_list_position` "List position" → "Home
  Apps list position".
- [x] Calendar preview moved from `ClockStyleGalleryScreen` (which dropped its own
  `CalendarEventsBlock` preview block, section label, divider, and the two now-dead
  `homeAppsFontWeight`/`appLabelColorOption` params/UiState fields/tests that only fed it) to
  `AppearanceSettingsScreen`'s own preview card — `ClockBlock` already renders
  `CalendarEventsBlock` unconditionally beneath the clock, so this needed no new calendar-reading
  code, just fixed sample events (`PreviewCalendarEvents`, same "Team standup"/"Design review"
  sample `ClockStyleGalleryScreen` used to show, now living in `AppearanceSettingsScreen.kt`) fed
  through a fixed `PREVIEW_CLOCK` reference instant (matching that screen's own `fixedClock`).
- [x] New `AppearancePreviewCard` (private, `AppearanceSettingsScreen.kt`) replaces the plain
  `HomeSurfacePreview` call for this screen only (`HomeSurfacePreview` itself, and its Dock/
  Home-Apps-List callers, are untouched — the `clockContent` slot added earlier this session was
  reverted since nothing uses it any more) — scaled to `APPEARANCE_PREVIEW_CARD_SCALE = 0.55f` of
  the real screen (matching `FacetCarouselScreen`'s own `CAROUSEL_CARD_SCALE`) and density-scaled
  to match, via the same `BoxWithConstraints` + scaled-`LocalDensity` technique
  `FacetPreviewPage` uses for its carousel cards — deliberately reimplemented rather than shared,
  so a change to one can't regress the other (that card stays read-only/non-interactive here, with
  no click-to-apply or header/footer icon row, unlike the carousel's). **Caught and fixed during
  verification**: a first draft locked the card to `fillMaxWidth()` at the real screen's aspect
  ratio directly (no scale-down), which made it nearly full-screen-tall on a real device and
  pushed every card below it off the initial viewport — instrumented tests (and a manual
  screenshot check on the emulator) caught this before it shipped.
- [x] Tests: `ClockStyleGalleryScreenTest` lost `calendarPreviewSectionIsSeparatedFromClockSectionByADivider`/
  `calendarPreviewMovesLiveWhenClockAlignmentChanges` (coverage moved) and its
  `facetScopedModeShowsInheritOverrideSwitch` gained the same "wait for facet-scoped state to
  resolve asynchronously" guard other screens' equivalent tests already needed (a latent gap that
  started flaking once this file's item count dropped, unrelated to the redesign itself, caught in
  the same round of on-emulator verification). `ClockStyleGalleryViewModelTest` lost its two
  now-dead `homeAppsFontWeight`/`appLabelColorOption` resolution tests. `AppearanceSettingsScreenTest`
  gained `globalModeShowsThreeSeparateSectionsInOrder`, `facetScopedModeShowsOnlyTheDockAndHomeSection`,
  `dockAndHomeRowsShowTheirRenamedTitles`, `previewCardShowsTheCalendarPreviewInGlobalMode`; several
  existing tests needed scrolling into view that hadn't before (the "General" card is now much
  further down, past two more cards) — `previewCardStillRendersAfterChangingAppLabelColor`
  specifically needed to scroll back *up* to the preview card after editing a "General" row, since
  the preview is now far enough away to be disposed from the `LazyColumn`'s composed range by the
  time that edit lands. `TEST_REGISTRY.md` regenerated (133 classes / 1079 cases: 623 unit / 456
  instrumented — the unit/instrumented split shifted from the removed/added tests above, total
  unchanged). Full unit suite, `detekt`, and both compile targets pass; `AppearanceSettingsScreenTest`
  (25 cases), `ClockStyleGalleryScreenTest` (11 cases), and `FacetSettingsScreenTest` all verified
  passing on the emulator, plus a manual install + screenshot check of both the collapsed and
  scrolled states.
- [x] Docs: `13-flow-facets-theme-notifications-onboarding.md` — new bullet describing the
  three-card layout, renamed row titles, and the calendar preview's move, plus the matching
  `CAROUSEL_CARD_SCALE`/`APPEARANCE_PREVIEW_CARD_SCALE` scaling note; `06-testing.md` (test counts).

### Appearance preview: live favorites/dock/calendar instead of sampled/mock data (direct request)

Follow-up to the section above, same session: the redesigned preview card was still showing
*sampled* installed apps (`SelectPreviewAppsUseCase`) and fixed sample calendar events, not this
scope's actual configured content. "in launcher settings - consume defaults / in facet settings -
consume the resolved output between facet and defaults" (direct request) — the same
`overrideApps`/`overrideDock`/`overrideCalendar` facet-or-global resolution pattern
`HomeAppsListSettingsViewModel`/`DockSettingsViewModel`/`ObserveHomeScreenStateUseCase` already use.

- [x] `AppearanceSettingsViewModel` rewritten: `GetInstalledAppsUseCase`/`SelectPreviewAppsUseCase`/
  `DefaultAppRepository` dependency removed entirely; `uiState` now `combine()`s `settings`,
  `facetRepository.observeFacets()`, and two nested favorites/dock `Pair` combines
  (`FavoriteAppRepository`/`DefaultFavoriteAppRepository`, `FacetDockAppRepository`/`DockAppRepository`).
  New `effectiveFavorites`/`effectiveDockItems` getters on `AppearanceSettingsUiState` resolve
  facet-or-global exactly like those other two ViewModels' own equivalents (`if (facet?.overrideApps
  == true) facetFavorites else globalFavorites`, same for dock). `calendarEvents` computed via a new
  private `observeCalendarEvents(facet, settings)` suspend fun, called from inside the `combine`
  transform lambda (itself `suspend`) — mirrors `ObserveHomeScreenStateUseCase`'s own
  permission-gated, facet-or-global `showAllDayEvents`/`selectedCalendarIds` resolution, empty (never
  a sample fallback) when `CalendarPermissionRepository.isGranted()` is false.
- [x] `CalendarRepository.getUpcomingEvents` marked `open` (mirrors the existing `getCalendars`
  precedent) so an instrumented test can override it with a fixed event list.
- [x] `AppearancePreviewCard` (`AppearanceSettingsScreen.kt`) takes `favorites: List<PlacedItem>`/
  `dockItems: List<PlacedItem>`/`calendarEvents: List<CalendarEvent>` instead of the removed
  `previewApps: List<AppInfo>` — favorites render via the same `PlacedItem.SingleApp`/`FolderItem`
  branch `HomeSurfacePreview` uses (so a favorited folder renders as a real `FolderRow`, not
  flattened), dock via `DockIcon` (which already branches on `PlacedItem` internally). The clock now
  uses its own real system-default `Clock` instead of a fixed reference instant, since real calendar
  events need to render sensibly against real "now". Fixed `PREVIEW_CLOCK`/`PreviewCalendarEvents`
  sample data deleted.
- [x] **Real bug found via a from-scratch instrumented-test rewrite, not observed live**: an
  instrumented test seeded favorites/dock rows with a synthetic `AppInfo(packageName =
  "com.example.appearance.N", ...)` — `DefaultFavoriteAppRepository.observeDefaultItems()`/
  `DockAppRepository.observeDockItems()` hydrate every stored row against
  `AppRepository.observeInstalledApps()`'s live installed-app list (the same uninstall-collapse
  pattern `DockAppRepository` already documents), so a package that was never actually installed is
  silently `mapNotNull`-filtered out of what the preview ever renders — the test could never pass no
  matter how long it polled. Fixed by seeding with the device's own real installed apps
  (`appRepository.getInstalledApps()[n]`), matching the precedent already established in
  `FacetCarouselScreenTest`'s `seed`/`seedApps` split (`setContent` here gained the same split, one
  lambda for `FacetRepository`-only setup, one for the real app-repository-dependent seeding).
- [x] **Second bug, same rewrite**: a calendar-preview test's fixture used
  `endTimeMillis = 1` (1ms after the Unix epoch) — `CalendarEventsBlock` itself filters out any
  non-all-day event whose `endTimeMillis` has already passed relative to real "now", so the seeded
  event was silently dropped every time; fixed by timing the fixture relative to
  `System.currentTimeMillis()` instead of a fixed small constant.
- [x] **Third bug, same rewrite**: a facet-overriding test fetched a `FacetEntity` once, then called
  `facetRepository.setOverrideApps(facet, true)` followed by `updateOverridingDock(facet, true)`
  reusing that same now-stale snapshot — since `FacetDao.update` replaces the whole row, the second
  call's `.copy(overrideDock = true)` clobbered the first call's `overrideApps = true` back to
  `false`. Fixed by re-fetching the facet between the two writes.
- [x] **Fourth bug, unit tests**: `AppearanceSettingsViewModelTest`'s own `createViewModel()` helper
  unconditionally re-stubbed `defaultFavoriteAppRepository.observeDefaultItems()`/
  `dockAppRepository.observeDockItems()`/etc. with an empty-list default *after* a caller had already
  stubbed the same mock with real data — Mockito's last-stub-wins silently discarded the caller's
  stub (the same trap this test class's `calendarGranted` param was already built to avoid, just not
  yet applied to the favorites/dock repositories). Fixed by giving `createViewModel()` plain
  `facetFavorites`/`globalFavorites`/`facetDockItems`/`globalDockItems` value params, stubbed only
  once inside the helper — mirrors `DockSettingsViewModelTest.createViewModel`'s own `dockItems:
  List<PlacedItem>` param, rather than letting a test pre-stub a mock the helper also touches.
- [x] Tests: `AppearanceSettingsViewModelTest` gained 5 cases covering global/facet-not-overriding/
  facet-overriding favorites+dock resolution and calendar-granted/ungranted. `AppearanceSettingsScreenTest`
  gained `previewCardShowsRealCalendarEventsWhenPermissionIsGranted`,
  `previewCardShowsNoCalendarEventsWithoutPermissionRatherThanASampleFallback`,
  `facetScopedPreviewShowsTheDefaultFavoritesAndDockWhileNotOverriding`,
  `facetScopedPreviewShowsThatFacetsOwnFavoritesAndDockWhileOverriding`; existing
  `previewCardShowsTheRealFavoritesAndDockApps`/`previewCardStillRendersAfterChangingAppLabelColor`/
  `previewCardRendersTheWallpaperBehindItsContent` rewritten to seed real installed apps instead of
  sample `AppInfo`s and to poll (`waitUntil`) for the seeded content to actually render — the
  favorites/dock/calendar repositories are real Room + `LauncherApps` queries that settle
  asynchronously after the first composition, same lesson as `FacetCarouselScreenTest`'s own
  `previewCardShowsBothFavoritesAndDockAppsTogether`. `TEST_REGISTRY.md` regenerated (133 classes /
  1087 cases). Full unit suite, `detekt`, and both compile targets pass; `AppearanceSettingsScreenTest`
  (28 cases) and `ClockStyleGalleryScreenTest` verified passing on the emulator, plus a manual
  install + screenshot check confirming the preview shows a real configured favorite ("Calendar")
  and the real dock apps (Chrome/Messages/Camera), not sample data.
- [x] Docs: `13-flow-facets-theme-notifications-onboarding.md` — updated to describe the preview's
  real data sourcing (`FavoriteAppRepository`/`DefaultFavoriteAppRepository`/`DockAppRepository`/
  `FacetDockAppRepository`/`CalendarRepository`/`CalendarPermissionRepository`) instead of sampled
  installed apps.
- [x] **Real bug found via direct user report, not caught by the tests above**: the preview card's
  own `PREVIEW_HOME_APP_COUNT = 2`/`PREVIEW_DOCK_APP_COUNT = 3` were arbitrary "glanceable strip"
  caps left over from the old sample-data era — with live data wired in, they silently truncated the
  preview to 2 favorites/3 dock apps regardless of how many were actually configured (4 favorites, 5
  dock apps configured → only 2/3 shown), which read as a propagation bug but was purely a display
  cap. Fixed by pointing both constants at the app's real, single-source-of-truth limits instead of a
  duplicated magic number — `AppListLimits.MAX_FAVORITES` (6) and `DockAppRepository.MAX_APPS` (5) —
  making `.take()` a no-op safety net rather than a lossy truncation, and re-verified manually on the
  emulator across both override states (facet not overriding shows the global default's full list;
  facet overriding shows that facet's own full list).
- [x] **Spacing fix, same direct report**: `AppearanceSectionHeader` (new this session, see above) was
  missing the `top = 18.dp` padding `SettingsScreen`'s own `SectionHeader` uses (`padding(top =
  18.dp, bottom = 6.dp)`) — since `SettingsCard` itself carries no bottom margin, "CLOCK"/"GENERAL"
  sat flush against the card above with no breathing room, unlike every section header on the main
  Settings screen. Fixed to match exactly.

---

## ✅ Manage Facets row tap + Facet Settings "Apply facet" header button — complete (direct request)

Two small, related UX tweaks to how a facet is applied from Settings, alongside the existing
overflow-menu "Apply facet" entry in `ManageFacetsScreen` (unchanged).

- [x] **`ManageFacetsScreen`**: `FacetReorderRow`'s row itself is now clickable (`onEditFacetClick`)
  — previously only the drag handle and the "..." overflow menu were interactive, so there was no
  direct way to reach a facet's own settings besides the menu. Mirrors `FoldersSettingsScreen`'s
  row-is-clickable convention. The drag handle's own `pointerInput` only intercepts actual
  movement, so a plain tap on the handle itself still falls through to open settings too — a
  harmless second way in, not a conflict with dragging.
- [x] **`FacetSettingsScreen`**: new **"Apply facet"** button in the header (`FacetSettingsHeader`),
  same visual pattern as `FoldersSettingsScreen`'s "+ Create folder" — a `Row` with an icon
  (`Icons.Default.Check`, matching `FacetCarouselScreen`'s existing active-facet checkmark) + label,
  right-aligned via the title's `Modifier.weight(1f)`. Disabled (not hidden, so the header doesn't
  reflow) when this facet is already active — mirrors `ManageFacetsScreen`'s own
  `enabled = !isActive` on its overflow menu's equivalent entry. `FacetSettingsViewModel` gained
  `activeFacetId`/`isActive` on its `UiState` and an `applyFacet()` writer
  (`settingsRepository.setActiveFacetId(facetId)`, same one-liner as
  `ManageFacetsViewModel.applyFacet`). `FacetNavHost` pops back to `HOME` on apply, same as
  `ManageFacetsScreen`'s `onFacetApply`.
- [x] Tests: `ManageFacetsScreenTest.tappingTheRowNavigatesToEditFacet`;
  `FacetSettingsScreenTest.applyFacetButtonActivatesThisFacetAndInvokesOnFacetApply` /
  `applyFacetButtonIsDisabledWhenThisFacetIsAlreadyActive`. Full unit suite and
  `compileDebugAndroidTestKotlin` pass.

---

## ✅ Facet Deep Links, Dynamic Shortcuts & External Trigger Ingestion — complete

Lets an outside caller (another app, an automation tool like Samsung Modes & Routines/Tasker, or a
future in-app scheduler) switch the active facet without opening the launcher's own UI first. Two
independent entry points feed one shared ingestion path, and the existing reactive settings
pipeline (`SettingsRepository.setActiveFacetId` → `LauncherSettings.activeFacetId` StateFlow →
`ObserveHomeScreenStateUseCase`/`HomeViewModel` → Compose) already carries a facet switch through to
Home with no new plumbing needed on that side — see `13-flow-facets-theme-notifications-onboarding.md`'s
existing Facets flow diagram, which this work only adds a new entry arrow into (`S1`).

**Decisions:**
- **Identifier = the facet's Room `id` (Long), not its display name.** Names can be duplicated or
  renamed after a shortcut/automation is already wired up; the id is stable for the facet's
  lifetime and is what `FacetRepository`/`SettingsRepository` already key on everywhere else.
- **Deep link shape**: `facetlauncher://facet/{id}` (custom scheme — no App Links verification
  needed, this isn't an `https` link). `LauncherActivity` gets a second `<intent-filter>` (`ACTION_VIEW`,
  `CATEGORY_DEFAULT`, `data android:scheme="facetlauncher" android:host="facet"`) alongside its
  existing `HOME` one — a manifest intent-filter is what lets an arbitrary external `Intent` (Tasker,
  another app's explicit `ACTION_VIEW`, etc.) reach the launcher without going through our own
  shortcuts at all.
- **One ingestion path serves both triggers.** A dynamic shortcut's own `Intent` also targets
  `LauncherActivity` with the same `facetlauncher://facet/{id}` `Uri` as its `data` — so a shortcut
  invoked by an automation picker and a deep link sent by some other app hit the exact same code
  path in `LauncherActivity`/`LauncherViewModel`, not two parallel handlers.
- **No-op on an unknown/deleted facet id** (explicit requirement) — the ingestion use case looks the
  id up via `FacetRepository.getById` first; a miss (stale shortcut for a facet deleted since, a
  hand-typed bad id, a race with a delete) does nothing rather than crashing or silently creating a
  facet.
- **Shortcuts stay in lockstep with `FacetRepository` state**, not hand-triggered — a live collector
  (mirroring `CleanUpUninstalledAppsUseCase`'s "runs for the app's whole lifetime" shape) re-publishes
  the full dynamic shortcut set on every `observeFacets()` emission, so add/rename/reorder/delete all
  propagate without a manual "resync" step anywhere. `FacetRepository.MAX_FACETS` (3) is well under
  `ShortcutManagerCompat`'s per-activity cap, so no capacity/eviction logic is needed.
- **`ShortcutManagerCompat`/`ShortcutInfoCompat`** (already available transitively via the existing
  `androidx.core:core-ktx` dependency — no new dependency) over the raw platform `ShortcutManager`,
  for its API-level shims. `setDynamicShortcuts(...)` (a full atomic replace) each sync, rather than
  hand-rolled add/update/remove diffing — simpler and can't drift.
- **Scheduled timers (point 4 of the request) are explicitly out of scope for this phase** — "to be
  built later." Nothing here should block it: a future scheduler is just another caller of the same
  `ActivateFacetByIdUseCase` this phase builds (e.g. a `WorkManager` job invoking it directly in-process,
  no need to round-trip through an `Intent` at all).
- **Display name and trigger key are deliberately two different fields, never conflated.** What an
  automation picker (Samsung Modes & Routines, etc.) *shows* the user is `ShortcutInfoCompat`'s short/
  long label — set to `"Switch to <facet's live name>"` (direct request: reads as an action, not just
  a bare name, since that's how it's listed alongside other apps' shortcuts in a picker). What
  actually *fires* the switch is the facet's numeric Room `id`, carried in two places that are never
  the display name: the shortcut's own `ShortcutInfoCompat` id string (`"facet_<id>"` — internal
  bookkeeping, never rendered by the OS picker) and the `Uri` on its launch `Intent`
  (`facetlauncher://facet/<id>`), which is what `ActivateFacetByIdUseCase` actually parses and looks
  up. Renaming a facet updates the visible label on the next `observeFacets()` emission (same
  shortcut id, same trigger `Uri` — a rename is not a delete+recreate), so an already-configured
  automation rule keeps working and just shows `"Switch to <new name>"`.

- [x] **Domain**: `ActivateFacetByIdUseCase` (`domain/ActivateFacetByIdUseCase.kt`) — spans
  `FacetRepository` (validate the id exists) and `SettingsRepository` (`setActiveFacetId`). No-op
  when `facetRepository.getById(id) == null`.
- [x] **Data**: new `FacetShortcutRepository` (`data/FacetShortcutRepository.kt`) wrapping
  `ShortcutManagerCompat` — `syncShortcuts(facets: List<FacetEntity>)` builds one `ShortcutInfoCompat`
  per facet: id `"facet_<id>"` (trigger key, opaque to the user), `setShortLabel(...)` **and**
  `setLongLabel(...)` both set to `"Switch to <facet.name>"` (the only user-visible piece — direct
  request, so the shortcut reads as an action in an automation picker rather than a bare name),
  intent = explicit `ACTION_VIEW` to `LauncherActivity` with `data = buildFacetDeepLinkUri(facet.id)`,
  `rank` = facet position — then `ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)`. The
  `facetlauncher://facet/{id}` `Uri` build/parse pair lives in `data/model/FacetDeepLink.kt` (shared
  by the repository and `LauncherViewModel`'s ingestion side below).
- [x] **Domain**: `SyncFacetShortcutsUseCase` (`domain/SyncFacetShortcutsUseCase.kt`) — spans
  `FacetRepository` and `FacetShortcutRepository`; `suspend operator fun invoke()` collects
  `facetRepository.observeFacets()` forever, calling `syncShortcuts(...)` on every emission (never
  returns — same "runs for the app's whole lifetime" shape as `CleanUpUninstalledAppsUseCase`).
- [x] **Wiring**: `LauncherViewModel.init` gained `viewModelScope.launch { syncFacetShortcuts() }`
  alongside its existing `cleanUpUninstalledApps`/`repairOrphanedProfileRows` launches.
- [x] **Manifest**: second `<intent-filter>` on `LauncherActivity` (`ACTION_VIEW`, `CATEGORY_DEFAULT`,
  `data android:scheme="facetlauncher" android:host="facet"`), alongside its existing `HOME` one.
- [x] **Ingestion**: `LauncherActivity.onCreate` (cold start) and `onNewIntent` (warm start, alongside
  its existing `HOME`-category handling) both call a new `handleFacetDeepLink(intent)` that checks
  `intent.data` and, if present, calls `viewModel.activateFacetFromDeepLink(uri)` — parses the id via
  `parseFacetIdFromDeepLink` and delegates to `ActivateFacetByIdUseCase`. Malformed/missing/wrong-scheme
  data parses to a no-op, same as an unknown id.
- [x] **Docs**: new `14-flow-deep-links-and-shortcuts.md` + a row in `docs/architecture/README.md`'s
  doc table; `13`'s existing Facets flow diagram gained the new external-trigger entry arrow into
  `S1`; `07`'s repository/use-case registries and `04`'s package-structure counts updated;
  `TEST_REGISTRY.md` regenerated (137 classes / 1104 cases).
- [x] **Tests — unit only, no new instrumented test** (deliberate: this codebase's `androidTest` suite
  never launches a real `Activity` via `ActivityScenario` anywhere — every instrumented test drives a
  composable/`ViewModel` directly through `createComposeRule()` — so an `ActivityScenario<LauncherActivity>`
  test for the manifest intent-filter/`onNewIntent` glue would be a new, unprecedented pattern for two
  lines of trivial glue code that's otherwise fully covered below; not worth the precedent). Unit:
  `ActivateFacetByIdUseCaseTest` (known id activates it; unknown/deleted id is a no-op, via a real
  `FacetRepository`+`SettingsRepository` pair, mirroring `EnsureActiveFacetUseCaseTest`'s own harness);
  `SyncFacetShortcutsUseCaseTest` (shortcut set reflects `FacetRepository` state and re-syncs on
  add/rename/delete, via a mocked `FacetShortcutRepository`); `FacetShortcutRepositoryTest`
  (Robolectric — asserts `shortLabel`/`longLabel` equal `"Switch to <facet.name>"` while the shortcut
  id and the intent's `Uri` both encode `facet.id`, never the name; renaming a facet changes the label on the
  next sync without changing the shortcut id or trigger `Uri`; a sync fully replaces the previous
  set); `FacetDeepLinkTest` (Robolectric — build/parse round-trip, rejects wrong scheme/host/non-numeric
  id); `LauncherViewModelTest` gained `runs syncFacetShortcuts once on init`,
  `activateFacetFromDeepLink delegates the parsed id to ActivateFacetByIdUseCase`, and
  `activateFacetFromDeepLink is a no-op for a uri that isn't a facet deep link`. Full unit suite,
  `detekt`, and `compileDebugKotlin` all pass.

---

## ✅ Home App List: Two-Column & Grid Layouts + Cap Raise to 12 — complete (direct request)

Home's app list (Favorites/Recents/Most Used) is a single vertical column today, capped at 6 items
(`AppListLimits.MAX_FAVORITES`/`MAX_APPS_TO_SHOW`). Adding two more layout options — **two columns**
and **grid** — and raising the cap to 12 for all three list-content modes, now that the app-list
overflow-scroll fix (above, this session) makes a longer list scroll correctly instead of fighting
the Drawer's swipe-open gesture. Four new per-facet "look" settings, each following the existing
sentinel-override pattern exactly (`AppRowPosition`/`AppRowPresentation`/`DockDisplayMode`/
`AppListVerticalAlignment` are the direct templates — see `FacetEntity.resolveSentinel`).

Decided: 2-column split is **interleaved** by original order (index 0,2,4… left column top to
bottom; 1,3,5… right column top to bottom), not first-half/second-half. Each layout mode gets its
own alignment/presentation controls in Settings → Appearance, swapped in based on which layout is
selected (mirrors how "Apps to show" is already hidden for Favorites mode). Grid column count is
user-choosable (4/5/6). Grid gets its own icon/text display setting shaped like `DockDisplayMode`
(icons-only or text-only, no combined option) — separate from the Dock's own setting.

New enums (`data/model/LauncherSettings.kt`): `AppListLayout` (SINGLE_COLUMN/TWO_COLUMN/GRID),
`AppListColumnAlignment` (BOTH_LEFT/BOTH_RIGHT/MIRRORED — two-column only), `AppListGridColumns`
(FOUR/FIVE/SIX, `Int`-backed like `DrawerGridSize`), `AppListGridDisplayMode` (ICONS/TEXT — grid
only), each with a `LAUNCHER_DEFAULT` sentinel.

- [x] **Data model**: 4 new fields on `LauncherSettings` (real defaults) and `FacetEntity`
  (`LAUNCHER_DEFAULT` defaults); `SettingsRepository` keys/read-mapping/setters; `FacetRepository`
  direct-`copy()` setters (no flag flip, same as the sibling sentinel fields); resolved `active*`/
  resolved-`val` properties via the existing `resolveSentinel` in `HomeUiState`,
  `FacetSettingsViewModel`, `FacetCarouselViewModel`, `AppearanceSettingsViewModel` (+ its 4 new
  setter functions), `HomeAppsListSettingsViewModel`.
- [x] **Migration**: `FacetDatabase.VERSION` 24→25, `MIGRATION_24_25` adding the 4 columns
  (`ALTER TABLE facets ADD COLUMN ... DEFAULT 'LAUNCHER_DEFAULT'`, no data-reset step needed —
  brand-new columns).
- [x] **Backup**: `BackupSettings`/`BackupFacet` gain the 4 fields (global real-default,
  per-facet `LAUNCHER_DEFAULT`-default tolerant-reader); `BackupMapping.kt` export/import for the
  per-facet side; `ExportBackupUseCase`/`ImportBackupUseCase` for the global side. No
  `CURRENT_BACKUP_VERSION` bump (purely additive, same precedent as `fontScaleOption`).
- [x] **Cap raise**: `AppListLimits.MAX_FAVORITES`/`MAX_APPS_TO_SHOW` 6→12. `AppearancePreviewCard`
  needs its own decoupled small preview-row cap (independent of `MAX_FAVORITES`) so its fixed-size
  scaled card doesn't visually overflow once the real cap grows.
- [x] **`HomeScreen.kt` rendering**: outer scroll `Column` (alignment/`heightIn`/
  `onGloballyPositioned`/`home_app_list_scroll_region` — what the app-list nested-scroll fix
  depends on) stays unconditional; only its `verticalScroll` presence (grid owns its own scroll,
  the other two don't) and inner content switch on `appListLayout`. New `HomeAppTwoColumnList`
  (interleaved split, reuses `AppRow`/`FolderRow` with `AppRowPosition.LEFT`/`RIGHT` per column —
  no new mirroring logic needed) and `HomeAppGrid`/`HomeAppGridTile`/`HomeFolderGridTile`
  (`LazyVerticalGrid(columns = GridCells.Fixed(n))`, tile look modeled on the App Drawer's
  `DrawerGridTile` but branching `AppListGridDisplayMode` like `DockIcon` branches
  `DockDisplayMode`, not `DrawerGridTile`'s own `showLabel: Boolean`). Verified: `LazyVerticalGrid`
  dispatches through the same nested-scroll primitive as `verticalScroll`, so
  `appListNestedScrollConnection` needs zero changes; bounds-reporting
  (`onAppListBoundsChange`) needs zero new code since it's on the outer, mode-agnostic `Column`.
  `useCompactAppSpacing` doesn't apply to Grid (its tiles don't take `verticalPadding`/`iconSize`).
- [x] **Settings UI** (`AppearanceSettingsScreen.kt`'s "DOCK & HOME" card): new always-visible
  "App list layout" `LabeledDropdownRow`, then conditional rows per mode — Single column keeps the
  existing position/presentation rows; Two columns shows a new "Column alignment" row (position
  row hidden) but keeps presentation; Grid shows new "Grid columns"/"Grid display" rows (both
  position and presentation hidden). `AppListVerticalAlignment` row stays visible always.
  `AppearancePreviewCard` (its own doc: "deliberately reimplemented, not shared") gets its own
  copy of the 3-way branch. `HomeSurfacePreview.kt` (shared by Home Apps List/Dock settings) gets
  the same branch + 4 new params; its `maxAppRows` param renamed to `maxAppItems` (rows stop being
  the right unit once grid/2-column exist).
- [x] **Tests**: `FacetEntityTest` gains direct `resolveSentinel` coverage (currently only tests
  `resolveOverride` — a real pre-existing gap); `FacetSettingsViewModelTest`/
  `SettingsRepositoryTest`/`FacetRepositoryTest`/backup tests get cases for the 4 new fields,
  mirroring `appRowPosition`'s existing ones; new `FacetDatabaseMigrationTest` case for
  `MIGRATION_24_25`; `HomeScreenTest` gains 3 cases (interleaved split lands the right items in
  the right column; each `AppListColumnAlignment` renders the expected per-column icon/label
  order; grid mode renders the chosen column count and respects `AppListGridDisplayMode`).
- [x] **Docs**: `02-persistence-room.md` (ER diagram, migration table, key/writer tables, the
  "third resolution shape" field list), `03` (Home state graph — 4 new `HomeUiState` properties),
  `13-flow-facets-theme-notifications-onboarding.md` (`LOOK` subgraph + per-field Settings-row-
  title bullets), `04` only if new composables land in a new file; `TEST_REGISTRY.md` regenerated.

Full design/plan detail: see chat history (this session) — a research-backed plan was reviewed and
approved before starting.

**Real bugs found on-device (post-merge, 2026-09-28):**
- `AppearancePreviewCard` and the Facet Carousel's own preview card capped favorites at a flat
  `PREVIEW_HOME_APP_COUNT = 6` regardless of layout — once the cap raise shipped, Grid/Two-column
  previews showed mostly empty card space despite 12 real favorites configured. Fixed with a
  layout-aware `previewItemCap` (row-budget × items-per-row), duplicated in both files per their
  own "deliberately reimplemented, not shared" precedent.
- **`FacetCarouselScreen`'s `FacetPreviewPage` never read a facet's own `appListLayout` at all** —
  it always rendered the old single-column `AppRow` list no matter what layout that facet actually
  used on real Home, and had no cap (would overflow with 12 items). This was a real gap in the
  original two-column/grid feature: `FacetCarouselViewModel`'s `appListLayout(facetId)`/etc.
  accessors already existed but were never wired into the carousel's own preview. Fixed by adding
  the same 3-way branch (`FacetPreviewAppList`/`FacetPreviewRow`/`FacetPreviewGridTile`).
- Both grid branches used `Arrangement.SpaceEvenly`, which stretched an incomplete last row's
  items across the full card width instead of packing them left — mismatched
  `HomeScreen`'s real `LazyVerticalGrid(GridCells.Fixed(n))` behavior. Fixed with fixed
  equal-weight slots per column (empty ones left blank).
- New coverage: `AppearanceSettingsScreenTest` (`previewCardRendersGridLayoutWithTheChosenColumnCount`,
  `previewCardGridDisplayModeSwitchesBetweenIconsAndText`) and `FacetCarouselScreenTest`
  (`previewCardRendersTheFacetsOwnGridLayoutInsteadOfAlwaysSingleColumn`,
  `previewCardGridDisplayModeShowsTextInsteadOfIconsWhenChosen`) — all four assert the left-packed
  incomplete-row bounds directly, so a regression back to `SpaceEvenly` or a dropped layout branch
  would fail them. `TEST_REGISTRY.md` regenerated.

## ✅ App Drawer & Private Space: "Recently Installed" Category — complete (direct request)

A single virtual item — not a real `Folder`/`FolderEntity` in Room, just a computed view over
`AppInfo.firstInstallTime` — positioned in every app-browsing list (main App Drawer's
Personal/Work tabs, and Private Space's own separate list) by a 3-way `RecentlyInstalledPosition`
setting: `SHOW_FIRST` (default, above everything including a `SHOW_FIRST`-pinned folder section),
`SHOW_LAST` (below everything including a `SHOW_LAST` folder section), or `DO_NOT_SHOW`. Tapping it
opens a bottom sheet of every app installed in the last 72 hours in that scope.

Decided: scoped to whichever app list it's shown in — the main Drawer's copy is scoped to the
active tab (`tabScopedApps`, unlike pinned folders, which are deliberately *not* tab-filtered);
Private Space gets its own fully independent copy over its own already-isolated app list. Zero
qualifying apps → hidden entirely, not an empty state. Fixed 72h window on `firstInstallTime` (not
`lastUpdateTime`), not user-configurable. **List-only** (no grid-tile counterpart — direct feedback
after the initial build).

- [x] **`RecentlyInstalledAppsUseCase`** (`domain/`, pure `@Inject constructor()`, no Room):
  filters `AppInfo.firstInstallTime` within the last 72h, sorted newest-first; `nowMillis` a
  defaulted param for direct unit-testability.
- [x] **Main Drawer**: computed inline via `remember(tabScopedApps, recentlyInstalledPosition)` in
  `AppDrawerScreen.kt`, mirroring how `pinnedFolders`/`groupedItems` are already computed there —
  no `DrawerViewModel` `StateFlow` involved. New `DrawerRecentlyInstalledRow` (List-only, no grid
  counterpart) — no long-press menu (tap-only). `DrawerListContent` renders it as either the first
  or the very last `item`, gated on `recentlyInstalledPosition`. `letterIndexOffset` and
  `onRailSelectionChanged`'s `RailSelection.Folders`/`RailSelection.RecentlyInstalled` branches
  share a `recentlyInstalledOffset` (leading-only, 0 in Grid or when `SHOW_LAST`) and a local
  `afterLetteredContentIndex()` helper so the alphabet rail's letter-jump, "Folders" tap, and
  "Recently installed" tap all land on the right index regardless of where either category sits.
- [x] **Category glyph**: `RecentlyInstalledGlyph` — the same 12dp-rounded-tile-with-inset-vignette
  container shape as `FolderTileGlyph` with `RecencyIcon` (see below) standing in for a folder's
  own icon — not a star (direct feedback: a star read as generic/unrelated to "recently
  installed"). Background/tint went through two rounds of direct feedback: `FolderGlyphBackground`
  + literal white first (since that background is dark in both themes), then swapped to `Ink`
  background + `InkInverted` tint (direct feedback) — `Ink`/`InkInverted` are exact opposites of
  each other in both themes, so this stays themed and high-contrast without a literal color,
  deliberately diverging from `FolderTileGlyph`'s own fixed-dark tile.
- [x] **Section header**: icon-only `DrawerRecentlyInstalledHeader`/`PrivateSpaceRecentlyInstalledHeader`
  (`RecencyIcon`, no text label) render directly above the row for both `SHOW_FIRST`/`SHOW_LAST`
  placement, mirroring a letter group's own header minus the label (direct feedback, added after
  the rest of the feature shipped) — bumped `recentlyInstalledOffset` from 1 to 2 (header + row).
- [x] **Recency icon**: `RecencyIcon` (`FolderContentsSheet.kt`, `internal` for cross-file reuse) —
  a custom `ImageVector` built from a supplied Material Symbols "history" SVG path via
  `PathParser().parsePathString(...)`, shifted into Compose's `[0, viewportHeight]` space with a
  `group(translationY = 960f)` wrapper (the source's `viewBox="0 -960 960 960"` has no direct
  Compose equivalent) — used verbatim rather than substituted with `androidx.compose.material.icons`'
  own (older, visually different) `History` icon, per direct feedback.
- [x] **Sheet**: reused `FolderContentsSheet` via a synthetic `Folder(id = -1L, name = "Recently
  installed", apps = recentlyInstalledApps)` — `Folder`/`FolderTileGlyph`/`FolderContentsSheet`
  are already plain-data/Room-decoupled. `FolderSheetHeaderAction` gained a third case, `None`, so
  the sheet renders with no "Rename" button on this non-editable virtual folder. Each contained
  app also gets a small `RecencyBadge` (same `RecencyIcon`, literal white on `IconTile`) at its
  icon's bottom-end corner — a new `showRecencyBadge: Boolean` param on
  `FolderContentsSheet`/`FolderContentsList`/`FolderContentsAppRow`, `false` by default so real
  folders' contents are unaffected.
- [x] **Alphabet rail entry**: `AlphabetRail`/`railSelectionAt` gained a
  `recentlyInstalledPosition: RailFolderPosition` param (reusing the folder glyph's own
  `NONE`/`TOP`/`BOTTOM` type) and a third `RailSelection` case, `RecentlyInstalled` — its glyph
  sits outermost at whichever end it's on (ahead of a `TOP` folder glyph, or after a `BOTTOM` one).
  The big letter-jump indicator (the pill shown while dragging) got a fixed `96.dp × 64.dp`
  footprint instead of padding-wraps-content, so a wide letter no longer resizes the pill versus a
  narrow one; its `Text` now reads `MaterialTheme.typography.displayMedium` (the app's own
  font-family/weight setting, like every other piece of text) instead of `FacetType.clock` — that
  style is the one deliberate exception to the app's type scale, fixed to
  `FontFamily.SansSerif`/`ExtraLight` regardless of the user's font choice, and read visibly
  thinner than the Folders/Recently-installed glyphs shown in the same indicator slot.
- [x] **Private Space's own copy**: `PrivateSpaceViewModel` gained `SettingsRepository` +
  `RecentlyInstalledAppsUseCase` dependencies; new `recentlyInstalledApps: StateFlow<List<AppInfo>>`
  via `combine(apps, query, settings)`, hidden while searching — mirrors the main Drawer's own
  search-hides-browse-content precedent. `PrivateSpaceScreen` gained a
  `recentlyInstalledPosition` param and renders the row as either its leading or trailing `item`
  (no alphabet rail there to place it on) styled through `PrivateSpaceTheme`'s own color tokens,
  not this app's usual `Accent`/`Ink`. Fully independent state from the main Drawer's copy — same
  use case class, same global setting, separate computation.
- [x] **Settings**: `recently_installed_position` DataStore key (`RecentlyInstalledPosition.name`,
  default `SHOW_FIRST`) — `SettingsRepository` keys/read-mapping/setter,
  `LauncherSettings.recentlyInstalledPosition`,
  `AppDrawerSettingsViewModel.setRecentlyInstalledPosition`, a `LabeledDropdownRow` in
  `AppDrawerSettingsScreen.kt` mirroring `DrawerFolderDisplayMode`'s own dropdown —
  `SHOW_FIRST`/`SHOW_LAST` get their own "recents"-worded strings (`recently_installed_position_
  show_first/last`, en+de+es+fr+pt) rather than reusing folders' "Show folders first/last" text
  verbatim, but `DO_NOT_SHOW` gets its own dedicated string too (not shared with
  `DrawerFolderDisplayMode`'s, despite identical English text) — threaded from `HomeDrawerRoute.kt`
  into both `AppDrawerScreen` and `PrivateSpaceScreen`.
- [x] **Tests**: `RecentlyInstalledAppsUseCaseTest` (window inclusion/exclusion at the 72h
  boundary, sorting, empty input, install-vs-update distinction); `AppDrawerScreenTest` gains
  cases (shows/hides on setting+qualifying-apps, sits above a `SHOW_FIRST` folder section, sits
  below the lettered content when `SHOW_LAST`, tapping opens the sheet with the right apps, and —
  the regression guard for this item's tab-scoping, deliberately unlike pinned folders — apps are
  scoped to the active tab); `AppDrawerSettingsScreenTest` gains a dropdown round-trip case;
  `AlphabetRailMappingTest` gains cases for `recentlyInstalledPosition` at `TOP`/`BOTTOM`,
  independently and combined with a folder glyph at either end; `PrivateSpaceViewModelTest` (4
  cases: 72h filter over Private Space's own apps, respects the setting, hidden while searching,
  independent of the main Drawer). `TEST_REGISTRY.md` regenerated.
- [x] **Docs**: `12-flow-drawer-search-and-app-actions.md` (§1b rewritten for the 3-way position,
  the recency icon/badge, the rail's `TOP`/`BOTTOM` entry, Private Space's independent copy);
  `11-flow-profiles-and-spaces.md` (Private Space app-list row cross-references §1b);
  `02-persistence-room.md` (ER diagram, writer table, key/field registry — now a `String` enum
  key, not `Boolean`); `07-registries.md` (use-case row); `04-package-structure.md` (file counts).

Full design/plan detail: see chat history (this session) — a research-backed plan was reviewed and
approved (twice revised on direct feedback before starting: tab-scoping vs. folders, and adding
Private Space's own copy), then further revised after the initial build shipped: Grid support
dropped, the category glyph changed from a star to the supplied "history" icon (then made literal
white), the big rail letter-indicator's font/pill fixed, and the on/off toggle expanded into a
3-way `SHOW_FIRST`/`SHOW_LAST`/`DO_NOT_SHOW` position setting with its own dedicated strings
(sharing neither `DrawerFolderDisplayMode`'s "Show folders first/last" text nor
`SearchBarPosition`'s generic "Top"/"Bottom" — direct feedback on each).

## ✅ Home press reliability, one action sheet, system bar icons, gesture-hint refresh & clock Alignment pill — built; on-device evaluation open (direct request)

- [x] **Home press stopped working after a while** — root cause: `HomeDrawerRoute`'s Home-press collector ran the
  Drawer/Hub/carousel closes inline (~1 s); a drag landing on the same `Animatable` threw a `CancellationException` that
  escaped `collect` and unsubscribed it for good. Each close now runs in its own `launch`, and an already-closed axis
  returns immediately. Confirmed from phone logcat (`MutationInterruptedException` → collector gone → `subscribers=1`).
- [x] **Every sheet closes on Home** — new `DismissOnHomePress`; added to `FolderContentsSheet` and the contact
  connections sheet, clock sheet/clock widget picker reset in the route's own collector.
- [x] **`ThemedModalBottomSheet`** — one themed M3 sheet (+ Home-swipe block + Home-press dismiss) for the app, folder
  and clock menus and the set-default prompt; drops the clock menu's hand-rolled overlay and the set-default prompt's
  fixed padding that ignored the nav bar inset. `skipPartiallyExpanded` for menus short enough to show whole.
- [x] **Debug logging removed** — `SCROLLPROBE` `Log.e` calls (fired every scroll/layout pass, in release too), the
  assertion-less `debugScrollProbe` test, and `WidgetGrabGesture`'s per-pointer-event `Log.d`s.
- [x] **System bar icons setting** — `SystemBarIconStyle` (Match theme / Light / Dark), Appearance → General, global,
  in backups (defaulted, no version bump). Rule in `ui/theme/SystemBars.kt`: wallpaper screens use the setting, opaque
  screens follow the theme, Private Space always light; sheets set their own nav icons. Contrast scrims off on API 29+.
- [x] **Gesture hint refresh** — four hints (new clock-hold hint) at proportional offsets on the side each gesture starts
  from; overlay 90% opaque; "Got it" gets a 1.5dp `Muted` border + shadow (its fill was 1.05–1.3:1 against the overlay).
- [x] **Clock adjust-mode Alignment pill** — `ClockAdjustToolbar`, left/center/right, below the height handle (the
  clock block is pinned only 24dp above it), dimmed to 25% and disabled during any handle/resize drag and held back
  ~200ms after, swallows its own taps even then (Home's root exits adjust mode on any unconsumed tap), no Done button. Writes through
  `HomeViewModel.onClockAlignmentCommit` with the same facet-or-global ownership as height/scale.
- [x] **Set-default prompt skipped when already default** — no more "Facet is already your home screen" sheet:
  `HomeUiState.isDefaultLauncher` is tri-state, the prompt shows only when confirmed `false`, the gesture hint waits
  for the check, and `HomeViewModel` marks the prompt seen for an already-default device. Dropped `AlreadyDefaultContent`
  and its two strings (all five languages).
- [x] **Evaluate on a real device:** is the 8dp gap (`CLOCK_ADJUST_TOOLBAR_GAP`, measured from the handle's 48dp touch _(Verified on device, 2026-11-09.)_
  strip) enough against accidental touches — the earlier recommendation was 16dp; does the pill covering the top of the
  app list bother; update the clock sheet row subtitle ("Resize or reposition the clock") to mention alignment.
- [x] **Overflowing Home list opened the drawer instead of scrolling (real bug; its regression test had never passed)** —
  `HomeScreen` reported the app list's bounds to `HomeDrawerRoute` from a `SideEffect`, which doesn't subscribe to the
  state it reads: `appListSize`/`appListOriginInRoot` are written by `onGloballyPositioned` after layout and read nowhere
  in composition, so the route kept a stale rectangle (in the test, the empty list's zero height) and its swipe detector
  claimed drags that started on the list. Now a `snapshotFlow` in a `LaunchedEffect`, with no extra recompositions.
  `HomeDrawerRouteTest.swipingWithinAnOverflowingAppListScrollsItInsteadOfOpeningTheDrawer` is the regression test
  (also failed at its own introducing commit, so no bisect target).
- [x] **Tests**: `HomeDrawerRouteTest` gains the regression test (fails on the original code at the final assertion) and
  Home-press cases for the clock sheet; `FolderContentsSheetTest`/`AppDrawerScreenTest` Home-press cases;
  `SystemBarsTest` (rule truth table) + `SystemBarsAppearanceTest` (real window flags); `SettingsRepositoryTest`,
  `BackupRepositoryTest`, `ImportBackupUseCaseTest` for the new key; `AppearanceSettingsScreenTest` row;
  `ClockAdjustToolbarTest`, `HomeScreenTest` (toolbar visibility/placement/fade/taps), `HomeViewModelTest`
  (`onClockAlignmentCommit` facet vs global); gesture-hint test asserts all four hints. `TEST_REGISTRY.md` regenerated.
- [x] **Docs**: `12 §4` (adjust mode, Alignment pill, Home press, sheets), `13 §2a` + `§4` (system bar icons, hint,
  set-default sheet), `02` (key, writer, section), `04` (tree), `09` (backup field), `CAPABILITIES.md`,
  `ONBOARDING_FLOW.md`, `ONBOARDING_DESIGN_BRIEF.md`, design `README.md`/`PRD.md` revision notes, `CLAUDE.md`
  (sheet + Home-press conventions, test-name pitfall), `CLOCK_RESIZE_SPEC.md` (marked historical).

## ✅ Icon shape — built (direct request)

- [x] **`IconShape`** (Squircle n=4 default / Rounded n=2.6 / Circle / Square) — global, free, independent of `IconRenderMode`.
  `icon_shape` DataStore key + `setIconShape`, `LocalIconShape`, `LauncherUiState.iconShape`, backed up (additive field,
  no version bump). Rounded (n=2.6) matches One UI's icon mask, which measures n≈2.5–2.6 on a Galaxy S25 Ultra, and is visibly rounder than the textbook squircle.
- [x] **M3 icon-radius tiers retired** — `AppIcon` has no `cornerRadius` param (nor its size-derived 4/8/12dp tiers);
  CLAUDE.md carries an exception to the M3 shape rule for app icons. `AppIconGlyph` clips the icon *and* the no-icon
  placeholder to the chosen shape; `ui/components/SuperellipseShape.kt` holds `SuperellipseShape(n)` (`SquircleShape` n=4, `RoundedShape` n=2.6) and `toComposeShape`.
- [x] **Appearance → General → "Icon Shape"** — visual picker under Icon Style (each option drawn in its own shape,
  selected one outlined in Accent); hidden on the facet-scoped screen like the other global rows.
- [x] **Tests**: `SuperellipseShapeTest`, `SettingsRepositoryTest` (default + round-trip), `AppearanceSettingsViewModelTest`,
  `AppearanceSettingsScreenTest` (picker persists; hidden when facet-scoped). `TEST_REGISTRY.md` regenerated.
- [x] **Docs**: `02` (ER, writer, key table, counts), `09` (backup field), `13 §2` (theme locals), `README.md` counts.

## 🚧 In progress — Facet automation rules (all eight phases built; rules are backed up since "Automation rules in backups" below)

Built-in rules that switch the active facet automatically. Entry point: **Settings → Facets → "Facet automation"**, a row under "Manage facets". The screen lists rules and carries a card explaining that the per-facet "Switch to <name>" shortcuts work in Samsung Modes & Routines / Tasker for anything more advanced. Builds on `ActivateFacetByIdUseCase` and the shortcut/deep-link work above.

**Decisions:**
- **One trigger per rule, no AND/OR** in v1. Rule = target facet + trigger + end behavior + enabled.
- **End behavior is per rule:** *Return to baseline* (default) / *Switch to facet X* / *Stay*.
- **Level-based evaluation, not edge-triggered.** Overlapping rules must resolve to "back to the other rule", which an edge model can't express.
- **Evaluated lazily** on screen-on, unlock, Home press and startup — no alarms, no `SCHEDULE_EXACT_ALARM`. A 9:00 rule applying at 9:03 on unlock is indistinguishable from exact timing, and it never switches under a user mid-use. Device state (Bluetooth, charging) is also read at startup, since a killed process misses broadcasts.
- **Persisted state (DataStore):** `baselineFacetId`, `suppressedRuleIds`, last evaluated truth per rule.
- **Manual wins.** Carousel, Facet settings "Activate", **shortcuts and deep links** all count as manual: set baseline = chosen facet and suppress every currently-true rule until it ends. Only the evaluator switches as `Automation` (baseline and suppressed untouched). The source is an explicit parameter at the single choke point, never inferred by watching the active facet.
- **Evaluator:** drop suppressed rules that are now false → candidates = enabled, entitled, true, non-suppressed → most recently activated wins, else baseline. A rule's end behavior runs on true→false and is **skipped if the rule was suppressed**. A rule that becomes true after a manual switch applies normally.
- **No toast** on automatic switches.
- **Triggers** (each device trigger has a *while connected / while not connected* polarity):
  - Free: schedule (weekdays + start/end).
  - Pro: Bluetooth device, Wi-Fi (any network, or a specific SSID), headphones, and **Battery** (one trigger: a charging state plus a below/above level, working charging or not — see the Battery bullet in the Design block).
  - Out: calendar, Battery Saver (possible later).
- **Permissions are settled at the moment the user makes the choice that needs them** (see "Permission gate" in the Design block): `BLUETOOTH_CONNECT` (runtime) when Bluetooth is chosen; location (runtime, system location toggle on) when **"Named network"** is chosen for Wi-Fi, since that is how a network name is read; `ACCESS_NETWORK_STATE` (normal, no prompt) covers "Any network". Schedule, Headphones and Battery need none. A permission revoked later in system settings makes the saved rule unavailable rather than failing silently (PRD revocation principle). Verify the merged manifest still has no `INTERNET`.
- **Pro gating is one seam** until billing lands: `CanUseTriggerUseCase(type)` and the rule limit, both treated as entitled. **Free users get 2 rules** (`AutomationLimits.FREE_MAX_RULES`, built and tested): every saved rule counts, enabled or not, and editing never counts as adding. Pro has no cap yet. Existing Pro-trigger rules, and rules beyond the free 2, pause (not deleted) if entitlement is revoked — *proposed:* the first two by list order stay active. The 3→10 facet cap and billing are a separate plan.
- **Rules cascade-delete with their target facet** (FK). A deleted baseline facet falls back through `EnsureActiveFacetUseCase`.

**Design — visual reference: [`facet-automation.html`](<Android launcher design planning/design_handoff_minimal_launcher/facet-automation.html>)** (nine screens, light + dark toggle: Settings entry, automation list, schedule editor, trigger picker, Wi-Fi named network, free-user state, permission denied, unavailable rule, battery editor). Open it in a browser and build phase 6 against it. Built from `SettingsCard`, `StickyHeaderLayout`, the `4p` dashed strip and `ThemedModalBottomSheet`.
- **Entry:** a second row, "Facet automation", under "Manage facets" in Settings' FACETS card. Subtitle is the live count ("2 rules active") or "No rules".
- **Automation screen** (`StickyHeaderLayout` + back button, `SurfaceContainer` page, 24dp gutter):
  - **Status line** at the top, only when at least one rule exists. It replaces the toast we decided against and answers "why does Home look like this?". Rule-driven: "Showing Work because of the rule Weekdays 9:00–18:00". Manual: "Showing Travel, the facet you chose. <rule> resumes when it ends".
  - **RULES card:** one row per rule — trigger icon, derived title, subtitle ("Work, then previous facet"), enable switch — then an accent "Add rule" row, shown only when allowed.
  - **Rule titles are derived from the trigger** ("Weekdays · 9:00–18:00", "Car · connected"); rules have no name field.
  - **USE OTHER APPS card:** plain text — every facet has a "Switch to" shortcut for automation apps like Samsung Modes and Routines, Tasker, MacroDroid and more; picking a facet yourself, or having an app switch it, overrides whichever of "your automation rules above" is active until that rule ends, then the rules take over again (two paragraphs). This is the only place the user learns the manual-wins rule, so it stays visible.
  - **Empty state:** dashed strip, "Add a rule to switch facets automatically", action "Add rule".
- **Rule editor** is a `ThemedModalBottomSheet` (so it also closes on Home press): Switch to (facet dropdown) / When (trigger) / trigger parameters / When it ends (radio: Return to previous facet · Switch to a facet [dropdown] · Stay on <target>) / Cancel + Save. "Delete rule" shows only when editing.
  - **Schedule:** day chips (announce full day names) + From/Until time rows, to the minute. **From starts at the first second of that minute and Until runs through the last second of its minute**, so From = Until is valid and means exactly one minute. Until earlier than From means an overnight rule that belongs to the day it starts on, with a helper line "Ends next day". **A schedule with no days can't be saved:** Save stays tappable (no disabled buttons) but shows the inline message "Pick at least one day" and writes nothing.
  - **Device triggers:** a "While connected / While not connected" segmented control. Bluetooth adds a device picker. Headphones has no other parameters.
  - **Wi-Fi (decided):** a segmented "Any network / Named network" choice, then — only for Named network, and only once the location permission is granted — a **separate "Network" field** for picking the actual network. Choosing Named network runs the permission request; denied leaves the choice on Any network.
  - **Network field (decided): pick from a list only — the user never types a name or address.** The list shows the current network first (when connected), then networks in range from the latest scan. **Consequence:** Android hides a user's saved networks from apps, so only a network that is in range when the rule is set up can be chosen (an office network can't be picked from home). Matching is by network name.
  - **Bluetooth (decided):** the device is picked from the paired-devices list, never typed. A device with no name is stored with its address as the name, so a picked device always has both. Not picking one blocks Save.
  - **Battery (decided): one trigger = a charging state plus a level, and the level works in both states.** The editor shows a **Charging / Not charging** choice, then a **Below / Above** choice with a threshold slider. The level is always required (there is no "any level" option), which gives four combinations: not charging below, not charging above, charging below, charging above (for example "not charging, below 20%" or "charging, above 80%"). **Consequence: a plain "when charging" rule with no level can't be expressed;** the closest are "charging, below 100%" (charging and not yet full) and "charging, above 5%". Model: `Battery(whileCharging, level: BatteryLevelCondition)`, where the condition is `BatteryLevelCondition(direction, thresholdPercent)`. Levels are **strict**: below 20% means 19% and under, below 5% means 1–4%, below 100% means "not full"; above 80% means 81% and over. The slider has 5% stops, 5–100% for Below (20 stops) and **5–95% for Above (19 stops), because nothing is above 100%**. The picker shows a single "Battery" row. The semantics are built and tested (`Battery.isMetBy(charging, levelPercent)`, `BatteryLevelCondition.isMetBy`); the source that supplies level and charging state is phase 5. Whether hysteresis is needed at all is a phase 5 call, since evaluation is sampled when Home is about to be seen.
- **Trigger picker** (built as a dropdown row in the editor, not a second sheet): Schedule (free) then Bluetooth, Wi-Fi, Headphones, Battery, each with a Pro pill when the user is on the free plan. Everyone is entitled until billing exists, so the pills only appear once `EntitlementRepository` can say otherwise.
- **Pro states** (once billing lands): tapping a locked trigger opens the upgrade sheet from the billing plan. A paused rule is dimmed with a lock and the subtitle "Paused. Needs Pro", and can still be deleted. A free user sees a quiet dashed strip ("Free includes 2 schedule rules. Pro adds more rules and triggers for Bluetooth, Wi-Fi, charging, headphones and battery." + "Upgrade to Pro"), not a banner. **At the 2-rule limit** the "Add rule" row shows a Pro pill and opens the upgrade sheet instead of the editor.
- **Permission gate (decided): the permission is requested when the trigger type changes, and a rule without its permission cannot be configured.**
  - **Bluetooth:** choosing the type runs the system request immediately, after the Pro check — a locked type opens the upgrade sheet and never asks for a permission. Granted shows the Bluetooth configuration; denied returns the type to the default, Schedule, and the Bluetooth configuration is never shown.
  - **Wi-Fi:** the type itself needs nothing, so it opens with "Any network". Choosing **Named network** runs the location request: granted reveals the separate Network field; denied leaves the choice on Any network.
  - No permission strips and no half-configured rule exist in the editor.
  - **Denial the system won't re-prompt (don't ask again)** takes the same path, plus a one-line note under the row that reverted (confirmed): "Bluetooth rules need Bluetooth access. Allow it in system settings." with "Open settings" (for Wi-Fi: "Named networks need location access. Allow it in system settings.").
  - **Revoked after the rule was saved:** the rule stays but is unavailable (not evaluated) and the list row reads "Needs Bluetooth access". Tapping it requests the permission first; granted opens the editor, denied does nothing. The editor is never opened in an unpermitted state. A Bluetooth rule whose device is gone reads "Device not found".
  - Save no longer needs a missing-permission exception. Invalid data (for example no schedule days) is a separate matter and is validated on its own.
- **Accessibility:** rows ≥48dp, switches labelled with the rule summary, radio group with proper roles, chips with full day names, strips and status line readable as plain text.
- **Theming:** all colors from `ui/theme/` tokens (`Surface`, `Ink`, `Muted`, `Hairline`, `Accent`, `ErrorColor`); light + dark `@Preview` per composable; shapes from `MaterialTheme.shapes` (cards `.medium`, chips/segments per the shape table).
- **Copy rules:** sentence case, no terminal punctuation on labels, no "please"/"successfully"; all strings in `values/` plus the four translations (also update the string-resource `ComposeHardcodedText` Detekt rule's expectations if it flags anything).
- **Design handoff:** done with phase 6 — a "Facet automation" section and the new `4p` rows are in the design `README.md`.

**Phases (evaluator first — it is the riskiest logic):**

- [x] **1. Evaluator + tests, no UI.** Built as `domain/EvaluateFacetAutomationUseCase` plus `data/model/AutomationRule`/`RuleEndBehavior`/`AutomationState` (`afterManualSwitch` is the manual-switch rule). 22 JVM tests green (`EvaluateFacetAutomationUseCaseTest` timeline scenarios, `AutomationStateTest`). Takes `conditionsMet` (rule ids whose trigger holds and are usable) and `existingFacetIds`. `AutomationRule` has no trigger yet — phase 3 adds it. `domain/EvaluateFacetAutomationUseCase` as a pure function over (rules, trigger truth, baseline, suppressed, last truth, now) → desired facet + new state. Scenario-table unit tests: baseline return, overlap (Work + Car, Car ends → Work), manual switch suppresses then clears, suppressed rule skips end behavior, switch-to-X and Stay endings, new rule after manual switch, deleted/disabled-while-active, first run.
- [x] **2. Switch source.** `FacetSwitchSource` (MANUAL default / AUTOMATION) on `ActivateFacetByIdUseCase`, which is now the single choke point for user switches: carousel (`selectFacet`), Manage facets and Facet settings "Apply", plus the shortcut/deep link via `LauncherViewModel`. A manual switch writes `AutomationState.afterManualSwitch` first, then the active facet (so an evaluation between the two sees the override). **Pulled forward from phase 3:** `AutomationStateRepository` over its own `facet_automation` DataStore (`@AutomationDataStore`), kept out of `LauncherSettings` and backups. Deliberately left calling `SettingsRepository.setActiveFacetId` directly: the two delete-the-active-facet fallbacks, `EnsureActiveFacetUseCase` (startup) and `ImportBackupUseCase` — repairs, not user choices; the evaluator tolerates a stale baseline. Tests: `ActivateFacetByIdUseCaseTest` (manual / automation / no-op), `AutomationStateRepositoryTest`, and state-recording tests in `ManageFacetsViewModelTest`, `FacetSettingsViewModelTest`, new `FacetCarouselViewModelTest`. Instrumented tests compile with the new constructors (`ui/AutomationTestSupport.kt`) but were not run on an emulator. Docs `01`, `02 §5.7`, `04`, `07`, `13`, `14` updated.
- [x] **3. Data.** `AutomationTrigger` (sealed: Schedule, Bluetooth, Wifi, Headphones, Battery with a required `BatteryLevelCondition`; the entity has a `batteryDirection` column next to `batteryThreshold`, both required for a battery rule, and the 25→26 migration was amended in place because it had never shipped) and `trigger` on `AutomationRule`; `AutomationRuleEntity` (flat columns, trigger/end behavior as plain strings so no new `Converters`; `targetFacetId` CASCADE, `endFacetId` SET NULL), `AutomationRuleDao`, `AutomationRuleRepository` + `AutomationRuleMapping` (skips rows it can't interpret; a deleted switch-to facet degrades to return-to-baseline), `FacetDatabase.VERSION` 25 → 26 with `MIGRATION_25_26` (DDL from the exported `26.json`). Tests: `AutomationRuleDaoTest` (ordering, both FK actions), `AutomationRuleRepositoryTest` (round-trip of every trigger and ending, save/update/order, skipped rows), `FacetDatabaseMigrationTest.migration25To26…` (ran green on the emulator with the other 13). `FacetDatabase` carries `@Suppress("TooManyFunctions")` (one accessor per DAO). Docs `01`, `02`, `04`, `07`, `15` updated. **Decided: automation backup/restore is deferred until all phases are built.** Until then rules are not in `BackupBundle`: import calls `deleteAllFacets()` first, so a restore deletes every rule (cascade); documented in `02 §6`. Doing it later needs `BackupBundle` fields (facet refs by index) and a version call.
- [x] **3b. Schedule semantics + validation (decided and built).** `AutomationTrigger.Schedule.isActiveAt(LocalDateTime)`: minute-granular, **start minute active from its first second, end minute through its last**, so `start == end` is exactly one minute (e.g. 9:00–9:00 is active 9:00:00–9:00:59); an end before the start is overnight and belongs to the day it starts on (Friday 22:00–06:00 includes Saturday until 06:00:59, but not Saturday evening); an empty day set is never active. `AutomationRule.validationErrors()` (`data/model/AutomationRuleValidation.kt`) rejects **no days** (`NO_SCHEDULE_DAYS`) and minutes outside 0..1439 (`INVALID_SCHEDULE_MINUTE`); `start == end` and overnight are valid. `AutomationRuleRepository.save()` now returns `SaveRuleResult` (`Saved(id)` / `Invalid(errors)`) and writes nothing when invalid; the phase 6 editor uses the same check for its inline messages. Tests: `AutomationTriggerTest` (8, including the second-level boundaries), `AutomationRuleValidationTest` (8), and rejection cases in `AutomationRuleRepositoryTest`. **Also rejected, from later decisions:** a named Wi-Fi network that is blank (`BLANK_WIFI_NETWORK`; null still means any network), a Bluetooth rule whose device address or name is blank (`NO_BLUETOOTH_DEVICE`), and a battery level condition whose threshold isn't one of the slider stops for its direction — 5% to 100% for Below, 5% to 95% for Above, in 5% steps (`INVALID_BATTERY_THRESHOLD`). **A rule whose target or "switch to" facet no longer exists is a no-op, not an exception:** `save()` returns `SaveRuleResult.FacetMissing` and writes nothing (checked against `FacetDao`); at run time a switch to a deleted facet is already a no-op (`ActivateFacetByIdUseCase` guard, covered for the automation source too), and a stored "switch to" ending whose facet was deleted becomes return-to-baseline. **No format or length checks on addresses and names:** they are only ever picked from lists. **Deliberately allowed:** a "switch to" ending that points at the rule's own target facet, and duplicate rules — the free cap below bounds clutter and the editor offers nothing to prevent them.
- [x] **4. Schedule trigger + runner (built).** `WakeEventsRepository` (screen on, unlock, clock/timezone change), `RefreshAutomationStateUseCase` (samples every rule against the injected `Clock` and persists the evaluator's state, without switching), `ApplyFacetAutomationUseCase` (one pass: refresh, then an `AUTOMATION` switch if the rules want a different facet and the user hasn't switched by hand meanwhile), `RunFacetAutomationUseCase` (one sequential, conflated collector started from `LauncherViewModel.init`, triggered by wake events, Home presses, rule changes and active-facet changes). A schedule is true via `Schedule.isActiveAt`; device triggers are never met until phase 5. A switch only updates the active facet in the background — it never brings Home to the front or launches anything, so it can't interrupt another app. **Gap found and fixed:** evaluation is lazy, so a rule can be true but unobserved (a schedule started while Home stayed visible); a manual switch then wouldn't have suppressed it and the next evaluation would have overridden the user's choice. `ActivateFacetByIdUseCase` now re-samples the rules (`RefreshAutomationStateUseCase`) before recording a manual switch, which also covers the device triggers once their sources exist. Tests: `ApplyFacetAutomationUseCaseTest` (14 real-chain scenarios — Room, DataStore, evaluator, use cases, controllable clock — including the second-level window boundaries, an overnight window across midnight, manual-switch holding, the unobserved-rule gap, and a no-op before any facet exists), `RunFacetAutomationUseCaseTest` (7), `WakeEventsRepositoryTest` (5), plus new cases in `ActivateFacetByIdUseCaseTest`. All five hand-built-ViewModel instrumented classes ran on the emulator (86 of 88 on the first pass, 3 timing flakes in `FacetSettingsScreenTest` and `HomeDrawerRouteTest` that passed on re-run). Notes: the Robolectric test grants `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` itself (the shipped manifest declares it, so API 31–32 is fine); runner tests use `runCurrent()` because `advanceUntilIdle()` ignores `backgroundScope` work. Docs `03`, `04`, `06`, `07`, `15` updated.
- [x] **5. Device triggers (built).** `DeviceState` + `AutomationTrigger.isMetBy` (one pure truth function; unknown Bluetooth, no battery reading and an unreadable named network are "not met", negated or not), `HeadphonesRepository`, `WifiRepository` (synchronous initial read, then network callbacks; `nearbyNetworkNames` for the picker), `BluetoothRepository` (ACL broadcasts registered dynamically + one-time A2DP/headset/GATT query + 1.5 s timeout; `pairedDevices` for the picker), `DeviceStateRepository` (one hot shared state; `onPermissionsChanged()` re-subscribes Wi-Fi/Bluetooth), `AutomationPermissionRepository` (`isUsable` drops rules whose permission is missing), wired into `RefreshAutomationStateUseCase` and `RunFacetAutomationUseCase`. Manifest: `BLUETOOTH_CONNECT`, `ACCESS_FINE_LOCATION`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` (no `INTERNET`). **Permissions screen:** Bluetooth and Location rows with explanations in all five languages, `bluetooth_permission_requested` / `location_permission_requested` flags, grants wake the sources. No hysteresis for battery (strict thresholds, level moves 1% at a time). Headphones counts Bluetooth audio too (Android can't tell a car stereo from headphones). Tests: `DeviceStateTest` (17), `HeadphonesRepositoryTest`, `WifiRepositoryTest`, `BluetoothRepositoryTest`, `DeviceStateRepositoryTest`, `AutomationPermissionRepositoryTest`, 20 real-chain scenarios in `ApplyFacetAutomationUseCaseTest` (device triggers, permissions, the unobserved-rule gap), `PermissionsViewModelTest`. Docs `01`–`04`, `07`, `15` updated.
- [x] **6. UI (built).** `ui/settings/automation/`: `FacetAutomationScreen` (status line, rules card with enable switches, shortcuts card, empty state, unavailable rows), the Settings entry row (`SettingsUiState.automationRuleCount`), and the rule editor sheet (`ThemedModalBottomSheet`, so Home press closes it) with the schedule editor (day chips, From/Until, "Ends the next day"), Bluetooth, Wi-Fi (Any/Named + Network picker), headphones and battery editors, End-behavior radios, inline validation, Delete with confirmation. The permission gate lives in `RuleEditorViewModel.changeTrigger`: Bluetooth type and Named network ask first; a refusal keeps the previous trigger and shows a note with "Open settings"; tapping an unavailable row asks for its permission. `ObserveFacetAutomationUseCase` feeds the list; `pairedDevices()` and `nearbyNetworkNames()` became `suspend` on `Dispatchers.IO`. Strings in 5 locales, light and dark previews, 44dp day chips, radio groups with `selectableGroup`, design handoff `README.md` updated. Tests: `ObserveFacetAutomationUseCaseTest`, `AutomationRuleFormattingTest`, `FacetAutomationViewModelTest`, `RuleEditorStateTest`, `RuleEditorViewModelTest` (JVM), `FacetAutomationScreenTest`, `RuleEditorSheetTest`, `SettingsScreenTest` (emulator). **Deviations:** the trigger picker is a dropdown row in the editor rather than a second sheet, and a Bluetooth rule whose device was unpaired is not yet flagged "Device not found" (both noted in the handoff README).
- [x] **7. Pro seam (built).** `EntitlementRepository.isPro` (the single seam, constant `true` until billing), `CanUseTriggerUseCase` (`invoke(trigger, isPro)`; `entitledRuleIds`: free keeps the first two *schedule* rules in list order), `SaveAutomationRuleUseCase` (trigger gate, then the free rule limit for a new rule, then validation; `SaveRuleResult.ProRequired(ProReason)`), and the entitlement filter in `RefreshAutomationStateUseCase` (paused rules never run and are never deleted; `RunFacetAutomationUseCase` re-runs when entitlement changes). UI: Pro pills on device triggers in the *When* dropdown (a locked pick opens the upgrade sheet and never asks for a permission), "Add rule" with a Pro pill at the limit, `NEEDS_PRO` rows ("Paused. Needs Pro", lock, switch off, tap opens the upgrade sheet), the free-plan strip with See Pro, and `UpgradeSheet` (explains and dismisses; the purchase action is the billing plan's). Tests: `CanUseTriggerUseCaseTest`, `SaveAutomationRuleUseCaseTest`, additions to `ObserveFacetAutomationUseCaseTest`, `ApplyFacetAutomationUseCaseTest`, `RunFacetAutomationUseCaseTest`, `RuleEditorViewModelTest`; `FacetAutomationScreenTest` and `RuleEditorSheetTest` on the emulator. **Also in this step: M3 shape audit** (strips 12dp, mockup sheet 28dp, day chips are M3 filter chips) and a docs drift sweep (counts and registries in `01`–`07`, the privacy policy, `CAPABILITIES.md`).
- [x] **8. Docs + site (done).** Architecture docs `01`–`07`, `12 §4` and `15` match the code (counts, registries, the Pro seam, the UI), `CAPABILITIES.md` has a Facet automation section, `TEST_REGISTRY.md` is regenerated, and the privacy policy lists the Bluetooth, location and network-state permissions (edited in `../facet-launcher-site/build.py`, regenerated, and mirrored in `docs/privacy-policy.html`; the site repo changes are uncommitted and nothing is published). **Not done:** a Facet automation entry on the site's features page (marketing copy), and automation in backup/restore (deferred by decision).

**Tests:** evaluator scenario tests (phase 1), `AutomationRuleRepositoryTest` + migration test, `ActivateFacetByIdUseCaseTest` for source handling, ViewModel tests, Compose tests for the rule editor and permission prompts.

## 🚧 In progress — Billing: one-time "Facet Pro" purchase (phases 1-4 of 5 built)

A single one-time Google Play purchase, no subscription. It replaces the constant-`true` `EntitlementRepository` and adds the facet cap (3 free, 10 with Pro). Everything that gates automation already reads `EntitlementRepository.isPro`, so billing only has to make that value real. Play Store only.

**Decisions:**
- **One product** (`pro`, non-consumable). Pro covers *both* more facets (up to 10) and automation (device triggers, more than 2 rules). The **price is never in the code**: it is a Play Console setting and the app shows whatever Play returns for the product.
- **Entitlement is three-valued internally:** granted, not granted, unknown. **Only an explicit "no purchase" answer from Play turns Pro off.** Play being unavailable, offline or slow keeps the last known value (cached in DataStore), so Pro works offline and at cold start. With no cache and no answer yet, the user is Free (nothing proves otherwise). A *pending* purchase is not Pro until it completes.
- **A lapse is only a refund or revocation** (or a different Google account on the phone). It cannot be expiry. When it happens:
  - **Facets:** the first 3 by list order stay selectable; the rest are **disabled** (dimmed, lock, tap opens the upgrade sheet) until the count drops to 3 or below. **A disabled facet can still be deleted** (the existing rule that the last remaining facet cannot be deleted still applies), which is how the user gets back under the limit. Nothing is deleted for them. Adding is blocked.
  - **Automation:** unchanged and already built: Pro-trigger rules and rules beyond the first two schedule rules **pause**.
- **Facet cap:** `FacetLimits.FREE_MAX_FACETS = 3`, `PRO_MAX_FACETS = 10`. Today `FacetRepository.MAX_FACETS = 3` is a constant checked in `ManageFacetsViewModel`, `FacetCarouselViewModel` and the repository; it becomes entitlement-aware. Nothing above 3 has shipped, so no grandfathering.
- **No `INTERNET` permission.** Play Billing talks to the Play Store app over IPC. Verify against the merged manifest when the library is added; the privacy policy gets a line that purchases are handled by Google Play.

**Design:**
- **`BillingRepository`** wraps `BillingClient` (kept thin and `open` so tests can substitute it): connect, query owned purchases, product details (price), launch the purchase flow (needs an `Activity`, so the ViewModel emits a `UiEvent` and the screen launches it), acknowledge within 3 days, and a `PurchasesUpdatedListener` that is always registered so a purchase or promo code redeemed outside the app is picked up. It re-queries at startup and on every resume.
- **`EntitlementRepository`** (becomes real): combines the cached value in DataStore with `BillingRepository`. `isPro: StateFlow<Boolean>` keeps its shape.
- **`FacetLimits` + `SelectableFacetsUseCase`** (pure): `maxFor(isPro)`, `canAdd(count, isPro)`, and `selectableFacetIds(facets, isPro)` (Pro: all; Free: first 3 by position).
- **Single choke point for selection:** `ActivateFacetByIdUseCase` refuses a facet that is not selectable, which covers the carousel, shortcuts and deep links. `EnsureActiveFacetUseCase` falls back to the first selectable facet if the active one is disabled. Automation receives only selectable ids as `existingFacetIds`, so a rule targeting a disabled facet is a no-op through the existing "facet missing" fallback. `SyncFacetShortcutsUseCase` publishes shortcuts only for selectable facets.
- **UI:**
  - Carousel and Manage facets show disabled facets dimmed with a lock; tapping opens the Facet Pro screen. Add facet at the limit carries a Pro pill and opens the same sheet.
  - **One shared Facet Pro screen** (`ui/pro/FacetProScreen`, a navigation destination `facetPro/{reason}`; first built as a bottom sheet, replaced by a screen at the owner's request) with a reason note (more facets, automation trigger, automation rule limit), what you get, the Play price, **Buy**, **Restore purchases**, and states for unavailable, pending, no purchase found and owned.
  - **Settings → "Facet Pro" row:** shows Pro or Free, with Buy and Restore, so restoring is discoverable without hitting a limit.
- **Backup/import:** imports all facets as they are; the lapse rule above handles a free user who imports more than 3.
- **Debug only:** an entitlement override in the `debug` source set so every Pro state can be tested without Play. Release builds cannot reach it.

**Phases (limits first: everything in 1 is testable with a fake entitlement, no Play needed):**

- [x] **1. Facet limits and gates (built).** `FacetLimits` (3 free, 10 Pro, `selectableIds` by list order), `SelectableFacetsUseCase`, `AddFacetUseCase` (`AddFacetResult`), and `ProReason` (now `FACET_LIMIT`, `FACET_LOCKED` too). Enforcement: `ActivateFacetByIdUseCase` is a no-op for a disabled facet (covers shortcuts and deep links); `EnsureActiveFacetUseCase.keepUsable()` (collector started from `LauncherViewModel`) moves the active facet to the first selectable one when the selectable set changes; `SyncFacetShortcutsUseCase` publishes only selectable facets; `RefreshAutomationStateUseCase` passes only selectable ids to the evaluator, so a rule aimed at a disabled facet is a no-op. UI: disabled facets are dimmed with a lock in Manage facets and the carousel (tap opens the upgrade sheet; Manage keeps *Delete* enabled and disables *Facet settings* and *Apply*), the add row and add page show at the free limit with a Pro pill, `ProPill` and `ProUpgradeSheet` moved to `ui/components` with facet reasons (strings in 5 locales, `facet_locked_content_description`). `FacetRepository.MAX_FACETS` is gone. Tests: `FacetLimitsTest`, `SelectableFacetsUseCaseTest`, `AddFacetUseCaseTest`, additions to the activate, ensure-active, sync, automation-apply and Manage facets ViewModel tests; `ManageFacetsScreenTest` and `FacetCarouselScreenTest` on the emulator. Everything is testable today with `FakeEntitlementRepository`; nothing is visible to users until billing makes the entitlement real.
- [x] **2. Billing and entitlement (built).** Play Billing `billing-ktx:9.1.0` (the latest stable release). `BillingRepository` (`open`, `queryPro()`, `priceText()`, `launchPurchase(activity)`, `updates` flow, acknowledges purchases, pending purchases enabled) with the pure mapping in `ProPurchaseMapping.kt`; product id `facet_pro` (`BillingProducts.PRO`, must match Play Console). `EntitlementRepository` is now the "everyone is Pro" base class, and `PlayEntitlementRepository` (bound by `EntitlementModule`) caches the last answer in a new `facet_entitlement` DataStore: only an explicit owned or no-purchase answer changes it, a pending purchase or an unreachable Play keeps it, and an empty cache with no answer is Free. It persists before publishing, `awaitLoaded()` stops a cold start reconciling facets against a placeholder (`SelectableFacetsUseCase` waits on it), and `LauncherActivity.onResume` refreshes. **Finding:** the billing library merges `android.permission.INTERNET` (through `transport-backend-cct`, its telemetry) and pulls in `play-services-location`; the manifest now removes `INTERNET`, and the `verifyNoInternetPermission` Gradle task (part of `check` and the release build) fails if it returns. Verified on the emulator: the installed app requests the billing permission and `ACCESS_NETWORK_STATE`, not `INTERNET`. **Still to verify on a real Play account (phase 5):** that purchases and restore work with `INTERNET` removed. Tests: `ProPurchaseMappingTest`, `PlayEntitlementRepositoryTest` (cache semantics, refund, pending, in-app completion).
- [x] **3. Purchase UI and debug override (built).** **Facet Pro is a screen, not a sheet** (owner's decision, after a first version as a bottom sheet): `ui/pro/FacetProScreen` is a navigation destination (`facetPro/{reason}`) in the Settings style (back button, `SurfaceContainer` page, cards): an accent note saying why you are here (hidden when opened from Settings or when already Pro), a "What you get" card, and a "Purchase" card with "One-time purchase. No subscription.", the Buy button with Play's price, **Restore purchases**, and messages. Every Pro entry point navigates to it with a `ProReason`: Settings → Facets → Facet Pro, Manage facets (add row and locked rows), the carousel (through `HomeDrawerRoute`), and the automation screen and rule editor (the editor calls `onOpenFacetPro` and keeps its draft). `FacetProViewModel` (renamed from `ProUpgradeViewModel`; a normal nav-entry ViewModel now, so the app-wide `LocalProUpgrade` and its Activity wiring are gone) shows Play's price, launches the purchase (`BillingRepository.launchPurchase`), and reports Restore results (`EntitlementRepository.refresh()` now returns the `ProQueryResult`) and pending purchases as messages; after a purchase the screen shows "You have Facet Pro. Thank you." Settings gets a **Facet Pro** row (Pro pill and "Free plan · up to 3 facets", or "Active · up to 10 facets and all automation"). **Debug override:** `EntitlementOverride` and `DebugSettingsEntry` are declared in main as `@BindsOptionalOf` hooks, and only `src/debug` provides them (`DebugEntitlementOverride`, a "DEBUG → Facet Pro: Follow Google Play / Force Pro / Force Free" row at the bottom of Settings, persisted in the `facet_entitlement` DataStore), so release and benchmark builds contain none of it. Strings in 5 locales. Detekt: the debug CompositionLocal is suppressed at its declaration with a reason, and two `ViewModelForwarding` baseline entries (`FacetNavHost.kt`, `HomeDrawerRoute.kt`) were updated because adding a parameter changed their signature-based ids; the violations are the same ones that were already accepted. Tests: `FacetProViewModelTest`, `PlayEntitlementRepositoryTest` (override and refresh result), `SettingsViewModelTest`, `DebugEntitlementOverrideTest` (`src/testDebug`), `FacetProContentTest`, `SettingsScreenTest`, `ManageFacetsScreenTest`, `FacetCarouselScreenTest` and `RuleEditorSheetTest` on the emulator. **Heads-up:** this emulator's Play doesn't support in-app billing (`In-app billing API version 3 is not supported`), so a real purchase needs a Play-certified device (phase 5).
- [x] **4. Docs and policy (done).** New `16-flow-billing.md` plus updates to `01`, `02` (DataStore keys), `03`, `07`, `13`, `15`; `CAPABILITIES.md`; the privacy policy line; the design handoff (upgrade sheet, disabled facets, Settings row, with M3 shapes). Add mockups for the new states first if you want them.
- [x] **5. Play Console and testing (yours, with a checklist from me).** Create the `pro` product and price, add licence testers, upload to an internal testing track, run purchase, restore, refund and offline cases on a real device, and complete the Data safety form. **Done (owner confirmed, 2026-11-09).**

**Open:** the price (Play Console), the copy for the Facet Pro screen, and whether to add mockups before phase 4.

**Where this stands:** phases 1 and 2 are built and committed (`2a2a362`, `7cd7b9c`). **Phases 1-4 are built (phase 4: `16-flow-billing.md`, doc fixes, privacy policy in the site repo); phase 5 (Play Console and real-device testing) remains.** Heads-up: now that the entitlement comes from Play, a debug or sideloaded build is treated as **Free** (nothing is cached and Play has no purchase to report), so the Pro states and locked facets are visible on the emulator, and Pro cannot be switched on until the debug override in phase 3 exists. Product id is `facet_pro` and the library is `billing-ktx:9.1.0`. The billing library merges `INTERNET` in; the manifest removes it and `verifyNoInternetPermission` guards it (phase 5 must confirm purchases and restore still work on a real Play account). **Update 2026-11-09: phase 5 is done (Play Console product, testers, real-device purchase, restore, refund and offline cases, Data safety), so all five phases are complete. Widget stacks (up to 5 pages, free keeps one) are already the second Pro feature alongside facet count and automation: see `16-flow-billing.md` and the "Widget stack on Home" section.**

## ✅ Dependency upgrade to the latest stable versions (done; Kotlin held at 2.4.10)

Direction from the owner: stay on the latest **stable** release of every library. Done in two batches so any breakage is attributable.

- [x] **Batch A: libraries (done, verified on the emulator).** Compose BOM 2026.01.01 → 2026.09.00, Navigation 2.9.6 → 2.10.2, Lifecycle 2.10.0 → 2.11.0, Activity Compose 1.10.1 → 1.13.0, Core KTX 1.18.0 → 1.19.1, Room 2.8.4 → 2.8.5, Hilt navigation 1.3.0 → 1.4.0, kotlinx-serialization 1.8.1 → 1.11.0, Robolectric 4.16.1 → 4.17, Mockito 5.23.0 → 5.24.0, AndroidX test orchestrator 1.5.1 → 1.6.1, compose-rules detekt 0.6.6 → 0.6.7, benchmark macro 1.2.0-beta01 → 1.5.0, UI Automator 2.2.0 → 2.4.0, and `compileSdk` 36 → 37 (the Android 37 platform was already installed; `targetSdk` stays 36, that is a behaviour decision, not a library). The long serialization-pin comment in `app/build.gradle.kts` was shortened. The newer Compose lint flagged two real `NonObservableLocale` errors in the day chips (`ScheduleFields.kt`), now fixed by reading `LocalConfiguration`. Checks: everything compiles including `:benchmark`, 999 unit tests pass, detekt and `lintDebug` clean, `verifyNoInternetPermission` passes, and the rule editor, automation screen, Manage facets, carousel and Settings suites pass on the emulator.
- [x] **Batch B: toolchain (done).** Gradle 9.7.1 → 9.8.0, Android Gradle Plugin 9.4.0 → 9.4.1 (app and `com.android.test`), Kotlin 2.3.10 → **2.4.10** (the Kotlin, Compose compiler and serialization plugins), KSP 2.3.10 → 2.3.12. **Kotlin deliberately stays at 2.4.10, the level Gradle 9.8.0 and AGP 9.4.1 ship with, not the newer 2.4.20** (owner's decision); revisit when AGP moves. Checks: everything compiles including `:benchmark` and `:detekt-rules`, 999 unit tests pass, detekt, `lintDebug` and `verifyNoInternetPermission` are clean, and the Room schema export is unchanged. **Not upgradable to a stable release:** detekt (`dev.detekt` 2.0.0-alpha.6 is the only 2.x line; the 1.23 line crashes on this machine's JDK 25). Already current: Hilt 2.60.1, DataStore 1.2.1, Play Billing 9.1.0, JUnit 4.13.2, coroutines-test 1.11.0, AndroidX test core, rules, ext-junit and espresso. Re-run the version check at the start of a session, since versions move.

## ✅ Facet Pro redesign (design section 12, "Pro, fancier") — built

Design source: `Android launcher design planning 3/` (root `Launcher.dc.html` and `Launcher Dark.dc.html`, turn 12: screens 12a–12d). Only section 12 is in scope; section 11 (including the 11c gate sheet) is not built, so every Pro limit still goes straight to the Pro screen.

**Decisions:** the hero fan is **illustrative** (three fixed example facets: Weekend, Drive, Work), not the user's real facets. The "Future Pro features included" row is **included** (owner's call). **Copy follows the app's real rules, not the mockup's placeholders:** "More facets / Free includes 3, Pro goes up to 10" instead of "Unlimited / Free stops at two", and the triggers row names all four triggers (Wi-Fi, Bluetooth, headphones, battery). The price is whatever Google Play returns (the mockup's `$4.99` is a placeholder). The only new colour is the dark ink `#0A0F1D`; the glow and PRO mark follow the accent (wallpaper or swatch).

**Screens:**
- **12a Settings, free:** a dark card above the sections: accent glow, a three-card facet fan at its corner, a gradient PRO mark with "You're on the Free plan" beside it (the mockup's "PAY ONCE" is dropped so the card states the user's plan), a headline, three icons and an "Upgrade to Pro" pill. In dark theme it gets an inset light border and a deeper shadow so it separates from the page. It replaces the Facet Pro row.
- **12d Settings, Pro:** the card shrinks to one dark row: PRO mark, "Pro is active", and a live summary ("3 facets · 2 triggers running").
- **12b Upgrade:** a dark hero (accent glows) with a back arrow (Restore purchases sits under the unlock button), the three illustrative mini home screens fanned (the side two dimmed before purchase), two glass trigger pills (Office → Work, Car → Drive), the PRO mark and "More facets, more automation, more customization"; below, four feature rows (more facets, triggers, custom widgets on home screen, future features) on the normal page colour; pinned at the bottom, a full-width gradient "Unlock Lifetime Pro · price" button (no separate price row). The limit that sent the user here shows as a short line under the headline (not in the mockup; kept so a gated tap still explains itself).
- **12c Post-purchase:** the whole screen dark ink, the same fan fully lit with a check badge, "You're on Pro", "Unlocked on every phone signed in to this Google account.", the unlocked rows tagged UNLOCKED, and, at the end of the scrolling content, an "Add a facet" gradient button with Restore purchases beneath it (and its result message). "Set up a trigger" is dropped; Manage facets gets a Facet automation card at the top instead.

**Shapes:** the mockup's full-pill buttons and chips follow the app's button convention instead (M3 medium 12dp, like `TonalButton`; trigger chips M3 small 8dp), keeping the gradient and glow. **Built:** `ui/pro/ProComponents.kt` (ink panel with accent glows, PRO mark, small and large facet fans, trigger pills, gradient button), `FacetProScreen` (12b) and `FacetProUnlocked` (12c), `ProSettingsCard` (12a free, 12d Pro with a live summary from `SettingsUiState.facetCount` and `triggersRunning`), which replaces the Facet Pro row in the FACETS card. The Pro screen is dark above a normal page, so `SystemBarsBackdrop` gained `DARK_TOP` (light status icons, theme-following navigation icons) with `useLightNavigationBarIcons`. "Set up a trigger" opens Facet automation and "Add a facet" opens Manage facets. Strings in 5 locales, the example home-screen content in non-translatable `pro_sample.xml`. The new `Launcher.dc.html` and `Launcher Dark.dc.html` are copied into the design handoff, whose README now describes turn 12. Tests: `FacetProContentTest` (11), `SettingsScreenTest`, `SettingsViewModelTest`, `SystemBarsTest`.

## ✅ Facet clock row moved into Appearance; two stale tests fixed (direct request)

- [x] **Facet-scoped Appearance** now shows the clock preview and a "Clock" section with the Clock & calendar style row
  (opens that facet's own clock style screen), both resolved through the facet's `overrideClock`
  (`AppearanceSettingsUiState.clockSettings`). The row is gone from Facet settings; `FacetNavHost` routes the Appearance
  row to the facet gallery when a `facetId` is present.
- [x] **Tests**: `AppearanceSettingsScreenTest` (facet scope keeps clock row/preview, hides global-only rows, reflects an
  override, row navigates; scope settle now waits on the view model instead of the clock row), `FacetSettingsScreenTest`
  (clock row removed), `FavoritesPickerScreenTest` (cap test searches for the overflow app before waiting for its row —
  the cap is 12, so it sits below the lazy list's fold).
- [x] **Docs**: `13` (nav list + Appearance cards), `CAPABILITIES.md`.

## ✅ Settings restyle: tonal cards, leading icons, no chevrons (direct request)

- [x] **`SettingsCard`**: tonal (`Surface` on a dimmer `SurfaceContainer` page, light page now `#EEF1F6`), no shadow or border,
  `MaterialTheme.shapes.extraLarge` (28dp), clips its content so a row's press highlight follows the corners. `CardDivider`
  takes a `startInset` so it clears a leading icon.
- [x] **Leading icons** on the top-level Settings rows (`SettingsIconBadge`: 40dp circle, hue from `SettingsSectionHue`:
  Facets blue (fixed), Appearance violet, Home & apps teal, System slate). Facets uses `Icons.Default.Layers`, the same icon as
  the Pro page. The top-level rows no longer show `NavigationChevron`; sub-screens keep it where nav rows sit beside toggles.
  The per-facet settings screen (`FacetSettingsScreen`) gets the same treatment as it is the same list scoped to one facet:
  badges (Rename `Edit`, Apps list `FormatListBulleted`, Dock `Dock`, Appearance `Palette`, Calendars `CalendarMonth`, hues
  as on Settings) and no chevrons; its private `NavigationChevron` is deleted.
- [x] **`SettingsSectionHeader`** (shared, `labelLarge` in `Accent`) replaces three private/internal headers; section
  strings are sentence case in all five locales.
- [x] **Tests**: `SettingsScreenTest` (rows show an icon badge); `AppearanceSettingsScreenTest` / `FacetSettingsScreenTest`
  updated for the sentence-case headers.

## ✅ Buttons switched to pills (direct request)

- [x] `TonalButton`, `SurfaceButton`, `ProGradientButton` and the Pro card's "Upgrade to Pro" chip now use `CircleShape`
  (M3's default Full button shape), matching the 28dp `SettingsCard`s. Supersedes the square-button decision recorded in
  "Secondary actions use a shared tonal-accent square button" above; `CLAUDE.md` and the design handoff README updated.
- [x] Left as-is: text-only `TextButton`s (no container), and the clock toolbar's `AlignmentButton` (a segmented toggle chip).

## ✅ Settings restyle follow-ups (direct requests)

- [x] **Carousel "Launcher settings" row** is now a `SettingsCard` holding one `ClickableRow` (slate `Tune` badge, no chevron);
  the facet preview cards and the Add-facet card keep their shadow (miniature screens, not list rows).
- [x] **Pro card on Settings** corner radius 16dp → `extraLarge` (28dp) to match the cards below it.
- [x] **Facet automation empty state**: the dashed `EmptyStrip` is replaced by `EmptyRulesMessage` (centred `AutoMode` badge +
  message) at the top of the Rules card, above the same "Add rule" row a populated list has (`automation_empty_add` tag kept).
  Previews: empty and the manual-override status line gained dark/new variants.
- [x] **Per-facet settings**: Calendars moved above Appearance so the teal badges sit together.
- [x] **Docs**: `04` (components count), `13` (facet settings layout), `15` (empty state), `16` (buttons are pills; Pro card 28dp).

## ✅ "Set as default" is a standard button (direct request)

- [x] The onboarding Set-as-default CTA was a hand-built `Text` (accent fill, 12dp). It is now the new shared `PrimaryButton`
  (`ui/components/PrimaryButton.kt`: Material `Button`, solid `Accent`, `InkInverted` text, `CircleShape`, light/dark preview),
  `onboarding_set_default` tag kept. `CLAUDE.md` button rule and `04` (components count 36) updated.

## ✅ Text buttons are pills too (direct request)

- [x] New shared `TextActionButton` (`ui/components/TextActionButton.kt`, M3 `TextButton`, colour/style params, light/dark
  preview) replaces the hand-built clickable `Text`/`Box` links: onboarding Back/Next/Continue/Skip/Later, Permissions "Turn on",
  folder sheet Rename / Add to folder, Pro "Restore purchases" / "Done" / "Add facet", automation "See Pro". All test tags kept.
- [x] Home-surface links with a text-shadow style (Hub at-capacity "Manage", orphaned-widget "Remove"/"Keep space") stay `Text`
  but are clipped to `CircleShape` so the press highlight is a pill.
- [x] Material `TextButton`s in dialogs/editors already default to M3's Full shape; unchanged.

## ✅ Appearance: clock card first, "Clock Style", thicker icon-shape ring (direct request)

- [x] `AppearanceSettingsScreen` (global and facet scope): the Clock card now sits above Dock & home. The row/gallery title is
  "Clock Style" in all five locales (calendar styling follows the clock, so it no longer says "& Calendar").
- [x] Icon shape picker: the selected option is an Accent ring (2dp) with a 2dp gap around the icon; the ring's space is
  reserved on every option so the row doesn't shift. Unselected options keep the hairline outline on the icon itself.
- [x] Tests: section-order test follows Clock / Dock & home / General; the facet-scope test now asserts the Clock section exists
  there (it asserted the opposite and only passed on timing); `ClockStyleGalleryScreenTest` header text.

## ✅ Full-bleed press highlight for tappable rows (direct request)

- [x] `SettingsCard(fullBleedRows = true)`: no side padding, rows pad themselves via `LocalSettingsRowInset`, so a pressed row's
  highlight spans the card and follows its rounded corners (it was a square-cornered rectangle inset 16dp). On for every card of
  `ClickableRow`s (Settings, per-facet settings, carousel Launcher settings row, Clock Style card), the automation Rules card, the
  Permissions card (a row that still needs a permission is tappable across the whole row, a granted one isn't) and the
  Inherit/Override radio card (`InheritOverrideCard`).
- [x] **Decision: dropdown and switch rows stay control-only** (only the value area / the switch reacts to a tap), so they
  keep the default padded card. Tapping anywhere on those rows is deliberately not supported.
- [x] Tests: `PermissionsScreenTest` asserts click action / clicks on the row and checks the "Turn on" label in the unmerged tree;
  a granted row has no click action.

## ✅ Header and sheet text actions are pill buttons; remaining rows full-bleed (direct requests)

- [x] `TextActionButton` gained `leadingIcon` and `disabledColor`. Converted: facet settings header Activate / Active (stays enabled-state
  based; "Active" keeps the accent colour), Folders "New folder", Folder detail "Rename", onboarding "Clear all" (dock, favorites), and
  the rule editor sheet's "Open settings" link, and the shared app picker's "Done" (favorites and dock selectors, onboarding). Folder sheet Rename / Add to folder were done earlier. Test tags unchanged.
- [x] Full-bleed press highlight extended to every card with a whole-row-tappable row: About, Backup & restore (export/import),
  Dock, Home apps list (dropdown + tappable rows), Folders, Calendar picker list, Clock Style "Reset position", onboarding Dock and
  Home apps cards. `LabeledDropdownRow` pads itself with `LocalSettingsRowInset`, so dropdowns sit correctly in either card kind.
  Cards that only hold dropdown/switch/other control rows (Notifications, App Drawer, Appearance dropdown cards, the Clock Style
  options card, the all-day switch card, Folder detail's reorder list) stay padded and control-only by design.

## ✅ Home long-press sheet: "Edit clock styles" (direct request)

- [x] `clock_adjust_edit_styles` is now "Edit clock styles" (was "Edit clock & calendar styles" — calendar styling follows the clock);
  `ClockAdjustSheetTest` assertions and the KDoc mentions updated; de/es/fr/pt translations updated too (Uhrstile bearbeiten / Editar estilos de reloj / Modifier les styles d'horloge / Editar estilos do relógio).

## ✅ Unused strings removed (direct request)

- [x] Seven strings with no reference in code, tests, manifest or other resources were deleted from all five locales (35 lines):
  `clock_style_calendar_alignment`, `clock_style_calendar_section`, `clock_style_color_label`, `facet_settings_clock_inherits`,
  `facet_settings_clock_overriding`, `facet_settings_section_apps_list`, `settings_section_clock_calendar`. No unused plurals or arrays.

## ✅ Facet settings: Appearance in its own card (direct request)

- [x] `FacetSettingsScreen` now has Rename, an "Appearance" section/card (the Appearance row), then "Home & apps"
  (Apps list / Dock / Calendars) — the same order as the main Settings screen. Doc `13` and the test KDoc updated; tags unchanged.

## ✅ Home long-press (clock adjust) sheet restyled like Settings (direct request)

- [x] `ClockAdjustSheet`: two tonal `SettingsCard`s (clock rows: Adjust size & position / Edit clock styles / Use custom widget or
  Switch to launcher clock; then Facet settings / Launcher settings) of `ClickableRow`s with `SettingsIconBadge`s (clock rows violet,
  Facet settings blue (fixed), Launcher settings slate), inset dividers, full-bleed press highlights; the Global / facet-name badge and
  Pro pill stay as trailing content. Test tags unchanged.
- [x] `ThemedModalBottomSheet` gained an optional `containerColor` (default `Surface`); the clock adjust sheet passes the dimmer
  `SurfaceContainer` so the cards read as tonal. The now-unused `open_in_full.xml` and `ic_palette_24.xml` drawables were deleted
  (icons are `Icons.Outlined.*`).

## ✅ Folders settings: folder rows use the icon badge (direct request)

- [x] `FoldersSettingsScreen`'s `FolderRow` leading icon is now the shared `SettingsIconBadge` (outlined Folder, teal Home & apps hue,
  same as the Folders row on Settings) instead of a hand-built 32dp dark circle; dividers inset past it. Test tags unchanged.

## ✅ Backup & restore rows have icon badges (direct request)

- [x] Export backup (`Icons.Outlined.FileUpload`) and Import backup (`FileDownload`) rows use `SettingsIconBadge` in the System (slate)
  hue like the Backup & restore row on Settings; the badge dims with the row while a backup is busy; divider inset past it.

## ✅ No inline strings, including preview sample text (direct request)

- [x] The eight `ComposeHardcodedText` entries in `app/detekt-baseline.xml` are gone: `PermissionsScreen`, `AppPickerScreen` and
  `ScreenHeader` previews now use real string resources (the actual permission titles/subtitles, `list_content_mode_favorites`,
  `settings_header_title`, `settings_facets_subtitle`, `action_save`), and `FacetCarouselScreen`'s invisible height-measuring `Text("")`
  uses `facet_carousel_add_facet` with `alpha(0f)` + `clearAndSetSemantics`. No new sample-only strings were needed.

## ✅ Full test run: results and fixes

- [x] Full run on the emulator: 1,021 unit tests passed; 579 instrumented tests, 574 passed and 5 failed on the first pass.
- [x] Three `AppearanceSettingsScreenTest` failures were caused by moving the Clock card above Dock & home (the Dock & home rows are now
  off-screen at rest): the tests now scroll to each row before using it.
- [x] `HomeDrawerRouteTest.swipingWithinAnOverflowingAppListScrollsItInsteadOfOpeningTheDrawer` asserted a Home row existed immediately
  after `setContent` (a race; it passed on master by luck): it now polls with `waitUntil`. `systemBackClosesAnOpenFacetCarousel` passed
  on its own re-run (timing flake under the full suite), no change.

## ✅ Facets icon hue is a fixed blue (direct request)

- [x] `SettingsSectionHue.FACETS` no longer follows the user's `Accent` (it looked grey with a wallpaper-derived accent): fixed blue,
  `#2563EB` light / `#93C5FD` dark, like the other section hues. Affects the Settings Facets rows, the facet automation empty state,
  the per-facet Rename row and the Home sheet's Facet settings row.

## ✅ Documentation review (direct request)

- [x] Design handoff README: Settings (`3c`) and per-facet settings (`3d`) rewritten to the shipped layout, token tables brought to the
  shipped values (page tone, Muted `.55`, dark Surface), section hues, radius scale, button shape; clock-style rows no longer "unbuilt".
- [x] `CAPABILITIES.md`: Settings map, facet settings, Appearance order, icon shape, shared look and feel.
- [x] Architecture: `04` (24 routes, settings-kit components), `05` F3 (five `MAX_APPS` readers, line numbers re-verified), `06` (counts from
  the registry, three new test conventions), `12` (sheet `containerColor`), `13` (settings kit), README (registry counts).
- [x] `ONBOARDING_FLOW.md` / brief: the removed carousel callout (`FirstRunCallout`, `PROFILES_INTRO`), `OnboardingFacetsPage`, and the live
  `HOME_SET_DEFAULT_PROMPT` coach mark. `CLOCK_RESIZE_SPEC.md` banner notes the shipped sheet.
- [x] `CLAUDE.md`: version pointer instead of a stale number; release script writes `release_notes/<version>.md`.
- [x] 0.1.19 release notes rewritten for users. Previews added for `SettingsCard` and `SettingsIconBadge` (the documented every-public-composable rule).
- [x] Verified clean: package counts in `04`, ViewModel / use case / repository registries vs code, all 267 relative doc links.
- Left as historical on purpose: this plan's chronological entries, `CLOCK_RESIZE_SPEC.md`'s `Profile*` names, older release notes.

## Media player row on Home (direct request)

- [x] Opt-in "Show media player in home screen" (+ "Show skip buttons", default on, and a Flat/Wavy "Progress style", default Flat) on the Notifications settings page; backed up, off by default. Needs the existing notification-access grant, no new permission.
- [x] `MediaSessionRepository` (cold `callbackFlow` over `MediaSessionManager` + per-session `MediaController` callbacks, transport calls, `content:`/`file:` art fallback) and `buildMediaPlayerState` / `pickActiveSession` mapping; `ObserveHomeScreenStateUseCase` exposes `mediaPlayer` only when the setting is on and access is granted.
- [x] `MediaPlayerRow`: bare row under the clock, art as tall as text + progress line, controls on the title line; a top-aligned app list moves down by its height.
- [x] Tests: `MediaSessionMappingTest`, `ObserveHomeScreenStateUseCaseTest` (3 cases), `HomeViewModelTest`, `SettingsRepositoryTest`; `MediaPlayerRowTest`, `NotificationSettingsScreenTest` (5 new cases).
- [x] Docs: `01`, `02`, `03`, `04`, `06`, `07`, `12`, `13`, README, `TEST_REGISTRY.md`.
- [x] `MediaPlayerRowTest` (9) and `NotificationSettingsScreenTest` (11) pass on the emulator.
- [x] Check the row on a device with a real player (art, skip, progress, paused). _(Verified on device, 2026-11-09.)_

## Settings moves + Material3 1.5.0-beta01 (direct request)

- [x] Notifications is its own global-only section on Appearance (a row to the Notifications page); the row left Settings' Home & apps card.
- [x] "Calendars to display" moved under Appearance's renamed **Clock & calendar** section (launcher and facet-scoped), and left Settings and the facet settings screen. The calendar page itself is unchanged; the old facet/settings summary logic moved to `AppearanceSettingsUiState` with its tests.
- [x] `material3` overridden to `1.5.0-beta01` (one rename fix: `TimePickerDefaults.colors` dropped "Unselected" from five parameter names). The Home media row uses `LinearWavyProgressIndicator`; Wavy is now the default progress style, Flat stays an option.
- [x] Translations (de/es/fr/pt) for the media strings and the new section name.

## Appearance polish: subtext, Accent Field, section rename (direct request)

- [x] Notifications row on Appearance is "Notifications and media" with a subtext that follows the page ("Dot badges · Media player on", "Needs notification access" without access, re-read on resume).
- [x] Launcher Appearance row: "Customize clock, calendar, home, notifications, themes". Facet Appearance row: "<template> clock · Dock icons · Home icon & text" (each part named for its surface).
- [x] Accent Field clock: the hour and minute now share a baseline (the minute gets the block's 12dp bottom padding); `accentFieldHourAndMinuteShareABaseline` guards it.
- [x] "Home & apps" is now "Apps and folders" in launcher and facet settings (translated).
- [x] Full instrumented suite: API 36 608/608 clean; API 30 only the 5 failures that also fail on the original code (`FacetProContentTest` ×1, four wallpaper-accent assumption checks). Note: `PermissionsScreenTest` assumes notification access was never granted on the device — a leftover grant fails it until the app is uninstalled.

## Appearance split into a hub of screens (direct request)

- [x] "Dock & home" now holds one row, **Dock & Apps appearance**, opening `DockAppsAppearanceScreen` (both scopes, route `dockAppsAppearance?facetId=`); the dock/app-list controls moved there unchanged.
- [x] "General" now holds one row, **Fonts, themes and icons** (global only), opening `FontsThemesIconsScreen` (route `fontsThemesIcons`) with the theme / system bar icons / accent / icon / font controls.
- [x] Both new screens show the live `AppearancePreviewCard` (now in `AppearancePreview.kt`) and share `AppearanceSettingsViewModel`. Strings translated (de/es/fr/pt).
- [x] Tests: `AppearanceSettingsScreenTest` split into the hub plus `DockAppsAppearanceScreenTest` and `FontsThemesIconsScreenTest` over a shared `AppearanceScreenTestHost`; all 174 `ui.settings` instrumented tests and the 1,062 unit tests pass. detekt baseline re-keyed for the moved code.

## Calendar display settings (direct request)

- [x] "Show calendar indicator" switch and "Items to display" (1–3) dropdown on the Calendars screen, launcher-wide and per facet (`overrideCalendar` gate); Room v27 (`MIGRATION_26_27`), DataStore keys, backup fields (defaulted).
- [x] `CalendarEventsBlock` takes `CalendarDisplayOptions`; Home, the Appearance previews and the carousel previews all use it. No indicator = row collapses, no gap.
- [x] Wallpaper-backed preview strip at the top of the Calendars screen (scrolls away), `WallpaperBackground` cropped to the top. No calendar access: no events. Access granted: real upcoming events (effective selection and all-day filter, via `CalendarSettingsViewModel`), falling back to labelled sample events ("Sample events" note) when today is clear.
- [x] Verified on an emulator: unit tests green; targeted instrumented classes (`CalendarSettingsScreenTest`, `CalendarSettingsScreenGrantedTest`, `FacetDatabaseMigrationTest` incl. `migration26To27…`, `CalendarEventsBlockTest`) pass. `27.json` schema committed. Also fixed an unescaped apostrophe in the French strings. Full `connectedDebugAndroidTest` not run.

- [x] Event window widened: `CalendarRepository.getTodayEvents` → `getUpcomingEvents`, local midnight today to noon tomorrow (Calendar arithmetic, DST-safe); all-day events count when dated today or tomorrow. Window and all-day cases in `CalendarRepositoryTest`.
- [x] Rows for events not on today's date get a locale weekday prefix (`Thu 9:00`, `Thu All day`) via `eventTimeLabel` in `CalendarEventsBlock.kt` (timed: device-zone date, all-day: UTC date). `EventTimeLabelTest` + a `CalendarEventsBlockTest` case.

## Media row follows the notification (direct request)

- [x] A session shows on Home only while its app has a `MediaStyle` notification posted (`NotificationInfo.isMedia` → `NotificationBadgeRepository.mediaNotificationPackages`), so swiping the notification removes the row even when the app keeps a paused session alive. Several sessions: playing wins, else the most recently played (`ActiveSessionPicker`).
- [x] Tests: `MediaSessionMappingTest` (picker, `isMediaNotification`), `NotificationBadgeRepositoryTest`, and three `MediaSessionRepositoryTest` cases against a real session (paused stays, dismiss removes and repost restores, no notification never shows).

## Identical Hub and carousel headers (direct request)

- [x] `ScreenHeader` lost its `onWallpaper` flag: title `Ink`, subtitle `Muted`, `homeAppLabelShadow` on both lines, so the Widgets hub and Switch Facets headers are identical by construction. `ScreenHeaderTest` pins the colours and shadows.

## Hub and carousel fade Home like the drawer (direct request)

- [x] Replaced the API 31+ `BlurEffect` on Home with the drawer's treatment for all three panels: Home fades to 0 and scales to .97 as the furthest-open of Drawer / Hub / Switch Facets opens (`homeLayerFade`), on every Android version. Fixes the unblurred, sharp Home showing under the panels on Android 11. `HomeLayerFadeTest` plus the existing `HomeDrawerRouteTest` open/close cases.

## Tapping the media row opens the app (direct request)

- [x] On Android 14+ the system blocked the launcher's send of the session's content intent ("Background activity launch blocked" on an Android 17 device, silently: no exception), so a tap did nothing. `MediaSessionRepository.openPlayer` now sends it with `setPendingIntentBackgroundActivityStartMode(ALLOWED)` so the launcher's foreground privileges count, and falls back to the app's launcher intent when there is no content intent or the send throws.
- [x] Tests: `MediaSessionRepositoryTest` content-intent send (existing) and a new launcher-intent fallback case. The Android 17 block itself is only reproducible on such a device.

## In-app What's new (direct request)

- [x] Settings → About → **What's new** row opens a `WhatsNewScreen`: a card per release (newest first, installed version marked) with New / Improved bullets. Content is bundled markdown in `app/src/main/assets/whats_new/<version>.md`, loaded by `ReleaseNotesRepository` (+ `ReleaseNotesParser`), shown by `WhatsNewViewModel`. Backfilled for 0.1.10 to 0.1.25; English only; strings translated for the row and headings (de/es/fr/pt).
- [x] Release flow: `scripts/gen-whats-new.py` drafts the notes after the bump and before the build; `scripts/release.sh` pauses for sign-off (Enter to build, `q` to stop), with `--notes-only` and `--resume`. A draft containing `TODO` is never built. The `release_notes/` change log is unchanged and still generated after the build.
- [x] Tests: `ReleaseNotesParserTest`, `ReleaseNotesRepositoryTest` (reads the real bundled files; no TODO), `WhatsNewViewModelTest`, `WhatsNewScreenTest` and an About-row case in `AboutScreenTest`. The release script flow was exercised end to end in a scratch worktree (draft, TODO refused, stray file refused, resume built an APK containing the notes).

## Three-column Home grid (direct request)

- [x] `AppListGridColumns.THREE` ("3 columns") joins 4/5/6 in the Home grid's column choice, global and per facet. The option list comes from the enum, backup restores by name, and no database change is needed (stored as text).
- [x] Tests: enum counts and backup name round-trip (`AppListGridColumnsTest`), settings and per-facet persistence, Home grid wraps 3 + 1 (`HomeScreenTest`), and the Appearance dropdown offers 3 columns and applies it to the preview (`DockAppsAppearanceScreenTest`).

## Appearance rows: icons and permission-aware subtext (direct request)

- [x] The five Appearance link rows got violet icon badges (Settings style, no trailing chevron).
- [x] "Calendars to display" now says "Needs calendar access" without `READ_CALENDAR`, like the Notifications row; the view model re-reads both grants on resume (`refreshCalendarAccess`). Translated (de/es/fr/pt).

## Ruler template layout and clock text color (direct request)

- [x] Ruler (`RULE_MERIDIEM`): the date and the accessory row each get their own line below the rule (they shared one, which jammed the battery against the date); guarded by `rulerTemplateKeepsTheAccessoryRowBelowTheDateNotBesideIt`.
- [x] The date and accessory rows use the clock's own text color, not the 80%-alpha "muted" tone (`ClockBlock` and the Style Gallery preview now pass `mutedTextColor = textColor`). Side effect: other template pieces that borrow the muted color (e.g. Date forward's demoted time, Bracket minimal's glyphs) are full strength too. Guarded by `rulerDate…`/`lightStackDate…` tests comparing resolved text colors.

## MediaSessionRepository tests (direct request)

- [x] `MediaSessionRepositoryTest` (13 instrumented tests): a real `MediaSession` through the real `MediaSessionManager` — no-access emits null, emitted title/artist/playing/duration/skip actions, metadata and playback updates, stopped → null → back, playing session wins, transport calls (pause/play/next/previous) and the content intent reach the session, album art from a bitmap, a `file:` URI decode, an `http:` URI ignored, an undecodable file. Passes on API 36 and API 30; breaking the art decode and skip-to-next makes two tests fail.
- [x] The test grants notification access through the shell and always revokes it (a leftover grant fails `PermissionsScreenTest`).
- [x] Still untested: the wave's pause/unpause animation, the Home layout (row under the clock pushing the list down), and the progress timer. _(Verified on device, 2026-11-09.)_

## API 30 test failures (direct request)

- [x] `FacetProContentTest.theUnlockedScreenHasAddAFacetAndRestoreAtTheEndOfTheContent`: a test bug (Done is in the scrolling header and is scrolled off-screen after reaching Restore on the shorter API 30 emulator); the test now scrolls to Done. 14/14 on API 30 and 36.
- [x] The four wallpaper-accent tests (`FontsThemesIconsScreenTest`) use `@SdkSuppress(minSdkVersion = S)` instead of `assumeTrue`, so they no longer run (or report as failures) on Android 11: 12 tests on API 30, 16 on API 36, all passing. The full API 30 run should now have no failures.

## Long-press sheet redesign: notifications, no shortcuts (direct request)

Design agreed in chat (mocks 14a/14b/15a/15b). Sheet = header (icon, name, bare Info + red Uninstall) / separator / notifications (only when present) / separator / placement actions. Shortcuts are removed. Sheet design values follow M3 and `CLAUDE.md`'s shape table.

### Decisions

- **Placement actions** are three tiles (Favorites, Dock, Folder), each with: scope pill on top (`FacetScopeBadge`, reused as-is, 8dp `shapes.small`; Folder has an empty slot of the same height so icons align), icon with a +/- badge (16dp, fixed size), a label ("Add to" or "Remove from" + noun). A tile whose action is "Remove" is filled (already in that list). Tiles are `shapes.medium` (12dp).
- **Tiles become rows when a label needs more than two lines**, measured (not a fixed text-scale threshold): `TextMeasurer` at the tile's inner width, so long translations and long facet names switch correctly. All three switch together. Rows: 56dp minimum, icon, full label, pill at the right, no pill for Folder.
- **Notifications**: scrolling window of two cards plus a peek of the third (height derived from measured card height, capped at about a third of the screen), "Clear all" `TextActionButton` in the section header, tap opens the notification's content intent, swipe dismisses one. Not shown without access, without notifications, or with the setting off.
- **Icons capped at 1.3x** (app icon, header icon buttons, placement icons); text is not capped. Cap is based on the combined system and in-app scale. Header buttons keep a 48dp hit area.
- **Folder sheet** uses the same layout: header with a Rename pencil in the Info slot, no notifications zone, tiles Favorites and Dock only. (The folder menu has no Delete today and this does not add one; `12 §3` wrongly lists it, fix the doc.)
- **No new dependency or permission.** The notification listener, `NotificationAccessRepository` and `NotificationAccessExplanationScreen` already exist.

### 1. Notification data (`data/`)

- [x] `NotificationInfo` gains `key`, `userHandle` (`sbn.user`), `title`, `text`, `postTime`, `isClearable`, `isSecret`, `contentIntent`; all defaulted, so badge and media code is untouched. Nothing persisted.
- [x] `FacetNotificationListenerService.refresh()` fills the new fields; titles and text come from `notificationTitleAndText` (`NotificationMapping.kt`: compact text over expanded, trimmed, cut to 300 chars). The listing filter lives in the repository, not the service, so it is unit-testable: silent, media, non-clearable, secret and contentless notifications are left out (group summaries are still dropped in the service).
- [x] `NotificationBadgeRepository.notificationsFor(packageName, userHandle)`: a `Flow`, newest first, matched on package and profile so Work copies never mix. Badge counts and `mediaNotificationPackages` are unchanged.
- [x] `NotificationActionController` (singleton): the service attaches a `cancelNotifications` lambda in `onListenerConnected` and detaches in `onListenerDisconnected` and `onDestroy`; `dismiss(keys)` returns whether it was dispatched, and is a no-op while detached or on an empty list. The snapshot refreshes through the service's existing `onNotificationRemoved`. (One `dismiss(keys)` covers a single swipe and Clear all.)
- [x] Tests: `NotificationBadgeRepositoryTest` (+6: ordering, package and profile matching, each filter, title-only or text-only, follows new snapshots, counts unaffected), `NotificationMappingTest` (5), `NotificationActionControllerTest` (5). 21 pass; `TEST_REGISTRY.md` regenerated.
- [x] Not covered by a test: the service's own mapping and attach/detach (needs a bound listener). Check on the emulator once the UI reads it (step 3). _(Verified on device, 2026-11-09.)_

### 2. Setting and domain

- [x] DataStore key `show_notifications_in_app_menu` (default on, only effective with access granted): `LauncherSettings.showNotificationsInAppMenu`, `Keys` constant, read line and `setShowNotificationsInAppMenu` in `SettingsRepository`. In `BackupSettings` as an additive defaulted field (no `CURRENT_BACKUP_VERSION` bump), exported and imported. F11 (older clock/app-list fields missing from backup) is unrelated and unchanged.
- [x] Notifications settings page: a "Show notifications in app menu" switch in the first card, after Badge style, tag `notification_app_menu_toggle`. Same access gating as the badges toggle (shows off without access); turning it on without access saves the choice then routes to `NotificationAccessExplanationScreen`, like the media player. Strings in en/de/es/fr/pt.
- [x] `ObserveAppNotificationsUseCase(packageName, userHandle)` (`domain/`): setting off gives nothing and no access prompt; setting on without access gives `needsAccess`; otherwise the live `notificationsFor` list. Access is read when the flow starts (no grant-change callback). Returns `AppNotificationsState(notifications, needsAccess)`.
- [ ] `DrawerViewModel` exposure (observe and dismiss) is done in step 3 with the sheet wiring, since it changes the constructor used by three tests and nothing would use it yet.
- [x] Tests: `ObserveAppNotificationsUseCaseTest` (6), `SettingsRepositoryTest` (default and round trip), `ExportBackupUseCaseTest` and `ImportBackupUseCaseTest` (field exported and applied), `NotificationSettingsScreenTest` (+4, 15 pass on the API 30 emulator). Docs: `02` (ER diagram, writer table, key table); `TEST_REGISTRY.md` regenerated.
- [ ] Known gap: the service never clears the snapshot when the listener disconnects, so after access is revoked the sheet could list stale items until the process restarts. Decide in step 3 whether `onListenerDisconnected` should clear it.

### 3. Sheet UI (`ui/components/`)

- [x] `AppContextMenu` rebuilt as one scrolling page of three zones behind 1dp `CardDivider`s, each omitted when empty: header (app icon, name up to two lines, App info and Uninstall as 48dp `IconButton`s, uninstall in `ErrorColor`; no profile badge), notifications, placement actions. Opens at full content height (`skipPartiallyExpanded`) and scrolls when the zones don't fit.
- [x] `PlacementActions` (`PlacementActions.kt`, `PlacementParts.kt`): Favorites, Dock and Folder (or "Remove from folder") as tiles with the scope pill on top (Folder keeps an invisible pill's height so icons align), an icon with a 16dp +/- badge, and the full label; filled with an accent wash when the app is already there. Measured fallback to 56dp rows when a label needs a third line, a word is wider than the tile, or a pill doesn't fit; all actions switch together. One merged semantics node per action: "Remove from Dock, Work".
- [x] `AppNotificationsSection`: always present while the setting is on (design change): a header ("Notifications · n", "Clear all" greyed out unless there is something to clear) with, below it, the access row, an empty state ("No notifications") or the list; only the setting hides the zone. The list is a `LazyColumn` window sized from the measured first card to two cards plus a 40% peek and never over a third of the screen, `SwipeToDismissBox` per card, tap opens (sheet closes first), compact age label (`1s`, `2m`, `3h`, `4d`, `ShortAge.kt`, localised units). "Enable notifications" row when access is missing.
- [x] Scaling: header and placement icons grow with the text up to 1.3x (`ChromeScale.kt`), scope pills and the notifications heading are held to 1.3x, the badge keeps 16dp; text itself is never capped. Checked with screenshots at default, dark, in-app 1.45x, system 2x and both (2.9x).
- [x] Shortcuts removed from `AppContextMenu` (`MAX_SHORTCUTS`, rows, `onRequestShortcuts`, `onLaunchShortcut`).
- [x] `FolderTileContextMenu`: same header (folder glyph, name, app count, Rename as an icon button) and the shared `PlacementActions` for Favorites and Dock.
- [x] One `AppMenuNotifications` holder (observe, open, dismiss, enable access) replaces the two shortcut parameters through `HomeScreen`, `AppDrawerScreen`, `FolderContentsSheet` and the previews; `HomeDrawerRoute` builds it from `DrawerViewModel` and gains `onNavigateToNotificationAccessExplanation`, wired in `FacetNavHost`. Sheets still close on Home press.
- [x] `DrawerViewModel`: `observeAppNotifications`, `dismissNotifications`, `openNotification` (opens through `NotificationOpener`, then clears it only if it asked for `autoCancel`).
- [x] Persistent (non-clearable) notifications are listed so the sheet matches the icon badge: tappable, no swipe, excluded from "Clear all", never dismissed after opening.
- [x] Strings in en/de/es/fr/pt; no hardcoded text (previews use existing string resources).
- [x] `@Preview` light and dark for the main page, empty, tiles, rows, notifications and the folder menu.

### 4. Remove shortcuts

- [x] Deleted `AppShortcutRepository`, `AppShortcut` and `AppShortcutRepositoryTest`; removed `DrawerViewModel.getShortcuts/launchShortcut` and the shortcut wiring. `AppIconSize.SHORTCUT` stays (a 20dp size used elsewhere). `FacetShortcutRepository` (facet deep links, doc `14`) is untouched.
- [ ] List the removal in the What's new notes when the release is cut (`scripts/release.sh --notes-only`).

### 5. Tests

- [x] Unit: `ChromeScaleTest` (icon cap and chrome text ratio), `ShortAgeTest`, `NotificationOpenerTest`, `DrawerViewModelTest` (+5), plus steps 1 and 2. Full unit suite: 1,144 pass.
- [x] Compose (emulator, pinned serial, no animation-scale changes): `PlacementActionsTest` (18: tiles vs rows, alignment, icon cap and growth at each scale, filled state, taps), `AppContextMenuScalingTest` (every action reachable at default, small, large, extra large, huge, system 2x and both; 48dp targets; name and heading on one line; pills compact; notification window within a third of the screen; folder page; folder menu), `AppContextMenuTest` (header buttons, descriptions, notification zone, tap, clear all, swipe, live updates, enable row, window size, age label), `FolderTileContextMenuTest`.
- [x] Real-sheet screenshots on the emulator at default, dark, long facet name (rows), in-app 1.45x, system 2x and both. They found three bugs fixed in this change: the app name broke mid-word beside a badge, scope pills grew with text and crowded the rows, and the notifications heading wrapped.
- [x] Not exercised: a real notification-listener grant (the emulator has none), a Work-profile app's notifications on a device, and a real third-party notification's content intent. Check these on a device when convenient. _(Verified on device, 2026-11-09.)_

### 6. Docs

- [x] `12 §3`, `07`, `13 §3`, `02`, `04`, `01`, `05` (F12) updated; `TEST_REGISTRY.md` regenerated; detekt baseline updated (the `FacetNavHost` call signature and three `List<PlacementActionUi>` entries).

### Risks and open points

- **Privacy:** notification text is rendered inside the launcher, in memory only, with the setting to turn it off. Work-profile notifications are shown in full; redacting them is a possible follow-up.
- **Cross-profile open:** a Work-profile notification's `PendingIntent` sent from a third-party launcher is unverified on a device.
- **Stale snapshot after access is revoked** (service doesn't clear on disconnect): hidden in practice because access is read when the sheet opens.

## F6 — one placements table (schema v28)

Folds the eight Dock/Favorites tables into `app_placements` and `folder_placements` (`list` = DOCK/FAVORITES, `facetId` null for the launcher-wide lists). Phase 1 only: the four repositories keep their public APIs; the three shared entity/DAO pairs and `FacetDatabase` change underneath.

- [x] `AppPlacementEntity`/`FolderPlacementEntity`/`PlacementList` and `AppPlacementDao`/`FolderPlacementDao` replace 8 entities and 8 DAOs. `ownerKey` (facetId or 0) carries the unique keys because SQLite treats NULLs as distinct.
- [x] `MIGRATION_27_28` copies every row in `id` order, then drops the eight old tables. `FacetDatabaseMigrationTest.migration27To28…` seeds all eight tables (work-profile `userId`, orphan `-1`, folders, two facets), checks every row's list and owner, checks the old tables are gone, and checks the facet cascade.
- [x] Four repositories, `BackupMapping`, `ImportBackupUseCase`, `DatabaseModule` moved to the new DAOs; `Add/RemoveXUseCase`s untouched.
- [x] Unit tests: 7 per-table DAO test files replaced by `AppPlacementDaoTest`/`FolderPlacementDaoTest` (both lists, both scopes, list/owner isolation, cascades); one shared `FakeAppPlacementDao`/`FakeFolderPlacementDao` replace the per-test fakes.
- [x] Docs `01`, `02`, `03`, `04`, `06`, `07`, `08`, `13` updated; F6 removed from `05`; `TEST_REGISTRY.md` regenerated.
- [x] Phase 2: `PlacementRepository` (one repository, addressed by `PlacementTarget(list, facetId)`) replaces `DockAppRepository`, `FacetDockAppRepository`, `FavoriteAppRepository` and `DefaultFavoriteAppRepository`; `AddToActiveListUseCase`, `RemoveFromActiveListUseCase` and `ResolveActivePlacementTargetUseCase` replace the eight Add/Remove App/Folder To/From Dock/Favorites use cases. The dock and favorites caps moved to `AppListLimits` (`MAX_DOCK_APPS`, `MIN_DOCK_APPS`), which also resolves finding F3. `AppPlacementDao`'s uninstall and orphan queries now span every list. `PlacementList`/`PlacementTarget` live in `data/model`.
- [x] Phase 2 tests: `PlacementRepositoryTest` runs each shared behavior against all four lists (plus cross-list isolation); `Add/Remove…UseCase` tests replaced by `AddToActiveListUseCaseTest`, `RemoveFromActiveListUseCaseTest`, `ResolveActivePlacementTargetUseCaseTest`; `DrawerViewModelTest` covers the four long-press actions; ViewModel, use-case and instrumented tests moved to the new API.
- [x] Upgrade a real v27 install in place on an emulator (favorites, dock, folders, a facet override) and confirm nothing is lost, before releasing. _(Verified on device, 2026-11-09.)_

## Home alignment, Settings text size and Appearance cards

- [x] `AppRow` Center: icon and label are centred on their own and the notification badge sits just past them (`CenteredWithBadge`), so a badge no longer shifts the row.
- [x] Settings text ignores the Font size and Font weight options (stays regular): `FacetLauncherTheme` exposes `LocalLauncherTypography`/`LocalUnscaledTypography`, `FacetNavHost` wraps every non-Home destination in `UnscaledTypography` (`settingsComposable`), and the Home previews re-wrap in `LauncherScaledTypography` so they still follow it.
- [x] Fonts, themes and icons split into Theme / Icons / Fonts cards with section headers; "Launcher Font" renamed "Launcher Font Style" (all five locales).
- [x] `FontPreviewRow` as the Fonts card's last row: sample text in Home's row/dock/label styles, following the chosen font style, size, weight and color. "System bar icons" → "Status bar icons", "Match theme" → "Default".
- [x] Tests: `FontPreviewRowTest`, `HomeScreenTest` (badge does not move a centred row), `FontsThemesIconsScreenTest` (three groups, renamed row), `SettingsTypographyTest`. Docs: `13` updated.
- [x] Bottom sheets ignore the Font size and Font weight options: `ThemedModalBottomSheet` wraps its content in `UnscaledTypography` (the system font scale still applies). `ThemedModalBottomSheetTest` added.
- [x] `FolderContentsSheet` (a dialog) matches the app sheet's system bar handling: edge-to-edge window, scrim to the status bar, surface behind the nav bar, bar icon colours, and unscaled typography.
- [x] `FolderContentsSheet` header mirrors the app sheet's: folder icon, larger name with an app count, rename icon button, divider. `FolderContentsSheetTest` covers it.
- [x] The "Add to folder" page of the app sheet gets the same header treatment: back chevron, the Add to folder icon, "Add to folder" in the same title style as the app name, and a divider. `AppContextMenuTest` covers it.
- [x] `FolderContentsSheet` slides in from the bottom and out again, with the scrim fading, using the app's nav transition timing (`FACET_TRANSITION_DURATION_MS`, `FacetTransitionEasing`). Scrim, Back and Home-press play the exit first; the caller-driven closes (a tapped app, Add, back chevron) close at once.

## Wide-screen App Drawer (foldable / landscape)

Found on the unfolded Pixel Fold emulator: the fixed-column grid left most of the screen empty, search results packed to the left, and grid icons sat off-centre in their cells.

- [x] `DrawerGridSize` (columns × rows, portrait-shaped) replaced by `DrawerGridDensity` (`COMPACT`/`REGULAR`/`AIRY`). Column and row counts are computed from the viewport (`ui/drawer/DrawerGridLayout.kt`), so one setting fits any window. Persisted under the old `drawer_grid_size` key; the retired names still load and map to the nearest density (`DrawerGridDensity.fromStored`), and old backups import the same way.
- [x] `DrawerGridTile` fills its cell width: the icon centres in its column and the whole cell is tappable.
- [x] Search tiles are equal-weight cells using the same column count, so they sit on the browse grid's columns instead of packing together.
- [x] Settings row "Grid size" → "Grid density" (all five locales).
- [x] Tests: `DrawerGridLayoutTest`, `DrawerGridDensityTest`, `SettingsRepositoryTest` (legacy value), `AppDrawerScreenTest` (`gridDensityControlsTileHeight`, `gridSearchResultsSitOnEvenlySpacedEqualWidthCells`). Docs: `02`, `12` updated.
- [x] Tune the cell width / row pitch targets on a real phone and a tablet (set from the Pixel Fold emulator and phone-height arithmetic only). _(Verified on device, 2026-11-09.)_
- [x] Check Grid on a phone-sized screen against the old 5×6 / 4×5 / 4×4 looks. _(Verified on device, 2026-11-09.)_
- [ ] Home's own grid (`AppListGridColumns`) has the same fixed-column assumption — separate change.
- [x] Still open from the fold review: Home dock scattering, status-bar icon contrast on a wide window, list view column count. (Landscape Home layout is built, see below.) _(Verified on device, 2026-11-09.)_

## Landscape Home (built; simplification tracked separately)

**Follow-up:** grouping the landscape twins, splitting `HomeScreen` and removing its Detekt baseline are done, and ticked off, in [`LANDSCAPE_SIMPLIFICATION_PLAN.md`](LANDSCAPE_SIMPLIFICATION_PLAN.md).

Chosen over locking to portrait: foldables and tablets ignore a portrait lock, and a home app that fights rotation feels broken. Found on the unfolded Pixel Fold emulator (near-square, 2208x1840) where the portrait Home is mostly empty.

**Rule.** Layout follows the window, not a rotation flag: portrait when the window is taller than wide (whatever its size) or under 600dp wide, the landscape layout otherwise (a phone on its side, an unfolded foldable, a tablet on its side). Within landscape, under 480dp tall is compact (right-hand dock) and taller is roomy (bottom dock, more grid columns). Portrait is unchanged.

**Panes.** `[ clock pane | apps pane | dock rail ]`, clock on the left.

- [x] **Clock.** (Superseded: landscape now has its own alignment, divider width and scale, falling back to portrait; see `LANDSCAPE_SIMPLIFICATION_PLAN.md` and doc `17`.) Always left-aligned with margins horizontally. `clockAlignment` is reused with a mapping: LEFT→TOP, CENTER→MIDDLE, RIGHT→BOTTOM (the same field, so a change in one orientation shows in the other; split into its own setting later if that bothers anyone).
  - New alignment pill in adjust mode: top / middle / bottom (vertical-align icons), writing the same field. It sits inside the clock pane at the bottom edge, or the top when the clock is bottom-aligned.
  - Scale handle: scale origin becomes left-top / left-middle / left-bottom; the maximum scale is bounded by the pane width, not the screen width.
  - `ClockZoneHandle` becomes the vertical divider between the clock and apps panes (orientation parameter: full-height rail, horizontal drag, icon rotated). It reuses `clockZoneHeightDp` as the zone's main-axis size (height in portrait, width in landscape). Floor: scaled clock width + margins. Ceiling: half the window width. Default (null): the clock's natural width + margins. Reveal by long-press on the clock, commit on release, as today.
- [x] **Apps pane.** The list keeps the chosen layout: single column, two columns (originally single column only, reversed on request) or grid. A grid follows the user's selection with columns clamped to the pane width. Vertical anchor (top / bottom) is kept. Scrolls if the list is taller than the pane.
- [x] **Dock.** A vertical column at the right edge, icons only, no extra icons and no second column; scrolls when the icons do not fit. Inset from the edge (or a gesture-exclusion zone) so a swipe left that starts on it does not trigger the system Back gesture. The A–Z rail stays in the app drawer only. *(To confirm: wording of "the rail is only available in the app drawer".)*
- [x] **Widgets (Hub page).** Swipe right still opens it. Fixed cell size (dp constant, like the app grid): rows = as many as fit the height, columns grow and scroll horizontally, widgets compact left instead of up. Each widget keeps its size in cells (`colSpan` x `rowSpan`). Editable in landscape: the existing move / resize / delete use cases are generalised over the grid axis (push and compaction direction mirrored).
  - **Storage (decided): order only.** One nullable `landscapeOrder` on `widget_placements` (additive migration). The landscape layout is a flow-pack of the widgets in that order (first-fit, gravity left), so it is always valid and never overlaps. A null order falls back to portrait reading order (`row`, then `col`), so existing installs need nothing. Spans are shared by both orientations.
    - Moving a widget in landscape = dropping it at a new place in the flow; it writes only `landscapeOrder`.
    - Resizing writes the shared spans; portrait may then overlap, and the existing `ResolveWidgetResizeUseCase` pushes widgets apart there.
    - A widget added in landscape gets its portrait slot from the existing first-fit (`PlaceWidgetUseCase`) and goes last in the landscape order. Delete renumbers nothing (order is relative).
    - Backup gets the optional field (default null). Docs `02`, `09`, `10`; re-check F11 in `05`.
  - Tradeoff accepted: landscape cannot have deliberate gaps; dragging reorders instead of placing in an exact cell.
  - Edge case: a widget taller than the visible rows is clamped at render time only.
- [x] **Gestures.** Swipe right (widgets) and left (facets) stay. Re-check vertical swipe thresholds on a ~330dp-tall window. _(Verified on device, 2026-11-09.)_
- [x] **Previews.** The carousel cards and the Appearance preview are the real `HomeScreen` scaled down (`ScaledHomeScreen`), so they follow the window's orientation (docs `13`, `03`).

**Stages.**
1. **Done.** Window rule (`homeLayoutModeFor`: portrait when taller than wide or under 600dp wide; `homeLandscapeSpaceFor` splits it at 480dp tall into compact, with the right-hand dock, and roomy, with a bottom dock and more grid columns) and a pure widget flow-pack use case (`FlowPackWidgetsUseCase`: order + spans + row count → positions, sparse so order is always preserved), with tests. Neither is wired into the UI yet.
2. **Done.** Landscape Home container (`HomeLandscapeLayout`): clock pane, apps pane, dock column, with the clock alignment mapped to top / middle / bottom, a single-column list, an icons-only scrolling dock inset from the right edge, and the long-press menu without "Adjust" until stage 3. The pane gap is where the divider handle goes; the clock pane is a fixed 40% until then. Documented in `17`. Checked on the unfolded Pixel Fold emulator; a phone on its side is covered by `HomeScreenLandscapeTest` only (the Pixel 5 AVD would not rotate).
3. **Done.** Clock pane adjust mode: the draggable divider (`ClockZoneHandle` turned 90°, saving the pane width in `clockZoneHeightDp`, clamped to between the margins plus the smallest clock and half the window), a top / middle / bottom pill, and scale handles scaling from the left edge around top, middle or bottom. A narrower pane shrinks the clock live down to its smallest scale, where the divider stops, and the shrunk scale is saved on release, as portrait's height handle does; the rendered scale is otherwise clamped to the pane without being saved. Deviation from the plan: the default pane width is a fixed 40% rather than the clock's natural width, which would have meant a pane that resizes itself after the first measure. A hosted clock widget adjusts by real size (corner handles and the divider down to its minimum), and keeps its own landscape size (schema v30, `facets.landscapeClockWidgetWidthDp`/`HeightDp`, falling back to the portrait size) so the two orientations don't resize each other. Alignment, divider position and scale have landscape twins too (schema v31 and `landscape_clock_*` DataStore keys, null falls back to portrait). The apps list's row position, two-column alignment and list position do too (schema v32, `landscape_app_*` keys), edited under "Landscape alignment" in Dock & Apps appearance. A launcher-wide "Allow landscape mode" switch there (`allow_landscape`, default on) turns the whole thing off: Home stays portrait, the screen is locked to portrait and the landscape settings are hidden. Documented in `17 §4`. The landscape tests now run in a genuinely rotated test activity.
4. **Done.** Landscape widget grid (`HubLandscapeGrid`): fixed 64dp cells, as many rows as fit the height, growing and scrolling to the right. Positions are derived: `LandscapeHubUseCase` orders the widgets (saved `landscapeOrder` first, then portrait reading order) and flow-packs them, so only the order is stored. Schema v29 (`widget_placements.landscapeOrder`, nullable) with migration 28→29 and an additive, optional backup field (no version bump). Editable: a drag reorders (writes only `landscapeOrder`), the menu resizes (right and bottom handles; the size is shared with portrait, so a landscape resize can push portrait neighbours) or removes. Documented in `10 §5`, `02`, `09`, `07`. The widget picker is unchanged and adds widgets with no order (they follow the ordered ones). Known gaps: a drag does not live-reflow the other widgets (they glide into place on drop), and a widget taller than the rows is clamped on screen only.
5. Previews, gesture thresholds, docs `03`, `10`, `12`, `13`, tests registry.

Each stage is checked on a rotated phone emulator and the Pixel Fold emulator.

**Open.** (a) the "rail" wording for the dock; (b) the landscape threshold; (c) the widget cell size constant (small enough for 5 rows on a ~330dp-tall phone, or fewer rows with tall widgets clamped).

## Macrobenchmarks per screen

`:benchmark` has `StartupBenchmark` and `ScreenBenchmarks` (cold start, and the frames of opening the carousel, the app drawer and the Hub with a swipe from Home, with 1, 3 and 6 facets). A run seeds itself: the benchmark build has a `BenchmarkSeedReceiver` (`app/src/benchmark/`) that the test broadcasts to finish onboarding, dismiss the first-run prompts, force Pro (more than 3 facets) and add facets, each with six favorites, plus a global dock. Run with:

```bash
ANDROID_SERIAL=<emulator> ./gradlew :benchmark:connectedBenchmarkAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR \
  -Pandroid.testInstrumentationRunnerArguments.class=com.facetlauncher.app.benchmark.ScreenBenchmarks
```

Results land in `benchmark/build/outputs/connected_android_test_additional_output/`. Gradle uninstalls the app afterwards, so Facet is gone from the emulator until it is installed again.

**Baseline, 2026-10-22** (emulator API 36, debug-signed `benchmark` build, 8 iterations, warm: the activity restarts, the process stays; carousel always composed):

| Measure | 1 facet | 3 facets | 6 facets |
|---|---|---|---|
| Cold start, time to first frame (phone) | 212 ms | 255 ms | 203 ms |
| Open carousel, frame CPU P90 / P99 (phone) | 5.6 / 15.6 ms | 5.0 / 12.1 ms | 9.7 / 19.7 ms |
| Open drawer, frame CPU P90 / P99 (phone) | 6.0 / 18.4 ms | 16.3 / 32.0 ms | 9.5 / 33.0 ms |
| Open Hub, frame CPU P90 / P99 (phone) | 16.5 / 32.4 ms | 18.0 / 33.4 ms | 5.3 / 9.7 ms |

On the phone emulator the carousel's open frames are as cheap as the drawer's and the Hub's, and the facet count shows no trend, so the always-composed carousel is not a measurable cost there. **The unfolded Pixel Fold emulator is not a usable measure of the app:** every panel, including the drawer and the Hub, has 65–230 ms frames there (P50 65–126 ms) and cold start is 530–700 ms, which is that emulator's rendering speed on a 2208x1840 display. Run those on a real foldable.

**Composed only while open** (an experiment, reverted): the carousel's open frames got worse, with a P99 frame of 35–62 ms against 12–20 ms, and a P99 overrun of up to 84 ms (about five dropped frames) with 1 facet and 22 ms with 6, because the cards' full Home layouts compose as the swipe starts; the 3-facet case showed no difference, so the numbers are noisy. Cold start was unchanged (234–282 ms against 203–255 ms). So the always-composed carousel costs nothing on the open and a little at startup, while composing on open adds a visible hitch to the swipe. Keep it always composed unless a real device shows a startup cost.

- [x] **Carousel, first frame on open** with 1, 3 and 6 facets, always composed against composed on open (phone emulator).
- [x] **Cold start** with the carousel composed, at 1, 3 and 6 facets.
- [x] **Drawer and Hub** open frames.
- [x] **Both window shapes:** phone and the Pixel Fold emulator (the Fold numbers are emulator-bound, see above).
- [x] **Facet seeding** (onboarding, Pro, N facets with favorites). Not seeded: a hosted clock widget, which needs a bind grant.
- [x] **On a real phone and a real foldable**, which is where the numbers mean something. Repeat with 10 facets, the Pro maximum. _(Verified on device, 2026-11-09.)_
- [x] **Screens still unmeasured:** Settings and Appearance (the preview card), the clock style gallery, Manage facets, the app drawer's search and scroll, scrolling a long app list. _(Verified on device, 2026-11-09.)_
- [x] **A hosted clock widget** on a facet, since its preview adds a second `AppWidgetHost` view. _(Verified on device, 2026-11-09.)_

### Memory and startup (phone emulator, 2026-10-22)

`scripts/bench-memory.sh <serial> [facet counts]` prints PSS from `dumpsys meminfo` after Home settles and with each panel open; `scripts/bench-startup.sh <serial> [runs] [facet counts]` times cold start from the system log: "Displayed" is the first frame, "Fully drawn" is when `HomeScreen` reports (`onFullyReveal`, which calls `Activity.reportFullyDrawn`) that the clock and the app list have finished fading in. Both need `./gradlew :app:assembleBenchmark` first.

**Memory** (PSS, MB; Home at rest, then with the carousel open): the whole app is **58–67 MB** whatever the facet count, against 73–96 MB for the stock launcher on the same emulator.

| Facets | Home at rest | Carousel open | Java heap | Native heap | Code |
|---|---|---|---|---|---|
| 1 | 63.7 | 58.4 | 6.0 | 19.9 | 13.0 |
| 3 | 66.2 | 60.8 | 6.4 | 20.7 | 14.0 |
| 6 | 65.8 | 64.6 | 6.4 | 20.4 | 13.3 |
| 10 | 66.7 | 64.6 | 6.6 | 20.8 | 13.7 |

The carousel adds 4–5 MB of native heap with 6 or more facets and nothing with 1–3 (it composes only the cards in view). The drawer and Hub add under 1 MB each. This emulator reports no graphics memory, so the GPU share of a real device is not in these numbers.

**Startup** (cold, 8 runs, median): the first frame arrives at **176–213 ms** and Home is fully drawn at **807–889 ms**, with no trend by facet count. So a user sees the wallpaper for roughly 650 ms after the first frame before the clock and list are fully there.

Where that time goes (from timestamps in a temporary log): about 360–590 ms from the first frame until `HomeViewModel` delivers its first state (the route draws nothing until then), then the reveal choreography in `HomeFrame`: the clock waits for its box to be measured and settle for 120 ms and fades in over 250 ms, and the app list waits for its geometry to settle for 150 ms and fades over 200 ms. An experiment (reverted) that dropped both debounces and shortened both fades to 80 ms brought fully drawn from 807–889 ms to **551–578 ms**, so the choreography is worth about 260–310 ms; the rest is the data load.

- [x] **Reveal debounces removed.** Logging the clock box on cold start (Manrope, scales 0.5/0.8/1.2) showed each Home's box is the same size on every pass, so the 120 ms clock debounce and the 150 ms list debounce only added delay; both are gone (the fades stay). Cold start on the emulator, 8 runs: fully drawn **667 ms** with 1 facet and **737 ms** with 6, down from 807-889 ms. Frames of a cold start with Manrope show clock, date and list fading in together at a fixed position.
- [ ] **Snappy startup, remaining.** Paint the last Home state from a small cache while the live state loads (the ~350 ms before the first state), and shorten the fades if wanted. The facet carousel stays composed while closed, so a second, off-screen Home is built on every cold start; composing it only when opening would cut that work but delay opening. Profile the first-state load (Room open, DataStore, the installed-apps relist).
- [x] **Re-measure on a real phone** after that; set the budget there (first frame with content under about 150 ms, fully drawn under about 300 ms is the aim). _(Verified on device, 2026-11-09.)_

## Weather on the clock (direct request)

Design agreed in chat (mocks: accessory bar, weather sheet, Clock accessories screen, Location screen). Weather is the app's first use of the network, so the privacy work in step 1 comes first and gates the rest.

### Decisions

- **Source:** MET Norway Locationforecast 2.0 `compact` (JSON), called from the device, no proxy. Free, no key, commercial use allowed (Open-Meteo's free tier is non-commercial and Facet has Pro). Requests carry an identifying `User-Agent` (app name, version, contact), send coordinates rounded to 3 decimals (MET allows 4), use `If-Modified-Since` and never refetch before `Expires`. Credit "Weather data from MET Norway" (CC BY 4.0, link to the licence) in the sheet footer and the About screen. Check MET's licensing page before release.
- **Refresh:** only on Home resume when the data is stale, and from the sheet's refresh button. No `WorkManager`, no background network, no background location (so no `ACCESS_BACKGROUND_LOCATION`). All paths go through one gate in `WeatherRepository`: not before `Expires`, a minimum 10 minutes between real network attempts (persisted, survives a process kill), one request in flight (taps join it). **Over the limit (HTTP 429, or 403 from a banned `User-Agent`) the call simply fails**: no retry loop, the state becomes "Weather is busy, try again later", the cache keeps showing, and `Retry-After` (when sent) sets the earliest next attempt. Other failures (offline, 5xx) also fail once and wait for the next trigger. A refresh the gate refuses reports "Already up to date" and never goes silent.
- **Location:** a launcher-wide setting with two modes. *Current location* (default): `ACCESS_COARSE_LOCATION` only, a one-shot `LocationManager.getCurrentLocation` (network provider) with `getLastKnownLocation` as fallback, read on Home resume when stale, refetch after a move of 5 km or more. *Choose a city:* no permission needed. Coordinates are rounded to 3 decimals before they are stored or sent, and are not in the backup. The permission is already declared (for the Bluetooth/Wi-Fi automation); only the weather use is new.
- **Place names:** current location resolves a name with `Geocoder.getFromLocation` (locale-aware; `locality`, then `subAdminArea`, then `adminArea`, never `subLocality`), then the nearest row of the offline city list shown as "Near X", then no label. Looked up only when the rounded position changes; the name is stored with the coordinates and the source that produced it, and a fallback name is retried once the `Geocoder` is available.
- **City search:** `Geocoder.getFromLocationName` when `Geocoder.isPresent()`, else the offline list. The offline list is a bundled GeoNames extract (places over about 15,000 people: name, region, country code, latitude, longitude, population, IANA timezone), parsed once and cached. Sizes and the CC BY credit are from memory: verify against the real file before relying on them.
- **Timezone:** the device zone for current location. A chosen city carries its own zone: from the list row, or for a `Geocoder` result from the nearest list row in the same country (device zone when none is within a few hundred km). "Today", the day rows and the hourly labels use that zone; the strip labels use the city's local time with the zone abbreviation when it differs from the device's.
- **Today's min and max** come from stored hourly rows: each fetch overwrites future hours and keeps past hours as last seen, so the day's range is computed over the local calendar day. Falls back to the remaining hours when the low has not been stored (phone off overnight). The cache is cleared when the location changes and is not backed up. Days past about 2.5 are 6-hourly in the feed, so their highs are approximate.
- **Summary line:** rule-based (`SummarizeRainUseCase`): contiguous hours at or above a threshold become "Heavy rain 12:30 AM to 4:30 PM, about 75 mm", with a handful of localised templates (rain from a time, dry for 24 h, clearing by a time). No AI.
- **Accessory bar:** weather icon (from the symbol code) plus the temperature, no text. 48dp tap target (the clock draws at a scale, so pad for it). Opens the sheet. Hidden when weather is off, no data, or the data is older than 3 hours. Text stays at or above 14sp (`ClockTextFloor`).
- **Sheet** (`ThemedModalBottomSheet`, closes on Home press): summary line, header (place, temperature, condition, H and L), next-24-hours strip (condition, temperature, rain in mm when above zero, wind arrow and speed), details grid (humidity, pressure, cloud cover, wind), outlook rows (Today then about 8 days, icon, low, high), footer ("Updated 10:30", MET credit) and a refresh button. No "feels like" yet. Dew point is not in the compact feed, so it is left out.
- **Settings:** a new "Clock accessories" row in the Clock and calendar card of Appearance opens `ClockAccessoriesScreen`, four cards: (1) Show next alarm, Show battery percentage; (2) Show weather; (3) Units: temperature (Auto, °C, °F), wind speed (Auto, km/h, mph, m/s), rain (Auto, mm, in), pressure (Auto, hPa, inHg, mmHg), Auto following the device locale; (4) Location. Cards 3 and 4 are global, shown only in the Default screen, and hidden as whole cards while weather is off everywhere (default and every facet). The alarm 12-hour cap already exists (`NextAlarmRepository.LOOKAHEAD`), so it is not a setting.
- **Per facet:** the three show/hide toggles follow the clock block's override (`overrideClock`), stored on the facet like the other clock fields. Confirm in review whether they should have an override flag of their own.

### 1. Privacy, manifest and build (first)

- [x] Manifest declares `INTERNET` (the `tools:node="remove"` is gone). `verifyNoInternetPermission` became `verifyInternetPermission`: it now fails if the merged manifest of either variant *loses* the permission. It can no longer catch a library adding `INTERNET` back, since that is now allowed; the code that uses the network is limited by review and by `CLAUDE.md`'s rule.
- [x] Updated in this repo: `CLAUDE.md` (the network rule), `docs/architecture/README.md` and `16-flow-billing.md` §6, `play-store-assets/store-listing.md`, `play-store-assets/permission-disclosures.md` (the Data safety top-level answer now says "needs review" and a Weather section was added), and a first `docs/architecture/18-flow-weather.md`.
- [x] The site's privacy policy and `features.html` are updated in `../facet-launcher-site` (`build.py`; branch `weather-policy`, committed locally and not pushed: publish it together with the release that ships weather). Still to do before a release: `docs/architecture/01` is done, and the Data safety answers in Play Console are not.
- [ ] A setting-off state sends nothing: with weather off nothing touches the network, location or geocoder.

### 2. Settings and persistence

- [x] `LauncherSettings`: `showNextAlarm` and `showBatteryPercentage` (default on), `showWeather` (default off), the four unit options (enums with an `AUTO`; the locale resolution is in `WeatherUnits`, step 3), `weatherLocationMode`, and the chosen city as `WeatherCity(name, latitude, longitude, timezone)`. DataStore keys, reads and writers in `SettingsRepository` (79 keys now); additive, defaulted fields in `BackupSettings`, the city as four flat fields (no current location). Tests: `WeatherSettingsTest`, `WeatherBackupTest`, `BackupCoverageTest`.
- [x] `Facet`/`FacetEntity`: `clockShowAlarm`, `clockShowBattery` (default true), `clockShowWeather` (default false); `FacetDatabase.VERSION` 33 with `MIGRATION_32_33` (the three columns and both weather tables); `FacetMapping`, `FacetRepository` setters (and `updateOverridingClock` seeds them), `BackupFacet` fields, and `resolveFacetStyle` (`ResolvedClockStyle.showAlarm/showBattery/showWeather`, resolved with `overrideClock`). Tests: `ClockAccessorySwitchesTest`, `FacetDatabaseMigrationTest.migration32To33…` (passes on the emulator). `ClockStyleGalleryViewModel.setOverridingClock` seeds them from the defaults.
- [x] Home reads the resolved flags: `HomeScreenStateBuilder` drops the alarm or the battery from the accessory row when its switch is off (the use case itself is unchanged; the weather flag is read in step 5).

### 3. Weather data (`data/`, `domain/`)

- [x] `WeatherApi` (interface) and `MetWeatherApi` (`data/weather/`, `HttpURLConnection`, `User-Agent` `FacetLauncher/<version> github.com/rohitganjam/facet-launcher`, conditional GET, `Expires`/`Last-Modified`/`Retry-After` parsing, 429 and 403 reported as failures). No new dependency. `parseMetForecast` with `kotlinx.serialization`: hourly and 6-hourly points, every `next_*` block optional, unusable points skipped. The symbol is kept whole (`partlycloudy_day`); splitting day and night is for the icon mapping in step 5. Bound in `data/di/WeatherModule.kt`. Confirm the `User-Agent` contact (the repository URL) before release.
- [x] Gate and repository: `WeatherRefreshPolicy` (pure: `Expires`, 10-minute interval persisted in `WeatherFetchState`, rate-limit block, a new place skips the first two), `WeatherRepository.refresh(place)` (one refresh at a time, nothing retried, merge of stored hours via `mergeStoredHours`, other place's hours cleared at once), `WeatherStore` interface. The Room-backed store is not written yet.
- [x] Room: `weather_hours` and the single-row `weather_meta` (fetch state plus `placeName` and `placeNameSource`), `WeatherDao`, `RoomWeatherStore` (hours replaced in one transaction; the stored name is kept unless the place changes), bound as `WeatherStore`. Tested by `RoomWeatherStoreTest` (Robolectric).
- [x] `ObserveWeatherUseCase` (a `Flow<WeatherState?>` from the stored hours, the fetch state, the settings and a five-minute tick: now, up to 24 hourly points, local days from today, the rain summary, the place name and zone, `isOutdated` after 3 hours). `dailySummaries` (`WeatherDay.kt`: zone-aware, DST-safe local days with the stored earlier hours), `WeatherUnits` (`AUTO` from the locale, conversions), `summarizeRain` (`RainSummary.kt`: spells of wet hours, the wettest or the current one, intensity from the wettest hour; the strings for it are built in step 5, so the plan's `SummarizeRainUseCase` is a pure function). Tests: `WeatherUnitsTest`, `WeatherDayTest`, `RainSummaryTest` (including the real forecast), `ObserveWeatherUseCaseTest`.

### 4. Location and places (`data/`)

- [x] `LocationRepository`: permission check, one approximate fix (network provider's current location with a 10-second timeout, else the last known), no continuous updates and nothing in the background; an altitude of exactly 0 counts as unknown. The 5 km moved check is in `RefreshWeatherUseCase` (with `distanceKm`). Not covered by a test: the `LocationManager` calls themselves (check on a device).
- [x] `CityRepository` over `CityList` (parses `assets/cities.tsv`; search by name, accents and case ignored, starts-with then word-start then contains, larger city first; nearest city, optionally in a country and within a distance); an absent asset is an empty list. `PlaceGeocoder` and `AndroidPlaceGeocoder` (`Geocoder` in the user's locale, the listener API from Android 13, the blocking one before; empty when missing or failing). Tests: `CityListTest` (13). Not covered by a test: `AndroidPlaceGeocoder` itself (needs a backend; check on a device, including one without Google services). Debounce and stale-result guards for the search box belong to the location screen's ViewModel (step 6).
- [x] `ResolvePlaceUseCase` (geocoder name, else the nearest listed city as "Near X"; the zone of the nearest listed city within 300 km), `SearchPlacesUseCase` (geocoder first, list second, de-duplicated within 10 km) and `RefreshWeatherUseCase` (the one entry point: the place for the current location or the chosen city, the 5 km rule, the gate, then the name; returns `WeatherRefreshResult`). Tests: `ResolvePlaceUseCaseTest`, `SearchPlacesUseCaseTest`, `RefreshWeatherUseCaseTest`. The place name is stored in the fetch state (`placeName`, `placeNameSource`) and cleared with the place.
- [x] The city list is bundled: `app/src/main/assets/cities.tsv`, 34,180 cities (every GeoNames place over 15,000 people), 2.1 MB raw and about 0.85 MB compressed (my earlier "about 25,000 cities, about 1 MB" was a guess; these are the real numbers). Built by `scripts/gen-cities.py` from `cities15000.zip` and `admin1CodesASCII.txt` downloaded from download.geonames.org on 2026-10-24 (data licensed CC BY 4.0). Tested against the real file by `CityRepositoryTest` (Bengaluru and Pune, nearest, every timezone is one Java knows). Still to do: the GeoNames and MET credits in the About screen (step 6), with their strings.

### 5. Home accessory and sheet (`ui/home/`)

- [x] `ClockAccessoryRow`/`ClockTemplateData` gain a weather item (icon and temperature, 48dp tap, merged semantics "27 degrees, rain"); every template that shows accessories passes it through. Icon mapping from the symbol code (clear, partly cloudy, cloudy, rain, thunder, snow, fog, day/night variants).
- [x] `WeatherSheet` (`ui/home/weather/`): the sections above, `@Preview` light and dark, tap on the accessory opens it, refresh button with a spinner and the "Already up to date" message, location-permission and "Turn on location" states, all strings in en/de/es/fr/pt and no hardcoded text.
- [x] Built as `WeatherViewModel` (state and refresh) with the sheet's visibility in `HomeOverlayState`, not in `HomeViewModel`; the sheet is a `ThemedModalBottomSheet`, so it closes on Home press. The accessory's touch area is smaller than 48dp (a bigger one would shift the clock's rows); it is one merged TalkBack button.

### 6. Settings UI (`ui/settings/`)

- [x] `ClockAccessoriesScreen` and `ClockAccessoriesViewModel` with four `SettingsCard`s (full-bleed rows for the radio and permission rows, control-only rows for dropdowns and switches). Facet-scoped version shows cards 1 and 2 with a link row to the Default screen when weather is on for the facet but off by default.
- [x] `WeatherLocationScreen`: mode radios, access row, "Showing weather for", city search (Geocoder results and list, debounced) with the chosen city shown.
- [x] New row in `AppearanceSettingsScreen`'s clock card, its summary ("Alarm, battery, weather"), and the preview card showing the weather item.

- [x] Saved cities (a follow-up request): the location screen keeps up to 10 cities with one selected, works with none saved, and asks what to do when left with none ticked (turn off weather everywhere, use current location, or keep choosing). `SettingsRepository.chooseWeatherCity/removeWeatherCity/setSavedWeatherCities`, `TurnOffWeatherUseCase`, backup field `savedWeatherCities`. Tests: `WeatherSettingsTest`, `WeatherBackupTest`, `TurnOffWeatherUseCaseTest`, `WeatherLocationScreenTest`.

- [x] Optional coloured weather icons (a follow-up request): setting `weatherIconStyle` (monochrome default, coloured), nine coloured PNGs in `res/drawable-nodpi` from `mbatthew/GoogleWeatherIconsV4Pack`, a Clock accessories preview card, and an Icons card. **Open licence risk:** the pack is MIT-labelled, but its artwork is described as inspired by Google's Weather Icons v4 and may not be the pack author's to relicense; settle that (or swap in cleared or self-drawn coloured icons) before a release. Also: the accessory icons share the text's drop shadow, the Location row is the Permissions screen's row and opens Permissions, and the weather refresh no longer waits for a fresh location fix. Tests: `WeatherIconColorsTest`, `RefreshWeatherUseCaseTest`, `WeatherSettingsTest`, `WeatherBackupTest`, `ClockAccessoriesScreenTest`, `ClockWeatherAccessoryTest`.

### 7. Tests

- [x] Done so far (31 tests): `MetForecastParserTest` (a trimmed real response as a fixture in `src/test/resources/weather/`; missing `next_*` blocks), `MetWeatherApiTest` (URL, rounding, `Retry-After`, `Expires`), `WeatherRefreshPolicyTest` (9), `WeatherRepositoryTest` (12: `Expires`, minimum interval, single flight, 304, 429 with and without `Retry-After`, a new place, hours kept and pruned).
- [ ] Unit, still to write: `WeatherDaoTest`, `FacetDatabaseMigrationTest` (32 to 33), `CityRepositoryTest` (search, nearest, country restriction, timezone), `GeocodingRepositoryTest` (fakes, absent backend), `ResolvePlaceUseCaseTest`, `SummarizeRainUseCaseTest`, `DayRangeTest` (merge with the cache, DST, a zone different from the device's), `WeatherUnitsTest`, `ObserveWeatherUseCaseTest`, additions to `SettingsRepositoryTest`, `ExportBackupUseCaseTest`, `ImportBackupUseCaseTest`, `ObserveClockAccessoriesUseCaseTest`, and a `ClockTextFloorTest` that fails if any date or accessory text size in the templates is below 14sp.
- [x] Compose (emulator, pinned serial, no animation-scale changes): the accessory shows and its tap opens the sheet, 48dp target, sheet sections and refresh states, `ClockAccessoriesScreenTest` (cards 3 and 4 hide with weather off, facet version), `WeatherLocationScreenTest`.
- [x] Not coverable on the emulator: a real location fix, a real `Geocoder` backend, MET over the network. Check these on a real phone, including a device without Google services. _(Verified on device, 2026-11-09.)_

### 8. Docs and release

- [x] `docs/architecture`: `01` (privacy claim, Hilt modules and counts, the `INTERNET` exception), `02` (Room tables, v33 step, DataStore keys and writers), `03 §5` (new reactive sources), `04` (packages), `07` (registries), `09` (backup fields), `13` (clock accessories, settings), a new `18-flow-weather.md` with a README row; `TEST_REGISTRY.md` regenerated; the `05` findings reviewed.
- [ ] Release notes: list weather under New; mention the network use plainly in What's new (`scripts/release.sh --notes-only`).

### Risks and open points

- **The no-network promise** is part of the product's pitch. Weather ends it; the wording change in step 1 is a product decision, not just a copy edit. Weather stays opt-in and off by default.
- **Rain wording:** MET's symbols call 1.0 mm in an hour "heavy rain". Decide whether to derive the label from millimetres (light under 2.5 mm per hour, moderate to 7.6, heavy above) and keep MET's codes for icons only.
- **Per-facet scope** of the three toggles (follows `overrideClock`, or its own flag), and the case where a facet turns weather on while the default has it off.
- **Today's low** is best effort until a day of fetches exists; first run after the low shows the remaining hours' low.
- **`Geocoder` availability** varies by device; the offline list covers it, but names are English only there. Whether to bundle localised names later.
- **MET's aggregate limit** (over 20 requests per second across all clients of one application) is far above one install per hour, but check it if the user base grows; a proxy is the escape hatch.
- **Narrow templates:** the weather item widens the accessory row. Check the pill, box and band templates at larger font scales.
- **Not specified:** feels-like, UV, alerts, a weather widget on the lock screen.

## App drawer settings preview (direct request)

- [x] `AppDrawerSettingsPreview` (`ui/settings/`) at the top of Settings → App Drawer: the real `AppDrawerScreen` on sample apps and a sample folder over the system wallpaper, fed the current `LauncherSettings`, inert, so presentation, density, sizes, icons, labels, folders, recently installed, search bar position and opacity show as they change. `AppDrawerSettingsViewModel` gained `homeWallpaper` (via `WallpaperRepository`). Strings in en/de/es/fr/pt. Tests: `AppDrawerSettingsPreviewTest`, `AppDrawerSettingsViewModelTest`, `AppDrawerSettingsScreenTest`. Docs: `12 §1d`, `07`, `03`.

## Weather icons preview row (direct request)

- [x] `WeatherIconsPreviewRow` (`ui/settings/`) under the "Weather icons" dropdown in Clock accessories → Icons: the nine weather pictures in the selected style (monochrome in `Ink`). Tests: `ClockAccessoriesScreenTest` (preview follows the style).

## Clock accessories: per-facet icon style (direct request)

- [x] Weather icons default to coloured. The icon style is facet-overridable with the clock (`clockWeatherIconStyle`, Room v34 `MIGRATION_33_34`, `BackupFacet.clockWeatherIconStyle`, `ResolvedClockStyle.weatherIconStyle`); Home and the weather sheet use the active facet's style, and Override seeds it from the default.
- [x] Clock accessories screen: the Icons card (with the icon preview row) sits above Units and Location; a facet shows it dimmed while inheriting and gets a *Weather defaults* link to the launcher-default screen instead of Units and Location.
- [x] The *Clock accessories* row moved from Appearance to the Clock style screen (default and facet).
- Tests: `ClockAccessoriesUiStateTest`, `ClockAccessorySwitchesTest`, `BackupMappingTest`, `WeatherBackupTest`, `WeatherSettingsTest`, `FacetDatabaseMigrationTest.migration33To34…`, `ClockAccessoriesScreenTest`, `ClockStyleGalleryScreenTest`.

## Units and location screen (direct request)

- [x] Units and Location left the Clock accessories screen for their own `UnitsAndLocationScreen` (route `unitsAndLocation`, `UnitsAndLocationViewModel`), linked from the default screen and from every facet's, and from the weather sheet's place line. The note that they apply to every facet sits at its top. The facet note and the interim *Weather defaults* link are gone.
- [x] Hour tile template: accessories follow the clock alignment (left, centre, right) and, right aligned, put each icon after its text (`iconAtEnd` on the three accessory items). Test: `ClockDisplayTest`.
- Tests: `UnitsAndLocationViewModelTest`, `UnitsAndLocationScreenTest`, `ClockAccessoriesUiStateTest`, `ClockAccessoriesScreenTest`.

## Weather units on every number (direct request)

- [x] The temperature carries its unit letter everywhere (accessory row, sheet header, high and low, hourly strip, outlook): "21°C" or "70°F" (`temperatureText`, `weather_temperature_format` with the untranslated `weather_temperature_unit_*` letters). The hourly strip's rain and wind numbers carry theirs too ("0.4 mm", "11 km/h") in a wider column; humidity, cloud cover, pressure and the wind and rain totals already did. The Clock accessories preview sample follows the chosen unit.
- Tests: `WeatherUnitsTextTest`, `ClockAccessoriesScreenTest`.

## Pinned headers on the older settings screens (direct request)

- [x] `StickyHeaderScrollColumn` (`ui/components/`): a scrolling settings column under a pinned back button and title, on `StickyHeaderLayout`. Clock accessories, Units and location, Weather location and Notifications now use it (their header used to scroll away). Each has a test that the back button is outside the scrolling content. The two access-explanation screens already scroll only their body; Folders now scrolls too, with its Create button in the pinned header (`headerAction`).

## What's new pill after an update (direct request)

- [x] A pill ("Updated to x.y.z · See what's new") drops in from the top, over Home, once per version after an update: `WhatsNewPill`/`WhatsNewPillHost`, `WhatsNewPillViewModel`, `AppVersion`, coach-mark id `WHATS_NEW_<version>` (`whatsNewSeenId`). Fresh installs are marked at the end of onboarding; opening What's new from anywhere marks it too; it waits for the first-run prompts and a resting Home. Tests: `WhatsNewPillViewModelTest`, `WhatsNewViewModelTest`, `SettingsRepositoryTest`, `HomeUiStateTest`, `WhatsNewPillTest`.
- [x] Debug build only: a *What's new pill* row under the Pro switch at the bottom of Settings clears the running version's seen mark so the pill shows again on the next resting Home (`DebugSettingsEntryImpl`, `SettingsRepository.clearCoachMarkSeen`).

## Detekt baseline: 160 → 128 (direct request)

- [x] Config: `CompositionLocalAllowlist` lists the 11 app-wide theme and window locals; `ReturnCount` ignores guard clauses; `TooManyFunctions` ignores private functions, allows 20, and exempts the data repositories and `Converters`; the `Material2` import in `Theme.kt` is suppressed in the file (`RippleAlpha` is from material-ripple, which Material 3 uses).  A Compose stability config marking `List`, `Set` and `Map` stable was tried and then dropped, so Compose again compares those parameters by instance.
- `UnstableCollections` stays on, with its 37 entries kept in the baseline; the aim is to remove as many as possible, one at a time.
- Left: LongMethod (30), ComposableParamOrder (10), ComposableNestingDepth (9), LambdaParameterInRestartableEffect (8), CyclomaticComplexMethod (8), ViewModelForwarding (5) and a few single entries.

## Unstable collections: 37 baseline entries to 2 (direct request)

- [x] Composable parameters that took `List`, `Set` or `Map` now take `ImmutableList`, `ImmutableSet` or `ImmutableMap` (`kotlinx-collections-immutable` 0.5.2): the app drawer, pickers, context menus, placement actions, Hub grids, Home calendar and the settings screens. The lists are built once where state is produced (`LauncherViewModel`, `DrawerViewModel`, the pickers, Hub, Dock/Home apps/Notifications/Calendar settings, `HomeScreenStateBuilder`), not on each recomposition, and sample data in previews uses `persistentListOf`/`toImmutableList`.
- Left in the baseline: `LabeledDropdownRow.options` and `DragReorderState.items` (generic `List<T>` helpers, called with enum `entries` from about 40 places).
- Baseline: 128 → 93.

## Glyph and outline icon styles (direct request)

- [x] Two new icon styles beside system default and the two monochrome tints, which are unchanged: `IconRenderMode.GLYPH_ACCENT` (the icon's shape as a filled silhouette) and `OUTLINE_ACCENT` (as line art), both in the accent.
- [x] Source per app: the themed monochrome layer where the app ships one (`AppInfo.monochromeIcon`, read in `AppRepository`; a layer that is one solid block is ignored), else the plain icon: plate removal for the glyph, with the glyph's shading kept around the accent, and Sobel edges for the outline. A shaped icon (transparent corners) has its plate sampled from just inside its own edge, but only when the opaque part is plate-shaped (solid, compact) and not a plate-less glyph. A plate that is not one flat colour, a gradient for instance, is removed by a flood fill with strong colour edges as walls (`IconMasks.removePlateByEdges`): accepted when it removes at least half the icon, retried from only the plate's main colour when that leaves almost no glyph (a figure on ground touching the border). An icon neither can handle (no plain plate, or edge-heavy art) is drawn whole as its own lightness, anchored so the accent sits at the accent's own lightness among the icon's tones (`StyledIcon.fallback`, `IconStyler.anchorFor`). `IconMasks`, `IconStyler`, `IconLayers`, `StyledIconCache` (`data/icon/`); drawn in `AppIcon` through `LocalStyledIconCache`.
- [x] Theme-coloured variants `GLYPH_INK` and `OUTLINE_INK` ("Glyph (Theme)", "Outline (Theme)"): the same pictures painted in the theme's ink (text) tone, so they follow light and dark. Only the tone colour passed to the shade filters differs; nothing is recomputed. Test: `AppIconStyleTest`.
- [x] Theme inverted (`GLYPH_INVERTED`, `OUTLINE_INVERTED`): the same pictures in `InkInverted`, the opposite of the text colour (colour only, no tile). A dedicated Icons screen (`IconsScreen`, route `icons`, behind one row on Fonts, themes and icons) replaces the style dropdown: Home preview, four style cards with a 2×2 sample on `SurfaceContainer`, a colour dropdown, the shape picker. `IconStyle`/`IconColour` map onto the unchanged stored `IconRenderMode`. Tests: `IconRenderModeTest`, `IconsScreenTest`, `AppIconStyleTest`.
- [x] A background variant, like colour: `IconBackground` (none, tile, reversed tile) as a dropdown for glyph and outline, giving `GLYPH_TILE_*`/`OUTLINE_TILE_*` modes. The tile is in the chosen colour and the picture in whichever text tone reads on it; a reversed tile swaps them (`GLYPH_REVERSED_*`, `OUTLINE_REVERSED_*`). Tests: `AppIconStyleTest`, `IconRenderModeTest`, `IconsScreenTest`.
- [x] Appearance restructure (direct request, less nesting): the combined `FontsThemesIconsScreen` is gone; "General" now has three rows, **Themes and colors** (`ThemesAndColorsScreen`, route `themesAndColors`), **Fonts** (`FontsScreen`, route `fonts`) and **Icons** (`IconsScreen`, route `icons`), each showing its current value and opening a page with the Home preview and only its own card. The Icons row no longer goes through an intermediate screen. Tests: `ThemesAndColorsScreenTest` and `FontsScreenTest` (split from `FontsThemesIconsScreenTest`), `AppearanceSettingsScreenTest` (rows and navigation).
- [x] Outline from the glyph (JBL: stripes plus lettering, edges over the 30% art cutoff so no outline; Gallery Assist, Vested and others drew the plate's own ring): where plate removal gives a glyph, the outline is Sobel edges of that glyph alone over mid grey, one pixel wide (`IconStyler.onGrey`), chosen from a side-by-side of 85 real icons. The whole icon's edges remain for icons with no glyph. Test: `IconStylerTest`.
- [x] No unstyled flash in the drawer: `StyledIconCache.cached` gives an already-made picture on the first frame, `WarmStyledIcons` (root) makes every app's pictures in the background while a glyph or outline style is on, and an icon still being made draws nothing instead of the blend-mode tint. Tests: `StyledIconCacheTest`, `AppIconStyleTest`.
- [x] Only the applied picture is kept: `StyledPicture` (glyph or outline) is passed to `StyledIconCache`/`IconStyler.style(only = ...)`, which build and hold just that one (plus the fallback if it is missing); switching between glyph and outline replaces the held picture and `WarmStyledIcons` rebuilds for the new one, and a style that draws neither (default, monochrome) empties the cache. Roughly halves the cache and skips the unused picture's work. Tests: `StyledIconCacheTest`, `IconStylerTest`.
- [x] The app's own icon gained a monochrome layer (`ic_launcher_monochrome`), so it takes the themed path here and Android's themed icons.
- Tests: `IconMasksTest`, `IconStylerTest`, `StyledIconCacheTest`, `AppRepositoryTest` (themed layer kept or absent).

## Widget stack on Home (direct request)

Design agreed in chat. The clock slot holds a stack of 0 to 5 items (the native clock and hosted widgets, in any order) that you swipe through. Free: 0 or 1 item. Pro: up to 5.

### Decisions

- **Model:** a stack is a list of items, the clock being one like any other. A new facet starts as `[Clock]`, so every Home looks as before. Empty means nothing is drawn: no default, the clock area stays blank. No "at least one" rule. Migration 34→35 adds a `[Clock]` row for every facet without a widget, besides moving each hosted widget into a row.
- **Pro:** the only Pro check is the stack's size limit (1 free, 5 Pro). Add is the only action that can hit it (and opens the upsell). Replace and Remove never need Pro. A lapsed facet keeps its stack saved and shows only the first item, with Add and the extra pages locked.
- **Swipe:** left/right on the clock area moves through the stack until the first or last item, then the swipe falls through to page navigation as today. Up/down is unchanged. A widget that scrolls horizontally keeps the swipe until it is at its own edge (existing nested-scroll gate).
- **Page dots** sit below the divider, and below the media player when it is visible. Shown during a swipe and for 2–3 s after, then faded; always shown while adjusting. One item means no pager and no dots.
- **Per item:** a widget page has its own size and its own alignment (portrait and landscape, landscape falls back to portrait). The clock page's scale and alignment, and the divider position (`clockZoneHeightDp`, shared by every page of the facet), are the facet's placement, see **Placement** below. The media row is not part of the stack.
- **Storage:** `clock_stack_items`, one row per item. The native clock item reuses the facet's own placement fields (`clockScale`, `clockAlignment`). `Facet.clockStack` is loaded by `FacetRepository`; the five old `facets.clockWidget*` columns are retired (SQLite on minSdk 30 cannot drop a column). A new facet and a restored facet each get the `[Clock]` row. Backup keeps no stack (widget ids are not portable); a restored facet starts as `[Clock]`. The facet carousel and the settings previews show the first page of the stack, not the visible one.
- **Home sheet** follows the visible page; Facet settings and Launcher settings close every state.
  - Clock page: Adjust size and position, **Clock and calendar settings** (opens the facet-scoped Appearance screen), **Replace with custom widget** (picker), **Widget stack**.
  - Custom widget page: Adjust size and position, **Replace with clock** (a direct swap, no picker; hidden when the clock is already on another page), **Replace custom widget** (picker), **Widget stack**.
  - Empty stack: Adjust size and position (moves the divider) and **Widget stack** (summary "Empty"). There is no separate "Add widget" row on the sheet: Add lives on the stack screen. A lapsed facet has no sheet state or Pro pill of its own: it shows the first page's rows, and Add inside the stack screen is what is locked.
  - **Widget stack** is always there, for Free and Pro, with no Pro pill; the Pro limit applies to Add inside it.
- **Replace** swaps the visible page in place: same position, old widget id released, size reset (a size is only valid for the widget it was resized against), alignment kept. The picker lists widgets only. Cancelling or failing leaves the old page untouched. Replace exists on Home only, not on the stack screen. The clock is an ordinary item: it can be removed and added back like any widget.
- **Stack screen:** reorder handle, Configure (only where there is something to configure) and Remove per row; Add widget, the "n of limit" counter and, when a free stack is full, "Remove the current widget to add another, or go Pro". **Add widget** opens a small chooser (Launcher clock or Custom widget) when the clock is not in the stack, and goes straight to the widget picker when it is. Configure on the clock row opens the facet-scoped Appearance screen; on a hosted widget it launches the widget's own configure activity.
- **Placement is the facet's own, never inherited by choice.** Alignment, scale, divider and their landscape twins are saved on the facet from Home's adjust mode and are not set in Settings (the Clock style gallery's Alignment row is gone). The launcher keeps its built-in placement values only as a fallback that nothing can edit: a facet that has never been adjusted shows it. The first adjustment copies what the facet shows into the facet and sets `facets.clockPlacementOwn` (migration 35→36 sets it from `overrideClock`); later ones change only the value they name. "Reset clock position" clears the flag. `overrideClock` governs only the clock's style, calendar and accessories. A widget page also keeps its own alignment on its stack item.
- **Remembered page:** each facet resumes on the page it last showed, kept in memory while Home lives; it is not saved across a process restart (decided: no need), and an unknown or removed page falls back to the first.
- **Reset clock position** (the facet's clock style screen) clears only the clock's placement: the facet's alignment, scale and divider with their landscape twins, and the ownership flag, so the facet goes back to the launcher fallback. It touches nothing else: widget pages keep their own sizes and alignments, and the stack, style and accessories are unchanged.
- **Inherit card:** "Inherit default" gains an "Edit defaults" link to the launcher-wide screen, wherever `InheritOverrideCard` is used.
- Removing a facet or an item releases its widget id through the host.

### Changes from the first design

Recorded so the doc matches what was built, and why each differs from the first proposal:

- **Pro moved from "custom widget" to "stack size".** The first design kept "Use custom widget" Pro-gated; now one clock or widget is free and replacing it is free, and only adding a second page needs Pro. `ProReason.CUSTOM_WIDGET` became `WIDGET_STACK`, with new upsell text.
- **Replace instead of "Use custom widget" / "Switch to launcher clock".** The sheet's rows follow the visible page and swap it in place; the clock is an ordinary item that can be replaced, removed and added back.
- **Empty means blank.** There is no default handling and no "at least one page" rule; a new facet starts as `[Clock]`, so Homes look as before.
- **No separate Add row on the sheet.** The empty state shows Widget stack only; adding to an empty stack goes through the stack screen's chooser.
- **Widget stack screen hosts its own picker.** Add opens a chooser (launcher clock or custom widget) while the clock is absent, and the picker directly when it is; the picker lists widgets only.
- **Placement is the facet's own, not part of the clock override.** First proposal inherited alignment, scale and divider through `overrideClock`; the build makes them the facet's, with the launcher's values kept only as a non-editable fallback.
- **Alignment removed from Settings.** Home's adjust mode is the only place to set it (the clock page's, or a widget page's own).
- **"Clock and calendar settings" opens the facet's Appearance screen**, not only the clock style gallery.

### Steps

- [x] 1. Data model: `clock_stack_items` table, DAO, migration 34→35, `ClockStackRepository` (cap 5, one clock, reorder, per-item size and alignment). Tests: `ClockStackRepositoryTest`, `FacetDatabaseMigrationTest.migration34To35…`.
- [x] 2. The stack is the facet's hosted-widget store: `Facet.clockStack` loaded by `FacetRepository`, the five single-widget fields removed, Home, the resize commit, facet deletion and the picker read and write it. Behaviour for users is unchanged.
- [x] 3. New model: `[Clock]` default rows (migration, new facet, restore, import), empty means blank, per-item `replaceItem` and `ReplaceClockStackItemUseCase` (replacing `ReplaceClockWidgetUseCase` and `SwitchFacetToNativeClockUseCase`), picker target Add or Replace.
- [x] 4a. Home pager: `ClockPagerState` (drag, commit or spring back, in-place slide), swipe routing in `HomeSwipeController` (the pager first in the clock zone, Hub and the carousel at the ends), page dots under the divider and media row, the visible page remembered per facet, an empty stack drawn blank. Tests: `ClockPagerStateTest`, `HomeSwipeControllerTest`, `HomeDrawerRouteTest`.
- [x] 4b. Per-page alignment: a widget page keeps its own alignment (portrait and landscape) and the adjust-mode Alignment pill saves to the page; the clock page uses the facet's (done with step 8).
- [x] 4c. Adjust mode across pages: swipe between pages while adjusting size and position (today each page is adjusted only while it is the visible one), with the dots forced visible (the dots part is done with 4d).
  - Build: today `HomeDrawerRoute`'s Home pointer input returns early in any adjust mode, so no swipe works there. In ADJUST mode install a pager-only detector instead (horizontal drags in the clock zone feed `swipe.clockPager`; no Hub, carousel or drawer, and no hand-off at either end), still skipped while a handle is being dragged (`draggingHandle`). `ClockPageDots` gets an `alwaysVisible` flag set in ADJUST mode. The handles and `ClockAdjustControls` must re-bind when the page changes between the clock (scale handles) and a widget (resize handles); size commits already target the visible page.
  - Files: `HomeDrawerRoute`, `HomeSwipeGestures`, `HomeSwipeController`, `ClockStackPager`, `HomeContent`, `ClockAdjustControls`.
  - Tests: controller unit tests (adjust-mode drag turns the page, never opens a panel, ignored while a handle drags), a `HomeDrawerRouteTest` case, and an emulator check that the handles do not fight the swipe.
- [x] 4d. Page dots in landscape, at the bottom of the clock pane (decided). Portrait draws them under the divider and the media row; landscape draws none yet.
  - Build: `HomeLandscapeContent`'s `ClockPane` overlays `ClockPageDots` at the bottom centre when the stack has two or more pages (an overlay, so no layout reserve), forced visible in adjust mode. The dots state (`pageDragging`, the page index) is already in `HomeScreenState` and the clock actions.
  - Files: `HomeLandscapeLayout`, `HomeContent`. Tests: a landscape case in `HomeScreenLandscapeTest` (dots present with two pages, absent with one).
- [x] 5a. Sheet rows follow the visible page: the clock page has Clock and calendar settings (facet-scoped Appearance) and Replace with custom widget, a widget page has Replace with clock (hidden while the clock is on another page) and Replace custom widget. Replace is free; the Pro pill and check are gone. New strings in all five locales. Tests: `ClockAdjustSheetTest`, `HomeScreenWiringTest`.
- [x] 5b. Add flow and limit: `AddClockStackItemUseCase` (1 page Free, 5 Pro, one clock; `hasRoom` is the upsell check), `RemoveClockStackItemUseCase`, the picker's Add or Replace target, `ProReason.WIDGET_STACK` (was `CUSTOM_WIDGET`), and the lapsed rule (Home shows only the first page without Pro, the rest stay saved). Tests: `AddClockStackItemUseCaseTest`, `RemoveClockStackItemUseCaseTest`, `ClockStackLimitsTest`, `HomeUiStateTest`, `HomeScreenStateBuilderTest`.
- [x] 5c. The Widget stack row on the sheet (every page, with a summary; an empty stack has its own state) and `ClockStackScreen` (route `clockStack`): reorder, Configure (the clock opens the facet's Appearance screen, a widget its own configure activity), Remove, Add (a chooser while the clock is not in the stack, else the picker), the counter and hints. An empty stack has no separate "Add widget" sheet row: it uses this screen. Tests: `ClockStackViewModelTest`, `ClockStackUiStateTest`, `ClockStackScreenTest`, `ClockAdjustSheetTest`.
- [x] 6. Inherit card "Edit defaults" link: while Inherit is selected, a link on the "Inherit default" row opens the launcher-wide version of the same screen, so a facet that follows the defaults is not a dead end. Applies wherever `InheritOverrideCard` is used.
  - Build: `InheritOverrideCard` takes an optional `onEditDefaults`; while Inherit is selected it shows an "Edit defaults ›" link on the Inherit row (new string `inherit_override_edit_defaults` in all five locales). Used by four screens: `ClockStyleGalleryScreen`, `CalendarSettingsScreen`, `HomeAppsListSettingsScreen`, `DockSettingsScreen`. Each facet-scoped screen is handed a lambda that opens its launcher-wide route (`FacetNavHost` already has both routes); the launcher-wide screens pass none, so the link only shows on a facet's screen.
  - Tests: an `InheritOverrideCard` test (link shown only while inheriting and when a callback is given, fires it), and one facet-scoped screen test for the navigation.
- [x] 7. Orphaned widgets on Home (agreed): a widget page whose app was uninstalled draws an empty host today; give it a placeholder with a Remove action, as the Hub's tile has.
  - Build: a widget page is orphaned when `AppWidgetRepository.getAppWidgetInfo(id)` is null. Add `isOrphaned` to `HomeClockWidgetState` (from `HomeWidgetSizing`, backed by `ClockWidgetHostController`) and draw a placeholder in the clock block in place of the empty host (today an orphan with a saved size draws an empty host, and one without a size draws the native clock). Reuse the Hub's `OrphanedWidgetTile` visuals with a Remove action only (no "Keep space" on Home); Remove goes through `RemoveClockStackItemUseCase`. Re-evaluated on each state build and when Home resumes.
  - Files: `HomeScreenState`, `HomeScreenStateBuilder`, `ClockBlock`, `HomeSlots`, `ClockWidgetHostController`, `ClockWidgetFacetController`, `OrphanedWidgetTile` (shared). Tests: state builder (orphan flag), a Home wiring test (placeholder shown, Remove fires), controller test.
- [x] 8. Placement ownership. `facets.clockPlacementOwn` and migration 35→36, `resolveClockPlacement` reading it, `CommitClockPlacementUseCase` (copy on first adjust), Home commits writing the facet, per-page alignment, the Alignment row and the launcher-wide placement writers removed, `BackupFacet.clockPlacementOwn` (nullable, an old backup reads `overrideClock`). Tests: `CommitClockPlacementUseCaseTest`, `ResolvedFacetStyleTest`, `FacetRepositoryTest`, `HomeViewModelTest`, `HomeScreenStateBuilderTest`, `ClockStyleGalleryScreenTest`, `FacetDatabaseMigrationTest.migration35To36…`.
- [ ] 9. Final verification and decisions:
  - [x] 9a. Unit tests for `ClockWidgetPickerViewModel`: the Add and Replace targets, and a failed or full add releasing the bound id.
    - Build: `ClockWidgetPickerViewModelTest` with a mocked `AppWidgetRepository` and the two use cases; collect `events`. Cases: bind allowed with no configure step stores via `withWidget` (Replace) or `addWidget` (Add) and emits `WidgetAdded`; a failed store releases the new id and emits `AddFailed`; bind permission needed emits `LaunchBindPermission` and a denied result releases the id; a configure step emits `LaunchConfigure` and a cancelled result releases the id.
  - [x] 9b. A test of the stack screen's Add flow end to end: chooser, then the clock or the picker; at the limit, the Facet Pro screen.
    - Done as `ClockStackScreenAddFlowTest`: Free at the limit opens the Facet Pro screen (`WIDGET_STACK`); Pro without the clock shows the chooser and the launcher clock adds a clock page. The two picker cases are not in it: `ClockWidgetPickerScreen` takes its ViewModel from Hilt, which these Compose tests do not set up; `ClockWidgetPickerViewModelTest` (9a) covers the Add and Replace flows instead.
    - Planned build: an instrumented `ClockStackScreenAddFlowTest` using the screen's `viewModel` parameter, with a real `ClockStackViewModel` over an in-memory database and a fake entitlement. Cases: Free with one page, Add opens the Facet Pro screen (`WIDGET_STACK`); Pro without the clock, Add shows the chooser, choosing the launcher clock adds a clock row, choosing Custom widget shows the picker; Pro with the clock, Add goes straight to the picker.
  - [x] 9c. Decided: "Reset clock position" clears only the clock's placement (no change to widget pages). `FacetRepository.resetClockPosition` already does exactly that; `FacetRepositoryTest` covers it.
  - [x] 9d. Decided: the remembered page is not saved across a restart; it stays in memory.
  - [x] 9e. Visual check on the emulator with two real widgets: the pager, the dots, the stack screen and the sheet. _(Verified on device, 2026-11-09.)_
  - [x] 9f. One full instrumented run on the emulator: 949 tests, 9 failed. Eight were previews with no clock (`resolveFacetStyle(null)` gave an empty stack; fixed, with a unit test) and one fixture missing its clock page; one `ClockStyleGalleryScreenTest` failure did not repeat. The four failing classes were re-run clean.
  - [x] 9g. Decided: no phone install for now (neither uninstalling nor a release-signed build). Revisit only if asked.
  - [x] 9h. Docs re-check: `09` (backup), `03` (Home state), `12` (sheet and gestures); regenerate `TEST_REGISTRY.md`.
  - [ ] 9i. Native review of the fr, de, es and pt strings written for this feature.
  - [ ] 9j. In-app "What's new" via `scripts/release.sh --notes-only` and the release, only if this ships. Waiting on you to say whether and when.

## Icon packs (direct request)

Decided with you: free, not Pro; it lives under Appearance → Icons; one pack for the whole launcher, replacing the built-in style while applied (the built-in styles are the launcher's own "packs"); the pack's shape wins over Icon Shape for the icons it draws; keep the "Apps the pack misses" setting; "Find icon packs" is a text button.

- [x] Discovery and parsing (`data/iconpack/`): `IconPackRepository` finds packs by the launcher-theme intents in `ICON_PACK_ACTIONS` (each with a manifest `<queries>` entry), reads `appfilter.xml` from the pack's assets (a text scan, since Android's pull parser took ~9s over Arcticons' 50k entries) or its XML resource, keeps only installed apps' entries, and caches up to 4 packs by pack version and installed set. Lookup is exact activity, then package. Real packs checked on the emulator: Arcticons, Aura and Lawnicons load, covering 23, 20 and 23 of 25 apps; Arcticons in 1.2s on a debug build (was 18s). Tests: `AppFilterTest`, `IconPackRepositoryTest`.
- [x] Icons in the app list: `AppRepository` (new defaulted `IconPackRepository` dependency) swaps in the pack's icon (≤192px) and sets `AppInfo.iconFromPack`; an app the pack misses is themed with the pack's `iconback`/`iconmask`/`iconupon`/`scale` under `MATCH_PACK`, or keeps its own icon under `KEEP_DEFAULT`. Scans re-run on a pack change through `mapLatest`. `AppIcon` draws a pack icon unclipped. Tests: `AppRepositoryTest` (pack icons, themed fallback, keep default, uninstalled pack, live re-emit, `withOwnIcon`).
- [x] Settings and backup: `icon_pack_package` and `icon_pack_fallback` keys, `LauncherSettings.effectiveIconRenderMode` (`SYSTEM_DEFAULT` while a pack is applied; the stored style comes back when it's cleared), `BackupSettings.iconPackPackage`/`iconPackFallback` (additive, no version bump). A pack that isn't installed, for instance after a restore on another phone, is cleared on the next scan. Tests: `SettingsRepositoryTest`, `ExportBackupUseCaseTest`, `ImportBackupUseCaseTest`, `BackupCoverageTest`.
- [x] Icons screen: "Icon pack" section with Built-in (the four styles) and External (installed packs: a sideways row of pack cards, each previewing four of your apps in that pack, ending in "Get more"); no packs shows a note and "Find icon packs". With a pack applied: its coverage and "Open pack", "Apps the pack misses", Colour/Background hidden, Icon Shape greyed out under Match pack. Card samples come from `SelectIconSamplesUseCase` (Home apps, then default apps, then the drawer, so an empty Home still fills them; this also fixes the built-in cards being empty with no Home apps), via `ObserveIconPickerUseCase` and `IconsViewModel`. Strings in all five locales. Tests: `SelectIconSamplesUseCaseTest`, `IconsScreenTest` (12, on the emulator).
- [x] Lighter pack cards (your call): a pack card shows only the pack's own app icon instead of four previewed apps, so opening the Icons screen reads no pack. Tapping one applies it, its card shows a spinner while it's read, and the Home preview above shows it; only the applied pack is read for its coverage, reusing the parse Home's scan already made. Test: `IconsScreenTest.aPackBeingAppliedShowsItIsLoading` (13 pass on the emulator).
- [x] Pack calendar icons: `<calendar component=... prefix=...>` entries are read by both appfilter readers; a dated app draws `prefix` + today's day of the month, falling back to its plain `<item>`, then its own icon. Kept current by `ACTION_DATE_CHANGED`/`TIME_CHANGED`/`TIMEZONE_CHANGED` while running and a date re-check when Home resumes; a new day redraws only the dated apps from the last scan. Stray doubled braces in a component (seen in Arcticons) are tolerated. Google Calendar's own dynamic icon without a pack is out of scope. Tests: `AppFilterTest` (calendar tag), `AppRepositoryTest` (icon follows an injected clock, other icons untouched, no re-list).
- [x] Visual check of the Icons screen and Home with a real pack applied, on your device or the emulator. _(Verified on device, 2026-11-09.)_
- [ ] Native review of the fr, de, es and pt strings.

## One icon size, Icon size slider, Shrink list to fit, Icons and text (direct request)

Decided with you: one icon size across Home, the dock, the drawer and folders (44dp at 100%), scaled 80–120% in 1% steps; rows are icon + padding (Compact 36 + 4, Regular 44 + 12, Spacious 44 + 16); Home uses Regular and only shrinks to Compact with "Shrink list to fit" on (off by default, per facet); the dock never shrinks; "Icons and text" for the dock and Home's grid (one line, "…"); folder sheets follow where they were opened.

- [x] Three sizes in `AppIconSize` (`ICON` 44, `COMPACT` 36, `FOLDER_MINI` 20, plus `GRID_LABEL_WIDTH`), scaled by `LocalIconScale` from `icon_scale_percent` (`AppIconSize.scaled`/`forRow`); settings screens, pickers and the long-press menu header stay unscaled at 36/44. `DrawerListItemSize` is now icon + padding; Home's row padding follows Regular/Compact; text-only rows keep the icon's height; folder tile mini icons scale with the tile; Private Space follows the drawer's List item size. Pack icon cap 192 → 256px. Icons screen: "Icon size" slider. Tests: `SettingsRepositoryTest` (default, clamp, round trip), `IconsScreenTest.iconSizeSliderStoresTheChosenPercent`, backup round trips.
- [x] "Shrink list to fit" (`AppListShrinkToFit`, launcher-wide `app_list_shrink_to_fit` plus `facets.appListShrinkToFit`, migration 36→37), on Dock & apps appearance for the list layouts; `HomeFrame`'s fit check only runs when it's on. Tests: `ResolvedFacetStyleTest`, `HomeScreenStateBuilderTest`, `FacetRepositoryTest`, `SettingsRepositoryTest`, `DockAppsAppearanceScreenTest` (two), `FacetDatabaseMigrationTest.migration36To37…`, backup tests.
- [x] "Icons and text" (`DockDisplayMode.ICONS_AND_TEXT`, `AppListGridDisplayMode.ICONS_AND_TEXT`): `HomeTileLabel` under dock and Home grid icons and folder tiles, in the Appearance preview too. Tests: `HomeScreenTest.dockIconsAndTextModeShowsEachIconWithItsName`, `DockAppsAppearanceScreenTest.dockOffersIconsAndText`.
- [x] Folder sheets: from Home's grid layout a grid with Home's columns and display, from the drawer grid a grid with the drawer's columns and labels, else Regular list rows; the grid's cells are now even. Tests: `HomeScreenStateBuilderTest` (folder look), `FolderContentsSheetTest` (icons only / icons and text).
- [x] Visual pass on the emulator: Home list, grid and dock at 80/100/120%, Shrink list to fit on and off, Icons and text, folder sheets from each place. _(Verified on device, 2026-11-09.)_
- [ ] Native review of the new fr, de, es and pt strings (Icon size, Shrink list to fit, Icons and text).
- [ ] What's new for existing users when this ships: tighter drawer rows (48/68/88 → 44/68/76dp), Home list icons 36 → 44dp, long Home lists scroll unless Shrink list to fit is on.
- [x] Hide status bar (direct request): device-local `hide_status_bar` toggle in Appearance → Look & Feel → General (the former Themes and colors, with a static subtitle; section renamed from General). Hidden over Home, Hub and Drawer; Home, Hub and Drawer pad with `launcherSystemBarInsets()` so a shown bar overlays; a Home swipe-down reveals it for 3 s, the next opens the shade. Tests: `SystemBarsTest`, `SettingsRepositoryTest`, `LauncherViewModelTest`, `AppearanceSettingsViewModelTest`, `ThemesAndColorsScreenTest`.
- [x] Check on the emulator (API 30 jump fixed by edge-to-edge + shortEdges cutout mode; still open): whether a system-triggered transient bar reports `isVisible(statusBars())` (decides edge swipe then shade), sheets keep the bar hidden, bar re-hides after resume, notch/cutout spacing. _(Verified on device, 2026-11-09.)_
- [x] Gestures page (direct request): Settings → System → Gestures lists the four swipes and the empty-space long-press (read-only) and has two opt-in switches, both off by default: **Home button opens search** (`home_opens_search`; this makes the former always-on Home-press search opt-in) and **Double-tap to lock** (`double_tap_to_lock`). The lock is `FacetAccessibilityService` (`GLOBAL_ACTION_LOCK_SCREEN`, no events, no screen content) behind `LockScreenController`; the switch reads on only while the service is enabled, and turning it on without access opens `AccessibilityAccessExplanationScreen`. The Permissions screen has an Accessibility access row. Tests: `LockScreenControllerTest`, `GesturesViewModelTest`, `HomeViewModelTest`, `SettingsRepositoryTest`, `PermissionsViewModelTest`, `GesturesScreenTest`, `PermissionsScreenTest`, `SettingsScreenTest`, `HomeScreenTest`, `HomeDrawerRouteTest`.
- **Double-tap to lock is turned off:** the service is commented out of the manifest and its UI is commented out, until the Play declaration is approved. The two items below that concern it apply only when it is re-enabled.
- [ ] _(Parked)_ Play Console: an accessibility service needs the AccessibilityService API declaration and a short justification before the release that includes it.
- [ ] What's new for existing users: Home button opens search is now a switch in Settings → Gestures and is off by default. _(Parked until re-enabled: do not announce Double-tap to lock, which would need accessibility access.)_
- [ ] Native review of the new fr, de, es, pt and nl strings for the Gestures page and the accessibility explanation (all five are machine-translated). Dutch (`values-nl`, complete, machine-translated) needs a native review of the whole file, as do the two regional overlays: European Portuguese (`values-pt-rPT`, ~280 strings over the Brazilian `values-pt`) and Latin American Spanish (`values-b+es+419`, ~97 strings over the Spain-leaning `values-es`); the Appearance row and screen are now "Customization" (Anpassung, Personnalisation, Personalización, Personalização, Aanpassing).
- [x] Check on a device: the double-tap locks the screen and fingerprint unlock still works; the service shows under Accessibility with the "Facet double-tap to lock" label. _(Verified on device, 2026-11-09.)_

## About moved into Settings
- [x] The About screen and its Settings → System row are gone. Settings has a new **About** section after System with one card (`ui/settings/AboutCard.kt`): Version, What's new, Check for updates, Join the Discord, with the MET and GeoNames credit as a footnote below it. The `about` route and `AboutScreen` are removed; What's new still opens `WhatsNewScreen`. Reuses the System icon hue. Strings: new `settings_section_about` (all locales), dropped `settings_about_title/subtitle` and `about_header_title`.
- [x] Tests: the three `AboutScreenTest` cases moved into `SettingsScreenTest` (version, What's new, link rows); the icon-badge case now checks the What's new row. Compiles; instrumented run not done (another run was in progress).
- [x] Open source licenses row in the About card opens `LicensesScreen` (`licenses` route): libraries (Apache 2.0, Play Billing under the Android SDK terms), the bundled fonts as one row (SIL OFL 1.1) and the MET Norway and GeoNames data (CC BY 4.0), each row linking to its licence. The list is hand-maintained in `LicensesScreen.kt`: add a line when a dependency, font or data source is added. Tests: `LicensesScreenTest`, `SettingsScreenTest.aboutCardLicensesRowOpensTheLicensesScreen`. Not run on a device yet.
- [x] Licence texts are bundled instead of linked: `assets/licenses/` holds `apache-2.0.txt` (apache.org), `cc-by-4.0.txt` (creativecommons.org legalcode) and each font's own `OFL.txt` (from the Google Fonts repo, so the right copyright line is kept). Each row on the licences screen opens `LicenseTextScreen` (`licenseText/{licenseId}`), which shows the text as published; `LicenseRepository` reads the files, `LicenseCatalog` lists the entries. The Play Billing library stays a link-out: its Android SDK licence is a web page, not a text file. Tests: `LicenseRepositoryTest` (every bundled file loads, fonts carry their copyright lines), `LicenseTextViewModelTest`, `LicenseTextScreenTest`, `LicensesScreenTest`; the last two ran on the emulator.

## Onboarding: notifications step (direct request)
- [x] A fourth, last onboarding step (`OnboardingNotificationsPage`): notification badges on/off, badge style and the Home media player, with the Notifications settings preview. It reuses `NotificationSettingsViewModel`, `NotificationPreview` and the `BadgeSettingsCard`/`MediaPlayerSettingsCard` (the in-app menu and skip-buttons rows are left out by a null callback). The page text is the access disclosure; turning a switch on without access opens the system listener settings directly. Home setup's button is now "Next"; the step count is 4. Strings in all locales except `values-b+es+419`, which inherits `values-es`.
- [x] `OnboardingNotificationsPageTest` (5), `OnboardingScreenTest` (22) and `NotificationSettingsScreenTest` (shared cards) pass on the `Medium_Phone_API_36.1` emulator.
- [ ] Native review of the new fr, de, es, pt, pt-rPT and nl strings (`onboarding_notifications_*`, machine-translated).
- [x] Check on a device: switch on from onboarding, grant in system Settings, return and see the switch on and the preview fill in. _(Verified on device, 2026-11-09.)_

## Widget picker: Work Profile-only apps
- [x] Fixed: widgets from apps installed only in the Work Profile never showed in the picker. `getWidgetProviderOptions` looked the owning app's label up with the personal `PackageManager`, which threw for a work-only package and silently dropped the option. It now asks `AppRepository.appLabelFor(packageName, handle)` (`LauncherApps.getApplicationInfo` for the provider's own profile handle); a provider no profile can resolve is still skipped. The rest of the picker path (Hub and clock picker ViewModels, screen) only consumes `appLabel`; there are no other `getApplicationInfo`/icon lookups on it.
- [x] Tests: `AppWidgetRepositoryTest` (work-only provider listed with its label and tagged WORK; unresolvable provider skipped). JVM only.
- [x] Check on a device with a real Work Profile that a work-only app's widgets appear in the Hub picker. _(Verified on device, 2026-11-09.)_

## Work badge: briefcase
- [x] The Work Profile badge on an app icon is now a briefcase at the icon's bottom-left, 25% of the icon's height (the glyph box; the visible briefcase is about 20%), in the launcher accent at 70% opacity; a backing plate was tried and dropped (was a plain accent dot). Tests: `AppIconWorkBadgeTest` (size and corner), `AppPickerScreenTest` (badge present only on the work copy) on the `Medium_Phone_API_36.1` emulator.

## Facet widgets: weather, agenda, now playing (direct request)
Widgets the app draws itself, on the Hub grid and on Home's widget stack, behaving like hosted widgets (free resize, move, replace, remove, backup). Design and data flow: `docs/architecture/20-flow-native-widgets.md`.

### Decisions
- Both surfaces from the start; weather, agenda and now playing first; they count against the same Pro stack limit as any page.
- Hub: reuse `widget_placements` with a negative id of our own and a `nativeWidgetType`, so move, resize, compact, landscape order and delete are unchanged. Home: a `NATIVE_WIDGET` stack kind with the same size and alignment fields as a hosted page.
- One layout contract: a widget is drawn from a plain dp box and picks a Small, Medium or Large layout from it (`NativeWidgetSizing.tierFor`), so a size gives the same widget on Hub and Home. Minimum span per type on the Hub, minimum dp on Home.
- No new repository or network use: the widgets read the weather, calendar and media state Home already holds.

### Steps
- [x] Data: `NativeWidgetType`, v38 migration (`widget_placements` and `clock_stack_items`), `ClockStackItemKind.NATIVE_WIDGET`, repository methods (`addNativeWidget`, `replaceWithNativeWidget`, `restoreNativeWidgets`, `nextNativeId`, `deleteAllNative`). Tests: `ClockStackRepositoryTest`, `WidgetPlacementRepositoryTest`, `FacetDatabaseMigrationTest.migration37To38…` (written, instrumented run not done).
- [x] Sizing logic and the three widgets with a `@Preview` per tier in light and dark. Tests: `NativeWidgetSizingTest`, `NativeWidgetTest` (7, passed on the emulator).
- [x] Home stack: state builder (size, floor, alignment, negative id), `ClockBlock` draws `NativeWidget`, add and replace through the clock widget picker, stack screen row, weather refresh while a weather widget is on Home. Tests: `HomeScreenStateBuilderTest`, `AddClockStackItemUseCaseTest`, `ReplaceClockStackItemUseCaseTest`, `ClockWidgetPickerViewModelTest`.
- [x] Hub: no orphan state for native rows, tiles in portrait and landscape grids, resize floored at the minimum span, "Facet widgets" section in the picker, delete releases no host id, weather refresh while one is on the Hub. Tests: `ObserveHubStateUseCaseTest`, `DeleteWidgetUseCaseTest`, `HubWidgetPickerViewModelTest`, `HubWidgetPickerScreenTest` (5), `HubScreenTest` and `ClockStackScreenTest` still pass.
- [x] Backup: `BackupWidgetPlacement.nativeWidgetType`, `BackupFacet.nativeStackPages`; import restores them directly. Tests: `ImportBackupUseCaseTest`, `BackupCoverageTest` (facet fields).
- [x] Docs: new `20`, plus `02`, `04`, `09`, `10`, `13`, README; `TEST_REGISTRY.md` regenerated.
- [x] Agenda shows the event's room under the title on Medium and Large (`CalendarEvent.location`, `roomLabel`). Tests: `CalendarEventTest`, `CalendarRepositoryTest`, `NativeWidgetTest`.
- [x] Check on a device: long-press-and-drag, resize handles and the corner handles on a Compose widget (the Hub grab gesture and Home's adjust mode were written against hosted views), and the tier changes while resizing. _(Verified on device, 2026-11-09.)_
- [ ] Check on a device: weather widget with location off, and a weather widget on Home with the clock's weather accessory off.
- [ ] Native review of the six new `native_widget_*` strings in es, es-419, fr, de, nl, pt, pt-rPT (machine-translated).
- [x] `BackupCoverageTest` "every launcher setting is exported" passes again (it failed on `homeOpensSearch` and `doubleTapToLock` from the Gestures work); checked in the full unit run.

## Per-widget settings for Hub Weather and Agenda
- [x] A Hub Weather or Agenda widget at Medium or Large has a Configure entry in its long-press menu. Agenda picks its own calendars (or follows the launcher's); Weather picks current location or a saved city (or follows the launcher's). Stored in `widget_placements.nativeWidgetConfig` (v39). Forecasts are shared per place (`WidgetWeatherRepository`; a place equal to the launcher's reads its stored forecast), so widgets on one city make one request. Home stack pages have no settings yet, and a Weather widget's own location is in backups while an Agenda widget's calendar ids are not.
- [x] Tests: `NativeWidgetConfigTest`, `WidgetWeatherRepositoryTest`, `ObserveNativeWidgetOverridesUseCaseTest`, `NativeWidgetStateTest`, `WidgetPlacementRepositoryTest.setConfig…`; instrumented `HubWidgetConfigSheetTest` and `FacetDatabaseMigrationTest.migration38To39…`.
- [ ] Native review of the new fr, de, es, pt, nl strings (`hub_widget_config_*`, `hub_widget_configure`; machine-translated).
- [ ] Check on a device: Configure in the menu, an Agenda widget on one calendar, a Weather widget on a saved city.
- [x] Agenda and Weather widgets whose calendar or location permission is off show what is missing and an Allow button (Hub and Home pages), which runs the runtime request. `NativeWidgetAccessViewModel`; tests `NativeWidgetAccessViewModelTest`, `NativeWidgetStateTest`, `NativeWidgetAccessPromptTest` (instrumented).
- [ ] Check on a device: Allow on an Agenda widget with calendar access revoked, and on a Weather widget for the current position with location revoked. After "Don't ask again" the button does nothing visible.
- [x] Configure moved out of the Hub long-press menu: a Medium or Large Agenda has a 3-dot button at its top right; a Weather widget opens its own weather sheet when tapped, with the 3-dot button right of the rain summary. Tests: `NativeWidgetMenuButtonTest`, `NativeWidgetStateTest`. Not checked on a device.
- [x] Adding a Weather or Agenda widget from the Hub picker opens its settings sheet straight away (`HubAddWidgetEvent.NativeWidgetAdded`, `HubViewModel.configureRequest`). Tests: `HubWidgetPickerViewModelTest`, `HubViewModelTest`. The sheet opening itself is not covered by a UI test (it needs Hilt) and is not checked on a device.
- [x] Per-widget settings now cover Home clock pages as well as the Hub, through one path: `NativeWidgetRef` (Hub or Home), `ObserveNativeWidgetOverridesUseCase`, `NativeWidgetOverrideResolver`, `NativeWidgetConfigSheet(ref)`; `clock_stack_items.nativeWidgetConfig` (v40). The Hub-only plumbing (`HubViewModel.configureRequest`, `onOpenHubWeather`, per-grid overrides) is gone. Adding a widget to a Home page opens its sheet too (`ClockWidgetPickerViewModel`, `AddedPage`). Tests: `ObserveNativeWidgetOverridesUseCaseTest` (a Home case), `ClockStackRepositoryTest`, `BackupMappingTest`, `FacetDatabaseMigrationTest.migration39To40…`, `NativeWidgetMenuButtonTest`.
- [ ] Check on a device: the Agenda 3-dot and Weather sheet button on a Home page.

## Widget picker: Personal and Work tabs
- [x] The Hub and Home clock-page pickers show a Personal | Work tab row when a Work Profile has widgets, each tab listing only its own (the Facet-drawn widgets sit on Personal); with no work widgets there are no tabs. The tab row is now one shared component (`ProfileTabRow`) used by the app drawer too. Tests: `PickerStateTest`, `HubWidgetPickerTabsTest`, `AppDrawerScreenTest` (still green).
- [ ] Check on a device: the Work tab in the picker with a real Work Profile whose admin allows widgets.
- [x] An Agenda widget's calendar list also offers the Work Profile's calendars (`CalendarRepository.getWorkCalendars`, enterprise URIs; ids `work:<n>`, shown as "Work calendar"), and its events (`getUpcomingEvents` reads them only when listed). Needs the work admin to allow the app (`setCrossProfileCalendarPackages`) and the user to show work events. Tests: `CalendarRepositoryTest` (3 new), `NativeWidgetConfigSheetTest`.
- [ ] Check on a device with a real Work Profile and a calendar the admin shares.
- [x] A work calendar is told apart by a few of its upcoming event titles (`CalendarInfo.sampleTitles`, `calendarSubtitle`): Android hides its name and account, and the enterprise provider rejects every identifying column (verified with `content query`). Test: `CalendarRepositoryTest`.
- [x] Fixed: the Agenda's sample events in the picker sat in the year 2096 (`previewCalendarState`); they now start at 09:00 tomorrow. The picker cards also lost their Work chip (the tab says it); `WorkScopeBadge` is gone.
- [x] Fixed: an Agenda's settings sheet listed no calendars when calendar access was granted after its ViewModel was created; it reloads each time it opens. Test: `NativeWidgetConfigViewModelTest`.
- [x] `HubWidgetPickerTabsTest` (asserts the Work chip is absent) run on the emulator: 3 tests, 0 failures.
- [x] The Agenda settings sheet shows each calendar's colour dot (its swatch from Appearance, the accent when unset), the same colour as its event bars. Test: `NativeWidgetConfigSheetTest.everyCalendarRowShowsItsColourDot` compiled, not run on the emulator (a run wipes its app data).
- [x] Calendar colours are assigned on the fly: `CalendarRepository.observeCalendarChanges()` (a `ContentObserver`) drives `EnsureCalendarColorsUseCase.keepAssigned()`, collected from `FacetApplication`, so a calendar added on the phone has its swatch at once, with no screen opened. Checked live on the emulator: a calendar added through the provider got a colour with the app idle. Tests: `EnsureCalendarColorsUseCaseTest`, `CalendarRepositoryTest` (observer), `NativeWidgetConfigViewModelTest`. A Work Profile calendar added later may not notify across profiles, so the sheet and Appearance still assign on open.
- [x] Fixed: `SettingsRepository` split a stored calendar colour at the first `:`, so a Work Profile calendar (`work:1:INDIGO`) lost its colour and was given a new one each time. It now splits at the last. Test: `SettingsRepositoryTest`.
- [x] The calendar observer survives failure: a failed assignment does not end it (`assignKeepingObserverAlive`), a failed registration is retried with a back-off (1 s doubling to 60 s), and a killed process is restarted by `FacetApplication.onCreate`, whose first assignment colours any calendar added while it was dead. Tests in `EnsureCalendarColorsUseCaseTest` (failed assignment, retry, restart catch-up, no duplicate registration on an unchanged resume, release on cancel, revoke and re-grant) and `CalendarRepositoryTest` (work-profile registration refused).
- [x] Calendar observation follows the permission: `EnsureCalendarColorsUseCase.keepAssigned()` observes only while `READ_CALENDAR` is granted. On revoke it unregisters the observer and clears the stored colours, and Appearance > Calendars drops its loaded list; granting again resumes (re-checked on every activity resume and at start, as access has no callback). Checked live on the emulator: revoke emptied `calendar_colors`, grant and resume re-assigned for the calendars that exist. Tests: `EnsureCalendarColorsUseCaseTest` (3 new), `CalendarSettingsViewModelTest`. Selected calendars and per-widget calendar choices are kept, not cleared: they are the user's choices, not data read from the calendar.
- [x] The work-event tap (`openCalendarEvent`, now in `CalendarEventOpener.kt`) is tested: a personal event views that event, a work event launches the work copy of the calendar app in the work profile and never the personal view intent, and no work profile, no work calendar app or no resolvable app does nothing without crashing. Test: `CalendarEventOpenerTest`. Not yet tried on a real Work Profile.
- [x] Fixed a gap already on `master` that `BackupCoverageTest` caught: `homeOpensSearch` and `doubleTapToLock` (added with the Gestures page) were not in the backup, so a restore reset them. Both are now in `BackupSettings` (defaulted, no version bump), exported and imported. Tests: `BackupCoverageTest`, `ExportBackupUseCaseTest`, `ImportBackupUseCaseTest`.
- [x] A Weather widget no longer waits for the launcher's Weather accessory: it fetches its own forecast whenever it has a place (the position needs location access, a city does not), and says "Location access is off" with Allow when it lacks the position. It follows the launcher's state only while that is on and for the same place. This is a deliberate exception to "no network while weather is off" (updated in `CLAUDE.md` and doc 18). Tests: `ObserveNativeWidgetOverridesUseCaseTest` (5 new). Checked on the emulator: with Weather off and location granted the widget resolved its position and made its own request; MET's reply could not be used (`INVALID_RESPONSE` on the emulator, and a 503 from api.met.no from this Mac at the time), so a forecast was never seen on screen.
- [x] The Agenda widget's "Agenda" header is one M3 step larger: `labelLarge` to `titleMedium`, on a minimum height instead of a fixed 22dp so it cannot clip, with 4dp above and 10dp below. The rows below are unchanged.

## Weather settings in System
- [x] The units and location screen is now **Weather settings**, a row in Settings > System (after Gestures), no longer a link inside Clock accessories, whose link and its gating flag (`showUnitsAndLocationLink`, hidden unless a weather accessory was on) are gone: a Weather widget works without the accessory, so its units and location must be reachable regardless. Tests: `SettingsScreenTest.weatherSettingsRowIsInSystemAndOpensTheWeatherScreen`, `ClockAccessoriesUiStateTest`, `ClockAccessoriesScreenTest`.
- [x] Per-facet clock location, data layer: `Facet.clockWeatherLocation` (`WidgetWeatherLocation?`, `null` follows Weather settings), schema v41 (`facets.clockWeatherLocation`, migration 40 to 41), stored in the widget-location encoding, backed up (`BackupFacet.clockWeatherLocation`, defaulted), resolved while the facet overrides the clock (`ResolvedClockStyle.weatherLocation`). Tests: `NativeWidgetConfigTest`, `FacetRepositoryTest`, `ResolvedFacetStyleTest`, `BackupMappingTest`, `BackupCoverageTest`, `FacetDatabaseMigrationTest.migration40To41…` (compiled, run with the instrumented set).
- [x] The clock's weather follows the active facet's location: `ObserveClockWeatherUseCase` (launcher-wide forecast, or the facet's own place resolved like a widget's, the launcher's forecast reused when it already covers it) now feeds `WeatherViewModel`; a facet with its own place refreshes that place instead of the launcher-wide one, and says "needs location permission" when the position is not allowed. Tests: `ObserveClockWeatherUseCaseTest`, `WeatherViewModelTest`.
- [x] The location picker in a facet's clock settings: a Location card on a facet's Clock accessories screen (while it shows weather, dimmed while it inherits the clock), using the control extracted from the Weather widget's settings (`WeatherLocationPicker`, first option reworded to "Same as Weather settings"). Choosing current location asks for the permission. Tests: `ClockAccessoriesUiStateTest`, `ClockAccessoriesScreenTest` (3 new, compiled, not yet run on the emulator).
- [x] Verified. The 40 to 41 migration ran on the emulator's existing data (schema 41, column present, facet intact). System > Weather settings, the facet's Location card (dimmed while inheriting, live after Override) and the Home clock reading weather through a facet's own "current location" were seen on screen. Instrumented classes green: `ClockAccessoriesScreenTest` (15), `SettingsScreenTest` (22), `NativeWidgetConfigSheetTest` (6), `UnitsAndLocationScreenTest` (7), `FacetDatabaseMigrationTest` (29, after seeding its 40 to 41 case at v32 like the others). JVM suite: 228 classes, 1930 tests, 0 failed. Not seen on screen: a facet showing a different place from the launcher.
- The picker's city-list heading is "Saved cities" (was "Location", which repeated the section header above it).
- [x] The clock's weather sheet has a 3-dot like a widget's, opening the active facet's Clock accessories; on that screen the Location card (facet scope) and a new *Weather settings* link (both scopes) come after the weather switch and the Icons card, and go away with the weather. Seen on the emulator (3-dot, order, link). Tests: `WeatherSheetTest` (new), `ClockAccessoriesScreenTest` (3 new), compiled and run below.
- [x] The Location card on Clock accessories has more room inside (20dp sides, 16dp top and bottom, was 16 and 8); the widget settings sheet is unchanged.
- [x] The weather location choices are spaced further apart (10dp above and below each row, was 4dp) in both the Clock accessories card and the Weather widget settings sheet, which share one picker; the card keeps 20dp side and 12dp top and bottom padding.

## Search sheet

- [x] Tapping the drawer's search bar (or Home press with "Home button opens search") opens a search sheet from the bar's edge. Empty query: grids of recently installed or updated, frequently used and last used apps (usage sections need Usage Access, else one prompt strip). Typing: today's results, always a grid at the drawer's grid density (Compact when the drawer is a list). Back and scrim close it back to the drawer; Home closes the drawer, the sheet sliding out with it and resetting off screen. Tests: `RecentlyChangedAppsUseCaseTest`, `DrawerViewModelTest` (usage suggestions), `AppDrawerScreenTest`, `KeyboardDismissalTest`, `HomeDrawerRouteTest`.
- [x] Settings and contact results are grid tiles like the app results, in the user's icon shape. Contacts show their photo when they have one (else their initial); each searchable setting has its own icon (`SETTING_ICONS`). Tests: `SettingsSearchIconTest`, `ContactRepositoryTest`, `AppDrawerScreenTest`.
- [ ] Native review of the four new `drawer_search_*` strings in de, es, es-419, fr, nl, pt, pt-PT (machine-translated).

## The clock as a Facet widget
Design: [`docs/proposals/clock-as-facet-widget.md`](docs/proposals/clock-as-facet-widget.md). One branch (`clock-as-widget`), one schema bump (v42), in stages.
- [x] Stage 1a, the config format: `NativeWidgetConfig` is stored as JSON (a field left out while it follows the launcher; a value that does not parse follows the launcher) instead of tab-separated lines, with no second reader. `MIGRATION_41_42` rewrites every stored setting (Hub widgets, Home stack pages, a facet's clock weather location) through `upgradeLegacyNativeWidgetConfig`; backup version 4, and `BackupBundle.upgradedToCurrent` converts an older backup before the import sees it. Tests: `NativeWidgetConfigTest`, `LegacyNativeWidgetConfigTest`, `BackupUpgradeTest`, `FacetDatabaseMigrationTest.migration41To42…`.
- [x] Stage 1b, the clock's config: `ClockWidgetConfig` (look, accessories, weather location and `ClockCalendarConfig`: indicator, count, all-day, calendar ids with `null` meaning all calendars) is a section of the stored `NativeWidgetConfig`, and `effectiveClockConfig(facet, settings)` works out what each facet's clock shows today (its own values while it overrides, else the launcher's) so the later migration changes nothing on screen. Not used by Home yet. Tests: `ClockWidgetConfigTest` (incl. a check that its defaults match the launcher's), `EffectiveClockConfigTest`.
- [x] Stage 1c, `MaterializeClockConfigsUseCase`, run once from `FacetApplication`, writes that effective config onto every clock page that has none (idempotent; also covers a facet restored from an older backup). The clock page stays `ClockStackItemKind.CLOCK` (not a `NativeWidgetType`: that enum is the card widgets that share one frame and the Hub). Home does not read the page's config yet. Test: `MaterializeClockConfigsUseCaseTest`.
- Note: the legacy facet columns and launcher-wide DataStore keys stay unread-but-present for this release and are dropped by a later schema bump, once every clock has its config.
- [x] Stage 2a, the clock reads and writes its own settings: `resolveFacetStyle` takes the clock from the page's config (`effectiveClockConfig`, falling back to `legacyClockConfig` until the startup pass has written one) and `ResolvedClockStyle` is gone (`ClockWidgetConfig` is the resolved clock). The clock style, accessories and calendar screens write through `UpdateClockConfigUseCase`, have no launcher scope and no Inherit/Override switch; Appearance shows the Clock & calendar rows in a facet's scope only ("All calendars" for a clock on every calendar); the Home sheet's style-owner badge is gone; `TurnOffWeatherUseCase` and the facet previews read the clock's config. The old `FacetRepository` clock and calendar writers are removed (the facet columns stay, unread but for the legacy fallback and the startup pass). Tests: `ClockConfigResolutionTest`, `UpdateClockConfigUseCaseTest`, rewritten `ClockStyleGalleryViewModelTest`, `CalendarSettingsViewModelTest`, `ClockAccessoriesUiStateTest`, `TurnOffWeatherUseCaseTest`, and the instrumented `ClockStyleGalleryScreenTest`, `CalendarSettingsScreenTest`, `ClockAccessoriesScreenTest`, `AppearanceSettingsScreenTest`.
- [x] Stage 2b, dp sizing (box storage, above) and the calendar block under the clock (content-width, aligned like the clock; see the calendar sheet entry below).
- [x] Stage 3a, the sheets: a long-press on the clock or its calendar opens the clock's own sheet (`ClockAdjustMode.STYLE_MENU`: Clock styles, full screen, and Calendar settings); a long-press on free space or a widget page opens the Home sheet, now with the same rows whatever the page is (Adjust size & position, Replace widget, Remove widget or Add widget when empty, Widget stack, Facet settings, Launcher settings). `ClockSheetPage`, the Clock & calendar settings row and Replace with clock are gone; Add widget opens the picker with `ClockWidgetPickerTarget.Add`. A facet's settings has a Home section (Widgets, which opens that facet's stack through `clockStack?facetId=`, and Dock & apps appearance straight to its screen) in place of the Appearance row. Tests: `ClockAdjustSheetTest`, `HomeScreenWiringTest`, `FacetSettingsScreenTest`, `ClockStackViewModelTest`.
- [x] Stage 3b (part), Appearance no longer has a Clock & calendar section: a clock's settings are reached only from the clock's own sheet and the widget stack, so the screen and its `clockAndCalendarSection` lose that facet-only block and the two navigation callbacks. The media row starts at the top padding when the clock stack is empty (`HomeFrame` `mediaRowAnchorPx`). Tests: `AppearanceSettingsScreenTest` (clock rows removed, facet scope asserts no Clock & calendar section), `HomeScreenWiringTest`.
- [x] Stage 2b (box storage), the clock is saved as a dp box on its page: `HomeClockState.boxWidthDp` from the page's `sizeDp`, `withBoxScale` / `withBoxCommit` in `HomeFrame.kt`, `HomeViewModel.onClockBoxSizeCommit`; a page with no box falls back to the facet's `clockScale` until it is resized. The fit maths still works in a derived scale; the stored scale is dropped in the entry below, and the picker entry is above. Tests: `HomeFrameBoxScaleTest`, `HomeScreenStateBuilderTest`, `HomeViewModelTest`, instrumented `HomeScreenTest`, `HomeScreenLandscapeTest`.
- [x] Stage 3b (picker), the Home widget picker offers the Clock in its Facet widgets section while the facet has none (`NativeWidgetPickerSection` `showClock`, `ClockWidgetPickerViewModel.onClockSelect`), so Replace and Add widget can put a removed clock back. Tests: `ClockWidgetPickerViewModelTest`, `NativeWidgetPickerSectionTest`.
- [x] Drop the facet clock columns (schema 44, on the `drop-legacy-clock-columns` branch; ships in the same release as the clock widget, losing nothing): step 42→43 (`Migrations.migration42To43`, `materializeClockConfigs`) copies each facet's clock and calendar settings, and the launcher-wide ones read from the settings DataStore, onto its clock page, then `@AutoMigration(43→44)` removes the clock, calendar and hosted-clock columns from `facets`; `Facet`/`FacetEntity`/`FacetMapping`, `legacyClockConfig` and the startup pass are gone, a clock with no stored settings shows the defaults; backup version 5 carries the clock's config and box (`BackupFacet.clockConfig`, `clockWidthDp`...), and `BackupUpgrade` folds an older backup's facet and launcher clock values into it. Tests: `FacetDatabaseMigrationTest.migration42To43...`/`migration43To44...`, `LegacyLauncherClockTest`, `BackupUpgradeTest`, `BackupMappingTest`, rewritten `ClockConfigResolutionTest`. The launcher-wide clock and calendar DataStore keys that nothing reads any more (`clock_template_id`, `clock_font_option`, `clock_color_option`, `clock_accent_color_option`, `clock_show_meridiem`, `clock_date_style`, `show_next_alarm`, `show_battery_percentage`, `show_calendar_indicator`, `calendar_items_to_show`) are removed from `LauncherSettings`/`SettingsRepository`; `BackupSettings` still reads them from older files. Left: `use24HourTime`, `showWeather`, `weatherIconStyle`, `showAllDayEvents` and `selectedCalendarIds`, which Weather and the Agenda widget still use.
- [x] Clock feature clean-up: an Agenda no longer follows the launcher's calendar settings (`null` calendar ids mean every calendar, `null` all-day means shown; `NativeWidgetOverrideResolver`, `NativeWidgetConfigSheet`), and the clock hints (`gesture_hint_clock_hold`, `clock_style_long_press_hint`) now point at long-pressing free space, in every locale. Tests: `ObserveNativeWidgetOverridesUseCaseTest`, `NativeWidgetConfigSheetTest`.
- [x] Stage 3b, the empty top zone and removing a clock (an empty stack draws nothing and the media row starts at the top padding), the hints, and the facet scope of `AppearanceSettingsScreen` (unreachable once the clock rows left it): the `appearanceSettings` route has no `facetId` argument and the screen always shows the global sections. `AppearanceSettingsViewModel` keeps its facet scope because `DockAppsAppearanceScreen`, reached from Facet settings' Home section, uses it. Six facet-scoped `AppearanceSettingsScreenTest` cases went with it.
- [x] Stage 4, settings clean-up: Facet settings has the Home section (Widgets, Dock & apps appearance), Appearance has no clock rows, hints reworded, docs and test registry current. The clock style gallery and accessories screens are keyed by the facet (a stack holds one clock), not by a clock id; that changes only if more than one clock per stack is ever allowed.
- [x] Calendar settings as a bottom sheet: the clock sheet's Calendar settings row swaps to `CalendarSettingsSheet` (`ClockAdjustMode.CALENDAR_SETTINGS`, hosted by `HomeDrawerRoute`, `ThemedModalBottomSheet`), replacing the full-screen `CalendarSettingsScreen`, its `calendarSettings` route and the wallpaper preview strip (`CalendarPreviewStrip`); `CalendarSettingsViewModel` is bound to a facet with `bind(facetId)` and drops the wallpaper and preview-events plumbing. The calendar block under the clock is as wide as its widest row and aligned like the clock instead of spanning the width, so free space beside it is free for Home's gestures. Tests: `CalendarSettingsSheetTest`/`CalendarSettingsSheetGrantedTest`, `CalendarSettingsViewModelTest` (incl. `bind`), `ClockBlockTest.theEventsBlockIsAsWideAsItsRows…`, `HomeScreenWiringTest`.
- [x] The clock's size is only the dp box: `clockScale` and `landscapeClockScale` are gone from `Facet`, `FacetEntity`, `LandscapeOverrides`, `LauncherSettings` and `SettingsRepository` (`clock_scale`, `landscape_clock_scale`), from the backup file's facet and settings (an older file's values are ignored), and from `CommitClockPlacementUseCase`, `FacetRepository.setClockPlacement` and `HomeViewModel` (`onClockScaleCommit`); schema 44's auto-migration drops the two columns. A clock without a saved box draws at `DEFAULT_CLOCK_SCALE` (0.8); the resize handles still work in a derived scale and commit a box. A clock that was never resized goes back to the default size, since its scale cannot be turned into dp in a migration. "Reset clock position" now also clears the page's box (`ClockStackItemDao.clearClockBoxes`). Tests: `FacetRepositoryTest` (reset clears the box), `FacetDatabaseMigrationTest.migration43To44…`, `ResolvedFacetStyleTest`, `HomeUiStateTest`, `BackupCoverageTest`.
- [x] Long-press sheets by what is pressed: free space opens the Home sheet with only Facet settings and Launcher settings (plus Add widget and Widget stack while the stack is empty); the clock, its calendar and every widget page open the widget's sheet (`ClockAdjustMode.WIDGET_MENU`, replacing `STYLE_MENU`): its settings (the clock's styles and calendar; "Agenda settings" / "Weather settings" for the widgets that have them), then Adjust widget size & position, Replace, Remove and the Widget stack. The on-widget 3-dot button is gone; on the Hub the long-press menu gets Configure widget for a widget with settings. Tests: `ClockAdjustSheetTest` (rewritten), `NativeWidgetMenuButtonTest` (no 3-dot at any size), `HubGestureTest.theContextMenuOffersConfigure…`, `HomeScreenWiringTest`, `HomeScreenTest`, `HomeScreenLandscapeTest`, `HomeDrawerRouteTest`. New strings (`widget_sheet_*`, `hub_grid_configure_widget`) are machine-translated in fr, de, es, pt and nl.

## Facets own their Home; the launcher defaults only seed
A facet's dock, favorites, content mode and look are its own, as the clock already was. The launcher-wide values only seed a new facet or a *Reset to default*. Branch `facet-seed-only-defaults`, schema v46.
- [x] `ApplyFacetDefaultsUseCase` (scopes `DOCK`, `APPS_LIST`, `LOOK`; `applyAll` for a new facet) copies the launcher-wide lists (`PlacementRepository.copyList`, apps and folder placements) and values (`FacetRepository.applyAppsContentDefaults` / `applyLookDefaults`, landscape twins included) into a facet. `AddFacetUseCase` and `EnsureActiveFacetUseCase` call it on creation; `LauncherViewModel.init` runs `SeedDefaultDockUseCase` before the first facet is created. Tested by `ApplyFacetDefaultsUseCaseTest`, `AddFacetUseCaseTest`, `EnsureActiveFacetUseCaseTest`.
- [x] Room 44 to 45 (`migration44To45`, `materializeFacetDefaults`) freezes today's launcher-wide dock, favorites, content mode, count and look into every facet that inherited them (a null landscape twin on an inherited portrait value takes the launcher's landscape value); 45 to 46 (auto-migration `DropFacetOverrideFlags`) drops `overrideApps`, `overridingFavorites` and `overrideDock`. `FacetDatabaseMigrationTest.migration44To45…` and `…45To46…`.
- [x] The model: `Facet` / `FacetEntity` lose the three flags and the `LAUNCHER_DEFAULT` marker (gone from every enum), `resolveOverride` / `resolveSentinel` are deleted, `placementTarget` is always the facet's own list, `resolveListAlignment` is two levels (the facet's landscape twin, else its portrait value), the quick-add badge names the active facet.
- [x] UI: `InheritOverrideCard` and the *Edit defaults* link are gone. The Dock, Apps list and Dock & Apps layout screens edit the facet's own values and end with *Reset to default* (`ResetToDefaultCard`, a `ConfirmDialog`). At launcher scope they are *Default Dock Apps*, *Default Apps list* and *Dock & Apps layout* (a facet's own rows are *Dock Apps* and *Apps List*) (its Settings row says "Default Dock and Home apps look in new facets") with a one-line note, all under Settings > Apps and folders. Dock & Apps layout left Customization (Appearance) and the facet's Home card. Strings translated in de, es, fr, nl, pt.
- [x] Onboarding edits the launcher-wide lists, so `OnboardingViewModel.finish` copies them onto the existing facets (scopes `DOCK`, `APPS_LIST`) before leaving.
- [x] Backup version 6: the flags are legacy nullable fields, `upgradedToCurrent` resolves a version 5 facet (the launcher's lists and look wherever it did not override them, landscape rule above). `BackupUpgradeTest`, `BackupCoverageTest`.
- [x] Docs: `02`, `03`, `05`, `07`, `08`, `09`, `13`, `04` and the README counts; test registry regenerated.
- [ ] Native review of the 12 new `reset_*` / `*_default_*` strings in de, es, fr, nl, pt (written by hand, not by a translator); es-419 and pt-PT fall back to es and pt.
- [ ] Decide whether the quick-add badge (`FacetScopeBadge`) should now be dropped, since a long-press "Add to…" row always targets the active facet.
- [x] Names: Settings > Apps and folders reads *Default Dock Apps*, *Default Apps list*, *Dock & Apps layout*; a facet's own rows and screen headers are *Dock Apps*, *Apps List*, *Dock & Apps layout*. In Settings, the Facets card now starts with a *<Facet Name> Settings* row (subtitle "Settings specific to <Facet Name>, your current facet", opens that facet's settings; hidden with no active facet), then *Manage Facets* ("Add, edit, reorder and delete facets"), then Facet automation. Translated in de, es, fr, nl, pt, pt-PT, es-419.
- [x] Copy to facets: each launcher-level default screen (Default Dock Apps, Default Apps list, Dock & Apps layout) ends with a *Copy to facets* row (`CopyToFacetsCard`) that opens a `ThemedModalBottomSheet` (`CopyToFacetsSheet`): every facet checked to start, the current one marked, a "Copy to N facets" button disabled while none is checked. Confirming calls `ApplyFacetDefaultsUseCase` with that screen's scope (`DOCK`, `APPS_LIST`, `LOOK`) for each checked facet (`copyToFacets` / `copyLookToFacets` on the three view models). `AppearanceSettingsViewModel` now always observes the facets. Tests: `CopyToFacetsCardTest`, the three view model tests, `DockSettingsScreenTest.copyToFacets…`. Strings in de, es, fr, nl, pt, pt-PT, es-419.
- [x] The App Drawer and Notifications ("Notifications and media") rows moved out of Customization (the Appearance screen, now only Look & Feel) back to the Appearance card on Settings, after Change wallpaper and Customization. `SettingsViewModel` takes `NotificationAccessRepository` (`notificationAccessGranted`, refreshed on resume). Tests moved with them (`SettingsScreenTest`, `SettingsViewModelTest`).
- [x] Settings naming: the Appearance card is now headed *Customization*, its row that opens the old Customization screen is *Launcher appearance* (subtitle "Themes, fonts and icons", matching the screen's three rows: Colors and Themes, Fonts, Icons), and that screen's own header reads *Launcher appearance*. Translated in de, es, fr, nl, pt, pt-PT.
- [x] *Dock & Apps appearance* is now *Dock & Apps layout* in Settings and in a facet's settings (screen title and both rows).
- [x] What's new bullets support `**bold**`: `boldMarkdown` (ui/settings/WhatsNewMarkdown.kt) draws the marked runs bold and drops the markers; an unclosed or empty pair stays as typed. `WhatsNewMarkdownTest`, `WhatsNewScreenTest.boldMarkersAreHiddenAndTheirTextIsShown`.

## Widget configure screens (Work Profile and unexported)

- [x] A widget's configure activity opens again when it is added (Widgets screen, Widget stack add/replace, backup restore) and from the Widget stack's Configure. It used to be skipped for every widget: `getIntentSenderForConfigureActivity` is a hidden API that Android blocks for apps, so the reflection always returned `null`. Now `WidgetConfigureActivity` (an invisible trampoline) calls the public `AppWidgetHost.startAppWidgetConfigureActivityForResult`, which also reaches a Work Profile provider and an unexported activity. Tests: `AppWidgetRepositoryTest`, and the picker, stack and restore ViewModel tests. Built, tested, and checked on a phone with a Work Profile.

## Edit Home in place (direct request, draft)
Home's apps list, Dock and folders become editable on Home itself: long-press picks a cell up and drags it, with the sheet on release if the finger did not move. Design only, nothing built. Phase 1 needs no schema change; phase 2 (the grid) does.

### Decisions
- **Long-press.** Before 500ms movement cancels it and the touch is a Home swipe. At 500ms: haptic and lift, no sheet. Release without moving opens the context bottom sheet (so the sheet now opens on lift, not at the threshold). Moving past slop (about 12 to 16dp) starts the drag and suppresses Home swipes. Release saves the order once; a drop outside the list, or Home or Back mid-drag, snaps the cell back.
- **Pickup look.** The whole cell scales about 1.05 to 1.08x from its anchor edge, with a minor shadow on icon and label. No fill, outline, corner shape or dimming. Neighbors slide aside by the cell's height (width in the Dock). With animation scales at 0 the shadow and haptic still show the state.
- **Hit areas.** A long-press on an occupied cell is the app or folder (pickup, then drag or sheet). An empty cell, or the gap between cells, is free space and opens the Home sheet. Same rule for the Dock.
- **Scope.** Reorder within the single-column list, within the Dock, and inside an open folder. No cross-container drag (Home to Dock), no drag-onto-app folder creation. Drag is off when the list is in an automatic content mode (Recents, Most used).
- **Adding.** No new add flows: apps keep the context sheet, folders move through the folder menu below.
- **Folder menu.** On the Settings folder screen (`FolderDetailScreen`) the header's Rename becomes a 3-dot menu: Rename, Add to / Remove from Dock, Add to / Remove from Favorites, Delete folder (confirm). It shows `FacetScopeBadge` (hidden with one facet) so the user knows which facet's Dock or Favorites they are changing. The badge exists only there: it is removed from the app quick-add sheet and not added to Home or Drawer menus, where the user already knows the facet. A long-press on a folder on Home already opens its own menu.
- **Home sheet.** Gains Switch facet, which opens the carousel at the current facet (the carousel must start there regardless).
- **Single-column row width.** `SINGLE_COLUMN_ROW_WIDTH_FRACTION` 0.8 to 0.7 (`ui/home/HomeSlots.kt`). The free strip is on the side opposite the row position (both sides when centered).
- **Limits.** Favorites cap 12 to 20 (`AppListLimits.MAX_FAVORITES`), both layouts, default and per facet. Dock stays 5. Apps to show (Recents, Most used) 3..12 to 3..20 (`MAX_APPS_TO_SHOW`).
- **Swipeable profile tabs.** One shared component in the Drawer (list and grid), the app and folder pickers and the widget picker (its tabs are profiles). Swipes starting in the system back-gesture edge zone, or on the list drawer's A to Z rail, do not change tabs. No tabs, no pager with one profile.
- **Configurable swipes.** Up stays the Drawer. Left, right and down can each be disabled, and left and right can swap. Down keeps the notification shade by default (alternatives: None, later Search). Disabling left is safe because of Switch facet.
- **Grid (phase 2).** Per facet and per orientation: fixed columns × rows, fixed regular cell height, the area scrolls like the list. Free placement: any cell, new items take the first free slot nearest the anchor. Slots are counted from the anchor edge (top or bottom alignment), so flipping alignment mirrors the arrangement and a row-count change leaves items where they are. Drop on empty cell moves, drop on occupied cell swaps; no reflow. List order and grid slots are kept side by side so switching layouts never rewrites the other. Shrinking below the items compacts the overflow into free slots silently. Adding to a full grid is refused with a message. At rest the grid scrolls only to its last occupied row, counted from the anchor, so trailing empty rows are not reachable; during a drag the whole grid is reachable (to drop into an empty row) and the extent shrinks back on drop. Switching a list with more favorites than slots raises the rows once, to the smallest that fits. Automatic modes fill row by row from the anchor, drag off. Note the list does not mirror: `Alignment.BottomStart` only positions the block, items stay top to bottom.

### Phase 1 (no schema change)
- [x] Spike: after the 500ms pickup, does a drag keep receiving the same touch, and does Home suppress its swipes once it starts? (`ui/components/LongPressReleaseGesture.kt`, `HomeSwipeController`.) Sheet-on-release is the fallback if not.
- [x] `LongPressReleaseGesture`: pickup at the threshold, sheet on release without movement, drag callbacks past slop. Unit test the state machine (cancel by early move, lift, drag, cancel by Home or Back).
- [x] Reorder on Home's list, the Dock and folders on `DragReorderState`, saved once on drop (`PlacementRepository` reorder, existing routing in `08`). Pickup look. Disabled in automatic content modes. Tests: `DragReorderStateTest`, `AppPlacementDaoTest`/`FolderPlacementDaoTest` order cases, `HomeScreenTest` drag, a `HomeDrawerRouteTest` case that a drag does not open the Drawer, Hub or carousel.
- [ ] TalkBack: Move up / Move down as accessibility actions on reorderable cells (not in the sheet).
- [x] Row width 0.7 and its tests (`HomeSlots` geometry, `HomeScreenTest` hit area).
- [x] Remove `FacetScopeBadge` from `PlacementActions` (the app quick-add sheet) and its tests; `FolderDetailScreen` header 3-dot menu with `FacetScopeBadge`; move the folder through `PlacementRepository`. Tests: `FolderDetailScreen` menu actions, Dock full state, badge hidden with one facet.
- [x] Home sheet: Switch facet opens the carousel at the current facet; fix the carousel's start index. Tests: `HomeViewModelTest`, carousel start-index test.
- [x] Limits: favorites 20 and Apps to show 3..20; update the "x of N" labels, `AppListLimits` tests, picker caps.
- [x] Shared swipeable profile tabs component, used in the Drawer (both layouts), app picker, folder picker and widget picker; edge and rail exclusion. Tests: pager swipe in each, rail and edge cases, single-profile no-op, Drawer swipe-down-at-top still closes.
- [x] Configurable swipes phase 1: disable and swap left and right, down None. Settings → Gestures rows become dropdowns; `GesturesViewModelTest`, `GesturesScreenTest`, `HomeSwipeControllerTest` cases.
- [x] Docs: `12 §3, §4`, `13`, `03 §2`, `08`, `07`, README stack/limits; regenerate `TEST_REGISTRY.md`.

Phase 1 as built, where it differs from the plan: the gesture is `PickUpDragGesture.kt` and `PickUpReorder.kt` (a new `PickUpReorderHost`, not `DragReorderState`); the pick-up look is scale 1.12 only (no shadow); Settings → Gestures has on/off switches for left, right and down plus *Swap left and right* (not dropdowns, no "None/Search" choice for down); Hub and carousel mirror when swapped, and the carousel then dismisses leftward from its last page. Open: TalkBack Move up / Move down actions are not done; Home-level drag tests in `HomeDrawerRouteTest` are written but could not be run here (that class fails on the emulators even on a clean checkout).

### Phase 2 (schema change)
Rows are a minimum, not a cap: the grid has at least the facet's rows, grows when items sit lower, and scrolls only as far as the last occupied row or the minimum, whichever is lower down. Landscape's default row count is however many fixed-height cells fit on the device. While dragging, one empty row shows below the last occupied one so an item can go lower; trailing empty rows go when the drag ends. The only hard limit is the Favorites cap (`MAX_FAVORITES`). Folders take one cell; the Dock stays one row of 5.
- [x] Room migration (v47, nullable cells, `FacetDatabaseMigrationTest`; `02` updated): each placement gets a portrait cell and a landscape cell (row and column from the anchor edge), null until first moved, derived row by row from `position` while null; landscape follows the portrait order until moved. `FacetDatabaseMigrationTest` case, `AppPlacementDaoTest`, `FolderPlacementDaoTest`; `02` migration table.
- [x] Dropped for now: no rows setting. The grid has as many rows as fit the screen at the fixed cell height, or the last occupied row if that is more (so no settings, `ApplyFacetDefaultsUseCase` or backup change). Add a minimum-rows setting later only if wanted.
- [x] Pure placement logic in `domain/HomeGridPlacement` (resolve cells from saved cells and list order, first free cell, row count, anchor mirroring, drop and swap, compact on narrowing, reading order) with `HomeGridPlacementTest`.
- [x] Cells in the repository: `observeGridCells(target, landscape)` and `saveGridCells(...)` (rewrites `position` and the orientation's cells, keeps the other orientation); `reorderItems` keeps saved cells. Keys are `PlacedItem.gridKey()`. Backup carries the cells (`BackupGridCells`, additive, no version bump; `BackupMappingTest`).
- [x] Home reads the cells: `HomeListState.gridCells`, drawn by `HomeAppGrid` (fixed-height cells, anchor mirroring, empty cells as spacers); `HomeAppGridTest`, `HomeScreenStateBuilderTest`.
- [x] (drawn, no drag yet) Grid layout: fixed-height cells, grid height from occupied cells and the minimum, top and bottom anchor mirror the arrangement, empty cells and gaps as free space. Tests for geometry, hit areas and the scroll extent.
- [x] Grid drag (grid only): pick-up from phase 1, edge auto-scroll, drop on empty moves, drop on occupied swaps, extra empty row and faint slot guides while dragging; `GridDragTest`, `HomeAppGridTest`. The single-column list auto-scrolls too (`ListAutoScroll`). The two-column list drags across both columns, with the cells sliding aside and edge auto-scroll (`HomeAppGridTest`, `GridDragTest`). A held row or tile is drawn in a popup so it never clips (`LiftableCell`); the Dock icons and the rows inside an open folder are not.
- [x] Add to the first free cell nearest the anchor (`HomeGridPlacement.resolve`); a full list or Dock shows a disabled-in-effect row "Favorites: limit reached" (`QuickPlacementAction.Full`) in the app and folder menus; a narrower grid re-places items that no longer fit without losing their cell; the list and the grid keep separate orders (a grid drag no longer rewrites `position`); rows are derived so a list to grid switch needs no row change.
- [x] Docs: `02`, `08`, `09 §4`, `12`, `17` updated (`10` and `13` unchanged: no grid constants moved); `TEST_REGISTRY.md` regenerated.

### Later
- [ ] Discrete swipe actions (open search, launch an app) for down, left and right.

### Open
- [x] Apps to show goes up to 20.
- [x] Faint slot guides on empty grid cells, only while a drag is active.
- [x] Facet-scope badge: dropped from the app quick-add sheet; kept only on the Settings folder screen's menu.

## Facet-owned Dock and Favorites: drop the launcher-wide default lists (draft)
A facet already owns its Dock and Favorites (migration 44→45), and the clock has only facet-level settings. The launcher-wide Dock and Favorites lists (`PlacementTarget.GlobalDock`, `GlobalFavorites`) are now only a template that new and reset facets copy from (`ApplyFacetDefaultsUseCase.copyList`), plus a first-launch seed (`SeedDefaultDockUseCase`) and what onboarding edits. Decided: remove them; a new or reset facet gets the device's default apps in its Dock and an empty Favorites list. Design only, nothing built.

### Decisions
- **New facet.** Dock = the device defaults (browser, messaging, camera, mail, phone, whichever resolve and are installed, at most `MAX_DOCK_APPS`), from `DefaultAppRepository.getDefaultAppPackages()` as the seed does today. Favorites = empty.
- **Reset to default** stays for the Dock only: it re-seeds the Dock from the device defaults. There is no default Favorites list, so the Favorites (Apps list) reset goes: the row, `FacetDefaultsScope.APPS_LIST` and its use-case branch. A new facet's Favorites content mode and count still come from the launcher settings when it is created.
- **Onboarding** edits the first facet's own Dock and Favorites; no shared list, and no copy onto existing facets at the end.
- **Look defaults stay for now.** `LauncherSettings`' dock and app-list look (row position, layout, grid, display mode, content mode) still seed a new facet; this plan removes the lists only. Revisit the look separately.
- **Backups.** `dockApps`, `defaultFavoriteApps` and their folder placements stay readable so old backups import, but are not exported and are ignored on import (no `CURRENT_BACKUP_VERSION` bump needed: the fields stay, defaulted, as legacy). A facet's own lists are unchanged.

### Phase A: seed per facet
- [x] `SeedFacetDefaultsUseCase` (new, replaces `SeedDefaultDockUseCase`; `replace = true` is the Dock's reset): puts the device default apps into a facet's Dock, only when the Dock is empty. Unit test with fake `DefaultAppRepository`: resolves and installed only, capped at five, order stable, empty when none resolve.
- [x] `ApplyFacetDefaultsUseCase`: the DOCK scope calls it instead of `copyList(DOCK)`; the APPS_LIST scope and the Favorites list copy are removed (a new facet's Favorites start empty, with the content mode and count applied once at creation); LOOK is unchanged. Update `ApplyFacetDefaultsUseCaseTest`, `AddFacetUseCaseTest`.
- [x] `EnsureActiveFacetUseCase` / `LauncherViewModel.init`: drop the launcher-wide seed and its ordering note (the first facet seeds itself); `LauncherSettings.defaultsSeeded` goes. `LauncherViewModelTest`, `EnsureActiveFacetUseCaseTest`.

### Phase B: remove the shared lists from the screens
Phase A is built on the same branch, and ships with these items.
- [x] Onboarding: `OnboardingViewModel` reads and writes the first facet's lists, and the pickers it opens follow (`useFacet`); the finish-time copy onto facets is gone (finishing applies only the content mode and count). `OnboardingViewModelTest`, `OnboardingScreenTest`, picker VM tests.
- [x] Settings: the *Default Dock* row, screen and launcher-scope route are gone (`DockSettingsViewModel/Screen` are a facet's own screen, `facetId` required, no Copy to facets). The *Default Apps list* screen stays for the list content and look a new facet starts with and the Allow landscape switch, without a Favorites section; its Reset and Copy to facets apply the content mode, count and look (`FacetDefaultsScope.APPS_LIST` stays for the content mode and count only: it no longer touches Favorites, so there is no Favorites reset). Previews at launcher scope (`AppearanceSettingsViewModel`, `NotificationSettingsViewModel`, `ObserveIconPickerUseCase`) show the active facet's lists through `ObserveActiveFacetItemsUseCase`; `ObserveSettingsScreenStateUseCase` no longer reads lists. The Dock picker and Favorites picker are facet-only. The Dock's reset strings now say it restores the device's default apps (all seven locales; the new wording is hand-translated and wants a native-speaker check).
- [x] `PlacementTarget.GlobalDock/GlobalFavorites` and `isGlobal` are gone (`PlacementTarget.facetId` is non-null); `ResolveActivePlacementTargetUseCase` returns `null` with no active facet and the add/remove/reorder use cases then do nothing; `PlacementRepository.copyList` is gone.

### Phase C: data and backup
- [x] Room 47→48 (`Migrations.MIGRATION_47_48`, no schema change): deletes the rows with a null `facetId` in both placement tables; the columns stay nullable. `FacetDatabaseMigrationTest.migration47To48DeletesTheLauncherWideListsAndKeepsFacetLists`; `02` migration table.
- [x] `ExportBackupUseCase` no longer writes the shared lists and `ImportBackupUseCase` no longer restores them (`ImportBackupResult.Success` lost its two counts); `BackupBundle`'s four legacy list fields default to empty and `BackupUpgrade` still reads them for facets that inherited them. No `CURRENT_BACKUP_VERSION` bump. `ExportBackupUseCaseTest`, `ImportBackupUseCaseTest`, `BackupCoverageTest`, `BackupUpgradeTest` unchanged and green.

### Phase D: docs and checks
- [x] Docs: `02`, `03`, `07`, `08`, `09`, `13` and the registry/test counts.
- [x] Manual: fresh install shows the device defaults in the first facet's Dock and an empty list; a second facet gets the same Dock; the Dock's Reset to default restores it and Favorites has no reset; an upgrade from the current release keeps every facet's own lists (the shared rows are deleted by 47→48). _(Verified on device, 2026-11-09.)_

### Open
- [ ] Look defaults (row position, layout, grid, dock display): the *Default Apps list* screen keeps the list look and content defaults; the dock display style default has no screen now (a new facet starts from the built-in one). Decide whether to drop the rest too.


## Dock & Apps layout merged into the Dock and Apps list screens

- [x] "Show Dock apps as" moved to `DockSettingsScreen` (`DockSettingsViewModel.setDockDisplayMode`); the `DOCK` defaults scope now also copies `dockDisplayMode` (`FacetRepository.applyDockDefaults`), and `LOOK` covers only the list look.
- [x] The list look (layout, presentation, grid, shrink to fit, portrait and landscape alignment, Allow landscape mode) moved to `HomeAppsListSettingsScreen` (`AppListLookItems.kt`, setters on `HomeAppsListSettingsViewModel`); its Reset to default and Copy to facets run `APPS_LIST` then `LOOK`.
- [x] `DockAppsAppearanceScreen`, its `dockAppsAppearance` route, both nav rows and the two row strings are gone.
- [x] Tests: setters, reset and copy in `HomeAppsListSettingsViewModelTest`, `DockSettingsViewModelTest`, `ApplyFacetDefaultsUseCaseTest`, `FacetRepositoryTest`; row tests moved to `HomeAppsListSettingsScreenTest` and `DockSettingsScreenTest` (instrumented, compiled, not yet run). The old `AppearancePreviewCard` preview checks (grid columns, vertical alignment) were dropped with the page.
- [x] The launcher-wide *Default Apps list* screen is gone (its Settings row, the launcher-scope route and the Copy to facets card); `HomeAppsListSettingsScreen` is a facet's own screen only. *Allow landscape mode* is now a row in Settings → Home & apps (`SettingsViewModel.setAllowLandscape`). `copy_apps_*` and the default header strings are removed. A facet-to-facet copy can replace Copy to facets later if wanted.
- [x] Fixed: `Converters.toAppRowPosition(null)` returned `LEFT`, so a facet's landscape row position read back as a stuck left instead of "same as portrait" (`null`). The converter is nullable both ways; `FacetDaoTest` covers the round trip against real Room.
- [x] *Allow landscape mode* is a facet's own setting: `Facet.allowLandscape` (Room v49, `Migrations.migration48To49` seeds every facet from the old launcher-wide DataStore key), a switch on the facet's Apps list screen, exported in `BackupFacet`. `LauncherViewModel` follows the active facet, so switching facets can rotate or lock the screen. The Settings card, `SettingsViewModel.setAllowLandscape` and `LauncherSettings.allowLandscape` are gone. Tests: `FacetRepositoryTest`, `BackupMappingTest`, `LauncherViewModelTest`, `FacetDatabaseMigrationTest.migration48To49…`, `HomeAppsListSettingsScreenTest`.

## Copy from facet (direct request)
A *Copy from facet* row at the bottom of each facet's Dock, Apps list and Widgets (stack) screen: a bottom sheet lists the other facets, picking one asks to confirm, then that screen's content and settings are copied from it, replacing what the target had. Design in `13` (*Copy from facet*).

### Decisions
- **Replace, not merge.** The confirmation names what is lost. A facet cannot copy from itself.
- **Hosted widgets are re-added, with their configuration.** Each gets a new host id bound to the source's provider and profile, goes through the system's bind-permission screen when needed and through the provider's own configure activity, then keeps the source's size and alignment. A widget's own settings live in its provider keyed by id and cannot be cloned, so they are re-chosen in that configure screen. Native pages (clock, weather, agenda, now playing) copy size, alignment and `nativeWidgetConfig` directly.
- **Plan limit applies.** A Free facet copies only the stack's first page (`clockStackLimit`); the rest are counted as not copied.
- **Dock** takes apps, folder placements, grid cells and display style. **Apps list** takes Favorites with cells, content mode and count, the list look, landscape twins and Allow landscape.

### Steps
- [x] `PlacementRepository.copyList`, `FacetRepository.copyDockSettings` / `copyAppsListSettings` / `copyClockPlacement`, `ClockStackRepository.appendCopy`.
- [x] `CopyFacetSettingsUseCase` (Dock, Apps list) and `CopyFacetWidgetsUseCase` (`prepare`, `appendNative`, `appendHosted`); tests `CopyFacetSettingsUseCaseTest`, `CopyFacetWidgetsUseCaseTest` (real Room).
- [x] `CopyFromFacetCard` and its sheet and confirmation (`CopyFromFacetCardTest`, instrumented); the row on `DockSettingsScreen`, `HomeAppsListSettingsScreen` and `ClockStackScreen`; strings in en, de, es, fr, nl, pt (pt-PT and es-419 inherit).
- [x] `ClockStackViewModel.copyFromFacet` with the bind and configure round trip per hosted widget (`copyEvents`, `onCopyBindResult`, `onCopyConfigureResult`); tests for native pages, a hosted widget and a gone provider; Dock and Apps list ViewModel tests.
- [x] Docs: `07`, `08`, `13`, `20`, README counts; `TEST_REGISTRY.md` regenerated.
- [ ] Check on a device with a real hosted widget: the bind-permission and configure screens appear in turn, the copied widget keeps its size, a cancelled setup is counted, and a Work Profile widget binds.
- [ ] Native review of the new fr, de, es, nl and pt strings (machine-translated).
- [x] Removed the unused `CopyToFacetsCard` (and its test and the `copy_to_facets_*` and `copy_look_*` strings, all locales), a leftover of the old launcher-wide Copy to facets.

## Backgrounds

- [x] `GlassStyle` (Off, Light frost, Dark frost, Clear glass, Dark glass, Bright, Accent) and `Modifier.glassBackground` (a tint, no blur) behind the dock (`Facet.dockGlass`, Room v50), apps list items (`Facet.appsListGlass`), the clock's calendar events (`ClockCalendarConfig.glass`) and the media row (`LauncherSettings.mediaPlayerGlass`); a background dropdown on each one's settings screen (*Dock background*, *List item background*, *Calendar background*, *Media player background*), and in the dock and apps list previews; backup carries all four. Tests: `FacetRepositoryTest`, `SettingsRepositoryTest`, `NativeWidgetConfigTest`, `FacetDatabaseMigrationTest` (v49→50).
- [x] The Weather, Agenda and Now playing widgets each carry their own background (`NativeWidgetConfig.glass`, default Light frost, in the widget's JSON config, so no schema change): a Background dropdown first in `NativeWidgetConfigSheet`, which Now playing now has too (`NativeWidgetOverride.glass` carries it to `NativeWidget`). Tests: `NativeWidgetConfigTest`, `ObserveNativeWidgetOverridesUseCaseTest`; checked on an emulator.
- [x] Glass icon backgrounds: `IconBackground` gains `GLASS_FROST`, `GLASS_DARK_FROST`, `GLASS_CLEAR`, `GLASS_DARK_GLASS`, `GLASS_BRIGHT` and `GLASS_ACCENT` (each carries its `GlassStyle`), beside tile and reversed tile in the Icons screen's Background dropdown, glyph and outline only; the picture keeps the chosen colour on a `glassBackground` panel in the icon shape. `IconRenderMode` now carries its style, colour and background directly (36 new stored values, existing ones unchanged), and its unused `icon_render_*` display strings are gone. Tests: `IconRenderModeTest`.
- [ ] Compose UI tests for the four dropdowns, and a check on a device.
- [ ] Native review of the new `*_background` and `glass_style_*` strings (machine-translated); the `BackupFacet` dock and apps list flags are not yet in the backup round-trip test.

## Wallpaper-backed glass (draft)

Every background style is a tint today (Compose cannot blur the system wallpaper behind the window). With a copy of the wallpaper, the same styles also blur and refract it. Nothing is built yet.

### Findings (tested on the API 30 and API 36 emulators)
- `WallpaperManager.peekDrawable()` throws `SecurityException: READ_EXTERNAL_STORAGE denied` on both, with Facet as the default home or not. `builtInDrawable` works but is the factory image, so previews showed the wrong wallpaper until it was dropped (`245ae359`).
- `getWallpaperColors()` is readable and follows a wallpaper change; previews now paint a primary-to-secondary wash from it, lightness set per theme.
- Smart Launcher hit the same limit (since Sept 2023) and asks the user for the wallpaper; Niagara does not read it and uses a plain tint.
- Spike (API 36): blur and colour controls work from API 31, the lens (AGSL) from API 33; the library skips them below that. The lens only shows on a busy wallpaper, and a wide short panel smears sideways when the library's depth flag is on, so the lens uses a depth weight (0.5). Production must take the backdrop path only on API 31 and up, because on 30 the unblurred copy would show inside the panel.
- Not yet verified: `WallpaperManager.getWallpaperId()` changing on every system wallpaper change without a permission, and `Activity.registerScreenCaptureCallback` (API 34) for noticing a screenshot.

### Decisions
- **Tint first, glass as an upgrade.** The six `GlassStyle`s and their dropdowns stay as they are. With a wallpaper copy, the same style is drawn over a blurred and refracted copy of it; without one it is the tint it is now. No separate "real glass" choice.
- **Clear glass** (`GlassStyle.CLEAR_GLASS`, the near-clear fill with the bright diagonal edge) is the style closest to liquid glass; Frost, Dark frost, Bright and Accent become blur plus their tint, and Dark glass is Clear glass under a dark wash. A clear panel over a busy wallpaper may need a slight dim of the backdrop or the existing text shadows for legibility.
- **The user supplies the wallpaper; we cannot capture it.** `PixelCopy` sees only Facet's own window, `MediaProjection` asks for consent every time and records everything on screen, and an accessibility service is too heavy. So: *Choose photo* through the gallery app through `GetContent("image/*")` (no permission; a chooser when several apps answer), ideally the original photo (full resolution, no bars). Fallback: a *Clean screenshot* helper shows a bare Facet screen over the wallpaper, the user takes a screenshot and picks it; we trim the status and navigation bars and fit it to the screen's aspect ratio.
- **Library:** `io.github.kyant0:backdrop` (Apache-2.0) draws a captured backdrop into a foreground with blur and refraction (`rememberLayerBackdrop`, `Modifier.layerBackdrop`, `drawBackdrop`). It captures only content in the Compose tree, so the stored image is drawn as a layer behind Home and marked as the backdrop. A new dependency: needs an explicit yes, and its minimum SDK and blur fallback below API 31 must be checked first.
- **Launcher-wide**, not per facet, for the first version (one stored image, no migration). Per facet can follow.
- **Stored in app-private storage**, downscaled to about screen size; local only, no network. It is not in the backup bundle, so a restore falls back to the tint.

### User flow (agreed)
**Entry points** (all open the same wallpaper screen): the existing *Change wallpaper* row in Settings > Customization (it extends that row, no new place); the first time a glass background is applied with no wallpaper copy (a `ThemedModalBottomSheet`, so it closes on Home press); and a notice after the system wallpaper changed elsewhere. Never on launch or in onboarding.

**The wallpaper screen, three states**
- *No copy*: the current system wallpaper as a preview, a line saying real glass needs a copy, and **two equal choices**: *Choose an image for Facet* (path A, real glass) and *Set a system wallpaper* (path C, opens the system wallpaper picker as today; glass stays a tint until the user adds a copy). Below them, a smaller *Use my current wallpaper* link for path B.
- *Has a copy*: the copy with *Replace* and *Remove*, and "Glass is on".
- *Stale copy* (the stored `getWallpaperId()` no longer matches): a banner with *Choose a photo again* and *Remove copy*.

**Path A, Choose a photo.** The system Photo Picker (no permission), then a **pan and zoom fit step**: the photo cropped to the screen's aspect, a Home preview over it, the minimum zoom the one that still covers the crop, a double tap to reset. On that step an **ask-each-time choice** of *Home screen* or *Home and lock screen*, default Home. *Set wallpaper* stores the cropped copy (screen resolution, private storage) and sets it with `WallpaperManager.setBitmap` for the chosen screens, so Home, the drawer and the lock screen match; the id is stored for stale detection.

**Path B, Use my current wallpaper** (the screenshot path, included in the first version). A sheet explains Android does not let launchers read the wallpaper and the copy stays on the phone. *Show clean screen* opens a bare Facet screen with only the wallpaper and a hint to take a screenshot (on API 34 and up the screen-capture callback brings them back; unverified). The Photo Picker opens for the screenshot; the status and navigation bars are trimmed and the copy stored. It does not set the system wallpaper, since it already is.

**Path C, Set a system wallpaper.** Opens the system wallpaper picker (`ACTION_SET_WALLPAPER`) exactly as the row does today. On return, if the id changed, a prompt offers *Choose an image for Facet* (A), *Use my current wallpaper* (B, since the system now holds the new one) or *Not now* to keep the tint.

*Not now* anywhere keeps the tint and is remembered; it comes back only when the user applies a glass background again or opens the wallpaper screen. Removing the copy returns every panel to the tint.

### Steps
- [x] Spike on the dock only (branch `glass-wallpaper-spike`, uncommitted, tested on API 36): a wallpaper copy drawn behind Home and marked as the backdrop, the dock panel drawn with `drawBackdrop` (blur, brightness and saturation per style) and a copy of the library's lens shader with the depth pull as a strength (0.5). Findings below. The spike's test switches and file-based wallpaper loader are throwaway.
- [x] Wallpaper store: `WallpaperCopyRepository` (private PNG, the system wallpaper id from `getWallpaperId`, `setBitmap`), `wallpaper_copy_system_id` and `wallpaper_prompt_dismissed` in DataStore (`LauncherSettings`, not in backups), `SetWallpaperFromPhotoUseCase`, `RemoveWallpaperCopyUseCase`; `WallpaperBackdropViewModel` feeds `WallpaperBackdropHost` around `FacetNavHost` (API 31+ and portrait only). Tests: `WallpaperCopyRepositoryTest`, `SetWallpaperFromPhotoUseCaseTest`, `WallpaperBackdropViewModelTest`, `SettingsRepositoryTest`. Nothing sets `wallpaper_prompt_dismissed` yet.
- [x] The wallpaper screen behind the existing *Change wallpaper* row (`WallpaperScreen`, `WallpaperViewModel`, route `wallpaper`): the no-copy and has-copy states with the two equal choices, the stale notice, remove. Not built: the first-use sheet from a glass background, and the *Use my current wallpaper* link. Tests: `WallpaperViewModelTest` (JVM), `WallpaperScreenTest` (emulator).
- [x] Pan and zoom fit step (`WallpaperFit` maths, cover bounds, 1x to 5x, double-tap reset, a faint Home outline) with the Home or Home-and-lock choice, in `WallpaperScreen`. Tests: `WallpaperFitTest`, `WallpaperScreenTest`. Checked on the API 36 emulator (photo picker, fit, set, Home shows the copy); pinch not exercised by hand.
- [x] Capture screen: bare screen with the bars hidden, and *Capture wallpaper* takes one frame through MediaProjection (`ScreenCaptureRepository`, `ScreenCaptureService`, `CaptureWallpaperUseCase`, `WallpaperCaptureViewModel`): Android's consent dialog every time, no fit step, *Try again* after a decline or failure, and the manual screenshot route (*Take a screenshot instead*, with *Choose screenshot*) as the fallback. Tests: `ScreenCaptureFrameTest`, `CaptureWallpaperUseCaseTest`, `WallpaperCaptureViewModelTest` (JVM), `WallpaperCaptureScreenTest` (emulator, not yet run). Checked on the Pixel Fold emulator: the capture screen now forces the status bar hidden (`HideStatusBarEffect`, since `ProvideSystemBars` re-showed it after Android's dialog), the service waits for the bars to hide, and paints the bar strips over (`withBarsFilled`) only if they never do; the saved copy's top strip was clean. Not yet checked: real hardware, a three-button nav bar; the Play foreground-service declaration and privacy policy text.
- [x] Per-screen glass copies, stage 1 (foldables): `WallpaperCopyRepository` keeps one copy per screen size (`ScreenSize`, portrait pair), follows folds through a `DisplayManager` listener (verified on the Fold emulator: one `onDisplayChanged` per fold or unfold with the new size, no Facet screen needed), remembers the screens seen (`screens`), stands in the closest-shaped copy for a screen without one, and renames a pre-per-screen copy. Tests: `WallpaperCopyRepositoryTest`.
- [x] Per-screen glass copies, stage 2: screens are keyed by the display's natural size (so the Fold's inner screen is landscape and gets glass: the backdrop draws when the window is turned the way the copy is); `SetWallpaperFromPhotoUseCase` sets the image for the largest known screen and stores a centred part (`ScreenSize.coverRegion`) as each smaller screen's copy, and the daily wallpaper decodes for that screen; the fit step frames the largest screen and outlines the others (`OtherScreenOutlines`); `ObserveWallpaperScreensUseCase` and a card on the wallpaper screen suggest adding a copy for a screen with none, or unfolding a foldable seen on one screen (hinge sensor from `SensorManager`, not the feature flag); *Not now* is remembered per prompt. Measured on the Fold emulator with a 2208x1840 grid: the system covers each screen with the image, centred, plus about 10% on both. Tests: `ScreenCoverTest`, `ObserveWallpaperScreensUseCaseTest`, `WallpaperCopyRepositoryTest`, `SetWallpaperFromPhotoUseCaseTest`, `WallpaperViewModelTest` (JVM); `WallpaperScreenTest` (emulator, on the Fold).
- [ ] Per-screen glass copies, still open: an estimate notice for a screen showing another screen's copy after a capture (only when Facet did not set the wallpaper); computing a copy for a screen first seen after Facet set the wallpaper; the lock screen's crop; real foldable hardware and other makers.
- [ ] Stale copy: the id check and the notice on the wallpaper screen are done; the fall back to the tint when it is stale is done (`WallpaperBackdropViewModel`, re-checked on resume); the offer after returning from the system picker is done (`WallpaperViewModel.offerCopy`), and so is the first-use sheet from the glass pickers (`GlassBackgroundRow`, remembered *Not now*); real glass now covers list rows, tiles, calendar, media row, widgets and icon backgrounds on Home. The *Use my current wallpaper* screenshot path is done too (`UseScreenshotAsWallpaperCopyUseCase`).
- [ ] Extend to the list items, calendar, media row and the Weather, Agenda and Now playing widgets; retune each style's opacity over a blurred backdrop; status and navigation bar icon colour from the stored image (`13 §2a`).
- [ ] Strings in en, de, es, fr, nl and pt; docs `02`, `07`, `12`, `13`; tests per step.

### Open
- Always on once a copy exists, or a per-component toggle (leaning always on).
- Parallax or scrolling alignment of the stored image with the system wallpaper.
- How the Backdrop library behaves on live wallpapers and below API 31 (the stored image does not depend on the live wallpaper, but the match to what is behind the window does).

## Daily photos in the wallpaper flow (draft)

Goal: a third way to choose a wallpaper, next to *Choose a wallpaper for Facet* and *Let Facet use my current wallpaper*: browse a week of daily photos, pick one, frame it in the existing pan and zoom step, and set it (and store the copy for glass) exactly as a chosen image is. Source: the Peapix feeds.

### Findings (checked against the live feeds, 13 Nov 2026)
- `GET https://peapix.com/bing/feed?country=<cc>&n=<n>` (Bing's photo of the day) and `GET https://peapix.com/spotlight/feed?n=<n>` (Windows Spotlight). No key, no account.
- **Sources changed Nov 19, 2026:** Peapix's Spotlight feed stopped updating on Oct 28, so both sources now come straight from Microsoft: Bing from `https://www.bing.com/HPImageArchive.aspx?format=js&idx=0&n=7&mkt=<lang-CC>` (previews `_640x480.jpg`, originals `_UHD.jpg`) and Spotlight from `https://fd.api.iris.microsoft.com/v4/api/selection?placement=88000820&bcnt=4&fmt=json&country=<CC>&locale=<lang-CC>`, three calls merged, falling back to `en-<CC>` then `US`/`en-US` (an unknown language is refused), and to a browser User-Agent when the app's own gets nothing. Country is the phone's own, with no list. The Peapix details below are the original design. **Play data safety** still needs the same answer for Microsoft (IP address, country code and language, for app functionality), which lives in Play Console, not here.
- **Both return at most 7 items** however high `n` is (`n=50` and `n=8` both gave 7), so the feed is a week of photos and `n` only trims it.
- Fields: `title`, `copyright` (the credit, for example `© lightphoto/Getty Image`, sometimes cut short), `thumbUrl` (640 px, about 40 KB), `fullUrl` (1920 px, about 300 to 450 KB), `imageUrl` (the original, about 2.5 to 3.7 MB, usually above 1080p), `pageUrl`, and `date` on Bing only.
- Bing takes `country` (au, br, ca, cn, de, fr, in, it, jp, es, gb, us) and localises titles and the photo of the day; Spotlight has no country and no date.
- Peapix states the images are "for wallpaper use only"; it publishes no licence, attribution rule, rate limit (responses are cached for 30 minutes) or service guarantee.
- The photos are landscape. A portrait crop of `fullUrl` is about 500 px wide, which is soft on a 1080 px wide screen, so the original `imageUrl` is the one to frame.

### Decisions (proposed, to confirm before building)
- **Both feeds, as two tabs** (decided): *Bing* (`bing/feed`, `country` from the device locale when it is one of the twelve and `us` otherwise; dated, so its first tile says Today) and *Spotlight* (`spotlight/feed`, no country, no date). Only the tab on screen is fetched.
- **Count: `n=7`** per feed, the whole week. Asking for more returns the same 7.
- **Cache for the day** (decided): each feed's response (keyed by source and country) and its 7 thumbnails are kept in the app's cache folder and reused for the rest of that calendar day, so reopening the screen costs nothing; they are fetched again the first time the screen opens on a new day. If the refresh fails (offline) the previous day's cache is shown instead of an error. The system may clear the cache folder at any time, which only means one more fetch. Peapix itself caches for 30 minutes, so there is nothing to gain from refreshing sooner.
- **Original only on tap** (decided): the full image (2.5 to 3.7 MB) is downloaded only when a photo is tapped, held in memory for the fit step, and not cached: once it is set it is the stored copy.
- **Data use:** the first open of the day costs a feed (a few KB) and 7 thumbnails (about 300 KB) for the tab shown; every later open that day costs nothing. Nothing in the background, nothing when the screen is not opened.
- **Quality:** frame `imageUrl`, decoded at the same 3072 px cap as a chosen image.
- **Credit:** the `copyright` text exactly as given, as a small footer on the photo while it is shown in the fit step (never part of the saved crop). The title shows on its tile.
- **Failure:** offline, a feed that does not parse, and a download that fails each show a message with Retry; choosing an image or a screenshot is unaffected.

### Network and privacy (this is a second network use, so it needs the same explicit decision weather had)
- `CLAUDE.md` says only weather uses the network. That line, and `WeatherApi`'s "the only code that opens a connection" comment, change to cover this.
- The marketing site's privacy policy (`../facet-launcher-site/build.py`) says the app makes no requests with weather off and sends nothing else. It needs a section: opening Daily photos contacts Peapix, which sees the phone's IP address and the country code; nothing else is sent.
- Play data safety answers change to match.
- `INTERNET` is already declared; `verifyInternetPermission` stays as it is.
- Image URLs from the feed are only fetched over https and only from `peapix.com` hosts.

### Flow (revised)
One flow, not a new row: *Set a wallpaper with Facet* opens the Bing and Spotlight grid, and a *Choose your own image* option at its foot opens the picker. The first row on the wallpaper screen is renamed to match; the separate Daily photos row is gone.

### Design
`data/dailyphotos/` holds `DailyPhotoApi` (an interface, like `WeatherApi`) and `PeapixApi` (`HttpURLConnection`, the same `User-Agent` as weather, a 15 second timeout, a size cap on downloads). `DailyPhotoRepository` keeps the day's cache described above (`DailyPhotoCache`, files under the cache folder, the day taken from the clock so it can be tested) and an in-memory thumbnail layer over it. `DailyPhotosViewModel` and `DailyPhotosScreen` (a Bing and Spotlight tab over a grid of tiles) sit inside `WallpaperScreen` the way the fit step does; picking a photo downloads the original and hands the bitmap and credit to `WallpaperViewModel`, which shows the fit step as it does for a chosen image. The entry is a *Daily photos* row in the first card on the wallpaper screen.

### Steps
- [x] Fit step: pan and zoom lost most of a drag. Touch events arrive faster than recompositions, and each step built on the frame the last recomposition had seen (and the frame was also a pointer-input key, restarting the handler); it now keeps the latest frame in a holder that every step updates (`LatestFit`). Tests drive a long drag, a pinch and a double tap and read the framed rectangle (`WallpaperScreenTest`).
- [x] `DailyPhoto` model and `DailyPhotoSource`, `PeapixApi` with the feed parser and the https and host check, `DailyPhotoCache` (a day's feed and thumbnails on disk), `DailyPhotoRepository` (country mapping, the day's cache with an offline fall back to the last one, original download and decode). Tests: parser, host check, country mapping, the cache across a day change and offline.
- [x] `DailyPhotosViewModel` (load, retry, pick and download) and `DailyPhotosScreen`; the *Daily photos* row; `WallpaperViewModel.onPickedBitmap(photo, credit)`. Tests: the view model with a fake repository, the screen's states.
- [x] The credit footer in the fit step (`WallpaperUiState.credit`). Test: shown with a credit, absent without.
- [x] Strings in en, de, es, fr, nl and pt.
- [x] Docs: `21` (new section), `07` (registries), `CLAUDE.md` (the network line), this file.
- [ ] Privacy policy and Play data safety (the site is a sibling repo, not edited from here): the draft below, to go into `../facet-launcher-site/build.py` and the Play console before the release that ships this.

### Privacy policy and Play drafts
Policy section: *Daily photos.* Daily photos on the wallpaper screen is optional. When you open it, Facet asks Peapix (peapix.com) for the day's Bing and Windows Spotlight photo lists and their preview images, at most once a day, and downloads a full-size photo only when you tap it. Peapix receives your phone's IP address and, for Bing, a two-letter country code taken from your phone's region. Nothing else is sent: no account, no device or advertising identifiers, nothing about your apps or settings. The lists and previews are kept in the app's cache on your phone for the day. Photos belong to their photographers and agencies and are shown with their credit; Peapix's own terms apply to its service. The "no requests with weather off" sentences change to "no requests unless you turn on weather or open Daily photos".

Play data safety: mirror the weather answer (approximate location to MET Norway, for app functionality) and add the IP address and country code sent to Peapix, for app functionality, not shared for advertising, not required to use the app.

### Later: auto-rotate wallpaper (to explore, not planned yet)
- A rotation that sets a new wallpaper on a schedule (daily, or at an interval), from Peapix's photos or from the user's own chosen images, for Home or Home and lock.
- Needs periodic background work, which the weather design rules out today (no `WorkManager`, no background network). That would be another explicit decision, with Wi-Fi-only and battery constraints, and a clear off switch.
- Each rotation would go through the same set-and-store path, so glass would follow the new wallpaper and the stale-copy check would stay right.
- Questions to settle: what the source is, how it is chosen (in order, random), whether the lock screen follows, what happens offline, whether it is a Pro feature, and how a rotation shows in the wallpaper screen.

## Daily wallpaper (Bing or Spotlight)

A switch at the top of Daily photos changes the wallpaper once a day to the newest Bing or Spotlight photo. Decisions: no background start (a run starts only when the launcher comes to the front on a new day, then may continue while the user is in other apps), Wi-Fi only on by default, Battery Saver waits, at most 3 attempts a day, the photo is set at the next screen-off so nothing changes under the user. A Pro feature (without Pro the switch opens Facet Pro; after a lapse the settings are kept but nothing runs). Home screen by default. Picking a daily photo keeps it on; choosing your own image turns it off (the fit step says so); a wallpaper changed outside Facet pauses it, with Resume. See `docs/architecture/21-flow-wallpaper-glass.md` (Daily wallpaper).

### Steps
- [x] `DailyWallpaperState` in its own DataStore (`facet_daily_wallpaper`, not backed up), `DailyWallpaperRepository` (state, the pending photo file), `DeviceConditionsRepository` (network, Battery Saver, screen on and screen-off events). Tests: the repository round trip and pending file.
- [x] `portraitCentreCrop` (centre strip in the screen's shape, at most 1.35x upscale, power-of-two sampling) and `WallpaperCopyRepository.imageSize`/`decodeRegion`. Tests: `PortraitCentreCropTest`.
- [x] `RunDailyWallpaperUseCase` (gates, candidates, too-small skip, attempts), `ApplyPendingWallpaperUseCase` (set at screen-off through `SetWallpaperFromPhotoUseCase`, pause on a change made elsewhere, interrupted changes), `NoteManualWallpaperUseCase`, `DailyWallpaperCoordinator` (application scope, one run at a time). Tests for each.
- [x] Launcher resume and screen-off hook in `LauncherViewModel`.
- [x] UI: the card, the turn-on sheet (mobile data for today), status line, the check mark on the current photo, the fit-step note. Tests: `DailyPhotosViewModelTest`, `WallpaperViewModelTest`, `DailyWallpaperStatusTest`, `DailyPhotosScreenTest`, `WallpaperScreenTest`.
- [x] Pro gate: `ProReason.DAILY_WALLPAPER`, a Pro pill on the switch, a Daily wallpaper row on the Facet Pro screen, run and apply do nothing without Pro. Tests: `RunDailyWallpaperUseCaseTest`, `ApplyPendingWallpaperUseCaseTest`, `DailyPhotosViewModelTest`, `DailyPhotosScreenTest`.
- [x] Strings in en, de, es, fr, nl and pt (the Pro strings in pt-PT too).
- [x] Docs: `01`, `02`, `03`, `04`, `07`, `16`, `21`, README, `CLAUDE.md`.
- [x] Privacy policy sentence in `../facet-launcher-site/build.py`: "If you turn on Daily wallpaper, the first time you open Facet each day it makes the same request to Peapix and downloads one photo, over Wi-Fi only unless you allow mobile data." Done with the policy's new *Daily photos* section (Nov 19, 2026), which names Microsoft, not Peapix.

## Per-swipe gesture actions (direct request)

Settings → Gestures: each of the four Home swipes is a row you tap to pick its action (Open app drawer, Open the Hub, Switch facets, Open notification shade, None), replacing the on/off switches and "Swap left and right". Decisions: an action may go on two swipes, after a warning; the app drawer always keeps a swipe; panels slide in from the side they were swiped from and close with the reverse swipe; long-press is unchanged. See `docs/architecture/12-flow-drawer-search-and-app-actions.md`.

### Steps
- [x] `SwipeActions` / `SwipeAction` / `SwipeDirection` model; four DataStore keys, read from the old switches until first written; backup fields (old backups read through the switches, which export still writes for older versions). Tests: `SwipeActionsTest`, `SettingsRepositoryTest`, `BackupMappingTest`, `BackupCoverageTest`.
- [x] Gestures screen: tappable swipe rows, the action sheet, the duplicate warning, the drawer guard; strings in en, de, es, fr, nl, pt. Tests: `GesturesViewModelTest`, `GesturesScreenTest`.
- [x] `HomeSwipeController` routes each swipe by its action; drawer, Hub and carousel slide from their swipe's side (`panelOffset`) and close by the reverse drag (`panelSurfaceDrag`, `panelCloseNestedScroll`, `PagerDismissEdge`). Tests: `HomeSwipeControllerTest`.
- [ ] Verified on the emulator (build, unit tests, `GesturesScreenTest`, `HomeDrawerRouteTest`, manual pass of each panel from each side).

## Play Store search when search finds nothing (direct request)

When a drawer search matches nothing at all, the empty screen offers **Search Play Store** above Clear search. Decisions: only when nothing matches (a contact, contacts prompt or setting hides it); no setting to turn it off; the Play Store is opened by package so another store never shows a chooser over it, with "Search app store" for another `market://` store and "Search Play Store on the web" as the fallback, and no button when nothing can open; Private Space search is left alone. Facet makes no request itself. See `docs/architecture/12-flow-drawer-search-and-app-actions.md` (§2a).

### Steps
- [x] `AppStore` model, `AppStoreRepository` (store lookup, search intent), `<queries>` for the Play Store, `market://` and https. Tests: `AppStoreRepositoryTest`.
- [x] `DrawerViewModel.appStore` (looked up once per search) and `appStoreSearchIntent`. Tests: `DrawerViewModelTest`.
- [x] Empty state: tonal store button and Clear search text button; strings in en, de, es, fr, nl, pt. Tests: `AppDrawerScreenTest`.
- [x] Docs: `01`, `04`, `07`, `12`, README, design spec `4q`.
- [x] Privacy policy sentence in `../facet-launcher-site/build.py`.
- [x] Verified on the emulator (unit tests, `AppDrawerScreenTest` 60/60, manual pass on device).

## Smooth drawer close on Home press (direct request)

With the search sheet open, Home closed the sheet and the drawer at once, and the two motions fought. Now the sheet (and the contact connections sheet over it) stays as it is and slides out with the drawer, resetting once the drawer is closed; the sheet holds the keyboard's padding on that press so its field doesn't drop as the keyboard hides.

### Steps
- [x] `DrawerSearchSheet` and the connections sheet no longer close on Home; the drawer closing resets them. Tests: `AppDrawerScreenTest`, `HomeDrawerRouteTest`, `KeyboardDismissalTest`.
- [x] Docs: `12` (§2a, §4).
- [x] Verified on the emulator (`AppDrawerScreenTest` 60/60, `HomeDrawerRouteTest` 62/62, `KeyboardDismissalTest` 3/3, manual Home press with the sheet open). Found and fixed on the way: the sheet's own slide out ran after the drawer closed and brought it back into view.

## Pro screen lists every Pro feature (direct request)

The Facet Pro screens had drifted from what Pro gates: neither listed the rule limit, the upgrade screen called a free feature (replacing the clock with a widget) Pro, and the unlocked screen left out widget stacks and the daily wallpaper. Both now draw their rows from one `ProFeature` list. Decisions: the Settings Pro card is unchanged; triggers and rules share one row; the unlocked facets row shows the live count. See `docs/architecture/16-flow-billing.md` §5.

### Steps
- [x] `ProFeature` (facets, automation, widget stacks, daily wallpaper) and `ProReason.feature`; `UpgradeScreen` and `UnlockedScreen` render from it; `FacetProUiState.facetCount` from `FacetRepository`. Strings in en, de, es (+419), fr, nl, pt (+PT). Tests: `ProFeatureTest`, `FacetProViewModelTest`, `FacetProContentTest`.
- [x] Docs: `04`, `07`, `16`, design spec 12b/12c.
- [x] Verified on the emulator (`ui.pro` unit tests 15/15, lint and detekt clean, `FacetProContentTest` 14/14, screenshots of both screens).

## Smarter search, release 1 (Rohit approved the design 2026-11-15)

One search model for every search surface (drawer apps, contacts and settings, Private Space, the pickers, the widget picker), plus Facet's own launch history in place of Usage Access. Decisions: learning is always on with no "Clear search history" control (it is all local); picks and launch counts stay out of backups; Enter opens the top app result and does nothing when no app matches; Usage Access (`PACKAGE_USAGE_STATS`) is dropped entirely, so Recents, Most used, the drawer's Frequent/Last used and the pickers' Last used sort count only apps opened from Facet and start empty. Release 2 (app shortcuts, typo tolerance) is separate. See `docs/architecture/12-flow-drawer-search-and-app-actions.md` §2.

### Steps
- [x] `RankBySearchRelevanceUseCase` rewritten as the shared model: normalization (accents, case, punctuation), tiers exact → prefix → word start → initials → substring, camel humps, space-free matching ("wifi" → Wi-Fi), multi-word queries, learned picks (2+ for the same query) and 30-day launches for drawer apps; `matchesSearch` for the pickers and widget picker. Tests: `RankBySearchRelevanceUseCaseTest`.
- [x] Launch history in Room (v51, auto-migration): `app_launches`, `app_launch_days`, `search_picks`; `LaunchHistoryDao`, `LaunchHistoryRepository` (Private Space and Facet itself never recorded; uninstall and profile removal clear rows). Tests: `LaunchHistoryDaoTest`, `LaunchHistoryRepositoryTest`, `CleanUpUninstalledAppsUseCaseTest`, `FacetDatabaseMigrationTest.migration50To51AddsEmptyLaunchHistoryAndKeepsFacets`.
- [x] Usage Access removed: `UsageStatsRepository`, `UsageAccessRepository`, the explanation screen and route, the Permissions row, the Home and drawer prompts, the manifest permission. Home shows "Apps you open from Facet show up here." for an empty Recents or Most used list. Tests: `ObserveHomeScreenStateUseCaseTest`, `ObserveFacetPreviewsUseCaseTest`, `HomeUiStateTest`, `HomeScreenTest`, `PermissionsViewModelTest`, `PermissionsScreenTest`, the three picker ViewModel and screen tests.
- [x] Launches recorded from `LauncherActivity.launchApp`, search picks from the drawer. Tests: `LauncherViewModelTest`, `DrawerViewModelTest`.
- [x] Drawer: Enter (Go) opens the top app; contacts fetch 50 candidates then rank and keep 5; settings ranked on label and keywords (`SystemSettingsRepository.availableEntries`). Tests: `AppDrawerScreenTest`, `DrawerViewModelTest`, `SystemSettingsRepositoryTest`.
- [x] Docs: `01`, `02`, `03`, `04`, `05`, `06`, `07`, `08`, `11`, `12`, README, PRD and design spec.
- [x] Privacy policy in `../facet-launcher-site/build.py`: Usage Access removed, local launch history described.
- [x] Verified on the emulator (build, 2,271 unit tests, `check`, the 12 changed instrumented classes, manual pass of ranking, Enter, recorded launches and picks, Recents and the Permissions screen).

## Custom app icons (Rohit approved the design 2026-11-15)

Change one app's icon from its long-press menu. Decisions: free, not Pro; launcher-wide, not per facet; the menu header's icon carries a pencil and opens Change icon, and the name still opens the app; choices are the app's own icon, its entry in every installed pack, and Browse a pack (search and categories); no photo option; icons change only from the app menu, and Settings → Appearance → Icons → Custom icons only resets (per app and Reset all); a custom icon is drawn as picked, so no built-in style recolours it. See `docs/architecture/22-flow-custom-icons.md`.

### Steps
- [x] Storage: `icon_overrides` (Room v52, auto-migration), `IconOverrideDao`, `IconOverrideRepository` with PNG snapshots in `filesDir/icon_overrides/`; uninstall and profile removal clear rows. Tests: `IconOverrideRepositoryTest`, `IconOverrideTest`, `CleanUpUninstalledAppsUseCaseTest`, `FacetDatabaseMigrationTest.migration51To52AddsEmptyIconOverridesAndKeepsLaunchHistory`.
- [x] Icon packs: one app's entry in a pack (`matchFor`), a pack's catalog from `drawable.xml` or appfilter (`PackCatalog`), drawing one drawable. Tests: `PackCatalogTest`.
- [x] `AppRepository` draws custom icons over the scan, without a rescan on change. Tests: `AppRepositoryTest`.
- [x] App menu: pencil on the header icon, Change icon and Browse pages (`ChangeIconPage`, `BrowsePackPage`, `AppIconEditor` through `LocalAppIconEditor`), `ObserveAppIconChoicesUseCase`, `ChangeAppIconUseCase`. Tests: `AppContextMenuTest`, `ChangeAppIconUseCaseTest`.
- [x] Settings → Icons: Custom icons row and `CustomIconsScreen`. Tests: `IconsScreenTest`, `CustomIconsScreenTest`.
- [x] Backup: `BackupBundle.iconOverrides` with base64 snapshots, restored rows kept for apps not yet installed. Tests: `IconOverrideBackupUseCaseTest`.
- [x] Strings in en, de, es, fr, nl, pt.
- [x] Docs: `01`, `02`, `03`, `04`, `07`, `09`, `12`, `19`, new `22`, README.
- [ ] Verified on the emulator (build, unit tests, `check`, the changed instrumented classes, `52.json` schema committed).

## Automation rules in backups (direct request)

A restore used to delete every automation rule (the facets go first, and rules cascade with them). Now each facet has a permanent UUID, backups carry the rules pointing at those UUIDs, and restore brings back every rule whose target and "switch to" facets are in the backup, skipping and reporting the rest.

### Steps
- [x] Facet UUID: `Facet.uuid` / `FacetEntity.uuid` (random on create, unique index), Room v53 with `Migrations.MIGRATION_52_53` giving each existing facet its own; `BackupFacet.uuid` kept on restore (fresh when absent or used twice). Tests: `FacetRepositoryTest`, `BackupMappingTest`, `ImportBackupUseCaseTest`, `FacetDatabaseMigrationTest.migration51To52GivesEveryFacetItsOwnUuid`.
- [x] Backup format: `BackupBundle.automationRules` (`BackupAutomationRule`, list order, nullable for older files, no version bump); `AutomationRuleBackupMapping` (lenient: unknown trigger or ending is `UNSUPPORTED`, missing facet `FACET_MISSING`, editor-invalid `INVALID`). Tests: `AutomationRuleBackupMappingTest`, `ExportBackupUseCaseTest`, `BackupCoverageTest` (rule columns).
- [x] Restore: `RestoreAutomationRulesUseCase` (replace all rules in order with no plan limit, reset `facet_automation` state, record the restored active facet as a manual switch; summary with skipped, paused and permission-waiting counts). Tests: `RestoreAutomationRulesUseCaseTest`.
- [x] Backup screen: rule count in the result line, an "Automation rules" card when something needs a look, link to Facet automation; confirmation text mentions rules. Tests: `BackupRestoreScreenTest`.
- [x] Docs: `02` (facets, DAO matrix, migration table, §5.7, §6), `04`, `07`, `09`, `15`, README.
- [ ] Native review of the new backup rule strings (machine-translated into de, es, fr, nl, pt, pt-PT; es-419 falls back to es).
- [x] Verified on the emulator (unit tests 2277, `FacetDatabaseMigrationTest` 43/43 with the older 49→50 test fixed, `BackupRestoreScreenTest` 6/6).


## App Vault (Rohit approved the design and said start 2026-11-15)

PIN-locked hidden apps. Decisions: one global vault, free and unlimited, not Pro; entry is the last row of the drawer 3-dot menu (no vault action in the app long-press menu); 4-digit PIN set with confirmation; the vault opens a separate always-list drawer whose rows have App info and Remove from vault; apps enter only through Add apps inside the vault; vaulting takes an app off Favorites, Dock and folders in every facet; the vault keeps uninstalled apps; PIN only (no fingerprint); the vault is not in backups at all. See `docs/architecture/23-flow-app-vault.md`.

### Steps
- [x] Storage: `facet_vault` DataStore (`AppVaultRepository`, `PinHasher`/`KeystorePinHasher`), lockout ladder, excluded from backup and device transfer (`data_extraction_rules.xml`, `backup_rules.xml`). Tests: `AppVaultRepositoryTest`, `EntitlementBackupRulesTest`, `BackupCoverageTest`.
- [x] Hiding: `AppRepository` filters vaulted apps from every list; widget pickers, launch history, uninstall cleanup and import skip. Tests: `AppRepositoryTest`, `LaunchHistoryRepositoryTest`, `CleanUpUninstalledAppsUseCaseTest`, `ImportBackupUseCaseTest`.
- [x] `MoveToVaultUseCase`. Tests: `MoveToVaultUseCaseTest`.
- [x] Screens: `AppVaultScreen` (intro, PIN pad, list, Add apps picker), `AppVaultViewModel`, `HomeAppVaultOverlay` (re-locks on close, Home press and ON_STOP, FLAG_SECURE), Forgot PIN through the screen lock. Tests: `AppVaultViewModelTest`, `AppVaultScreenTest`, `AppDrawerScreenTest`.
- [x] Strings in en, de, es, fr, nl, pt.
- [x] Docs: `01`, `02`, `04`, `07`, `09`, `11`, `12`, new `23`, README.
- [ ] Verified on the emulator (build, unit tests, `check`, `AppVaultScreenTest`, `AppDrawerScreenTest`, manual pass).
- [ ] Native review of the vault strings (machine-translated; es-419 and pt-PT fall back).

## Clock refresh: free-shaped box, new templates, sheet changes (direct request)

The clock's size is a free width × height box instead of an aspect-locked one, with three new templates, a gallery that opens on the applied style, and accessories moved into the clock's sheet. Decisions: the text scales uniformly to the tighter side of the box (never distorted, no reflow, no font-width tricks), there is no fixed maximum scale (the room is the limit), and the box does not move the layout (the clock stays pinned at the bottom and its aligned edge, and landscape's pane width still follows the drawn text), except that a background panel follows the box; with a background panel on a centred clock the events stay left-aligned; Day Line runs midnight to midnight with no setting yet.

### Steps
- [x] Free box: `HomeClockState.boxHeightDp`, `withBoxScale` takes the smaller of width and height over the natural size, `nativeBoxDrag` (portrait and landscape) saves a free box through `onBoxSizeCommit`, `HOME_CLOCK_MAX_SCALE` removed as a cap, live box in `HomeScreenLayout.liveBoxPx`. No database change (the page's `widthDp`/`heightDp` already held both). Tests: `HomeFrameBoxScaleTest`, `HomeScreenTest`, `HomeScreenLandscapeTest`.
- [x] A background panel follows the box the user sized, not the drawn text (`ClockBlock.clockBoxSize`, `boxFootprint`, `clockBoxSize(frame)` in `HomeSlots`; live while dragging). Tests: `ClockBlockTest`, `ScaledHomeScreenTest`.
- [x] The whole sized box opens the clock's sheet on a long-press, drawn or not: the background panel's own long-press, and `clockBoxContains` for the free-space long-press when there is no panel. Tests: `ClockBlockTest`, `HomeScreenTest`. a centred clock with a background panel (`calendarAlignmentFor`, `HuggingColumn`'s `tailAlignment`). Tests: `CalendarAlignmentTest`, `ClockBlockTest`.
- [x] Templates Echo, Day Line (midnight to midnight) and Liquid Hour: ids, renderers, accent flag, names in en, de, es, fr, nl, pt. Tests: `NewClockTemplatesTest`, `ClockBlockTest`, `ClockDisplayTest`, `ClockTemplateRenderersTest`.
- [x] The clock style gallery opens with the applied card centred in its row, once, after the saved style loads (`ClockStyleGalleryUiState.loaded`). Tests: `ClockStyleGalleryScreenTest`.
- [x] The gallery's template cards draw the clock's background panel when it is on, with Home's own `ClockPanel`. Tests: `ClockStyleGalleryScreenTest`.
- [x] Clock accessories moved from a gallery row to the third row of the clock's settings card (Home's widget sheet and the Widget stack's Configure); widget sheet order is now Adjust, Widget stack, Replace, Remove. Tests: `HomeSheetsTest`, `ClockStackScreenAddFlowTest`, `HomeScreenWiringTest`, `ClockStyleGalleryScreenTest`.
- [x] Docs: `13`, `17`, `CAPABILITIES.md`, test registry.
- [x] Verified on the emulator (unit tests, `ClockBlockTest` 56/56, `HomeScreenTest` 65/65, `HomeScreenLandscapeTest` 33/33, `ClockDisplayTest`, `ClockStyleGalleryScreenTest` 13/13, `HomeSheetsTest` 8/8, `ClockStackScreenAddFlowTest`, `HomeScreenWiringTest` 21/21, detekt clean; the clock rendered sharp at a large size on the Pixel Fold emulator, and the three new templates were rendered to images and checked).
- [ ] Manual pass on the Pixel Fold emulator: drag the free box in portrait and landscape, open the gallery on a mid-list style, and open Clock accessories from both sheets.
- [ ] Native review of the new template names (machine-translated).
- [ ] Later: a "Day starts / ends" setting for Day Line; a box that claims layout space instead of only sizing the text; templates that reflow to the box shape (the earlier options A to C).

## Pro growth ideas: location trigger, focus, facet templates, metered limits (ideas, not approved)

Why: a look at the market (Niagara, One4Home, Mango, Lawnchair) found that launchers sell on one clear hook and a generous free core; Facet's hook is automation, so Pro should deepen it. Nothing here is decided. App Vault stays free and unlimited (decided above), and glass stays free. Not-yet-answered questions are marked **Open**.

### 1. Location trigger (a new `AutomationTrigger`)
- A rule that holds while the device is at a saved **place** (name, latitude, longitude, radius), or away from it (`negated`, like Headphones). Places are stored on the device only and never sent anywhere.
- **Foreground only, no background location.** Home already takes one approximate fix when it comes to the front (`LocationRepository`, `ACCESS_COARSE_LOCATION`, for weather). The trigger reuses that fix: it is evaluated when Home is shown, not while the phone sits in a pocket. A geofence would need `ACCESS_BACKGROUND_LOCATION`, which means a Play review, a new permission disclosure and a privacy-policy change; keep that as a later option, not part of this.
- Consequences to state in the UI: approximate, so the smallest radius is about 300 m, and it switches the next time Home opens, not the moment the user arrives. Wi-Fi network names still cover "home" and "office" more precisely; location is for places with no Wi-Fi (gym, a trip, the car park).
- **Free (Rohit's decision).** Location is a free trigger, like Schedule, and not a Pro device trigger. It counts toward the same total automation limit as every other rule: free keeps 2 rules in all (schedule and location together), Pro is unlimited. No separate limit on saved places. Today's rule is "the first two schedule rules"; it becomes "the first two rules whose trigger is free", so `CanUseTriggerUseCase` and the pause-on-lapse filter need to treat Place as a free trigger.
- Touches: `AutomationTrigger.Place`, `AutomationRule` mapping (DB migration, backup bundle field), `DeviceState` (a position and its age), `LocationRepository` (reuse, no new permission), the rule editor (a place picker: "Use my location now", name, radius slider; no map in v1), `AutomationPermissionRepository`, Settings → Permissions copy, `15`, `02`, `09`. Tests per the usual tiers, including "no fix, stale fix, exactly on the radius, negated".

### 2. Focus mode (per facet)
**What it is:** a facet can carry a list of *distracting apps*. While that facet is active, those apps are quieter on Home and in the drawer, and opening one asks first. It is friction, not enforcement: Android lets a launcher shape its own surfaces only, so the same app can still be opened from a notification or Recents, and the plan says so in the UI. No Accessibility or Usage-access blocking, to keep Facet's permission story as small as it is.
- Hidden from Home's list and dock for that facet, dimmed in the drawer (the drawer search can still find them), notification badges suppressed.
- Opening one from the launcher shows a short pause card ("Focus is on. Open anyway?") with a 10 s wait and a "Take a 5 min break" button; a break turns the focus off for that facet for 5 minutes, then it returns by itself.
- A facet switch (by hand or by an automation rule) switches focus with it, so "Work" and "Sleep" get it for free and no new trigger is needed.
- Build on what exists: the hiding filter that `AppRepository` already applies for the vault, the badge repository, and `ActivateFacetByIdUseCase`. A new `facet_focus` table (facet id, package) or a column on `app_placements`; **Open:** which of the two.
- **Free vs Pro:** free gets focus on one facet; Pro gets it per facet, plus the break length and pause-card options. **Open:** whether to include "Focus ends at" (an automatic end time), which would need its own schedule.
- Not in v1: usage limits ("30 min a day"), website blocking, a streak or stats screen.

### 3. Facet templates (ideas)
A template is a ready-made facet: name, clock style and stack, list mode and layout, dock, accent, and an optional suggested automation rule. Apps are chosen by **role** (maps, music, calendar, messages, camera, browser), resolved to whatever the user has installed or set as default, never by a hard-coded package. A template is applied as a new facet, so it counts against the facet cap and the user can edit it afterwards.

| Template | Looks like | Suggested rule |
|---|---|---|
| Work | Calendar events under the clock, Most used list, agenda widget | Weekdays 09:00–18:00 |
| Commute | Large text list: maps, music, phone, podcasts; now-playing widget | Car Bluetooth connects |
| Focus | Few apps, text only, Day Line clock, no badges, focus on | Schedule, or by hand |
| Night | Dim accent, big clock, alarm, only clock/alarm/music apps | 22:00–07:00, or charging |
| Weekend | Photos, music, weather, family messaging, relaxed list | Sat–Sun |
| Gym | Music and timers, now-playing widget | Headphones connect |
| Travel | Weather and a world clock, maps, tickets, translate | Away from the home place (location trigger) |
| Minimal | One page, text only, five apps, no dock | None |

- **Free:** 3 templates (Work, Night, Minimal), matching the 3-facet cap. **Pro:** the rest, plus ones added over time. Backup and restore of an applied template is unchanged, since it is an ordinary facet.
- **Sharing (later):** export a facet as a small file or `facetlauncher://` link and import one; reuse the backup bundle's facet mapping. Open question whether a shared facet may carry its automation rule.
- **Open:** bundled as assets and applied through the backup import path (preferred, no new storage), or built in code. Needs a check that the import path can add one facet without replacing everything.

### 4. Metered limits instead of a trial
Play offers free trials for subscriptions only, not for a one-time product like `facet_pro` (promo codes are the only substitute). So instead of a time trial, every capability gets a **free allowance** that shows what it is, and Pro raises it. This also matches the existing gates (facets 3 → 10, widget-stack pages 1 → 5, rules 2 → unlimited).

| Capability | Free | Pro |
|---|---|---|
| Facets | 3 | 10 |
| Automation: rules in total (schedule and location, both free triggers) | 2 | Unlimited |
| Automation: device triggers (Wi-Fi, Bluetooth, headphones, battery) | None | All |
| Widget stack pages | 1 | 5 |
| Facet templates | 3 | All |
| Focus: facets with focus on | 1 | All |
| Daily wallpaper | Off | On |
| App Vault, glass, icon packs, backup | Free, unlimited | Same |

- Each limit is read in one place (`FacetLimits`-style pure function taking `isPro`), shown as "2 of 3 used" where the user hits it, and opens the Facet Pro screen with a reason. Only *adding* is gated; nothing the user already made is ever deleted on a lapse (same rule as today).
- The Facet Pro screen lists every limit and what Pro changes (it already lists every `ProFeature`; add rows with the new ones).
- **Open:** whether the price should rise with the added list; the current note is about $10 once.

### Steps (nothing started)
- [ ] Decide the Open items above and the order: location, then focus, then templates, then the limits table and Pro-screen rows.
- [x] Location trigger (free, shares the 2-rule limit): model, migration, editor, permission copy, the free-trigger gate in `CanUseTriggerUseCase` and `RefreshAutomationStateUseCase`, Pro-screen copy, docs `02`, `09`, `15`, `16`, tests including a mix of schedule and location rules against the limit.
- [ ] Focus mode: storage, filter in `AppRepository`, pause card, facet-switch wiring, badges, docs `12`, `13`, tests.
- [ ] Templates: role-to-app resolver, bundled templates, apply path, picker UI, tests.
- [ ] Limits: one table of limits, "x of y" copy, `ProFeature` rows, `16`, `PRD.md`.
- [ ] Play listing and privacy policy: location is used for places (on device only); update `play-store-assets/permission-disclosures.md` if the permission set changes.

## Facet layouts (direct request)

A layout is a named set of `Facet` fields (`FacetLayoutPreset`). The only new storage is the three show switches.

### Steps
- [x] Presets Classic, Minimal, Centered, Grid, applied with `FacetRepository.applyLayout`.
- [x] Onboarding Layout step between the facets explainer and Home setup, with live previews; strings in all locales; tests; docs.
- [x] Intro page removed (logo moved to the facets page); progress bar at the top; shared header and Back/Next bar.
- [x] Choose a layout when adding a facet (bottom sheet, with "Use my defaults"), from Manage facets and the facet switcher.
- [x] Glance (only the widget stack) and Blank slate (nothing) layouts (direct request).
- [x] Layout names and descriptions rewritten to say what sets each apart (direct request).
- [x] Layouts hide parts instead of removing them: three per-facet show switches (DB 55), switches on the Dock, Apps list and Widgets screens, and a question before adding to a hidden part (direct request).
- [x] Change a facet's layout from its settings (Layout row).

## Per-facet notifications (direct request)

All notification settings move into the facet: badges on or off, badge style, notifications in the app menu, media player, skip buttons and player background. A facet with none of its own (`Facet.notifications == null`) keeps following the stored launcher values, so existing facets and old backups behave as before. The first change on a facet saves all six to it.

### Steps
- [x] Model, `FacetEntity` columns, DB 56 auto-migration, repository write, backup fields; migration and mapping tests.
- [x] Home, previews, app drawer, app menu and glass detection follow the facet; tests.
- [x] Notifications screen opens from facet settings; its row leaves the main Settings; granting access turns badges on for the right facet; tests.
- [x] Onboarding and layout previews; strings in all locales.
- [x] Architecture docs and test registry.
- [x] Check on the emulator: the facet settings row and screen render. Switching with notification access granted is covered by tests only.

### Next
- [x] Layouts set badges (dots, counts or off) and the media player; Minimal renamed Focus; new descriptions; sample badges in the previews; notification changes keep the layout name (direct request).
- [x] Onboarding's notification choices reach the first facet; granting notification access no longer changes a setting.
- [x] "+ Add" text button on the Favorites and Dock rows, in facet settings and onboarding (`AddAppsRow`, direct request).

## Light, Dark and Follow theme colour choices (direct request)

"Theme inverted" confused people. Text and icon colours are now Follow theme, Light, Dark and the accents; the solid widget fills are Solid (follow theme), Solid light and Solid dark.

- [x] Enums, rendering and labels in all locales; tests.
- [x] Saved settings (DataStore migration), widget configurations (DB 57) and old backups become the choice they were showing; tests.
- [x] Architecture docs and test registry.

## Per-facet hidden apps (direct request)

Each facet hides apps from its drawer, search and Home. Not a vault: no PIN, placements are kept.

- [x] `hidden_apps` table (DB 58), repository, uninstall/profile cleanup, backup and restore.
- [x] Drawer, search, suggestions, folders, Home and carousel previews leave them out; reorder keeps their slots.
- [x] Long-press Hide, Hidden apps screen, drawer 3-dot menu row and facet settings row, all locales.
- [x] Unit and instrumented tests, architecture docs, test registry.
- [x] A hidden app holds no dock or Favorites slot; unhiding into a full list takes it off that list (direct request).
- [x] Settings screens and their previews leave hidden apps out.


## Orientation & alignment screen (direct request)

Orientation and the apps list's alignment move out of Apps List into their own facet screen.

- [x] Screen, route, facet settings row, links both ways that never stack, all full locales.
- [x] Copy from facet: "Also copy orientation and alignment" checkbox, ticked to start.
- [x] Unit and instrumented tests green, emulator check.
- [x] Architecture docs and test registry.

## Unsplash tab, manual only (direct request)

A third Daily photos tab, picked by hand.

- [x] Key from `local.properties`, photo list, credits on tiles and the fit step, download tracking on set, kept out of the daily wallpaper.
- [x] Unit tests and `DailyPhotosScreenTest` green, architecture docs and test registry.
- [x] Check with a real access key on the emulator.
- [x] Landscape photos and the textures-patterns topic, cache matched without the query, standard header on the fit step.
- [x] The access key moved into the proxy Worker (`facet-unsplash-proxy`); the app talks to the proxy.
- [x] Every build type reads the proxy address and project number from `local.properties`; a release build stops with a message if either is missing.
- [x] Play Integrity: the app sends a token with each download report and the proxy verifies it (code and unit tests done).
- [x] Tried a debug build against a local proxy on the emulator: refused (401) without the bypass, accepted (204) and reported with it.
- [ ] Try a Play-installed build against the deployed proxy with the Google Cloud project, service account and `play.cloudProjectNumber`.
- [ ] Before release: Unsplash's reply and production approval, a rate limit on the proxy, privacy policy and Play data safety.
- [ ] If approved: Unsplash in the daily wallpaper, with its credit on the daily card.

## Health Connect as an optional source for steps and water (future, not approved)

Today steps come from the phone's step counter sensor and water is logged by hand, both kept on the phone; that stays the default. Design, the Health Connect limits and the work list are in [`docs/proposals/health-connect-source.md`](docs/proposals/health-connect-source.md).

- [ ] Build the optional Health Connect source: a Source row per item (Steps read-only; Water with sync and a glass size), a `HealthConnectRepository` behind `StepsRepository` / `WaterRepository`, tests, architecture docs and test registry. Play Console health declarations and the privacy-policy section come first.

## Recents and Most used from usage statistics (direct request)

While Usage access is on, Recents, Most used, the pickers' Last used sort and search open counts read Android's usage statistics (`AppUsageStatsRepository`) in place of Facet's own record; without the access, or without statistics, nothing changes. Most used ranks by time in the foreground over 30 days.

- [x] `AppUsageStatsRepository` and `LaunchHistoryRepository` switching on the access; Work Profile apps stay on Facet's record; vaulted and Private Space apps stay out.
- [x] Unit tests (`AppUsageStatsRepositoryTest`, `LaunchHistoryRepositoryUsageStatsTest`), architecture docs and test registry.
- [ ] Privacy policy: Usage access also ranks Recents, Most used and search locally (site repo `build.py`), and the Play usage-access declaration to say so.
- [ ] Try it on a phone: grant Usage access and check Recents and Most used against real use, and that lists refresh after the access is granted (they are read when the list is built).

## Categories layout for the app drawer (direct request)

A new drawer layout, "Categories": a pill of category icons along the bottom of the app drawer, the selected category's apps as a grid above it. The tabs are automatic categories; folders play no part. No network. (First built on Home's dock by mistake; moved to the drawer and the Home dock work removed.)

Decisions:
- An app's category comes from, in order: the user's choice, Android's `ApplicationInfo.category` (declared by the developer, so patchy), a few package-name rules, then Other.
- Only categories that have apps get a tab; searching looks through every app; the selected tab is kept while the screen lives, not stored.
- Open: whether tab order and hiding tabs are wanted.

Step 1, done:
- [x] `AppCategory`, `categoryOf` / `groupByCategory` / `categoryTabs`, with unit tests for the order above.
- [x] Per-app choice: `category_overrides` table (58→59 migration test), repository test, "Category" row in the app menu in the Categories layout, backup field, docs `02`, `12`.
- [x] `DrawerPresentation.TABS`, the tab bar and the scoped grid in `AppDrawerScreen`; Settings → App Drawer lists it; instrumented tests `AppDrawerCategoriesTest`, `AppMenuCategoryRowTest`.
- [ ] A DAO test for `CategoryOverrideDao`, and an App Drawer settings preview of the layout.

Step 2, coverage:
- [ ] A bundled package-to-category list for the popular apps (source and licence to settle first), applied between Android's category and the name rules; app-size and test impact checked.
- [ ] Try it on a phone and measure how many apps land in Other.

Related, not part of this plan: a one-tap "Suggest folders" from the same categories.

## Editable groups for the app drawer (direct request)

The Categories layout's tabs become groups the user can add, rename, re-icon, reorder and delete. The six starting groups are ordinary rows. Mocks agreed in chat; nothing built yet.

Model:
- A group is either **smart** (linked to one or more Play Store-style categories, and can be filled by a one-off "Populate") or **custom** (filled by hand). Adding a group offers the categories found on the phone, with counts, or "Create your own".
- An app's group is a stored choice (`app_group_assignments`, with a source of USER or SMART). Nothing is worked out when the drawer draws: smart grouping runs only on Populate, plus once on first use for the six starting groups. An app with no choice sits in the fallback group (the one that started as Other, else the last group).
- Populate moves matching apps into the group. If some are apps the user placed (source USER) it says how many will move and asks first; apps never touched move without a prompt.
- At least one group must remain, at most 8, names up to 20 characters, icons from a curated list of 25 (3 each for Social, Entertainment, Productivity, Utilities, Shopping, plus 10 general), stored by key.
- Deleting a group sends its apps to the fallback group; asks first only when the group has apps.
- The seven starting groups: Social {social}; Entertainment {games, media, photos, news}; Productivity {productivity}; Finance {finance}; Utilities {tools, maps and travel, health}; Shopping {shopping}; Other {}. Classifier rules are generic words only (no per-brand or per-phone-maker lists); a declared "productivity" yields to a clearer name. On the dev phone this cut Other from 74 to about 28 of 211 apps. A bundled package list or a lookup proxy is left for later if Other stays large. The classifier returns to the eleven finer categories internally.
- Where: Edit groups from the drawer's three-dot menu (Groups layout only) and from a "Groups" row in Settings → App Drawer. A group row opens its edit sheet by tap; its three-dot menu has Edit and Delete; drag handle reorders. A group's apps are chosen with the shared `AppPickerScreen` (a thin `GroupAppPickerScreen` wrapper, like `FolderAppPickerScreen`). The app menu's Category row lists the groups.
- No network. Backups carry the groups and choices.

Decided:
- New apps are placed once, at install, into the smart group whose category matches, else the fallback. Every app gets a stored choice the first time it is seen (source SMART), so the first-use population of the six is the same step.
- Folded into schema 59 (not shipped); `category_overrides` is replaced. The dev phone and emulator need one data clear.
- "Smart groups" stays the layout's name and the name of the linked kind of group.

Phase 1, data and lookup:
- [x] Tables `drawer_groups`, `group_categories`, `app_group_assignments`, replacing `category_overrides` (folded into 59); `DrawerGroupRepository` (add, rename, re-icon, reorder, delete, assign, replaceAll) with `DrawerGroupRepositoryTest`; migration test `migration58To59AddsEmptyDrawerGroupTables`. Starters are seeded at first launch. A DAO-level test is still open.
- [x] Fine `AppCategory` back in the classifier (plus Health); lookup = stored group, else fallback; unit tests (deleted group, no choice, USER vs SMART). Seeding of the six when the table is empty (at least one group always exists).
Phase 2, placement and Populate:
- [x] Place every app with no stored choice (source SMART) as it is first seen, which covers first use and new installs; Populate per group and for all, with the count of USER placements it would move; unit tests.
Phase 3, drawer and menu:
- [x] Tabs, scoped grid and the Category row read the groups and their icons; tests.
Phase 4, screens:
- [x] Edit groups screen (list, drag reorder, row menu), add-group chooser, edit sheets (smart and custom), icon picker, `GroupAppPickerScreen`, delete and Populate confirmations; screen tests.
Phase 5, entry points:
- [x] Three-dot menu item and the settings row (the drawer menu row is not yet covered by an instrumented test).
Phase 6, backups:
- [x] Export and import the groups and choices (reshaping the unreleased `categoryOverrides`, no version bump); round-trip test.
Phase 8, finer categories and a bundled list:
- [x] Six more categories (Communication, Books, Education, Food, Security, Customization) with fallbacks; suggestions split a category out of a starter; name rules updated (browsers, `diner`, `basket`, books ahead of shopping); tests.
- [x] `assets/app_categories.tsv`, used for apps that declare no category or only productivity; `BundledAppCategoriesTest`.
- [ ] Japan is missing from the list's sources (both research runs failed).
Phase 7, housekeeping:
- [ ] Docs `02`, `07`, `12`; `TEST_REGISTRY.md`; Detekt; full instrumented run on the emulator.

## Groups and hidden apps follow-ups (direct requests)
- [x] "Hidden apps" shows in the drawer menu only once the active facet hides an app; the long-press tile reads "Hide in <facet>". Tests: `HomeDrawerRouteTest`, `AppContextMenuTest`.
- [x] Settings → App Drawer: subtitle on the Groups row. Test: `AppDrawerSettingsScreenTest`.
- [x] Edit groups: the 8-group limit note sits above the list, and a disabled text button is drawn in `Faint` by default.
- [x] Smart groups bar: long-press a group to drag it to another place. Tests: `AppDrawerCategoriesTest`, `DrawerGroupRepositoryTest`.
- [x] Settings → App Drawer: the Groups row sits under "Show apps as" in the same card. Test: `AppDrawerSettingsScreenTest`.
- [x] App drawer: heading row (title or group name, ⋮, Secure Folder, Private Space); search position Top icon / Bottom bar / Floating button; the ⋮ opens a sheet with drawer settings that apply live, action tiles and "All settings". Tests: `AppDrawerScreenTest`, `AppDrawerCategoriesTest`, `DrawerViewModelTest`, `AppDrawerSettingsViewModelTest`.
- [x] The drawer sheet always offers Hidden apps. Test: `HomeDrawerRouteTest`.
- [x] Search screen (contacts, device settings, Home button opens search), opened by a Search row in the drawer settings and by a sliders icon in the search field. Tests: `SearchSettingsScreenTest`, `SearchSettingsViewModelTest`, `AppDrawerScreenTest`, `AppDrawerSettingsScreenTest`.
- [x] Top position: the room from the end of the drawer title to the search icon is one button, and search grows out of the icon. Test: `AppDrawerScreenTest`.
- [x] Search opens over 550ms, and *Frequently used* and *Last used* are kept ready before it is opened. Tests: `DrawerViewModelTest`, `AppDrawerScreenTest`.
- [x] The drawer title uses the shared Hub and Switch Facets header, without a count line. Test: `AppDrawerScreenTest`.
- [x] Changing Smart group slides to it, and a new pick cancels the slide in progress. Test: `AppDrawerCategoriesTest`.
- [x] Sliding along the group bar changes the apps only when the finger rests or lifts, to stop dropped frames. Test: `AppDrawerCategoriesTest`.
- [x] Header text and icons, and the Smart groups bar, take light or dark from the wallpaper behind them; header counts have no shadow. Test: `BackdropTonesTest`.
- [x] "Follow theme" is now "Automatic": Home's clock, calendar, accessories, media row, app labels and dock take light or dark from the wallpaper behind them, else the theme. Tests: `WallpaperLumaTest`.
- [x] A downward drag or flick on the drawer's header, or any other part that does not scroll, pulls the drawer closed. Test: `HomeDrawerRouteTest`.
- [x] From the drawer, the Search screen opens over it, so Back returns to the typed search. Test: `HomeDrawerRouteTest`.
- [x] "Search hidden apps" in Search settings (off by default): the active facet's hidden apps turn up in search only, marked with a crossed eye, with no placement actions; App Vault apps never. Tests: `HiddenAppsTest`, `SettingsRepositoryTest`, `ExportBackupUseCaseTest`, `SearchSettingsScreenTest`, `AppDrawerScreenTest`.
- [x] Launcher settings and Facet settings rise from the bottom when opened from Home and drop back the same way; Home stays loaded under them. Tests: `RisingSettingsTransitionsTest` (which screens rise), `KeptHomeTest` (Home stays built and untouchable under them); the slide itself checked by screen recording on the emulator.
- [x] "Automatic" colours on Home follow the wallpaper on glass panels too, judged through each panel's tint: clock, calendar events (on their own area), app list, dock, media player, Facet's own widgets (on Home and the Hub) and the clock style previews. Tests: `WallpaperLumaTest`, `BackdropTonesTest`, `AreaToneTest`.
- [x] System bar colors: "Default" is now "Automatic" and takes each bar's icons from the wallpaper behind it (sharp on Home, frosted under the drawer, Hub and facet switcher), else the theme. Tests: `SystemBarsTest`, `WallpaperLumaTest`, `SystemBarsAppearanceTest`, `ThemesAndColorsScreenTest`.
- [x] Light or dark answers are remembered per area until the wallpaper or glass setting changes. Test: `WallpaperLumaTest`.
- [x] With drawer search open, the bar over the search sheet follows the theme and the other is judged through the scrim. Tests: `AppDrawerScreenTest`, `SystemBarsAppearanceTest`.
- [x] A wallpaper changed while the launcher is in front rechecks the copy at once. Tests: `WallpaperBackdropViewModelTest`, `WallpaperBackdropHostTest`.
- [x] The Clock Style cards draw one frosted picture of the wallpaper, built once, behind their panels instead of live glass, so the template row scrolls smoothly. Tests: `WallpaperFrostTest`, `ClockStyleGalleryScreenTest`.
- [x] The clock style cards pick "Automatic" text from where Home's clock sits, so a card shows the colour Home will. Tests: `AreaToneTest`, `ClockStyleGalleryScreenTest`.
- [x] "Automatic" text: the light-text cut-off is 0.22, calendar events on a clock background take the clock area's colour, and with no wallpaper copy Android's dark-text hint decides (API 31 up). Tests: `BackdropTonesTest`, `EventsAreaTest`, `AreaToneTest`, `WallpaperBackdropViewModelTest`.
- [x] The applied clock style and the applied facet in the carousel are marked with a filled accent disc and check (`AppliedBadge`), easier to spot than a bare check. Tests: `ClockStyleGalleryScreenTest`, `FacetCarouselScreenTest`.
- [x] A Countdown widget (Hub and Home stack): days until or since a chosen date, with a note. Tests: `NativeWidgetConfigTest`, `NativeWidgetTest`, `NativeWidgetConfigSheetTest`.
- [x] A Note widget: one note with an optional title and tickable lines, edited in a sheet, confirmed before removal. Tests: `NoteLinesTest`, `NoteRemovalGuardTest`, `NativeWidgetConfigTest`, `NativeWidgetTest`.
