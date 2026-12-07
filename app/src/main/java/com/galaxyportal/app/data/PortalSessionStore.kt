package com.galaxyportal.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

object PortalSessionStore {
    private val idGenerator = AtomicLong(1L)

    private val _activeSnapshot = MutableStateFlow<PortalSnapshot?>(null)
    val activeSnapshot: StateFlow<PortalSnapshot?> = _activeSnapshot.asStateFlow()

    @Volatile
    var isOverlayVisible: Boolean = false

    fun nextId(): Long = idGenerator.getAndIncrement()

    fun setSnapshot(snapshot: PortalSnapshot) {
        val previous = _activeSnapshot.value
        _activeSnapshot.value = snapshot
        // Do not aggressively recycle a bitmap that Compose might still be drawing on a fading frame;
        // letting GC collect replaced bitmaps avoids "Canvas: trying to use a recycled bitmap" crashes.
        if (previous != null && previous.id == snapshot.id) return
    }

    fun clearIfMatches(snapshotId: Long) {
        if (_activeSnapshot.value?.id == snapshotId) {
            _activeSnapshot.value = null
        }
    }
}
