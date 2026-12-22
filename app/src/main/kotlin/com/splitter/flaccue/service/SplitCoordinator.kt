package com.splitter.flaccue.service

import android.net.Uri
import com.splitter.flaccue.data.DiscoveredAlbum
import com.splitter.flaccue.data.SplitProgressState
import com.splitter.flaccue.data.SplitSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

object SplitCoordinator {
    private val _state = MutableStateFlow(SplitProgressState())
    val state: StateFlow<SplitProgressState> = _state.asStateFlow()

    val cancelFlag = AtomicBoolean(false)

    @Volatile
    var pendingAlbums: List<DiscoveredAlbum> = emptyList()

    @Volatile
    var pendingOutputUri: Uri? = null

    @Volatile
    var pendingSettings: SplitSettings = SplitSettings()

    fun enqueue(
        albums: List<DiscoveredAlbum>,
        outputUri: Uri?,
        settings: SplitSettings
    ) {
        cancelFlag.set(false)
        pendingAlbums = albums
        pendingOutputUri = outputUri
        pendingSettings = settings
        _state.value = SplitProgressState(
            isRunning = true,
            currentAlbumIndex = 0,
            totalAlbums = albums.size,
            currentAlbumTitle = albums.firstOrNull()?.displayTitle.orEmpty()
        )
    }

    fun requestCancel() {
        cancelFlag.set(true)
        _state.value = _state.value.copy(isCancelling = true)
    }

    fun update(transform: (SplitProgressState) -> SplitProgressState) {
        _state.value = transform(_state.value)
    }

    fun reset() {
        cancelFlag.set(false)
        pendingAlbums = emptyList()
        _state.value = SplitProgressState()
    }
}
