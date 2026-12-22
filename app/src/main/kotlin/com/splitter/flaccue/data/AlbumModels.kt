package com.splitter.flaccue.data

import android.net.Uri
import com.splitter.flaccue.cue.AudioFileInfo
import com.splitter.flaccue.cue.CueEncoding
import com.splitter.flaccue.cue.CueIssue
import com.splitter.flaccue.cue.CueSheet
import com.splitter.flaccue.cue.FilenameTemplate
import com.splitter.flaccue.cue.PregapMode
import com.splitter.flaccue.cue.TrackSplitSpec
import com.splitter.flaccue.flac.CoverArt

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class AppLanguage(val tag: String?) {
    SYSTEM(null),
    RU("ru"),
    EN("en")
}

data class AppPreferences(
    val compressionLevel: Int = 5,
    val filenameTemplate: String = FilenameTemplate.DEFAULT_TEMPLATE,
    val pregapMode: PregapMode = PregapMode.APPEND_TO_PREVIOUS,
    val saveHtoa: Boolean = true,
    val encoding: CueEncoding = CueEncoding.AUTO,
    val defaultOutputUri: String? = null,
    val defaultOutputLabel: String? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val language: AppLanguage = AppLanguage.SYSTEM
) {
    fun toSplitSettings(): SplitSettings = SplitSettings(
        compressionLevel = compressionLevel,
        filenameTemplate = filenameTemplate,
        pregapMode = pregapMode,
        saveHtoa = saveHtoa,
        encoding = encoding
    )
}

data class SplitSettings(
    val compressionLevel: Int = 5,
    val filenameTemplate: String = FilenameTemplate.DEFAULT_TEMPLATE,
    val pregapMode: PregapMode = PregapMode.APPEND_TO_PREVIOUS,
    val saveHtoa: Boolean = true,
    val encoding: CueEncoding = CueEncoding.AUTO
)

data class DiscoveredAlbum(
    val id: String,
    val folderUri: Uri,
    val folderName: String,
    val cueUri: Uri?,
    val cueBytes: ByteArray?,
    val cueSheet: CueSheet,
    val sourceUrisByFileName: Map<String, Uri>,
    val audioInfoByCueName: Map<String, AudioFileInfo>,
    val tracks: List<TrackSplitSpec>,
    val issues: List<CueIssue>,
    val coverArt: CoverArt?,
    val coverSourceLabel: String?,
    val sourceTotalBytes: Long = 0L,
    val selectedForBatch: Boolean = true
) {
    val displayTitle: String
        get() = cueSheet.title?.takeIf { it.isNotBlank() } ?: folderName

    val displayArtist: String
        get() = cueSheet.performer.orEmpty()

    val isEmbedded: Boolean
        get() = cueSheet.isEmbedded

    val primaryAudioInfo: AudioFileInfo?
        get() = audioInfoByCueName.values.firstOrNull()

    val totalDurationMs: Long
        get() = tracks.sumOf { it.durationMs }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DiscoveredAlbum) return false
        return id == other.id &&
            folderUri == other.folderUri &&
            cueSheet == other.cueSheet &&
            tracks == other.tracks &&
            sourceTotalBytes == other.sourceTotalBytes &&
            selectedForBatch == other.selectedForBatch
    }

    override fun hashCode(): Int = id.hashCode() * 31 + tracks.hashCode()
}

data class AlbumSplitResult(
    val albumTitle: String,
    val folderName: String,
    val status: AlbumStatus,
    val outputFiles: List<String> = emptyList(),
    val errorMessage: String? = null
)

enum class AlbumStatus {
    SUCCESS,
    FAILED,
    CANCELLED,
    SKIPPED
}

data class SplitProgressState(
    val isRunning: Boolean = false,
    val isCancelling: Boolean = false,
    val currentAlbumIndex: Int = 0,
    val totalAlbums: Int = 0,
    val currentAlbumTitle: String = "",
    val currentTrackLabel: String = "",
    val trackProgress: Float = 0f,
    val overallProgress: Float = 0f,
    val isFinished: Boolean = false,
    val wasCancelled: Boolean = false,
    val results: List<AlbumSplitResult> = emptyList(),
    val errorMessage: String? = null
)
