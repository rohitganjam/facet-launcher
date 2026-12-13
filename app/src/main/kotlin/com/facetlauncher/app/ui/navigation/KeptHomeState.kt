package com.facetlauncher.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.round
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.savedstate.compose.LocalSavedStateRegistryOwner

/**
 * Where Home is while it is composed outside the navigation graph, so it can stay loaded under a screen that rose from it. The graph's Home
 * destination is an empty [HomePlaceholder]; Home follows it, so the other screens' slides still carry it.
 */
@Stable
internal class KeptHomeState {
    var placeholders by mutableIntStateOf(0)
    var offset by mutableStateOf(Offset.Zero)
    var origin = Offset.Zero
}

@Composable
internal fun HomePlaceholder(state: KeptHomeState) {
    DisposableEffect(state) {
        state.placeholders++
        onDispose { state.placeholders-- }
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { state.offset = it.positionInRoot() - state.origin })
}

/**
 * [home], composed with its own destination's owners while that destination is showing or covered by a screen that rose from it. While
 * covered it is measured but not placed, so it draws nothing and takes no touches, and coming back doesn't have to build it again.
 */
@Composable
internal fun KeptHome(state: KeptHomeState, navController: NavHostController, home: @Composable () -> Unit) {
    val current by navController.currentBackStackEntryAsState()
    val route = current?.destination?.route ?: return
    val atHome = route == FacetDestinations.HOME
    var covered by remember { mutableStateOf(false) }
    val previous = navController.previousBackStackEntry?.destination?.route
    // Screens opened on top of a risen one leave Home covered; only returning to Home ends that.
    if (atHome) covered = false else if (previous == FacetDestinations.HOME) covered = risesFromHome(FacetDestinations.HOME, route)
    if (!atHome && !covered && state.placeholders == 0) return
    val entry = remember { navController.getBackStackEntry(FacetDestinations.HOME) }
    HomeOwners(entry) {
        Box(
            Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    if (state.placeholders > 0) placeable.place(state.offset.round())
                }
            },
        ) { home() }
    }
}

@Composable
private fun HomeOwners(entry: NavBackStackEntry, content: @Composable () -> Unit) {
    val saveable = rememberSaveableStateHolder()
    CompositionLocalProvider(
        LocalViewModelStoreOwner provides entry,
        LocalLifecycleOwner provides entry,
        LocalSavedStateRegistryOwner provides entry,
    ) {
        saveable.SaveableStateProvider(FacetDestinations.HOME, content)
    }
}
