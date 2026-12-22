package com.splitter.flaccue.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FolderSelectScreen(
    uiState: MainUiState,
    onPickSingleFolder: () -> Unit,
    onPickBatchFolder: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.settings_title)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 28.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.GraphicEq,
                    contentDescription = null,
                    modifier = Modifier.size(54.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.height(28.dp))

            Text(
                text = stringResource(R.string.select_folder_title),
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.select_folder_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(20.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TechBadge(text = "FLAC Lossless")
                TechBadge(text = "libFLAC 1.4.3")
                TechBadge(text = "SAF • Offline")
            }

            Spacer(Modifier.height(36.dp))

            if (uiState.isScanning) {
                CircularProgressIndicator(strokeCap = StrokeCap.Round)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.scanning_folder),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPickSingleFolder()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.btn_choose_folder),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Spacer(Modifier.height(12.dp))

                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPickBatchFolder()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(Icons.Default.QueueMusic, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.btn_batch_mode),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }

            uiState.scanError?.let { err ->
                Spacer(Modifier.height(20.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = if (err == "NO_ALBUMS") stringResource(R.string.no_albums_found) else err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        textAlign = TextAlign.Center
                    )
                }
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
    onOpenSettings: () -> Unit,
    onPickOutputFolder: () -> Unit,
    onToggleSplitParams: () -> Unit,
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
    val haptic = LocalHapticFeedback.current
    val selectedCount = album.tracks.count { it.selected }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.preview_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.btn_back)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.settings_title)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            SurfaceBar {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onStartSplit()
                    },
                    enabled = selectedCount > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Text(
                        text = "${stringResource(R.string.btn_start_split)} ($selectedCount)",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                AlbumHeroCard(
                    album = album,
                    compressionLevel = uiState.settings.compressionLevel,
                    onEditAlbumTags = onEditAlbumTags
                )
            }

            if (album.issues.isNotEmpty()) {
                item {
                    IssuesCard(issues = album.issues.map { it.message })
                }
            }

            item {
                CollapsibleSettingsCard(
                    expanded = uiState.splitParamsExpanded,
                    settings = uiState.settings,
                    outputLabel = uiState.outputTreeLabel,
                    isEmbedded = album.isEmbedded,
                    onToggleExpanded = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleSplitParams()
                    },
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, start = 4.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.tracks_count, album.tracks.size),
                        style = MaterialTheme.typography.titleMedium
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
                    onToggle = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleTrack(track.id)
                    },
                    onEdit = { onEditTrack(track.id) }
                )
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SurfaceBar(content: @Composable () -> Unit) {
    Surface(
        tonalElevation = 3.dp,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            content()
        }
    }
}

/**
 * Oto Music–inspired large rounded album hero card with soft Material You
 * gradient derived from the artwork palette + Poweramp-style technical chips.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlbumHeroCard(
    album: DiscoveredAlbum,
    compressionLevel: Int,
    onEditAlbumTags: () -> Unit
) {
    val coverBitmap = remember(album.coverArt) {
        album.coverArt?.data?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }
    }
    val seedColor = remember(coverBitmap) { extractCoverAccentColor(coverBitmap) }
    val surfaceTint = seedColor ?: MaterialTheme.colorScheme.primary

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            surfaceTint.copy(alpha = 0.22f),
                            MaterialTheme.colorScheme.surfaceContainerLow,
                            MaterialTheme.colorScheme.surfaceContainer
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (coverBitmap != null) {
                        Image(
                            bitmap = coverBitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(20.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Album,
                                contentDescription = null,
                                modifier = Modifier.size(44.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = album.displayTitle,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (album.displayArtist.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = album.displayArtist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = album.coverSourceLabel ?: stringResource(R.string.cover_none),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(onClick = onEditAlbumTags) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = stringResource(R.string.album_tags_title)
                        )
                    }
                }

                // Poweramp-style technical metadata strip
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TechBadge(text = "FLAC", emphasized = true)
                    album.primaryAudioInfo?.let { info ->
                        TechBadge(text = "${info.bitsPerSample}-bit / ${formatSampleRate(info.sampleRate)}")
                        TechBadge(text = formatChannels(info.channels))
                    }
                    if (album.sourceTotalBytes > 0L) {
                        TechBadge(text = formatFileSize(album.sourceTotalBytes))
                    }
                    if (album.totalDurationMs > 0L) {
                        TechBadge(text = formatDuration(album.totalDurationMs))
                    }
                    TechBadge(text = "L$compressionLevel")
                    if (album.isEmbedded) {
                        TechBadge(
                            text = stringResource(R.string.embedded_cuesheet_badge),
                            emphasized = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TechBadge(
    text: String,
    emphasized: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (emphasized) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f)
        }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Medium,
            color = if (emphasized) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun IssuesCard(issues: List<String>) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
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
private fun CollapsibleSettingsCard(
    expanded: Boolean,
    settings: SplitSettings,
    outputLabel: String?,
    isEmbedded: Boolean,
    onToggleExpanded: () -> Unit,
    onPickOutputFolder: () -> Unit,
    onEncodingChange: (CueEncoding) -> Unit,
    onPregapModeChange: (PregapMode) -> Unit,
    onSaveHtoaChange: (Boolean) -> Unit,
    onCompressionChange: (Int) -> Unit,
    onTemplateChange: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpanded() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.split_params_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    val summaryParts = buildList {
                        if (!isEmbedded) add(settings.encoding.displayName)
                        add("L${settings.compressionLevel}")
                        add(
                            when (settings.pregapMode) {
                                PregapMode.APPEND_TO_PREVIOUS -> stringResource(R.string.pregap_short_prev)
                                PregapMode.PREPEND_TO_NEXT -> stringResource(R.string.pregap_short_next)
                                PregapMode.SKIP -> stringResource(R.string.pregap_short_skip)
                            }
                        )
                        if (settings.saveHtoa) add("HTOA")
                    }
                    Text(
                        text = summaryParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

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
                                shape = RoundedCornerShape(14.dp),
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
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Column {
                        Text(
                            text = stringResource(R.string.compression_label, settings.compressionLevel),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = settings.compressionLevel.toFloat(),
                            onValueChange = {
                                val next = it.roundToInt()
                                if (next != settings.compressionLevel) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onCompressionChange(next)
                                }
                            },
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
                            shape = RoundedCornerShape(14.dp),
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
                        Text(
                            text = stringResource(R.string.save_htoa_label),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(checked = settings.saveHtoa, onCheckedChange = onSaveHtoaChange)
                    }

                    OutlinedButton(
                        onClick = onPickOutputFolder,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = outputLabel
                                ?: stringResource(R.string.output_same_as_source),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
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
            .clickable { onToggle() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (track.selected) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = track.selected, onCheckedChange = { onToggle() })

            // Track number pill
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (track.isHtoa) MaterialTheme.colorScheme.tertiaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "%02d".format(track.trackNumber),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (track.isHtoa) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = track.metadata.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (track.isHtoa) {
                        Spacer(Modifier.width(6.dp))
                        TechBadge(text = stringResource(R.string.htoa_badge), emphasized = true)
                    }
                }
                Spacer(Modifier.height(2.dp))
                val metaParts = buildList {
                    add(formatDuration(track.durationMs))
                    if (track.metadata.isrc.isNotBlank()) add(track.metadata.isrc)
                    else add(fileNamePreview)
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onEdit) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = stringResource(R.string.edit_track_title),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchQueueScreen(
    albums: List<DiscoveredAlbum>,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleAlbum: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onStartBatch: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val selectedCount = albums.count { it.selectedForBatch }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.batch_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.btn_back)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.settings_title)
                        )
                    }
                }
            )
        },
        bottomBar = {
            SurfaceBar {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onStartBatch()
                    },
                    enabled = selectedCount > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Text(
                        text = "${stringResource(R.string.btn_start_batch)} ($selectedCount)",
                        style = MaterialTheme.typography.titleMedium
                    )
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
                modifier = Modifier.padding(vertical = 10.dp)
            )
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(albums, key = { it.id }) { album ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenAlbum(album.id) },
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = album.selectedForBatch,
                                onCheckedChange = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleAlbum(album.id)
                                }
                            )
                            Spacer(Modifier.width(4.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = album.displayTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${album.folderName} • ${stringResource(R.string.tracks_count, album.tracks.size)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    album.primaryAudioInfo?.let { info ->
                                        TechBadge(text = "${info.bitsPerSample}/${info.sampleRate / 1000}k")
                                    }
                                    if (album.sourceTotalBytes > 0L) {
                                        TechBadge(text = formatFileSize(album.sourceTotalBytes))
                                    }
                                }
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
    val haptic = LocalHapticFeedback.current
    val animatedOverall by animateFloatAsState(
        targetValue = state.overallProgress.coerceIn(0f, 1f),
        label = "overallProgress"
    )
    val animatedTrack by animateFloatAsState(
        targetValue = state.trackProgress.coerceIn(0f, 1f),
        label = "trackProgress"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.progress_title)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (state.totalAlbums > 1) {
                        TechBadge(
                            text = stringResource(
                                R.string.progress_album,
                                state.currentAlbumIndex,
                                state.totalAlbums
                            ),
                            emphasized = true
                        )
                        Spacer(Modifier.height(12.dp))
                    }

                    Text(
                        text = state.currentAlbumTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(24.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.progress_overall_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${(animatedOverall * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { animatedOverall },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        strokeCap = StrokeCap.Round
                    )

                    if (state.currentTrackLabel.isNotBlank()) {
                        Spacer(Modifier.height(20.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.progress_track, state.currentTrackLabel),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${(animatedTrack * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { animatedTrack },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            strokeCap = StrokeCap.Round,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            Spacer(Modifier.height(28.dp))

            if (state.isCancelling) {
                Text(
                    text = stringResource(R.string.progress_cancelling),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onCancel()
                    },
                    shape = RoundedCornerShape(16.dp)
                ) {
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
    val totalTracksCreated = state.results.sumOf { it.outputFiles.size }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.result_title)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            SurfaceBar {
                Button(
                    onClick = onDone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Text(
                        text = stringResource(R.string.btn_done),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (failed == 0 && !state.wasCancelled) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = when {
                                state.wasCancelled -> stringResource(R.string.result_cancelled)
                                state.results.size > 1 -> stringResource(
                                    R.string.batch_summary, succeeded, failed, skipped
                                )
                                else -> stringResource(R.string.result_success, totalTracksCreated)
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (!state.wasCancelled && state.results.size > 1 && totalTracksCreated > 0) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.tracks_count, totalTracksCreated),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            items(state.results) { res ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (res.status == AlbumStatus.SUCCESS) {
                                    Icons.Default.CheckCircle
                                } else {
                                    Icons.Default.Error
                                },
                                contentDescription = null,
                                tint = if (res.status == AlbumStatus.SUCCESS) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = res.albumTitle,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        when (res.status) {
                            AlbumStatus.SUCCESS -> {
                                Text(
                                    text = stringResource(R.string.result_success, res.outputFiles.size),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (res.outputFiles.isNotEmpty()) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                    )
                                    res.outputFiles.forEach { file ->
                                        Text(
                                            text = "• $file",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            AlbumStatus.FAILED -> {
                                Text(
                                    text = stringResource(R.string.result_error, res.errorMessage.orEmpty()),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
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
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(stringResource(R.string.tag_title)) }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text(stringResource(R.string.tag_artist)) }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = isrc, onValueChange = { isrc = it }, label = { Text(stringResource(R.string.tag_isrc)) }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = composer, onValueChange = { composer = it }, label = { Text(stringResource(R.string.tag_composer)) }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text(stringResource(R.string.tag_comment)) }, singleLine = true, shape = RoundedCornerShape(12.dp))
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
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(stringResource(R.string.tag_album)) }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text(stringResource(R.string.tag_album_artist)) }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text(stringResource(R.string.tag_date)) }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text(stringResource(R.string.tag_genre)) }, singleLine = true, shape = RoundedCornerShape(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = disc, onValueChange = { disc = it }, label = { Text(stringResource(R.string.tag_disc)) }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = discTotal, onValueChange = { discTotal = it }, label = { Text(stringResource(R.string.tag_disc_total)) }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = composer, onValueChange = { composer = it }, label = { Text(stringResource(R.string.tag_composer)) }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text(stringResource(R.string.tag_comment)) }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = catalog, onValueChange = { catalog = it }, label = { Text(stringResource(R.string.tag_catalog)) }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = discId, onValueChange = { discId = it }, label = { Text(stringResource(R.string.tag_disc_id)) }, singleLine = true, shape = RoundedCornerShape(12.dp))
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
    val hours = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (hours > 0) "%d:%02d:%02d".format(hours, m, s) else "%02d:%02d".format(m, s)
}

private fun formatSampleRate(hz: Int): String {
    val khz = hz / 1000.0
    return if (hz % 1000 == 0) {
        "${hz / 1000} kHz"
    } else {
        String.format(Locale.US, "%.1f kHz", khz)
    }
}

private fun formatChannels(ch: Int): String = when (ch) {
    1 -> "Mono"
    2 -> "Stereo"
    6 -> "5.1"
    8 -> "7.1"
    else -> "$ch ch"
}

private fun formatFileSize(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.0f MB", mb)
    }
}
