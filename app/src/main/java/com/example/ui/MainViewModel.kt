package com.example.ui

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.VantaWaveApplication
import com.example.alignment.WordLevelSynchronizer
import com.example.data.AudioTrack
import com.example.data.ExportRecordEntity
import com.example.data.ExportSettingsEntity
import com.example.data.PlaylistEntity
import com.example.data.VisualizerMode
import com.example.data.VisualizerPreset
import com.example.data.VisualizerProjectEntity
import com.example.data.toLayer
import com.example.export.ExportProgress
import com.example.export.VideoExportSettings
import com.example.playback.VantaRepeatMode
import com.example.transcription.KaraokeStyle
import com.example.transcription.LanguageDetector
import com.example.transcription.LyricsSegment
import com.example.transcription.LyricsSession
import com.example.transcription.LyricsSource
import com.example.transcription.TemplateLyrics
import com.example.transcription.WordTimestamp
import com.example.visualizer.BackgroundConfig
import com.example.visualizer.BackgroundType
import com.example.visualizer.RenderConfigCodec
import com.example.visualizer.VisualEffect
import com.example.visualizer.VisualizerRenderConfig
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as VantaWaveApplication
    private val repository = app.audioRepository
    private val player = app.audioPlayer
    private val exportManager = app.videoExportManager
    private val projectDao = app.database.visualizerProjectDao()
    private val exportSettingsDao = app.database.exportSettingsDao()
    private val exportDao = app.database.exportRecordDao()
    private val lyricsDao = app.database.lyricsDao()

    // --- Lyrics state, keyed by track (stage 1.2) ---
    private val lyricsSession = LyricsSession()
    private var lyricsLoadJob: Job? = null

    private val _currentLyricsSegments = MutableStateFlow<List<LyricsSegment>>(emptyList())
    val currentLyricsSegments: StateFlow<List<LyricsSegment>> = _currentLyricsSegments.asStateFlow()

    /** Track the visible lyrics belong to; null when no track is selected. */
    private val _lyricsTrackId = MutableStateFlow<String?>(null)
    val lyricsTrackId: StateFlow<String?> = _lyricsTrackId.asStateFlow()

    /** True when the user has hand-edited lines that replacement would destroy. */
    val hasManualLyrics: StateFlow<Boolean> = _currentLyricsSegments
        .map { segments -> segments.any { it.source == LyricsSource.USER_EDITED } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _isLyricsEditorOpen = MutableStateFlow(false)
    val isLyricsEditorOpen: StateFlow<Boolean> = _isLyricsEditorOpen.asStateFlow()

    // Theme Accent Persistence
    private val themePrefs = application.getSharedPreferences("vanta_prefs", android.content.Context.MODE_PRIVATE)
    private val _activeAccent = MutableStateFlow(
        run {
            val savedName = themePrefs.getString("selected_theme_accent", com.example.ui.theme.ThemeAccent.NEON_PURPLE.name)
            try {
                com.example.ui.theme.ThemeAccent.valueOf(savedName ?: com.example.ui.theme.ThemeAccent.NEON_PURPLE.name)
            } catch (e: Exception) {
                com.example.ui.theme.ThemeAccent.NEON_PURPLE
            }
        }
    )
    val activeAccent: StateFlow<com.example.ui.theme.ThemeAccent> = _activeAccent.asStateFlow()

    fun updateAccent(accent: com.example.ui.theme.ThemeAccent) {
        _activeAccent.value = accent
        themePrefs.edit().putString("selected_theme_accent", accent.name).apply()
    }

    val globalExportSettings: StateFlow<ExportSettingsEntity?> = exportSettingsDao.getGlobalSettings().stateIn(
        viewModelScope, SharingStarted.Lazily, null
    )

    // Library & Player State
    val tracks: StateFlow<List<AudioTrack>> = repository.tracks
    val playlists: StateFlow<List<PlaylistEntity>> = repository.playlists.stateIn(
        viewModelScope, SharingStarted.Lazily, emptyList()
    )
    val currentTrack: StateFlow<AudioTrack?> = player.currentTrack
    val isPlaying: StateFlow<Boolean> = player.isPlaying
    val currentPositionMs: StateFlow<Long> = player.currentPositionMs
    val durationMs: StateFlow<Long> = player.durationMs
    val shuffleEnabled: StateFlow<Boolean> = player.shuffleEnabled
    val repeatMode: StateFlow<VantaRepeatMode> = player.repeatMode
    val sleepTimerMinutes: StateFlow<Int?> = player.sleepTimerMinutes
    val isSectionLoopEnabled: StateFlow<Boolean> = player.isSectionLoopEnabled
    val loopStartMs: StateFlow<Long> = player.loopStartMs
    val loopEndMs: StateFlow<Long> = player.loopEndMs

    fun toggleSectionLoop(enabled: Boolean) = player.setSectionLoopEnabled(enabled)
    fun setLoopRange(startMs: Long, endMs: Long) = player.setLoopRange(startMs, endMs)

    fun setLoopStartToCurrent() {
        val cur = player.currentPositionMs.value
        val end = player.loopEndMs.value
        player.setLoopRange(cur, if (end <= cur) cur + 5000L else end)
    }

    fun setLoopEndToCurrent() {
        val cur = player.currentPositionMs.value
        val start = player.loopStartMs.value
        player.setLoopRange(if (start >= cur) (cur - 5000L).coerceAtLeast(0L) else start, cur)
    }

    val fftData: StateFlow<FloatArray> = player.fftData
    val waveformPcm: StateFlow<FloatArray> = player.waveformPcm

    // Projects & Exports
    val projects: StateFlow<List<VisualizerProjectEntity>> = projectDao.getAllProjects().stateIn(
        viewModelScope, SharingStarted.Lazily, emptyList()
    )
    val recentProjects: StateFlow<List<VisualizerProjectEntity>> = projectDao.getRecentProjects(5).stateIn(
        viewModelScope, SharingStarted.Lazily, emptyList()
    )
    val exports: StateFlow<List<ExportRecordEntity>> = exportDao.getAllExports().stateIn(
        viewModelScope, SharingStarted.Lazily, emptyList()
    )
    val recentExports: StateFlow<List<ExportRecordEntity>> = exportDao.getRecentExports(5).stateIn(
        viewModelScope, SharingStarted.Lazily, emptyList()
    )

    // Visualizer Studio Config
    private val _renderConfig = MutableStateFlow(
        VisualizerRenderConfig(
            layers = listOf(VisualEffect.SpectrumBars()),
            primaryColor = Color(0xFF8B5CF6),
            secondaryColor = Color(0xFF06B6D4),
            backgroundColor = Color(0xFF0A0A0F),
            showTextOverlay = true
        )
    )
    val renderConfig: StateFlow<VisualizerRenderConfig> = _renderConfig.asStateFlow()

    // --- Project identity / dirty state (stage 1.3) ---
    private val _currentProjectId = MutableStateFlow<String?>(null)
    val currentProjectId: StateFlow<String?> = _currentProjectId.asStateFlow()

    private var savedDesignSnapshot: String = RenderConfigCodec.encode(_renderConfig.value)
    private var savedProjectTrackId: String? = null

    private val _isProjectDirty = MutableStateFlow(false)
    val isProjectDirty: StateFlow<Boolean> = _isProjectDirty.asStateFlow()

    // Export state. The session id increments on every dialog open so stale
    // terminal progress from a previous export can never leak into a new one.
    val exportProgress: StateFlow<ExportProgress> = exportManager.progress
    private val _isExportDialogOpen = MutableStateFlow(false)
    val isExportDialogOpen: StateFlow<Boolean> = _isExportDialogOpen.asStateFlow()
    private val _exportDialogSession = MutableStateFlow(0)
    val exportDialogSession: StateFlow<Int> = _exportDialogSession.asStateFlow()

    init {
        startMoodAnalyzer()
        observeTrackChanges()
        viewModelScope.launch {
            _renderConfig.collect { config ->
                _isProjectDirty.value = RenderConfigCodec.encode(config) != savedDesignSnapshot
            }
        }
    }

    // Mood colour from the active lyric line (visual flavour only).
    private val moodMap = mapOf(
        "حب" to Color(0xFFFF4D6D), "love" to Color(0xFFFF4D6D), "عشق" to Color(0xFFFF4D6D), "قلب" to Color(0xFFFF4D6D),
        "نار" to Color(0xFFFFB300), "fire" to Color(0xFFFFB300), "حرق" to Color(0xFFFFB300), "شعلة" to Color(0xFFFFB300),
        "ليل" to Color(0xFF1A237E), "night" to Color(0xFF1A237E), "ظلام" to Color(0xFF1A237E), "dark" to Color(0xFF1A237E),
        "حزن" to Color(0xFF607D8B), "sad" to Color(0xFF607D8B), "دموع" to Color(0xFF607D8B), "ألم" to Color(0xFF607D8B),
        "فرح" to Color(0xFF00E5FF), "happy" to Color(0xFF00E5FF), "سعادة" to Color(0xFF00E5FF), "بهجة" to Color(0xFF00E5FF),
        "غضب" to Color(0xFFB71C1C), "angry" to Color(0xFFB71C1C), "صراخ" to Color(0xFFB71C1C)
    )

    private fun startMoodAnalyzer() {
        viewModelScope.launch {
            combine(currentPositionMs, _currentLyricsSegments) { position, segments ->
                position to segments
            }.collectLatest { (position, segments) ->
                val activeSegment = segments.find { it.startTimeMs <= position && it.endTimeMs >= position }
                val detectedColor = activeSegment?.text?.let { text ->
                    moodMap.entries.find { (keyword, _) ->
                        text.contains(keyword, ignoreCase = true)
                    }?.value
                }
                if (_renderConfig.value.currentMoodColor != detectedColor) {
                    _renderConfig.value = _renderConfig.value.copy(currentMoodColor = detectedColor)
                }
            }
        }
    }

    /**
     * Single entry point for track changes — explicit play, next/previous,
     * and auto-advance all funnel here, so lyrics can never leak across
     * tracks or fail to reload.
     */
    private fun observeTrackChanges() {
        viewModelScope.launch {
            player.currentTrack
                .map { it?.id }
                .distinctUntilChanged()
                .collect { trackId ->
                    val track = player.currentTrack.value
                    if (track != null && track.id == trackId) {
                        onTrackChanged(track)
                    } else if (trackId == null) {
                        onTrackChanged(null)
                    }
                }
        }
    }

    private fun onTrackChanged(track: AudioTrack?) {
        if (!lyricsSession.switchTo(track?.id)) return
        lyricsLoadJob?.cancel()
        _lyricsTrackId.value = track?.id
        // Clear immediately: the previous song's lyrics must never render,
        // edit, or export against the new song, even for one frame.
        publishLyrics(emptyList())
        if (track != null) {
            _renderConfig.value = _renderConfig.value.copy(
                titleText = track.title,
                artistText = track.artist
            )
            loadLyricsForTrack(track)
        }
    }

    private fun publishLyrics(segments: List<LyricsSegment>) {
        _currentLyricsSegments.value = segments
        _renderConfig.value = _renderConfig.value.copy(lyricsSegments = segments)
    }

    // --- Render config ---

    /**
     * Apply a Studio edit. Transient track fields (lyrics, title, artist,
     * mood) always come from current state, so a stale Studio copy can never
     * resurrect the previous track's lyrics.
     */
    fun updateRenderConfig(config: VisualizerRenderConfig) {
        val current = _renderConfig.value
        _renderConfig.value = config.copy(
            lyricsSegments = current.lyricsSegments,
            titleText = current.titleText,
            artistText = current.artistText,
            currentMoodColor = current.currentMoodColor
        )
    }

    fun updateBackgroundConfig(newConfig: BackgroundConfig) {
        _renderConfig.value = _renderConfig.value.copy(backgroundConfig = newConfig)
    }

    fun setBackgroundAsset(path: String) {
        _renderConfig.value = _renderConfig.value.copy(
            backgroundConfig = _renderConfig.value.backgroundConfig.copy(
                type = BackgroundType.IMAGE,
                assetPath = path
            )
        )
    }

    fun applyPreset(preset: VisualizerPreset) {
        val current = _renderConfig.value
        _renderConfig.value = current.copy(
            layers = listOf(preset.toLayer()),
            primaryColor = RenderConfigCodec.parseHexColor(preset.primaryColorHex, current.primaryColor),
            secondaryColor = RenderConfigCodec.parseHexColor(preset.secondaryColorHex, current.secondaryColor),
            backgroundColor = RenderConfigCodec.parseHexColor(preset.backgroundColorHex, current.backgroundColor),
            glowIntensity = preset.glowIntensity,
            sensitivity = preset.sensitivity,
            barCount = preset.barCount,
            particleCount = preset.particleCount
        )
    }

    fun setKaraokeStyle(style: KaraokeStyle) {
        _renderConfig.value = _renderConfig.value.copy(karaokeStyle = style)
    }

    fun toggleShowLyrics(show: Boolean) {
        _renderConfig.value = _renderConfig.value.copy(showLyrics = show)
    }

    // --- Playback ---

    fun playTrack(track: AudioTrack, queue: List<AudioTrack> = emptyList()) {
        val q = if (queue.isNotEmpty()) queue else tracks.value
        // Synchronous lyric switch so the UI never shows the old song's lines
        // while the player's currentTrack flow catches up.
        onTrackChanged(track)
        player.playTrack(track, q)
    }

    fun playOrPause() {
        if (currentTrack.value == null && tracks.value.isNotEmpty()) {
            playTrack(tracks.value.first())
        } else {
            player.playOrPause()
        }
    }

    fun seekTo(positionMs: Long) = player.seekTo(positionMs)
    fun next() = player.next()
    fun previous() = player.previous()
    fun toggleShuffle() = player.toggleShuffle()
    fun cycleRepeatMode() = player.cycleRepeatMode()
    fun setSleepTimer(minutes: Int?) = player.setSleepTimer(minutes)

    fun toggleFavorite(trackId: String) {
        viewModelScope.launch { repository.toggleFavorite(trackId) }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch { repository.createPlaylist(name) }
    }

    fun deletePlaylist(playlist: PlaylistEntity) {
        viewModelScope.launch { repository.deletePlaylist(playlist) }
    }

    fun addTrackToPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, trackId)
            Toast.makeText(app, "Added to playlist", Toast.LENGTH_SHORT).show()
        }
    }

    fun refreshTracks() {
        viewModelScope.launch { repository.refreshTracks() }
    }

    // --- Projects ---

    fun saveCurrentProject() {
        val track = currentTrack.value ?: tracks.value.firstOrNull() ?: return
        val config = _renderConfig.value
        val designJson = RenderConfigCodec.encode(config)
        // Update in place when this design belongs to a saved project for the
        // same track; otherwise create a new project. Never duplicate on save.
        val existingId = _currentProjectId.value?.takeIf { savedProjectTrackId == track.id }
        viewModelScope.launch {
            val existing = existingId?.let { projectDao.getProjectById(it) }
            val now = System.currentTimeMillis()
            val entity = VisualizerProjectEntity(
                id = existing?.id ?: "proj_${UUID.randomUUID()}",
                name = existing?.name ?: "${track.title} Visual",
                trackId = track.id,
                trackTitle = track.title,
                trackArtist = track.artist,
                trackUriString = track.uriString,
                trackDurationMs = track.durationMs,
                mode = legacyModeName(config.layers.firstOrNull()),
                primaryColorHex = RenderConfigCodec.toHexColor(config.primaryColor),
                secondaryColorHex = RenderConfigCodec.toHexColor(config.secondaryColor),
                backgroundColorHex = RenderConfigCodec.toHexColor(config.backgroundColor),
                glowIntensity = config.glowIntensity,
                sensitivity = config.sensitivity,
                barCount = config.barCount,
                particleCount = config.particleCount,
                customImageUri = config.backgroundConfig.assetPath,
                showTextOverlay = config.showTextOverlay,
                layersJson = RenderConfigCodec.encodeLayers(config.layers),
                configJson = designJson,
                cloneCount = existing?.cloneCount ?: 0,
                createdAt = existing?.createdAt ?: now,
                lastModifiedAt = now
            )
            projectDao.insertOrUpdateProject(entity)
            _currentProjectId.value = entity.id
            savedProjectTrackId = track.id
            savedDesignSnapshot = designJson
            _isProjectDirty.value = false
            Toast.makeText(
                app,
                if (existing != null) "Project updated" else "Project saved",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun restoreProject(project: VisualizerProjectEntity) {
        val restored = decodeProjectDesign(project)
        val current = _renderConfig.value
        _renderConfig.value = restored.copy(
            lyricsSegments = emptyList(),
            titleText = project.trackTitle,
            artistText = project.trackArtist,
            currentMoodColor = current.currentMoodColor
        )
        _currentProjectId.value = project.id
        savedProjectTrackId = project.trackId
        savedDesignSnapshot = RenderConfigCodec.encode(restored)
        _isProjectDirty.value = false

        val matched = tracks.value.find { it.id == project.trackId }
        val track = matched ?: AudioTrack(
            id = project.trackId,
            uriString = project.trackUriString,
            title = project.trackTitle,
            artist = project.trackArtist,
            album = "VantaWave Project",
            durationMs = project.trackDurationMs
        )
        // If the same track is already current, lyrics are already correct and
        // onTrackChanged is a no-op; otherwise it clears + reloads them.
        if (currentTrack.value?.id == track.id) {
            onTrackChanged(track)
        } else {
            playTrack(track)
        }
    }

    /**
     * Canonical configJson first, then legacy layersJson, then scalar fields
     * for projects saved before either existed. Old projects always open.
     */
    private fun decodeProjectDesign(project: VisualizerProjectEntity): VisualizerRenderConfig {
        RenderConfigCodec.decode(project.configJson)?.let { return it }
        val defaults = VisualizerRenderConfig()
        val legacyLayers = RenderConfigCodec.decodeLayers(project.layersJson)
        val mode = try {
            VisualizerMode.valueOf(project.mode)
        } catch (e: Exception) {
            null
        }
        val layers = legacyLayers ?: listOf(
            mode?.toLayer(project.barCount, project.particleCount, project.sensitivity, project.glowIntensity)
                ?: VisualEffect.CircularSpectrum(barCount = project.barCount, sensitivity = project.sensitivity)
        )
        val background = if (project.customImageUri != null) {
            BackgroundConfig(type = BackgroundType.IMAGE, assetPath = project.customImageUri)
        } else {
            BackgroundConfig()
        }
        return defaults.copy(
            layers = layers,
            primaryColor = RenderConfigCodec.parseHexColor(project.primaryColorHex, defaults.primaryColor),
            secondaryColor = RenderConfigCodec.parseHexColor(project.secondaryColorHex, defaults.secondaryColor),
            backgroundColor = RenderConfigCodec.parseHexColor(project.backgroundColorHex, defaults.backgroundColor),
            glowIntensity = project.glowIntensity,
            sensitivity = project.sensitivity,
            barCount = project.barCount,
            particleCount = project.particleCount,
            backgroundConfig = background,
            showTextOverlay = project.showTextOverlay
        )
    }

    private fun legacyModeName(layer: VisualEffect?): String = when (layer) {
        is VisualEffect.SpectrumBars -> VisualizerMode.SPECTRUM_BARS.name
        is VisualEffect.CircularSpectrum -> VisualizerMode.CIRCULAR_SPECTRUM.name
        is VisualEffect.NeonWave -> VisualizerMode.WAVEFORM.name
        is VisualEffect.RadialRings -> VisualizerMode.RADIAL_RINGS.name
        is VisualEffect.ParticleBurst -> VisualizerMode.PARTICLE_BURST.name
        is VisualEffect.NeonLiquidWave -> VisualizerMode.NEON_LIQUID_WAVE.name
        is VisualEffect.CyberGrid -> VisualizerMode.CYBER_GRID.name
        null -> VisualizerMode.SPECTRUM_BARS.name
    }

    fun cloneProject(project: VisualizerProjectEntity) {
        viewModelScope.launch {
            val cloned = projectDao.cloneProject(project.id)
            if (cloned != null) {
                Toast.makeText(app, "Cloned '${cloned.name}'", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun deleteProject(project: VisualizerProjectEntity) {
        viewModelScope.launch {
            projectDao.deleteProject(project)
            exportSettingsDao.deleteSettingsForProject(project.id)
            if (_currentProjectId.value == project.id) {
                _currentProjectId.value = null
                savedProjectTrackId = null
                _isProjectDirty.value = true
            }
        }
    }

    /** Delete the exported file itself, then its record. Honest on failure. */
    fun deleteExport(export: ExportRecordEntity) {
        viewModelScope.launch {
            val file = File(export.filePath)
            val fileGone = when {
                !file.exists() -> true
                file.delete() -> true
                else -> {
                    // Fall back to content-resolver deletion for media URIs.
                    try {
                        val uri = Uri.parse(export.videoUriString)
                        uri.scheme == "content" &&
                            app.contentResolver.delete(uri, null, null) > 0
                    } catch (e: Exception) {
                        false
                    }
                }
            }
            if (fileGone) {
                exportDao.deleteExport(export)
                Toast.makeText(app, "Export deleted", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    app,
                    "Could not delete the video file; record kept",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // --- Export dialog ---

    fun openExportDialog() {
        _exportDialogSession.value += 1
        exportManager.resetProgressIfTerminal()
        _isExportDialogOpen.value = true
    }

    fun closeExportDialog() {
        _isExportDialogOpen.value = false
    }

    fun startExport(settings: VideoExportSettings) {
        viewModelScope.launch {
            val globalEntity = ExportSettingsEntity(
                id = ExportSettingsEntity.GLOBAL_ID,
                projectId = null,
                aspectRatioName = settings.aspectRatioName,
                width = settings.width,
                height = settings.height,
                fps = settings.fps,
                durationSeconds = settings.durationSeconds,
                isFullTrack = settings.isFullTrack,
                lastUsedAt = System.currentTimeMillis()
            )
            exportSettingsDao.insertOrUpdate(globalEntity)

            val activeProject = projects.value.find { it.trackId == settings.track.id }
            if (activeProject != null) {
                exportSettingsDao.insertOrUpdate(
                    globalEntity.copy(
                        id = "export_proj_${activeProject.id}",
                        projectId = activeProject.id
                    )
                )
            }

            exportManager.exportVideo(settings)
        }
    }

    fun cancelExport() = exportManager.cancelExport()

    // --- Lyrics ---

    fun openLyricsEditor() {
        _isLyricsEditorOpen.value = true
    }

    fun closeLyricsEditor() {
        _isLyricsEditorOpen.value = false
    }

    /**
     * Load saved lyrics for [track] from Room only. Empty means empty: no
     * auto-transcription, no fabricated lines, nothing auto-persisted.
     */
    fun loadLyricsForTrack(track: AudioTrack) {
        val token = lyricsSession.beginLoad(track.id)
        lyricsLoadJob?.cancel()
        lyricsLoadJob = viewModelScope.launch {
            val segments = try {
                val dbSegments = lyricsDao.getSegmentsForTrack(track.id).first()
                if (dbSegments.isEmpty()) {
                    emptyList()
                } else {
                    val wordMap = lyricsDao.getAllWordsForTrack(track.id).first()
                        .groupBy { it.segmentId }
                    dbSegments.map { seg ->
                        LyricsSegment(
                            id = seg.id,
                            trackId = seg.trackId,
                            lineIndex = seg.lineIndex,
                            startTimeMs = seg.startTimeMs,
                            endTimeMs = seg.endTimeMs,
                            text = seg.text,
                            words = wordMap[seg.id]?.map { w ->
                                WordTimestamp(w.word, w.startTimeMs, w.endTimeMs, w.confidence)
                            } ?: emptyList(),
                            isRtl = seg.isRtl,
                            confidence = seg.confidence,
                            source = LyricsSource.fromName(seg.source),
                            timingEstimated = seg.timingEstimated
                        )
                    }
                }
            } catch (e: Exception) {
                emptyList()
            }
            // A track switch during the load invalidates this result.
            if (!lyricsSession.accepts(token)) return@launch
            val duration = track.durationMs.takeIf { it > 0 } ?: durationMs.value
            publishLyrics(WordLevelSynchronizer.normalizeSegments(segments, duration))
        }
    }

    private fun persistLyrics(segments: List<LyricsSegment>) {
        if (segments.isEmpty()) {
            val trackId = _lyricsTrackId.value ?: return
            viewModelScope.launch { lyricsDao.saveFullLyrics(trackId, emptyList()) }
            return
        }
        // Save each track's segments under its own id — never the current one.
        segments.groupBy { it.trackId }.forEach { (trackId, trackSegments) ->
            viewModelScope.launch { lyricsDao.saveFullLyrics(trackId, trackSegments) }
        }
    }

    private fun editSegments(transform: (List<LyricsSegment>) -> List<LyricsSegment>) {
        val updated = transform(_currentLyricsSegments.value)
        publishLyrics(updated)
        persistLyrics(updated)
    }

    fun nudgeSegment(segment: LyricsSegment, deltaMs: Long) {
        if (segment.trackId != _lyricsTrackId.value) return
        val duration = currentTrack.value?.takeIf { it.id == segment.trackId }?.durationMs
            ?.takeIf { it > 0 } ?: durationMs.value
        editSegments { list ->
            list.map {
                if (it.id == segment.id) WordLevelSynchronizer.nudgeSegment(it, deltaMs, duration) else it
            }
        }
    }

    fun updateSegmentText(segment: LyricsSegment, newText: String) {
        if (segment.trackId != _lyricsTrackId.value) return
        editSegments { list ->
            list.map {
                if (it.id == segment.id) WordLevelSynchronizer.resyncWithNewText(it, newText) else it
            }
        }
    }

    fun deleteSegment(segment: LyricsSegment) {
        if (segment.trackId != _lyricsTrackId.value) return
        editSegments { list ->
            list.filterNot { it.id == segment.id }
                .mapIndexed { idx, seg -> seg.copy(lineIndex = idx) }
        }
    }

    fun addSegment(startTimeMs: Long, text: String) {
        val track = currentTrack.value ?: return
        if (track.id != _lyricsTrackId.value) return
        val duration = track.durationMs.takeIf { it > 0 } ?: durationMs.value
        if (duration <= 0L || text.isBlank()) {
            Toast.makeText(app, "Cannot add a line without a track duration", Toast.LENGTH_SHORT).show()
            return
        }
        val start = startTimeMs.coerceIn(0L, (duration - 1).coerceAtLeast(0L))
        val end = (start + 3000L).coerceAtMost(duration)
        val newSegment = LyricsSegment(
            id = "seg_${track.id}_${UUID.randomUUID()}",
            trackId = track.id,
            lineIndex = _currentLyricsSegments.value.size,
            startTimeMs = start,
            endTimeMs = end,
            text = text.trim(),
            words = WordLevelSynchronizer.synchronizeWords(text, start, end),
            isRtl = LanguageDetector.isRtl(text),
            confidence = null,
            source = LyricsSource.USER_EDITED,
            timingEstimated = true
        )
        editSegments { list ->
            WordLevelSynchronizer.normalizeSegments(list + newSegment, duration)
        }
        Toast.makeText(app, "Lyric line added", Toast.LENGTH_SHORT).show()
    }

    /** Persist the visible segments under their own track ids. */
    fun saveLyricsToDatabase() {
        persistLyrics(_currentLyricsSegments.value)
        Toast.makeText(app, "Lyrics saved", Toast.LENGTH_SHORT).show()
    }

    /**
     * Insert starter template lyrics for the current track. This is a
     * labelled placeholder, not transcription. Replacing hand-edited lines
     * requires [replaceConfirmed] from a UI confirmation dialog.
     */
    fun insertTemplateLyrics(
        song: String,
        artist: String,
        language: String,
        replaceConfirmed: Boolean = false
    ) {
        val track = currentTrack.value ?: return
        if (track.id != _lyricsTrackId.value) return
        if (hasManualLyrics.value && !replaceConfirmed) {
            Toast.makeText(
                app,
                "You have edited lyrics — confirm replacement first",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val duration = track.durationMs.takeIf { it > 0 } ?: durationMs.value
        val segments = TemplateLyrics.createSegments(
            TemplateLyrics.templateText(song, artist, language),
            track.id,
            duration
        )
        if (segments.isEmpty()) {
            Toast.makeText(app, "Track duration unknown — template not inserted", Toast.LENGTH_SHORT).show()
            return
        }
        publishLyrics(segments)
        persistLyrics(segments)
        Toast.makeText(app, "Starter template inserted — edit it to match the song", Toast.LENGTH_LONG).show()
    }
}
