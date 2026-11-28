package com.facetlauncher.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.facetlauncher.app.data.NotificationAccessRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Notification listener access has no grant-change callback — [refresh] is called on `onResume`,
 * since the only way to grant it is the system Settings redirect this screen sends the user to.
 * It changes no setting: whoever sent the user here has already saved what they switched on.
 */
@HiltViewModel
class NotificationAccessExplanationViewModel @Inject constructor(
    private val notificationAccessRepository: NotificationAccessRepository,
) : ViewModel() {

    private val _isGranted = MutableStateFlow(notificationAccessRepository.isGranted())
    val isGranted: StateFlow<Boolean> = _isGranted.asStateFlow()

    fun refresh() {
        viewModelScope.launch { _isGranted.value = notificationAccessRepository.isGranted() }
    }
}
