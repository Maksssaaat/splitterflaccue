package com.splitter.flaccue.flac

import com.splitter.flaccue.cue.CueParser
import com.splitter.flaccue.cue.CueSheet
import com.splitter.flaccue.cue.EmbeddedCueTrackData
import com.splitter.flaccue.cue.TrackSplitSpec
import java.io.File
import java.io.IOException

class NativeCueTrack(
    val number: Int,
    val offsetSamples: Long,
    val isAudio: Boolean,
    val isrc: String,
    val indexNumbers: IntArray,
    val indexOffsets: LongArray
) {
    fun toEmbeddedData(): EmbeddedCueTrackData {
        val pairs = indexNumbers.indices.map { i -> indexNumbers[i] to indexOffsets[i] }
        return EmbeddedCueTrackData(
            trackNumber = number,
            offsetSamples = offsetSamples,
            isAudio = isAudio,
            isrc = isrc.ifBlank { null },
            indexOffsets = pairs
        )
    }
}

class FlacMetadataNative(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val totalSamples: Long,
    val rawComments: Array<String>,
    val pictureData: ByteArray?,
    val pictureMime: String?,
    val pictureDescription: String?,
    val pictureType: Int,
    val hasCuesheet: Boolean,
    val catalog: String,
    val cueTracks: Array<NativeCueTrack>
) {
    fun commentsMap(): Map<String, String> {
        val map = linkedMapOf<String, String>()
        for (entry in rawComments) {
            val eq = entry.indexOf('=')
            if (eq > 0) {
                map[entry.substring(0, eq).uppercase()] = entry.substring(eq + 1)
            }
        }
        return map
    }

    fun toEmbeddedCueSheet(audioFileName: String): CueSheet? {
        if (!hasCuesheet || cueTracks.isEmpty()) return null
        val trackData = cueTracks
            .filter { it.isAudio && it.number in 1..99 }
            .map { it.toEmbeddedData() }
        if (trackData.isEmpty()) return null
        return CueParser.fromEmbeddedCuesheet(
            audioFileName = audioFileName,
            sampleRate = sampleRate,
            tracks = trackData,
            mediaCatalogNumber = catalog.ifBlank { null },
            vorbisComments = commentsMap()
        )
    }
}

interface NativeProgressCallback {
    fun onProgress(
        jobIndex: Int,
        trackCurrent: Long,
        trackTotal: Long,
        globalCurrent: Long,
        globalTotal: Long
    )

    fun isCancelled(): Boolean
}

data class CoverArt(
    val data: ByteArray,
    val mimeType: String = "image/jpeg",
    val description: String = "",
    val pictureType: Int = 3 // Front cover
)

data class SplitJobTarget(
    val spec: TrackSplitSpec,
    val tempOutputPath: String,
    val finalOutputPath: String? = null
)

object FlacNative {
    private const val LIB_NAME = "flaccue_native"

    @Volatile
    private var loaded = false

    init {
        ensureLoaded()
    }

    @Synchronized
    fun ensureLoaded() {
        if (loaded) return
        val hostLibDir = System.getProperty("flaccue.native.lib.dir")
        if (!hostLibDir.isNullOrBlank()) {
            val soFile = File(hostLibDir, "lib$LIB_NAME.so")
            if (soFile.exists()) {
                System.load(soFile.absolutePath)
                loaded = true
                return
            }
        }
        System.loadLibrary(LIB_NAME)
        loaded = true
    }

    @Throws(IOException::class)
    fun inspectPath(path: String): FlacMetadataNative {
        ensureLoaded()
        return nativeInspectPath(path)
    }

    @Throws(IOException::class)
    fun inspectFd(fd: Int): FlacMetadataNative {
        ensureLoaded()
        return nativeInspectFd(fd)
    }

    /**
     * Splits a FLAC file on disk in a single streaming pass.
     * Returns 0 on success, 1 if cancelled.
     */
    @Throws(IOException::class)
    fun splitPath(
        inputPath: String,
        targets: List<SplitJobTarget>,
        compressionLevel: Int,
        coverArt: CoverArt?,
        callback: NativeProgressCallback?
    ): Int {
        ensureLoaded()
        val arrays = prepareJobArrays(targets)
        return nativeSplitPath(
            inputPath = inputPath,
            tempPaths = arrays.tempPaths,
            finalPaths = arrays.finalPaths,
            startSamples = arrays.starts,
            endSamples = arrays.ends,
            compressionLevel = compressionLevel.coerceIn(0, 8),
            commentKeys = arrays.keys,
            commentValues = arrays.values,
            pictureData = coverArt?.data,
            pictureMime = coverArt?.mimeType,
            pictureDesc = coverArt?.description,
            pictureType = coverArt?.pictureType ?: 3,
            callback = callback
        )
    }

    /**
     * Splits a FLAC file from a read-only file descriptor (e.g. Android SAF ParcelFileDescriptor).
     * Returns 0 on success, 1 if cancelled.
     */
    @Throws(IOException::class)
    fun splitFd(
        inputFd: Int,
        targets: List<SplitJobTarget>,
        compressionLevel: Int,
        coverArt: CoverArt?,
        callback: NativeProgressCallback?
    ): Int {
        ensureLoaded()
        val arrays = prepareJobArrays(targets)
        return nativeSplitFd(
            inputFd = inputFd,
            tempPaths = arrays.tempPaths,
            finalPaths = arrays.finalPaths,
            startSamples = arrays.starts,
            endSamples = arrays.ends,
            compressionLevel = compressionLevel.coerceIn(0, 8),
            commentKeys = arrays.keys,
            commentValues = arrays.values,
            pictureData = coverArt?.data,
            pictureMime = coverArt?.mimeType,
            pictureDesc = coverArt?.description,
            pictureType = coverArt?.pictureType ?: 3,
            callback = callback
        )
    }

    @Throws(IOException::class)
    fun generateTestFile(
        outputPath: String,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
        totalSamples: Long,
        seed: Int = 42,
        compressionLevel: Int = 5,
        comments: Map<String, String> = emptyMap()
    ) {
        ensureLoaded()
        nativeGenerateTestFile(
            path = outputPath,
            sampleRate = sampleRate,
            channels = channels,
            bitsPerSample = bitsPerSample,
            totalSamples = totalSamples,
            seed = seed,
            compressionLevel = compressionLevel,
            commentKeys = comments.keys.toTypedArray(),
            commentValues = comments.values.toTypedArray()
        )
    }

    @Throws(IOException::class)
    fun decodeToPcm(inputPath: String, outputPcmPath: String): Long {
        ensureLoaded()
        return nativeDecodeToPcm(inputPath, outputPcmPath)
    }

    private class PreparedArrays(
        val tempPaths: Array<String>,
        val finalPaths: Array<String?>,
        val starts: LongArray,
        val ends: LongArray,
        val keys: Array<Array<String>>,
        val values: Array<Array<String>>
    )

    private fun prepareJobArrays(targets: List<SplitJobTarget>): PreparedArrays {
        val count = targets.size
        val tempPaths = Array(count) { targets[it].tempOutputPath }
        val finalPaths = Array(count) { targets[it].finalOutputPath }
        val starts = LongArray(count) { targets[it].spec.startSample }
        val ends = LongArray(count) { targets[it].spec.endSample }
        val keys = Array(count) { i ->
            targets[i].spec.metadata.toVorbisComments().keys.toTypedArray()
        }
        val values = Array(count) { i ->
            targets[i].spec.metadata.toVorbisComments().values.toTypedArray()
        }
        return PreparedArrays(tempPaths, finalPaths, starts, ends, keys, values)
    }

    private external fun nativeInspectPath(path: String): FlacMetadataNative
    private external fun nativeInspectFd(fd: Int): FlacMetadataNative

    private external fun nativeSplitPath(
        inputPath: String,
        tempPaths: Array<String>,
        finalPaths: Array<String?>,
        startSamples: LongArray,
        endSamples: LongArray,
        compressionLevel: Int,
        commentKeys: Array<Array<String>>,
        commentValues: Array<Array<String>>,
        pictureData: ByteArray?,
        pictureMime: String?,
        pictureDesc: String?,
        pictureType: Int,
        callback: NativeProgressCallback?
    ): Int

    private external fun nativeSplitFd(
        inputFd: Int,
        tempPaths: Array<String>,
        finalPaths: Array<String?>,
        startSamples: LongArray,
        endSamples: LongArray,
        compressionLevel: Int,
        commentKeys: Array<Array<String>>,
        commentValues: Array<Array<String>>,
        pictureData: ByteArray?,
        pictureMime: String?,
        pictureDesc: String?,
        pictureType: Int,
        callback: NativeProgressCallback?
    ): Int

    private external fun nativeGenerateTestFile(
        path: String,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
        totalSamples: Long,
        seed: Int,
        compressionLevel: Int,
        commentKeys: Array<String>,
        commentValues: Array<String>
    )

    private external fun nativeDecodeToPcm(inputPath: String, outputPcmPath: String): Long
}
