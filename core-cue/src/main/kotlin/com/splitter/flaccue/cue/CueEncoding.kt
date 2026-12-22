package com.splitter.flaccue.cue

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

enum class CueEncoding(val charsetName: String, val displayName: String) {
    AUTO("AUTO", "Auto"),
    UTF_8("UTF-8", "UTF-8"),
    UTF_16_LE("UTF-16LE", "UTF-16 LE"),
    UTF_16_BE("UTF-16BE", "UTF-16 BE"),
    WINDOWS_1251("windows-1251", "Windows-1251"),
    SHIFT_JIS("Shift_JIS", "Shift-JIS");

    fun toCharset(): Charset = when (this) {
        AUTO -> StandardCharsets.UTF_8
        UTF_8 -> StandardCharsets.UTF_8
        UTF_16_LE -> StandardCharsets.UTF_16LE
        UTF_16_BE -> StandardCharsets.UTF_16BE
        WINDOWS_1251 -> Charset.forName("windows-1251")
        SHIFT_JIS -> Charset.forName("Shift_JIS")
    }
}

data class DecodedCueText(
    val text: String,
    val detectedEncoding: CueEncoding
)

object CueEncodingDetector {

    fun decode(bytes: ByteArray, requested: CueEncoding = CueEncoding.AUTO): DecodedCueText {
        val encoding = if (requested == CueEncoding.AUTO) detect(bytes) else requested
        val offset = bomLength(bytes, encoding)
        val charset = encoding.toCharset()
        val decoded = String(bytes, offset, bytes.size - offset, charset)
        // Strip leading BOM char if present after decoding with user-selected charset
        val cleaned = decoded.removePrefix("\uFEFF")
        return DecodedCueText(text = cleaned, detectedEncoding = encoding)
    }

    fun detect(bytes: ByteArray): CueEncoding {
        if (bytes.isEmpty()) return CueEncoding.UTF_8

        // 1. Check BOM
        if (bytes.size >= 3 &&
            (bytes[0].toInt() and 0xFF) == 0xEF &&
            (bytes[1].toInt() and 0xFF) == 0xBB &&
            (bytes[2].toInt() and 0xFF) == 0xBF
        ) {
            return CueEncoding.UTF_8
        }
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) return CueEncoding.UTF_16_LE
            if (b0 == 0xFE && b1 == 0xFF) return CueEncoding.UTF_16_BE
        }

        // 2. Heuristic for UTF-16 without BOM (ASCII-heavy CUE keywords produce alternating 0x00 bytes)
        detectUtf16WithoutBom(bytes)?.let { return it }

        // 3. Strict UTF-8 check
        if (isValidUtf8(bytes)) {
            return CueEncoding.UTF_8
        }

        // 4. Score Shift-JIS vs Windows-1251 on non-ASCII bytes
        val sjisScore = scoreShiftJis(bytes)
        val win1251Score = scoreWindows1251(bytes)

        return if (sjisScore > win1251Score) {
            CueEncoding.SHIFT_JIS
        } else {
            CueEncoding.WINDOWS_1251
        }
    }

    private fun bomLength(bytes: ByteArray, encoding: CueEncoding): Int {
        if (encoding == CueEncoding.UTF_8 && bytes.size >= 3 &&
            (bytes[0].toInt() and 0xFF) == 0xEF &&
            (bytes[1].toInt() and 0xFF) == 0xBB &&
            (bytes[2].toInt() and 0xFF) == 0xBF
        ) {
            return 3
        }
        if (encoding == CueEncoding.UTF_16_LE && bytes.size >= 2 &&
            (bytes[0].toInt() and 0xFF) == 0xFF &&
            (bytes[1].toInt() and 0xFF) == 0xFE
        ) {
            return 2
        }
        if (encoding == CueEncoding.UTF_16_BE && bytes.size >= 2 &&
            (bytes[0].toInt() and 0xFF) == 0xFE &&
            (bytes[1].toInt() and 0xFF) == 0xFF
        ) {
            return 2
        }
        return 0
    }

    private fun detectUtf16WithoutBom(bytes: ByteArray): CueEncoding? {
        if (bytes.size < 4) return null
        val sampleSize = minOf(bytes.size, 1024)
        var evenZeros = 0
        var oddZeros = 0
        val pairs = sampleSize / 2
        for (i in 0 until pairs * 2 step 2) {
            if (bytes[i] == 0.toByte()) evenZeros++
            if (bytes[i + 1] == 0.toByte()) oddZeros++
        }
        val evenRatio = evenZeros.toDouble() / pairs
        val oddRatio = oddZeros.toDouble() / pairs
        return when {
            oddRatio > 0.3 && evenRatio < 0.05 -> CueEncoding.UTF_16_LE
            evenRatio > 0.3 && oddRatio < 0.05 -> CueEncoding.UTF_16_BE
            else -> null
        }
    }

    private fun isValidUtf8(bytes: ByteArray): Boolean {
        val decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes))
            true
        } catch (_: CharacterCodingException) {
            false
        }
    }

    private fun scoreShiftJis(bytes: ByteArray): Int {
        var i = 0
        var validDoubleByte = 0
        var invalidSequences = 0
        var halfWidthKatakana = 0
        var nonAscii = 0

        while (i < bytes.size) {
            val b = bytes[i].toInt() and 0xFF
            if (b < 0x80) {
                i++
                continue
            }
            nonAscii++
            when {
                b in 0xA1..0xDF -> {
                    // Half-width katakana; in Win1251 this overlaps lowercase/uppercase Cyrillic!
                    halfWidthKatakana++
                    i++
                }
                (b in 0x81..0x9F) || (b in 0xE0..0xFC) -> {
                    if (i + 1 < bytes.size) {
                        val b2 = bytes[i + 1].toInt() and 0xFF
                        if ((b2 in 0x40..0x7E) || (b2 in 0x80..0xFC)) {
                            validDoubleByte++
                            i += 2
                        } else {
                            invalidSequences++
                            i++
                        }
                    } else {
                        invalidSequences++
                        i++
                    }
                }
                else -> {
                    invalidSequences++
                    i++
                }
            }
        }
        if (nonAscii == 0) return 0
        // Double-byte Shift-JIS sequences are strong positive evidence if there are few invalid ones.
        // Also heavily penalize invalid sequences (common in Windows-1251 where Cyrillic bytes 0xC0..0xDF
        // appear followed by spaces/ASCII 0x20..0x3F).
        if (validDoubleByte == 0 && halfWidthKatakana > 0) {
            return -10
        }
        return validDoubleByte * 4 - invalidSequences * 6
    }

    private fun scoreWindows1251(bytes: ByteArray): Int {
        var cyrillicLetters = 0
        var cyrillicExtended = 0
        var badControl = 0
        var nonAscii = 0
        var prevCyrillic = false
        var cyrillicPairs = 0

        for (raw in bytes) {
            val b = raw.toInt() and 0xFF
            if (b < 0x80) {
                prevCyrillic = false
                continue
            }
            nonAscii++
            val isCyrillic = (b in 0xC0..0xFF) || b == 0xA8 || b == 0xB8
            if (isCyrillic) {
                cyrillicLetters++
                if (prevCyrillic) cyrillicPairs++
                prevCyrillic = true
            } else if (b in 0x80..0xBF && b != 0xA8 && b != 0xB8 && b != 0xAB && b != 0xBB && b != 0x96 && b != 0x97 && b != 0x85) {
                cyrillicExtended++
                prevCyrillic = false
            } else {
                prevCyrillic = false
            }
            if (b == 0x98) badControl++
        }
        if (nonAscii == 0) return 0
        return cyrillicLetters * 2 + cyrillicPairs * 3 - cyrillicExtended * 2 - badControl * 5
    }
}
