package com.facetlauncher.app.ui.drawer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.ui.components.icon
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import kotlinx.collections.immutable.ImmutableList

/** The Categories layout's tabs: a pill of category icons along the bottom, the selected one highlighted. */
@Composable
internal fun DrawerCategoryTabBar(
    tabs: ImmutableList<AppCategory>,
    selected: AppCategory?,
    onSelect: (AppCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableIntStateOf(0) }
    val currentTabs by rememberUpdatedState(tabs)
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    // The tabs share the pill's width evenly, so the one under the finger is found by position alone.
    fun scrubTo(x: Float) {
        val list = currentTabs
        if (list.isEmpty() || widthPx == 0) return
        val tab = list[(x / widthPx * list.size).toInt().coerceIn(0, list.lastIndex)]
        if (tab != currentSelected) currentOnSelect(tab)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { widthPx = it.width }
            .pointerInput(Unit) {
                // A tap is handled by the tab itself; dragging along the pill moves the selection with the finger.
                detectHorizontalDragGestures(
                    onDragStart = { scrubTo(it.x) },
                    onHorizontalDrag = { change, _ ->
                        scrubTo(change.position.x)
                        change.consume()
                    },
                )
            }
            .clip(CircleShape)
            .background(Ink.copy(alpha = 0.08f))
            .padding(6.dp)
            .selectableGroup()
            .testTag("drawer_category_tabs"),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { category ->
            val isSelected = category == selected
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isSelected) Accent.copy(alpha = 0.18f) else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(category) })
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("drawer_category_tab_${category.name}"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = category.icon(),
                    contentDescription = stringResource(category.displayNameRes),
                    tint = if (isSelected) Accent else Muted,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
