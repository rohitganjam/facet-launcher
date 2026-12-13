package com.facetlauncher.app.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.homeAppLabelShadow

/**
 * The title header of every canvas surface (reached by a gesture, not a submenu): the app drawer, the Hub and Switch Facets. A bold
 * [title], an optional [Muted] count [subtitle] beneath it and the trailing actions. Both lines take light or dark from the wallpaper
 * behind them ([OnWallpaper]); the title also has the [homeAppLabelShadow].
 */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    titleModifier: Modifier = Modifier,
    subtitle: String? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
    trailingAction: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(contentPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        // With a count under it the actions line up with that; a title alone is centred on them.
        verticalAlignment = if (subtitle == null) Alignment.CenterVertically else Alignment.Bottom,
    ) {
        OnWallpaper(BackdropEdge.TOP) {
            Column {
                HomeText(
                    text = title,
                    modifier = titleModifier,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        shadow = homeAppLabelShadow(),
                    ),
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    HomeText(
                        text = subtitle,
                        // No shadow: it muddies small letters.
                        style = MaterialTheme.typography.bodyMedium,
                        color = Muted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        trailingAction()
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 120)
@Preview(name = "Dark", showBackground = true, widthDp = 390, heightDp = 120, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ScreenHeaderPreview() {
    FacetLauncherTheme {
        ScreenHeader(
            title = stringResource(R.string.settings_header_title),
            subtitle = stringResource(R.string.settings_facets_subtitle),
            trailingAction = { TonalButton(text = stringResource(R.string.action_save), onClick = {}) },
        )
    }
}
