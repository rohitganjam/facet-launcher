package com.facetlauncher.app.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Emits now and then at the top of every minute, so a day's figure rolls over at midnight without waiting for new data. */
internal fun minuteTicker(now: () -> Long = System::currentTimeMillis): Flow<Unit> = flow {
    while (true) {
        emit(Unit)
        delay(MINUTE_MILLIS - now() % MINUTE_MILLIS)
    }
}

private const val MINUTE_MILLIS = 60_000L
