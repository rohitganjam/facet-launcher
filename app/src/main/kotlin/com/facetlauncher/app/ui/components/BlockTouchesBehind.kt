package com.facetlauncher.app.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * For the root of a full-screen overlay: stops presses on its empty space reaching what is drawn underneath, which a
 * background alone does not. The overlay's own buttons, rows and lists still get their touches.
 */
fun Modifier.blockTouchesBehind(): Modifier = pointerInput(Unit) {}
