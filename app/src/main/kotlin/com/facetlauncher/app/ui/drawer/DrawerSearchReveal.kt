package com.facetlauncher.app.ui.drawer

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import com.facetlauncher.app.ui.theme.FACET_TRANSITION_DURATION_MS
import com.facetlauncher.app.ui.theme.FacetTransitionEasing
import kotlin.math.hypot
import kotlin.math.max

/** Search opens slower than the other transitions, so its content has arrived by the time it is all showing. */
internal const val SEARCH_OPEN_DURATION_MS = 550

/**
 * Shows the content through a circle that grows from [origin] (root coordinates; the top right corner until it is known) until
 * it covers everything, and shrinks back on the way out. [instantExit] drops the way out; not [enabled] changes nothing.
 */
@Composable
internal fun AnimatedVisibilityScope.revealFrom(origin: () -> Offset, enabled: Boolean, instantExit: Boolean): Modifier {
    if (!enabled) return Modifier
    val progress by transition.animateFloat(
        transitionSpec = {
            when {
                // FacetTransitionEasing covers most of the way in the first third, too quick for a circle growing from a corner.
                targetState == EnterExitState.Visible -> tween(SEARCH_OPEN_DURATION_MS, easing = FastOutSlowInEasing)
                instantExit -> snap()
                else -> tween(FACET_TRANSITION_DURATION_MS, easing = FacetTransitionEasing)
            }
        },
        label = "searchReveal",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    var position by remember { mutableStateOf(Offset.Zero) }
    val path = remember { Path() }
    return Modifier
        .onGloballyPositioned { position = it.positionInRoot() }
        .drawWithContent {
            val from = origin()
            val centre = if (from == Offset.Unspecified) Offset(size.width, 0f) else from - position
            val radius = progress * hypot(max(centre.x, size.width - centre.x), max(centre.y, size.height - centre.y))
            path.rewind()
            path.addOval(Rect(centre, radius))
            clipPath(path) { this@drawWithContent.drawContent() }
        }
}

/** The search sheet's slide up from the bottom edge, or nothing when [slides] is false. */
internal fun bottomSheetEnter(slides: Boolean, spec: FiniteAnimationSpec<IntOffset>): EnterTransition =
    if (slides) slideInVertically(spec) { it } else EnterTransition.None

internal fun bottomSheetExit(slides: Boolean, spec: FiniteAnimationSpec<IntOffset>): ExitTransition =
    if (slides) slideOutVertically(spec) { it } else ExitTransition.None
