package com.facetlauncher.app.ui.drawer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.collections.immutable.ImmutableList

private const val GROUP_SLIDE_MS = 250

/** Which group is on screen and which one is sliding in over it. */
@Stable
private class GroupSlideState(selected: Long?) {
    val offset = Animatable(0f)
    var width by mutableIntStateOf(0)
    var shown by mutableStateOf(selected)
    var incoming by mutableStateOf<Long?>(null)

    /** 1 when [key] sits after the shown group on the bar, so it comes in from the right; -1 when before it. */
    fun side(keys: List<Long>, key: Long?): Int = if (keys.indexOf(key) > keys.indexOf(shown)) 1 else -1

    /**
     * Slides to [target]. A new target cancels the slide in progress and carries on from where the content is; one on the other
     * side of the shown group first slides back, so nothing jumps.
     */
    suspend fun slideTo(target: Long?, keys: List<Long>, onArrive: () -> Unit) {
        if (target == shown) {
            if (incoming != null) offset.animateTo(0f, SPEC)
            incoming = null
            return
        }
        // No slide before the first layout, or from or to a group that is not on the bar.
        if (width > 0 && shown in keys && target in keys) {
            val side = side(keys, target)
            if (incoming != null && side(keys, incoming) != side) offset.animateTo(0f, SPEC)
            incoming = target
            offset.animateTo(-side * width.toFloat(), SPEC)
        }
        onArrive()
        shown = target
        incoming = null
        offset.snapTo(0f)
    }

    private companion object {
        val SPEC = tween<Float>(GROUP_SLIDE_MS, easing = LinearOutSlowInEasing)
    }
}

/**
 * Slides between the Smart groups as [selected] changes, straight to it however far along [keys] it is. [page] draws one group;
 * `settled` is true for the one on screen, which [onArrive] runs just before another takes its place.
 */
@Composable
internal fun DrawerGroupSlide(
    keys: ImmutableList<Long>,
    selected: Long?,
    onArrive: () -> Unit,
    modifier: Modifier = Modifier,
    page: @Composable (key: Long?, settled: Boolean) -> Unit,
) {
    val state = remember { GroupSlideState(selected) }
    val currentKeys by rememberUpdatedState(keys)
    val currentOnArrive by rememberUpdatedState(onArrive)
    LaunchedEffect(selected) { state.slideTo(selected, currentKeys) { currentOnArrive() } }
    Box(modifier.clipToBounds().onSizeChanged { state.width = it.width }) {
        val incoming = state.incoming
        // One keyed loop, so the group sliding in keeps what it composed when it becomes the one shown.
        (if (incoming == null) listOf(state.shown) else listOf(state.shown, incoming)).forEach { group ->
            key(group ?: NO_GROUP) {
                val settled = group == state.shown
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        translationX = state.offset.value + if (settled) 0f else state.side(keys, group) * state.width.toFloat()
                    },
                ) { page(group, settled) }
            }
        }
    }
}

private const val NO_GROUP = -1L
