package com.facetlauncher.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.vector.ImageVector
import com.facetlauncher.app.data.model.DrawerGroup

/** The icons a group can use, by the key that is stored, in the order the picker shows them. A key is never renamed. */
internal val GROUP_ICONS: Map<String, ImageVector> = linkedMapOf(
    "people" to Icons.Outlined.People,
    "chat" to Icons.Outlined.ChatBubbleOutline,
    "call" to Icons.Outlined.Call,
    "play" to Icons.Outlined.PlayCircle,
    "music" to Icons.Outlined.MusicNote,
    "gamepad" to Icons.Outlined.SportsEsports,
    "work" to Icons.Outlined.WorkOutline,
    "notes" to Icons.Outlined.Description,
    "payments" to Icons.Outlined.AccountBalanceWallet,
    "build" to Icons.Outlined.Build,
    "settings" to Icons.Outlined.Settings,
    "explore" to Icons.Outlined.Explore,
    "cart" to Icons.Outlined.ShoppingCart,
    "bag" to Icons.Outlined.ShoppingBag,
    "tag" to Icons.Outlined.LocalOffer,
    "grid" to Icons.Outlined.GridView,
    "star" to Icons.Outlined.StarOutline,
    "heart" to Icons.Outlined.FavoriteBorder,
    "home" to Icons.Outlined.Home,
    "folder" to Icons.Outlined.Folder,
    "lock" to Icons.Outlined.Lock,
    "bookmark" to Icons.Outlined.BookmarkBorder,
    "bolt" to Icons.Outlined.Bolt,
    "school" to Icons.Outlined.School,
    "flight" to Icons.Outlined.Flight,
)

/** The icon of a group, on the drawer's tabs and in the menu's group list; a key this version does not know shows the grid. */
internal fun DrawerGroup.icon(): ImageVector = GROUP_ICONS[iconKey] ?: Icons.Outlined.GridView

/** The group's name: the user's own, or a starter group's translated default. */
@Composable
internal fun DrawerGroup.label(): String = name.ifBlank { starter?.let { stringResource(it.nameRes) }.orEmpty() }
