package com.facetlauncher.app.ui.launcher

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.clockStackLimit
import com.facetlauncher.app.ui.components.HiddenListDialog
import com.facetlauncher.app.ui.components.HiddenPartDialog
import com.facetlauncher.app.domain.HiddenAdd
import com.facetlauncher.app.ui.home.HomeUiState
import com.facetlauncher.app.ui.home.widget.ClockWidgetPickerTarget

/** The questions Home asks before adding to a part the facet hides: an app or folder from a menu, or a widget. */
@Composable
internal fun HomeHiddenPartDialogs(
    homeUiState: HomeUiState,
    state: HomeRouteState,
    hiddenAdd: HiddenAdd?,
    onConfirmHiddenAdd: (show: Boolean) -> Unit,
    onCancelHiddenAdd: () -> Unit,
    onShowWidgetStack: (facetId: Long) -> Unit,
) {
    hiddenAdd?.let { HiddenListDialog(it, onConfirm = onConfirmHiddenAdd, onCancel = onCancelHiddenAdd) }

    val facet = homeUiState.facets.find { it.id == state.hiddenWidgetsFacetId } ?: return
    val count = facet.clockStack.size
    // A full stack has no room to add to, so only showing it is offered.
    val full = count >= clockStackLimit(homeUiState.isPro)
    val context = LocalContext.current
    val keptMessage = stringResource(R.string.hidden_widgets_kept)
    fun close() {
        state.hiddenWidgetsFacetId = null
    }
    fun openPicker() {
        state.overlays.clockWidgetPickerTarget = ClockWidgetPickerTarget.Add(facet.id)
        state.overlays.showClockWidgetPicker = true
    }
    HiddenPartDialog(
        title = stringResource(R.string.hidden_widgets_title),
        message = if (count == 0) {
            stringResource(R.string.hidden_widgets_empty)
        } else {
            stringResource(R.string.hidden_widgets_content, pluralStringResource(R.plurals.format_count_items, count, count))
        },
        showLabel = stringResource(if (full) R.string.hidden_part_show else R.string.hidden_part_add_and_show),
        onShowClick = {
            close()
            onShowWidgetStack(facet.id)
            if (!full) openPicker()
        },
        onAddOnly = if (full) {
            null
        } else {
            {
                close()
                Toast.makeText(context, keptMessage, Toast.LENGTH_SHORT).show()
                openPicker()
            }
        },
        onDismiss = ::close,
    )
}
