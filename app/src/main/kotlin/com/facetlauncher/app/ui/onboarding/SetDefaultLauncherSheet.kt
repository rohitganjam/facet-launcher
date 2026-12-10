package com.facetlauncher.app.ui.onboarding

import android.content.Intent
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.ui.components.PrimaryButton
import com.facetlauncher.app.ui.components.TextActionButton
import com.facetlauncher.app.ui.components.ThemedModalBottomSheet
import com.facetlauncher.app.ui.theme.Faint
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.Muted

/**
 * First-launch "make Facet your home screen" prompt (`4h`) — shown once, as an overlay on top of
 * the real [com.facetlauncher.app.ui.home.HomeScreen] itself (from
 * [com.facetlauncher.app.ui.launcher.HomeDrawerRoute], right after onboarding completes), not as
 * a step inside [OnboardingScreen]'s own swipeable flow. It's a [ThemedModalBottomSheet] — the same
 * sheet every Home action menu uses — so the real Home stays visible behind its scrim. "Set as default" launches
 * [requestDefaultLauncherIntent] via [rememberLauncherForActivityResult]; **any** result (granted,
 * denied, or dismissed) — same as "Later" — calls [onFinish], and the hints follow immediately. It's only
 * ever shown when Facet doesn't hold the role: [com.facetlauncher.app.ui.home.HomeUiState.showSetDefaultPrompt]
 * skips it entirely on a device that already does (a reinstall), going straight to the hints.
 */
@Composable
fun SetDefaultLauncherSheet(
    requestDefaultLauncherIntent: () -> Intent,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onFinish() }

    // Dismissing any way — scrim, swipe down, Back — is the same as "Later"/"Done".
    ThemedModalBottomSheet(
        onDismissRequest = onFinish,
        modifier = modifier.testTag("set_default_launcher_prompt"),
        skipPartiallyExpanded = true,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SetDefaultContent(onSetDefault = { launcher.launch(requestDefaultLauncherIntent()) })
            TextActionButton(
                text = stringResource(R.string.onboarding_later),
                onClick = onFinish,
                color = Muted,
                modifier = Modifier.testTag("onboarding_later"),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.set_default_launcher_permissions_note),
                style = MaterialTheme.typography.bodySmall,
                color = Faint,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SetDefaultContent(onSetDefault: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painter = painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(72.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text(text = stringResource(R.string.set_default_launcher_headline), style = MaterialTheme.typography.titleLarge, color = Ink, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.set_default_launcher_body),
            style = MaterialTheme.typography.bodyMedium,
            color = Muted,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))
        PrimaryButton(
            text = stringResource(R.string.set_default_launcher_cta),
            onClick = onSetDefault,
            modifier = Modifier.fillMaxWidth().testTag("onboarding_set_default"),
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Preview(name = "Dark", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SetDefaultLauncherSheetPreview() {
    FacetLauncherTheme {
        SetDefaultLauncherSheet(
            requestDefaultLauncherIntent = { Intent() },
            onFinish = {},
        )
    }
}
