package com.facetlauncher.app.ui.components

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Dock
import androidx.compose.material.icons.outlined.Folder as FolderIcon
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.AppProfile
import com.facetlauncher.app.data.model.DrawerPresentation
import com.facetlauncher.app.data.model.Folder
import com.facetlauncher.app.data.model.NotificationInfo
import com.facetlauncher.app.domain.AppNotificationsState
import com.facetlauncher.app.domain.QuickAddState
import com.facetlauncher.app.domain.QuickPlacementAction
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.ErrorColor
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.Faint
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.facetlauncher.app.data.model.IconPackInfo
import com.facetlauncher.app.data.model.PackIconMatch
import com.facetlauncher.app.domain.AppIconChoices
import com.facetlauncher.app.domain.IconChoiceKey
import com.facetlauncher.app.ui.appicon.AppIconEditor
import com.facetlauncher.app.ui.appicon.BrowsePackPage
import com.facetlauncher.app.ui.appicon.ChangeIconPage
import com.facetlauncher.app.ui.appicon.LocalAppIconEditor
import com.facetlauncher.app.ui.appicon.PackCatalogState
import com.facetlauncher.app.ui.theme.Surface
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/** M3's own modal-bottom-sheet corner treatment — top corners only, [MaterialTheme.shapes.extraLarge]'s
 * 28dp (see `CLAUDE.md`'s Material 3 shape section) — written as a literal [RoundedCornerShape]
 * since [MaterialTheme.shapes] has no per-corner variant to reference directly. */
internal val SHEET_SHAPE = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomEnd = 0.dp, bottomStart = 0.dp)
internal val ITEM_PADDING = PaddingValues(horizontal = 24.dp, vertical = 16.dp)

/** Side padding of every zone in the long-press sheets, matching [ITEM_PADDING]. */
internal val MENU_SIDE_PADDING = 24.dp

private val BASE_HEADER_ICON_SIZE = 24.dp

/** M3's minimum touch target. */
private val MIN_TAP_TARGET = 48.dp

/**
 * F12's long-press context menu (`4i`) — a bottom sheet rather than a floating popup (decided
 * explicitly by the user over [ThemedDropdownMenu], see chat history). Three zones, separated by
 * hairlines: a header (the app's icon and name, with App info and Uninstall as icon buttons), the
 * app's own notifications (only when it has some, or when notification access is missing), and the
 * placement actions — Favorites, Dock and Folder as tiles, or as rows once the tiles can't hold
 * their text (see [PlacementActions]). The app's own quick-action shortcuts are not shown.
 *
 * The Favorites/Dock actions come from [com.facetlauncher.app.domain.ObserveQuickAddStateUseCase]
 * via [onRequestQuickAddState]. A `null` action hides its tile entirely (not a member, and that
 * list is already at its cap). A tile whose action is "Remove" is filled, and each carries a pill
 * naming which list it targets — "Global" for the launcher-wide default, the active facet's own
 * real name when it's overriding (decided explicitly by the user over folding that distinction
 * into the sentence itself, e.g. "Add to facet favorites" — see chat history).
 *
 * "Add to folder" ([folderCandidates] non-null) is the third tile — tapping it doesn't close this
 * sheet, it slides its content over to a second page (same `AnimatedContent`
 * slide-in-from-right + back-chevron shape as [com.facetlauncher.app.ui.drawer.ContactConnectionsSheet]'s
 * own main-list/disambiguation-page split) listing "+ Create new folder" first, then every folder
 * in the (global) library, each with its own app-count subheading. Creating a new folder opens
 * [RenameDialog] to name it immediately, adds [app] as its first member, then dismisses the whole
 * sheet via [onCreateFolder]. Tapping an *existing* folder instead previews it — opens
 * [FolderContentsSheet] on top of this sheet, in [FolderSheetHeaderAction.AddHere] mode, showing
 * that folder's real current contents with an Add action in the header; tapping Add is what
 * actually calls [onAddToFolder] and dismisses both sheets. This lets the user see what they're
 * adding alongside before confirming, rather than adding blind.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppContextMenu(
    app: AppInfo,
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    appMenuNotifications: AppMenuNotifications = AppMenuNotifications.None,
    /** Tapping the header's icon or name launches the app and closes the sheet. */
    onOpenApp: (AppInfo) -> Unit = {},
    onAppInfo: (AppInfo) -> Unit = {},
    onRequestQuickAddState: suspend (AppInfo) -> QuickAddState = { QuickAddState() },
    onFavoritesAction: (AppInfo, QuickPlacementAction) -> Unit = { _, _ -> },
    onDockAction: (AppInfo, QuickPlacementAction) -> Unit = { _, _ -> },
    folderCandidates: ImmutableList<Folder>? = null,
    onCreateFolder: (AppInfo, String) -> Unit = { _, _ -> },
    onAddToFolder: (AppInfo, Long) -> Unit = { _, _ -> },
    /** Follows the App Drawer's own List/Grid setting for the "Add to folder" preview's [FolderContentsSheet]. */
    drawerPresentation: DrawerPresentation = DrawerPresentation.LIST,
    /** Non-null only when this menu was opened on an app row *inside* [FolderContentsSheet] — shows "Remove from folder" instead of "Add to folder" (the two never both apply to the same app). */
    removeFromFolderId: Long? = null,
    onRemoveFromFolder: (AppInfo, Long) -> Unit = { _, _ -> },
    /** Set in the Smart groups layout: a Category row to move the app to another group. */
    groupChoice: GroupChoice? = null,
) {
    val menu = rememberAppMenuState(app, expanded, onDismissRequest, onRequestQuickAddState)

    if (!expanded) return

    val placementActions = placementActionsFor(
        app = app,
        quickAddState = menu.quickAddState,
        hasFolders = folderCandidates != null,
        removeFromFolderId = removeFromFolderId,
        onDismissRequest = onDismissRequest,
        onFavoritesAction = onFavoritesAction,
        onDockAction = onDockAction,
        onRemoveFromFolder = onRemoveFromFolder,
        onAddToFolder = { menu.addingToFolder = true },
    )

    ThemedModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier.testTag("app_context_menu"),
        skipPartiallyExpanded = true,
    ) {
        AppMenuPages(
            menu = menu,
            app = app,
            placementActions = placementActions,
            appMenuNotifications = appMenuNotifications,
            folderCandidates = folderCandidates,
            onDismissRequest = onDismissRequest,
            onOpenApp = onOpenApp,
            onAppInfo = onAppInfo,
            groupChoice = groupChoice,
        )
    }

    AppMenuFolderOverlays(menu, app, drawerPresentation, onDismissRequest, onCreateFolder, onAddToFolder)
}

/** The sheet's two pages: the app's actions, or the folders to add it to. */
@Composable
private fun AppMenuPages(
    menu: AppMenuState,
    app: AppInfo,
    placementActions: ImmutableList<PlacementActionUi>,
    appMenuNotifications: AppMenuNotifications,
    folderCandidates: ImmutableList<Folder>?,
    onDismissRequest: () -> Unit,
    onOpenApp: (AppInfo) -> Unit,
    onAppInfo: (AppInfo) -> Unit,
    groupChoice: GroupChoice? = null,
) {
    val notificationsFlow = remember(app.packageName, app.userHandle, appMenuNotifications) { appMenuNotifications.observe(app) }
    val notificationsState by notificationsFlow.collectAsStateWithLifecycle(initialValue = AppNotificationsState(enabled = false))
    val iconEditor = LocalAppIconEditor.current
    // Read only once Change icon has been opened, since it reads every installed pack. Kept until the sheet closes, so the
    // header shows a newly picked icon.
    val iconChoicesFlow = remember(app.listKey, iconEditor, menu.iconEditing) { iconEditor?.takeIf { menu.iconEditing }?.observeChoices?.invoke(app) }
    val iconChoices = iconChoicesFlow?.collectAsStateWithLifecycle(initialValue = AppIconChoices(app))?.value
    AnimatedContent(
        targetState = menu.page,
        transitionSpec = { appMenuPageTransition(forward = targetState.depth > initialState.depth) },
        label = "app_context_menu_page",
    ) { page ->
        when (page) {
            AppMenuPage.ChangeIcon, is AppMenuPage.BrowsePack -> if (iconEditor != null && iconChoices != null) {
                AppMenuIconPage(page, menu, app, iconEditor, iconChoices, onDismissRequest)
            }
            AppMenuPage.Folders -> AppMenuFolderPage(
                onBack = { menu.addingToFolder = false },
                onCreateFolder = { menu.showCreateFolderDialog = true },
            ) {
                folderCandidates.orEmpty().forEach { folder ->
                    FolderCandidateRow(folder = folder, onClick = { menu.previewingFolder = folder })
                }
            }
            AppMenuPage.Main -> AppMenuMainRoute(
                app = app,
                shownApp = iconChoices?.app ?: app,
                notifications = notificationsState,
                placementActions = placementActions,
                appMenuNotifications = appMenuNotifications,
                onDismissRequest = onDismissRequest,
                onOpenApp = onOpenApp,
                onAppInfo = onAppInfo,
                groupChoice = groupChoice,
                onChangeIcon = if (iconEditor != null) {
                    {
                        menu.iconEditing = true
                        menu.iconPage = AppMenuPage.ChangeIcon
                    }
                } else {
                    null
                },
            )
        }
    }
}

/** The main page wired to the sheet: each action closes it first. [shownApp] carries a newly picked icon. */
@Composable
private fun AppMenuMainRoute(
    app: AppInfo,
    shownApp: AppInfo,
    notifications: AppNotificationsState,
    placementActions: ImmutableList<PlacementActionUi>,
    appMenuNotifications: AppMenuNotifications,
    onDismissRequest: () -> Unit,
    onOpenApp: (AppInfo) -> Unit,
    onAppInfo: (AppInfo) -> Unit,
    onChangeIcon: (() -> Unit)?,
    groupChoice: GroupChoice? = null,
) {
    val context = LocalContext.current
    AppMenuMainPage(
        app = shownApp,
        notifications = notifications,
        placementActions = placementActions,
        onOpenApp = {
            onDismissRequest()
            onOpenApp(app)
        },
        onAppInfo = {
            onDismissRequest()
            onAppInfo(app)
        },
        onUninstall = {
            onDismissRequest()
            context.startUninstall(app)
        },
        onOpenNotification = { notification ->
            onDismissRequest()
            appMenuNotifications.onOpen(notification)
        },
        onDismissNotifications = appMenuNotifications.onDismiss,
        onEnableNotificationAccess = {
            onDismissRequest()
            appMenuNotifications.onEnableAccess()
        },
        onChangeIcon = onChangeIcon,
        groupChoice = groupChoice,
    )
}

/** The Change icon page, or the Browse page for one pack; picking an icon returns to the main page. */
@Composable
private fun AppMenuIconPage(
    page: AppMenuPage,
    menu: AppMenuState,
    app: AppInfo,
    iconEditor: AppIconEditor,
    iconChoices: AppIconChoices,
    onDismissRequest: () -> Unit,
) {
    if (page is AppMenuPage.BrowsePack) {
        BrowsePackRoute(
            editor = iconEditor,
            pack = page.pack,
            choices = iconChoices,
            onBack = { menu.iconPage = AppMenuPage.ChangeIcon },
            onPick = { drawable ->
                iconEditor.onUsePackIcon(app, PackIconMatch(page.pack.packageName, drawable, calendarPrefix = null))
                menu.iconPage = null
            },
        )
        return
    }
    ChangeIconPage(
        choices = iconChoices,
        onBack = { menu.iconPage = null },
        onUseOwnIcon = {
            iconEditor.onUseOwnIcon(app)
            menu.iconPage = null
        },
        onUsePackIcon = { choice ->
            iconEditor.onUsePackIcon(app, choice.match)
            menu.iconPage = null
        },
        onBrowsePack = { pack -> menu.iconPage = AppMenuPage.BrowsePack(pack) },
        onReset = {
            iconEditor.onReset(app)
            menu.iconPage = null
        },
        onFindPacks = {
            onDismissRequest()
            iconEditor.onFindPacks()
        },
    )
}

/** The Browse page with its pack's icons loaded and the app's current drawable in this pack ringed. */
@Composable
private fun BrowsePackRoute(editor: AppIconEditor, pack: IconPackInfo, choices: AppIconChoices, onBack: () -> Unit, onPick: (String) -> Unit) {
    val catalogFlow = remember(pack.packageName, editor) { editor.observeCatalog(pack.packageName) }
    val catalog by catalogFlow.collectAsStateWithLifecycle(initialValue = PackCatalogState())
    val match = choices.packChoices.firstOrNull { it.pack.packageName == pack.packageName }?.match
    val selected = (choices.selected as? IconChoiceKey.Pack)?.takeIf { it.packPackage == pack.packageName }?.drawableName
    BrowsePackPage(
        pack = pack,
        appLabel = choices.app.label,
        state = catalog,
        bestMatch = match?.drawableName,
        selectedDrawable = selected,
        loadThumbnail = { name -> editor.loadThumbnail(pack.packageName, name) },
        onBack = onBack,
        onPick = onPick,
        modifier = Modifier.fillMaxHeight(),
    )
}

/** The create-folder dialog and the folder preview, shown over the sheet. */
@Composable
private fun AppMenuFolderOverlays(
    menu: AppMenuState,
    app: AppInfo,
    drawerPresentation: DrawerPresentation,
    onDismissRequest: () -> Unit,
    onCreateFolder: (AppInfo, String) -> Unit,
    onAddToFolder: (AppInfo, Long) -> Unit,
) {
    if (menu.showCreateFolderDialog) {
        CreateFolderDialog(
            onSave = { name ->
                menu.showCreateFolderDialog = false
                onDismissRequest()
                onCreateFolder(app, name)
            },
            onDismiss = { menu.showCreateFolderDialog = false },
        )
    }

    menu.previewingFolder?.let { folder ->
        FolderPreviewSheet(
            folder = folder,
            presentation = drawerPresentation,
            onAdd = {
                menu.previewingFolder = null
                onDismissRequest()
                onAddToFolder(app, folder.id)
            },
            onBack = { menu.previewingFolder = null },
        )
    }
}

/** Which page the menu is on, plus the quick-add state fetched for [rememberAppMenuState]'s app. */
@Stable
private class AppMenuState {
    var quickAddState by mutableStateOf(QuickAddState())
    var addingToFolder by mutableStateOf(false)
    var showCreateFolderDialog by mutableStateOf(false)
    var previewingFolder by mutableStateOf<Folder?>(null)

    /** The Change icon or Browse page, over everything else; null for the main or folder page. */
    var iconPage by mutableStateOf<AppMenuPage?>(null)

    /** Change icon was opened since the sheet opened. */
    var iconEditing by mutableStateOf(false)

    val page: AppMenuPage get() = iconPage ?: if (addingToFolder) AppMenuPage.Folders else AppMenuPage.Main
}

/** The sheet's pages; a deeper page slides in from the right. */
private sealed class AppMenuPage(val depth: Int) {
    data object Main : AppMenuPage(0)
    data object Folders : AppMenuPage(1)
    data object ChangeIcon : AppMenuPage(1)
    data class BrowsePack(val pack: IconPackInfo) : AppMenuPage(2)
}

@Composable
private fun rememberAppMenuState(
    app: AppInfo,
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onRequestQuickAddState: suspend (AppInfo) -> QuickAddState,
): AppMenuState {
    val menu = remember(app.packageName, app.activityName) { AppMenuState() }
    val currentRequestQuickAddState by rememberUpdatedState(onRequestQuickAddState)

    LaunchedEffect(expanded, app) {
        if (expanded) menu.quickAddState = currentRequestQuickAddState(app)
    }

    // Every fresh open starts back on the main page, regardless of where a previous open left off.
    LaunchedEffect(expanded) {
        if (!expanded) {
            menu.iconPage = null
            menu.iconEditing = false
            menu.addingToFolder = false
            menu.showCreateFolderDialog = false
            menu.previewingFolder = null
        }
    }

    // System back dismisses the whole sheet from the main page, or returns to it from the folder
    // page — mutually exclusive via `enabled` so which one fires never depends on registration order.
    BackHandler(enabled = expanded && menu.page == AppMenuPage.Main, onBack = onDismissRequest)
    BackHandler(enabled = expanded && menu.page == AppMenuPage.Folders) { menu.addingToFolder = false }
    BackHandler(enabled = expanded && menu.page == AppMenuPage.ChangeIcon) { menu.iconPage = null }
    BackHandler(enabled = expanded && menu.page is AppMenuPage.BrowsePack) { menu.iconPage = AppMenuPage.ChangeIcon }
    return menu
}

/** The current page slides out to the left as a deeper page slides in from the right, and back the other way. */
private fun appMenuPageTransition(forward: Boolean): ContentTransform {
    val direction = if (forward) 1 else -1
    return (slideInHorizontally(animationSpec = tween(280)) { it * direction } + fadeIn())
        .togetherWith(slideOutHorizontally(animationSpec = tween(280)) { -it * direction } + fadeOut())
}

private fun Context.startUninstall(app: AppInfo) {
    // Unlike App Info (LauncherApps.startAppDetailsActivity, see
    // AppRepository.openAppDetails), there's no public per-profile-targeted
    // uninstall API for a third-party launcher — the OS resolves this by
    // ambient calling context, same as every other launcher. A genuine
    // platform limitation, not an oversight.
    val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null))
    runCatching { startActivity(intent) }
}

@Composable
private fun CreateFolderDialog(onSave: (String) -> Unit, onDismiss: () -> Unit) {
    RenameDialog(
        title = stringResource(R.string.folder_new_folder_title),
        explanation = stringResource(R.string.folder_name_this_folder),
        initialValue = "",
        onSave = onSave,
        onDismiss = onDismiss,
    )
}

/** An existing folder's real contents, with an Add action in the header: tapping it is what actually adds the app. */
@Composable
private fun FolderPreviewSheet(folder: Folder, presentation: DrawerPresentation, onAdd: () -> Unit, onBack: () -> Unit) {
    FolderContentsSheet(
        folder = folder,
        onDismissRequest = onBack,
        onAppClick = {},
        presentation = presentation,
        onRemoveFromFolder = { _, _ -> },
        headerAction = FolderSheetHeaderAction.AddHere(onAdd = onAdd, onBack = onBack),
    )
}

/** The tiles under the notifications zone: Favorites and Dock when offered, then "Add to folder" or "Remove from folder". */
@Composable
private fun placementActionsFor(
    app: AppInfo,
    quickAddState: QuickAddState,
    hasFolders: Boolean,
    removeFromFolderId: Long?,
    onDismissRequest: () -> Unit,
    onFavoritesAction: (AppInfo, QuickPlacementAction) -> Unit,
    onDockAction: (AppInfo, QuickPlacementAction) -> Unit,
    onRemoveFromFolder: (AppInfo, Long) -> Unit,
    onAddToFolder: () -> Unit,
): ImmutableList<PlacementActionUi> {
    val dockName = stringResource(R.string.quick_placement_dock)
    val addToFolderLabel = stringResource(R.string.folder_add_to_folder)
    val removeFromFolderLabel = stringResource(R.string.folder_remove_from_folder)
    val hider = LocalAppHider.current
    val hideLabel = hider?.facetName?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.app_menu_hide_in, it) } ?: stringResource(R.string.app_menu_hide)
    // Anywhere a hidden app could be placed would leave it out, so its menu offers no placement.
    if (app.isHiddenResult) return persistentListOf()
    return buildList {
        quickAddState.favoritesAction?.let { action ->
            add(
                quickPlacementTile("app_context_menu_add_to_favorites", Icons.Outlined.StarBorder, quickFavoritesLabel(action), action) {
                    onDismissRequest()
                    onFavoritesAction(app, action)
                },
            )
        }
        quickAddState.dockAction?.let { action ->
            add(
                quickPlacementTile("app_context_menu_add_to_dock", Icons.Outlined.Dock, quickPlacementLabel(action, dockName), action) {
                    onDismissRequest()
                    onDockAction(app, action)
                },
            )
        }
        if (hasFolders) {
            add(
                PlacementActionUi(
                    tag = "app_context_menu_add_to_folder",
                    icon = Icons.Outlined.FolderIcon,
                    label = addToFolderLabel,
                    scope = null,
                    isRemove = false,
                    onClick = onAddToFolder,
                ),
            )
        }
        if (removeFromFolderId != null) {
            add(
                PlacementActionUi(
                    tag = "app_context_menu_remove_from_folder",
                    icon = Icons.Outlined.FolderIcon,
                    label = removeFromFolderLabel,
                    scope = null,
                    isRemove = true,
                    onClick = {
                        onDismissRequest()
                        onRemoveFromFolder(app, removeFromFolderId)
                    },
                ),
            )
        }
        if (hider != null) {
            add(
                PlacementActionUi(
                    tag = "app_context_menu_hide",
                    icon = Icons.Outlined.VisibilityOff,
                    label = hideLabel,
                    scope = null,
                    isRemove = false,
                    onClick = {
                        onDismissRequest()
                        hider.hide(app)
                    },
                    showBadge = false,
                ),
            )
        }
    }.toImmutableList()
}

/** A Favorites or Dock tile: filled "Remove" or an add, with a pill naming the list's scope. */
private fun quickPlacementTile(
    tag: String,
    icon: ImageVector,
    label: String,
    action: QuickPlacementAction,
    onClick: () -> Unit,
) = PlacementActionUi(
    tag = tag,
    icon = icon,
    label = label,
    scope = null,
    isRemove = action is QuickPlacementAction.Remove,
    onClick = onClick,
)

/**
 * The app's icon and name, then the App info and Uninstall actions. With [onChangeIcon] the icon carries a pencil and
 * opens the Change icon page, and only the name opens the app; without it both open the app.
 */
@Composable
private fun AppMenuHeader(app: AppInfo, onOpenApp: () -> Unit, onAppInfo: () -> Unit, onUninstall: () -> Unit, onChangeIcon: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = MENU_SIDE_PADDING, end = MENU_SIDE_PADDING - 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onChangeIcon != null) {
            ChangeableHeaderIcon(app, onChangeIcon)
            AppMenuHeaderName(
                app,
                Modifier
                    .weight(1f)
                    .padding(start = 8.dp, end = 4.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button, onClick = onOpenApp)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("app_context_menu_open"),
            )
        } else {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button, onClick = onOpenApp)
                    .testTag("app_context_menu_open"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppMenuHeaderIcon(app)
                AppMenuHeaderName(app, Modifier.weight(1f).padding(horizontal = 16.dp))
            }
        }
        MenuIconButton(
            icon = Icons.Outlined.Info,
            contentDescription = stringResource(R.string.app_context_menu_app_info),
            tint = Muted,
            onClick = onAppInfo,
            modifier = Modifier.testTag("app_context_menu_app_info"),
        )
        MenuIconButton(
            icon = Icons.Outlined.DeleteOutline,
            contentDescription = stringResource(R.string.app_context_menu_uninstall),
            tint = ErrorColor,
            onClick = onUninstall,
            modifier = Modifier.testTag("app_context_menu_uninstall"),
        )
    }
}

/** The header icon with its pencil badge, opening the Change icon page. */
@Composable
private fun ChangeableHeaderIcon(app: AppInfo, onChangeIcon: () -> Unit) {
    val changeIconLabel = stringResource(R.string.app_context_menu_change_icon, app.label)
    val interactionSource = remember { MutableInteractionSource() }
    // The badge sits outside the clipped press highlight, as a notification badge does, but still takes the tap.
    BadgedBox(
        badge = { EditIconBadge() },
        modifier = Modifier
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClickLabel = changeIconLabel, onClick = onChangeIcon)
            .semantics { contentDescription = changeIconLabel }
            .testTag("app_context_menu_change_icon"),
    ) {
        Box(
            modifier = Modifier
                .clip(MaterialTheme.shapes.medium)
                .indication(interactionSource, LocalIndication.current)
                .padding(4.dp),
        ) {
            AppMenuHeaderIcon(app)
        }
    }
}

@Composable
private fun AppMenuHeaderIcon(app: AppInfo) {
    AppIcon(
        icon = app.icon,
        monochromeIcon = app.monochromeIcon,
        fromIconPack = app.iconFromPack,
        size = AppIconSize.COMPACT,
        contentDescription = null,
        isWorkApp = app.profile == AppProfile.WORK,
        isOtherProfileApp = app.profile == AppProfile.OTHER,
    )
}

@Composable
private fun AppMenuHeaderName(app: AppInfo, modifier: Modifier = Modifier) {
    Text(
        text = app.label,
        style = MaterialTheme.typography.titleLarge,
        color = Ink,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.testTag("app_context_menu_name"),
    )
}

/** An app's group in the Smart groups layout: the groups to pick from, the one it is in now and what picking another does. */
data class GroupChoice(val groups: ImmutableList<DrawerGroup>, val currentId: Long, val onChange: (Long) -> Unit)

/** The sheet's main page: header, then the notifications zone and the placement actions, each behind a hairline and each left out when empty. */
@Composable
internal fun AppMenuMainPage(
    app: AppInfo,
    notifications: AppNotificationsState,
    placementActions: ImmutableList<PlacementActionUi>,
    onOpenApp: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit,
    onOpenNotification: (NotificationInfo) -> Unit,
    onDismissNotifications: (List<String>) -> Boolean,
    onEnableNotificationAccess: () -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the Change icon page from the header's icon; null keeps the icon opening the app. */
    onChangeIcon: (() -> Unit)? = null,
    groupChoice: GroupChoice? = null,
) {
    // Scrolls when the zones don't fit, as at the largest text sizes on a small screen.
    Column(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        AppMenuHeader(app = app, onOpenApp = onOpenApp, onAppInfo = onAppInfo, onUninstall = onUninstall, onChangeIcon = onChangeIcon)
        if (notifications.hasZone) {
            CardDivider()
            AppNotificationsSection(
                state = notifications,
                onOpen = onOpenNotification,
                onDismiss = onDismissNotifications,
                onEnableAccess = onEnableNotificationAccess,
                modifier = Modifier.padding(horizontal = MENU_SIDE_PADDING, vertical = 8.dp),
            )
        }
        if (placementActions.isNotEmpty()) {
            CardDivider()
            PlacementActions(
                actions = placementActions,
                modifier = Modifier.padding(horizontal = MENU_SIDE_PADDING, vertical = 16.dp),
            )
        }
        if (groupChoice != null) {
            CardDivider()
            // The row insets itself by this local, which is 0 outside a settings card.
            CompositionLocalProvider(LocalSettingsRowInset provides MENU_SIDE_PADDING) {
                LabeledDropdownRow(
                    title = stringResource(R.string.app_menu_category),
                    options = groupChoice.groups,
                    selected = groupChoice.groups.firstOrNull { it.id == groupChoice.currentId } ?: groupChoice.groups.first(),
                    label = { it.label() },
                    onSelect = { groupChoice.onChange(it.id) },
                    optionLeading = { Icon(it.icon(), contentDescription = null, tint = Muted) },
                    testTag = "app_context_menu_category_row",
                )
            }
        }
    }
}

/** The pencil on the header's icon, saying it can be changed. */
@Composable
private fun EditIconBadge() {
    Badge(containerColor = Accent, contentColor = Surface, modifier = Modifier.testTag("app_context_menu_change_icon_badge")) {
        Icon(imageVector = Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(10.dp))
    }
}

/** A header action: a 48dp tap target around an icon that grows with text up to [MAX_CHROME_ICON_SCALE]. */
@Composable
internal fun MenuIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(MIN_TAP_TARGET),
        colors = IconButtonDefaults.iconButtonColors(contentColor = tint),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(BASE_HEADER_ICON_SIZE * rememberChromeIconScale()),
        )
    }
}

@Composable
internal fun FolderCandidateRow(folder: Folder, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("app_context_menu_folder_${folder.id}")
            .clickable(onClick = onClick)
            .padding(ITEM_PADDING),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(imageVector = Icons.Outlined.FolderIcon, contentDescription = null, tint = Muted)
        Column {
            Text(text = folder.name, style = MaterialTheme.typography.bodyLarge, color = Ink)
            Text(
                text = pluralStringResource(R.plurals.folder_app_count, folder.apps.size, folder.apps.size),
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
            )
        }
    }
}

/** Shared label wording for a Favorites/Dock quick-placement action — used by both [AppContextMenu] and [FolderTileContextMenu]. The label never names a list target; the tile's pill does. */
@Composable
internal fun quickPlacementLabel(action: QuickPlacementAction, listName: String): String {
    val templateRes = when (action) {
        is QuickPlacementAction.Add -> R.string.quick_placement_add_to
        is QuickPlacementAction.Remove -> R.string.quick_placement_remove_from
        is QuickPlacementAction.Full -> R.string.quick_placement_full
    }
    return stringResource(templateRes, listName)
}

/** [quickPlacementLabel] for Favorites, whose Remove is worded shorter so the tile row keeps fitting. */
@Composable
internal fun quickFavoritesLabel(action: QuickPlacementAction): String =
    if (action is QuickPlacementAction.Remove) {
        stringResource(R.string.quick_placement_remove_favorite)
    } else {
        quickPlacementLabel(action, stringResource(R.string.quick_placement_favorites))
    }

@Composable
internal fun AppContextMenuItem(
    label: String,
    onClick: () -> Unit,
    leadingIcon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick).padding(ITEM_PADDING),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        leadingIcon()
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (destructive) ErrorColor else Ink,
            modifier = Modifier.weight(1f),
        )
        trailingContent?.invoke()
    }
}

/** Mirrors [com.facetlauncher.app.ui.onboarding.SetDefaultLauncherSheet]'s own hand-rolled drag
 * handle (34x4dp, [Faint], 2dp corners) rather than M3's [androidx.compose.material3.BottomSheetDefaults.DragHandle]
 * default, whose tint resolves to an unmapped color-scheme slot. */
@Composable
internal fun AppContextMenuDragHandle() {
    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Box(modifier = Modifier.size(width = 34.dp, height = 4.dp).background(Faint, RoundedCornerShape(2.dp)))
    }
}

private val previewApp = AppInfo(packageName = "com.example.chat", activityName = ".Main", label = "Messages", icon = null)

@Composable
private fun previewNotifications(): List<NotificationInfo> = listOf(
    stringResource(R.string.quick_placement_favorites),
    stringResource(R.string.quick_placement_dock),
).mapIndexed { index, title ->
    NotificationInfo(
        packageName = "com.example.chat",
        silent = false,
        key = "k$index",
        title = title,
        text = stringResource(R.string.app_menu_notifications_empty),
        postTime = System.currentTimeMillis() - index * 120_000L,
    )
}

@Composable
private fun previewPlacementActions() = persistentListOf(
    PlacementActionUi("p_fav", Icons.Outlined.StarBorder, "Add to Favorites", PlacementScope(null), isRemove = false, onClick = {}),
    PlacementActionUi("p_dock", Icons.Outlined.Dock, "Remove from Dock", PlacementScope("Work"), isRemove = true, onClick = {}),
    PlacementActionUi("p_folder", Icons.Outlined.FolderIcon, stringResource(R.string.folder_add_to_folder), scope = null, isRemove = false, onClick = {}),
)

@Preview(showBackground = true, widthDp = 390)
@Preview(name = "Dark", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AppMenuMainPageWithNotificationsPreview() {
    FacetLauncherTheme {
        AppMenuMainPage(
            app = previewApp,
            notifications = AppNotificationsState(previewNotifications()),
            placementActions = previewPlacementActions(),
            onOpenApp = {},
            onAppInfo = {},
            onUninstall = {},
            onOpenNotification = {},
            onDismissNotifications = { true },
            onEnableNotificationAccess = {},
        )
    }
}

@Preview(name = "No notifications", showBackground = true, widthDp = 390)
@Composable
private fun AppMenuMainPageEmptyPreview() {
    FacetLauncherTheme {
        AppMenuMainPage(
            app = previewApp,
            notifications = AppNotificationsState(),
            placementActions = previewPlacementActions(),
            onOpenApp = {},
            onAppInfo = {},
            onUninstall = {},
            onOpenNotification = {},
            onDismissNotifications = { true },
            onEnableNotificationAccess = {},
        )
    }
}
