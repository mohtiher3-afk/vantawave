package com.example.transcription

/**
 * Guards lyric state against track switches (stage 1.2).
 *
 * Every load is issued a token for a specific track. When the track changes,
 * outstanding tokens are invalidated, so a slow load for the previous song
 * can never publish its lyrics over the current song — in the editor, the
 * visualizer, or an export.
 */
class LyricsSession {
    var currentTrackId: String? = null
        private set

    private var generation: Long = 0L

    /** Switch the session to [trackId]; returns true if the track changed. */
    fun switchTo(trackId: String?): Boolean {
        if (currentTrackId == trackId) return false
        currentTrackId = trackId
        generation++
        return true
    }

    /** Token for a load starting now for [trackId]. */
    fun beginLoad(trackId: String): LoadToken = LoadToken(trackId, generation)

    /** True only if [token] still belongs to the current track/session. */
    fun accepts(token: LoadToken): Boolean =
        token.trackId == currentTrackId && token.generation == generation

    data class LoadToken(val trackId: String, val generation: Long)
}
