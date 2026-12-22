package com.splitter.flaccue.cue

/**
 * CD-DA MSF timestamp: minutes, seconds (0..59), frames (0..74).
 * Exact sample conversion MUST use [toSampleIndex] with Long arithmetic.
 */
data class CueTime(
    val minutes: Int,
    val seconds: Int,
    val frames: Int
) : Comparable<CueTime> {

    val totalFrames: Long
        get() = (minutes.toLong() * 60L + seconds.toLong()) * FRAMES_PER_SECOND + frames.toLong()

    fun isValid(): Boolean = minutes >= 0 && seconds in 0..59 && frames in 0 until 75

    /**
     * Exact sample offset calculation in Long:
     * `sample = totalFrames * sampleRate / 75L`
     */
    fun toSampleIndex(sampleRate: Int): Long {
        require(sampleRate > 0) { "sampleRate must be positive, got $sampleRate" }
        return totalFrames * sampleRate.toLong() / FRAMES_PER_SECOND
    }

    override fun compareTo(other: CueTime): Int = totalFrames.compareTo(other.totalFrames)

    fun format(): String = "%02d:%02d:%02d".format(minutes, seconds, frames)

    override fun toString(): String = format()

    companion object {
        const val FRAMES_PER_SECOND: Long = 75L
        val ZERO = CueTime(0, 0, 0)

        fun fromSamples(samples: Long, sampleRate: Int): CueTime {
            require(sampleRate > 0) { "sampleRate must be positive" }
            val totalFrames = (samples.coerceAtLeast(0L) * FRAMES_PER_SECOND) / sampleRate.toLong()
            val frames = (totalFrames % FRAMES_PER_SECOND).toInt()
            val totalSeconds = totalFrames / FRAMES_PER_SECOND
            val seconds = (totalSeconds % 60L).toInt()
            val minutes = (totalSeconds / 60L).toInt()
            return CueTime(minutes, seconds, frames)
        }
    }
}

data class CueIndex(
    val number: Int,
    val time: CueTime
)

data class CueTrack(
    val number: Int,
    val type: String = "AUDIO",
    val title: String? = null,
    val performer: String? = null,
    val songwriter: String? = null,
    val isrc: String? = null,
    val flags: Set<String> = emptySet(),
    val pregap: CueTime? = null,
    val postgap: CueTime? = null,
    val indexes: Map<Int, CueTime> = emptyMap(),
    val rem: Map<String, String> = emptyMap()
) {
    val index00: CueTime? get() = indexes[0]
    val index01: CueTime? get() = indexes[1]
    val isAudio: Boolean get() = type.equals("AUDIO", ignoreCase = true)
}

data class CueFile(
    val fileName: String,
    val fileType: String = "WAVE",
    val tracks: List<CueTrack> = emptyList()
)

data class CueSheet(
    val title: String? = null,
    val performer: String? = null,
    val songwriter: String? = null,
    val catalog: String? = null,
    val cdTextFile: String? = null,
    val rem: Map<String, String> = emptyMap(),
    val files: List<CueFile> = emptyList(),
    val encoding: CueEncoding = CueEncoding.UTF_8,
    val isEmbedded: Boolean = false
) {
    val genre: String? get() = rem["GENRE"]
    val date: String? get() = rem["DATE"] ?: rem["YEAR"]
    val discId: String? get() = rem["DISCID"]
    val comment: String? get() = rem["COMMENT"]
    val discNumber: String? get() = rem["DISCNUMBER"] ?: rem["DISC"]
    val discTotal: String? get() = rem["TOTALDISCS"] ?: rem["DISCTOTAL"]
    val composer: String? get() = rem["COMPOSER"] ?: songwriter
    val albumArtist: String? get() = rem["ALBUMARTIST"] ?: performer

    val allTracks: List<CueTrack>
        get() = files.flatMap { it.tracks }
}

enum class CueIssueSeverity {
    WARNING,
    ERROR
}

data class CueIssue(
    val severity: CueIssueSeverity,
    val lineNumber: Int,
    val code: String,
    val message: String
)

data class CueParseResult(
    val cueSheet: CueSheet,
    val issues: List<CueIssue> = emptyList()
) {
    val hasErrors: Boolean get() = issues.any { it.severity == CueIssueSeverity.ERROR }
}

enum class PregapMode {
    /** Standard CD rip behavior: INDEX 00 of track N+1 is appended to end of track N. */
    APPEND_TO_PREVIOUS,
    /** INDEX 00 of track N is prepended to start of track N. */
    PREPEND_TO_NEXT,
    /** INDEX 00 gaps between tracks are discarded. */
    SKIP
}

data class TrackMetadata(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumArtist: String = "",
    val trackNumber: Int = 1,
    val trackTotal: Int = 1,
    val discNumber: String = "",
    val discTotal: String = "",
    val date: String = "",
    val genre: String = "",
    val comment: String = "",
    val composer: String = "",
    val isrc: String = "",
    val catalog: String = "",
    val discId: String = ""
) {
    fun toVorbisComments(): Map<String, String> = buildMap {
        if (title.isNotBlank()) put("TITLE", title)
        if (artist.isNotBlank()) put("ARTIST", artist)
        if (album.isNotBlank()) put("ALBUM", album)
        if (albumArtist.isNotBlank()) put("ALBUMARTIST", albumArtist)
        put("TRACKNUMBER", trackNumber.toString())
        if (trackTotal > 0) put("TRACKTOTAL", trackTotal.toString())
        if (discNumber.isNotBlank()) put("DISCNUMBER", discNumber)
        if (discTotal.isNotBlank()) put("DISCTOTAL", discTotal)
        if (date.isNotBlank()) put("DATE", date)
        if (genre.isNotBlank()) put("GENRE", genre)
        if (comment.isNotBlank()) put("COMMENT", comment)
        if (composer.isNotBlank()) put("COMPOSER", composer)
        if (isrc.isNotBlank()) put("ISRC", isrc)
        if (catalog.isNotBlank()) put("CATALOG", catalog)
        if (discId.isNotBlank()) put("DISCID", discId)
    }
}

data class TrackSplitSpec(
    val id: String,
    val sourceFileName: String,
    val trackNumber: Int,
    val isHtoa: Boolean,
    val startSample: Long,
    val endSample: Long,
    val sampleRate: Int,
    val metadata: TrackMetadata,
    val selected: Boolean = true
) {
    val sampleCount: Long get() = (endSample - startSample).coerceAtLeast(0L)
    val durationMs: Long
        get() = if (sampleRate > 0) sampleCount * 1000L / sampleRate.toLong() else 0L
}
