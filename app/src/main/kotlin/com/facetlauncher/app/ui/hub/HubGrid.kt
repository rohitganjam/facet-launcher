package com.facetlauncher.app.ui.hub

import kotlinx.collections.immutable.toImmutableList
import com.facetlauncher.app.ui.components.resizeCornerArcs
import com.facetlauncher.app.ui.components.BoxCorner
import androidx.compose.ui.unit.DpSize
import com.facetlauncher.app.ui.components.resizeOutline
import com.facetlauncher.app.ui.nativewidget.NativeWidgetEnvironment
import com.facetlauncher.app.data.model.NativeWidgetRef
import com.facetlauncher.app.ui.nativewidget.NativeWidget
import com.facetlauncher.app.domain.minSpan
import android.appwidget.AppWidgetHostView
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.window.PopupProperties
import androidx.activity.compose.BackHandler
import com.facetlauncher.app.R
import com.facetlauncher.app.domain.HUB_MAX_ROWS
import com.facetlauncher.app.ui.components.ThemedDropdownMenu
import com.facetlauncher.app.ui.components.ThemedDropdownMenuItem
import com.facetlauncher.app.ui.theme.Accent
import kotlin.math.roundToInt
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val HUB_GRID_GAP = 4.dp
internal val HUB_GRID_HORIZONTAL_PADDING = 16.dp

/** README `4a` — "Six rows fit the screen"; the grid still scrolls past that for however many more are placed. */
private const val HUB_VISIBLE_ROWS = 6

/**
 * "Picked up" drag-lift treatment — a visible scale/shadow/upward nudge the instant a widget is
 * grabbed, before any drag movement, so it's obvious it's now in motion rather than just sitting
 * there (see chat history — this was previously too subtle to notice on a real device).
 */
internal val GRAB_ELEVATION = 16.dp
internal val GRAB_LIFT = 10.dp
internal const val GRAB_SCALE = 1.08f

/** Dragging a grabbed widget within this distance of the viewport's top/bottom edge auto-scrolls the grid, so a widget can be placed below (or above) whatever's currently on screen. */
internal val AUTO_SCROLL_EDGE_ZONE = 48.dp
internal const val AUTO_SCROLL_SPEED_PX_PER_FRAME = 14f

/** The widget menu opens alongside resize mode; not focusable, so a touch on a handle reaches it instead of only closing the menu. */
internal val HUB_WIDGET_MENU_PROPERTIES = PopupProperties(focusable = false)

/** How far the widget menu sits from the widget, above or below, to clear the resize outline's corner arcs. */
private val HUB_WIDGET_MENU_GAP = 8.dp

/**
 * Anchors the widget menu to the tile grown by [HUB_WIDGET_MENU_GAP] above and below, so the gap holds whichever
 * side the menu opens on (a `DropdownMenu` offset only pushes one way). It has no pointer input, so touches pass through.
 */
@Composable
internal fun HubWidgetMenuAnchor(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                val gap = HUB_WIDGET_MENU_GAP.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, constraints.maxHeight + gap * 2))
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, -gap) }
            },
    ) {
        content()
    }
}

/** A resize released on [to] while the widget was saved on [from]; shown until the saved cells change. */
private data class CommittedResize(val appWidgetId: Int, val from: HubSpan, val to: HubSpan)

/**
 * Hand-rolled absolute-positioned grid, **not** `LazyVerticalGrid` — `GridCells`' own `span` API
 * only spans columns, not rows, which doesn't fit widgets needing both a `colSpan` and `rowSpan`
 * (e.g. "Month 2×2"). The grid is hard-capped at [com.facetlauncher.app.domain.HUB_MAX_ROWS]
 * rows/[com.facetlauncher.app.domain.HUB_MAX_WIDGETS] widgets, so lazy recycling buys nothing
 * meaningful — a deliberate, scoped departure from `CLAUDE.md`'s usual `LazyVerticalGrid`
 * convention (see chat history). This grid itself has no background of its own — `HubScreen`'s
 * root already carries the Drawer's own translucent scrim behind it.
 *
 * Long-pressing a tile has two outcomes (see [detectGrabOrResizeGesture]): dragging afterward
 * grabs it (move to a new cell) — see [GRAB_SCALE]/[GRAB_ELEVATION]/[GRAB_LIFT] for the "picked up"
 * feedback, and the drop-target preview rendered below the widgets for where it'll land;
 * releasing without moving instead turns on resize mode and opens a context menu (configure, remove)
 * beside it; dragging a handle closes the menu. Resize mode shows one [WidgetResizeHandle] per corner. A drag changes width and height together:
 * a right or bottom edge only changes span, while a left or top edge **also** shifts that edge's
 * col/row, so the opposite corner stays fixed —
 * both resolved by the same [com.facetlauncher.app.domain.ResolveWidgetResizeUseCase], which
 * resolves whatever (row, col, colSpan, rowSpan) rectangle it's given regardless of which edge
 * moved, displacing anything in the way straight down (cascading further if needed) rather than
 * rejecting the resize outright.
 * Committing one handle's drag (its `onDragEnd`) does **not** itself end resize mode — the border
 * and all four handles stay up afterward so the user can immediately grab a handle again and
 * keep resizing. A tap anywhere in the grid while resizing cancels it without committing. While anything is
 * grabbed or resizing, `change.consume()` inside that tile's own gesture keeps the ancestor
 * Home<->Hub horizontal swipe-close gesture (`HomeDrawerRoute.kt`) from also reacting to the same
 * pointer stream — ordinary Compose consumption arbitration, no explicit wiring needed.
 */
@Composable
fun HubGrid(
    widgets: ImmutableList<HubWidgetUi>,
    columns: Int,
    createHostView: (Context, Int) -> AppWidgetHostView?,
    onWidgetSizeChange: (appWidgetId: Int, widthDp: Int, heightDp: Int) -> Unit,
    onRemoveOrphan: (Int) -> Unit,
    onKeepOrphanSpace: (Int) -> Unit,
    onWidgetDrop: (appWidgetId: Int, row: Int, col: Int, colSpan: Int, rowSpan: Int) -> Unit,
    onWidgetDroppedOnTrash: (Int) -> Unit,
    onWidgetResize: (appWidgetId: Int, row: Int, col: Int, colSpan: Int, rowSpan: Int) -> Unit,
    modifier: Modifier = Modifier,
    nativeWidgets: NativeWidgetEnvironment = NativeWidgetEnvironment(),
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    var grabbedAppWidgetId by remember { mutableStateOf<Int?>(null) }
    var dragOffsetPx by remember { mutableStateOf(Offset.Zero) }
    var resizingAppWidgetId by remember { mutableStateOf<Int?>(null) }
    var showContextMenuForAppWidgetId by remember { mutableStateOf<Int?>(null) }
    var resizeDeltaPx by remember { mutableStateOf(Offset.Zero) }
    // Which edge (if any) is currently being dragged, per axis — a left/top drag shifts that
    // edge's row/col to keep the OPPOSITE edge fixed; a right/bottom drag only changes span,
    // anchored at the existing row/col. Hoisted here rather than per-widget: only one widget can
    // ever be resizing at a time, and the handles themselves now render in a single overlay after
    // every widget tile (see below) rather than inside each widget's own composition scope.
    var horizontalResizeEdge by remember { mutableStateOf<ResizeEdge?>(null) }
    var verticalResizeEdge by remember { mutableStateOf<ResizeEdge?>(null) }
    // The resizing widget's drawn box: it follows the finger while a handle is dragged, then glides into its cells.
    val resizeRectPx = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
    // The widget whose box is drawn from resizeRectPx (set once that holds its rect), kept until it settles after resize mode ends.
    var resizeVisualId by remember { mutableStateOf<Int?>(null) }
    var committedResize by remember { mutableStateOf<CommittedResize?>(null) }
    val resizeScope = rememberCoroutineScope()
    var grabbedTileCenterInRoot by remember { mutableStateOf<Offset?>(null) }
    // Live preview of where a grabbed widget would land if released right now.
    var dropTargetRow by remember { mutableStateOf<Int?>(null) }
    var dropTargetCol by remember { mutableStateOf<Int?>(null) }
    val currentOnWidgetDropped = rememberUpdatedState(onWidgetDrop)
    val currentOnWidgetResized = rememberUpdatedState(onWidgetResize)
    val scrollState = rememberScrollState()
    // -1/0/1 — which way (if any) a grabbed widget parked near the viewport's edge is auto-scrolling.
    var autoScrollDirection by remember { mutableIntStateOf(0) }

    // Scrolling while grabbed must also nudge dragOffsetPx by exactly what scrolled, or the widget
    // would visually slide away from the finger as new content-space is revealed underneath it —
    // its own offset is content-relative, so keeping it under a stationary finger during a scroll
    // means growing that offset by the same amount the viewport just moved.
    //
    // Keyed on autoScrollDirection (not Unit) and only looping while it's non-zero: an
    // unconditional `while (true) { withFrameNanos {} }` never completes, which — beyond wasting a
    // frame callback every frame for the Hub's entire visible lifetime, not just while dragging —
    // means Compose's own idle detection (and Espresso's IdlingResource bridge, which instrumented
    // tests rely on) never sees this composition go idle. Restarting per direction change and
    // exiting the loop the instant it's back to 0 keeps this coroutine alive only when it's doing
    // real work.
    LaunchedEffect(autoScrollDirection) {
        while (autoScrollDirection != 0) {
            withFrameNanos {}
            val consumed = scrollState.scrollBy(autoScrollDirection * AUTO_SCROLL_SPEED_PX_PER_FRAME)
            // Whichever gesture is actually driving the scroll gets nudged by exactly what
            // scrolled, so it stays under a stationary finger — a move follows dragOffsetPx, a
            // resize follows resizeDeltaPx (both are content-relative, same reasoning as the
            // move-only comment this used to be).
            if (grabbedAppWidgetId != null) {
                dragOffsetPx += Offset(0f, consumed)
            } else if (resizingAppWidgetId != null) {
                resizeDeltaPx += Offset(0f, consumed)
            }
            // Already at a scroll boundary (e.g. a widget starting at row 0 sits inside the
            // top-edge zone the instant it's grabbed, with nowhere left to scroll up into) —
            // nothing else will change autoScrollDirection until the next onGrabDrag/onDrag, so
            // without this the loop spins forever doing nothing, the "never idle" bug above.
            if (consumed == 0f) break
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val availableWidth = maxWidth - HUB_GRID_HORIZONTAL_PADDING * 2
        val cellWidth = ((availableWidth - HUB_GRID_GAP * (columns - 1)) / columns).coerceAtLeast(0.dp)
        // Hub grid cells are designed to be square (README F5 update) — the same cellWidth
        // applies to both axes, rather than rowHeight being fixed to a viewport fraction.
        val rowHeight = cellWidth
        val cellWidthPx = with(density) { cellWidth.toPx() }
        val rowHeightPx = with(density) { rowHeight.toPx() }
        val maxRow = widgets.maxOfOrNull { it.row + it.rowSpan } ?: 0
        val resizeGrid = HubResizeGrid(cellWidthPx, rowHeightPx, HUB_GRID_GAP.toPx(density), columns, HUB_MAX_ROWS)
        val resizingWidget = widgets.find { it.appWidgetId == resizingAppWidgetId }
        val isDraggingHandle = horizontalResizeEdge != null || verticalResizeEdge != null
        val resizingFreeRect = resizingWidget?.takeIf { isDraggingHandle }?.let {
            resizeGrid.freeRect(it.span, horizontalResizeEdge, verticalResizeEdge, resizeDeltaPx, it.minColSpan, it.minRowSpan)
        }
        // The cells the resizing widget takes: under the finger while dragging, then the released cells until they're saved.
        val resizingSpan = resizingWidget?.let { widget ->
            when {
                isDraggingHandle -> resizeGrid.snappedSpan(widget.span, horizontalResizeEdge, verticalResizeEdge, resizeDeltaPx, widget.minColSpan, widget.minRowSpan)
                else -> committedResize?.takeIf { it.appWidgetId == widget.appWidgetId }?.to ?: widget.span
            }
        }
        val visualWidget = widgets.find { it.appWidgetId == resizeVisualId }
        val visualTargetRect = visualWidget?.let { widget ->
            resizeGrid.rectOf(committedResize?.takeIf { it.appWidgetId == widget.appWidgetId }?.to ?: widget.span)
        }
        // At rest the box eases to the cells it's shown on: the released ones, then the saved ones (which compaction may move).
        LaunchedEffect(resizeVisualId, resizingAppWidgetId, visualTargetRect, isDraggingHandle) {
            if (visualTargetRect != null && !isDraggingHandle) {
                resizeRectPx.animateTo(visualTargetRect, RESIZE_SETTLE_SPEC)
                if (resizingAppWidgetId == null) resizeVisualId = null
            }
        }
        // The released cells give way to the saved ones once those change, or after a grace period if the resize saved nothing.
        val committedSavedSpan = committedResize?.let { committed -> widgets.find { it.appWidgetId == committed.appWidgetId }?.span }
        LaunchedEffect(committedResize, committedSavedSpan) {
            val committed = committedResize ?: return@LaunchedEffect
            if (committedSavedSpan != committed.from) {
                committedResize = null
            } else {
                delay(RESIZE_SAVE_GRACE_MS)
                committedResize = null
            }
        }
        val startResize: (HubWidgetUi) -> Unit = { widget ->
            resizingAppWidgetId = widget.appWidgetId
            resizeDeltaPx = Offset.Zero
            horizontalResizeEdge = null
            verticalResizeEdge = null
            val start = resizeGrid.rectOf(widget.span)
            resizeScope.launch {
                resizeRectPx.snapTo(start)
                resizeVisualId = widget.appWidgetId
            }
        }
        // The menu isn't focusable (see HUB_WIDGET_MENU_PROPERTIES), so Back is handled here: it closes the menu and resize mode.
        BackHandler(enabled = showContextMenuForAppWidgetId != null) {
            showContextMenuForAppWidgetId = null
            resizingAppWidgetId = null
        }
        // Ends a handle drag: saves the snapped cells, and the box glides there from where the finger left it.
        val endResizeDrag: () -> Unit = {
            val widget = resizingWidget
            if (widget != null && (horizontalResizeEdge != null || verticalResizeEdge != null)) {
                val free = resizeGrid.freeRect(widget.span, horizontalResizeEdge, verticalResizeEdge, resizeDeltaPx, widget.minColSpan, widget.minRowSpan)
                val target = resizeGrid.snappedSpan(widget.span, horizontalResizeEdge, verticalResizeEdge, resizeDeltaPx, widget.minColSpan, widget.minRowSpan)
                currentOnWidgetResized.value(widget.appWidgetId, target.row, target.col, target.colSpan, target.rowSpan)
                resizeScope.launch {
                    resizeRectPx.snapTo(free)
                    committedResize = CommittedResize(widget.appWidgetId, from = widget.span, to = target)
                    // Resize mode stays on so another handle can be grabbed; only this drag's state resets.
                    resizeDeltaPx = Offset.Zero
                    horizontalResizeEdge = null
                    verticalResizeEdge = null
                    autoScrollDirection = 0
                }
            }
        }
        // While a widget is grabbed OR being resized, the scroll range extends all the way to the
        // grid's own row cap — not just as far as existing widgets reach — so there's always room
        // to auto-scroll into. In normal scroll mode, we always ensure there's at least one
        // additional empty row at the bottom to make the bottom-most element easier to grab
        // and resize from its bottom edge.
        val effectiveMaxRow = if (grabbedAppWidgetId != null || resizingAppWidgetId != null) {
            HUB_MAX_ROWS
        } else {
            (maxRow + 1).coerceAtMost(HUB_MAX_ROWS)
        }
        val contentHeight = (rowHeight * effectiveMaxRow + HUB_GRID_GAP * (effectiveMaxRow - 1).coerceAtLeast(0)).coerceAtLeast(maxHeight - HUB_GRID_TOP_PADDING)
        val viewportHeightPx = with(density) { maxHeight.toPx() }
        val autoScrollEdgeZonePx = with(density) { AUTO_SCROLL_EDGE_ZONE.toPx() }

        // The scrollable container itself must stay viewport-sized (fillMaxSize) — giving IT the
        // full contentHeight (as a previous version of this code did) makes its own measured size
        // already equal its content size, so verticalScroll sees no overflow and never actually
        // scrolls; widgets past the visible rows just get clipped by the outer constraint instead.
        // Only the nested Box below — the one actually holding the absolute-positioned tiles — gets
        // sized to contentHeight, which can exceed the viewport; that's what verticalScroll measures
        // against to find the real overflow (see chat history — this was a real, long-latent bug,
        // never caught earlier because no widget list had extended past the first 6 rows).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("hub_grid")
                .verticalScroll(scrollState)
                .padding(start = HUB_GRID_HORIZONTAL_PADDING, top = HUB_GRID_TOP_PADDING, end = HUB_GRID_HORIZONTAL_PADDING),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(contentHeight)
                    // A tap anywhere in the grid while resizing — empty space or the widget
                    // itself — cancels resize mode without committing. A quick tap (no
                    // long-press) never gets consumed by the per-tile gesture below (it only
                    // consumes once a long-press is recognized), so it reaches this detector.
                    //
                    // Keyed on Unit (always attached), NOT on resizingAppWidgetId: a per-tile
                    // long-press that ends resize mode (see onLongPressHold below, which always
                    // nulls resizingAppWidgetId as its first step) nulls this same state from
                    // WITHIN that tile's own gesture coroutine, mid-gesture. If this pointerInput
                    // were keyed on resizingAppWidgetId, that write would detach this ancestor's
                    // PointerInputModifierNode right then — and detaching a node that's still part
                    // of the same pointer's currently-tracked hit path cancels the whole path,
                    // including the tile's own still-in-progress gesture below it (its next
                    // Initial-pass event reads as a synthetic "up" instead of the drag that
                    // follows) — see chat history, this broke moving a widget right after
                    // resizing it. Reading resizingAppWidgetId fresh (a State) inside the gesture
                    // instead keeps the node itself stable across that transition.
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = {
                            if (resizingAppWidgetId != null) {
                                resizingAppWidgetId = null
                            }
                        })
                    },
            ) {
                widgets.forEach { widget ->
                    key(widget.appWidgetId) {
                        val isGrabbed = widget.appWidgetId == grabbedAppWidgetId
                        val isResizing = widget.appWidgetId == resizingAppWidgetId
                        val isMenuOpen = widget.appWidgetId == showContextMenuForAppWidgetId
                        val baseColSpan = widget.colSpan
                        val baseRowSpan = widget.rowSpan
                        // The size the widget is told: whole cells, so its app only redraws when a cell boundary is crossed.
                        val liveSpan = if (isResizing && resizingSpan != null) resizingSpan else widget.span
                        val tileWidth = cellWidth * liveSpan.colSpan + HUB_GRID_GAP * (liveSpan.colSpan - 1)
                        val tileHeight = rowHeight * liveSpan.rowSpan + HUB_GRID_GAP * (liveSpan.rowSpan - 1)
                        val baseOffsetX = (cellWidth + HUB_GRID_GAP) * widget.col
                        val baseOffsetY = (rowHeight + HUB_GRID_GAP) * widget.row
                        // The box drawn while resizing or settling from a resize, in px; null draws the saved cells.
                        val resizeBox: Rect? = when {
                            isGrabbed -> null
                            isResizing && resizingFreeRect != null -> resizingFreeRect
                            widget.appWidgetId == resizeVisualId -> resizeRectPx.value
                            else -> null
                        }
                        val boxWidth = resizeBox?.let { with(density) { it.width.toDp() } } ?: tileWidth
                        val boxHeight = resizeBox?.let { with(density) { it.height.toDp() } } ?: tileHeight

                        // Animates a non-grabbed, non-resizing widget's own position whenever its
                        // (row, col) changes — most notably when ResolveWidgetDropUseCase
                        // displaces it out of a drop's way, so it visibly slides into its new
                        // cell rather than teleporting there. Keyed on appWidgetId (via the outer
                        // key() above) so this survives list reordering.
                        val targetOffsetPx = Offset(baseOffsetX.toPx(density), baseOffsetY.toPx(density))
                        val animatedOffsetPx = remember { Animatable(targetOffsetPx, Offset.VectorConverter) }
                        val positionCoroutineScope = rememberCoroutineScope()
                        LaunchedEffect(targetOffsetPx, isGrabbed) {
                            if (!isGrabbed) {
                                animatedOffsetPx.animateTo(
                                    targetOffsetPx,
                                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                // offset must precede size/fillMaxSize/testTag for a node whose
                                // position needs to be trustworthy (boundsInRoot/onGloballyPositioned)
                                // — confirmed empirically; see chat history.
                                .offset {
                                    when {
                                        isGrabbed -> IntOffset(
                                            (baseOffsetX.toPx(density) + dragOffsetPx.x).roundToInt(),
                                            (baseOffsetY.toPx(density) + dragOffsetPx.y).roundToInt(),
                                        )
                                        resizeBox != null -> resizeBox.topLeft.round()
                                        else -> IntOffset(animatedOffsetPx.value.x.roundToInt(), animatedOffsetPx.value.y.roundToInt())
                                    }
                                }
                                .size(width = boxWidth, height = boxHeight)
                                .testTag("hub_widget_tile_${widget.appWidgetId}")
                                // Resize mode's own footprint indicator — otherwise the exact cell
                                // bounds a resize is currently claiming aren't visible against the
                                // transparent Hub background, only the handles themselves are. Also
                                // shown (without handles) while the context menu is open on this
                                // widget, so it's clear which tile the menu belongs to.
                                .then(if (isResizing || isMenuOpen) Modifier.resizeOutline() else Modifier)
                                .then(
                                    if (isGrabbed) {
                                        Modifier
                                            .graphicsLayer {
                                                scaleX = GRAB_SCALE
                                                scaleY = GRAB_SCALE
                                                shadowElevation = GRAB_ELEVATION.toPx()
                                                translationY = -GRAB_LIFT.toPx()
                                            }
                                            .onGloballyPositioned { coordinates ->
                                                val bounds = coordinates.positionInRoot()
                                                val size = coordinates.size
                                                grabbedTileCenterInRoot = Offset(bounds.x + size.width / 2f, bounds.y + size.height / 2f)
                                            }
                                    } else {
                                        Modifier
                                    },
                                )
                                // baseColSpan/baseRowSpan are in the key list deliberately: onGrabEnd
                                // below closes over them, and without a key change on resize, this
                                // coroutine wouldn't restart — so a move commit right after a resize
                                // would silently re-commit the widget's OLD (pre-resize) span,
                                // reverting it (see chat history). widget.row/col are keys for the
                                // same reason: the drop cell and the drag's origin are computed from
                                // them, so a stale pair (after an earlier move) put the preview and
                                // the drop away from the tile under the finger.
                                .pointerInput(widget.appWidgetId, widget.row, widget.col, columns, cellWidthPx, rowHeightPx, baseColSpan, baseRowSpan) {
                                    detectGrabOrResizeGesture(
                                        onLongPressHold = {
                                            // A long-press on any tile — including the one
                                            // currently in resize mode — always exits resize mode
                                            // first, then proceeds as an ordinary grab-or-menu
                                            // gesture from a clean slate; resize and grab are never
                                            // simultaneously active (see chat history).
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            resizingAppWidgetId = null
                                            resizeVisualId = null
                                            committedResize = null
                                            resizeDeltaPx = Offset.Zero
                                            horizontalResizeEdge = null
                                            verticalResizeEdge = null
                                            grabbedAppWidgetId = widget.appWidgetId
                                            dragOffsetPx = Offset.Zero
                                        },
                                        onDragStart = {
                                            // Elevation already handled by onLongPressHold.
                                        },
                                        onDrag = { delta ->
                                            dragOffsetPx += delta
                                            // Auto-scroll once the (content-relative) dragged position
                                            // gets within AUTO_SCROLL_EDGE_ZONE of either edge of the
                                            // viewport — lets a widget be dropped below/above whatever's
                                            // on screen now.
                                            val contentTopPx = baseOffsetY.toPx(density) + dragOffsetPx.y
                                            val contentBottomPx = contentTopPx + tileHeight.toPx(density)
                                            val viewportTopPx = scrollState.value.toFloat()
                                            val viewportBottomPx = viewportTopPx + viewportHeightPx
                                            // Guarded by scrollState.value so a widget starting at row 0
                                            // (already sitting inside the top-edge zone the instant it's
                                            // grabbed) doesn't set a direction with nowhere to scroll.
                                            autoScrollDirection = when {
                                                contentBottomPx > viewportBottomPx - autoScrollEdgeZonePx && scrollState.value < scrollState.maxValue -> 1
                                                contentTopPx < viewportTopPx + autoScrollEdgeZonePx && scrollState.value > 0 -> -1
                                                else -> 0
                                            }
                                            dropTargetCol = (widget.col + (dragOffsetPx.x / cellWidthPx).roundToInt()).coerceIn(0, columns - baseColSpan)
                                            dropTargetRow = (widget.row + (dragOffsetPx.y / rowHeightPx).roundToInt()).coerceAtLeast(0)
                                        },
                                        onDragEnd = {
                                            val targetCol = (widget.col + (dragOffsetPx.x / cellWidthPx).roundToInt()).coerceIn(0, columns - baseColSpan)
                                            val targetRow = (widget.row + (dragOffsetPx.y / rowHeightPx).roundToInt()).coerceAtLeast(0)
                                            currentOnWidgetDropped.value(widget.appWidgetId, targetRow, targetCol, baseColSpan, baseRowSpan)
                                            
                                            // Sync the animatable to exactly where the widget was visually
                                            // sitting (base + drag) before flipping isGrabbed off — without
                                            // this the next frame's animateTo would start from a stale
                                            // pre-grab value and visibly jump before easing.
                                            positionCoroutineScope.launch {
                                                animatedOffsetPx.snapTo(Offset(baseOffsetX.toPx(density) + dragOffsetPx.x, baseOffsetY.toPx(density) + dragOffsetPx.y))
                                            }
                                            grabbedAppWidgetId = null
                                            grabbedTileCenterInRoot = null
                                            dragOffsetPx = Offset.Zero
                                            autoScrollDirection = 0
                                            dropTargetRow = null
                                            dropTargetCol = null
                                        },
                                        onDragCancel = {
                                            positionCoroutineScope.launch {
                                                animatedOffsetPx.snapTo(Offset(baseOffsetX.toPx(density) + dragOffsetPx.x, baseOffsetY.toPx(density) + dragOffsetPx.y))
                                            }
                                            grabbedAppWidgetId = null
                                            grabbedTileCenterInRoot = null
                                            dragOffsetPx = Offset.Zero
                                            autoScrollDirection = 0
                                            dropTargetRow = null
                                            dropTargetCol = null
                                        },
                                        onReleaseInPlace = {
                                            grabbedAppWidgetId = null
                                            showContextMenuForAppWidgetId = widget.appWidgetId
                                            if (!widget.isOrphaned) startResize(widget)
                                        },
                                        onTap = { resizingAppWidgetId = null }
                                    )
                                },
                        ) {
                            if (widget.nativeWidgetType != null) {
                                NativeWidget(
                                    type = widget.nativeWidgetType,
                                    size = DpSize(boxWidth, boxHeight),
                                    state = nativeWidgets.state,
                                    actions = nativeWidgets.actions,
                                    ref = NativeWidgetRef.Hub(widget.appWidgetId),
                                )
                            } else if (widget.isOrphaned) {
                                OrphanedWidgetTile(
                                    providerLabel = widget.providerLabel,
                                    onRemove = { onRemoveOrphan(widget.appWidgetId) },
                                    onKeepSpace = { onKeepOrphanSpace(widget.appWidgetId) },
                                )
                            } else {
                                HubWidgetTile(
                                    appWidgetId = widget.appWidgetId,
                                    tileWidth = tileWidth,
                                    tileHeight = tileHeight,
                                    isInteracting = isGrabbed || isResizing,
                                    createHostView = createHostView,
                                    onSizeChange = onWidgetSizeChange,
                                )
                            }

                            // While resize mode is active, a tap on any OTHER widget must only
                            // cancel resize mode, not also act on that widget (e.g. launching the
                            // embedded AppWidgetHostView's own app, or an orphaned tile's own
                            // Remove/Keep-space buttons) — a quick tap is never long enough to
                            // trigger this Box's own detectGrabOrResizeGesture consumption above
                            // (that only consumes once a long-press is recognized), so without
                            // this it falls straight through to whatever's underneath. Drawn as
                            // this tile's own topmost child — on top of HubWidgetTile's embedded
                            // View specifically — so it wins that tap outright rather than relying
                            // on the grid-level tap-cancel detector, which doesn't consume either
                            // (see chat history: tapping another widget mid-resize used to both
                            // cancel resize AND open that widget in the same tap). Skipped for
                            // whichever widget IS currently resizing so long-press-to-regrab it
                            // (see onLongPressHold above) and its own handles stay interactive.
                            if (resizingAppWidgetId != null && !isResizing) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .pointerInput(resizingAppWidgetId) {
                                            detectTapGestures(onTap = { resizingAppWidgetId = null })
                                        },
                                )
                            }

                            // Anchored *inside* this widget's own positioned Box — DropdownMenu's
                            // underlying Popup anchors to wherever its own composable sits in the
                            // layout, so placing this as a sibling *after* the Box (as a previous
                            // version of this code did) anchored it near the grid's own origin
                            // instead of near the widget that was actually long-pressed (confirmed
                            // on-device: menu rendered bottom-left regardless of which widget was
                            // pressed — see chat history).
                            HubWidgetMenuAnchor {
                                ThemedDropdownMenu(
                                    expanded = showContextMenuForAppWidgetId == widget.appWidgetId,
                                    onDismissRequest = { showContextMenuForAppWidgetId = null },
                                    shape = MaterialTheme.shapes.medium,
                                    properties = HUB_WIDGET_MENU_PROPERTIES,
                                ) {
                                    if (widget.nativeWidgetType != null) {
                                        ThemedDropdownMenuItem(
                                            label = stringResource(R.string.hub_grid_configure_widget),
                                            onClick = {
                                                showContextMenuForAppWidgetId = null
                                                nativeWidgets.actions.onConfigure(NativeWidgetRef.Hub(widget.appWidgetId))
                                            },
                                        )
                                    }
                                    ThemedDropdownMenuItem(
                                        label = stringResource(R.string.hub_grid_remove_widget),
                                        onClick = {
                                            showContextMenuForAppWidgetId = null
                                            onWidgetDroppedOnTrash(widget.appWidgetId)
                                        },
                                        destructive = true,
                                    )
                                }
                            }
                        }
                    }
                }

                // Resize handles, in one overlay after every tile so they win hit-testing over neighbouring widgets
                // (their touch target is wider than the gap between rows). They sit on the box the widget is drawn in,
                // so they stay under the finger; the outline shows the cells the widget will take on release.
                if (resizingWidget != null) {
                    val handleBox = resizingFreeRect
                        ?: resizeRectPx.value.takeIf { resizeVisualId == resizingWidget.appWidgetId }
                        ?: resizeGrid.rectOf(resizingSpan ?: resizingWidget.span)
                    if (isDraggingHandle && resizingSpan != null) {
                        val target = resizeGrid.rectOf(resizingSpan)
                        Box(
                            modifier = Modifier
                                .offset { target.topLeft.round() }
                                .size(width = with(density) { target.width.toDp() }, height = with(density) { target.height.toDp() })
                                .testTag("hub_resize_target_preview")
                                .background(Accent.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                                .border(1.dp, Accent, RoundedCornerShape(12.dp)),
                        )
                    }

                    // A top handle's reach above the widget is clamped to the room in the viewport (the sticky header
                    // above it wins touches there); its reach into the widget stays half the target, so a short widget
                    // can still be long-pressed to regrab it.
                    val topHandleInteriorPx = (WIDGET_RESIZE_HANDLE_TOUCH_TARGET_SIZE / 2).toPx(density)
                    val topHandleOverhangPx = topHandleInteriorPx
                        .coerceAtMost((handleBox.top + HUB_GRID_TOP_PADDING.toPx(density) - scrollState.value).coerceAtLeast(0f))
                    val topHandleHeightDp = with(density) { (topHandleOverhangPx + topHandleInteriorPx).toDp() }
                    val topHandleOffsetDp = with(density) { topHandleOverhangPx.toDp() }

                    Box(
                        modifier = Modifier
                            .offset { handleBox.topLeft.round() }
                            .size(width = with(density) { handleBox.width.toDp() }, height = with(density) { handleBox.height.toDp() })
                            .resizeCornerArcs(
                                corners = ALL_CORNERS,
                                dragged = ResizeCorner.entries.firstOrNull { it.horizontal == horizontalResizeEdge && it.vertical == verticalResizeEdge }?.box,
                            ),
                    ) {
                        // One handle per corner, centred on it.
                        ResizeCorner.entries.forEach { corner ->
                            val isTop = corner.vertical == ResizeEdge.START
                            val isStart = corner.horizontal == ResizeEdge.START
                            val reach = WIDGET_RESIZE_HANDLE_TOUCH_TARGET_SIZE / 2
                            WidgetResizeHandle(
                                corner = corner,
                                onDrag = { delta ->
                                    showContextMenuForAppWidgetId = null
                                    horizontalResizeEdge = corner.horizontal
                                    verticalResizeEdge = corner.vertical
                                    resizeDeltaPx += delta
                                    // A dragged edge near the viewport's edge scrolls the grid, as a grab-move does, but
                                    // only once pulled outward: a sideways drag must not scroll and grow the height.
                                    val rect = resizeGrid.freeRect(resizingWidget.span, null, corner.vertical, resizeDeltaPx, resizingWidget.minColSpan, resizingWidget.minRowSpan)
                                    val outwardPx = if (isTop) -resizeDeltaPx.y else resizeDeltaPx.y
                                    autoScrollDirection = when {
                                        outwardPx < rowHeightPx / 4 -> 0
                                        isTop -> if (rect.top < scrollState.value + autoScrollEdgeZonePx && scrollState.value > 0) -1 else 0
                                        rect.bottom > scrollState.value + viewportHeightPx - autoScrollEdgeZonePx && scrollState.value < scrollState.maxValue -> 1
                                        else -> 0
                                    }
                                },
                                onDragEnd = endResizeDrag,
                                touchTargetHeight = if (isTop) topHandleHeightDp else WIDGET_RESIZE_HANDLE_TOUCH_TARGET_SIZE,
                                modifier = Modifier
                                    .align(
                                        when (corner) {
                                            ResizeCorner.TOP_START -> Alignment.TopStart
                                            ResizeCorner.TOP_END -> Alignment.TopEnd
                                            ResizeCorner.BOTTOM_END -> Alignment.BottomEnd
                                            ResizeCorner.BOTTOM_START -> Alignment.BottomStart
                                        },
                                    )
                                    .offset(x = if (isStart) -reach else reach, y = if (isTop) -topHandleOffsetDp else reach),
                            )
                        }
                    }
                }

                // Drop-target preview — the cell(s) a grabbed widget would land in if released
                // right now, so the user can see the target before committing (matches how other
                // launchers preview a drag's destination). Drawn after the widgets so it's not
                // hidden underneath any of them; the grabbed widget's own elevation still keeps
                // it visually on top of this.
                val previewWidget = widgets.find { it.appWidgetId == grabbedAppWidgetId }
                val previewRow = dropTargetRow
                val previewCol = dropTargetCol
                if (previewWidget != null && previewRow != null && previewCol != null) {
                    val previewWidth = cellWidth * previewWidget.colSpan + HUB_GRID_GAP * (previewWidget.colSpan - 1)
                    val previewHeight = rowHeight * previewWidget.rowSpan + HUB_GRID_GAP * (previewWidget.rowSpan - 1)
                    val previewOffsetX = (cellWidth + HUB_GRID_GAP) * previewCol
                    val previewOffsetY = (rowHeight + HUB_GRID_GAP) * previewRow
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(previewOffsetX.toPx(density).roundToInt(), previewOffsetY.toPx(density).roundToInt()) }
                            .size(width = previewWidth, height = previewHeight)
                            .testTag("hub_drop_target_preview")
                            .background(Accent.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                            .border(1.dp, Accent, RoundedCornerShape(12.dp)),
                    )
                }
            }
        }
    }
}

/** Room above the first row for a resize outline and its corner arcs, which draw just outside the widget. */
private val HUB_GRID_TOP_PADDING = 8.dp

private val ALL_CORNERS = BoxCorner.entries.toImmutableList()

private val HubWidgetUi.span get() = HubSpan(row, col, colSpan, rowSpan)
private val HubWidgetUi.minColSpan get() = nativeWidgetType?.minSpan()?.cols ?: 1
private val HubWidgetUi.minRowSpan get() = nativeWidgetType?.minSpan()?.rows ?: 1

private fun Dp.toPx(density: Density): Float = with(density) { this@toPx.toPx() }
