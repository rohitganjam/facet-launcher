package com.facetlauncher.app.ui.facets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.FacetLayoutPreset
import com.facetlauncher.app.ui.components.PrimaryButton
import com.facetlauncher.app.ui.components.TextActionButton
import com.facetlauncher.app.ui.components.ThemedModalBottomSheet
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted

/** How much of the screen's height the preview cards take. */
private const val CARD_HEIGHT_FRACTION = 0.48f

/**
 * Which layout a facet takes: asked when one is added, and opened from a facet's settings to change it. [onPick] gets the
 * chosen layout; [onUseDefaults], only offered when adding, takes none. Swiping the sheet away picks nothing. [current]
 * is the card it opens on, and [customize] puts an existing facet's own content in the previews. A test host passes its
 * own [viewModel].
 */
@Composable
internal fun FacetLayoutSheet(
    subtitle: String,
    onPick: (FacetLayoutPreset) -> Unit,
    onDismiss: () -> Unit,
    onUseDefaults: (() -> Unit)? = null,
    current: FacetLayoutPreset? = null,
    customize: (FacetLayoutSamples) -> FacetLayoutSamples = { it },
    viewModel: FacetLayoutPreviewViewModel? = null,
) {
    val previews = viewModel ?: hiltViewModel<FacetLayoutPreviewViewModel>()
    val samples by previews.samples.collectAsStateWithLifecycle()
    LaunchedEffect(previews) { previews.refreshWallpaper() }
    ThemedModalBottomSheet(onDismissRequest = onDismiss, skipPartiallyExpanded = true) {
        FacetLayoutSheetContent(samples = customize(samples), subtitle = subtitle, onPick = onPick, onUseDefaults = onUseDefaults, current = current)
    }
}

@Composable
internal fun FacetLayoutSheetContent(
    samples: FacetLayoutSamples,
    subtitle: String,
    onPick: (FacetLayoutPreset) -> Unit,
    modifier: Modifier = Modifier,
    onUseDefaults: (() -> Unit)? = null,
    current: FacetLayoutPreset? = null,
) {
    val pagerState = rememberPagerState(initialPage = current?.ordinal ?: 0) { FacetLayoutPreset.entries.size }
    val shown = FacetLayoutPreset.entries[pagerState.currentPage]
    val cardHeight = (LocalConfiguration.current.screenHeightDp * CARD_HEIGHT_FRACTION).dp

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().testTag("layout_sheet"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Text(text = stringResource(R.string.layout_sheet_title), style = MaterialTheme.typography.titleLarge, color = Ink)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
        Spacer(modifier = Modifier.height(16.dp))
        FacetLayoutPager(samples = samples, pagerState = pagerState, modifier = Modifier.height(cardHeight))
        Spacer(modifier = Modifier.height(16.dp))
        FacetLayoutCaption(preset = shown)
        Spacer(modifier = Modifier.height(12.dp))
        PrimaryButton(
            text = stringResource(R.string.layout_sheet_use_layout, stringResource(shown.displayNameRes)),
            onClick = { onPick(shown) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).testTag("layout_sheet_use"),
        )
        if (onUseDefaults != null) {
            TextActionButton(
                text = stringResource(R.string.add_facet_sheet_use_defaults),
                onClick = onUseDefaults,
                color = Muted,
                modifier = Modifier.padding(vertical = 4.dp).testTag("layout_sheet_use_defaults"),
            )
        } else {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
