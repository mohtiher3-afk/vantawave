package com.example.ai

import com.example.data.AudioTrack
import com.example.transcription.LyricsSegment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Input a future real transcription engine would consume. */
sealed class AudioInputSource {
    data class TrackSource(val track: AudioTrack) : AudioInputSource()

    class PcmSource(
        val samples: FloatArray,
        val sampleRateHz: Int
    ) : AudioInputSource()
}

sealed class TranscriptionStep {
    data class Progress(
        val stage: String,
        val percentage: Int,
        val isRunning: Boolean = true
    ) : TranscriptionStep()

    data class Complete(val segments: List<LyricsSegment>) : TranscriptionStep()

    data class Failure(val errorMessage: String) : TranscriptionStep()
}

data class TranscriptionProgress(
    val stage: String = "",
    val percentage: Int = 0,
    val isRunning: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Transcription contract for a future real on-device ASR implementation.
 *
 * Stage 1 ships only [UnavailableTranscriptionEngine]: it fails honestly and
 * never emits lyric segments. Silence, instrumentals, and real songs all get
 * the same truthful answer until a real engine exists — nothing is invented
 * and nothing is persisted.
 */
interface TranscriptionEngine {
    fun transcribe(source: AudioInputSource): Flow<TranscriptionStep>
}

class UnavailableTranscriptionEngine(
    private val modelManager: ModelManager? = null
) : TranscriptionEngine {

    override fun transcribe(source: AudioInputSource): Flow<TranscriptionStep> = flow {
        val status = modelManager?.verifyModelStatus()
        val reason = status?.statusMessage
            ?: "On-device transcription is not available in this build."
        emit(TranscriptionStep.Failure(reason))
    }
}
