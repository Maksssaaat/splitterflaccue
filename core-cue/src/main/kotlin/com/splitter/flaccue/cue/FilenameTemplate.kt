package com.splitter.flaccue.cue

import java.util.Locale

object FilenameTemplate {
    const val DEFAULT_TEMPLATE = "{track:02} - {title}.flac"
    private const val MAX_BASE_NAME_LENGTH = 180

    private val ILLEGAL_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F\u007F]""")
    private val MULTI_SPACE = Regex("""\s{2,}""")
    private val RESERVED_WINDOWS_NAMES = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    )

    fun format(template: String, metadata: TrackMetadata): String {
        val rawTemplate = template.ifBlank { DEFAULT_TEMPLATE }
        val substituted = rawTemplate
            .replace(Regex("""\{track:0(\d+)\}""")) { match ->
                val width = match.groupValues[1].toIntOrNull()?.coerceIn(1, 4) ?: 2
                "%0${width}d".format(metadata.trackNumber)
            }
            .replace("{track}", metadata.trackNumber.toString())
            .replace("{title}", metadata.title.ifBlank { "Track %02d".format(metadata.trackNumber) })
            .replace("{artist}", metadata.artist)
            .replace("{album}", metadata.album)
            .replace("{albumartist}", metadata.albumArtist.ifBlank { metadata.artist })
            .replace("{date}", metadata.date)
            .replace("{genre}", metadata.genre)
            .replace("{disc}", metadata.discNumber)

        val withExtension = if (substituted.endsWith(".flac", ignoreCase = true)) {
            substituted
        } else {
            "$substituted.flac"
        }

        val ext = withExtension.substringAfterLast('.')
        val stem = withExtension.substringBeforeLast('.')
        val sanitizedStem = sanitizeSegment(stem)
        return "$sanitizedStem.$ext"
    }

    fun sanitizeSegment(raw: String): String {
        var cleaned = ILLEGAL_CHARS.replace(raw, "_")
            .replace(MULTI_SPACE, " ")
            .trim()
            .trimEnd('.', ' ')

        if (cleaned.isEmpty()) {
            cleaned = "track"
        }

        if (cleaned.length > MAX_BASE_NAME_LENGTH) {
            cleaned = cleaned.substring(0, MAX_BASE_NAME_LENGTH).trimEnd('.', ' ')
        }

        if (cleaned.uppercase(Locale.ROOT) in RESERVED_WINDOWS_NAMES) {
            cleaned = "_$cleaned"
        }

        return cleaned
    }

    /**
     * Resolves filename collisions against an existing set of names (case-insensitive).
     * E.g. `"01 - Song.flac"` -> `"01 - Song (1).flac"`.
     */
    fun resolveConflict(desiredName: String, existingNamesLower: Set<String>): String {
        if (desiredName.lowercase(Locale.ROOT) !in existingNamesLower) {
            return desiredName
        }
        val dot = desiredName.lastIndexOf('.')
        val stem = if (dot > 0) desiredName.substring(0, dot) else desiredName
        val ext = if (dot > 0) desiredName.substring(dot) else ""

        var counter = 1
        while (true) {
            val candidate = "$stem ($counter)$ext"
            if (candidate.lowercase(Locale.ROOT) !in existingNamesLower) {
                return candidate
            }
            counter++
        }
    }
}
