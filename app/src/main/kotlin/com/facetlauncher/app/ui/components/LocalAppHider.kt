package com.facetlauncher.app.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

/** Where this is provided, an app's long-press menu offers to hide it. */
@Suppress("CompositionLocalAllowlist") // Read by every app menu, like LocalAppIconEditor.
val LocalAppHider = staticCompositionLocalOf<AppHider?> { null }
