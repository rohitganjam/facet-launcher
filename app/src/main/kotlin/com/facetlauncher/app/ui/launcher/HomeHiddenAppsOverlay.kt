package com.facetlauncher.app.ui.launcher

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.hilt.navigation.compose.hiltViewModel
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.ui.hidden.HiddenAppsRoute
import com.facetlauncher.app.ui.hidden.HiddenAppsViewModel
import com.facetlauncher.app.ui.theme.FACET_TRANSITION_DURATION_MS
import com.facetlauncher.app.ui.theme.FacetTransitionEasing

/** The active facet's hidden apps, an in-place overlay over the app drawer. Closing it also closes its picker. */
@Composable
internal fun HomeHiddenAppsOverlay(
    overlays: HomeOverlayState,
    onAppClick: (AppInfo) -> Unit,
    // The same instance the route below resolves, held here to close the picker once the overlay is gone.
    viewModel: HiddenAppsViewModel = hiltViewModel(),
) {
    val visible = overlays.showHiddenApps
    LaunchedEffect(visible) { if (!visible) viewModel.onDonePicking() }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(FACET_TRANSITION_DURATION_MS, easing = FacetTransitionEasing)),
        exit = fadeOut(animationSpec = tween(FACET_TRANSITION_DURATION_MS, easing = FacetTransitionEasing)),
        modifier = Modifier.testTag("hidden_apps_overlay"),
    ) {
        HiddenAppsRoute(onClose = { overlays.showHiddenApps = false }, onAppClick = onAppClick)
    }
}
