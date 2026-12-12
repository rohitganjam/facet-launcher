package com.facetlauncher.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.AppCategory

private val SMART_CATEGORY_LABELS: Map<AppCategory, Int> = mapOf(
    AppCategory.SOCIAL to R.string.smart_category_social,
    AppCategory.COMMUNICATION to R.string.smart_category_communication,
    AppCategory.BOOKS to R.string.smart_category_books,
    AppCategory.EDUCATION to R.string.smart_category_education,
    AppCategory.FOOD to R.string.smart_category_food,
    AppCategory.SECURITY to R.string.smart_category_security,
    AppCategory.CUSTOMIZATION to R.string.smart_category_customization,
    AppCategory.GAMES to R.string.smart_category_games,
    AppCategory.MEDIA to R.string.smart_category_media,
    AppCategory.PHOTOS to R.string.smart_category_photos,
    AppCategory.NEWS to R.string.smart_category_news,
    AppCategory.PRODUCTIVITY to R.string.smart_category_productivity,
    AppCategory.FINANCE to R.string.smart_category_finance,
    AppCategory.SHOPPING to R.string.smart_category_shopping,
    AppCategory.MAPS_TRAVEL to R.string.smart_category_maps_travel,
    AppCategory.TOOLS to R.string.smart_category_tools,
    AppCategory.HEALTH to R.string.smart_category_health,
    AppCategory.OTHER to R.string.app_category_other,
)

/** The translated name of a smart category, as the Add group list and a smart group's Populate button show it. */
@Composable
internal fun AppCategory.label(): String = stringResource(SMART_CATEGORY_LABELS.getValue(this))
