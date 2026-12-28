package com.example.ai

import com.example.data.AudioTrack
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Honest-behaviour tests (stage 1.1). These replace the previous tests that
 * asserted a dummy model file was a valid installed model and that a sine
 * tone produced lyrics — behaviour that fabricated user data.
 */
class TranscriptionEngineTest {

    private fun tempDir(): File = Files.createTempDirectory("vw-model-test").toFile()

    @Test
    fun missingModel_failsHonestly_andCreatesNothing() {
        val dir = tempDir()
        val manager = ModelManager(dir)
        val info = manager.verifyModelStatus()
        assertFalse(info.isInstalled)
        assertFalse(info.isOfflineReady)
        assertEquals(0L, info.sizeBytes)
        assertTrue(info.supportedLanguages.isEmpty())
        // Verification must never fabricate a model file.
        assertFalse(File(dir, ModelManager.MODEL_FILE_NAME).exists())
        assertTrue(dir.listFiles().isNullOrEmpty())
    }

    @Test
    fun corruptModelFile_isNotReportedInstalled() {
        val dir = tempDir()
        File(dir, ModelManager.MODEL_FILE_NAME).writeBytes(ByteArray(41) { 0x2A })
        val info = ModelManager(dir).verifyModelStatus()
        assertFalse(info.isInstalled)
        assertFalse(info.isOfflineReady)
        assertEquals(41L, info.sizeBytes)
    }

    @Test
    fun silence_inventsNothing() = runBlocking {
        val engine = UnavailableTranscriptionEngine(ModelManager(tempDir()))
        val steps = engine.transcribe(
            AudioInputSource.PcmSource(FloatArray(44100), 44100)
        ).toList()
        assertEquals(1, steps.size)
        assertTrue(steps.single() is TranscriptionStep.Failure)
    }

    @Test
    fun instrumentalTone_inventsNothing() = runBlocking {
        val samples = FloatArray(44100) { i ->
            kotlin.math.sin(2.0 * Math.PI * 440.0 * i / 44100).toFloat() * 0.8f
        }
        val engine = UnavailableTranscriptionEngine()
        val steps = engine.transcribe(AudioInputSource.PcmSource(samples, 44100)).toList()
        assertTrue(steps.none { it is TranscriptionStep.Complete })
        assertTrue(steps.single() is TranscriptionStep.Failure)
    }

    @Test
    fun trackSource_failsHonestlyWithNoSegments() = runBlocking {
        val track = AudioTrack(
            id = "t1", uriString = "content://media/1", title = "Cyber Neon Journey",
            artist = "Tester", album = "Album", durationMs = 180_000L
        )
        val steps = UnavailableTranscriptionEngine()
            .transcribe(AudioInputSource.TrackSource(track)).toList()
        assertTrue(steps.single() is TranscriptionStep.Failure)
    }
}
