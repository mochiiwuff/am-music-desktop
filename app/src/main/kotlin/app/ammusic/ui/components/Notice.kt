package app.ammusic.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.ammusic.data.library.LibraryNotice
import app.ammusic.ui.theme.AmMotion
import app.ammusic.ui.theme.AmTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

@Composable
fun NoticeHost(notices: Flow<LibraryNotice>, modifier: Modifier = Modifier) {
    val colors = AmTheme.colors
    var current by remember { mutableStateOf<LibraryNotice?>(null) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(notices) {
        notices.collectLatest { notice ->
            current = notice
            progress.animateTo(1f, AmMotion.enter(AmMotion.Slow))
            delay(if (notice.failed) 3_600 else 2_400)
            progress.animateTo(0f, AmMotion.exit(200))
            current = null
        }
    }

    val notice = current ?: return
    Row(
        modifier
            .padding(bottom = 24.dp)
            .graphicsLayer {
                val shown = progress.value
                alpha = shown.coerceIn(0f, 1f)
                translationY = (1f - shown) * if (AmMotion.reduced) 0f else 16.dp.toPx()
                scaleX = 0.96f + 0.04f * shown
                scaleY = scaleX
            }
            .shadow(20.dp, CircleShape, ambientColor = Color(0x40000000), spotColor = Color(0x59000000))
            .clip(CircleShape)
            .background(colors.surfaceHigh)
            .border(0.5.dp, colors.hairline, CircleShape)
            .padding(start = 7.dp, end = 18.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(if (notice.failed) colors.textTertiary else colors.accent), contentAlignment = Alignment.Center) {
            AmIcon(if (notice.failed) AmIcons.Close else AmIcons.Check, tint = if (notice.failed) Color.White else colors.onAccent, size = 14.dp)
        }
        AmText(notice.text, style = AmTheme.type.subhead, maxLines = 2, modifier = Modifier.padding(start = 10.dp))
    }
}
