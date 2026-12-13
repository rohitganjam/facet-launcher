package com.facetlauncher.app.ui.drawer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.data.model.DrawerFolderDisplayMode
import com.facetlauncher.app.data.model.DrawerItem
import com.facetlauncher.app.data.model.Folder
import com.facetlauncher.app.ui.components.AppMenuNotifications
import com.facetlauncher.app.ui.theme.DrawerHeaderTextColor
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.toImmutableList
import kotlin.math.ceil

/** Height of the page indicator strip under the pages. */
private val PAGE_INDICATOR_HEIGHT = 24.dp
private val PAGE_DOT_SIZE = 6.dp
private val PAGE_DOT_SPACING = 8.dp

/** Pages needed for [itemCount] items at [pageSize] per page; one empty page when there are none. */
internal fun drawerPageCount(itemCount: Int, pageSize: Int): Int =
    if (itemCount <= 0 || pageSize <= 0) 1 else ceil(itemCount.toDouble() / pageSize).toInt()

/** The page holding the item at [index] (an index into [pagedGridItems], the same index the rail scrolls the grid to). */
internal fun drawerPageOfIndex(index: Int, pageSize: Int): Int = if (pageSize <= 0) 0 else (index / pageSize).coerceAtLeast(0)

/** The grid's items in the order the scrolling grid lays them out: pinned folders first or last around the lettered [items]. */
internal fun pagedGridItems(items: List<DrawerItem>, pinnedFolders: List<Folder>, mode: DrawerFolderDisplayMode): List<DrawerItem> {
    val folders = pinnedFolders.map { DrawerItem.FolderEntry(it) }
    return when (mode) {
        DrawerFolderDisplayMode.SHOW_FIRST -> folders + items
        DrawerFolderDisplayMode.SHOW_LAST -> items + folders
        else -> items
    }
}

/**
 * The grid split into swipeable pages: each page holds as many whole rows and columns as fit (the same counts the scrolling
 * grid uses), and a dot indicator sits under them. [onPageSizeChange] reports how many items a page holds so the caller can
 * size [pagerState] and map the letter rail to a page. A vertical drag is left to the drawer's pull-to-close.
 */
@Composable
internal fun DrawerPagedGridContent(
    items: ImmutableList<DrawerItem>,
    itemLetters: ImmutableMap<String, String>,
    pagerState: PagerState,
    onPageSizeChange: (Int) -> Unit,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
    folderCandidates: ImmutableList<Folder>?,
    modifier: Modifier = Modifier,
) {
    val density = appearance.gridDensity
    val reportPageSize by rememberUpdatedState(onPageSizeChange)
    BoxWithConstraints(modifier = modifier.padding(bottom = appearance.bottomClearance)) {
        val availableHeight = maxHeight - PAGE_INDICATOR_HEIGHT - GRID_CONTENT_TOP_PADDING
        val columns = drawerGridColumns(maxWidth - GRID_START_PADDING, density)
        val rows = drawerGridRows(availableHeight, density)
        val pageSize = columns * rows
        val rowHeight = ((availableHeight - GRID_VERTICAL_SPACING * (rows - 1)) / rows).coerceAtLeast(0.dp)
        LaunchedEffect(pageSize) { reportPageSize(pageSize) }
        Column(Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("drawer_pages"),
                key = { it },
            ) { page ->
                PagedGridPage(
                    pageItems = items.drop(page * pageSize).take(pageSize).toImmutableList(),
                    columns = columns,
                    rows = rows,
                    rowHeight = rowHeight,
                    itemLetters = itemLetters,
                    appearance = appearance,
                    actions = actions,
                    appMenuNotifications = appMenuNotifications,
                    folderCandidates = folderCandidates,
                )
            }
            PageIndicator(
                pageCount = pagerState.pageCount,
                currentPage = pagerState.currentPage,
                modifier = Modifier.fillMaxWidth().height(PAGE_INDICATOR_HEIGHT).testTag("drawer_page_indicator"),
            )
        }
    }
}

@Composable
private fun PagedGridPage(
    pageItems: ImmutableList<DrawerItem>,
    columns: Int,
    rows: Int,
    rowHeight: Dp,
    itemLetters: ImmutableMap<String, String>,
    appearance: DrawerAppearance,
    actions: DrawerItemActions,
    appMenuNotifications: AppMenuNotifications,
    folderCandidates: ImmutableList<Folder>?,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(start = GRID_START_PADDING, top = GRID_CONTENT_TOP_PADDING),
        verticalArrangement = Arrangement.spacedBy(GRID_VERTICAL_SPACING),
    ) {
        repeat(rows) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GRID_HORIZONTAL_SPACING)) {
                repeat(columns) { column ->
                    val item = pageItems.getOrNull(row * columns + column)
                    Box(Modifier.weight(1f).height(rowHeight)) {
                        if (item != null) {
                            DrawerGridCell(item, columns, rowHeight, appearance, actions, appMenuNotifications, folderCandidates, itemLetters[item.itemKey()].orEmpty())
                        }
                    }
                }
            }
        }
    }
}

/** One dot per page, the current one solid. Draws nothing for a single page. */
@Composable
private fun PageIndicator(pageCount: Int, currentPage: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (pageCount > 1) {
            repeat(pageCount) { page ->
                Box(
                    Modifier
                        .padding(horizontal = PAGE_DOT_SPACING / 2)
                        .size(PAGE_DOT_SIZE)
                        .alpha(if (page == currentPage) 1f else 0.4f)
                        .background(DrawerHeaderTextColor, CircleShape),
                )
            }
        }
    }
}
