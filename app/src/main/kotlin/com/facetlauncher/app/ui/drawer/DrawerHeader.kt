package com.facetlauncher.app.ui.drawer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.SearchBarPosition
import com.facetlauncher.app.ui.components.BackdropEdge
import com.facetlauncher.app.ui.components.OnWallpaper
import com.facetlauncher.app.ui.components.ScreenHeader
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.Surface


/**
 * The drawer's top row: what is being shown, then the actions. In the Top position everything from the end of the title to the
 * search icon is one button, and [onSearchIconPlace] reports the icon's centre for search to grow out of.
 */
@Composable
internal fun DrawerHeader(
    title: String,
    config: DrawerSearchBarConfig,
    onSearch: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    onSearchIconPlace: (Offset) -> Unit = {},
) {
    val top = config.position == SearchBarPosition.TOP
    val actionCount = listOfNotNull(Unit.takeIf { top }, config.secureFolderIntent, Unit.takeIf { config.showPrivateSpaceRow }, Unit).size
    // The Hub's and Switch Facets' header. Its title sits where theirs does: the 48dp actions make up the rest of their padding.
    ScreenHeader(
        title = title,
        modifier = modifier.testTag("drawer_header"),
        titleModifier = Modifier.leaving(48.dp * actionCount).testTag("drawer_heading"),
        contentPadding = PaddingValues(start = 24.dp, top = 8.dp, end = 12.dp, bottom = 8.dp),
    ) {
        // The icons take light or dark from the wallpaper, as the title does.
        OnWallpaper(BackdropEdge.TOP) {
            if (top) SearchArea(onSearch, onSearchIconPlace, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            config.secureFolderIntent?.let { intent ->
                HeaderButton(Icons.Outlined.Shield, stringResource(R.string.drawer_search_open_secure_folder), "drawer_header_secure_folder") {
                    config.onOpenSecureFolder(intent)
                }
            }
            if (config.showPrivateSpaceRow) {
                HeaderButton(Icons.Outlined.Lock, stringResource(R.string.drawer_search_private_space), "drawer_header_private_space", config.onPrivateSpaceRowClick)
            }
            HeaderButton(Icons.Default.MoreVert, stringResource(R.string.drawer_search_more_options), "drawer_search_overflow", onMore)
        }
    }
}

/** The Top position's search button: the icon at the end of all the room the title leaves. */
@Composable
private fun SearchArea(onSearch: () -> Unit, onIconPlace: (Offset) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier = modifier.clip(CircleShape).clickable(onClick = onSearch).testTag("drawer_search_open"), contentAlignment = Alignment.CenterEnd) {
        Box(modifier = Modifier.size(48.dp).onGloballyPositioned { onIconPlace(it.boundsInRoot().center) }, contentAlignment = Alignment.Center) {
            Icon(imageVector = Icons.Default.Search, contentDescription = stringResource(R.string.app_picker_search_apps), tint = Muted)
        }
    }
}

/** Measures the content with [width] held back, so what follows it in a row still fits however long it is. */
private fun Modifier.leaving(width: Dp): Modifier = layout { measurable, constraints ->
    val max = (constraints.maxWidth - width.roundToPx()).coerceAtLeast(constraints.minWidth)
    val placeable = measurable.measure(constraints.copy(maxWidth = max))
    layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
}

@Composable
private fun HeaderButton(icon: ImageVector, description: String, testTag: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.testTag(testTag)) {
        Icon(imageVector = icon, contentDescription = description, tint = Muted)
    }
}

/** The Bottom position's full-width search bar. It is a button: tapping it opens the search sheet, where typing happens. */
@Composable
internal fun DrawerSearchBar(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp)
            // M3's SearchBar defaults to a fully-rounded (CornerFull) container.
            .clip(CircleShape)
            .background(Surface)
            .testTag("drawer_search_bar")
            .clickable(onClick = onOpen)
            .padding(vertical = 14.dp)
            .testTag("drawer_search_open"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = Icons.Default.Search, contentDescription = null, tint = Muted, modifier = Modifier.padding(start = 14.dp, end = 16.dp))
        Text(text = stringResource(R.string.app_picker_search_apps), style = MaterialTheme.typography.bodyLarge, color = Muted)
    }
}

/** The Floating position's search button, over the bottom corner of the list. */
@Composable
internal fun DrawerSearchButton(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    FloatingActionButton(
        onClick = onOpen,
        modifier = modifier.testTag("drawer_search_open"),
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Icon(imageVector = Icons.Default.Search, contentDescription = stringResource(R.string.app_picker_search_apps))
    }
}
