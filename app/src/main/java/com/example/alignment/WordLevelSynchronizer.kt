package com.example.alignment

import com.example.transcription.LanguageDetector
import com.example.transcription.LyricsSegment
import com.example.transcription.LyricsSource
import com.example.transcription.WordTimestamp

/**
 * Proportional word timing for manually entered or template lyrics.
 *
 * This is estimation, not measurement: words are spread across a segment by
 * relative length. It makes no claim about where a word was actually sung,
 * produces no confidence values, and marks segments as estimated timing.
 *
 * Invariants guaranteed for every result:
 * - words are sorted, non-overlapping, and inside their segment;
 * - segments are sorted, non-overlapping, and inside the track duration;
 * - zero/short durations never throw and never invent time beyond the track.
 */
object WordLevelSynchronizer {

    fun synchronizeWords(
        rawText: String,
        startTimeMs: Long,
        endTimeMs: Long
    ): List<WordTimestamp> {
        val words = rawText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty() || endTimeMs <= startTimeMs) return emptyList()

        val weights = words.map { computeWordWeight(it) }
        val totalWeight = weights.sum().coerceAtLeast(1.0)
        val span = endTimeMs - startTimeMs

        val result = ArrayList<WordTimestamp>(words.size)
        var cumulative = 0.0
        for (i in words.indices) {
            val wordStart = startTimeMs + (span * (cumulative / totalWeight)).toLong()
            cumulative += weights[i]
            val wordEnd = if (i == words.lastIndex) {
                endTimeMs
            } else {
                startTimeMs + (span * (cumulative / totalWeight)).toLong()
            }
            // Boundaries are monotonic by construction; clamp defensively so a
            // word can never escape the segment or overlap its neighbour.
            val safeStart = wordStart.coerceIn(startTimeMs, endTimeMs)
            val safeEnd = wordEnd.coerceIn(safeStart, endTimeMs)
            result.add(WordTimestamp(word = words[i], startTimeMs = safeStart, endTimeMs = safeEnd))
        }
        return result
    }

    private fun computeWordWeight(word: String): Double {
        val clean = word.filter { it.isLetterOrDigit() }
        if (clean.isEmpty()) return 1.0
        return if (LanguageDetector.isRtl(word)) {
            clean.length * 1.3
        } else {
            val vowels = clean.count { it.lowercaseChar() in "aeiouy" }
            clean.length * 1.0 + vowels * 0.4
        }
    }

    /**
     * Move a segment by [deltaMs], preserving its length and clamping safely
     * at both track ends. Never throws, including for zero/short durations.
     */
    fun nudgeSegment(segment: LyricsSegment, deltaMs: Long, trackDurationMs: Long): LyricsSegment {
        if (trackDurationMs <= 0L) return segment
        val length = (segment.endTimeMs - segment.startTimeMs).coerceIn(0L, trackDurationMs)
        val maxStart = trackDurationMs - length
        val newStart = (segment.startTimeMs + deltaMs).coerceIn(0L, maxStart)
        val newEnd = newStart + length
        val shift = newStart - segment.startTimeMs
        val updatedWords = segment.words.map { w ->
            val ws = (w.startTimeMs + shift).coerceIn(newStart, newEnd)
            val we = (w.endTimeMs + shift).coerceIn(ws, newEnd)
            w.copy(startTimeMs = ws, endTimeMs = we)
        }
        return segment.copy(
            startTimeMs = newStart,
            endTimeMs = newEnd,
            words = updatedWords,
            source = LyricsSource.USER_EDITED
        )
    }

    /** Re-spread word timing after the user edits a line's text. */
    fun resyncWithNewText(segment: LyricsSegment, newText: String): LyricsSegment {
        return segment.copy(
            text = newText,
            isRtl = LanguageDetector.isRtl(newText),
            words = synchronizeWords(newText, segment.startTimeMs, segment.endTimeMs),
            confidence = null,
            source = LyricsSource.USER_EDITED,
            timingEstimated = true
        )
    }

    /**
     * Enforce the alignment invariants on a segment list: clamp inside the
     * track, sort, trim overlaps, drop empty spans, reindex, and keep words
     * inside their (possibly trimmed) segment.
     */
    fun normalizeSegments(segments: List<LyricsSegment>, trackDurationMs: Long): List<LyricsSegment> {
        if (segments.isEmpty()) return emptyList()
        val duration = trackDurationMs.coerceAtLeast(0L)
        val clamped = segments.mapNotNull { seg ->
            if (duration == 0L) return@mapNotNull null
            val start = seg.startTimeMs.coerceIn(0L, duration)
            val end = seg.endTimeMs.coerceIn(start, duration)
            if (end <= start) null else seg.copy(startTimeMs = start, endTimeMs = end)
        }.sortedWith(compareBy({ it.startTimeMs }, { it.endTimeMs }))

        val result = mutableListOf<LyricsSegment>()
        for (seg in clamped) {
            val prevEnd = result.lastOrNull()?.endTimeMs ?: 0L
            val start = maxOf(seg.startTimeMs, prevEnd)
            if (seg.endTimeMs <= start) continue // fully overlapped by previous
            val words = seg.words.mapNotNull { w ->
                val ws = w.startTimeMs.coerceIn(start, seg.endTimeMs)
                val we = w.endTimeMs.coerceIn(ws, seg.endTimeMs)
                if (we < ws) null else w.copy(startTimeMs = ws, endTimeMs = we)
            }.sortedBy { it.startTimeMs }
            result.add(seg.copy(startTimeMs = start, words = words))
        }
        return result.mapIndexed { idx, seg -> seg.copy(lineIndex = idx) }
    }
}
