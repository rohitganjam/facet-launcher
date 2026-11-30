package com.facetlauncher.app.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import com.facetlauncher.app.data.model.AppInfo

/** Hides an app from the active facet. Where it is provided, an app's long-press menu offers "Hide". */
@Suppress("CompositionLocalAllowlist") // Read by every app menu, like LocalAppIconEditor.
val LocalAppHider = staticCompositionLocalOf<((AppInfo) -> Unit)?> { null }
