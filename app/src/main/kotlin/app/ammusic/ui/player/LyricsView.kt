package app.ammusic.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ammusic.data.UserSettings
import app.ammusic.data.lyrics.LyricLine
import app.ammusic.data.lyrics.Lyrics
import app.ammusic.ui.PlayerModel
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.hovered
import app.ammusic.ui.components.pressable
import app.ammusic.ui.theme.AmTheme
import app.ammusic.youtube.tr
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

val LyricsSoft = Color(0x99FFFFFF)

private const val ResumeAfterMs = 3_000L
private const val LeadMs = 180L
private const val Unsung = 0.4f

enum class LyricsScale(val sizes: List<Float>) {
    Panel(listOf(19f, 22f, 26f)),
    Full(listOf(30f, 36f, 42f)),
}

@Composable
fun LyricsView(player: PlayerModel, scale: LyricsScale, modifier: Modifier = Modifier, horizontalPadding: Dp = 20.dp) {
    val state by player.state.collectAsState()
    val lyrics by player.lyrics.collectAsState()
    val settings by UserSettings.state.collectAsState()
    val translation by player.translation.collectAsState()
    val fontSize = scale.sizes[settings.lyricsSize.coerceIn(0, 2)]
    val style = AmTheme.type.title.copy(fontSize = fontSize.sp, lineHeight = (fontSize * 1.24f).sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.02f * fontSize).sp)
    val synced = lyrics as? Lyrics.Synced
    LaunchedEffect(state.track?.id) { player.loadLyrics() }
    LaunchedEffect(synced, settings.translateLyrics) {
        if (synced != null && settings.translateLyrics) player.loadTranslation(synced.lines.map { it.text })
    }
    Box(modifier.fillMaxSize().fadedEdges()) {
        when (val current = lyrics) {
            null -> if (state.track != null) LyricsSkeleton(horizontalPadding)
            is Lyrics.Synced -> SyncedLyrics(
                lines = current.lines,
                player = player,
                style = style,
                wordByWord = settings.wordByWord,
                translation = translation?.takeIf { settings.translateLyrics && !it.sameLanguage }?.lines,
                horizontalPadding = horizontalPadding,
            )
            is Lyrics.Plain -> PlainLyrics(current.text, style, horizontalPadding)
            Lyrics.None -> Message(tr("Pas de paroles pour ce titre.", "No lyrics for this song."))
        }
    }
}

private fun Modifier.fadedEdges(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(
        Brush.verticalGradient(0f to Color.Transparent, 0.06f to Color.Black, 0.86f to Color.Black, 1f to Color.Transparent),
        blendMode = BlendMode.DstIn,
    )
}

@Composable
private fun SyncedLyrics(
    lines: List<LyricLine>,
    player: PlayerModel,
    style: TextStyle,
    wordByWord: Boolean,
    translation: List<String>?,
    horizontalPadding: Dp,
) {
    val list = rememberLazyListState()
    val position = remember { mutableLongStateOf(player.positionMs) }
    val waves = remember { mutableStateListOf<Wave>() }
    val clock = remember { mutableLongStateOf(0L) }
    val touchedAt = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { now ->
                position.longValue = player.positionMs
                if (waves.isNotEmpty()) {
                    clock.longValue = now
                    waves.removeAll { now - it.startNanos > WaveLifeNanos }
                }
            }
        }
    }
    val shift = { index: Int ->
        var sum = 0f
        if (waves.isNotEmpty()) {
            val now = clock.longValue
            for (wave in waves) {
                val late = (index - wave.pivot).coerceIn(0, 9) * WaveStepNanos
                sum += wave.distance * settle((now - wave.startNanos - late) / 1e9f)
            }
        }
        sum
    }
    val current by remember(lines) { derivedStateOf { lines.indexOfLast { it.startMs <= position.longValue + LeadMs } } }

    BoxWithConstraints(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type == PointerEventType.Scroll) touchedAt.longValue = System.currentTimeMillis()
                }
            }
        },
    ) {
        val viewport = constraints.maxHeight
        val anchor = (viewport * 0.3f).toInt()
        val bottomSpace = with(LocalDensity.current) { (viewport * 0.62f).toDp() }

        LaunchedEffect(current, lines) {
            if (current < 0) return@LaunchedEffect
            while (true) {
                val wait = touchedAt.longValue + ResumeAfterMs - System.currentTimeMillis()
                if (wait <= 0) break
                delay(wait)
            }
            val now = withFrameNanos { it }
            val row = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == current }
            if (row == null) {
                list.animateScrollToItem(current, scrollOffset = -anchor)
                return@LaunchedEffect
            }
            val moved = list.dispatchRawDelta((row.offset - anchor).toFloat())
            if (abs(moved) > 0.5f) {
                clock.longValue = now
                waves.add(Wave(now, moved, current))
            }
        }

        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = horizontalPadding - 12.dp, end = horizontalPadding - 12.dp, top = 40.dp, bottom = bottomSpace),
        ) {
            itemsIndexed(lines, key = { index, _ -> index }) { index, line ->
                LyricRow(
                    line = line,
                    style = style,
                    wordByWord = wordByWord,
                    distance = if (current < 0) 1 else abs(index - current),
                    endMs = lines.getOrNull(index + 1)?.startMs ?: (line.startMs + 4_000L),
                    shift = { shift(index) },
                    position = { position.longValue },
                    translation = translation?.getOrNull(index),
                    onClick = {
                        touchedAt.longValue = 0L
                        player.controller.seekTo(line.startMs)
                    },
                )
            }
        }
    }
}

@Composable
private fun LyricRow(
    line: LyricLine,
    style: TextStyle,
    wordByWord: Boolean,
    distance: Int,
    endMs: Long,
    shift: () -> Float,
    position: () -> Long,
    translation: String?,
    onClick: () -> Unit,
) {
    val playing = distance == 0
    val soft = spring<Float>(dampingRatio = 0.82f, stiffness = 120f)
    val light by animateFloatAsState(if (playing) 1f else 0.32f, soft, label = "light")
    val size by animateFloatAsState(if (playing) 1f else 0.94f, soft, label = "size")
    val haze by animateDpAsState(if (playing) 0.dp else (0.7f * distance.coerceAtMost(4)).dp, spring(stiffness = 120f), label = "haze")
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    Box(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { translationY = shift() }
            .hoverable(source)
            .pressable(scale = 0.985f, label = tr("Aller à ce passage", "Jump to this line"), source = source, onClick = onClick)
            .clip(RoundedCornerShape(12.dp))
            .drawBehind { if (hovered) drawRect(Color.White.copy(alpha = 0.07f)) }
            .padding(vertical = 1.dp)
            .graphicsLayer {
                alpha = light
                scaleX = size
                scaleY = size
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .blur(haze, BlurredEdgeTreatment.Unbounded)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Column {
            when {
                line.text.isBlank() -> InterludeDots(playing, style) {
                    ((position() - line.startMs).toFloat() / (endMs - line.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                }

                playing && wordByWord && line.words.isNotEmpty() -> {
                    val now = position()
                    BasicText(
                        text = buildAnnotatedString {
                            line.words.forEach { word ->
                                val sung = ((now - word.startMs).toFloat() / (word.endMs - word.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                                if (sung <= 0f || sung >= 1f) {
                                    withStyle(SpanStyle(color = Color.White.copy(alpha = if (sung >= 1f) 1f else Unsung))) { append(word.text) }
                                } else {
                                    val head = sung * (word.text.length + 1)
                                    word.text.forEachIndexed { index, letter ->
                                        val lit = (head - index).coerceIn(0f, 1f)
                                        withStyle(SpanStyle(color = Color.White.copy(alpha = Unsung + (1f - Unsung) * lit))) { append(letter) }
                                    }
                                }
                            }
                        },
                        style = style,
                    )
                }

                else -> BasicText(text = line.text, style = style, color = { Color.White })
            }
            if (!translation.isNullOrBlank() && line.text.isNotBlank()) {
                BasicText(
                    text = translation,
                    style = style.copy(fontSize = style.fontSize * 0.56f, lineHeight = style.lineHeight * 0.6f, fontWeight = FontWeight.SemiBold),
                    color = { Color.White.copy(alpha = 0.62f) },
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun InterludeDots(active: Boolean, style: TextStyle, progress: () -> Float) {
    val breath = if (active) {
        rememberInfiniteTransition(label = "dots").animateFloat(0f, 1f, infiniteRepeatable(tween(2_600, easing = LinearEasing)), label = "breath")
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val awake by animateFloatAsState(if (active) 1f else 0f, spring(dampingRatio = 1f, stiffness = 200f), label = "awake")
    val height = with(LocalDensity.current) { style.lineHeight.toDp() }
    Canvas(Modifier.height(height).fillMaxWidth()) {
        val radius = size.height * 0.14f
        val gap = radius * 1.4f
        val filled = progress()
        val swell = 1f + 0.12f * awake * sin(breath.value * 2f * PI.toFloat())
        repeat(3) { index ->
            val lit = if (active) (filled * 3f - index).coerceIn(0f, 1f) else 1f
            val center = Offset((radius + index * (2f * radius + gap)) * swell, size.height / 2f)
            drawCircle(Color.White, radius * swell, center, alpha = if (active) Unsung + (1f - Unsung) * lit else 1f)
        }
    }
}

private class Wave(val startNanos: Long, val distance: Float, val pivot: Int)

private const val WaveStepNanos = 34_000_000L
private const val WaveLifeNanos = 1_600_000_000L

private fun settle(seconds: Float): Float {
    if (seconds <= 0f) return 1f
    val pull = 11.5f
    val damping = 0.86f
    val swing = pull * sqrt(1f - damping * damping)
    return exp(-damping * pull * seconds) * (cos(swing * seconds) + damping * pull / swing * sin(swing * seconds))
}

@Composable
private fun PlainLyrics(text: String, style: TextStyle, horizontalPadding: Dp) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = horizontalPadding, end = horizontalPadding, top = 40.dp, bottom = 120.dp)) {
        AmText(tr("Paroles non synchronisées", "Unsynced lyrics"), style = AmTheme.type.caption, color = LyricsSoft, modifier = Modifier.padding(bottom = 16.dp))
        BasicText(text, style = style.copy(fontSize = style.fontSize * 0.8f, lineHeight = style.lineHeight * 0.85f), color = { Color.White.copy(alpha = 0.9f) })
    }
}

@Composable
private fun Message(text: String) {
    Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
        AmText(text, style = AmTheme.type.headline, color = LyricsSoft)
    }
}

@Composable
private fun LyricsSkeleton(horizontalPadding: Dp) {
    val pulse by rememberInfiniteTransition(label = "lyrics").animateFloat(
        initialValue = 0.10f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse",
    )
    Column(Modifier.padding(start = horizontalPadding, end = horizontalPadding, top = 48.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        listOf(0.78f, 0.55f, 0.84f, 0.42f, 0.7f, 0.6f).forEach { width ->
            Box(Modifier.fillMaxWidth(width).height(22.dp).clip(RoundedCornerShape(8.dp)).drawBehind { drawRect(Color.White, alpha = pulse) })
        }
    }
}
