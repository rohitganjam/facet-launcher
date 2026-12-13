# 24 — Flow: Hidden apps

Each facet can hide apps from what it shows. It is not the [App Vault](23-flow-app-vault.md): there is no PIN, nothing is removed, and it applies to one facet only.

## 1. What is stored

Room `hidden_apps` (`facetId`, `packageName`, `userId`; all three the primary key; deleting a facet cascades). It hides a package in one profile, so the app is handled as a `vaultKey` string above the DAO. `HiddenAppRepository` is the only writer. An uninstalled app keeps its row, so a reinstall stays hidden; a removed profile drops its rows (`CleanUpUninstalledAppsUseCase`).

## 2. Hiding is a view filter

`AppRepository` does **not** filter, so the pickers, folder editor and launch history keep every app. Each surface that shows the facet's apps drops them with the helpers in `data/model/HiddenApps.kt`:

| Surface | Where it filters |
|---|---|
| Home dock, Favorites, Recents, Most used | `ObserveHomeScreenStateUseCase`. Recents and Most used exclude them before the count limit |
| Drawer, its search and search suggestions | `HomeDrawerRoute` (apps and folders) and `DrawerViewModel.hiddenKeys`. Typed search finds them again when "Search hidden apps" is on ([12](12-flow-drawer-search-and-app-actions.md)); App Vault apps are dropped earlier, by `AppRepository`, so never |
| Folders on Home and in the drawer | the same helpers; an emptied folder stays |
| Facet carousel cards | `ObserveFacetPreviewsUseCase` |
| Settings screens and their previews | `ObservePlacedItemsUseCase.shownItems` |

## 2a. Slots

A hidden app keeps its placement but holds no slot. `ObservePlacedItemsUseCase.items` is the stored list and `shownItems` is that list without the facet's hidden apps. Home, the settings screens, their previews and every limit check (quick add, folder detail, the Dock and Favorites pickers) use the shown one. So a stored list can be longer than its limit.

- **Unhiding** (`UnhideAppUseCase`): with room, the app is back where it was. If the dock or Favorites has filled up meanwhile, what was added since stays and the app is taken off that list.
- **Reordering:** screens pass only shown items, so `PlacementRepository.reorderItems` leaves every stored item it is not given in its slot (`mergeReorder`). `DrawerViewModel.onReorderFolderApps` does the same inside a folder.

## 3. Hiding and unhiding

```mermaid
flowchart LR
    M["Long-press menu: Hide in facet\n(LocalAppHider)"] --> R[HiddenAppRepository]
    D["Drawer ⋮ sheet: Hidden apps\n(active facet)"] --> S[HiddenAppsScreen]
    F["Facet settings: Hidden apps\n(that facet)"] --> S
    S -- "Add apps, Unhide" --> R
```

`LocalAppHider` is provided on the Home route only, so only there does an app's menu offer "Hide in <facet>". The drawer sheet's Hidden apps tile and the row in facet settings are always there. `HiddenAppsViewModel` takes the `facetId` navigation argument, or without one follows the active facet. In the list a tap opens the app and a long-press offers Unhide and App info; in the Add apps picker a tick hides at once. The drawer's overlay (`HomeHiddenAppsOverlay`, `HomeOverlayState.showHiddenApps`) closes with the drawer, so also on a Home press.

## 4. Backup

`BackupFacet.hiddenApps` holds each package with its profile name (`HiddenAppsBackupUseCase`). On restore an entry is dropped unless exactly one profile on the device matches.

## 5. Tests

`HiddenAppRepositoryTest`, `HiddenAppsTest`, `HiddenAppsBackupUseCaseTest`, `UnhideAppUseCaseTest`, a case in `PlacementRepositoryTest`, `HiddenAppsViewModelTest`, cases in `LaunchHistoryRepositoryTest` and `CleanUpUninstalledAppsUseCaseTest`; instrumented `HiddenAppsScreenTest`, `migration57To58…`, and cases in `AppContextMenuTest` and `AppDrawerScreenTest`.
