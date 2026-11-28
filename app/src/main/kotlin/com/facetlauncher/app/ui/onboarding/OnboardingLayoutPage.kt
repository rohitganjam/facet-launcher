package com.facetlauncher.app.ui.onboarding

import com.facetlauncher.app.ui.facets.FacetLayoutSamples
import com.facetlauncher.app.ui.facets.FacetLayoutPager
import com.facetlauncher.app.ui.facets.FacetLayoutCaption
import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.FacetLayoutPreset
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted

/**
 * Picks the first facet's [FacetLayoutPreset]. The previews hold sample apps since the user picks theirs on the next step.
 */
@Composable
fun OnboardingLayoutPage(
    uiState: OnboardingUiState,
    onSelect: (FacetLayoutPreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val presets = FacetLayoutPreset.entries
    val pagerState = rememberPagerState(initialPage = uiState.layout.ordinal) { presets.size }
    val currentOnSelect by rememberUpdatedState(onSelect)
    LaunchedEffect(pagerState) { snapshotFlow { pagerState.currentPage }.collect { currentOnSelect(presets[it]) } }

    Column(modifier = modifier.fillMaxSize().testTag("onboarding_layout_page")) {
        Column(modifier = Modifier.padding(horizontal = 24.dp).padding(top = 12.dp)) {
            Text(text = stringResource(R.string.onboarding_layout_headline), style = MaterialTheme.typography.headlineSmall, color = Ink)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = stringResource(R.string.onboarding_layout_subhead), style = MaterialTheme.typography.bodyLarge, color = Muted)
        }
        FacetLayoutPager(
            samples = FacetLayoutSamples(uiState.settings, uiState.homeWallpaper, uiState.layoutPreviewApps, uiState.dockApps),
            pagerState = pagerState,
            modifier = Modifier.weight(1f).padding(vertical = 20.dp),
        )
        FacetLayoutCaption(preset = presets[pagerState.currentPage])
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Preview(name = "Dark", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OnboardingLayoutPagePreview() {
    FacetLauncherTheme {
        OnboardingLayoutPage(uiState = OnboardingUiState(), onSelect = {})
    }
}
