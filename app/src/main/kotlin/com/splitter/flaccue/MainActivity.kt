package com.splitter.flaccue

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitter.flaccue.ui.AlbumTagsDialog
import com.splitter.flaccue.ui.AppScreen
import com.splitter.flaccue.ui.BatchQueueScreen
import com.splitter.flaccue.ui.FlacCueTheme
import com.splitter.flaccue.ui.FolderSelectScreen
import com.splitter.flaccue.ui.MainViewModel
import com.splitter.flaccue.ui.PreviewScreen
import com.splitter.flaccue.ui.ProgressScreen
import com.splitter.flaccue.ui.ResultScreen
import com.splitter.flaccue.ui.TrackEditDialog

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            FlacCueTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val progressState by viewModel.splitProgress.collectAsStateWithLifecycle()
                var pendingBatchMode by remember { mutableStateOf(false) }

                val notifPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { /* optional notification permission */ }

                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                val folderPicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocumentTree()
                ) { uri ->
                    if (uri != null) {
                        viewModel.onFolderSelected(uri, batchMode = pendingBatchMode)
                    }
                }

                val outputPicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocumentTree()
                ) { uri ->
                    if (uri != null) {
                        viewModel.onOutputFolderSelected(uri)
                    }
                }

                when (uiState.screen) {
                    AppScreen.FOLDER_SELECT -> {
                        FolderSelectScreen(
                            uiState = uiState,
                            onPickSingleFolder = {
                                pendingBatchMode = false
                                folderPicker.launch(null)
                            },
                            onPickBatchFolder = {
                                pendingBatchMode = true
                                folderPicker.launch(null)
                            }
                        )
                    }

                    AppScreen.PREVIEW -> {
                        val album = uiState.activeAlbum
                        if (album != null) {
                            PreviewScreen(
                                album = album,
                                uiState = uiState,
                                onBack = { viewModel.navigateBack() },
                                onPickOutputFolder = { outputPicker.launch(null) },
                                onEncodingChange = { viewModel.updateEncoding(it) },
                                onPregapModeChange = { viewModel.updatePregapMode(it) },
                                onSaveHtoaChange = { viewModel.updateSaveHtoa(it) },
                                onCompressionChange = { viewModel.updateCompressionLevel(it) },
                                onTemplateChange = { viewModel.updateFilenameTemplate(it) },
                                onToggleTrack = { viewModel.toggleTrackSelected(it) },
                                onSelectAll = { viewModel.setAllTracksSelected(it) },
                                onEditTrack = { viewModel.openTrackEditor(it) },
                                onEditAlbumTags = { viewModel.openAlbumTagEditor() },
                                onStartSplit = { viewModel.startSingleSplit() }
                            )

                            uiState.editingTrackId?.let { editId ->
                                album.tracks.firstOrNull { it.id == editId }?.let { track ->
                                    TrackEditDialog(
                                        track = track,
                                        onDismiss = { viewModel.closeTrackEditor() },
                                        onSave = { meta -> viewModel.saveTrackMetadata(editId, meta) }
                                    )
                                }
                            }

                            if (uiState.showAlbumTagEditor) {
                                AlbumTagsDialog(
                                    album = album,
                                    onDismiss = { viewModel.closeAlbumTagEditor() },
                                    onSave = { title, artist, date, genre, disc, discTotal, composer, comment, catalog, discId ->
                                        viewModel.saveAlbumTags(
                                            title, artist, date, genre, disc, discTotal, composer, comment, catalog, discId
                                        )
                                    }
                                )
                            }
                        } else {
                            FolderSelectScreen(
                                uiState = uiState,
                                onPickSingleFolder = {
                                    pendingBatchMode = false
                                    folderPicker.launch(null)
                                },
                                onPickBatchFolder = {
                                    pendingBatchMode = true
                                    folderPicker.launch(null)
                                }
                            )
                        }
                    }

                    AppScreen.BATCH_QUEUE -> {
                        BatchQueueScreen(
                            albums = uiState.albums,
                            onBack = { viewModel.navigateBack() },
                            onToggleAlbum = { viewModel.toggleBatchAlbumSelected(it) },
                            onOpenAlbum = { viewModel.openAlbumPreview(it) },
                            onStartBatch = { viewModel.startBatchSplit() }
                        )
                    }

                    AppScreen.PROGRESS -> {
                        ProgressScreen(
                            state = progressState,
                            onCancel = { viewModel.cancelSplit() }
                        )
                    }

                    AppScreen.RESULT -> {
                        ResultScreen(
                            state = progressState,
                            onDone = { viewModel.returnHome() }
                        )
                    }
                }
            }
        }
    }
}
