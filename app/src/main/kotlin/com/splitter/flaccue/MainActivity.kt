package com.splitter.flaccue

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitter.flaccue.data.AppLanguage
import com.splitter.flaccue.ui.AlbumTagsDialog
import com.splitter.flaccue.ui.AppScreen
import com.splitter.flaccue.ui.BatchQueueScreen
import com.splitter.flaccue.ui.FlacCueTheme
import com.splitter.flaccue.ui.FolderSelectScreen
import com.splitter.flaccue.ui.MainViewModel
import com.splitter.flaccue.ui.PreviewScreen
import com.splitter.flaccue.ui.ProgressScreen
import com.splitter.flaccue.ui.ResultScreen
import com.splitter.flaccue.ui.SettingsScreen
import com.splitter.flaccue.ui.TrackEditDialog
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val progressState by viewModel.splitProgress.collectAsStateWithLifecycle()
            val baseContext = LocalContext.current
            val baseConfig = LocalConfiguration.current

            val localizedContext = remember(uiState.preferences.language, baseConfig) {
                wrapContextWithLanguage(baseContext, uiState.preferences.language)
            }
            val localizedConfig = remember(localizedContext) {
                localizedContext.resources.configuration
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfig
            ) {
                FlacCueTheme(
                    themeMode = uiState.preferences.themeMode,
                    dynamicColor = uiState.preferences.dynamicColor
                ) {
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

                    val defaultOutputPicker = rememberLauncherForActivityResult(
                        ActivityResultContracts.OpenDocumentTree()
                    ) { uri ->
                        if (uri != null) {
                            viewModel.setDefaultOutputFolder(uri)
                        }
                    }

                    AnimatedContent(
                        targetState = uiState.screen,
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(220)) +
                                slideInHorizontally(animationSpec = tween(220)) { it / 16 })
                                .togetherWith(
                                    fadeOut(animationSpec = tween(160)) +
                                        slideOutHorizontally(animationSpec = tween(160)) { -it / 24 }
                                )
                        },
                        label = "screenTransition"
                    ) { screen ->
                        when (screen) {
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
                                    },
                                    onOpenSettings = { viewModel.openSettings() }
                                )
                            }

                            AppScreen.PREVIEW -> {
                                val album = uiState.activeAlbum
                                if (album != null) {
                                    PreviewScreen(
                                        album = album,
                                        uiState = uiState,
                                        onBack = { viewModel.navigateBack() },
                                        onOpenSettings = { viewModel.openSettings() },
                                        onPickOutputFolder = { outputPicker.launch(null) },
                                        onToggleSplitParams = { viewModel.toggleSplitParamsExpanded() },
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
                                        },
                                        onOpenSettings = { viewModel.openSettings() }
                                    )
                                }
                            }

                            AppScreen.BATCH_QUEUE -> {
                                BatchQueueScreen(
                                    albums = uiState.albums,
                                    onBack = { viewModel.navigateBack() },
                                    onOpenSettings = { viewModel.openSettings() },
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

                            AppScreen.SETTINGS -> {
                                SettingsScreen(
                                    preferences = uiState.preferences,
                                    onBack = { viewModel.closeSettings() },
                                    onCompressionChange = { viewModel.setDefaultCompressionLevel(it) },
                                    onTemplateChange = { viewModel.setDefaultFilenameTemplate(it) },
                                    onPregapModeChange = { viewModel.setDefaultPregapMode(it) },
                                    onSaveHtoaChange = { viewModel.setDefaultSaveHtoa(it) },
                                    onEncodingChange = { viewModel.setDefaultEncoding(it) },
                                    onPickDefaultOutputFolder = { defaultOutputPicker.launch(null) },
                                    onClearDefaultOutputFolder = { viewModel.setDefaultOutputFolder(null) },
                                    onThemeModeChange = { viewModel.setThemeMode(it) },
                                    onDynamicColorChange = { viewModel.setDynamicColor(it) },
                                    onLanguageChange = { viewModel.setLanguage(it) }
                                )
                            }
                        }
                    }

                    // Tag editing dialogs
                    val activeAlbum = uiState.activeAlbum
                    if (uiState.screen == AppScreen.PREVIEW && activeAlbum != null) {
                        uiState.editingTrackId?.let { editId ->
                            activeAlbum.tracks.firstOrNull { it.id == editId }?.let { track ->
                                TrackEditDialog(
                                    track = track,
                                    onDismiss = { viewModel.closeTrackEditor() },
                                    onSave = { meta -> viewModel.saveTrackMetadata(editId, meta) }
                                )
                            }
                        }

                        if (uiState.showAlbumTagEditor) {
                            AlbumTagsDialog(
                                album = activeAlbum,
                                onDismiss = { viewModel.closeAlbumTagEditor() },
                                onSave = { title, artist, date, genre, disc, discTotal, composer, comment, catalog, discId ->
                                    viewModel.saveAlbumTags(
                                        title, artist, date, genre, disc, discTotal, composer, comment, catalog, discId
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun wrapContextWithLanguage(context: Context, language: AppLanguage): Context {
        val tag = language.tag ?: return context
        val locale = Locale.forLanguageTag(tag)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }
}
