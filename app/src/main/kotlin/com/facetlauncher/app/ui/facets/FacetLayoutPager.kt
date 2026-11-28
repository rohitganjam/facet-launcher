package com.facetlauncher.app.ui.facets

import com.facetlauncher.app.data.model.AppListLimits
import android.content.res.Configuration
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.Facet
import com.facetlauncher.app.data.model.FacetLayoutPreset
import com.facetlauncher.app.data.model.notifications
import com.facetlauncher.app.data.model.HomeWallpaper
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.PlacedItem
import com.facetlauncher.app.domain.resolveFacetStyle
import com.facetlauncher.app.ui.home.HomeScreenContent
import com.facetlauncher.app.ui.home.ScaledHomeScreen
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.Hairline
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** How many sample apps [FacetLayoutSamples] needs: a grid's worth. */
const val LAYOUT_PREVIEW_APPS = 8

/** A list preview, and the dock, show fewer apps than a grid. */
private const val LIST_PREVIEW_APPS = 4
private val SAMPLE_BADGES = listOf(3, 1, 2)

/** What the layout previews are drawn with. */
@Immutable
data class FacetLayoutSamples(
    val settings: LauncherSettings = LauncherSettings(),
    val homeWallpaper: HomeWallpaper = HomeWallpaper.Unavailable,
    /** Stand-ins for the apps list, since a facet has no Favorites yet. */
    val apps: ImmutableList<AppInfo> = persistentListOf(),
    /** The dock's real apps where there are any; empty shows [apps] there too. */
    val dockApps: ImmutableList<AppInfo> = persistentListOf(),
    /** The facet being changed; `null` previews a new one. */
    val facet: Facet? = null,
)

/**
 * The layouts as a row of cards, each the real Home drawn small, with the one in the middle ([pagerState]'s page, indexing
 * [FacetLayoutPreset.entries]) as the choice and its neighbours peeking in. [modifier] gives the cards their height.
 */
@Composable
internal fun FacetLayoutPager(samples: FacetLayoutSamples, pagerState: PagerState, modifier: Modifier = Modifier) {
    val config = LocalConfiguration.current
    val screenRatio = config.screenWidthDp.toFloat() / config.screenHeightDp.toFloat()
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // As tall as the space allows, but narrow enough that the neighbouring layouts still peek in.
        val cardWidth = min(maxHeight * screenRatio, maxWidth * 0.64f)
        HorizontalPager(
            state = pagerState,
            pageSize = PageSize.Fixed(cardWidth),
            contentPadding = PaddingValues(horizontal = (maxWidth - cardWidth) / 2),
            pageSpacing = 16.dp,
            modifier = Modifier.fillMaxSize().testTag("layout_pager"),
        ) { page ->
            LayoutCard(
                preset = FacetLayoutPreset.entries[page],
                samples = samples,
                selected = page == pagerState.currentPage,
                modifier = Modifier.width(cardWidth).aspectRatio(screenRatio),
            )
        }
    }
}

/** The chosen layout's name and one-line description, under the cards. */
@Composable
internal fun FacetLayoutCaption(preset: FacetLayoutPreset, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(preset.displayNameRes),
            style = MaterialTheme.typography.titleMedium,
            color = Ink,
            modifier = Modifier.testTag("layout_name"),
        )
        Spacer(modifier = Modifier.height(4.dp))
        // Two lines always, so the cards don't resize as a longer description comes in.
        Text(
            text = stringResource(preset.descriptionRes),
            style = MaterialTheme.typography.bodyMedium,
            color = Muted,
            textAlign = TextAlign.Center,
            minLines = 2,
        )
    }
}

@Composable
private fun LayoutCard(preset: FacetLayoutPreset, samples: FacetLayoutSamples, selected: Boolean, modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.extraLarge
    val appCount = if (preset == FacetLayoutPreset.GRID) LAYOUT_PREVIEW_APPS else LIST_PREVIEW_APPS
    // What a layout hides, Home's own state builder leaves out of the preview.
    val dock = samples.dockApps.ifEmpty { samples.apps.take(LIST_PREVIEW_APPS) }.take(AppListLimits.MAX_DOCK_APPS)
    // A new facet takes these from the launcher defaults; no layout changes them.
    val base = samples.facet ?: Facet(
        name = "",
        position = 0,
        appListVerticalAlignment = samples.settings.appListVerticalAlignment,
        dockDisplayMode = samples.settings.dockDisplayMode,
    )
    // Made-up unread counts, so dots, numbers and no badges can be told apart. The state builder drops them where badges are off.
    val badged = listOfNotNull(samples.apps.getOrNull(0), samples.apps.getOrNull(2), dock.getOrNull(1))
    Box(
        modifier = modifier
            .clip(shape)
            .border(width = if (selected) 2.dp else 1.dp, color = if (selected) Accent else Hairline, shape = shape)
            .testTag("layout_card_${preset.name}"),
    ) {
        ScaledHomeScreen(
            style = resolveFacetStyle(preset.applyTo(base, samples.settings.notifications), samples.settings),
            settings = samples.settings,
            content = HomeScreenContent(
                listItems = samples.apps.take(appCount).map { PlacedItem.SingleApp(it) },
                dockItems = dock.map { PlacedItem.SingleApp(it) },
                calendarEvents = emptyList(),
                badgeCounts = badged.map { it.packageName }.zip(SAMPLE_BADGES).toMap(),
            ),
            homeWallpaper = samples.homeWallpaper,
            tagPrefix = "layout_preview_${preset.name}_",
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 500)
@Preview(name = "Dark", showBackground = true, widthDp = 390, heightDp = 500, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun FacetLayoutPagerPreview() {
    FacetLauncherTheme {
        FacetLayoutPager(
            samples = FacetLayoutSamples(),
            pagerState = androidx.compose.foundation.pager.rememberPagerState { FacetLayoutPreset.entries.size },
            modifier = Modifier.height(440.dp),
        )
    }
}
