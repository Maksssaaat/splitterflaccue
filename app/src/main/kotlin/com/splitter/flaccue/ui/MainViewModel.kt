package com.splitter.flaccue.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.splitter.flaccue.cue.CueEncoding
import com.splitter.flaccue.cue.PregapMode
import com.splitter.flaccue.cue.TrackMetadata
import com.splitter.flaccue.data.DiscoveredAlbum
import com.splitter.flaccue.data.SafRepository
import com.splitter.flaccue.data.SplitProgressState
import com.splitter.flaccue.data.SplitSettings
import com.splitter.flaccue.service.SplitCoordinator
import com.splitter.flaccue.service.SplitForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppScreen {
    FOLDER_SELECT,
    PREVIEW,
    BATCH_QUEUE,
    PROGRESS,
    RESULT
}

data class MainUiState(
    val screen: AppScreen = AppScreen.FOLDER_SELECT,
    val isScanning: Boolean = false,
    val scanError: String? = null,
    val sourceTreeUri: Uri? = null,
    val outputTreeUri: Uri? = null,
    val albums: List<DiscoveredAlbum> = emptyList(),
    val activeAlbumId: String? = null,
    val settings: SplitSettings = SplitSettings(),
    val editingTrackId: String? = null,
    val showAlbumTagEditor: Boolean = false
) {
    val activeAlbum: DiscoveredAlbum?
        get() = albums.firstOrNull { it.id == activeAlbumId } ?: albums.firstOrNull()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SafRepository(application)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val splitProgress: StateFlow<SplitProgressState> = SplitCoordinator.state

    init {
        viewModelScope.launch {
            SplitCoordinator.state.collect { progress ->
                if (progress.isRunning) {
                    _uiState.update { it.copy(screen = AppScreen.PROGRESS) }
                } else if (progress.isFinished && _uiState.value.screen == AppScreen.PROGRESS) {
                    _uiState.update { it.copy(screen = AppScreen.RESULT) }
                }
            }
        }
    }

    fun onFolderSelected(uri: Uri, batchMode: Boolean) {
        persistReadWritePermission(uri)
        _uiState.update {
            it.copy(
                sourceTreeUri = uri,
                isScanning = true,
                scanError = null
            )
        }
        viewModelScope.launch {
            try {
                val found = repository.scanFolder(
                    treeUri = uri,
                    settings = _uiState.value.settings,
                    recursive = batchMode
                )
                if (found.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            albums = emptyList(),
                            scanError = "NO_ALBUMS"
                        )
                    }
                } else if (batchMode && found.size > 1) {
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            albums = found,
                            activeAlbumId = found.first().id,
                            screen = AppScreen.BATCH_QUEUE
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            albums = found,
                            activeAlbumId = found.first().id,
                            screen = AppScreen.PREVIEW
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanError = e.message ?: "Scan error"
                    )
                }
            }
        }
    }

    fun onOutputFolderSelected(uri: Uri) {
        persistReadWritePermission(uri)
        _uiState.update { it.copy(outputTreeUri = uri) }
    }

    fun updateEncoding(encoding: CueEncoding) {
        val newSettings = _uiState.value.settings.copy(encoding = encoding)
        reparseActiveWith(newSettings)
    }

    fun updatePregapMode(mode: PregapMode) {
        val newSettings = _uiState.value.settings.copy(pregapMode = mode)
        reparseActiveWith(newSettings)
    }

    fun updateSaveHtoa(saveHtoa: Boolean) {
        val newSettings = _uiState.value.settings.copy(saveHtoa = saveHtoa)
        reparseActiveWith(newSettings)
    }

    fun updateCompressionLevel(level: Int) {
        _uiState.update {
            it.copy(settings = it.settings.copy(compressionLevel = level.coerceIn(0, 8)))
        }
    }

    fun updateFilenameTemplate(template: String) {
        _uiState.update {
            it.copy(settings = it.settings.copy(filenameTemplate = template))
        }
    }

    private fun reparseActiveWith(newSettings: SplitSettings) {
        _uiState.update { state ->
            val updatedAlbums = state.albums.map { album ->
                repository.reparseAlbum(album, newSettings)
            }
            state.copy(settings = newSettings, albums = updatedAlbums)
        }
    }

    fun toggleTrackSelected(trackId: String) {
        updateActiveAlbum { album ->
            album.copy(
                tracks = album.tracks.map { t ->
                    if (t.id == trackId) t.copy(selected = !t.selected) else t
                }
            )
        }
    }

    fun setAllTracksSelected(selected: Boolean) {
        updateActiveAlbum { album ->
            album.copy(tracks = album.tracks.map { it.copy(selected = selected) })
        }
    }

    fun toggleBatchAlbumSelected(albumId: String) {
        _uiState.update { state ->
            state.copy(
                albums = state.albums.map { a ->
                    if (a.id == albumId) a.copy(selectedForBatch = !a.selectedForBatch) else a
                }
            )
        }
    }

    fun openAlbumPreview(albumId: String) {
        _uiState.update { it.copy(activeAlbumId = albumId, screen = AppScreen.PREVIEW) }
    }

    fun openTrackEditor(trackId: String) {
        _uiState.update { it.copy(editingTrackId = trackId) }
    }

    fun closeTrackEditor() {
        _uiState.update { it.copy(editingTrackId = null) }
    }

    fun saveTrackMetadata(trackId: String, newMeta: TrackMetadata) {
        updateActiveAlbum { album ->
            album.copy(
                tracks = album.tracks.map { t ->
                    if (t.id == trackId) t.copy(metadata = newMeta) else t
                }
            )
        }
        _uiState.update { it.copy(editingTrackId = null) }
    }

    fun openAlbumTagEditor() {
        _uiState.update { it.copy(showAlbumTagEditor = true) }
    }

    fun closeAlbumTagEditor() {
        _uiState.update { it.copy(showAlbumTagEditor = false) }
    }

    fun saveAlbumTags(
        albumTitle: String,
        albumArtist: String,
        date: String,
        genre: String,
        discNumber: String,
        discTotal: String,
        composer: String,
        comment: String,
        catalog: String,
        discId: String
    ) {
        updateActiveAlbum { album ->
            val updatedCue = album.cueSheet.copy(
                title = albumTitle,
                performer = albumArtist,
                catalog = catalog,
                rem = album.cueSheet.rem.toMutableMap().apply {
                    put("DATE", date)
                    put("GENRE", genre)
                    put("DISCNUMBER", discNumber)
                    put("DISCTOTAL", discTotal)
                    put("COMPOSER", composer)
                    put("COMMENT", comment)
                    put("DISCID", discId)
                    put("ALBUMARTIST", albumArtist)
                }
            )
            val updatedTracks = album.tracks.map { t ->
                t.copy(
                    metadata = t.metadata.copy(
                        album = albumTitle,
                        albumArtist = albumArtist,
                        date = date,
                        genre = genre,
                        discNumber = discNumber,
                        discTotal = discTotal,
                        composer = composer,
                        comment = comment,
                        catalog = catalog,
                        discId = discId
                    )
                )
            }
            album.copy(cueSheet = updatedCue, tracks = updatedTracks)
        }
        _uiState.update { it.copy(showAlbumTagEditor = false) }
    }

    fun startSingleSplit() {
        val album = _uiState.value.activeAlbum ?: return
        SplitCoordinator.enqueue(
            albums = listOf(album),
            outputUri = _uiState.value.outputTreeUri,
            settings = _uiState.value.settings
        )
        SplitForegroundService.start(getApplication())
        _uiState.update { it.copy(screen = AppScreen.PROGRESS) }
    }

    fun startBatchSplit() {
        val selected = _uiState.value.albums.filter { it.selectedForBatch }
        if (selected.isEmpty()) return
        SplitCoordinator.enqueue(
            albums = selected,
            outputUri = _uiState.value.outputTreeUri,
            settings = _uiState.value.settings
        )
        SplitForegroundService.start(getApplication())
        _uiState.update { it.copy(screen = AppScreen.PROGRESS) }
    }

    fun cancelSplit() {
        SplitCoordinator.requestCancel()
    }

    fun returnHome() {
        SplitCoordinator.reset()
        _uiState.update {
            MainUiState(settings = it.settings)
        }
    }

    fun navigateBack() {
        _uiState.update { state ->
            when (state.screen) {
                AppScreen.PREVIEW -> {
                    if (state.albums.size > 1) state.copy(screen = AppScreen.BATCH_QUEUE)
                    else state.copy(screen = AppScreen.FOLDER_SELECT)
                }
                AppScreen.BATCH_QUEUE -> state.copy(screen = AppScreen.FOLDER_SELECT)
                AppScreen.RESULT -> {
                    SplitCoordinator.reset()
                    state.copy(screen = AppScreen.FOLDER_SELECT)
                }
                else -> state
            }
        }
    }

    private fun updateActiveAlbum(transform: (DiscoveredAlbum) -> DiscoveredAlbum) {
        _uiState.update { state ->
            val targetId = state.activeAlbum?.id ?: return@update state
            state.copy(
                albums = state.albums.map { a -> if (a.id == targetId) transform(a) else a }
            )
        }
    }

    private fun persistReadWritePermission(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            getApplication<Application>().contentResolver.takePersistableUriPermission(uri, flags)
        }
    }
}
