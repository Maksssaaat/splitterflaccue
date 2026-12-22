package com.splitter.flaccue.cue

import java.util.Locale

class CueParser {

    fun parse(bytes: ByteArray, encoding: CueEncoding = CueEncoding.AUTO): CueParseResult {
        val decoded = CueEncodingDetector.decode(bytes, encoding)
        return parse(decoded.text, decoded.detectedEncoding)
    }

    fun parse(content: String, encoding: CueEncoding = CueEncoding.UTF_8): CueParseResult {
        val issues = mutableListOf<CueIssue>()

        var albumTitle: String? = null
        var albumPerformer: String? = null
        var albumSongwriter: String? = null
        var catalog: String? = null
        var cdTextFile: String? = null
        val albumRem = linkedMapOf<String, String>()

        val files = mutableListOf<MutableCueFile>()
        var currentFile: MutableCueFile? = null
        var currentTrack: MutableCueTrack? = null

        val lines = content
            .removePrefix("\uFEFF")
            .split(Regex("\\r\\n|\\r|\\n"))

        for ((idx, rawLine) in lines.withIndex()) {
            val lineNumber = idx + 1
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            val (keyword, rest) = splitFirstToken(line)
            when (keyword.uppercase(Locale.ROOT)) {
                "REM" -> {
                    val (remKey, remVal) = parseRem(rest)
                    if (remKey.isNotEmpty()) {
                        val normalizedVal = unquote(remVal)
                        if (currentTrack != null) {
                            currentTrack.rem[remKey] = normalizedVal
                        } else {
                            albumRem[remKey] = normalizedVal
                        }
                    }
                }

                "CATALOG" -> {
                    val value = unquote(rest.trim())
                    if (value.isNotEmpty()) {
                        catalog = value
                    } else {
                        issues += CueIssue(
                            CueIssueSeverity.WARNING,
                            lineNumber,
                            "EMPTY_CATALOG",
                            "CATALOG command has no value"
                        )
                    }
                }

                "CDTEXTFILE" -> {
                    cdTextFile = unquote(rest.trim())
                }

                "TITLE" -> {
                    val value = unquote(rest.trim())
                    if (currentTrack != null) {
                        currentTrack.title = value
                    } else {
                        albumTitle = value
                    }
                }

                "PERFORMER" -> {
                    val value = unquote(rest.trim())
                    if (currentTrack != null) {
                        currentTrack.performer = value
                    } else {
                        albumPerformer = value
                    }
                }

                "SONGWRITER" -> {
                    val value = unquote(rest.trim())
                    if (currentTrack != null) {
                        currentTrack.songwriter = value
                    } else {
                        albumSongwriter = value
                    }
                }

                "FILE" -> {
                    flushTrack(currentFile, currentTrack)
                    currentTrack = null
                    val parsedFile = parseFileCommand(rest)
                    if (parsedFile == null) {
                        issues += CueIssue(
                            CueIssueSeverity.ERROR,
                            lineNumber,
                            "INVALID_FILE",
                            "Invalid FILE directive: $line"
                        )
                    } else {
                        currentFile = MutableCueFile(
                            fileName = parsedFile.first,
                            fileType = parsedFile.second
                        )
                        files += currentFile
                    }
                }

                "TRACK" -> {
                    val tokens = rest.trim().split(Regex("\\s+"))
                    val trackNum = tokens.getOrNull(0)?.toIntOrNull()
                    val trackType = tokens.getOrNull(1)?.uppercase(Locale.ROOT) ?: "AUDIO"
                    if (trackNum == null || trackNum !in 0..99) {
                        issues += CueIssue(
                            CueIssueSeverity.ERROR,
                            lineNumber,
                            "INVALID_TRACK_NUMBER",
                            "Invalid TRACK number: $line"
                        )
                        continue
                    }
                    if (currentFile == null) {
                        issues += CueIssue(
                            CueIssueSeverity.WARNING,
                            lineNumber,
                            "TRACK_BEFORE_FILE",
                            "TRACK $trackNum appeared before any FILE directive"
                        )
                        currentFile = MutableCueFile(fileName = "", fileType = "WAVE")
                        files += currentFile
                    }
                    flushTrack(currentFile, currentTrack)
                    currentTrack = MutableCueTrack(
                        number = trackNum,
                        type = trackType
                    )
                }

                "INDEX" -> {
                    if (currentTrack == null) {
                        issues += CueIssue(
                            CueIssueSeverity.ERROR,
                            lineNumber,
                            "INDEX_BEFORE_TRACK",
                            "INDEX appeared before any TRACK directive"
                        )
                        continue
                    }
                    val tokens = rest.trim().split(Regex("\\s+"))
                    val indexNum = tokens.getOrNull(0)?.toIntOrNull()
                    val timeStr = tokens.getOrNull(1)
                    if (indexNum == null || indexNum !in 0..99 || timeStr == null) {
                        issues += CueIssue(
                            CueIssueSeverity.ERROR,
                            lineNumber,
                            "INVALID_INDEX",
                            "Malformed INDEX directive: $line"
                        )
                        continue
                    }
                    val time = parseTime(timeStr)
                    if (time == null || !time.isValid()) {
                        issues += CueIssue(
                            CueIssueSeverity.ERROR,
                            lineNumber,
                            "INVALID_INDEX_TIME",
                            "Invalid INDEX timestamp '$timeStr' (expected MM:SS:FF with SS<60, FF<75)"
                        )
                        continue
                    }
                    val prevInTrack = currentTrack.indexes.entries
                        .filter { it.key < indexNum }
                        .maxByOrNull { it.key }
                    if (prevInTrack != null && time < prevInTrack.value) {
                        issues += CueIssue(
                            CueIssueSeverity.ERROR,
                            lineNumber,
                            "NON_MONOTONIC_INDEX",
                            "Track ${currentTrack.number} INDEX %02d (%s) is earlier than INDEX %02d (%s)"
                                .format(indexNum, time, prevInTrack.key, prevInTrack.value)
                        )
                    }
                    currentTrack.indexes[indexNum] = time
                }

                "PREGAP" -> {
                    val time = parseTime(rest.trim())
                    if (time == null || !time.isValid()) {
                        issues += CueIssue(
                            CueIssueSeverity.ERROR,
                            lineNumber,
                            "INVALID_PREGAP",
                            "Invalid PREGAP timestamp: $rest"
                        )
                    } else if (currentTrack != null) {
                        currentTrack.pregap = time
                    }
                }

                "POSTGAP" -> {
                    val time = parseTime(rest.trim())
                    if (time == null || !time.isValid()) {
                        issues += CueIssue(
                            CueIssueSeverity.ERROR,
                            lineNumber,
                            "INVALID_POSTGAP",
                            "Invalid POSTGAP timestamp: $rest"
                        )
                    } else if (currentTrack != null) {
                        currentTrack.postgap = time
                    }
                }

                "ISRC" -> {
                    val value = unquote(rest.trim())
                    if (currentTrack != null) {
                        currentTrack.isrc = value
                    } else {
                        issues += CueIssue(
                            CueIssueSeverity.WARNING,
                            lineNumber,
                            "ISRC_BEFORE_TRACK",
                            "ISRC directive appeared before any TRACK"
                        )
                    }
                }

                "FLAGS" -> {
                    if (currentTrack != null) {
                        val flags = rest.trim()
                            .split(Regex("\\s+"))
                            .filter { it.isNotEmpty() }
                            .map { it.uppercase(Locale.ROOT) }
                        currentTrack.flags.addAll(flags)
                    }
                }

                else -> {
                    issues += CueIssue(
                        CueIssueSeverity.WARNING,
                        lineNumber,
                        "UNKNOWN_COMMAND",
                        "Ignoring unsupported command '$keyword'"
                    )
                }
            }
        }

        flushTrack(currentFile, currentTrack)

        val immutableFiles = files.map { f ->
            CueFile(
                fileName = f.fileName,
                fileType = f.fileType,
                tracks = f.tracks.map { it.toImmutable() }
            )
        }

        // Validate monotonic INDEX 01 across tracks within each file
        for (file in immutableFiles) {
            var prevIndex01: Pair<Int, CueTime>? = null
            for (track in file.tracks) {
                if (!track.isAudio) continue
                val idx01 = track.index01
                if (idx01 == null) {
                    issues += CueIssue(
                        CueIssueSeverity.ERROR,
                        0,
                        "MISSING_INDEX_01",
                        "Track ${track.number} in '${file.fileName}' is missing INDEX 01"
                    )
                    continue
                }
                if (prevIndex01 != null && idx01 < prevIndex01.second) {
                    issues += CueIssue(
                        CueIssueSeverity.ERROR,
                        0,
                        "NON_MONOTONIC_TRACK",
                        "Track ${track.number} INDEX 01 ($idx01) is earlier than track ${prevIndex01.first} (${prevIndex01.second})"
                    )
                }
                prevIndex01 = track.number to idx01
            }
        }

        if (immutableFiles.isEmpty()) {
            issues += CueIssue(
                CueIssueSeverity.ERROR,
                0,
                "NO_FILES",
                "CUE sheet contains no FILE directives"
            )
        } else if (immutableFiles.all { it.tracks.none { t -> t.isAudio } }) {
            issues += CueIssue(
                CueIssueSeverity.ERROR,
                0,
                "NO_AUDIO_TRACKS",
                "CUE sheet contains no AUDIO tracks"
            )
        }

        return CueParseResult(
            cueSheet = CueSheet(
                title = albumTitle,
                performer = albumPerformer,
                songwriter = albumSongwriter,
                catalog = catalog,
                cdTextFile = cdTextFile,
                rem = albumRem,
                files = immutableFiles,
                encoding = encoding,
                isEmbedded = false
            ),
            issues = issues
        )
    }

    private fun flushTrack(file: MutableCueFile?, track: MutableCueTrack?) {
        if (file != null && track != null) {
            file.tracks += track
        }
    }

    private fun splitFirstToken(line: String): Pair<String, String> {
        val spaceIdx = line.indexOfFirst { it.isWhitespace() }
        if (spaceIdx < 0) return line to ""
        return line.substring(0, spaceIdx) to line.substring(spaceIdx + 1).trimStart()
    }

    private fun parseRem(rest: String): Pair<String, String> {
        val trimmed = rest.trim()
        if (trimmed.isEmpty()) return "" to ""
        val (key, value) = splitFirstToken(trimmed)
        return key.uppercase(Locale.ROOT) to value
    }

    private fun parseFileCommand(rest: String): Pair<String, String>? {
        val trimmed = rest.trim()
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith('"')) {
            val endQuote = trimmed.lastIndexOf('"')
            if (endQuote <= 0) return null
            val name = trimmed.substring(1, endQuote)
            val type = trimmed.substring(endQuote + 1).trim().ifEmpty { "WAVE" }
            name to type.uppercase(Locale.ROOT)
        } else {
            val lastSpace = trimmed.lastIndexOfAny(charArrayOf(' ', '\t'))
            if (lastSpace < 0) {
                trimmed to "WAVE"
            } else {
                val name = trimmed.substring(0, lastSpace).trim()
                val type = trimmed.substring(lastSpace + 1).trim().ifEmpty { "WAVE" }
                name to type.uppercase(Locale.ROOT)
            }
        }
    }

    private fun unquote(value: String): String {
        val trimmed = value.trim()
        return if (trimmed.length >= 2 && trimmed.startsWith('"') && trimmed.endsWith('"')) {
            trimmed.substring(1, trimmed.length - 1)
        } else {
            trimmed
        }
    }

    private fun parseTime(value: String): CueTime? {
        val parts = value.trim().split(':')
        if (parts.size != 3) return null
        val m = parts[0].toIntOrNull() ?: return null
        val s = parts[1].toIntOrNull() ?: return null
        val f = parts[2].toIntOrNull() ?: return null
        return CueTime(m, s, f)
    }

    private class MutableCueFile(
        val fileName: String,
        val fileType: String,
        val tracks: MutableList<MutableCueTrack> = mutableListOf()
    )

    private class MutableCueTrack(
        val number: Int,
        val type: String,
        var title: String? = null,
        var performer: String? = null,
        var songwriter: String? = null,
        var isrc: String? = null,
        val flags: MutableSet<String> = linkedSetOf(),
        var pregap: CueTime? = null,
        var postgap: CueTime? = null,
        val indexes: MutableMap<Int, CueTime> = linkedMapOf(),
        val rem: MutableMap<String, String> = linkedMapOf()
    ) {
        fun toImmutable(): CueTrack = CueTrack(
            number = number,
            type = type,
            title = title,
            performer = performer,
            songwriter = songwriter,
            isrc = isrc,
            flags = flags.toSet(),
            pregap = pregap,
            postgap = postgap,
            indexes = indexes.toMap(),
            rem = rem.toMap()
        )
    }

    companion object {
        /**
         * Builds a [CueSheet] from an embedded FLAC CUESHEET metadata block,
         * enriching album/track tags with Vorbis Comments if available.
         */
        fun fromEmbeddedCuesheet(
            audioFileName: String,
            sampleRate: Int,
            tracks: List<EmbeddedCueTrackData>,
            mediaCatalogNumber: String? = null,
            vorbisComments: Map<String, String> = emptyMap()
        ): CueSheet {
            val cueTracks = tracks
                .filter { it.isAudio && it.trackNumber in 1..99 }
                .sortedBy { it.trackNumber }
                .map { t ->
                    val indexMap = linkedMapOf<Int, CueTime>()
                    for ((idxNum, sampleOffset) in t.indexOffsets) {
                        val absSamples = t.offsetSamples + sampleOffset
                        indexMap[idxNum] = CueTime.fromSamples(absSamples, sampleRate)
                    }
                    if (!indexMap.containsKey(1)) {
                        indexMap[1] = CueTime.fromSamples(t.offsetSamples, sampleRate)
                    }
                    CueTrack(
                        number = t.trackNumber,
                        type = "AUDIO",
                        title = "Track %02d".format(t.trackNumber),
                        performer = vorbisComments["ARTIST"] ?: vorbisComments["ALBUMARTIST"],
                        isrc = t.isrc?.takeIf { it.isNotBlank() },
                        indexes = indexMap
                    )
                }

            val rem = linkedMapOf<String, String>()
            vorbisComments["GENRE"]?.let { rem["GENRE"] = it }
            vorbisComments["DATE"]?.let { rem["DATE"] = it }
            vorbisComments["DISCID"]?.let { rem["DISCID"] = it }
            vorbisComments["COMMENT"]?.let { rem["COMMENT"] = it }
            vorbisComments["DISCNUMBER"]?.let { rem["DISCNUMBER"] = it }
            (vorbisComments["DISCTOTAL"] ?: vorbisComments["TOTALDISCS"])?.let { rem["DISCTOTAL"] = it }
            vorbisComments["COMPOSER"]?.let { rem["COMPOSER"] = it }
            vorbisComments["ALBUMARTIST"]?.let { rem["ALBUMARTIST"] = it }

            return CueSheet(
                title = vorbisComments["ALBUM"],
                performer = vorbisComments["ALBUMARTIST"] ?: vorbisComments["ARTIST"],
                catalog = mediaCatalogNumber?.takeIf { it.isNotBlank() },
                rem = rem,
                files = listOf(CueFile(fileName = audioFileName, fileType = "FLAC", tracks = cueTracks)),
                encoding = CueEncoding.UTF_8,
                isEmbedded = true
            )
        }
    }
}

data class EmbeddedCueTrackData(
    val trackNumber: Int,
    val offsetSamples: Long,
    val isAudio: Boolean,
    val isrc: String?,
    val indexOffsets: List<Pair<Int, Long>>
)
