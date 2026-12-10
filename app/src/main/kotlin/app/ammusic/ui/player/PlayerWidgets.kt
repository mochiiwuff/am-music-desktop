package app.ammusic.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import app.ammusic.ui.components.AmIcon
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.pressable
import app.ammusic.ui.theme.AmMotion
import app.ammusic.youtube.model.thumbnailAt
import app.ammusic.youtube.tr
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Immutable
data class PlayerColors(val base: Color, val glow: Color, val shade: Color)

private val DefaultColors = PlayerColors(Color(0xFF17151A), Color(0xFF4A3A46), Color(0xFF2B2630))

private class Swatch(val hue: Float, val saturation: Float, val lightness: Float, val population: Int)

private fun hsl(r: Float, g: Float, b: Float): FloatArray {
    val high = max(r, max(g, b))
    val low = min(r, min(g, b))
    val lightness = (high + low) / 2f
    if (high == low) return floatArrayOf(0f, 0f, lightness)
    val delta = high - low
    val saturation = if (lightness > 0.5f) delta / (2f - high - low) else delta / (high + low)
    val hue = when (high) {
        r -> ((g - b) / delta + (if (g < b) 6f else 0f))
        g -> (b - r) / delta + 2f
        else -> (r - g) / delta + 4f
    } * 60f
    return floatArrayOf(hue, saturation, lightness)
}

private fun swatches(pixels: IntArray): List<Swatch> {
    val counts = HashMap<Int, IntArray>()
    for (pixel in pixels) {
        if ((pixel ushr 24) < 128) continue
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        val key = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
        val bucket = counts.getOrPut(key) { IntArray(4) }
        bucket[0] += r
        bucket[1] += g
        bucket[2] += b
        bucket[3]++
    }
    return counts.values.map { bucket ->
        val n = bucket[3].toFloat()
        val values = hsl(bucket[0] / n / 255f, bucket[1] / n / 255f, bucket[2] / n / 255f)
        Swatch(values[0], values[1], values[2], bucket[3])
    }
}

private fun tone(swatch: Swatch?, lightness: Float, fallback: Color): Color {
    if (swatch == null) return fallback
    val saturation = if (swatch.saturation > 0.08f) swatch.saturation.coerceIn(0.35f, 0.8f) else swatch.saturation
    return Color.hsl(swatch.hue.coerceIn(0f, 359.9f), saturation, lightness)
}

private fun extract(pixels: IntArray): PlayerColors {
    val all = swatches(pixels)
    if (all.isEmpty()) return DefaultColors
    val dominant = all.maxBy { it.population }
    val vibrant = all.maxByOrNull { it.population * it.saturation * it.saturation * (1f - abs(it.lightness - 0.5f) * 1.6f).coerceAtLeast(0f) }
    val second = all.filter { vibrant == null || hueDistance(it.hue, vibrant.hue) > 40f }
        .maxByOrNull { it.population * (0.3f + it.saturation) } ?: dominant
    return PlayerColors(
        base = tone(dominant, 0.12f, DefaultColors.base),
        glow = tone(vibrant ?: dominant, 0.40f, DefaultColors.glow),
        shade = tone(second, 0.28f, DefaultColors.shade),
    )
}

private fun hueDistance(a: Float, b: Float): Float {
    val d = abs(a - b) % 360f
    return if (d > 180f) 360f - d else d
}

@Composable
fun rememberPlayerColors(artworkUrl: String?, stiffness: Float = 18f): PlayerColors {
    val context = LocalPlatformContext.current
    var target by remember { mutableStateOf(DefaultColors) }
    LaunchedEffect(artworkUrl) {
        if (artworkUrl == null) return@LaunchedEffect
        val request = ImageRequest.Builder(context).data(artworkUrl.thumbnailAt(120)).size(64).build()
        val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: return@LaunchedEffect
        target = withContext(Dispatchers.Default) {
            runCatching {
                val bitmap = image.toBitmap()
                val pixels = IntArray(bitmap.width * bitmap.height)
                for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) pixels[y * bitmap.width + x] = bitmap.getColor(x, y)
                extract(pixels)
            }.getOrDefault(DefaultColors)
        }
    }
    val slow = spring<Color>(stiffness = stiffness)
    val base by animateColorAsState(target.base, slow, label = "base")
    val glow by animateColorAsState(target.glow, slow, label = "glow")
    val shade by animateColorAsState(target.shade, slow, label = "shade")
    return PlayerColors(base, glow, shade)
}

@Composable
fun ArtworkWash(url: String?, colors: PlayerColors, modifier: Modifier = Modifier, moving: Boolean = false) {
    val live = moving && !AmMotion.reduced
    val drift by animateFloatAsState(if (live) 1f else 0f, AmMotion.settle(), label = "washDrift")
    val phase = remember { Animatable(0f) }
    LaunchedEffect(live, url) {
        if (!live) return@LaunchedEffect
        while (true) phase.animateTo(phase.value + (2f * PI).toFloat(), tween(40_000, easing = LinearEasing))
    }
    val t = phase.value
    Canvas(modifier.fillMaxSize().clipToBounds()) {
        drawRect(colors.base)
        val w = size.width
        val h = size.height
        val span = size.maxDimension
        val amount = drift
        val glowAt = Offset(
            w * (0.30f + 0.10f * sin(t) * amount),
            h * (0.22f + 0.08f * cos(t * 0.85f) * amount),
        )
        val shadeAt = Offset(
            w * (0.78f + 0.09f * cos(t * 0.7f + 1.2f) * amount),
            h * (0.78f + 0.10f * sin(t * 0.9f + 0.4f) * amount),
        )
        val midAt = Offset(
            w * (0.52f + 0.08f * sin(t * 0.55f + 2.1f) * amount),
            h * (0.48f + 0.07f * cos(t * 0.65f + 0.8f) * amount),
        )
        val glowR = span * (0.72f + 0.04f * sin(t * 1.3f) * amount)
        val shadeR = span * (0.62f + 0.03f * cos(t * 1.1f) * amount)
        val midR = span * (0.48f + 0.03f * sin(t * 0.9f + 1f) * amount)
        drawRect(
            Brush.radialGradient(
                listOf(colors.glow.copy(alpha = 0.58f), colors.glow.copy(alpha = 0.18f), Color.Transparent),
                glowAt,
                glowR,
            ),
        )
        drawRect(
            Brush.radialGradient(
                listOf(colors.shade.copy(alpha = 0.48f), colors.shade.copy(alpha = 0.12f), Color.Transparent),
                shadeAt,
                shadeR,
            ),
        )
        drawRect(
            Brush.radialGradient(
                listOf(colors.glow.copy(alpha = 0.22f), Color.Transparent),
                midAt,
                midR,
            ),
        )
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.62f))))
    }
}

private val PauseShape = floatArrayOf(
    0.24f, 0.18f, 0.42f, 0.18f, 0.42f, 0.82f, 0.24f, 0.82f,
    0.58f, 0.18f, 0.76f, 0.18f, 0.76f, 0.82f, 0.58f, 0.82f,
)
private val PlayShape = floatArrayOf(
    0.28f, 0.16f, 0.56f, 0.33f, 0.56f, 0.67f, 0.28f, 0.84f,
    0.56f, 0.33f, 0.84f, 0.50f, 0.84f, 0.50f, 0.56f, 0.67f,
)

@Composable
fun PlayPauseIcon(playing: Boolean, color: Color, size: Dp, modifier: Modifier = Modifier) {
    val morph by animateFloatAsState(if (playing) 0f else 1f, if (AmMotion.reduced) snap() else spring(dampingRatio = 1f, stiffness = 620f), label = "playPause")
    val path = remember { Path() }
    Canvas(modifier.size(size)) {
        val side = this.size.minDimension
        path.rewind()
        for (quad in 0 until 2) {
            for (point in 0 until 4) {
                val i = (quad * 4 + point) * 2
                val x = lerp(PauseShape[i], PlayShape[i], morph) * side
                val y = lerp(PauseShape[i + 1], PlayShape[i + 1], morph) * side
                if (point == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }
        drawPath(path, color)
        drawPath(path, color, style = Stroke(width = side * 0.07f, join = StrokeJoin.Round))
    }
}

@Composable
fun HeartButton(liked: Boolean, onToggle: () -> Unit, tint: Color, likedTint: Color, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    val scale = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(liked) }
    LaunchedEffect(liked) {
        if (liked && !previous && !AmMotion.reduced) {
            scale.snapTo(0.7f)
            scale.animateTo(1f, AmMotion.bounce())
        }
        previous = liked
    }
    Box(
        modifier.size(size + 14.dp).pressable(scale = 0.85f, label = if (liked) tr("Ne plus aimer", "Unlike") else tr("J'aime", "Like"), onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        AmIcon(
            icon = if (liked) AmIcons.HeartFilled else AmIcons.Heart,
            tint = if (liked) likedTint else tint,
            size = size,
            modifier = Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
        )
    }
}

fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}
