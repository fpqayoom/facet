package dev.facet.keyboard.ui

import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.facet.keyboard.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

private fun Color.argb() = toArgb().toLong() and 0xFFFFFFFFL

/** Applies Material You colors on top of the stored theme where the device supports it. */
@Composable
fun KeyboardTheme.resolved(): KeyboardTheme {
    if (!dynamicColor || Build.VERSION.SDK_INT < 31) return this
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val colors = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    return copy(
        background = background as? Background.Image ?: Background.Solid(colors.surfaceContainer.argb()),
        key = key.copy(
            fill = (if (dark) colors.surfaceContainerHighest else colors.surfaceContainerLowest).argb(),
            fillEnd = null, label = colors.onSurface.argb(), hint = colors.onSurfaceVariant.argb(),
            borderColor = colors.primaryContainer.argb(),
        ),
    )
}

fun KeyStyle.outline(): Shape = when (shape) {
    KeyShape.ROUNDED -> RoundedCornerShape(cornerRadiusDp.dp)
    KeyShape.CUT -> CutCornerShape(cornerRadiusDp.dp)
    KeyShape.PILL -> RoundedCornerShape(percent = 50)
}

fun KeyStyle.brush(pressed: Boolean): Brush = when {
    pressed -> SolidColor(Color(borderColor))
    fillEnd != null -> Brush.verticalGradient(listOf(Color(fill), Color(fillEnd)))
    else -> SolidColor(Color(fill))
}

fun KeyboardTheme.font(): FontFamily = when (fontFamily) {
    "serif" -> FontFamily.Serif
    "mono" -> FontFamily.Monospace
    "cursive" -> FontFamily.Cursive
    else -> FontFamily.Default
}

private class AngledGradient(val colors: List<Color>, val degrees: Float) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val radians = degrees * PI.toFloat() / 180f
        val direction = Offset(cos(radians), sin(radians))
        val half = direction * (abs(direction.x) * size.width / 2 + abs(direction.y) * size.height / 2)
        val center = Offset(size.width / 2, size.height / 2)
        return LinearGradientShader(center - half, center + half, colors)
    }
}

@Composable
fun KeyboardBackground(background: Background, modifier: Modifier, content: @Composable () -> Unit) {
    val brush = when (background) {
        is Background.Solid -> SolidColor(Color(background.color))
        is Background.Gradient -> AngledGradient(background.colors.map { Color(it) }, background.angleDeg)
        is Background.Image -> SolidColor(Color(0xFF12141B))
    }
    Box(modifier.background(brush)) {
        if (background is Background.Image) {
            val image by produceState<ImageBitmap?>(null, background.uri) {
                value = withContext(Dispatchers.IO) { decodeSampled(background.uri) }
            }
            image?.let { Image(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = background.dim)))
        }
        content()
    }
}

private fun decodeSampled(path: String): ImageBitmap? = runCatching {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, options)
    var sample = 1
    while (maxOf(options.outWidth, options.outHeight) / sample > 1440) sample *= 2
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}.getOrNull()
