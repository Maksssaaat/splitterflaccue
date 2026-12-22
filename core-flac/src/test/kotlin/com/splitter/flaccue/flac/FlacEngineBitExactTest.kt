package com.splitter.flaccue.flac

import com.splitter.flaccue.cue.AudioFileInfo
import com.splitter.flaccue.cue.CueParser
import com.splitter.flaccue.cue.PregapMode
import com.splitter.flaccue.cue.SplitOptions
import com.splitter.flaccue.cue.SplitPlanner
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

class FlacEngineBitExactTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun bitExactSplit_16bit_44100Hz() {
        verifyBitExactSplit(sampleRate = 44_100, bitsPerSample = 16, channels = 2, durationSeconds = 6, compressionLevel = 5)
    }

    @Test
    fun bitExactSplit_24bit_96000Hz() {
        verifyBitExactSplit(sampleRate = 96_000, bitsPerSample = 24, channels = 2, durationSeconds = 4, compressionLevel = 5)
    }

    @Test
    fun bitExactSplit_24bit_192000Hz() {
        verifyBitExactSplit(sampleRate = 192_000, bitsPerSample = 24, channels = 2, durationSeconds = 4, compressionLevel = 3)
    }

    private fun verifyBitExactSplit(
        sampleRate: Int,
        bitsPerSample: Int,
        channels: Int,
        durationSeconds: Int,
        compressionLevel: Int
    ) {
        val dir = tempFolder.newFolder("flac_${bitsPerSample}_${sampleRate}")
        val totalSamples = sampleRate.toLong() * durationSeconds.toLong()
        val sourceFlac = File(dir, "album.flac")

        FlacNative.generateTestFile(
            outputPath = sourceFlac.absolutePath,
            sampleRate = sampleRate,
            channels = channels,
            bitsPerSample = bitsPerSample,
            totalSamples = totalSamples,
            seed = sampleRate xor bitsPerSample,
            compressionLevel = 5,
            comments = mapOf("ALBUM" to "Original Album", "ARTIST" to "Original Artist")
        )

        val inspected = FlacNative.inspectPath(sourceFlac.absolutePath)
        assertEquals(sampleRate, inspected.sampleRate)
        assertEquals(bitsPerSample, inspected.bitsPerSample)
        assertEquals(channels, inspected.channels)
        assertEquals(totalSamples, inspected.totalSamples)

        // Include HTOA (00:00:00..00:00:30), Track 1 with pregap appended, Track 2, Track 3
        val cueText = """
            REM GENRE "Jazz"
            REM DATE 2024
            REM DISCID DEADBEEF
            REM COMMENT "Bit-exact test"
            REM DISCNUMBER 1
            REM TOTALDISCS 1
            REM COMPOSER "Test Composer"
            CATALOG 0123456789012
            PERFORMER "Test Artist"
            TITLE "Test Album"
            FILE "album.wav" WAVE
              TRACK 01 AUDIO
                TITLE "Track One"
                ISRC USAAA2400001
                INDEX 00 00:00:00
                INDEX 01 00:00:30
              TRACK 02 AUDIO
                TITLE "Track Two"
                ISRC USAAA2400002
                INDEX 00 00:01:45
                INDEX 01 00:02:00
              TRACK 03 AUDIO
                TITLE "Track Three"
                ISRC USAAA2400003
                INDEX 01 00:03:15
        """.trimIndent()

        val cueResult = CueParser().parse(cueText)
        assertFalse("CUE errors: ${cueResult.issues}", cueResult.hasErrors)

        val resolvedName = SplitPlanner.resolveAudioFileName(
            cueResult.cueSheet.files[0].fileName,
            listOf(sourceFlac.name)
        )
        assertEquals("album.flac", resolvedName)

        val plan = SplitPlanner.buildPlan(
            cueSheet = cueResult.cueSheet,
            audioFilesByCueName = mapOf(
                "album.wav" to AudioFileInfo(
                    fileName = sourceFlac.name,
                    sampleRate = inspected.sampleRate,
                    totalSamples = inspected.totalSamples,
                    bitsPerSample = inspected.bitsPerSample,
                    channels = inspected.channels
                )
            ),
            options = SplitOptions(
                pregapMode = PregapMode.APPEND_TO_PREVIOUS,
                saveHtoa = true,
                compressionLevel = compressionLevel
            )
        )
        assertFalse("Plan errors: ${plan.issues}", plan.hasErrors)
        assertEquals(4, plan.tracks.size) // HTOA + 3 tracks

        // Fake minimal PNG/JPEG header bytes as cover art
        val coverBytes = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08
        )
        val cover = CoverArt(data = coverBytes, mimeType = "image/png", description = "Front Cover")

        val targets = plan.tracks.mapIndexed { idx, spec ->
            SplitJobTarget(
                spec = spec,
                tempOutputPath = File(dir, "tmp_$idx.flac.part").absolutePath,
                finalOutputPath = File(dir, "out_${"%02d".format(spec.trackNumber)}.flac").absolutePath
            )
        }

        val rc = FlacNative.splitPath(
            inputPath = sourceFlac.absolutePath,
            targets = targets,
            compressionLevel = compressionLevel,
            coverArt = cover,
            callback = null
        )
        assertEquals(0, rc)

        // Decode original FLAC to raw PCM
        val origPcm = File(dir, "orig.pcm")
        val origSamples = FlacNative.decodeToPcm(sourceFlac.absolutePath, origPcm.absolutePath)
        assertEquals(totalSamples, origSamples)

        // Decode each split track and concatenate PCM bytes
        val concatPcm = ByteArrayOutputStream()
        var concatSamples = 0L
        for (target in targets) {
            val outFile = File(target.finalOutputPath!!)
            assertTrue("Missing output file ${outFile.name}", outFile.exists())
            assertFalse("Temp file should be renamed away", File(target.tempOutputPath).exists())

            // Verify audio format unchanged & metadata + cover art preserved
            val trackMeta = FlacNative.inspectPath(outFile.absolutePath)
            assertEquals(sampleRate, trackMeta.sampleRate)
            assertEquals(bitsPerSample, trackMeta.bitsPerSample)
            assertEquals(channels, trackMeta.channels)
            assertEquals(target.spec.sampleCount, trackMeta.totalSamples)

            val comments = trackMeta.commentsMap()
            assertEquals(target.spec.metadata.title, comments["TITLE"])
            assertEquals("Test Album", comments["ALBUM"])
            assertEquals("Test Artist", comments["ARTIST"])
            assertEquals("Jazz", comments["GENRE"])
            assertEquals("2024", comments["DATE"])
            assertEquals("DEADBEEF", comments["DISCID"])
            assertEquals("0123456789012", comments["CATALOG"])
            assertEquals("Test Composer", comments["COMPOSER"])
            assertEquals("1", comments["DISCNUMBER"])
            assertEquals("1", comments["DISCTOTAL"])
            assertEquals(target.spec.metadata.trackNumber.toString(), comments["TRACKNUMBER"])
            if (target.spec.metadata.isrc.isNotBlank()) {
                assertEquals(target.spec.metadata.isrc, comments["ISRC"])
            }
            assertNotNull("Expected embedded cover art", trackMeta.pictureData)
            assertEquals("image/png", trackMeta.pictureMime)
            assertArrayEquals(coverBytes, trackMeta.pictureData)

            val trackPcm = File(dir, "${outFile.name}.pcm")
            val n = FlacNative.decodeToPcm(outFile.absolutePath, trackPcm.absolutePath)
            assertEquals(target.spec.sampleCount, n)
            concatSamples += n
            concatPcm.write(trackPcm.readBytes())
        }

        assertEquals(totalSamples, concatSamples)
        val origHash = sha256(origPcm.readBytes())
        val concatHash = sha256(concatPcm.toByteArray())
        assertEquals(
            "PCM mismatch for ${bitsPerSample}/${sampleRate}Hz",
            origHash,
            concatHash
        )
    }

    @Test(expected = IOException::class)
    fun corruptFlacThrowsIOException() {
        val dir = tempFolder.newFolder("corrupt")
        val badFile = File(dir, "bad.flac")
        badFile.writeBytes("NOT A VALID FLAC STREAM".toByteArray())
        FlacNative.inspectPath(badFile.absolutePath)
    }

    @Test
    fun cancellationStopsAndCleansTempFiles() {
        val dir = tempFolder.newFolder("cancel")
        val sourceFlac = File(dir, "big.flac")
        FlacNative.generateTestFile(
            outputPath = sourceFlac.absolutePath,
            sampleRate = 44_100,
            channels = 2,
            bitsPerSample = 16,
            totalSamples = 44_100L * 10L,
            seed = 77
        )
        val cue = CueParser().parse(
            """
            FILE "big.flac" WAVE
              TRACK 01 AUDIO
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                INDEX 01 00:05:00
            """.trimIndent()
        ).cueSheet
        val plan = SplitPlanner.buildPlan(
            cue,
            mapOf("big.flac" to AudioFileInfo("big.flac", 44_100, 44_100L * 10L))
        )
        val targets = plan.tracks.mapIndexed { i, spec ->
            SplitJobTarget(
                spec = spec,
                tempOutputPath = File(dir, "tmp_$i.part").absolutePath,
                finalOutputPath = File(dir, "final_$i.flac").absolutePath
            )
        }
        val cancelled = AtomicBoolean(false)
        val rc = FlacNative.splitPath(
            inputPath = sourceFlac.absolutePath,
            targets = targets,
            compressionLevel = 5,
            coverArt = null,
            callback = object : NativeProgressCallback {
                override fun onProgress(
                    jobIndex: Int,
                    trackCurrent: Long,
                    trackTotal: Long,
                    globalCurrent: Long,
                    globalTotal: Long
                ) {
                    cancelled.set(true)
                }

                override fun isCancelled(): Boolean = cancelled.get()
            }
        )
        assertEquals(1, rc)
        for (t in targets) {
            assertFalse("Temp file should be deleted on cancel", File(t.tempOutputPath).exists())
            assertFalse("Final file should not exist on cancel", File(t.finalOutputPath!!).exists())
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
