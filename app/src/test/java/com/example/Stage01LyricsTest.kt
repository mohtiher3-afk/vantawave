package com.example

import com.example.alignment.WordLevelSynchronizer
import com.example.transcription.LyricsSegment
import com.example.transcription.LyricsSession
import com.example.transcription.LyricsSource
import com.example.transcription.TemplateLyrics
import com.example.transcription.WordTimestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Stage 1.1/1.2: template honesty, identity, alignment invariants. */
class Stage01LyricsTest {

    private fun segment(
        id: String = "seg_1",
        trackId: String = "track_1",
        start: Long = 2000L,
        end: Long = 5000L,
        text: String = "Test Phrase"
    ) = LyricsSegment(
        id = id, trackId = trackId, lineIndex = 0,
        startTimeMs = start, endTimeMs = end, text = text,
        words = WordLevelSynchronizer.synchronizeWords(text, start, end)
    )

    @Test
    fun templateSegments_areLabelledEstimatedAndHaveNoConfidence() {
        val segments = TemplateLyrics.createSegments(
            TemplateLyrics.templateText("Song", "Artist", "English"), "track_1", 180_000L
        )
        assertTrue(segments.isNotEmpty())
        segments.forEach { seg ->
            assertEquals(LyricsSource.TEMPLATE, seg.source)
            assertTrue(seg.timingEstimated)
            assertNull(seg.confidence)
            seg.words.forEach { assertNull(it.confidence) }
            assertEquals("track_1", seg.trackId)
        }
        assertEquals(0L, segments.first().startTimeMs)
        assertEquals(180_000L, segments.last().endTimeMs)
    }

    @Test
    fun template_blankOrZeroDuration_inventsNothing() {
        assertTrue(TemplateLyrics.createSegments("", "t", 60_000L).isEmpty())
        assertTrue(TemplateLyrics.createSegments("line one\nline two", "t", 0L).isEmpty())
        assertTrue(TemplateLyrics.createSegments("line one", "t", -5L).isEmpty())
    }

    @Test
    fun sameTitleTracks_getDistinctSegmentIds() {
        val text = TemplateLyrics.templateText("Same Title", "Artist", "English")
        val a = TemplateLyrics.createSegments(text, "track_a", 120_000L)
        val b = TemplateLyrics.createSegments(text, "track_b", 120_000L)
        val idsA = a.map { it.id }.toSet()
        val idsB = b.map { it.id }.toSet()
        assertTrue(idsA.intersect(idsB).isEmpty())
        assertTrue(a.all { it.trackId == "track_a" })
        assertTrue(b.all { it.trackId == "track_b" })
        // Repeated generation for the same track also never reuses ids.
        val again = TemplateLyrics.createSegments(text, "track_a", 120_000L)
        assertTrue(idsA.intersect(again.map { it.id }.toSet()).isEmpty())
    }

    @Test
    fun trackSwitchMidLoad_rejectsStaleResult() {
        val session = LyricsSession()
        session.switchTo("track_a")
        val loadA = session.beginLoad("track_a")
        assertTrue(session.accepts(loadA))
        // User skips to another track before A's lyrics arrive.
        session.switchTo("track_b")
        assertFalse(session.accepts(loadA))
        val loadB = session.beginLoad("track_b")
        assertTrue(session.accepts(loadB))
        // Switching back does not resurrect the stale token.
        session.switchTo("track_a")
        assertFalse(session.accepts(loadA))
        assertFalse(session.accepts(loadB))
    }

    @Test
    fun nudge_clampsAtBothEndsAndPreservesLength() {
        val seg = segment(start = 58_000L, end = 60_000L)
        val nudged = WordLevelSynchronizer.nudgeSegment(seg, 5_000L, 60_000L)
        assertEquals(58_000L, nudged.startTimeMs)
        assertEquals(60_000L, nudged.endTimeMs)

        val early = segment(start = 0L, end = 2_000L)
        val nudgedEarly = WordLevelSynchronizer.nudgeSegment(early, -5_000L, 60_000L)
        assertEquals(0L, nudgedEarly.startTimeMs)
        assertEquals(2_000L, nudgedEarly.endTimeMs)
        nudgedEarly.words.forEach {
            assertTrue(it.startTimeMs >= 0L && it.endTimeMs <= 2_000L)
        }
        assertEquals(LyricsSource.USER_EDITED, nudgedEarly.source)
    }

    @Test
    fun nudge_shortAndZeroDurations_neverThrow() {
        val seg = segment(start = 0L, end = 100L)
        val zero = WordLevelSynchronizer.nudgeSegment(seg, 250L, 0L)
        assertEquals(seg.startTimeMs, zero.startTimeMs)
        val tiny = WordLevelSynchronizer.nudgeSegment(seg, 250L, 50L)
        assertTrue(tiny.startTimeMs >= 0L && tiny.endTimeMs <= 50L)
        assertTrue(tiny.endTimeMs >= tiny.startTimeMs)
    }

    @Test
    fun synchronizeWords_staysInsideSegmentSortedNonOverlapping() {
        val words = WordLevelSynchronizer.synchronizeWords(
            "one two three four five six seven", 1_000L, 1_300L
        )
        assertEquals(7, words.size)
        words.forEach {
            assertTrue(it.startTimeMs >= 1_000L)
            assertTrue(it.endTimeMs <= 1_300L)
            assertTrue(it.endTimeMs >= it.startTimeMs)
            assertNull(it.confidence)
        }
        for (i in 0 until words.size - 1) {
            assertTrue(words[i].endTimeMs <= words[i + 1].startTimeMs)
        }
        assertEquals(1_300L, words.last().endTimeMs)
    }

    @Test
    fun synchronizeWords_zeroOrInvertedSpan_returnsEmpty() {
        assertTrue(WordLevelSynchronizer.synchronizeWords("hello world", 5_000L, 5_000L).isEmpty())
        assertTrue(WordLevelSynchronizer.synchronizeWords("hello world", 5_000L, 4_000L).isEmpty())
        assertTrue(WordLevelSynchronizer.synchronizeWords("   ", 0L, 5_000L).isEmpty())
    }

    @Test
    fun normalize_clampsSortsAndTrimsOverlaps() {
        val a = segment(id = "a", start = 0L, end = 4_000L)
        val b = segment(id = "b", start = 3_000L, end = 6_000L)
        val c = segment(id = "c", start = 90_000L, end = 120_000L)
        val normalized = WordLevelSynchronizer.normalizeSegments(listOf(b, c, a), 60_000L)
        assertEquals(listOf("a", "b"), normalized.map { it.id })
        assertEquals(4_000L, normalized[1].startTimeMs)
        normalized.forEachIndexed { idx, seg ->
            assertEquals(idx, seg.lineIndex)
            assertTrue(seg.startTimeMs >= 0L && seg.endTimeMs <= 60_000L)
            seg.words.forEach {
                assertTrue(it.startTimeMs >= seg.startTimeMs && it.endTimeMs <= seg.endTimeMs)
            }
        }
        assertTrue(WordLevelSynchronizer.normalizeSegments(listOf(a), 0L).isEmpty())
    }

    @Test
    fun resync_marksUserEditedEstimatedNoConfidence() {
        val edited = WordLevelSynchronizer.resyncWithNewText(segment(), "Brand new line")
        assertEquals(LyricsSource.USER_EDITED, edited.source)
        assertTrue(edited.timingEstimated)
        assertNull(edited.confidence)
        assertEquals("Brand new line", edited.text)
    }

    @Test
    fun wordTimestamp_defaultConfidenceIsNull() {
        assertNull(WordTimestamp("word", 0L, 100L).confidence)
        assertNull(segment().confidence)
        assertEquals(LyricsSource.UNKNOWN, segment().source)
    }
}
