package com.example.transcription

import com.example.alignment.WordLevelSynchronizer
import java.util.UUID

/**
 * Starter template lyrics — placeholder lines the user edits into real lyrics.
 *
 * This is NOT transcription and NOT AI generation: the same template text is
 * produced for every song, timing is spread proportionally across the track
 * (estimated), segments carry [LyricsSource.TEMPLATE] provenance, and no
 * confidence is attached. The UI labels it as a template wherever offered.
 */
object TemplateLyrics {

    fun templateText(song: String, artist: String, language: String): String {
        val safeSong = song.ifBlank { "Untitled" }
        val safeArtist = artist.ifBlank { "Unknown Artist" }
        return if (language == "Arabic") {
            """
            (قالب بداية — عدّل هذه السطور)
            هذه كلمات قالب لأغنية $safeSong للفنان $safeArtist
            اكتب السطر الأول من الأغنية هنا
            اكتب السطر الثاني هنا
            اكتب مقطع الكورس هنا
            عدّل التوقيت من محرر الكلمات
            (نهاية القالب)
            """.trimIndent()
        } else {
            """
            (Starter template — edit these lines)
            Template lyrics for $safeSong by $safeArtist
            Write the first line of the song here
            Write the second line here
            Write the chorus here
            Adjust timing in the lyrics editor
            (End of template)
            """.trimIndent()
        }
    }

    /**
     * Spread template lines evenly across [durationMs]. Returns an empty list
     * for blank text or non-positive duration — nothing is invented for a
     * track whose length is unknown.
     */
    fun createSegments(text: String, trackId: String, durationMs: Long): List<LyricsSegment> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty() || durationMs <= 0L) return emptyList()

        // At most one segment per millisecond so spans never collapse/invert.
        val usable = if (durationMs < lines.size) lines.take(durationMs.toInt()) else lines
        val segments = usable.mapIndexed { index, line ->
            val start = durationMs * index / usable.size
            val end = if (index == usable.lastIndex) durationMs
                      else durationMs * (index + 1) / usable.size
            LyricsSegment(
                id = "seg_${trackId}_${UUID.randomUUID()}",
                trackId = trackId,
                lineIndex = index,
                startTimeMs = start,
                endTimeMs = end,
                text = line,
                words = WordLevelSynchronizer.synchronizeWords(line, start, end),
                isRtl = LanguageDetector.isRtl(line),
                confidence = null,
                source = LyricsSource.TEMPLATE,
                timingEstimated = true
            )
        }
        return WordLevelSynchronizer.normalizeSegments(segments, durationMs)
    }
}
