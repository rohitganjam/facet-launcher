package com.facetlauncher.app.ui.settings

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.UnsplashCredit
import com.facetlauncher.app.ui.components.PrimaryButton
import com.facetlauncher.app.ui.components.SettingsScreenHeader
import com.facetlauncher.app.ui.components.TextActionButton
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.SurfaceContainer

/**
 * The whole picked [photo], scaled down to fit the space between the header and the buttons with nothing cut off. Back and Cancel leave
 * ([onCancel]); *Use this photo* goes on to framing it ([onUse]).
 */
@Composable
internal fun WallpaperPreviewStep(
    photo: Bitmap,
    credit: String?,
    unsplash: UnsplashCredit?,
    onCancel: () -> Unit,
    onUse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onCancel)
    Column(modifier = modifier.fillMaxSize().background(SurfaceContainer).testTag("wallpaper_preview_step")) {
        SettingsScreenHeader(title = stringResource(R.string.wallpaper_preview_title), onBack = onCancel)
        Column(
            modifier = Modifier
                .weight(1f)
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PreviewPhoto(photo, credit, unsplash, Modifier.weight(1f).fillMaxWidth())
            Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                TextActionButton(text = stringResource(R.string.wallpaper_fit_cancel), onClick = onCancel, modifier = Modifier.testTag("wallpaper_preview_cancel"))
                PrimaryButton(text = stringResource(R.string.wallpaper_preview_use), onClick = onUse, modifier = Modifier.testTag("wallpaper_preview_use"))
            }
        }
    }
}

/** [photo] at the largest size that shows all of it, with its credit over the foot, as on the framing screen. */
@Composable
private fun PreviewPhoto(photo: Bitmap, credit: String?, unsplash: UnsplashCredit?, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(modifier = Modifier.aspectRatio(photo.width.toFloat() / photo.height.coerceAtLeast(1)).clip(MaterialTheme.shapes.large)) {
            Image(
                bitmap = remember(photo) { photo.asImageBitmap() },
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().testTag("wallpaper_preview_image"),
            )
            photoCreditText(credit, unsplash)?.let { PhotoCreditStrip(it, Modifier.align(Alignment.BottomCenter).testTag("wallpaper_preview_credit")) }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 800)
@Preview(name = "Dark", showBackground = true, widthDp = 390, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WallpaperPreviewStepPreview() {
    FacetLauncherTheme {
        WallpaperPreviewStep(
            photo = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888),
            credit = "© Photographer/Agency",
            unsplash = null,
            onCancel = {},
            onUse = {},
        )
    }
}
