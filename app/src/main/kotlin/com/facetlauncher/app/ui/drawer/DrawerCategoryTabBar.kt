package com.facetlauncher.app.ui.drawer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.ui.components.LocalPickUpReorder
import com.facetlauncher.app.ui.components.PickUpReorderHost
import com.facetlauncher.app.ui.components.ReorderGeometry
import com.facetlauncher.app.ui.components.icon
import com.facetlauncher.app.ui.components.label
import com.facetlauncher.app.ui.components.longPressReorderClickable
import com.facetlauncher.app.ui.components.reorderItemLayer
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.Surface
import kotlin.math.roundToInt
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

private const val PILL_WASH_ALPHA = 0.15f
private const val SELECTED_TAB_ALPHA = 0.5f
private const val ICON_FADE_MS = 180
private val PILL_SHADOW = Color.Black.copy(alpha = 0.55f)
private val PILL_PADDING = 6.dp
private val TAB_ICON_SIZE = 24.dp
private val TAB_PADDING = 14.dp
private val MIN_TAB_PADDING = 4.dp
private val PILL_SHADOW_BLUR = 14.dp
private val PILL_SHADOW_OFFSET = 6.dp
private val PILL_SHADOW_INSET = 10.dp
private val TAB_SHADOW = Color.Black.copy(alpha = 0.45f)
private val TAB_SHADOW_BLUR = 6.dp
private val TAB_SHADOW_OFFSET = 2.dp
private val TAB_SHADOW_INSET = 4.dp
private val HELD_NAME_GAP = 12.dp

/**
 * The Categories layout's tabs: a pill of category icons along the bottom, with the selected one's highlight sliding between them.
 * A tap or a slide picks a tab ([onScrubbingChange] says when a finger is sliding); a long-press picks one up to drag it to another place, which [onReorder] saves.
 */
@Composable
internal fun DrawerCategoryTabBar(
    tabs: ImmutableList<DrawerGroup>,
    selected: DrawerGroup?,
    onSelect: (DrawerGroup) -> Unit,
    modifier: Modifier = Modifier,
    onReorder: (List<Long>) -> Unit = {},
    onScrubbingChange: (Boolean) -> Unit = {},
) {
    PickUpReorderHost(
        items = tabs,
        key = { it.id },
        axis = Orientation.Horizontal,
        enabled = true,
        onReorder = { reordered -> onReorder(reordered.map { it.id }) },
    ) { shown -> CategoryPill(shown.toImmutableList(), selected, onSelect, onReorder, onScrubbingChange, modifier) }
}

@Composable
private fun CategoryPill(
    tabs: ImmutableList<DrawerGroup>,
    selected: DrawerGroup?,
    onSelect: (DrawerGroup) -> Unit,
    onReorder: (List<Long>) -> Unit,
    onScrubbingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val moving = LocalPickUpReorder.current?.liftedKey != null
    var widthPx by remember { mutableIntStateOf(0) }
    val currentTabs by rememberUpdatedState(tabs)
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnScrubbingChange by rememberUpdatedState(onScrubbingChange)
    // By slot, not group: after a move the selected tab's new place is already known.
    val bounds = remember { mutableStateMapOf<Int, Rect>() }
    // The tabs share the pill's width evenly, so the one under the finger is found by position alone.
    fun scrubTo(x: Float) {
        val list = currentTabs
        if (list.isEmpty() || widthPx == 0) return
        val tab = list[(x / widthPx * list.size).toInt().coerceIn(0, list.lastIndex)]
        if (tab.id != currentSelected?.id) currentOnSelect(tab)
    }
    // Tabs keep their roomy padding until the row would overflow (8 groups on a narrow phone), then share what is left.
    val density = LocalDensity.current
    val tabPadding = if (widthPx == 0 || tabs.isEmpty()) {
        TAB_PADDING
    } else {
        val availableDp = with(density) { widthPx.toDp() } - PILL_PADDING * 2
        ((availableDp / tabs.size - TAB_ICON_SIZE) / 2).coerceIn(MIN_TAB_PADDING, TAB_PADDING)
    }
    val tint = Accent.copy(alpha = SELECTED_TAB_ALPHA)
    Box(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { widthPx = it.width }
                .pointerInput(Unit) {
                    // A tap is handled by the tab itself; dragging along the pill moves the selection with the finger.
                    detectHorizontalDragGestures(
                        onDragStart = {
                            currentOnScrubbingChange(true)
                            scrubTo(it.x)
                        },
                        onDragEnd = { currentOnScrubbingChange(false) },
                        onDragCancel = { currentOnScrubbingChange(false) },
                        onHorizontalDrag = { change, _ ->
                            scrubTo(change.position.x)
                            change.consume()
                        },
                    )
                }
                .dropShadow(PILL_SHADOW, PILL_SHADOW_BLUR, PILL_SHADOW_OFFSET, PILL_SHADOW_INSET)
                .clip(CircleShape)
                .background(Ink.copy(alpha = PILL_WASH_ALPHA))
                .padding(PILL_PADDING)
                .selectableGroup()
                .testTag("drawer_category_tabs"),
        ) {
            // Composed only once the selected tab has been placed, so it starts there instead of sliding in from the corner.
            // While a tab is held, the selected one carries its own highlight instead, so it travels with it.
            val selectedIndex = tabs.indexOfFirst { it.id == selected?.id }
            if (!moving) bounds[selectedIndex]?.let { SelectionHighlight(it, tint) }
            CategoryTabRow(tabs, selected?.id, tabPadding, bounds, onSelect, onReorder)
        }
        HeldTab(tabs, bounds)
    }
}

/** The tabs themselves, each in an even share of the pill; [bounds] is told where each slot lies. */
@Composable
private fun CategoryTabRow(
    tabs: ImmutableList<DrawerGroup>,
    selectedId: Long?,
    tabPadding: Dp,
    bounds: SnapshotStateMap<Int, Rect>,
    onSelect: (DrawerGroup) -> Unit,
    onReorder: (List<Long>) -> Unit,
) {
    val moving = LocalPickUpReorder.current?.liftedKey != null
    val tint = Accent.copy(alpha = SELECTED_TAB_ALPHA)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val moveLeft = stringResource(R.string.drawer_group_move_left)
        val moveRight = stringResource(R.string.drawer_group_move_right)
        tabs.forEachIndexed { index, category ->
            key(category.id) {
                val isSelected = category.id == selectedId
                fun moveBy(step: Int): Boolean {
                    onReorder(ReorderGeometry.move(tabs.map { it.id }, index, index + step))
                    return true
                }
                CategoryTab(
                    category = category,
                    isSelected = isSelected,
                    onClick = { onSelect(category) },
                    moveActions = listOfNotNull(
                        CustomAccessibilityAction(moveLeft) { moveBy(-1) }.takeIf { index > 0 },
                        CustomAccessibilityAction(moveRight) { moveBy(1) }.takeIf { index < tabs.lastIndex },
                    ).toImmutableList(),
                    padding = tabPadding,
                    modifier = Modifier
                        .onPlaced { bounds[index] = Rect(it.positionInParent(), it.size.toSize()) }
                        .reorderItemLayer(category.id)
                        .then(if (moving && isSelected) Modifier.tabHighlight(tint) else Modifier),
                )
            }
        }
    }
}

@Composable
private fun CategoryTab(
    category: DrawerGroup,
    isSelected: Boolean,
    onClick: () -> Unit,
    moveActions: ImmutableList<CustomAccessibilityAction>,
    padding: Dp,
    modifier: Modifier = Modifier,
) {
    // The icon is judged against the tint as it looks over the surface, not against the full accent.
    val onTint = Accent.copy(alpha = SELECTED_TAB_ALPHA).compositeOver(Surface).readableOn()
    val iconTint by animateColorAsState(if (isSelected) onTint else Muted, tween(ICON_FADE_MS), label = "tabIcon")
    Box(
        modifier = modifier
            .clip(CircleShape)
            .semantics(mergeDescendants = true) {
                selected = isSelected
                role = Role.Tab
                customActions = moveActions
            }
            // Releasing without moving just puts the tab back.
            .longPressReorderClickable(key = category.id, onClick = onClick, onLongPress = {})
            .padding(horizontal = padding, vertical = 8.dp)
            .testTag("drawer_category_tab_${category.id}"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = category.icon(),
            contentDescription = category.label(),
            tint = iconTint,
            modifier = Modifier.size(TAB_ICON_SIZE),
        )
    }
}

/** While a tab is held, its name above the bar. */
@Composable
private fun HeldTab(tabs: ImmutableList<DrawerGroup>, bounds: SnapshotStateMap<Int, Rect>) {
    val reorder = LocalPickUpReorder.current ?: return
    val index = tabs.indexOfFirst { it.id == reorder.liftedKey }
    val slot = bounds[index] ?: return
    val inset = with(LocalDensity.current) { PILL_PADDING.toPx() }
    HeldTabName(tabs[index].label(), centerX = { slot.center.x + inset + reorder.offset })
}

/** The held tab's name, floating above the bar and following the finger, as the icon alone may not say which group it is. */
@Composable
private fun HeldTabName(name: String, centerX: () -> Float) {
    Text(
        text = name,
        style = MaterialTheme.typography.labelLarge,
        color = Ink,
        maxLines = 1,
        modifier = Modifier
            // Takes no room, so the bar doesn't jump when it appears.
            .layout { measurable, constraints ->
                val placeable = measurable.measure(Constraints())
                layout(0, 0) {
                    val x = (centerX() - placeable.width / 2f).roundToInt().coerceIn(0, (constraints.maxWidth - placeable.width).coerceAtLeast(0))
                    placeable.place(x, -placeable.height - HELD_NAME_GAP.roundToPx())
                }
            }
            .clip(MaterialTheme.shapes.extraSmall)
            .background(Surface)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("drawer_category_held_name"),
    )
}

/** The selected tab's tint and shadow. */
private fun Modifier.tabHighlight(tint: Color): Modifier =
    dropShadow(TAB_SHADOW, TAB_SHADOW_BLUR, TAB_SHADOW_OFFSET, TAB_SHADOW_INSET).clip(CircleShape).background(tint)

/** The tinted pill behind the selected tab, springing to wherever [target] moves. */
@Composable
private fun SelectionHighlight(target: Rect, tint: Color) {
    val spec = spring<Float>(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)
    val x by animateFloatAsState(target.left, spec, label = "highlightX")
    val width by animateFloatAsState(target.width, spec, label = "highlightWidth")
    val density = LocalDensity.current
    Box(
        Modifier
            .offset { IntOffset(x.roundToInt(), target.top.roundToInt()) }
            .size(with(density) { width.toDp() }, with(density) { target.height.toDp() })
            .tabHighlight(tint),
    )
}

/** White or black, whichever has the higher contrast against this colour, so an icon on a tinted fill stays readable whatever the accent is. */
internal fun Color.readableOn(): Color {
    val l = luminance()
    val againstWhite = 1.05f / (l + 0.05f)
    val againstBlack = (l + 0.05f) / 0.05f
    return if (againstWhite >= againstBlack) Color.White else Color.Black
}

/**
 * A pill-shaped shadow pushed [offsetY] down and pulled [inset] in from each end, so it sits under the pill instead of glowing past its sides.
 * It is drawn only outside the pill, so it doesn't darken a translucent fill.
 */
private fun Modifier.dropShadow(color: Color, blur: Dp, offsetY: Dp, inset: Dp): Modifier = drawBehind {
    val radius = size.height / 2
    val pill = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius))) }
    val sideInset = inset.toPx()
    clipPath(pill, ClipOp.Difference) {
        drawIntoCanvas { canvas ->
            val paint = Paint().apply { asFrameworkPaint().setShadowLayer(blur.toPx(), 0f, offsetY.toPx(), color.toArgb()) }
            canvas.drawRoundRect(sideInset, 0f, size.width - sideInset, size.height, radius, radius, paint)
        }
    }
}
