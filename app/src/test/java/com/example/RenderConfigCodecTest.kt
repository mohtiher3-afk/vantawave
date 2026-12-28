package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.VisualizerMode
import com.example.data.VisualizerPreset
import com.example.data.toLayer
import com.example.transcription.KaraokeStyle
import com.example.visualizer.BackgroundConfig
import com.example.visualizer.BackgroundType
import com.example.visualizer.RenderConfigCodec
import com.example.visualizer.VisualEffect
import com.example.visualizer.VisualizerRenderConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Stage 1.3: canonical project design save/restore. */
class RenderConfigCodecTest {

    private fun richConfig() = VisualizerRenderConfig(
        layers = listOf(
            VisualEffect.SpectrumBars(barCount = 64, sensitivity = 1.4f, glowIntensity = 0.7f),
            VisualEffect.ParticleBurst(particleCount = 200, speed = 1.5f),
            VisualEffect.CyberGrid(speed = 0.5f),
            VisualEffect.NeonLiquidWave(intensity = 1.8f),
            VisualEffect.RadialRings(ringCount = 9),
            VisualEffect.CircularSpectrum(barCount = 72, sensitivity = 0.8f),
            VisualEffect.NeonWave(amplitude = 1.2f, glowIntensity = 0.6f)
        ),
        primaryColor = Color(0xFFEC4899),
        secondaryColor = Color(0xFF06B6D4),
        backgroundColor = Color(0xFF05070D),
        sensitivity = 1.3f,
        glowIntensity = 0.95f,
        barCount = 64,
        particleCount = 200,
        backgroundConfig = BackgroundConfig(
            type = BackgroundType.IMAGE,
            assetPath = "/data/user/0/app/files/backgrounds/bg_1.img",
            reactionStrength = 0.9f,
            reactionType = BackgroundConfig.ReactionType.BRIGHTNESS,
            opacity = 0.85f
        ),
        showTextOverlay = false,
        showLyrics = true,
        karaokeStyle = KaraokeStyle.CYBER_NEON,
        glitchIntensity = 0.25f,
        cameraShakeEnabled = false,
        cameraShakeStrength = 0.07f
    )

    @Test
    fun roundTrip_restoresDesignExactly() {
        val config = richConfig()
        val decoded = RenderConfigCodec.decode(RenderConfigCodec.encode(config))
        assertNotNull(decoded)
        assertTrue(RenderConfigCodec.designEquals(config, decoded!!))
        assertEquals(config.layers, decoded.layers)
        assertEquals(config.backgroundConfig, decoded.backgroundConfig)
        assertEquals(KaraokeStyle.CYBER_NEON, decoded.karaokeStyle)
        assertEquals(config.primaryColor, decoded.primaryColor)
        assertFalse(decoded.showTextOverlay)
        assertFalse(decoded.cameraShakeEnabled)
    }

    @Test
    fun encode_excludesTransientTrackFields() {
        val config = richConfig().copy(
            titleText = "Secret Title",
            artistText = "Secret Artist",
            currentMoodColor = Color.Red
        )
        val json = RenderConfigCodec.encode(config)
        assertFalse(json.contains("Secret Title"))
        assertFalse(json.contains("Secret Artist"))
        val decoded = RenderConfigCodec.decode(json)!!
        assertEquals("", decoded.titleText)
        assertNull(decoded.currentMoodColor)
        assertTrue(decoded.lyricsSegments.isEmpty())
    }

    @Test
    fun decode_corruptOrFuture_returnsNullForScalarFallback() {
        assertNull(RenderConfigCodec.decode(null))
        assertNull(RenderConfigCodec.decode(""))
        assertNull(RenderConfigCodec.decode("not json"))
        assertNull(RenderConfigCodec.decode("{\"version\":99}"))
        assertNull(RenderConfigCodec.decode("[1,2,3]"))
    }

    @Test
    fun decode_toleratesMissingAndUnknownFields() {
        val decoded = RenderConfigCodec.decode(
            """{"version":1,"futureField":true,"karaokeStyle":"NOPE","sensitivity":2.0}"""
        )
        assertNotNull(decoded)
        assertEquals(2.0f, decoded!!.sensitivity)
        assertEquals(KaraokeStyle.SMOOTH_SLIDE_FADE, decoded.karaokeStyle)
        assertEquals(1, decoded.layers.size)
    }

    @Test
    fun decode_removedBackgroundTypes_fallBackSafely() {
        val withPhoto = RenderConfigCodec.decode(
            """{"version":1,"background":{"type":"VIDEO","assetPath":"/tmp/bg.img"}}"""
        )!!
        assertEquals(BackgroundType.IMAGE, withPhoto.backgroundConfig.type)
        assertEquals("/tmp/bg.img", withPhoto.backgroundConfig.assetPath)

        val noPhoto = RenderConfigCodec.decode(
            """{"version":1,"background":{"type":"ANIMATED_IMAGE","assetPath":null}}"""
        )!!
        assertEquals(BackgroundType.COLOR, noPhoto.backgroundConfig.type)
    }

    @Test
    fun legacyLayersJson_decodesAndEmptyIsNull() {
        val layers = listOf(VisualEffect.SpectrumBars(barCount = 32), VisualEffect.RadialRings(ringCount = 4))
        val decoded = RenderConfigCodec.decodeLayers(RenderConfigCodec.encodeLayers(layers))
        assertEquals(layers, decoded)
        assertNull(RenderConfigCodec.decodeLayers("[]"))
        assertNull(RenderConfigCodec.decodeLayers(null))
        assertNull(RenderConfigCodec.decodeLayers("garbage"))
    }

    @Test
    fun presetAndLegacyMode_mapToLayers() {
        VisualizerPreset.ALL_PRESETS.forEach { preset ->
            assertNotNull(preset.toLayer())
        }
        assertTrue(VisualizerMode.WAVEFORM.toLayer() is VisualEffect.NeonWave)
        assertTrue(VisualizerMode.CYBER_GRID.toLayer() is VisualEffect.CyberGrid)
        // Modes with no layer equivalent still open via a safe fallback.
        assertTrue(VisualizerMode.VINYL_ORBIT.toLayer() is VisualEffect.SpectrumBars)
    }

    @Test
    fun hexColor_parsingIsTolerant() {
        assertEquals(Color(0xFF8B5CF6), RenderConfigCodec.parseHexColor("#8B5CF6", Color.Black))
        assertEquals(Color.Black, RenderConfigCodec.parseHexColor("junk", Color.Black))
        assertEquals(Color.Black, RenderConfigCodec.parseHexColor(null, Color.Black))
    }
}
