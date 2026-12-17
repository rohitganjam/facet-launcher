package com.facetlauncher.app.domain

import com.facetlauncher.app.data.model.NativeWidgetRef
import com.facetlauncher.app.data.model.NoteContent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Saves what a Note widget holds, leaving its other settings alone. */
@Singleton
class SetNoteUseCase @Inject constructor(
    private val observeSettings: ObserveNativeWidgetSettingsUseCase,
    private val setConfig: SetNativeWidgetConfigUseCase,
) {
    // The editor saves on every keystroke: one write at a time keeps the last one last.
    private val mutex = Mutex()

    suspend operator fun invoke(ref: NativeWidgetRef, note: NoteContent) = mutex.withLock {
        val current = observeSettings(ref).first() ?: return@withLock
        setConfig(ref, current.config.copy(note = note.takeUnless { it.isEmpty }))
    }
}
