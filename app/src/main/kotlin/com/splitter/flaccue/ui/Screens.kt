package com.splitter.flaccue.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.splitter.flaccue.R
import com.splitter.flaccue.cue.CueEncoding
import com.splitter.flaccue.cue.FilenameTemplate
import com.splitter.flaccue.cue.PregapMode
import com.splitter.flaccue.cue.TrackMetadata
import com.splitter.flaccue.cue.TrackSplitSpec
import com.splitter.flaccue.data.AlbumStatus
import com.splitter.flaccue.data.DiscoveredAlbum
import com.splitter.flaccue.data.SplitProgressState
import com.splitter.flaccue.data.SplitSettings
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderSelectScreen(
    uiState: MainUiState,
    onPickSingleFolder: () -> Unit,
    onPickBatchFolder: () -> Unit
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Album,
                contentDescription = null,
                modifier = Modifier.size(80.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.select_folder_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.select_folder_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(32.dp))

            if (uiState.isScanning) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.scanning_folder))
            } else {
                Button(
                    onClick = onPickSingleFolder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_choose_folder))
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onPickBatchFolder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.QueueMusic, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_batch_mode))
                }
            }

            uiState.scanError?.let { err ->
                Spacer(Modifier.height(16.dp))
                Text(
                    text = if (err == "NO_ALBUMS") stringResource(R.string.no_albums_found) else err,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewScreen(
    album: DiscoveredAlbum,
    uiState: MainUiState,
    onBack: () -> Unit,
    onPickOutputFolder: () -> Unit,
    onEncodingChange: (CueEncoding) -> Unit,
    onPregapModeChange: (PregapMode) -> Unit,
    onSaveHtoaChange: (Boolean) -> Unit,
    onCompressionChange: (Int) -> Unit,
    onTemplateChange: (String) -> Unit,
    onToggleTrack: (String) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onEditTrack: (String) -> Unit,
    onEditAlbumTags: () -> Unit,
    onStartSplit: () -> Unit
) {
    val selectedCount = album.tracks.count { it.selected }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.preview_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.btn_back))
                    }
                }
            )
        },
        bottomBar = {
            SurfaceBar {
                Button(
                    onClick = onStartSplit,
                    enabled = selectedCount > 0,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("${stringResource(R.string.btn_start_split)} ($selectedCount)")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                AlbumHeaderCard(album = album, onEditAlbumTags = onEditAlbumTags)
            }

            if (album.issues.isNotEmpty()) {
                item {
                    IssuesCard(issues = album.issues.map { it.message })
                }
            }

            item {
                SettingsCard(
                    settings = uiState.settings,
                    hasOutputOverride = uiState.outputTreeUri != null,
                    isEmbedded = album.isEmbedded,
                    onPickOutputFolder = onPickOutputFolder,
                    onEncodingChange = onEncodingChange,
                    onPregapModeChange = onPregapModeChange,
                    onSaveHtoaChange = onSaveHtoaChange,
                    onCompressionChange = onCompressionChange,
                    onTemplateChange = onTemplateChange
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.tracks_count, album.tracks.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row {
                        TextButton(onClick = { onSelectAll(true) }) {
                            Text(stringResource(R.string.btn_select_all))
                        }
                        TextButton(onClick = { onSelectAll(false) }) {
                            Text(stringResource(R.string.btn_select_none))
                        }
                    }
                }
            }

            items(album.tracks, key = { it.id }) { track ->
                TrackRowCard(
                    track = track,
                    template = uiState.settings.filenameTemplate,
                    onToggle = { onToggleTrack(track.id) },
                    onEdit = { onEditTrack(track.id) }
                )
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SurfaceBar(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
private fun AlbumHeaderCard(album: DiscoveredAlbum, onEditAlbumTags: () -> Unit) {
    val coverBitmap = remember(album.coverArt) {
        album.coverArt?.data?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (coverBitmap != null) {
                Image(
                    bitmap = coverBitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Album, contentDescription = null, modifier = Modifier.size(36.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = album.displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (album.displayArtist.isNotBlank()) {
                    Text(
                        text = album.displayArtist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = album.coverSourceLabel ?: stringResource(R.string.cover_none),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (album.isEmbedded) {
                    Spacer(Modifier.height(4.dp))
                    AssistChip(
                        onClick = {},
                        label = { Text(stringResource(R.string.embedded_cuesheet_badge)) }
                    )
                }
            }
            IconButton(onClick = onEditAlbumTags) {
                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.album_tags_title))
            }
        }
    }
}

@Composable
private fun IssuesCard(issues: List<String>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            issues.take(5).forEach { msg ->
                Text(
                    text = "• $msg",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsCard(
    settings: SplitSettings,
    hasOutputOverride: Boolean,
    isEmbedded: Boolean,
    onPickOutputFolder: () -> Unit,
    onEncodingChange: (CueEncoding) -> Unit,
    onPregapModeChange: (PregapMode) -> Unit,
    onSaveHtoaChange: (Boolean) -> Unit,
    onCompressionChange: (Int) -> Unit,
    onTemplateChange: (String) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!isEmbedded) {
                var encExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = encExpanded,
                    onExpandedChange = { encExpanded = it }
                ) {
                    OutlinedTextField(
                        value = settings.encoding.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.encoding_label)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(encExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = encExpanded,
                        onDismissRequest = { encExpanded = false }
                    ) {
                        CueEncoding.entries.forEach { enc ->
                            DropdownMenuItem(
                                text = { Text(enc.displayName) },
                                onClick = {
                                    onEncodingChange(enc)
                                    encExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = settings.filenameTemplate,
                onValueChange = onTemplateChange,
                label = { Text(stringResource(R.string.template_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Column {
                Text(
                    text = stringResource(R.string.compression_label, settings.compressionLevel),
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.compressionLevel.toFloat(),
                    onValueChange = { onCompressionChange(it.roundToInt()) },
                    valueRange = 0f..8f,
                    steps = 7
                )
            }

            var pregapExpanded by remember { mutableStateOf(false) }
            val pregapLabel = when (settings.pregapMode) {
                PregapMode.APPEND_TO_PREVIOUS -> stringResource(R.string.pregap_append)
                PregapMode.PREPEND_TO_NEXT -> stringResource(R.string.pregap_prepend)
                PregapMode.SKIP -> stringResource(R.string.pregap_skip)
            }
            ExposedDropdownMenuBox(
                expanded = pregapExpanded,
                onExpandedChange = { pregapExpanded = it }
            ) {
                OutlinedTextField(
                    value = pregapLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.pregap_label)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(pregapExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                )
                ExposedDropdownMenu(
                    expanded = pregapExpanded,
                    onDismissRequest = { pregapExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.pregap_append)) },
                        onClick = { onPregapModeChange(PregapMode.APPEND_TO_PREVIOUS); pregapExpanded = false }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.pregap_prepend)) },
                        onClick = { onPregapModeChange(PregapMode.PREPEND_TO_NEXT); pregapExpanded = false }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.pregap_skip)) },
                        onClick = { onPregapModeChange(PregapMode.SKIP); pregapExpanded = false }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.save_htoa_label), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = settings.saveHtoa, onCheckedChange = onSaveHtoaChange)
            }

            OutlinedButton(onClick = onPickOutputFolder, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (hasOutputOverride) "${stringResource(R.string.btn_choose_output_folder)}: ✓"
                    else "${stringResource(R.string.btn_choose_output_folder)} (${stringResource(R.string.output_same_as_source)})"
                )
            }
        }
    }
}

@Composable
private fun TrackRowCard(
    track: TrackSplitSpec,
    template: String,
    onToggle: () -> Unit,
    onEdit: () -> Unit
) {
    val fileNamePreview = remember(template, track.metadata) {
        FilenameTemplate.format(template, track.metadata)
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = track.selected, onCheckedChange = { onToggle() })
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "%02d. %s".format(track.trackNumber, track.metadata.title),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (track.isHtoa) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.htoa_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = "${formatDuration(track.durationMs)} • $fileNamePreview",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.edit_track_title))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchQueueScreen(
    albums: List<DiscoveredAlbum>,
    onBack: () -> Unit,
    onToggleAlbum: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onStartBatch: () -> Unit
) {
    val selectedCount = albums.count { it.selectedForBatch }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.batch_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.btn_back))
                    }
                }
            )
        },
        bottomBar = {
            SurfaceBar {
                Button(
                    onClick = onStartBatch,
                    enabled = selectedCount > 0,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("${stringResource(R.string.btn_start_batch)} ($selectedCount)")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = stringResource(R.string.batch_found_count, albums.size),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(albums, key = { it.id }) { album ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenAlbum(album.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = album.selectedForBatch,
                                onCheckedChange = { onToggleAlbum(album.id) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(album.displayTitle, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${album.folderName} • ${stringResource(R.string.tracks_count, album.tracks.size)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onOpenAlbum(album.id) }) {
                                Icon(Icons.Default.Edit, contentDescription = null)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressScreen(
    state: SplitProgressState,
    onCancel: () -> Unit
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.progress_title)) }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state.totalAlbums > 1) {
                Text(
                    text = stringResource(R.string.progress_album, state.currentAlbumIndex, state.totalAlbums),
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(4.dp))
            }
            Text(
                text = state.currentAlbumTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(24.dp))
            LinearProgressIndicator(
                progress = { state.overallProgress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text("${(state.overallProgress * 100).toInt()}%")
            Spacer(Modifier.height(16.dp))
            if (state.currentTrackLabel.isNotBlank()) {
                Text(
                    text = stringResource(R.string.progress_track, state.currentTrackLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { state.trackProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(32.dp))
            if (state.isCancelling) {
                Text(stringResource(R.string.progress_cancelling))
            } else {
                OutlinedButton(onClick = onCancel) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultScreen(
    state: SplitProgressState,
    onDone: () -> Unit
) {
    val succeeded = state.results.count { it.status == AlbumStatus.SUCCESS }
    val failed = state.results.count { it.status == AlbumStatus.FAILED }
    val skipped = state.results.count { it.status == AlbumStatus.SKIPPED || it.status == AlbumStatus.CANCELLED }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.result_title)) }) },
        bottomBar = {
            SurfaceBar {
                Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.btn_done))
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                if (state.wasCancelled) {
                    Text(
                        text = stringResource(R.string.result_cancelled),
                        style = MaterialTheme.typography.titleMedium
                    )
                } else if (state.results.size > 1) {
                    Text(
                        text = stringResource(R.string.batch_summary, succeeded, failed, skipped),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            items(state.results) { res ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (res.status == AlbumStatus.SUCCESS) Icons.Default.CheckCircle else Icons.Default.Error,
                                contentDescription = null,
                                tint = if (res.status == AlbumStatus.SUCCESS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(res.albumTitle, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(6.dp))
                        when (res.status) {
                            AlbumStatus.SUCCESS -> {
                                Text(stringResource(R.string.result_success, res.outputFiles.size))
                                if (res.outputFiles.isNotEmpty()) {
                                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                                    res.outputFiles.forEach { file ->
                                        Text("• $file", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                            AlbumStatus.FAILED -> {
                                Text(
                                    stringResource(R.string.result_error, res.errorMessage.orEmpty()),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            AlbumStatus.CANCELLED -> Text(stringResource(R.string.result_cancelled))
                            AlbumStatus.SKIPPED -> Text(res.errorMessage.orEmpty())
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrackEditDialog(
    track: TrackSplitSpec,
    onDismiss: () -> Unit,
    onSave: (TrackMetadata) -> Unit
) {
    var title by remember { mutableStateOf(track.metadata.title) }
    var artist by remember { mutableStateOf(track.metadata.artist) }
    var isrc by remember { mutableStateOf(track.metadata.isrc) }
    var composer by remember { mutableStateOf(track.metadata.composer) }
    var comment by remember { mutableStateOf(track.metadata.comment) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stringResource(R.string.edit_track_title)} #${track.trackNumber}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(stringResource(R.string.tag_title)) }, singleLine = true)
                OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text(stringResource(R.string.tag_artist)) }, singleLine = true)
                OutlinedTextField(value = isrc, onValueChange = { isrc = it }, label = { Text(stringResource(R.string.tag_isrc)) }, singleLine = true)
                OutlinedTextField(value = composer, onValueChange = { composer = it }, label = { Text(stringResource(R.string.tag_composer)) }, singleLine = true)
                OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text(stringResource(R.string.tag_comment)) }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    track.metadata.copy(
                        title = title,
                        artist = artist,
                        isrc = isrc,
                        composer = composer,
                        comment = comment
                    )
                )
            }) {
                Text(stringResource(R.string.btn_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel)) }
        }
    )
}

@Composable
fun AlbumTagsDialog(
    album: DiscoveredAlbum,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String, String, String, String) -> Unit
) {
    val cue = album.cueSheet
    var title by remember { mutableStateOf(cue.title.orEmpty()) }
    var artist by remember { mutableStateOf(cue.performer.orEmpty()) }
    var date by remember { mutableStateOf(cue.date.orEmpty()) }
    var genre by remember { mutableStateOf(cue.genre.orEmpty()) }
    var disc by remember { mutableStateOf(cue.discNumber.orEmpty()) }
    var discTotal by remember { mutableStateOf(cue.discTotal.orEmpty()) }
    var composer by remember { mutableStateOf(cue.composer.orEmpty()) }
    var comment by remember { mutableStateOf(cue.comment.orEmpty()) }
    var catalog by remember { mutableStateOf(cue.catalog.orEmpty()) }
    var discId by remember { mutableStateOf(cue.discId.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.album_tags_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(stringResource(R.string.tag_album)) }, singleLine = true)
                OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text(stringResource(R.string.tag_album_artist)) }, singleLine = true)
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text(stringResource(R.string.tag_date)) }, singleLine = true)
                OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text(stringResource(R.string.tag_genre)) }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = disc, onValueChange = { disc = it }, label = { Text(stringResource(R.string.tag_disc)) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = discTotal, onValueChange = { discTotal = it }, label = { Text(stringResource(R.string.tag_disc_total)) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = composer, onValueChange = { composer = it }, label = { Text(stringResource(R.string.tag_composer)) }, singleLine = true)
                OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text(stringResource(R.string.tag_comment)) }, singleLine = true)
                OutlinedTextField(value = catalog, onValueChange = { catalog = it }, label = { Text(stringResource(R.string.tag_catalog)) }, singleLine = true)
                OutlinedTextField(value = discId, onValueChange = { discId = it }, label = { Text(stringResource(R.string.tag_disc_id)) }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(title, artist, date, genre, disc, discTotal, composer, comment, catalog, discId)
            }) {
                Text(stringResource(R.string.btn_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel)) }
        }
    )
}

private fun formatDuration(ms: Long): String {
    val totalSec = ms / 1000L
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "%02d:%02d".format(m, s)
}
