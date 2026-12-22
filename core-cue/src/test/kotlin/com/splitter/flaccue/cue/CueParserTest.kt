package com.splitter.flaccue.cue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

class CueParserTest {

    private val parser = CueParser()

    private val sampleFullCue = """
        REM GENRE "Progressive Rock"
        REM DATE 1973
        REM DISCID 8F0A1B02
        REM COMMENT "EAC Rip"
        REM DISCNUMBER 1
        REM TOTALDISCS 2
        REM COMPOSER "Album Composer"
        CATALOG 0094638246824
        PERFORMER "Pink Floyd"
        TITLE "The Dark Side of the Moon"
        FILE "album.wav" WAVE
          TRACK 01 AUDIO
            TITLE "Speak to Me"
            PERFORMER "Pink Floyd"
            FLAGS DCP PRE
            ISRC GBAYE0601498
            INDEX 01 00:00:00
          TRACK 02 AUDIO
            TITLE "Breathe"
            PERFORMER "Pink Floyd"
            PREGAP 00:02:00
            POSTGAP 00:01:00
            INDEX 00 01:05:30
            INDEX 01 01:07:30
    """.trimIndent()

    @Test
    fun parsesAllStandardDirectives() {
        val result = parser.parse(sampleFullCue, CueEncoding.UTF_8)
        assertFalse("Unexpected errors: ${result.issues}", result.hasErrors)

        val cue = result.cueSheet
        assertEquals("Progressive Rock", cue.genre)
        assertEquals("1973", cue.date)
        assertEquals("8F0A1B02", cue.discId)
        assertEquals("EAC Rip", cue.comment)
        assertEquals("1", cue.discNumber)
        assertEquals("2", cue.discTotal)
        assertEquals("Album Composer", cue.composer)
        assertEquals("0094638246824", cue.catalog)
        assertEquals("Pink Floyd", cue.performer)
        assertEquals("The Dark Side of the Moon", cue.title)
        assertEquals(1, cue.files.size)
        assertEquals("album.wav", cue.files[0].fileName)
        assertEquals("WAVE", cue.files[0].fileType)

        val t1 = cue.files[0].tracks[0]
        assertEquals(1, t1.number)
        assertEquals("Speak to Me", t1.title)
        assertEquals("GBAYE0601498", t1.isrc)
        assertEquals(setOf("DCP", "PRE"), t1.flags)
        assertEquals(CueTime(0, 0, 0), t1.index01)

        val t2 = cue.files[0].tracks[1]
        assertEquals(2, t2.number)
        assertEquals("Breathe", t2.title)
        assertEquals(CueTime(0, 2, 0), t2.pregap)
        assertEquals(CueTime(0, 1, 0), t2.postgap)
        assertEquals(CueTime(1, 5, 30), t2.index00)
        assertEquals(CueTime(1, 7, 30), t2.index01)
    }

    @Test
    fun detectsUtf8WithBom() {
        val text = "TITLE \"Привет мир\"\nFILE \"a.flac\" WAVE\n  TRACK 01 AUDIO\n    INDEX 01 00:00:00\n"
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val bytes = bom + text.toByteArray(StandardCharsets.UTF_8)

        val result = parser.parse(bytes, CueEncoding.AUTO)
        assertEquals(CueEncoding.UTF_8, result.cueSheet.encoding)
        assertEquals("Привет мир", result.cueSheet.title)
    }

    @Test
    fun detectsUtf16LeWithAndWithoutBom() {
        val text = "TITLE \"Кириллица\"\nFILE \"a.flac\" WAVE\n  TRACK 01 AUDIO\n    INDEX 01 00:00:00\n"
        val bom = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
        val raw = text.toByteArray(StandardCharsets.UTF_16LE)

        val withBom = parser.parse(bom + raw, CueEncoding.AUTO)
        assertEquals(CueEncoding.UTF_16_LE, withBom.cueSheet.encoding)
        assertEquals("Кириллица", withBom.cueSheet.title)

        val withoutBom = parser.parse(raw, CueEncoding.AUTO)
        assertEquals(CueEncoding.UTF_16_LE, withoutBom.cueSheet.encoding)
        assertEquals("Кириллица", withoutBom.cueSheet.title)
    }

    @Test
    fun detectsUtf16BeWithAndWithoutBom() {
        val text = "TITLE \"日本語\"\nFILE \"a.flac\" WAVE\n  TRACK 01 AUDIO\n    INDEX 01 00:00:00\n"
        val bom = byteArrayOf(0xFE.toByte(), 0xFF.toByte())
        val raw = text.toByteArray(StandardCharsets.UTF_16BE)

        val withBom = parser.parse(bom + raw, CueEncoding.AUTO)
        assertEquals(CueEncoding.UTF_16_BE, withBom.cueSheet.encoding)
        assertEquals("日本語", withBom.cueSheet.title)

        val withoutBom = parser.parse(raw, CueEncoding.AUTO)
        assertEquals(CueEncoding.UTF_16_BE, withoutBom.cueSheet.encoding)
        assertEquals("日本語", withoutBom.cueSheet.title)
    }

    @Test
    fun detectsWindows1251Cyrillic() {
        val text = """
            PERFORMER "Кино"
            TITLE "Группа крови"
            FILE "kino.flac" WAVE
              TRACK 01 AUDIO
                TITLE "Группа крови"
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "Закрой за мной дверь"
                INDEX 01 04:45:00
        """.trimIndent()
        val bytes = text.toByteArray(Charset.forName("windows-1251"))

        val result = parser.parse(bytes, CueEncoding.AUTO)
        assertEquals(CueEncoding.WINDOWS_1251, result.cueSheet.encoding)
        assertEquals("Кино", result.cueSheet.performer)
        assertEquals("Группа крови", result.cueSheet.title)
        assertEquals("Закрой за мной дверь", result.cueSheet.files[0].tracks[1].title)
    }

    @Test
    fun detectsShiftJisJapanese() {
        val text = """
            PERFORMER "宇多田ヒカル"
            TITLE "初恋"
            FILE "hatsu.flac" WAVE
              TRACK 01 AUDIO
                TITLE "あなた"
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "道"
                INDEX 01 04:36:12
        """.trimIndent()
        val bytes = text.toByteArray(Charset.forName("Shift_JIS"))

        val result = parser.parse(bytes, CueEncoding.AUTO)
        assertEquals(CueEncoding.SHIFT_JIS, result.cueSheet.encoding)
        assertEquals("宇多田ヒカル", result.cueSheet.performer)
        assertEquals("初恋", result.cueSheet.title)
        assertEquals("あなた", result.cueSheet.files[0].tracks[0].title)
    }

    @Test
    fun supportsManualEncodingOverride() {
        val text = "TITLE \"Группа крови\"\nFILE \"a.flac\" WAVE\n  TRACK 01 AUDIO\n    INDEX 01 00:00:00\n"
        val bytes = text.toByteArray(Charset.forName("windows-1251"))

        val result = parser.parse(bytes, CueEncoding.WINDOWS_1251)
        assertEquals(CueEncoding.WINDOWS_1251, result.cueSheet.encoding)
        assertEquals("Группа крови", result.cueSheet.title)
    }

    @Test
    fun parsesMultipleFileEntries() {
        val cueText = """
            TITLE "Multi File Album"
            FILE "disc1.flac" WAVE
              TRACK 01 AUDIO
                TITLE "One"
                INDEX 01 00:00:00
            FILE "disc2.flac" WAVE
              TRACK 02 AUDIO
                TITLE "Two"
                INDEX 01 00:00:00
        """.trimIndent()
        val result = parser.parse(cueText)
        assertFalse(result.hasErrors)
        assertEquals(2, result.cueSheet.files.size)
        assertEquals("disc1.flac", result.cueSheet.files[0].fileName)
        assertEquals("disc2.flac", result.cueSheet.files[1].fileName)
    }

    @Test
    fun reportsInvalidIndexTimestampsAndNonMonotonicOrder() {
        val badCue = """
            FILE "a.flac" WAVE
              TRACK 01 AUDIO
                INDEX 01 00:60:00
              TRACK 02 AUDIO
                INDEX 01 00:10:75
              TRACK 03 AUDIO
                INDEX 00 02:00:00
                INDEX 01 01:50:00
              TRACK 04 AUDIO
                TITLE "No Index"
        """.trimIndent()
        val result = parser.parse(badCue)
        assertTrue(result.hasErrors)
        val codes = result.issues.map { it.code }.toSet()
        assertTrue(codes.contains("INVALID_INDEX_TIME"))
        assertTrue(codes.contains("NON_MONOTONIC_INDEX"))
        assertTrue(codes.contains("MISSING_INDEX_01"))
    }

    @Test
    fun buildsCueSheetFromEmbeddedCuesheet() {
        val embedded = CueParser.fromEmbeddedCuesheet(
            audioFileName = "album.flac",
            sampleRate = 44100,
            tracks = listOf(
                EmbeddedCueTrackData(
                    trackNumber = 1,
                    offsetSamples = 0L,
                    isAudio = true,
                    isrc = "USABC1234567",
                    indexOffsets = listOf(1 to 0L)
                ),
                EmbeddedCueTrackData(
                    trackNumber = 2,
                    offsetSamples = 44100L * 60L,
                    isAudio = true,
                    isrc = "USABC1234568",
                    indexOffsets = listOf(0 to 0L, 1 to 44100L * 2L)
                )
            ),
            mediaCatalogNumber = "1234567890123",
            vorbisComments = mapOf("ALBUM" to "Embedded Album", "ARTIST" to "Artist")
        )
        assertTrue(embedded.isEmbedded)
        assertEquals("Embedded Album", embedded.title)
        assertEquals("1234567890123", embedded.catalog)
        assertEquals(2, embedded.allTracks.size)
        assertNotNull(embedded.allTracks[1].index00)
        assertEquals(CueTime(1, 2, 0), embedded.allTracks[1].index01)
    }
}
