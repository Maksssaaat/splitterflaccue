package com.splitter.flaccue.cue

import java.util.Locale

data class AudioFileInfo(
    val fileName: String,
    val sampleRate: Int,
    val totalSamples: Long,
    val bitsPerSample: Int = 16,
    val channels: Int = 2
)

data class SplitOptions(
    val pregapMode: PregapMode = PregapMode.APPEND_TO_PREVIOUS,
    val saveHtoa: Boolean = true,
    val compressionLevel: Int = 5,
    val filenameTemplate: String = FilenameTemplate.DEFAULT_TEMPLATE
)

data class SplitPlanResult(
    val tracks: List<TrackSplitSpec>,
    val issues: List<CueIssue> = emptyList()
) {
    val hasErrors: Boolean get() = issues.any { it.severity == CueIssueSeverity.ERROR }
}

object SplitPlanner {

    /**
     * Resolves a CUE `FILE` entry against available file names in the same folder.
     * If `.wav` / `.wave` is specified and a same-basename `.flac` exists, returns the `.flac`.
     */
    fun resolveAudioFileName(
        cueFileName: String,
        availableFiles: Collection<String>
    ): String? {
        if (cueFileName.isBlank()) {
            return availableFiles.firstOrNull { it.endsWith(".flac", ignoreCase = true) }
        }
        val baseOnly = cueFileName.substringAfterLast('/').substringAfterLast('\\')

        // Exact case-insensitive match first
        availableFiles.firstOrNull { it.equals(baseOnly, ignoreCase = true) }?.let { match ->
            if (match.endsWith(".wav", ignoreCase = true) || match.endsWith(".wave", ignoreCase = true)) {
                val flacCandidate = replaceExtension(baseOnly, "flac")
                availableFiles.firstOrNull { it.equals(flacCandidate, ignoreCase = true) }?.let {
                    return it
                }
            }
            return match
        }

        // Fallback: .wav / .wave specified, check sibling .flac
        if (baseOnly.endsWith(".wav", ignoreCase = true) || baseOnly.endsWith(".wave", ignoreCase = true)) {
            val flacCandidate = replaceExtension(baseOnly, "flac")
            availableFiles.firstOrNull { it.equals(flacCandidate, ignoreCase = true) }?.let {
                return it
            }
        }

        return null
    }

    private fun replaceExtension(fileName: String, newExt: String): String {
        val dot = fileName.lastIndexOf('.')
        val stem = if (dot > 0) fileName.substring(0, dot) else fileName
        return "$stem.$newExt"
    }

    /**
     * Computes exact sample-accurate [TrackSplitSpec] boundaries using Long math:
     * `sample = totalFrames * sampleRate / 75L`.
     */
    fun buildPlan(
        cueSheet: CueSheet,
        audioFilesByCueName: Map<String, AudioFileInfo>,
        options: SplitOptions = SplitOptions()
    ): SplitPlanResult {
        val issues = mutableListOf<CueIssue>()
        val result = mutableListOf<TrackSplitSpec>()

        val allAudioTracksCount = cueSheet.allTracks.count { it.isAudio }
        var globalTrackIndex = 0

        for ((fileIdx, cueFile) in cueSheet.files.withIndex()) {
            val audioTracks = cueFile.tracks.filter { it.isAudio }
            if (audioTracks.isEmpty()) continue

            val audioInfo = audioFilesByCueName[cueFile.fileName]
                ?: audioFilesByCueName[cueFile.fileName.lowercase(Locale.ROOT)]
            if (audioInfo == null) {
                issues += CueIssue(
                    CueIssueSeverity.ERROR,
                    0,
                    "MISSING_AUDIO_FILE",
                    "Source audio file not found for '${cueFile.fileName}'"
                )
                continue
            }

            val sampleRate = audioInfo.sampleRate
            val totalSamples = audioInfo.totalSamples
            if (sampleRate <= 0 || totalSamples <= 0L) {
                issues += CueIssue(
                    CueIssueSeverity.ERROR,
                    0,
                    "INVALID_AUDIO_INFO",
                    "Invalid audio properties for '${audioInfo.fileName}'"
                )
                continue
            }

            // Compute HTOA (track 00) if first track in this file starts after sample 0
            val firstTrack = audioTracks.first()
            val firstIdx01 = firstTrack.index01
            if (firstIdx01 == null) {
                issues += CueIssue(
                    CueIssueSeverity.ERROR,
                    0,
                    "MISSING_INDEX_01",
                    "Track ${firstTrack.number} in '${cueFile.fileName}' is missing INDEX 01"
                )
                continue
            }
            val firstStart = firstIdx01.toSampleIndex(sampleRate)
            if (firstStart > 0L && options.saveHtoa) {
                val htoaStart = firstTrack.index00?.toSampleIndex(sampleRate)?.coerceAtLeast(0L) ?: 0L
                if (firstStart > htoaStart) {
                    val htoaEnd = firstStart.coerceAtMost(totalSamples)
                    result += TrackSplitSpec(
                        id = "f${fileIdx}_t00_htoa",
                        sourceFileName = audioInfo.fileName,
                        trackNumber = 0,
                        isHtoa = true,
                        startSample = htoaStart,
                        endSample = htoaEnd,
                        sampleRate = sampleRate,
                        metadata = TrackMetadata(
                            title = "Hidden Track (HTOA)",
                            artist = firstTrack.performer ?: cueSheet.performer.orEmpty(),
                            album = cueSheet.title.orEmpty(),
                            albumArtist = cueSheet.albumArtist.orEmpty(),
                            trackNumber = 0,
                            trackTotal = allAudioTracksCount,
                            discNumber = cueSheet.discNumber.orEmpty(),
                            discTotal = cueSheet.discTotal.orEmpty(),
                            date = cueSheet.date.orEmpty(),
                            genre = cueSheet.genre.orEmpty(),
                            comment = cueSheet.comment.orEmpty(),
                            composer = cueSheet.composer.orEmpty(),
                            catalog = cueSheet.catalog.orEmpty(),
                            discId = cueSheet.discId.orEmpty()
                        )
                    )
                }
            }

            for (i in audioTracks.indices) {
                val track = audioTracks[i]
                globalTrackIndex++
                val idx01 = track.index01
                if (idx01 == null) {
                    issues += CueIssue(
                        CueIssueSeverity.ERROR,
                        0,
                        "MISSING_INDEX_01",
                        "Track ${track.number} in '${cueFile.fileName}' is missing INDEX 01"
                    )
                    continue
                }

                val idx01Sample = idx01.toSampleIndex(sampleRate)
                val idx00Sample = track.index00?.toSampleIndex(sampleRate)

                val startSample = when (options.pregapMode) {
                    PregapMode.PREPEND_TO_NEXT -> idx00Sample ?: idx01Sample
                    PregapMode.APPEND_TO_PREVIOUS,
                    PregapMode.SKIP -> idx01Sample
                }

                val nextTrack = audioTracks.getOrNull(i + 1)
                val endSample = if (nextTrack == null) {
                    totalSamples
                } else {
                    val nextIdx01 = nextTrack.index01?.toSampleIndex(sampleRate) ?: totalSamples
                    val nextIdx00 = nextTrack.index00?.toSampleIndex(sampleRate)
                    when (options.pregapMode) {
                        PregapMode.APPEND_TO_PREVIOUS -> nextIdx01
                        PregapMode.PREPEND_TO_NEXT,
                        PregapMode.SKIP -> nextIdx00 ?: nextIdx01
                    }
                }

                if (startSample < 0L || startSample >= totalSamples) {
                    issues += CueIssue(
                        CueIssueSeverity.ERROR,
                        0,
                        "INDEX_OUT_OF_RANGE",
                        "Track ${track.number} start sample $startSample exceeds file length $totalSamples"
                    )
                    continue
                }

                val clampedEnd = if (endSample > totalSamples) {
                    issues += CueIssue(
                        CueIssueSeverity.WARNING,
                        0,
                        "INDEX_CLAMPED_TO_END",
                        "Track ${track.number} end sample $endSample clamped to $totalSamples"
                    )
                    totalSamples
                } else {
                    endSample
                }

                if (clampedEnd <= startSample) {
                    issues += CueIssue(
                        CueIssueSeverity.ERROR,
                        0,
                        "EMPTY_TRACK_RANGE",
                        "Track ${track.number} has non-positive duration ($startSample..$clampedEnd)"
                    )
                    continue
                }

                val metadata = TrackMetadata(
                    title = track.title?.takeIf { it.isNotBlank() } ?: "Track %02d".format(track.number),
                    artist = track.performer ?: cueSheet.performer.orEmpty(),
                    album = cueSheet.title.orEmpty(),
                    albumArtist = cueSheet.albumArtist.orEmpty(),
                    trackNumber = track.number,
                    trackTotal = allAudioTracksCount,
                    discNumber = track.rem["DISCNUMBER"] ?: cueSheet.discNumber.orEmpty(),
                    discTotal = track.rem["DISCTOTAL"] ?: track.rem["TOTALDISCS"] ?: cueSheet.discTotal.orEmpty(),
                    date = track.rem["DATE"] ?: track.rem["YEAR"] ?: cueSheet.date.orEmpty(),
                    genre = track.rem["GENRE"] ?: cueSheet.genre.orEmpty(),
                    comment = track.rem["COMMENT"] ?: cueSheet.comment.orEmpty(),
                    composer = track.rem["COMPOSER"] ?: track.songwriter ?: cueSheet.composer.orEmpty(),
                    isrc = track.isrc.orEmpty(),
                    catalog = cueSheet.catalog.orEmpty(),
                    discId = cueSheet.discId.orEmpty()
                )

                result += TrackSplitSpec(
                    id = "f${fileIdx}_t${"%02d".format(track.number)}_$globalTrackIndex",
                    sourceFileName = audioInfo.fileName,
                    trackNumber = track.number,
                    isHtoa = false,
                    startSample = startSample,
                    endSample = clampedEnd,
                    sampleRate = sampleRate,
                    metadata = metadata
                )
            }
        }

        return SplitPlanResult(tracks = result, issues = issues)
    }
}
