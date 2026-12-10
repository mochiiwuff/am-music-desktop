package app.ammusic.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ammusic.ui.theme.AmMotion
import app.ammusic.ui.theme.AmTheme

@Composable
fun SegmentedControl(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val colors = AmTheme.colors
    val position by animateFloatAsState(selected.toFloat(), AmMotion.settle(), label = "segment")
    val pill = if (colors.isDark) Color.White.copy(alpha = 0.2f) else Color.White
    Row(
        modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(colors.text.copy(alpha = if (colors.isDark) 0.08f else 0.06f))
            .drawBehind {
                val cell = size.width / options.size
                val inset = 2.dp.toPx()
                val thumb = Size(cell - 2 * inset, size.height - 2 * inset)
                val at = Offset(position * cell + inset, inset)
                val round = CornerRadius(thumb.height / 2f)
                if (!colors.isDark) drawRoundRect(Color.Black.copy(alpha = 0.08f), at + Offset(0f, 1.dp.toPx()), thumb, round)
                drawRoundRect(pill, at, thumb, round)
            },
    ) {
        options.forEachIndexed { index, option ->
            Box(Modifier.weight(1f).fillMaxHeight().pressable(scale = 0.97f, label = option) { onSelect(index) }, contentAlignment = Alignment.Center) {
                AmText(
                    text = option,
                    style = AmTheme.type.footnote.copy(fontWeight = if (index == selected) FontWeight.SemiBold else FontWeight.Normal),
                    color = if (index == selected) colors.text else colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
    }
}

@Composable
fun Switch(checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val colors = AmTheme.colors
    val position by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.72f, stiffness = 520f), label = "switch")
    val track by animateColorAsState(if (checked) colors.accent else colors.text.copy(alpha = 0.16f), AmMotion.enter(AmMotion.Quick), label = "track")
    Box(
        modifier
            .size(width = 38.dp, height = 22.dp)
            .pressable(scale = 0.94f) { onChange(!checked) }
            .clip(CircleShape)
            .background(track)
            .padding(2.dp),
    ) {
        Box(
            Modifier
                .offset(x = 16.dp * position)
                .size(18.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

@Composable
fun ThinSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = AmTheme.colors.text,
    trackColor: Color = AmTheme.colors.text.copy(alpha = 0.16f),
    onRelease: (Float) -> Unit = {},
    thin: Dp = 4.dp,
    thick: Dp = 6.dp,
    knob: Boolean = true,
    animate: Boolean = false,
) {
    var dragging by remember { mutableStateOf(false) }
    var local by remember { mutableFloatStateOf(value) }
    val change by rememberUpdatedState(onChange)
    val release by rememberUpdatedState(onRelease)
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val active = dragging || hovered
    val thickness by animateDpAsState(if (active) thick else thin, spring(dampingRatio = 0.86f, stiffness = 700f), label = "thickness")
    val knobScale by animateFloatAsState(if (active && knob) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 700f), label = "knob")
    val target = value.coerceIn(0f, 1f)
    val shown by animateFloatAsState(
        targetValue = if (dragging) local else target,
        animationSpec = if (!animate || dragging) snap() else AmMotion.enter(AmMotion.Quick),
        label = "sliderFill",
    )

    Canvas(
        modifier
            .fillMaxWidth()
            .height(20.dp)
            .hoverable(source)
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    dragging = true
                    local = (down.position.x / size.width).coerceIn(0f, 1f)
                    change(local)
                    drag(down.id) { event ->
                        local = (event.position.x / size.width).coerceIn(0f, 1f)
                        change(local)
                        event.consume()
                    }
                    dragging = false
                    release(local)
                }
            },
    ) {
        val height = thickness.toPx()
        val top = (size.height - height) / 2f
        val radius = CornerRadius(height / 2f)
        drawRoundRect(trackColor, Offset(0f, top), Size(size.width, height), radius)
        drawRoundRect(color, Offset(0f, top), Size((size.width * shown).coerceAtLeast(height), height), radius)
        if (knobScale > 0.01f) {
            drawCircle(Color.Black.copy(alpha = 0.18f), 7.dp.toPx() * knobScale, Offset(size.width * shown, size.height / 2f + 0.8f))
            drawCircle(Color.White, 6.5.dp.toPx() * knobScale, Offset(size.width * shown, size.height / 2f))
        }
    }
}

fun Modifier.onWheel(handler: (Float) -> Unit): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type == PointerEventType.Scroll) {
                val delta = event.changes.first().scrollDelta.y
                if (delta != 0f) {
                    handler(delta)
                    event.changes.forEach { it.consume() }
                }
            }
        }
    }
}

object TextFocus {
    private var count = 0

    val active: Boolean get() = count > 0

    fun changed(focused: Boolean) {
        count = (count + if (focused) 1 else -1).coerceAtLeast(0)
    }
}

@Composable
fun AmTextField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = AmIcons.Search,
    focus: FocusRequester = remember { FocusRequester() },
    onSubmit: () -> Unit = {},
    onFocus: (Boolean) -> Unit = {},
    height: Dp = 30.dp,
) {
    val colors = AmTheme.colors
    var focused by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (focused) TextFocus.changed(false) } }
    val border by animateColorAsState(if (focused) colors.accent.copy(alpha = 0.55f) else Color.Transparent, AmMotion.hover(), label = "fieldBorder")
    Row(
        modifier
            .height(height)
            .clip(CircleShape)
            .background(colors.text.copy(alpha = if (focused) 0.1f else 0.07f))
            .drawBehind {
                drawRoundRect(border, cornerRadius = CornerRadius(size.height / 2f), style = Stroke(2.dp.toPx()))
            }
            .padding(start = 11.dp, end = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            AmIcon(icon, tint = colors.textSecondary, size = 15.dp)
            Spacer(Modifier.width(7.dp))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) AmText(placeholder, style = AmTheme.type.subhead.copy(fontWeight = FontWeight.Normal), color = colors.textTertiary, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = AmTheme.type.subhead.copy(color = colors.text, fontWeight = FontWeight.Normal),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }, onDone = { onSubmit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .onFocusChanged {
                        if (it.isFocused != focused) TextFocus.changed(it.isFocused)
                        focused = it.isFocused
                        onFocus(it.isFocused)
                    },
            )
        }
        if (value.isNotEmpty()) {
            Box(
                Modifier.size(16.dp).pressable(scale = 0.85f) { onChange("") }.clip(CircleShape).background(colors.textTertiary),
                contentAlignment = Alignment.Center,
            ) {
                AmIcon(AmIcons.Close, tint = colors.background, size = 11.dp)
            }
        }
    }
}

@Composable
fun scrollbarStyle(): ScrollbarStyle {
    val colors = AmTheme.colors
    return ScrollbarStyle(
        minimalHeight = 32.dp,
        thickness = 6.dp,
        shape = CircleShape,
        hoverDurationMillis = AmMotion.Quick,
        unhoverColor = colors.text.copy(alpha = 0.12f),
        hoverColor = colors.text.copy(alpha = 0.3f),
    )
}
