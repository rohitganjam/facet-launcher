package com.facetlauncher.app.data.model

import androidx.compose.runtime.Immutable

/** Everything about notifications and the media player on a facet. */
@Immutable
data class FacetNotifications(
    val badgesEnabled: Boolean = true,
    val badgeStyle: NotificationBadgeStyle = NotificationBadgeStyle.DOT,
    val showInAppMenu: Boolean = true,
    val showMediaPlayer: Boolean = false,
    val showMediaSkipButtons: Boolean = true,
    val mediaPlayerGlass: GlassStyle = GlassStyle.OFF,
)

/** The launcher's stored values: what a facet follows until it has its own. */
val LauncherSettings.notifications: FacetNotifications
    get() = FacetNotifications(
        badgesEnabled = notificationDotsEnabled,
        badgeStyle = notificationBadgeStyle,
        showInAppMenu = showNotificationsInAppMenu,
        showMediaPlayer = showMediaPlayerOnHome,
        showMediaSkipButtons = showMediaSkipButtons,
        mediaPlayerGlass = mediaPlayerGlass,
    )

fun LauncherSettings.withNotifications(notifications: FacetNotifications): LauncherSettings = copy(
    notificationDotsEnabled = notifications.badgesEnabled,
    notificationBadgeStyle = notifications.badgeStyle,
    showNotificationsInAppMenu = notifications.showInAppMenu,
    showMediaPlayerOnHome = notifications.showMediaPlayer,
    showMediaSkipButtons = notifications.showMediaSkipButtons,
    mediaPlayerGlass = notifications.mediaPlayerGlass,
)

/** What is in force for [facet], or with no facet at all. */
fun notificationsFor(facet: Facet?, settings: LauncherSettings): FacetNotifications = facet?.notifications ?: settings.notifications

/** The active facet's, from the whole list. */
fun activeNotifications(facets: List<Facet>, settings: LauncherSettings): FacetNotifications =
    notificationsFor(facets.find { it.id == settings.activeFacetId }, settings)
