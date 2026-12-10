package app.ammusic.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.ammusic.ui.theme.AmMotion
import app.ammusic.ui.theme.AmTheme
import app.ammusic.ui.theme.ContinuousShape
import app.ammusic.youtube.tr
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import kotlinx.coroutines.delay

val LocalHazeState = staticCompositionLocalOf<HazeState> { error("HazeState manquant") }

@Composable
fun AmText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = AmTheme.type.body,
    color: Color = AmTheme.colors.text,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign = TextAlign.Unspecified,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = if (textAlign == TextAlign.Unspecified) style else style.copy(textAlign = textAlign),
        color = { color },
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun AmIcon(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = AmTheme.colors.text, size: Dp = 20.dp) {
    Image(icon, contentDescription = null, modifier = modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pressable(
    scale: Float = 0.97f,
    label: String? = null,
    enabled: Boolean = true,
    source: MutableInteractionSource? = null,
    onDoubleClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val own = remember { MutableInteractionSource() }
    val interaction = source ?: own
    val pressed by interaction.collectIsPressedAsState()
    val current by animateFloatAsState(
        targetValue = if (pressed && enabled) scale else 1f,
        animationSpec = if (pressed) AmMotion.press() else AmMotion.release(),
        label = "press",
    )
    graphicsLayer {
        scaleX = current
        scaleY = current
    }
        .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
        .hoverable(interaction)
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClickLabel = label,
            onDoubleClick = onDoubleClick,
            onClick = onClick,
        )
}

fun Modifier.onSecondaryClick(action: (windowPosition: Offset) -> Unit): Modifier = composed {
    var coordinates: LayoutCoordinates? = null
    onGloballyPositioned { coordinates = it }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                    val local = event.changes.first().position
                    val origin = coordinates?.positionInWindow() ?: Offset.Zero
                    event.changes.forEach { it.consume() }
                    action(origin + local)
                }
            }
        }
    }
}

@Composable
fun MutableInteractionSource.hovered(): Boolean {
    val value by collectIsHoveredAsState()
    return value
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Tooltip(text: String?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (text.isNullOrBlank()) {
        Box(modifier) { content() }
        return
    }
    val colors = AmTheme.colors
    TooltipArea(
        tooltip = {
            AmText(
                text = text,
                style = AmTheme.type.caption,
                color = colors.text,
                modifier = Modifier
                    .shadow(8.dp, ContinuousShape(6.dp))
                    .clip(ContinuousShape(6.dp))
                    .background(colors.surfaceHigh)
                    .border(0.5.dp, colors.hairline, ContinuousShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            )
        },
        delayMillis = 650,
        tooltipPlacement = TooltipPlacement.CursorPoint(offset = DpOffset(0.dp, 18.dp)),
        modifier = modifier,
    ) {
        content()
    }
}

@Composable
fun IconButton(
    icon: ImageVector,
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = AmTheme.colors.text,
    iconSize: Dp = 18.dp,
    size: Dp = 32.dp,
    enabled: Boolean = true,
    active: Boolean = false,
) {
    val colors = AmTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val background by animateColorAsState(
        when {
            active -> colors.selection
            hovered && enabled -> colors.hover
            else -> Color.Transparent
        },
        AmMotion.hover(),
        label = "iconButton",
    )
    Tooltip(label, modifier) {
        Box(
            Modifier
                .size(size)
                .pressable(scale = 0.88f, label = label, enabled = enabled, source = source, onClick = onClick)
                .clip(CircleShape)
                .background(background),
            contentAlignment = Alignment.Center,
        ) {
            AmIcon(icon, tint = if (enabled) tint else tint.copy(alpha = 0.35f), size = iconSize)
        }
    }
}

private val Vibrancy = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.7f) })

@Composable
fun Modifier.glass(
    shape: Shape,
    tintAlpha: Float = 0.72f,
    bordered: Boolean = false,
    base: Color = AmTheme.colors.glass,
    blur: Dp = 30.dp,
    fade: HazeProgressive? = null,
): Modifier {
    val style = HazeBlurStyle {
        blurRadius(blur)
        backgroundColor(base)
        colorEffects(listOf(HazeColorEffect.colorFilter(Vibrancy), HazeColorEffect.tint(base.copy(alpha = tintAlpha))))
        fallbackColorEffect(HazeColorEffect.tint(base.copy(alpha = 0.97f)))
        if (fade != null) progressive(fade)
    }
    val blurred = clip(shape).hazeBlur(HazeInput.Sources(LocalHazeState.current), style)
    return if (bordered) blurred.rim(shape) else blurred
}

@Composable
fun Modifier.rim(shape: Shape, strength: Float = 1f): Modifier {
    val dark = AmTheme.colors.isDark
    val light = Color.White.copy(alpha = (if (dark) 0.2f else 0.85f) * strength)
    val edge = if (dark) Color.White.copy(alpha = 0.05f * strength) else Color.Black.copy(alpha = 0.09f * strength)
    return drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val brush = Brush.verticalGradient(listOf(light, edge))
        val stroke = Stroke(1.dp.toPx())
        onDrawWithContent {
            drawContent()
            drawPath(path, brush, style = stroke)
        }
    }
}

class Entrance(private val enabled: Boolean) {
    private var startedAt = 0L

    fun admit(): Boolean {
        if (!enabled) return false
        val now = System.nanoTime()
        if (startedAt == 0L) startedAt = now
        return now - startedAt < EntranceWindowNanos
    }
}

private const val EntranceWindowNanos = 450_000_000L

val LocalEntrance = staticCompositionLocalOf<Entrance?> { null }

@Composable
fun rememberEntrance(): Entrance {
    var seen by rememberSaveable { mutableStateOf(false) }
    val entrance = remember { Entrance(enabled = !seen && !AmMotion.reduced) }
    SideEffect { seen = true }
    return entrance
}

fun Modifier.cascade(index: Int): Modifier = composed {
    val entrance = LocalEntrance.current
    val animate = remember { entrance?.admit() == true }
    if (!animate) return@composed Modifier
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index.coerceIn(0, 8) * 36L)
        progress.animateTo(1f, AmMotion.enter(AmMotion.Slow))
    }
    graphicsLayer {
        val value = progress.value
        alpha = value
        translationY = (1f - value) * 12.dp.toPx()
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, top: Dp = 34.dp, onMore: (() -> Unit)? = null) {
    val colors = AmTheme.colors
    Row(modifier.fillMaxWidth().padding(top = top, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onMore == null) {
            AmText(title, style = AmTheme.type.section, maxLines = 1, modifier = Modifier.weight(1f))
            return@Row
        }
        val source = remember { MutableInteractionSource() }
        val hovered = source.hovered()
        val nudge by animateFloatAsState(if (hovered) 1f else 0f, AmMotion.settle(), label = "chevron")
        Row(
            Modifier.weight(1f, fill = false).pressable(scale = 0.98f, label = tr("Tout voir", "See all"), source = source, onClick = onMore),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AmText(title, style = AmTheme.type.section, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            AmIcon(
                icon = AmIcons.ChevronRight,
                tint = if (hovered) colors.text else colors.textTertiary,
                size = 18.dp,
                modifier = Modifier.padding(start = 3.dp, top = 1.dp).graphicsLayer { translationX = nudge * 3.dp.toPx() },
            )
        }
    }
}

fun Modifier.hairlineBelow(color: Color, start: Dp = 0.dp, end: Dp = 0.dp): Modifier = drawBehind {
    val y = size.height - 0.5f
    drawLine(color, Offset(start.toPx(), y), Offset(size.width - end.toPx(), y), 1f)
}
