package com.facetlauncher.app.ui.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import com.facetlauncher.app.data.PrivateSpaceState
import com.facetlauncher.app.ui.drawer.PrivateSpaceScreen
import com.facetlauncher.app.ui.hidden.HiddenAppsCallbacks
import com.facetlauncher.app.ui.hidden.HiddenAppsScreen
import com.facetlauncher.app.ui.hidden.HiddenAppsUiState
import com.facetlauncher.app.ui.hub.picker.HubWidgetPickerContent
import com.facetlauncher.app.ui.hub.picker.HubWidgetPickerUiState
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.vault.AppVaultCallbacks
import com.facetlauncher.app.ui.vault.AppVaultScreen
import com.facetlauncher.app.ui.vault.AppVaultUiState
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The full-screen overlays sit over the live app drawer, so a press on their empty space must not reach it. */
class OverlayTouchBlockingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var longPressesBehind = 0

    @Test
    fun hiddenAppsDoesNotPassALongPressThrough() {
        assertNothingBehindIsPressed("hidden_apps_screen") {
            HiddenAppsScreen(state = HiddenAppsUiState(isLoading = false, facetName = "Work"), callbacks = HiddenAppsCallbacks())
        }
    }

    @Test
    fun appVaultDoesNotPassALongPressThrough() {
        assertNothingBehindIsPressed("app_vault_screen") {
            AppVaultScreen(
                state = AppVaultUiState(),
                callbacks = AppVaultCallbacks(),
                snackbarHostState = remember { SnackbarHostState() },
                screenLockAvailable = true,
            )
        }
    }

    @Test
    fun privateSpaceDoesNotPassALongPressThrough() {
        assertNothingBehindIsPressed("private_space_screen") {
            PrivateSpaceScreen(
                state = PrivateSpaceState.Unlocked,
                apps = persistentListOf(),
                query = "",
                onQueryChange = {},
                onAppClick = {},
            )
        }
    }

    @Test
    fun widgetPickerDoesNotPassALongPressThrough() {
        assertNothingBehindIsPressed("hub_widget_picker_screen") {
            HubWidgetPickerContent(uiState = HubWidgetPickerUiState(), onQueryChange = {}, onProviderSelect = {}, onBack = {})
        }
    }

    /** Long-presses the top edge of [tag], where no overlay has anything tappable, with a long-pressable surface behind it. */
    @OptIn(ExperimentalFoundationApi::class)
    private fun assertNothingBehindIsPressed(tag: String, overlay: @Composable () -> Unit) {
        composeRule.setContent {
            FacetLauncherTheme {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().combinedClickable(onClick = {}, onLongClick = { longPressesBehind++ }))
                    overlay()
                }
            }
        }

        composeRule.onNodeWithTag(tag).performTouchInput { longClick(Offset(centerX, 2f)) }

        composeRule.runOnIdle { assertEquals(0, longPressesBehind) }
    }
}
