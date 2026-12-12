package com.facetlauncher.app.ui.drawer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onSizeChanged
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.ui.components.icon
import com.facetlauncher.app.ui.components.label
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.Surface
import kotlin.math.roundToInt
import kotlinx.collections.immutable.ImmutableList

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

/** The Categories layout's tabs: a pill of category icons along the bottom, with the selected one's highlight sliding between them. */
@Composable
internal fun DrawerCategoryTabBar(
    tabs: ImmutableList<DrawerGroup>,
    selected: DrawerGroup?,
    onSelect: (DrawerGroup) -> Unit,
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableIntStateOf(0) }
    val currentTabs by rememberUpdatedState(tabs)
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val bounds = remember { mutableStateMapOf<Long, Rect>() }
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
    // The icon is judged against the tint as it looks over the surface, not against the full accent.
    val onTint = tint.compositeOver(Surface).readableOn()
    Box(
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
            .dropShadow(PILL_SHADOW, PILL_SHADOW_BLUR, PILL_SHADOW_OFFSET, PILL_SHADOW_INSET)
            .clip(CircleShape)
            .background(Ink.copy(alpha = PILL_WASH_ALPHA))
            .padding(PILL_PADDING)
            .selectableGroup()
            .testTag("drawer_category_tabs"),
    ) {
        // Composed only once the selected tab has been placed, so it starts there instead of sliding in from the corner.
        selected?.let { bounds[it.id] }?.let { SelectionHighlight(it, tint) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { category ->
                val isSelected = category.id == selected?.id
                val iconTint by animateColorAsState(if (isSelected) onTint else Muted, tween(ICON_FADE_MS), label = "tabIcon")
                Box(
                    modifier = Modifier
                        .onPlaced { bounds[category.id] = Rect(it.positionInParent(), it.size.toSize()) }
                        .clip(CircleShape)
                        .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(category) })
                        .padding(horizontal = tabPadding, vertical = 8.dp)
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
        }
    }
}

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
            .dropShadow(TAB_SHADOW, TAB_SHADOW_BLUR, TAB_SHADOW_OFFSET, TAB_SHADOW_INSET)
            .clip(CircleShape)
            .background(tint),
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
