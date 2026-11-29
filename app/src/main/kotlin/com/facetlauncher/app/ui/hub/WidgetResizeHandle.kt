package com.facetlauncher.app.ui.hub

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.ui.components.BoxCorner

/**
 * The handle's touch target, centred on the widget's corner. Generous on purpose: a touch that misses it falls through
 * to the tile's own gesture, which reads a moving touch as a tap and ends resize mode.
 */
val WIDGET_RESIZE_HANDLE_TOUCH_TARGET_SIZE = 44.dp

/** A corner of a widget: which edge of each axis its handle moves. */
internal enum class ResizeCorner(val horizontal: ResizeEdge, val vertical: ResizeEdge, val box: BoxCorner, val tag: String) {
    TOP_START(ResizeEdge.START, ResizeEdge.START, BoxCorner.TOP_START, "hub_resize_handle_top_start"),
    TOP_END(ResizeEdge.END, ResizeEdge.START, BoxCorner.TOP_END, "hub_resize_handle_top_end"),
    BOTTOM_END(ResizeEdge.END, ResizeEdge.END, BoxCorner.BOTTOM_END, "hub_resize_handle_bottom_end"),
    BOTTOM_START(ResizeEdge.START, ResizeEdge.END, BoxCorner.BOTTOM_START, "hub_resize_handle_bottom_start"),
}

/**
 * The touch target on one [corner] of the widget; the grid draws the arc. A drag moves both of that corner's edges, so it changes width and height together.
 */
@Composable
internal fun WidgetResizeHandle(
    corner: ResizeCorner,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
    // A top handle with little room above the widget gets a shorter target; its reach into the widget stays the same.
    touchTargetHeight: Dp = WIDGET_RESIZE_HANDLE_TOUCH_TARGET_SIZE,
) {
    // The gesture below is Unit-keyed so recomposition never interrupts a drag; these keep its callbacks current, so a
    // second drag computes from the just-committed span.
    val currentOnDrag = rememberUpdatedState(onDrag)
    val currentOnDragEnd = rememberUpdatedState(onDragEnd)
    Box(
        modifier = modifier
            .size(width = WIDGET_RESIZE_HANDLE_TOUCH_TARGET_SIZE, height = touchTargetHeight)
            .testTag(corner.tag)
            // Excludes this handle's area from system gestures (like the back swipe)
            // so grabbing it near the screen edge doesn't trigger navigation.
            .systemGestureExclusion()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val start = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                    // The handle stays put until the slop is passed, so this is the finger's whole travel: the edge
                    // starts under the finger instead of trailing it by the slop.
                    currentOnDrag.value(start.position - down.position)
                    drag(start.id) { change ->
                        // Read before consume(): positionChange() is zero for a consumed change.
                        val delta = change.positionChange()
                        change.consume()
                        currentOnDrag.value(delta)
                    }
                    currentOnDragEnd.value()
                }
            },
    )
}
