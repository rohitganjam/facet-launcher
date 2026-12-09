package com.facetlauncher.app.data.model

import androidx.annotation.StringRes
import com.facetlauncher.app.R

/** F2 — which source populates a facet's home app list. Favorites is manually curated; Recents/Most Used come from Facet's own launch history, or Android's usage statistics while Usage access is on (`LaunchHistoryRepository`). */
enum class ListContentMode(@param:StringRes val displayNameRes: Int) {
    FAVORITES(R.string.list_content_mode_favorites),
    RECENTS(R.string.list_content_mode_recents),
    MOST_USED(R.string.list_content_mode_most_used),
}
