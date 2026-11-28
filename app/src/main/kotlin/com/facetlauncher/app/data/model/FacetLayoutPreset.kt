package com.facetlauncher.app.data.model

import androidx.annotation.StringRes
import com.facetlauncher.app.R

/**
 * A ready-made starting point for a facet's Home: nothing but values for settings the facet already has, all of them
 * still changeable afterwards. A part it leaves out is hidden, never emptied, so switching back brings it all with it.
 */
enum class FacetLayoutPreset(
    @param:StringRes val displayNameRes: Int,
    @param:StringRes val descriptionRes: Int,
    /** The badge style it starts with; `null` turns badges off. */
    val badges: NotificationBadgeStyle?,
    val showsPlayer: Boolean,
    val hasDock: Boolean = true,
    val hasApps: Boolean = true,
    val hasWidgets: Boolean = true,
) {
    /** A new facet's arrangement. */
    CLASSIC(R.string.layout_preset_classic, R.string.layout_preset_classic_description, NotificationBadgeStyle.DOT, showsPlayer = true),
    FOCUS(R.string.layout_preset_focus, R.string.layout_preset_focus_description, badges = null, showsPlayer = false, hasDock = false),
    CENTERED(R.string.layout_preset_centered, R.string.layout_preset_centered_description, NotificationBadgeStyle.DOT, showsPlayer = true),
    GRID(R.string.layout_preset_grid, R.string.layout_preset_grid_description, NotificationBadgeStyle.COUNT, showsPlayer = true),

    /** The widget stack and what's playing. */
    GLANCE(R.string.layout_preset_glance, R.string.layout_preset_glance_description, badges = null, showsPlayer = true, hasDock = false, hasApps = false),

    /** Nothing at all. */
    BLANK(R.string.layout_preset_blank, R.string.layout_preset_blank_description, badges = null, showsPlayer = false, hasDock = false, hasApps = false, hasWidgets = false),
    ;

    /**
     * [facet] set up this way. Badges and the player are set too; the other notification settings stay as the facet
     * had them, or as [launcher] has them for a facet still following it.
     */
    fun applyTo(facet: Facet, launcher: FacetNotifications): Facet {
        val current = facet.notifications ?: launcher
        return arrange(facet).copy(
            notifications = current.copy(
                badgesEnabled = badges != null,
                badgeStyle = badges ?: current.badgeStyle,
                showMediaPlayer = showsPlayer,
            ),
        )
    }

    /** Every preset sets the same arrangement fields, so switching leaves nothing of the previous one behind. */
    private fun arrange(facet: Facet): Facet = facet.copy(
        showWidgetStack = hasWidgets,
        showAppList = hasApps,
        showDock = hasDock,
        clockPlacementOwn = this == CENTERED,
        clockAlignment = if (this == CENTERED) ClockAlignment.CENTER else ClockAlignment.LEFT,
        clockZoneHeightDp = null,
        appRowPosition = if (this == CENTERED) AppRowPosition.CENTER else AppRowPosition.LEFT,
        appRowPresentation = if (this == FOCUS || this == CENTERED) AppRowPresentation.TEXT_ONLY else AppRowPresentation.ICON_AND_TEXT,
        appListLayout = if (this == GRID) AppListLayout.GRID else AppListLayout.SINGLE_COLUMN,
        appListGridColumns = AppListGridColumns.FOUR,
        appListGridDisplayMode = if (this == GRID) AppListGridDisplayMode.ICONS_AND_TEXT else AppListGridDisplayMode.ICONS,
    )

    companion object {
        /** The layout [facet] is still arranged as, or `null` once rearranged by hand. Notification settings don't count. */
        fun of(facet: Facet): FacetLayoutPreset? = entries.firstOrNull { it.arrange(facet) == facet }
    }
}
