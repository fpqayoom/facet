package dev.facet.keyboard.domain

import kotlinx.serialization.Serializable

/** Colors are ARGB longs so themes stay portable JSON. */
@Serializable
sealed interface Background {
    @Serializable data class Solid(val color: Long) : Background
    @Serializable data class Gradient(val colors: List<Long>, val angleDeg: Float = 90f) : Background
    /** [uri] is a file inside app storage; it does not travel with exports. */
    @Serializable data class Image(val uri: String, val dim: Float = 0.35f) : Background
}

@Serializable enum class KeyShape { ROUNDED, CUT, PILL }

@Serializable
data class KeyStyle(
    val fill: Long = 0xFF262A36,
    val label: Long = 0xFFF1F2F8,
    val hint: Long = 0xFF9CA3B8,
    val cornerRadiusDp: Float = 10f,
    val borderWidthDp: Float = 0f,
    val borderColor: Long = 0xFF3B4153,
    val fillEnd: Long? = null,
    val shape: KeyShape = KeyShape.ROUNDED,
)

@Serializable
data class KeyboardTheme(
    val id: String = "default",
    val name: String = "Midnight",
    val dynamicColor: Boolean = true,
    val background: Background = Background.Solid(0xFF12141B),
    val key: KeyStyle = KeyStyle(),
    val fontFamily: String = "system",
    val labelSizeSp: Float = 20f,
    val keyHeightDp: Float = 52f,
    val keyGapDp: Float = 5f,
    val schemaVersion: Int = 1,
) {
    /** Clamps imported values so a bad file cannot make the keyboard unusable. */
    fun sanitized() = copy(
        name = name.take(40).ifBlank { "Theme" },
        labelSizeSp = labelSizeSp.within(12f, 30f, 20f),
        keyHeightDp = keyHeightDp.within(40f, 72f, 52f),
        keyGapDp = keyGapDp.within(0f, 12f, 5f),
        key = key.copy(
            cornerRadiusDp = key.cornerRadiusDp.within(0f, 28f, 10f),
            borderWidthDp = key.borderWidthDp.within(0f, 4f, 0f),
        ),
        background = when (val b = background) {
            is Background.Gradient ->
                if (b.colors.size < 2) Background.Solid(b.colors.firstOrNull() ?: 0xFF12141B)
                else b.copy(colors = b.colors.take(5), angleDeg = b.angleDeg.within(0f, 360f, 90f))
            is Background.Image -> b.copy(dim = b.dim.within(0f, 0.9f, 0.35f))
            is Background.Solid -> b
        },
    )

    private fun Float.within(min: Float, max: Float, fallback: Float) =
        if (isNaN()) fallback else coerceIn(min, max)
}

object ThemePresets {
    private fun preset(name: String, background: Background, style: KeyStyle) =
        KeyboardTheme("preset-$name", name, dynamicColor = false, background = background, key = style)

    val all = listOf(
        KeyboardTheme(id = "preset-you", name = "Material You"),
        preset("Midnight", Background.Solid(0xFF12141B), KeyStyle()),
        preset("Paper", Background.Solid(0xFFE9EAF0),
            KeyStyle(0xFFFFFFFF, 0xFF1B1D24, 0xFF666B7A, borderColor = 0xFFC9CCD8)),
        preset("Aurora", Background.Gradient(listOf(0xFF1B1446, 0xFF0F5E63), 45f),
            KeyStyle(0x33FFFFFF, 0xFFFFFFFF, 0xFFB8F2E6, 14f, 1f, 0x66FFFFFF)),
        preset("Sunset", Background.Gradient(listOf(0xFF3B1C5A, 0xFFC2485B)),
            KeyStyle(0xFF2B1B3D, 0xFFFFF1E8, 0xFFFFB4A2, shape = KeyShape.PILL, fillEnd = 0xFF4A2545)),
        preset("Circuit", Background.Solid(0xFF050807),
            KeyStyle(0xFF0E1A14, 0xFF7CFFB2, 0xFF3FAE76, 8f, 1f, 0xFF1F6B45, shape = KeyShape.CUT)),
    )
}
