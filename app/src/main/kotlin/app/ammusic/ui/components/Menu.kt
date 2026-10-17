package app.ammusic.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.ammusic.ui.theme.AmTheme
import kotlin.math.roundToInt

private val Destructive = Color(0xFFFF453A)

sealed interface MenuEntry {
    @Immutable
    class Action(
        val label: String,
        val icon: ImageVector? = null,
        val destructive: Boolean = false,
        val enabled: Boolean = true,
        val onClick: () -> Unit,
    ) : MenuEntry

    @Immutable
    class Submenu(val label: String, val icon: ImageVector?, val entries: List<MenuEntry>) : MenuEntry

    @Immutable
    class Header(val title: String, val subtitle: String, val thumbnail: String?, val circle: Boolean = false) : MenuEntry

    data object Divider : MenuEntry
}

@Immutable
class MenuRequest(val entries: List<MenuEntry>, val at: Offset)

@Composable
fun MenuHost(request: MenuRequest?, onDismiss: () -> Unit) {
    val current = request ?: return
    var submenu by remember(current) { mutableStateOf<Pair<MenuEntry.Submenu, Rect>?>(null) }
    Box(
        Modifier.fillMaxSize().pointerInput(current) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type == PointerEventType.Press && event.changes.none { it.isConsumed }) {
                        event.changes.forEach { it.consume() }
                        onDismiss()
                    }
                }
            }
        },
    ) {
        Anchored(current.at, below = true) {
            MenuPanel(current.entries, onDismiss, onSubmenu = { entry, bounds -> submenu = if (entry == null) null else entry to bounds!! })
        }
        submenu?.let { (entry, bounds) ->
            Anchored(Offset(bounds.right - 4f, bounds.top - 6f), below = true, flipFrom = bounds.left + 4f) {
                MenuPanel(entry.entries, onDismiss, onSubmenu = { _, _ -> })
            }
        }
    }
}

@Composable
private fun Anchored(at: Offset, below: Boolean, flipFrom: Float? = null, content: @Composable () -> Unit) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 1f, stiffness = 1600f)) }
    Layout(
        content = content,
        modifier = Modifier.fillMaxSize().graphicsLayer {
            alpha = appear.value
        },
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = (constraints.maxHeight - 16).coerceAtLeast(0)))
        layout(constraints.maxWidth, constraints.maxHeight) {
            val right = at.x + placeable.width
            val x = when {
                right <= constraints.maxWidth - 8 -> at.x
                flipFrom != null -> flipFrom - placeable.width
                else -> constraints.maxWidth - 8f - placeable.width
            }.coerceAtLeast(8f)
            val y = if (below && at.y + placeable.height > constraints.maxHeight - 8) {
                (constraints.maxHeight - 8f - placeable.height).coerceAtLeast(8f)
            } else {
                at.y
            }
            placeable.place(IntOffset(x.roundToInt(), y.roundToInt()))
        }
    }
}

@Composable
private fun MenuPanel(entries: List<MenuEntry>, onDismiss: () -> Unit, onSubmenu: (MenuEntry.Submenu?, Rect?) -> Unit) {
    val colors = AmTheme.colors
    val shape = RoundedCornerShape(10.dp)
    val appear = remember { Animatable(0.96f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 1400f)) }
    Column(
        Modifier
            .width(248.dp)
            .graphicsLayer {
                scaleX = appear.value
                scaleY = appear.value
                transformOrigin = TransformOrigin(0f, 0f)
            }
            .shadow(22.dp, shape, ambientColor = Color(0x66000000), spotColor = Color(0x80000000))
            .glass(shape, tintAlpha = 0.8f, bordered = true, base = colors.surfaceHigh)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent().changes.forEach { if (it.pressed) it.consume() }
                    }
                }
            }
            .verticalScroll(rememberScrollState())
            .padding(5.dp),
    ) {
        entries.forEach { entry ->
            when (entry) {
                is MenuEntry.Header -> Row(Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(entry.thumbnail, Modifier.size(38.dp), corner = 5.dp, requestSize = ListCoverSize, circle = entry.circle)
                    Column(Modifier.padding(start = 10.dp)) {
                        AmText(entry.title, style = AmTheme.type.headline, maxLines = 1)
                        if (entry.subtitle.isNotBlank()) AmText(entry.subtitle, style = AmTheme.type.footnote, color = colors.textSecondary, maxLines = 1)
                    }
                }

                MenuEntry.Divider -> Box(Modifier.padding(horizontal = 8.dp, vertical = 5.dp).fillMaxWidth().height(1.dp).background(colors.hairline))

                is MenuEntry.Action -> MenuRow(entry.label, entry.icon, entry.destructive, entry.enabled, hasSubmenu = false, onHover = { onSubmenu(null, null) }) {
                    onDismiss()
                    entry.onClick()
                }

                is MenuEntry.Submenu -> {
                    var bounds by remember { mutableStateOf(Rect.Zero) }
                    MenuRow(
                        label = entry.label,
                        icon = entry.icon,
                        destructive = false,
                        enabled = entry.entries.isNotEmpty(),
                        hasSubmenu = true,
                        modifier = Modifier.onGloballyPositioned { bounds = it.boundsInWindow() },
                        onHover = { onSubmenu(entry, bounds) },
                        onClick = { onSubmenu(entry, bounds) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuRow(
    label: String,
    icon: ImageVector?,
    destructive: Boolean,
    enabled: Boolean,
    hasSubmenu: Boolean,
    modifier: Modifier = Modifier,
    onHover: () -> Unit,
    onClick: () -> Unit,
) {
    val colors = AmTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered() && enabled
    LaunchedEffect(hovered) { if (hovered) onHover() }
    val tint = when {
        !enabled -> colors.textTertiary
        hovered -> Color.White
        destructive -> Destructive
        else -> colors.text
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(30.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (hovered) colors.accent else Color.Transparent)
            .hoverable(source)
            .pressable(scale = 1f, label = label, enabled = enabled, source = source, onClick = onClick)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            AmIcon(icon, tint = tint, size = 16.dp)
            Spacer(Modifier.width(10.dp))
        }
        AmText(label, style = AmTheme.type.subhead, color = tint, maxLines = 1, modifier = Modifier.weight(1f))
        if (hasSubmenu) AmIcon(AmIcons.ChevronRight, tint = tint, size = 13.dp)
    }
}
