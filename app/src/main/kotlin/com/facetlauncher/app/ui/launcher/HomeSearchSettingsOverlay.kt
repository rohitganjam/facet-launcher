package com.facetlauncher.app.ui.launcher

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.facetlauncher.app.ui.components.blockTouchesBehind
import com.facetlauncher.app.ui.settings.SearchSettingsScreen
import com.facetlauncher.app.ui.theme.FACET_TRANSITION_DURATION_MS
import com.facetlauncher.app.ui.theme.FacetTransitionEasing

/** The Search screen over the app drawer, so Back returns to the drawer and whatever was typed into search. */
@Composable
internal fun HomeSearchSettingsOverlay(overlays: HomeOverlayState) {
    AnimatedVisibility(
        visible = overlays.showSearchSettings,
        enter = fadeIn(animationSpec = tween(FACET_TRANSITION_DURATION_MS, easing = FacetTransitionEasing)),
        exit = fadeOut(animationSpec = tween(FACET_TRANSITION_DURATION_MS, easing = FacetTransitionEasing)),
        modifier = Modifier.testTag("search_settings_overlay"),
    ) {
        // Composed after the search sheet's own back handler, so Back closes this first.
        BackHandler { overlays.showSearchSettings = false }
        SearchSettingsScreen(onBack = { overlays.showSearchSettings = false }, modifier = Modifier.blockTouchesBehind())
    }
}
