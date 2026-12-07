package com.facetlauncher.app.ui.hub

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.center
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.room.Room
import com.facetlauncher.app.data.WidgetPlacementRepository
import com.facetlauncher.app.data.local.FacetDatabase
import com.facetlauncher.app.data.local.WidgetPlacementEntity
import com.facetlauncher.app.data.widget.AppWidgetRepository
import com.facetlauncher.app.domain.DeleteWidgetUseCase
import com.facetlauncher.app.domain.ObserveHubStateUseCase
import com.facetlauncher.app.domain.ResolveWidgetResizeUseCase
import com.facetlauncher.app.domain.CompactWidgetsUseCase
import com.facetlauncher.app.domain.FlowPackWidgetsUseCase
import com.facetlauncher.app.domain.LandscapeHubUseCase
import com.facetlauncher.app.domain.OrderWidgetsForLandscapeUseCase
import com.facetlauncher.app.domain.ReorderLandscapeWidgetUseCase
import com.facetlauncher.app.domain.ResolveWidgetDropUseCase
import com.facetlauncher.app.data.model.NativeWidgetRef
import com.facetlauncher.app.data.model.NativeWidgetType
import com.facetlauncher.app.ui.nativewidget.NativeWidgetActions
import com.facetlauncher.app.ui.nativewidget.NativeWidgetEnvironment
import org.junit.Assert.assertEquals
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import org.junit.Rule
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

/**
 * Milestone 6 — long-press grab (move) and release-in-place (context menu) gestures.
 *
 * [AppWidgetRepository] is mocked because resize mode requires a *resolved* (non-orphaned)
 * widget — [ObserveHubStateUseCase] derives that from [AppWidgetRepository.getAppWidgetInfo].
 */
class HubGestureTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var repository: WidgetPlacementRepository

    private fun placement(id: Int, row: Int, col: Int, colSpan: Int = 1, rowSpan: Int = 1) = WidgetPlacementEntity(
        appWidgetId = id,
        providerPackageName = "com.example.widgets",
        providerClassName = ".Provider",
        row = row,
        col = col,
        colSpan = colSpan,
        rowSpan = rowSpan,
    )

    private fun <T> eqNonNull(value: T): T = eq(value) ?: value

    private fun resolvableInfo() = AppWidgetProviderInfo()

    private fun setContent(placements: List<WidgetPlacementEntity>, resolvable: Set<Int> = emptySet(), nativeWidgets: NativeWidgetEnvironment = NativeWidgetEnvironment()) {
        composeRule.setContent {
            val context = LocalContext.current
            val viewModel = remember {
                val database = Room.inMemoryDatabaseBuilder(context, FacetDatabase::class.java).allowMainThreadQueries().build()
                val widgetPlacementRepository = WidgetPlacementRepository(database.widgetPlacementDao())
                repository = widgetPlacementRepository
                runBlocking { placements.forEach { widgetPlacementRepository.upsert(it) } }
                val appWidgetRepository = mock(AppWidgetRepository::class.java)
                `when`(appWidgetRepository.observeProviderChanges()).thenReturn(emptyFlow())
                resolvable.forEach { id ->
                    val info = resolvableInfo()
                    `when`(appWidgetRepository.getAppWidgetInfo(id)).thenReturn(info)
                    `when`(appWidgetRepository.getProviderLabel(id)).thenReturn("Widget")
                    `when`(appWidgetRepository.createHostView(eqNonNull(context), eqNonNull(id), eqNonNull(info))).thenReturn(AppWidgetHostView(context))
                }
                HubViewModel(
                    ObserveHubStateUseCase(widgetPlacementRepository, appWidgetRepository),
                    appWidgetRepository,
                    widgetPlacementRepository,
                    DeleteWidgetUseCase(widgetPlacementRepository, appWidgetRepository),
                    ResolveWidgetDropUseCase(),
                    ResolveWidgetResizeUseCase(),
                    CompactWidgetsUseCase(),
                    LandscapeHubUseCase(OrderWidgetsForLandscapeUseCase(), FlowPackWidgetsUseCase(), ReorderLandscapeWidgetUseCase()),
                )
            }
            FacetLauncherTheme {
                HubScreen(onAddClick = {}, onManageClick = {}, nativeWidgets = nativeWidgets, viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()
    }

    private fun cellWidthPxOf(appWidgetId: Int): Float =
        composeRule.onNodeWithTag("hub_widget_tile_$appWidgetId").fetchSemanticsNode().size.width.toFloat()

    private fun cellHeightPxOf(appWidgetId: Int): Float =
        composeRule.onNodeWithTag("hub_widget_tile_$appWidgetId").fetchSemanticsNode().size.height.toFloat()

    private fun awaitPlacement(id: Int, predicate: (WidgetPlacementEntity?) -> Boolean) {
        composeRule.waitUntil(timeoutMillis = 3_000) {
            runBlocking { predicate(repository.getById(id)) }
        }
    }

    private fun longPress(tag: String) {
        composeRule.onNodeWithTag(tag).performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()
    }

    private fun TouchInjectionScope.stepMoveBy(totalDelta: Offset, steps: Int = 12) {
        repeat(steps) { moveBy(totalDelta / steps.toFloat()) }
    }

    @Test
    fun draggingOntoAnEmptyCellMovesTheWidgetThere() {
        setContent(listOf(placement(id = 1, row = 0, col = 0)))
        val cellWidth = cellWidthPxOf(1)

        longPress("hub_widget_tile_1")
        composeRule.onNodeWithTag("hub_widget_tile_1").performTouchInput {
            stepMoveBy(Offset(cellWidth, 0f))
            up()
        }

        awaitPlacement(1) { it?.col == 1 && it.row == 0 }
    }

    @Test
    fun aWidgetMovedBeforeStillDropsRelativeToWhereItIsNow() {
        // Given a widget that was already dragged one cell right, so it now sits at column 1
        setContent(listOf(placement(id = 1, row = 0, col = 0)))
        val cellWidth = cellWidthPxOf(1)
        longPress("hub_widget_tile_1")
        composeRule.onNodeWithTag("hub_widget_tile_1").performTouchInput {
            stepMoveBy(Offset(cellWidth, 0f))
            up()
        }
        awaitPlacement(1) { it?.col == 1 && it.row == 0 }
        composeRule.waitForIdle()

        // When it is dragged one more cell right from there
        longPress("hub_widget_tile_1")
        composeRule.onNodeWithTag("hub_widget_tile_1").performTouchInput {
            stepMoveBy(Offset(cellWidth, 0f))
        }

        // Then the preview is at column 2, and so is the drop (a stale origin of column 0 gave column 1)
        composeRule.onNodeWithTag("hub_drop_target_preview").assertExists()
        composeRule.onNodeWithTag("hub_widget_tile_1").performTouchInput { up() }
        awaitPlacement(1) { it?.col == 2 && it.row == 0 }
    }

    @Test
    fun draggingOntoAnOccupiedCellDisplacesTheOccupantRight() {
        setContent(listOf(placement(id = 1, row = 0, col = 0), placement(id = 2, row = 0, col = 1)))
        val cellWidth = cellWidthPxOf(1)

        longPress("hub_widget_tile_1")
        composeRule.onNodeWithTag("hub_widget_tile_1").performTouchInput {
            stepMoveBy(Offset(cellWidth, 0f))
            up()
        }
        composeRule.waitForIdle()

        awaitPlacement(1) { it?.col == 1 && it.row == 0 }
        awaitPlacement(2) { it?.col == 2 && it.row == 0 }
    }

    @Test
    fun releasingALongPressWithoutMovingOpensTheMenuAndResizeModeTogether() {
        // Given a widget with neither its menu nor its handles showing
        setContent(listOf(placement(id = 10, row = 0, col = 0)), resolvable = setOf(10))
        composeRule.onNodeWithText("Remove widget").assertDoesNotExist()
        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").assertDoesNotExist()

        // When it is long-pressed and released in place
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }

        // Then the menu opens without a resize item, and all four resize handles are already up
        composeRule.onNodeWithText("Remove widget").assertExists()
        composeRule.onNodeWithText("Resize widget").assertDoesNotExist()
        composeRule.onNodeWithTag("hub_resize_handle_top_start").assertExists()
        composeRule.onNodeWithTag("hub_resize_handle_top_end").assertExists()
        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").assertExists()
        composeRule.onNodeWithTag("hub_resize_handle_bottom_start").assertExists()
    }

    @Test
    fun draggingAHandleWhileTheMenuIsOpenClosesTheMenuAndResizes() {
        // Given a widget whose menu and handles came up together
        setContent(listOf(placement(id = 10, row = 0, col = 0)), resolvable = setOf(10))
        val cellWidth = cellWidthPxOf(10)
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }
        composeRule.onNodeWithText("Remove widget").assertExists()

        // When a handle is dragged one cell right
        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").performTouchInput {
            down(center)
            stepMoveBy(Offset(cellWidth, 0f))
            up()
        }

        // Then the menu is gone, the widget grew, and resize mode is still on
        composeRule.onNodeWithText("Remove widget").assertDoesNotExist()
        awaitPlacement(10) { it?.colSpan == 2 && it.rowSpan == 1 }
        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").assertExists()
    }

    @Test
    fun releasingAnOrphanedWidgetInPlaceOpensTheMenuWithoutResizeHandles() {
        // Given a widget whose app is gone
        setContent(listOf(placement(id = 11, row = 0, col = 0, colSpan = 2, rowSpan = 2)))

        // When it is long-pressed and released in place
        longPress("hub_widget_tile_11")
        composeRule.onNodeWithTag("hub_widget_tile_11").performTouchInput { up() }

        // Then only the menu shows: an orphan can't be resized
        composeRule.onNodeWithText("Remove widget").assertExists()
        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").assertDoesNotExist()
    }

    @Test
    fun theContextMenuOffersConfigureForAWidgetFacetDrawsAndNotForAHostedOne() {
        // Given an Agenda, a Now playing widget and a hosted widget on the Hub
        var configured: NativeWidgetRef? = null
        val environment = NativeWidgetEnvironment(actions = NativeWidgetActions(onConfigure = { configured = it }))
        setContent(
            listOf(
                placement(id = -5, row = 0, col = 0).copy(nativeWidgetType = NativeWidgetType.AGENDA),
                placement(id = -6, row = 1, col = 0).copy(nativeWidgetType = NativeWidgetType.NOW_PLAYING),
                placement(id = 10, row = 2, col = 0),
            ),
            resolvable = setOf(10),
            nativeWidgets = environment,
        )

        // When the Agenda's menu is opened (a long-press released in place)
        longPress("hub_widget_tile_-5")
        composeRule.onNodeWithTag("hub_widget_tile_-5").performTouchInput { up() }

        // Then it offers Configure, which opens its settings
        composeRule.onNodeWithText("Configure widget").performClick()
        assertEquals(NativeWidgetRef.Hub(-5), configured)

        // And so does Now playing (every widget Facet draws has a background setting)
        longPress("hub_widget_tile_-6")
        composeRule.onNodeWithTag("hub_widget_tile_-6").performTouchInput { up() }
        composeRule.onNodeWithText("Configure widget").performClick()
        assertEquals(NativeWidgetRef.Hub(-6), configured)

        // But the hosted widget does not
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }
        composeRule.onNodeWithText("Remove widget").assertExists()
        composeRule.onNodeWithText("Configure widget").assertDoesNotExist()
    }

    @Test
    fun selectingRemoveWidgetFromMenuDeletesTheWidget() {
        setContent(listOf(placement(id = 10, row = 0, col = 0)), resolvable = setOf(10))
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }

        composeRule.onNodeWithText("Remove widget").performClick()

        awaitPlacement(10) { it == null }
    }

    @Test
    fun draggingTheCornerHandleSidewaysGrowsOnlyWidth() {
        setContent(listOf(placement(id = 10, row = 0, col = 0)), resolvable = setOf(10))
        val cellWidth = cellWidthPxOf(10)
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }

        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").performTouchInput {
            down(center)
            stepMoveBy(Offset(cellWidth, 0f))
            up()
        }

        awaitPlacement(10) { it?.colSpan == 2 && it.rowSpan == 1 }
    }

    @Test
    fun resizeBoxFollowsTheFingerBetweenCellsAndOutlinesTheCellsItWillTake() {
        // Given a one-cell widget in resize mode
        setContent(listOf(placement(id = 10, row = 0, col = 0)), resolvable = setOf(10))
        val cellWidth = cellWidthPxOf(10)
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }

        // When the corner handle is held a third of a cell past the edge
        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").performTouchInput {
            down(center)
            stepMoveBy(Offset(cellWidth / 3, 0f))
        }
        composeRule.waitForIdle()

        // Then the widget is that much wider, not stepped, and the outline still covers one cell
        val width = cellWidthPxOf(10)
        assertTrue("width $width should be about ${cellWidth * 4 / 3}", abs(width - cellWidth * 4 / 3) < 3f)
        val outline = composeRule.onNodeWithTag("hub_resize_target_preview").fetchSemanticsNode().size.width.toFloat()
        assertTrue("outline $outline should be one cell, $cellWidth", abs(outline - cellWidth) < 2f)

        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").performTouchInput { up() }
        awaitPlacement(10) { it?.colSpan == 1 }
    }

    @Test
    fun draggingTheCornerHandleDownGrowsOnlyHeight() {
        setContent(listOf(placement(id = 10, row = 0, col = 0)), resolvable = setOf(10))
        val cellHeight = cellHeightPxOf(10)
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }

        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").performTouchInput {
            down(center)
            stepMoveBy(Offset(0f, cellHeight))
            up()
        }

        awaitPlacement(10) { it?.colSpan == 1 && it.rowSpan == 2 }
    }

    @Test
    fun movingAWidgetAfterResizingItPreservesTheNewSpan() {
        setContent(listOf(placement(id = 10, row = 0, col = 0)), resolvable = setOf(10))
        val cellWidth = cellWidthPxOf(10)
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }
        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").performTouchInput {
            down(center)
            stepMoveBy(Offset(cellWidth, 0f))
            up()
        }
        awaitPlacement(10) { it?.colSpan == 2 }

        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput {
            stepMoveBy(Offset(cellWidth, 0f))
            up()
        }

        awaitPlacement(10) { it?.row == 0 && it.col == 1 && it.colSpan == 2 && it.rowSpan == 1 }
    }

    @Test
    fun shrinkingAWidgetCommits() {
        setContent(listOf(placement(id = 10, row = 0, col = 0, colSpan = 2, rowSpan = 2)), resolvable = setOf(10))
        val cellWidth = cellWidthPxOf(10) / 2
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }

        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").performTouchInput {
            down(center)
            stepMoveBy(Offset(-cellWidth, 0f))
            up()
        }

        awaitPlacement(10) { it?.colSpan == 1 && it.rowSpan == 2 }
    }

    @Test
    fun growingIntoANeighborPushesItDownRatherThanRejectingTheResize() {
        setContent(
            listOf(placement(id = 10, row = 0, col = 0), placement(id = 11, row = 0, col = 1)),
            resolvable = setOf(10),
        )
        val cellWidth = cellWidthPxOf(10)
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }

        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").performTouchInput {
            down(center)
            stepMoveBy(Offset(cellWidth, 0f))
            up()
        }

        awaitPlacement(10) { it?.colSpan == 2 }
        // Pushed straight down out of the grown widget's way, not sideways.
        awaitPlacement(11) { it?.row == 1 && it.col == 1 }
    }

    @Test
    fun tappingOutsideAWidgetWhileResizingDismissesResizeMode() {
        setContent(listOf(placement(id = 10, row = 0, col = 0)), resolvable = setOf(10))
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }

        composeRule.onNodeWithTag("hub_grid").performTouchInput {
            down(Offset(centerX, bottom - 20f))
            up()
        }

        composeRule.onNodeWithTag("hub_resize_handle_top_start").assertDoesNotExist()
        composeRule.onNodeWithTag("hub_resize_handle_top_end").assertDoesNotExist()
        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").assertDoesNotExist()
        composeRule.onNodeWithTag("hub_resize_handle_bottom_start").assertDoesNotExist()
    }

    @Test
    fun tappingAnotherWidgetWhileResizingOnlyCancelsResizeAndDoesNotActOnThatWidget() {
        // An orphaned widget's Remove button is a real clickable Compose target, so it doubles
        // here as the only way this test harness can observe whether a tap actually reached the
        // OTHER widget's own content (the embedded AppWidgetHostView in the non-orphaned case has
        // no observable click side effect under test).
        setContent(
            listOf(placement(id = 10, row = 0, col = 0), placement(id = 11, row = 0, col = 2, colSpan = 2, rowSpan = 2)),
            resolvable = setOf(10),
        )
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }
        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").assertExists()

        // A real touch tap — not performClick(), which fires the target's semantics action
        // directly and would bypass the very hit-testing/overlay this is meant to exercise —
        // landing on the OTHER widget's own Remove button while resize mode is active.
        composeRule.onNodeWithTag("hub_orphaned_remove").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()

        // Resize mode is cancelled, but the tap must NOT also have removed the widget.
        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").assertDoesNotExist()
        awaitPlacement(11) { it != null }

        // A second, separate tap on the same button — now that resize mode is already off —
        // reaches it normally.
        composeRule.onNodeWithTag("hub_orphaned_remove").performTouchInput {
            down(center)
            up()
        }
        awaitPlacement(11) { it == null }
    }

    @Test
    fun resizeModeStaysActiveAfterCommittingOneHandleDragAndOnlyEndsOnTapAway() {
        setContent(listOf(placement(id = 10, row = 0, col = 0)), resolvable = setOf(10))
        val cellWidth = cellWidthPxOf(10)
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }

        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").performTouchInput {
            down(center)
            stepMoveBy(Offset(cellWidth, 0f))
            up()
        }
        awaitPlacement(10) { it?.colSpan == 2 }

        // Committing the resize via one handle must NOT exit resize mode — the border and all
        // four handles stay up so the user can immediately grab a different handle.
        composeRule.onNodeWithTag("hub_resize_handle_top_start").assertExists()
        composeRule.onNodeWithTag("hub_resize_handle_top_end").assertExists()
        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").assertExists()
        composeRule.onNodeWithTag("hub_resize_handle_bottom_start").assertExists()

        // Only tapping away from the widget/handles — the pre-existing cancellation path — ends it.
        composeRule.onNodeWithTag("hub_grid").performTouchInput {
            down(Offset(centerX, bottom - 20f))
            up()
        }

        composeRule.onNodeWithTag("hub_resize_handle_top_start").assertDoesNotExist()
        composeRule.onNodeWithTag("hub_resize_handle_top_end").assertDoesNotExist()
        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").assertDoesNotExist()
        composeRule.onNodeWithTag("hub_resize_handle_bottom_start").assertDoesNotExist()
    }

    @Test
    fun draggingTheSameHandleTwiceInOneResizeSessionCompoundsFromTheJustCommittedSpan() {
        // Given a widget already grown once via the right handle
        setContent(listOf(placement(id = 10, row = 0, col = 0)), resolvable = setOf(10))
        val cellWidth = cellWidthPxOf(10)
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }
        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").performTouchInput {
            down(center)
            stepMoveBy(Offset(cellWidth, 0f))
            up()
        }
        awaitPlacement(10) { it?.colSpan == 2 }

        // When the same handle is dragged again within the same resize session
        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").performTouchInput {
            down(center)
            stepMoveBy(Offset(cellWidth, 0f))
            up()
        }

        // Then the second drag grows from the already-committed span of 2, not from the
        // pre-first-drag span of 1 — regression test for a stale-closure bug where
        // WidgetResizeHandle's onDrag/onDragEnd were captured once at mount instead of via
        // rememberUpdatedState, so a second drag on the same handle recomputed off the
        // widget's span from before the first commit and silently reverted/shrank it.
        awaitPlacement(10) { it?.colSpan == 3 }
    }

    @Test
    fun resizeHandleAtEdgeIsStillInteractive() {
        setContent(listOf(placement(id = 10, row = 0, col = 4)), resolvable = setOf(10))
        val cellWidth = cellWidthPxOf(10)
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }
        
        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").assertExists()

        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").performTouchInput {
            down(center)
            stepMoveBy(Offset(-cellWidth / 2, 0f))
            up()
        }
    }

    @Test
    fun draggingACornerDiagonallyGrowsWidthAndHeightTogether() {
        setContent(listOf(placement(id = 10, row = 0, col = 0)), resolvable = setOf(10))
        val cellWidth = cellWidthPxOf(10)
        val cellHeight = cellHeightPxOf(10)
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }

        composeRule.onNodeWithTag("hub_resize_handle_bottom_end").performTouchInput {
            down(center)
            stepMoveBy(Offset(cellWidth, cellHeight))
            up()
        }

        awaitPlacement(10) { it?.colSpan == 2 && it.rowSpan == 2 }
    }

    @Test
    fun draggingTheTopStartCornerKeepsTheOppositeCornerFixed() {
        setContent(listOf(placement(id = 10, row = 0, col = 2, colSpan = 2)), resolvable = setOf(10))
        val cellWidth = cellWidthPxOf(10) / 2
        longPress("hub_widget_tile_10")
        composeRule.onNodeWithTag("hub_widget_tile_10").performTouchInput { up() }

        composeRule.onNodeWithTag("hub_resize_handle_top_start").performTouchInput {
            down(center)
            stepMoveBy(Offset(-cellWidth, 0f))
            up()
        }

        awaitPlacement(10) { it?.row == 0 && it.col == 1 && it.colSpan == 3 && it.rowSpan == 1 }
    }
}
