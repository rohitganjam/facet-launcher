package com.facetlauncher.app.ui.onboarding

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.ui.components.PrimaryButton
import com.facetlauncher.app.ui.components.TextActionButton
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.Faint
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.Muted

/** The top of every step: how far along it is, and [onSkip] (`null` hides it). It stays put while the pages slide. */
@Composable
internal fun OnboardingHeader(step: Int, totalSteps: Int, onSkip: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
            .padding(start = 24.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OnboardingProgress(step = step, totalSteps = totalSteps, modifier = Modifier.weight(1f))
        // The same height with or without Skip, so the pages below never shift.
        Box(modifier = Modifier.height(48.dp), contentAlignment = Alignment.Center) {
            if (onSkip != null) {
                TextActionButton(
                    text = stringResource(R.string.onboarding_skip),
                    onClick = onSkip,
                    color = Muted,
                    modifier = Modifier.testTag("onboarding_skip"),
                )
            }
        }
    }
}

/** One bar segment per step, filled up to and including [step] (0-based). */
@Composable
private fun OnboardingProgress(step: Int, totalSteps: Int, modifier: Modifier = Modifier) {
    val stepDescription = stringResource(R.string.onboarding_progress_content_description, step + 1, totalSteps)
    Row(
        modifier = modifier.semantics { contentDescription = stepDescription }.testTag("onboarding_progress"),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        repeat(totalSteps) { index ->
            Box(modifier = Modifier.weight(1f).height(4.dp).background(if (index <= step) Accent else Faint, CircleShape))
        }
    }
}

/** The bottom of every step: [onBack] on the left (`null` on the first step) and the forward button on the right. */
@Composable
internal fun OnboardingBottomBar(nextLabel: String, onNext: () -> Unit, onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 12.dp, end = 24.dp).padding(bottom = 34.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            TextActionButton(
                text = stringResource(R.string.action_back),
                onClick = onBack,
                color = Muted,
                modifier = Modifier.testTag("onboarding_back"),
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        PrimaryButton(text = nextLabel, onClick = onNext, modifier = Modifier.widthIn(min = 120.dp).testTag("onboarding_next"))
    }
}

@Preview(showBackground = true, widthDp = 390)
@Preview(name = "Dark", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OnboardingChromePreview() {
    FacetLauncherTheme {
        Column {
            OnboardingHeader(step = 1, totalSteps = 5, onSkip = {})
            OnboardingBottomBar(nextLabel = stringResource(R.string.action_next), onNext = {}, onBack = {})
        }
    }
}
