package com.example.visualizer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.transcription.KaraokeStyle

/**
 * Canonical, versioned serialization for the *design* part of a
 * [VisualizerRenderConfig] — the single source of truth for project
 * save/restore (stage 1.3).
 *
 * Deliberately hand-rolled pure Kotlin: the project has no serialization
 * dependency (the old `Json.encodeToString(config.layers)` call never
 * compiled), and a small explicit codec keeps decoding tolerant and
 * JVM-unit-testable without Android stubs.
 *
 * Transient fields are excluded: lyricsSegments, titleText, artistText and
 * currentMoodColor belong to the playing track, not to the saved design.
 *
 * Decoding is tolerant: unknown keys are ignored, missing keys fall back to
 * defaults, unknown enum names fall back safely, and corrupt input returns
 * null instead of throwing — callers then use the legacy scalar fallback.
 */
object RenderConfigCodec {

    const val CURRENT_VERSION = 1

    fun encode(config: VisualizerRenderConfig): String {
        val sb = StringBuilder()
        sb.append('{')
        sb.append("\"version\":").append(CURRENT_VERSION)
        sb.append(",\"layers\":").append(encodeLayers(config.layers))
        sb.append(",\"primaryColor\":").append(quote(toArgbHex(config.primaryColor)))
        sb.append(",\"secondaryColor\":").append(quote(toArgbHex(config.secondaryColor)))
        sb.append(",\"backgroundColor\":").append(quote(toArgbHex(config.backgroundColor)))
        sb.append(",\"sensitivity\":").append(config.sensitivity)
        sb.append(",\"glowIntensity\":").append(config.glowIntensity)
        sb.append(",\"barCount\":").append(config.barCount)
        sb.append(",\"particleCount\":").append(config.particleCount)
        sb.append(",\"background\":{")
        sb.append("\"type\":").append(quote(config.backgroundConfig.type.name))
        sb.append(",\"assetPath\":").append(config.backgroundConfig.assetPath?.let { quote(it) } ?: "null")
        sb.append(",\"reactionStrength\":").append(config.backgroundConfig.reactionStrength)
        sb.append(",\"reactionType\":").append(quote(config.backgroundConfig.reactionType.name))
        sb.append(",\"opacity\":").append(config.backgroundConfig.opacity)
        sb.append('}')
        sb.append(",\"showTextOverlay\":").append(config.showTextOverlay)
        sb.append(",\"showLyrics\":").append(config.showLyrics)
        sb.append(",\"karaokeStyle\":").append(quote(config.karaokeStyle.name))
        sb.append(",\"glitchIntensity\":").append(config.glitchIntensity)
        sb.append(",\"cameraShakeEnabled\":").append(config.cameraShakeEnabled)
        sb.append(",\"cameraShakeStrength\":").append(config.cameraShakeStrength)
        sb.append('}')
        return sb.toString()
    }

    fun encodeLayers(layers: List<VisualEffect>): String =
        layers.joinToString(prefix = "[", postfix = "]", separator = ",") { encodeLayer(it) }

    private fun encodeLayer(layer: VisualEffect): String {
        val sb = StringBuilder()
        sb.append("{\"type\":").append(quote(layerTypeName(layer)))
        sb.append(",\"id\":").append(quote(layer.id))
        sb.append(",\"name\":").append(quote(layer.name))
        when (layer) {
            is VisualEffect.SpectrumBars -> {
                sb.append(",\"barCount\":").append(layer.barCount)
                sb.append(",\"sensitivity\":").append(layer.sensitivity)
                sb.append(",\"glowIntensity\":").append(layer.glowIntensity)
            }
            is VisualEffect.NeonWave -> {
                sb.append(",\"amplitude\":").append(layer.amplitude)
                sb.append(",\"glowIntensity\":").append(layer.glowIntensity)
            }
            is VisualEffect.ParticleBurst -> {
                sb.append(",\"particleCount\":").append(layer.particleCount)
                sb.append(",\"speed\":").append(layer.speed)
            }
            is VisualEffect.CircularSpectrum -> {
                sb.append(",\"barCount\":").append(layer.barCount)
                sb.append(",\"sensitivity\":").append(layer.sensitivity)
            }
            is VisualEffect.RadialRings -> sb.append(",\"ringCount\":").append(layer.ringCount)
            is VisualEffect.CyberGrid -> sb.append(",\"speed\":").append(layer.speed)
            is VisualEffect.NeonLiquidWave -> sb.append(",\"intensity\":").append(layer.intensity)
        }
        sb.append('}')
        return sb.toString()
    }

    fun layerTypeName(layer: VisualEffect): String = when (layer) {
        is VisualEffect.SpectrumBars -> "SpectrumBars"
        is VisualEffect.NeonWave -> "NeonWave"
        is VisualEffect.ParticleBurst -> "ParticleBurst"
        is VisualEffect.CircularSpectrum -> "CircularSpectrum"
        is VisualEffect.RadialRings -> "RadialRings"
        is VisualEffect.CyberGrid -> "CyberGrid"
        is VisualEffect.NeonLiquidWave -> "NeonLiquidWave"
    }

    /**
     * Decode a canonical config. Returns null for blank/corrupt input or a
     * future version this build does not understand.
     */
    fun decode(json: String?): VisualizerRenderConfig? {
        if (json.isNullOrBlank()) return null
        val root = try {
            JsonParser(json).parseValue()
        } catch (e: Exception) {
            return null
        }
        val obj = root as? Map<*, *> ?: return null
        val version = obj.num("version")?.toInt() ?: 0
        if (version > CURRENT_VERSION) return null
        val defaults = VisualizerRenderConfig()
        val layers = decodeLayerList(obj["layers"]) ?: defaults.layers
        val bg = obj["background"] as? Map<*, *>
        val assetPath = bg?.str("assetPath")
        val background = BackgroundConfig(
            type = decodeBackgroundType(bg?.str("type"), assetPath),
            assetPath = assetPath,
            reactionStrength = bg?.num("reactionStrength")?.toFloat() ?: defaults.backgroundConfig.reactionStrength,
            reactionType = BackgroundConfig.ReactionType.entries
                .firstOrNull { it.name == bg?.str("reactionType") } ?: defaults.backgroundConfig.reactionType,
            opacity = bg?.num("opacity")?.toFloat() ?: defaults.backgroundConfig.opacity
        )
        return defaults.copy(
            layers = layers,
            primaryColor = parseHexColor(obj.str("primaryColor"), defaults.primaryColor),
            secondaryColor = parseHexColor(obj.str("secondaryColor"), defaults.secondaryColor),
            backgroundColor = parseHexColor(obj.str("backgroundColor"), defaults.backgroundColor),
            sensitivity = obj.num("sensitivity")?.toFloat() ?: defaults.sensitivity,
            glowIntensity = obj.num("glowIntensity")?.toFloat() ?: defaults.glowIntensity,
            barCount = obj.num("barCount")?.toInt() ?: defaults.barCount,
            particleCount = obj.num("particleCount")?.toInt() ?: defaults.particleCount,
            backgroundConfig = background,
            showTextOverlay = obj.bool("showTextOverlay") ?: defaults.showTextOverlay,
            showLyrics = obj.bool("showLyrics") ?: defaults.showLyrics,
            karaokeStyle = KaraokeStyle.entries.firstOrNull { it.name == obj.str("karaokeStyle") }
                ?: defaults.karaokeStyle,
            glitchIntensity = obj.num("glitchIntensity")?.toFloat() ?: defaults.glitchIntensity,
            cameraShakeEnabled = obj.bool("cameraShakeEnabled") ?: defaults.cameraShakeEnabled,
            cameraShakeStrength = obj.num("cameraShakeStrength")?.toFloat() ?: defaults.cameraShakeStrength
        )
    }

    /** Decode a legacy `layersJson` array ("[]" or a list of layer objects). */
    fun decodeLayers(json: String?): List<VisualEffect>? {
        if (json.isNullOrBlank()) return null
        val root = try {
            JsonParser(json).parseValue()
        } catch (e: Exception) {
            return null
        }
        return decodeLayerList(root)?.takeIf { it.isNotEmpty() }
    }

    private fun decodeLayerList(value: Any?): List<VisualEffect>? {
        val list = value as? List<*> ?: return null
        val layers = list.mapNotNull { decodeLayer(it as? Map<*, *>) }
        return layers.ifEmpty { null }
    }

    private fun decodeLayer(obj: Map<*, *>?): VisualEffect? {
        if (obj == null) return null
        val id = obj.str("id")
        val name = obj.str("name")
        return when (obj.str("type")) {
            "SpectrumBars" -> VisualEffect.SpectrumBars(
                id = id ?: "spectrum_bars", name = name ?: "Spectrum Bars",
                barCount = obj.num("barCount")?.toInt() ?: 48,
                sensitivity = obj.num("sensitivity")?.toFloat() ?: 1.0f,
                glowIntensity = obj.num("glowIntensity")?.toFloat() ?: 0.85f
            )
            "NeonWave" -> VisualEffect.NeonWave(
                id = id ?: "neon_wave", name = name ?: "Neon Wave",
                amplitude = obj.num("amplitude")?.toFloat() ?: 1.0f,
                glowIntensity = obj.num("glowIntensity")?.toFloat() ?: 0.9f
            )
            "ParticleBurst" -> VisualEffect.ParticleBurst(
                id = id ?: "particle_burst", name = name ?: "Particle Burst",
                particleCount = obj.num("particleCount")?.toInt() ?: 120,
                speed = obj.num("speed")?.toFloat() ?: 1.0f
            )
            "CircularSpectrum" -> VisualEffect.CircularSpectrum(
                id = id ?: "circular_spectrum", name = name ?: "Circular Spectrum",
                barCount = obj.num("barCount")?.toInt() ?: 48,
                sensitivity = obj.num("sensitivity")?.toFloat() ?: 1.0f
            )
            "RadialRings" -> VisualEffect.RadialRings(
                id = id ?: "radial_rings", name = name ?: "Radial Rings",
                ringCount = obj.num("ringCount")?.toInt() ?: 6
            )
            "CyberGrid" -> VisualEffect.CyberGrid(
                id = id ?: "cyber_grid", name = name ?: "Cyber Grid",
                speed = obj.num("speed")?.toFloat() ?: 1.0f
            )
            "NeonLiquidWave" -> VisualEffect.NeonLiquidWave(
                id = id ?: "neon_liquid", name = name ?: "Neon Liquid",
                intensity = obj.num("intensity")?.toFloat() ?: 1.0f
            )
            else -> null // unknown layer type from a newer build: skip it, keep the rest
        }
    }

    private fun decodeBackgroundType(name: String?, assetPath: String?): BackgroundType = when (name) {
        "IMAGE" -> BackgroundType.IMAGE
        // Removed types from older saves: a photo path still shows as a photo,
        // anything else falls back to a plain color background.
        "VIDEO", "ANIMATED_IMAGE" -> if (assetPath != null) BackgroundType.IMAGE else BackgroundType.COLOR
        else -> BackgroundType.COLOR
    }

    /** True when two configs describe the same saved design. */
    fun designEquals(a: VisualizerRenderConfig, b: VisualizerRenderConfig): Boolean =
        encode(a) == encode(b)

    /** Parse "#RRGGBB" / "#AARRGGBB" without android.graphics (unit-testable). */
    fun parseHexColor(hex: String?, fallback: Color): Color {
        if (hex.isNullOrBlank()) return fallback
        val cleaned = hex.trim().removePrefix("#")
        val value = cleaned.toLongOrNull(16) ?: return fallback
        return when (cleaned.length) {
            6 -> Color(0xFF000000L or value)
            8 -> Color(value)
            else -> fallback
        }
    }

    fun toArgbHex(color: Color): String = "#%08x".format(color.toArgb())

    fun toHexColor(color: Color): String = "#%02x%02x%02x".format(
        (color.red * 255).toInt().coerceIn(0, 255),
        (color.green * 255).toInt().coerceIn(0, 255),
        (color.blue * 255).toInt().coerceIn(0, 255)
    )

    private fun quote(s: String): String {
        val sb = StringBuilder("\"")
        for (ch in s) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) sb.append("\\u%04x".format(ch.code)) else sb.append(ch)
            }
        }
        return sb.append('"').toString()
    }

    private fun Map<*, *>.str(key: String): String? = this[key] as? String
    private fun Map<*, *>.num(key: String): Double? = (this[key] as? Number)?.toDouble()
    private fun Map<*, *>.bool(key: String): Boolean? = this[key] as? Boolean

    /** Minimal JSON parser: objects, arrays, strings, numbers, booleans, null. */
    private class JsonParser(private val input: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            val value = readValue()
            skipWhitespace()
            require(pos == input.length) { "Trailing characters" }
            return value
        }

        private fun readValue(): Any? {
            skipWhitespace()
            require(pos < input.length) { "Unexpected end" }
            return when (input[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> readNumber()
            }
        }

        private fun readObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++ // {
            skipWhitespace()
            if (pos < input.length && input[pos] == '}') { pos++; return map }
            while (true) {
                skipWhitespace()
                val key = readString()
                skipWhitespace()
                require(pos < input.length && input[pos] == ':') { "Expected ':'" }
                pos++
                map[key] = readValue()
                skipWhitespace()
                require(pos < input.length) { "Unterminated object" }
                when (input[pos]) {
                    ',' -> pos++
                    '}' -> { pos++; return map }
                    else -> throw IllegalArgumentException("Expected ',' or '}'")
                }
            }
        }

        private fun readArray(): List<Any?> {
            val list = mutableListOf<Any?>()
            pos++ // [
            skipWhitespace()
            if (pos < input.length && input[pos] == ']') { pos++; return list }
            while (true) {
                list.add(readValue())
                skipWhitespace()
                require(pos < input.length) { "Unterminated array" }
                when (input[pos]) {
                    ',' -> pos++
                    ']' -> { pos++; return list }
                    else -> throw IllegalArgumentException("Expected ',' or ']'")
                }
            }
        }

        private fun readString(): String {
            require(pos < input.length && input[pos] == '"') { "Expected string" }
            pos++
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        require(pos < input.length) { "Unterminated escape" }
                        when (val esc = input[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                require(pos + 4 <= input.length) { "Bad unicode escape" }
                                sb.append(input.substring(pos, pos + 4).toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Bad escape: $esc")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun readNumber(): Double {
            val start = pos
            while (pos < input.length && input[pos] in "-+0123456789.eE") pos++
            require(pos > start) { "Expected value" }
            return input.substring(start, pos).toDouble()
        }

        private fun expect(literal: String) {
            require(input.startsWith(literal, pos)) { "Expected $literal" }
            pos += literal.length
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }
    }
}
