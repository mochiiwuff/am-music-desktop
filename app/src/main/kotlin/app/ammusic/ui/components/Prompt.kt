package app.ammusic.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import app.ammusic.ui.theme.AmTheme
import app.ammusic.youtube.tr

@Immutable
class PromptRequest(
    val title: String,
    val confirm: String,
    val initial: String? = null,
    val message: String? = null,
    val placeholder: String = "",
    val thumbnail: String? = null,
    val destructive: Boolean = false,
    val onConfirm: (String) -> Unit,
)

@Composable
fun PromptHost(request: PromptRequest?, onDismiss: () -> Unit) {
    val current = request ?: return
    val colors = AmTheme.colors
    val appear = remember(current) { Animatable(0f) }
    LaunchedEffect(current) { appear.animateTo(1f, spring(dampingRatio = 0.84f, stiffness = 520f)) }
    var text by remember(current) { mutableStateOf(current.initial.orEmpty()) }
    val focus = remember { FocusRequester() }
    val valid = current.initial == null || text.isNotBlank()
    val confirm = {
        if (valid) {
            onDismiss()
            current.onConfirm(text.trim())
        }
    }
    LaunchedEffect(current) { if (current.initial != null) runCatching { focus.requestFocus() } }
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = 0.42f * appear.value.coerceIn(0f, 1f)) }
            .pointerInput(current) { awaitPointerEventScope { while (true) { awaitPointerEvent().changes.forEach { it.consume() } } } }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Escape -> {
                        onDismiss()
                        true
                    }
                    Key.Enter, Key.NumPadEnter -> {
                        confirm()
                        true
                    }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .width(380.dp)
                .graphicsLayer {
                    val p = appear.value
                    alpha = p.coerceIn(0f, 1f)
                    scaleX = 0.94f + 0.06f * p
                    scaleY = scaleX
                }
                .shadow(36.dp, RoundedCornerShape(16.dp), ambientColor = Color(0x66000000), spotColor = Color(0x80000000))
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surface)
                .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (current.initial != null) {
                Cover(current.thumbnail, Modifier.size(84.dp), corner = 10.dp, requestSize = ListCoverSize, elevated = true, glyph = AmIcons.Playlist)
                Spacer(Modifier.height(16.dp))
            }
            AmText(current.title, style = AmTheme.type.section)
            if (current.message != null) {
                AmText(current.message, style = AmTheme.type.subhead, color = colors.textSecondary, modifier = Modifier.padding(top = 6.dp))
            }
            if (current.initial != null) {
                AmTextField(
                    value = text,
                    onChange = { text = it },
                    placeholder = current.placeholder,
                    icon = null,
                    focus = focus,
                    onSubmit = confirm,
                    height = 34.dp,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(tr("Annuler", "Cancel"), onClick = onDismiss, modifier = Modifier.weight(1f))
                PillButton(current.confirm, onClick = confirm, filled = true, enabled = valid, modifier = Modifier.weight(1f))
            }
        }
    }
}
