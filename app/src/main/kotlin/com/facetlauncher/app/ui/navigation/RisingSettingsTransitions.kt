package com.facetlauncher.app.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import com.facetlauncher.app.ui.theme.FACET_TRANSITION_DURATION_MS

/**
 * Whether going from route [from] to route [to] opens launcher or facet settings from Home, where their buttons sit at the bottom of the
 * screen (Home's menu, the drawer's sheet, Switch Facets). From inside Settings, facet settings slide sideways like any sub-screen.
 */
internal fun risesFromHome(from: String?, to: String?): Boolean =
    from == FacetDestinations.HOME && (to == FacetDestinations.SETTINGS || to == FacetDestinations.FACET_SETTINGS)

/** Those two screens rise over a still Home and drop back to it. Each is `null` for every other move, which slides sideways. */
internal class RisingSettingsTransitions {

    /** Gentler at both ends than the sideways slide, whose front-loaded curve reads as the screen jumping up or just vanishing. */
    private val gentle = tween<IntOffset>(FACET_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing)

    private val AnimatedContentTransitionScope<NavBackStackEntry>.opening: Boolean
        get() = risesFromHome(initialState.destination.route, targetState.destination.route)

    private val AnimatedContentTransitionScope<NavBackStackEntry>.closing: Boolean
        get() = risesFromHome(targetState.destination.route, initialState.destination.route)

    fun enter(scope: AnimatedContentTransitionScope<NavBackStackEntry>): EnterTransition? =
        if (scope.opening) slideInVertically(gentle) { it } else null

    /** Home holds at full strength while the screen covers it. */
    fun exit(scope: AnimatedContentTransitionScope<NavBackStackEntry>): ExitTransition? =
        if (scope.opening) fadeOut(tween(FACET_TRANSITION_DURATION_MS), targetAlpha = 1f) else null

    fun popEnter(scope: AnimatedContentTransitionScope<NavBackStackEntry>): EnterTransition? =
        if (scope.closing) EnterTransition.None else null

    fun popExit(scope: AnimatedContentTransitionScope<NavBackStackEntry>): ExitTransition? =
        if (scope.closing) slideOutVertically(gentle) { it } else null

}
