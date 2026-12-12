package com.facetlauncher.app.ui.components

import androidx.compose.runtime.Immutable
import com.facetlauncher.app.data.model.AppInfo

/** Hides an app from the active facet, which the menu names in "Hide in …" ([facetName] is null until it is known). */
@Immutable
data class AppHider(val facetName: String?, val hide: (AppInfo) -> Unit)
