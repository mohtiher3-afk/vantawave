package com.example.ai

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Honest model status (stage 1.1).
 *
 * This build ships no speech-recognition model and no transcription engine.
 * Earlier versions fabricated a dummy model file and reported a 42.5 MB
 * offline model as installed; that behaviour is deleted. [verifyModelStatus]
 * only ever *reads* the model directory — it never creates files — and a
 * missing or unrecognized file is reported as not installed.
 */
data class ModelInfo(
    val name: String = "No transcription model installed",
    val isInstalled: Boolean = false,
    val sizeBytes: Long = 0L,
    val freeStorageBytes: Long = 0L,
    val supportedLanguages: List<String> = emptyList(),
    val isOfflineReady: Boolean = false,
    val statusMessage: String = "On-device transcription is not available in this build."
)

class ModelManager(
    private val modelDir: File,
    private val freeStorageBytes: () -> Long = { modelDir.usableSpace }
) {
    constructor(context: Context) : this(File(context.filesDir, "ai_models"))

    private val modelFile: File get() = File(modelDir, MODEL_FILE_NAME)

    private val _modelInfo = MutableStateFlow(ModelInfo(freeStorageBytes = freeStorageBytes()))
    val modelInfo: StateFlow<ModelInfo> = _modelInfo.asStateFlow()

    /**
     * Check for a real model file. Never creates, downloads, or fabricates
     * one. Any file present is unrecognized by this build (there is no
     * engine to load it), so it is reported honestly as not usable.
     */
    fun verifyModelStatus(): ModelInfo {
        val file = modelFile
        val info = if (file.isFile && file.length() > 0L) {
            ModelInfo(
                name = "Unrecognized model file",
                isInstalled = false,
                sizeBytes = file.length(),
                freeStorageBytes = freeStorageBytes(),
                statusMessage = "A model file exists but this build has no transcription engine to load it."
            )
        } else {
            ModelInfo(freeStorageBytes = freeStorageBytes())
        }
        _modelInfo.value = info
        return info
    }

    companion object {
        const val MODEL_FILE_NAME = "transcription_model.bin"
    }
}
