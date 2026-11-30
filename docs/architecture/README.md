# Facet Launcher — Living Blueprint

An architecture reference derived from the code at app `0.1.41` (Room schema v53, 537 Kotlin files under `app/src/main`). Every claim below was
checked against source, not against planning docs; where the code diverges from
`CLAUDE.md`'s stated conventions, [05-findings.md](05-findings.md) says so.

| Doc | What it covers |
|---|---|
| [01-architecture-and-layers.md](01-architecture-and-layers.md) | Layer boundaries, unidirectional data flow, Hilt components/scopes/modules, entry points |
| [02-persistence-room.md](02-persistence-room.md) | **Everything persisted**: storage map, Room ER diagram (13 tables: placements are two tables, `app_placements` and `folder_placements`), DAO method matrix, DAO→Repository→Flow, converters, migrations v10→v53, the complete DataStore key registry (80 keys, read/write paths, every writer), backup file format |
| [03-reactive-data-flow.md](03-reactive-data-flow.md) | The four core reactive flows: live installed-app list, placement hydration, Home state graph, startup |
| [04-package-structure.md](04-package-structure.md) | Package map with the "where does this file go" rules and the test-tree mirror |
| [05-findings.md](05-findings.md) | Architect's review: 12 open findings (layering, cleanup, performance, test gaps) with concrete fixes, plus what's working well |
| [06-testing.md](06-testing.md) | How tests are done: tiers, harnesses, fixtures, conventions, run commands, coverage gaps |
| [TEST_REGISTRY.md](TEST_REGISTRY.md) | **Generated** — every test class and case (344 classes / 3134 cases), regenerate with `scripts/gen-test-registry.py` |
| [07-registries.md](07-registries.md) | Complete inventories: 61 repositories and data singletons (deps, source wrapped, API, consumers), 78 use cases (with `DailyWallpaperCoordinator`), 48 ViewModels |
| [08-flow-placements.md](08-flow-placements.md) | Flow: favorites/dock/folder add, remove, reorder (all in `app_placements` / `folder_placements`); override routing; uninstall cleanup, profile sweep, orphan repair, dock seeding |
| [09-flow-backup-restore.md](09-flow-backup-restore.md) | Flow: export, destructive import, widget re-bind state machine, versioning |
| [10-flow-hub-widgets.md](10-flow-hub-widgets.md) | Flow: widget host lifecycle, add (bind/configure/place), move/resize/compact, delete, orphans |
| [11-flow-profiles-and-spaces.md](11-flow-profiles-and-spaces.md) | Flow: profile classification, Work Profile, Private Space, Secure Folder, tear-down |
| [12-flow-drawer-search-and-app-actions.md](12-flow-drawer-search-and-app-actions.md) | Flow: drawer data-in, search pipeline (apps/contacts/settings), per-app actions, Home gesture routing |
| [13-flow-facets-theme-notifications-onboarding.md](13-flow-facets-theme-notifications-onboarding.md) | Flows: facet switch/preview/override, theme resolution, notification badges, onboarding |
| [14-flow-deep-links-and-shortcuts.md](14-flow-deep-links-and-shortcuts.md) | Flow: facet deep links (`facetlauncher://facet/{id}`), dynamic-shortcut sync, external-trigger ingestion |
| [15-flow-facet-automation.md](15-flow-facet-automation.md) | Framework: rules that switch the active facet — concepts, baseline/overlay state model, the pure evaluator, manual-wins enforcement, planned triggers and runner, invariants. Mixes built and planned (labelled) |
| [16-flow-billing.md](16-flow-billing.md) | Flow: the one-time `facet_pro` Google Play purchase, the cached entitlement and its offline rules, Buy/Restore, what a lapse does, the debug override, and what the manifest says about `INTERNET` |
| [17-flow-home-layout.md](17-flow-home-layout.md) | Flow: how `HomeScreen` picks portrait or landscape from the window shape, what each layout contains, and how landscape adjust mode works |
| [19-flow-icon-packs.md](19-flow-icon-packs.md) | Flow: finding installed icon packs, reading `appfilter.xml` (text scan or resource), lookup and fallback theming, calendar icons, drawing, the Icons screen, backup |
| [20-flow-native-widgets.md](20-flow-native-widgets.md) | Flow: widgets Facet draws itself (weather, agenda, now playing) on the Hub and Home's stack — storage, one size-driven layout contract, data, add/replace, backup |
| [21-flow-wallpaper-glass.md](21-flow-wallpaper-glass.md) | The wallpaper copy behind real glass: the wallpaper screen, the fit step, what decides real glass, and what is not built yet |
| [23-flow-app-vault.md](23-flow-app-vault.md) | Flow: the PIN-locked App Vault — the `facet_vault` store, Keystore PIN hash and lockout, how vaulted apps are hidden from every list, moving apps in and out, the overlay and its locking, Forgot PIN, why it is not in backups |
| [24-flow-hidden-apps.md](24-flow-hidden-apps.md) | Flow: per-facet hidden apps — the `hidden_apps` table, where each surface filters them, keeping their slots on reorder, the screen and its two entry points, backup |
| [22-flow-custom-icons.md](22-flow-custom-icons.md) | Flow: one app's custom icon from its long-press menu — storage and snapshots, drawing over the scan, the Change icon and Browse pages, the Custom icons reset list, cleanup and backup |
| [18-flow-weather.md](18-flow-weather.md) | Flow: the clock's weather accessory and sheet — MET Norway forecast, refresh gate, location and place names, cached hourly rows, settings |

## Stack at a glance

| Concern | Choice (verified in `app/build.gradle.kts`) |
|---|---|
| Language / UI | Kotlin only, Jetpack Compose (BOM `2026.09.00`, Material3 overridden to `1.5.0-beta01` for the wavy progress indicator), no XML layouts |
| Module layout | `:app` (`minSdk 30`, `targetSdk 36`, `compileSdk 37`), plus `:detekt-rules` (custom Detekt rules) and `:benchmark` (Macrobenchmark tests against `:app`'s `benchmark` build type) |
| DI | Hilt `2.60.1` via KSP — `@HiltAndroidApp` / `@AndroidEntryPoint` / `@HiltViewModel` |
| Navigation | `navigation-compose 2.10.2` + `hilt-navigation-compose` — one `NavHost` (`FacetNavHost`) |
| Persistence | Room `2.8.5` (`facet.db`, v53, schema export on) + `datastore-preferences 1.2.1` (`facet_settings`, `facet_automation`, `facet_entitlement`) |
| Collections in UI state | `kotlinx-collections-immutable` `0.5.2`: composable parameters and UI state carry `ImmutableList`/`ImmutableMap`/`ImmutableSet`, so Compose can skip on them (detekt's `UnstableCollections`) |
| Async | Coroutines + `Flow`/`StateFlow` only; `collectAsStateWithLifecycle()` in Compose; no `LiveData` |
| Serialization | `kotlinx-serialization-json` (backup bundle only) |
| Wallpaper colours | MaterialKolor's `material-color-utilities 6.0.0` (Google's Material You engine): quantizes Facet's wallpaper copy and builds the accent palette on every API level (`WallpaperPaletteRepository`, [13](13-flow-facets-theme-notifications-onboarding.md)) |
| Billing | Google Play Billing `billing-ktx 9.1.0` for the one-time `facet_pro` purchase ([16](16-flow-billing.md)); the library also merges in `INTERNET`, which the manifest now declares for weather ([18](18-flow-weather.md)) |
| Networking | Weather only — one `HttpURLConnection` request to MET Norway ([18](18-flow-weather.md)); no Retrofit/OkHttp dependency, and nothing is sent while weather is off |
| Tests | JUnit4 + Robolectric `4.17` + `kotlinx-coroutines-test` (JVM); Compose UI tests + `room-testing` + Orchestrator (instrumented) |

## Keeping this blueprint alive

The change→doc routing table lives in `CLAUDE.md` ("Living architecture docs"). Short version:

- Add a Room entity / column / DAO method → `02` (ER diagram, DAO matrix, migration table).
- Add a DataStore key → `02 §5` (diagram, writer table, section table) — the `§5.6` checklist.
- Add a Hilt module or change a scope → `01`; add a repository / use case / ViewModel → `07` + `01` counts.
- Add or change a user-visible flow → the matching `08`–`21` doc, or a new `22-flow-….md` + a row above.
- Add/rename/remove a test → `python3 scripts/gen-test-registry.py`; change how tests are done → `06`.
- Resolve a finding in `05` → delete it rather than marking it done.
