package com.splitter.flaccue.data

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.splitter.flaccue.R
import com.splitter.flaccue.cue.AudioFileInfo
import com.splitter.flaccue.cue.CueEncoding
import com.splitter.flaccue.cue.CueIssue
import com.splitter.flaccue.cue.CueIssueSeverity
import com.splitter.flaccue.cue.CueParser
import com.splitter.flaccue.cue.FilenameTemplate
import com.splitter.flaccue.cue.SplitOptions
import com.splitter.flaccue.cue.SplitPlanner
import com.splitter.flaccue.cue.TrackSplitSpec
import com.splitter.flaccue.flac.CoverArt
import com.splitter.flaccue.flac.FlacMetadataNative
import com.splitter.flaccue.flac.FlacNative
import com.splitter.flaccue.flac.NativeProgressCallback
import com.splitter.flaccue.flac.SplitJobTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class SafRepository(private val context: Context) {

    private val cueParser = CueParser()
    private val coverFileCandidates = listOf(
        "cover.jpg", "cover.jpeg", "cover.png",
        "folder.jpg", "folder.jpeg", "folder.png"
    )

    suspend fun scanFolder(
        treeUri: Uri,
        settings: SplitSettings,
        recursive: Boolean
    ): List<DiscoveredAlbum> = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext emptyList()
        val folders = mutableListOf<DocumentFile>()
        if (recursive) {
            collectFolders(root, folders, maxDepth = 4)
        } else {
            folders += root
        }

        val discovered = mutableListOf<DiscoveredAlbum>()
        for (folder in folders) {
            discovered += scanSingleDirectory(folder, settings)
        }
        discovered
    }

    private fun collectFolders(dir: DocumentFile, out: MutableList<DocumentFile>, maxDepth: Int) {
        out += dir
        if (maxDepth <= 0) return
        dir.listFiles()
            .filter { it.isDirectory }
            .sortedBy { it.name?.lowercase(Locale.ROOT).orEmpty() }
            .forEach { child -> collectFolders(child, out, maxDepth - 1) }
    }

    private fun scanSingleDirectory(
        folder: DocumentFile,
        settings: SplitSettings
    ): List<DiscoveredAlbum> {
        val files = folder.listFiles().filter { it.isFile && !it.name.isNullOrBlank() }
        if (files.isEmpty()) return emptyList()

        val byName = files.associateBy { it.name!! }
        val cueFiles = files.filter { it.name!!.endsWith(".cue", ignoreCase = true) }
        val flacFiles = files.filter { it.name!!.endsWith(".flac", ignoreCase = true) }

        val albums = mutableListOf<DiscoveredAlbum>()
        val usedFlacNames = mutableSetOf<String>()
        val externalCover = findExternalCover(files)

        // 1. External .cue files
        for (cueDoc in cueFiles) {
            val bytes = readBytes(cueDoc.uri) ?: continue
            val parseResult = cueParser.parse(bytes, settings.encoding)
            val cueSheet = parseResult.cueSheet

            val sourceUris = linkedMapOf<String, Uri>()
            val audioInfos = linkedMapOf<String, AudioFileInfo>()
            val issues = parseResult.issues.toMutableList()
            var embeddedCover: CoverArt? = null

            for (cueFile in cueSheet.files) {
                val resolvedName = SplitPlanner.resolveAudioFileName(cueFile.fileName, byName.keys)
                if (resolvedName == null) {
                    issues += CueIssue(
                        CueIssueSeverity.ERROR, 0, "MISSING_AUDIO_FILE",
                        "Audio file not found for '${cueFile.fileName}'"
                    )
                    continue
                }
                val audioDoc = byName[resolvedName] ?: continue
                sourceUris[resolvedName] = audioDoc.uri
                usedFlacNames += resolvedName.lowercase(Locale.ROOT)

                if (!resolvedName.endsWith(".flac", ignoreCase = true)) {
                    issues += CueIssue(
                        CueIssueSeverity.ERROR, 0, "UNSUPPORTED_FORMAT",
                        "Only FLAC sources are supported, found '$resolvedName'"
                    )
                    continue
                }

                try {
                    val meta = inspectUri(audioDoc.uri)
                    audioInfos[cueFile.fileName] = AudioFileInfo(
                        fileName = resolvedName,
                        sampleRate = meta.sampleRate,
                        totalSamples = meta.totalSamples,
                        bitsPerSample = meta.bitsPerSample,
                        channels = meta.channels
                    )
                    if (embeddedCover == null) {
                        embeddedCover = extractEmbeddedCover(meta)
                    }
                } catch (e: Exception) {
                    issues += CueIssue(
                        CueIssueSeverity.ERROR, 0, "CORRUPT_FLAC",
                        "Cannot inspect '$resolvedName': ${e.message}"
                    )
                }
            }

            val splitPlan = SplitPlanner.buildPlan(
                cueSheet = cueSheet,
                audioFilesByCueName = audioInfos,
                options = SplitOptions(
                    pregapMode = settings.pregapMode,
                    saveHtoa = settings.saveHtoa,
                    compressionLevel = settings.compressionLevel,
                    filenameTemplate = settings.filenameTemplate
                )
            )
            issues += splitPlan.issues

            val chosenCover = embeddedCover ?: externalCover?.first
            val coverLabel = when {
                embeddedCover != null -> context.getString(R.string.cover_embedded)
                externalCover != null -> context.getString(R.string.cover_external, externalCover.second)
                else -> null
            }

            val totalSourceBytes = sourceUris.values.sumOf { uri ->
                DocumentFile.fromSingleUri(context, uri)?.length()?.coerceAtLeast(0L) ?: 0L
            }

            albums += DiscoveredAlbum(
                id = UUID.randomUUID().toString(),
                folderUri = folder.uri,
                folderName = folder.name ?: "Album",
                cueUri = cueDoc.uri,
                cueBytes = bytes,
                cueSheet = cueSheet,
                sourceUrisByFileName = sourceUris,
                audioInfoByCueName = audioInfos,
                tracks = splitPlan.tracks,
                issues = issues,
                coverArt = chosenCover,
                coverSourceLabel = coverLabel,
                sourceTotalBytes = totalSourceBytes
            )
        }

        // 2. Fallback: standalone FLAC files with embedded CUESHEET
        for (flacDoc in flacFiles) {
            val name = flacDoc.name ?: continue
            if (name.lowercase(Locale.ROOT) in usedFlacNames) continue

            val meta = try {
                inspectUri(flacDoc.uri)
            } catch (_: Exception) {
                continue
            }
            val embeddedCue = meta.toEmbeddedCueSheet(name) ?: continue
            val audioInfos = mapOf(
                name to AudioFileInfo(
                    fileName = name,
                    sampleRate = meta.sampleRate,
                    totalSamples = meta.totalSamples,
                    bitsPerSample = meta.bitsPerSample,
                    channels = meta.channels
                )
            )
            val splitPlan = SplitPlanner.buildPlan(
                cueSheet = embeddedCue,
                audioFilesByCueName = audioInfos,
                options = SplitOptions(
                    pregapMode = settings.pregapMode,
                    saveHtoa = settings.saveHtoa,
                    compressionLevel = settings.compressionLevel,
                    filenameTemplate = settings.filenameTemplate
                )
            )
            val embeddedCover = extractEmbeddedCover(meta)
            val chosenCover = embeddedCover ?: externalCover?.first
            val coverLabel = when {
                embeddedCover != null -> context.getString(R.string.cover_embedded)
                externalCover != null -> context.getString(R.string.cover_external, externalCover.second)
                else -> null
            }

            albums += DiscoveredAlbum(
                id = UUID.randomUUID().toString(),
                folderUri = folder.uri,
                folderName = folder.name ?: name.substringBeforeLast('.'),
                cueUri = null,
                cueBytes = null,
                cueSheet = embeddedCue,
                sourceUrisByFileName = mapOf(name to flacDoc.uri),
                audioInfoByCueName = audioInfos,
                tracks = splitPlan.tracks,
                issues = splitPlan.issues,
                coverArt = chosenCover,
                coverSourceLabel = coverLabel,
                sourceTotalBytes = flacDoc.length().coerceAtLeast(0L)
            )
        }

        return albums
    }

    fun reparseAlbum(album: DiscoveredAlbum, settings: SplitSettings): DiscoveredAlbum {
        val cueSheet = if (album.cueBytes != null) {
            cueParser.parse(album.cueBytes, settings.encoding).cueSheet
        } else {
            album.cueSheet
        }
        val parseIssues = if (album.cueBytes != null) {
            cueParser.parse(album.cueBytes, settings.encoding).issues
        } else {
            emptyList()
        }
        val splitPlan = SplitPlanner.buildPlan(
            cueSheet = cueSheet,
            audioFilesByCueName = album.audioInfoByCueName,
            options = SplitOptions(
                pregapMode = settings.pregapMode,
                saveHtoa = settings.saveHtoa,
                compressionLevel = settings.compressionLevel,
                filenameTemplate = settings.filenameTemplate
            )
        )
        return album.copy(
            cueSheet = cueSheet,
            tracks = splitPlan.tracks,
            issues = parseIssues + splitPlan.issues
        )
    }

    /**
     * Executes lossless splitting for a single album using cacheDir temporary files
     * followed by SAF temporary document creation and atomic renameDocument().
     * Original source files are opened strictly read-only.
     */
    suspend fun splitAlbum(
        album: DiscoveredAlbum,
        outputRootTreeUri: Uri?,
        settings: SplitSettings,
        cancelled: AtomicBoolean,
        onProgress: (trackLabel: String, trackProgress: Float, albumProgress: Float) -> Unit
    ): AlbumSplitResult = withContext(Dispatchers.IO) {
        val selectedTracks = album.tracks.filter { it.selected }
        if (selectedTracks.isEmpty()) {
            return@withContext AlbumSplitResult(
                albumTitle = album.displayTitle,
                folderName = album.folderName,
                status = AlbumStatus.SKIPPED,
                errorMessage = context.getString(R.string.error_no_tracks_selected)
            )
        }

        // Check approximate free space in cacheDir before starting
        val sourceTotalBytes = album.sourceUrisByFileName.values.sumOf { uri ->
            DocumentFile.fromSingleUri(context, uri)?.length()?.coerceAtLeast(0L) ?: 0L
        }
        val cacheFree = getAvailableBytes(context.cacheDir)
        if (sourceTotalBytes > 0L && cacheFree < (sourceTotalBytes * 1.1).toLong()) {
            return@withContext AlbumSplitResult(
                albumTitle = album.displayTitle,
                folderName = album.folderName,
                status = AlbumStatus.FAILED,
                errorMessage = context.getString(R.string.error_no_space)
            )
        }

        val targetParentUri = outputRootTreeUri ?: album.folderUri
        val parentDoc = DocumentFile.fromTreeUri(context, targetParentUri)
            ?: return@withContext AlbumSplitResult(
                albumTitle = album.displayTitle,
                folderName = album.folderName,
                status = AlbumStatus.FAILED,
                errorMessage = "Cannot access output folder"
            )

        // Create clean subfolder named after album
        val subfolderName = FilenameTemplate.sanitizeSegment(album.displayTitle)
        val outDirDoc = parentDoc.findFile(subfolderName)?.takeIf { it.isDirectory }
            ?: parentDoc.createDirectory(subfolderName)
            ?: return@withContext AlbumSplitResult(
                albumTitle = album.displayTitle,
                folderName = album.folderName,
                status = AlbumStatus.FAILED,
                errorMessage = "Cannot create output subfolder '$subfolderName'"
            )

        val existingNamesLower = outDirDoc.listFiles()
            .mapNotNull { it.name?.lowercase(Locale.ROOT) }
            .toMutableSet()

        val tempRoot = File(context.cacheDir, "split_${UUID.randomUUID()}").apply { mkdirs() }
        val outputNames = mutableListOf<String>()

        try {
            val bySource = selectedTracks.groupBy { it.sourceFileName }
            val totalSamplesAll = selectedTracks.sumOf { it.sampleCount }.coerceAtLeast(1L)
            var completedSamples = 0L

            for ((sourceName, tracksForFile) in bySource) {
                if (cancelled.get()) {
                    return@withContext AlbumSplitResult(album.displayTitle, album.folderName, AlbumStatus.CANCELLED)
                }

                val sourceUri = album.sourceUrisByFileName[sourceName]
                    ?: throw IOException("Missing source URI for '$sourceName'")

                val tempFiles = mutableListOf<Pair<TrackSplitSpec, File>>()
                val jobTargets = tracksForFile.mapIndexed { idx, spec ->
                    val tmpFile = File(tempRoot, "track_${idx}_${spec.trackNumber}.flac.tmp")
                    tempFiles += spec to tmpFile
                    SplitJobTarget(
                        spec = spec,
                        tempOutputPath = tmpFile.absolutePath,
                        finalOutputPath = null // Caller copies to SAF temp doc & renames
                    )
                }

                val pfd = context.contentResolver.openFileDescriptor(sourceUri, "r")
                    ?: throw IOException("Cannot open source file '$sourceName' read-only")

                val rc = pfd.use { descriptor ->
                    FlacNative.splitFd(
                        inputFd = descriptor.fd,
                        targets = jobTargets,
                        compressionLevel = settings.compressionLevel,
                        coverArt = album.coverArt,
                        callback = object : NativeProgressCallback {
                            override fun onProgress(
                                jobIndex: Int,
                                trackCurrent: Long,
                                trackTotal: Long,
                                globalCurrent: Long,
                                globalTotal: Long
                            ) {
                                val t = tracksForFile.getOrNull(jobIndex)
                                val label = t?.metadata?.title ?: sourceName
                                val tProg = if (trackTotal > 0) trackCurrent.toFloat() / trackTotal else 0f
                                val aProg = ((completedSamples + globalCurrent).toFloat() / totalSamplesAll).coerceIn(0f, 1f)
                                onProgress(label, tProg, aProg)
                            }

                            override fun isCancelled(): Boolean = cancelled.get()
                        }
                    )
                }

                if (rc == 1 || cancelled.get()) {
                    return@withContext AlbumSplitResult(album.displayTitle, album.folderName, AlbumStatus.CANCELLED)
                }

                completedSamples += tracksForFile.sumOf { it.sampleCount }

                // Copy each finalized temp FLAC into SAF temp doc, then renameDocument()
                for ((spec, tmpFile) in tempFiles) {
                    if (cancelled.get()) {
                        return@withContext AlbumSplitResult(album.displayTitle, album.folderName, AlbumStatus.CANCELLED)
                    }
                    if (!tmpFile.exists() || tmpFile.length() == 0L) {
                        throw IOException("Output temp file missing for track ${spec.trackNumber}")
                    }
                    val desired = FilenameTemplate.format(settings.filenameTemplate, spec.metadata)
                    val finalName = FilenameTemplate.resolveConflict(desired, existingNamesLower)
                    existingNamesLower += finalName.lowercase(Locale.ROOT)

                    val tmpDocName = ".splitting_${UUID.randomUUID()}.tmp"
                    val tmpDoc = outDirDoc.createFile("audio/flac", tmpDocName)
                        ?: throw IOException("Cannot create output document '$finalName'")

                    try {
                        context.contentResolver.openOutputStream(tmpDoc.uri, "w")?.use { out ->
                            FileInputStream(tmpFile).use { input ->
                                input.copyTo(out, bufferSize = 64 * 1024)
                            }
                            out.flush()
                        } ?: throw IOException("Cannot write to output document '$finalName'")

                        val renamed = DocumentsContract.renameDocument(
                            context.contentResolver,
                            tmpDoc.uri,
                            finalName
                        )
                        if (renamed == null) {
                            throw IOException("Failed to rename temporary output to '$finalName'")
                        }
                        outputNames += finalName
                    } catch (e: Exception) {
                        runCatching { tmpDoc.delete() }
                        throw e
                    } finally {
                        runCatching { tmpFile.delete() }
                    }
                }
            }

            AlbumSplitResult(
                albumTitle = album.displayTitle,
                folderName = album.folderName,
                status = AlbumStatus.SUCCESS,
                outputFiles = outputNames
            )
        } catch (e: Exception) {
            AlbumSplitResult(
                albumTitle = album.displayTitle,
                folderName = album.folderName,
                status = if (cancelled.get()) AlbumStatus.CANCELLED else AlbumStatus.FAILED,
                errorMessage = e.message ?: "Unknown error"
            )
        } finally {
            runCatching { tempRoot.deleteRecursively() }
        }
    }

    private fun inspectUri(uri: Uri): FlacMetadataNative {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IOException("Cannot open file descriptor")
        return pfd.use { FlacNative.inspectFd(it.fd) }
    }

    private fun readBytes(uri: Uri): ByteArray? =
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()

    private fun extractEmbeddedCover(meta: FlacMetadataNative): CoverArt? {
        val data = meta.pictureData ?: return null
        if (data.isEmpty()) return null
        return CoverArt(
            data = data,
            mimeType = meta.pictureMime ?: "image/jpeg",
            description = meta.pictureDescription.orEmpty(),
            pictureType = meta.pictureType
        )
    }

    private fun findExternalCover(files: List<DocumentFile>): Pair<CoverArt, String>? {
        val byLower = files.associateBy { it.name?.lowercase(Locale.ROOT).orEmpty() }
        for (candidate in coverFileCandidates) {
            val doc = byLower[candidate] ?: continue
            val bytes = readBytes(doc.uri) ?: continue
            if (bytes.isNotEmpty()) {
                val mime = if (candidate.endsWith(".png")) "image/png" else "image/jpeg"
                return CoverArt(data = bytes, mimeType = mime, description = "Cover") to (doc.name ?: candidate)
            }
        }
        return null
    }

    private fun getAvailableBytes(dir: File): Long =
        runCatching {
            val stat = StatFs(dir.absolutePath)
            stat.availableBytes
        }.getOrDefault(Long.MAX_VALUE)
}
