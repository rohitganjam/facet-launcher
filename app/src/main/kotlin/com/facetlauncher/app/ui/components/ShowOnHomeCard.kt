package com.facetlauncher.app.ui.components

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.facetlauncher.app.R
import com.facetlauncher.app.ui.theme.FacetLauncherTheme

/** Whether Home shows the part of a facet this screen edits. Off hides it and keeps what is in it. */
@Composable
fun ShowOnHomeCard(shown: Boolean, onShownChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    SettingsCard(modifier = modifier) {
        SettingsToggleRow(
            title = stringResource(R.string.show_on_home_title),
            subtitle = if (shown) null else stringResource(R.string.show_on_home_hidden_subtitle),
            checked = shown,
            onCheckedChange = onShownChange,
            testTag = "show_on_home_toggle",
        )
    }
}

@Preview(showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ShowOnHomeCardPreview() {
    FacetLauncherTheme {
        ShowOnHomeCard(shown = false, onShownChange = {})
    }
}
