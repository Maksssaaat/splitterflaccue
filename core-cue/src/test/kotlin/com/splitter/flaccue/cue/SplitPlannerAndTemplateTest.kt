package com.splitter.flaccue.cue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitPlannerAndTemplateTest {

    @Test
    fun sampleCalculationUsesLongWithoutOverflowAt192kHz() {
        // 80 minutes at 192 kHz = 921,600,000 samples (totalFrames * sampleRate = 69,120,000,000 > Int.MAX_VALUE)
        val time = CueTime(80, 0, 0)
        val sample = time.toSampleIndex(192_000)
        assertEquals(921_600_000L, sample)

        // Exact CD frame math at 44.1 kHz: 1 frame = 588 samples
        assertEquals(588L, CueTime(0, 0, 1).toSampleIndex(44_100))
        // Exact at 96 kHz: 1 frame = 1280 samples
        assertEquals(1280L, CueTime(0, 0, 1).toSampleIndex(96_000))
    }

    @Test
    fun resolvesWavToSiblingFlac() {
        val resolved = SplitPlanner.resolveAudioFileName(
            cueFileName = "C:\\Rips\\My Album.wav",
            availableFiles = listOf("My Album.flac", "cover.jpg", "My Album.cue")
        )
        assertEquals("My Album.flac", resolved)

        val preferFlacWhenBothExist = SplitPlanner.resolveAudioFileName(
            cueFileName = "My Album.wav",
            availableFiles = listOf("My Album.wav", "My Album.flac")
        )
        assertEquals("My Album.flac", preferFlacWhenBothExist)

        val missing = SplitPlanner.resolveAudioFileName(
            cueFileName = "missing.wav",
            availableFiles = listOf("other.flac")
        )
        assertNull(missing)
    }

    @Test
    fun handlesHtoaAndPregapModes() {
        val cue = CueParser().parse(
            """
            TITLE "Test Album"
            PERFORMER "Test Artist"
            FILE "test.flac" WAVE
              TRACK 01 AUDIO
                TITLE "First"
                INDEX 00 00:00:00
                INDEX 01 00:05:00
              TRACK 02 AUDIO
                TITLE "Second"
                INDEX 00 01:00:00
                INDEX 01 01:02:00
            """.trimIndent()
        ).cueSheet

        val audio = mapOf(
            "test.flac" to AudioFileInfo("test.flac", sampleRate = 44100, totalSamples = 44100L * 120L)
        )

        // Default: APPEND_TO_PREVIOUS + saveHtoa = true
        val appendPlan = SplitPlanner.buildPlan(cue, audio, SplitOptions(PregapMode.APPEND_TO_PREVIOUS, saveHtoa = true))
        assertFalse(appendPlan.hasErrors)
        assertEquals(3, appendPlan.tracks.size)
        assertTrue(appendPlan.tracks[0].isHtoa)
        assertEquals(0, appendPlan.tracks[0].trackNumber)
        assertEquals(0L, appendPlan.tracks[0].startSample)
        assertEquals(44100L * 5L, appendPlan.tracks[0].endSample)
        // Track 1 gets track 2's pregap (ends at track 2's INDEX 01 = 62s)
        assertEquals(44100L * 5L, appendPlan.tracks[1].startSample)
        assertEquals(44100L * 62L, appendPlan.tracks[1].endSample)
        assertEquals(44100L * 62L, appendPlan.tracks[2].startSample)
        assertEquals(44100L * 120L, appendPlan.tracks[2].endSample)

        // PREPEND_TO_NEXT + saveHtoa = false
        val prependPlan = SplitPlanner.buildPlan(cue, audio, SplitOptions(PregapMode.PREPEND_TO_NEXT, saveHtoa = false))
        assertFalse(prependPlan.hasErrors)
        assertEquals(2, prependPlan.tracks.size)
        assertEquals(0L, prependPlan.tracks[0].startSample)
        assertEquals(44100L * 60L, prependPlan.tracks[0].endSample)
        assertEquals(44100L * 60L, prependPlan.tracks[1].startSample)
        assertEquals(44100L * 120L, prependPlan.tracks[1].endSample)

        // SKIP pregap
        val skipPlan = SplitPlanner.buildPlan(cue, audio, SplitOptions(PregapMode.SKIP, saveHtoa = false))
        assertEquals(44100L * 5L, skipPlan.tracks[0].startSample)
        assertEquals(44100L * 60L, skipPlan.tracks[0].endSample)
        assertEquals(44100L * 62L, skipPlan.tracks[1].startSample)
        assertEquals(44100L * 120L, skipPlan.tracks[1].endSample)
    }

    @Test
    fun formatsAndSanitizesFilenamesAndResolvesConflicts() {
        val meta = TrackMetadata(
            trackNumber = 3,
            title = "AC/DC: Back? *Live*...",
            artist = "Artist"
        )
        val formatted = FilenameTemplate.format("{track:02} - {title}.flac", meta)
        assertEquals("03 - AC_DC_ Back_ _Live_.flac", formatted)

        val conflict = FilenameTemplate.resolveConflict(
            "01 - Song.flac",
            setOf("01 - song.flac", "01 - song (1).flac")
        )
        assertEquals("01 - Song (2).flac", conflict)
    }

    @Test
    fun reportsOutOfRangeIndexError() {
        val cue = CueParser().parse(
            """
            FILE "short.flac" WAVE
              TRACK 01 AUDIO
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                INDEX 01 05:00:00
            """.trimIndent()
        ).cueSheet
        val audio = mapOf(
            "short.flac" to AudioFileInfo("short.flac", sampleRate = 44100, totalSamples = 44100L * 30L)
        )
        val plan = SplitPlanner.buildPlan(cue, audio)
        assertTrue(plan.hasErrors)
        assertTrue(plan.issues.any { it.code == "INDEX_OUT_OF_RANGE" })
    }
}
