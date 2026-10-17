package app.ammusic.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ammusic.data.UserSettings
import app.ammusic.playback.RepeatMode
import app.ammusic.ui.ArtistRoute
import app.ammusic.ui.PlayerModel
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.Cover
import app.ammusic.ui.components.HeroCoverSize
import app.ammusic.ui.components.IconButton
import app.ammusic.ui.components.LinkText
import app.ammusic.ui.components.LocalActions
import app.ammusic.ui.components.ThinSlider
import app.ammusic.ui.components.Tooltip
import app.ammusic.ui.components.onWheel
import app.ammusic.ui.components.pressable
import app.ammusic.ui.shell.ModeButton
import app.ammusic.ui.theme.AmTheme
import app.ammusic.youtube.tr

@Composable
fun NowPlaying(player: PlayerModel, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val state by player.state.collectAsState()
    val settings by UserSettings.state.collectAsState()
    val actions = LocalActions.current
    val track = state.track
    val colors = rememberPlayerColors(track?.thumbnail, stiffness = 30f)
    val controller = player.controller
    Box(modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
        PlayerBackdrop(colors)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > 900.dp
            val sideWidth = minOf(maxWidth * 0.4f, 470.dp)
            Row(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.then(if (wide) Modifier.width(sideWidth) else Modifier.fillMaxWidth()).fillMaxHeight(),
                    verticalArrangement = Arrangement.Center,
                ) {
                    val playing = state.isPlaying
                    val breathe by animateFloatAsState(if (playing) 1f else 0.9f, spring(dampingRatio = 0.72f, stiffness = 180f), label = "artScale")
                    AnimatedContent(
                        targetState = track,
                        contentKey = { it?.id },
                        transitionSpec = { (fadeIn(spring(stiffness = 300f)) + scaleIn(spring(dampingRatio = 0.85f, stiffness = 300f), 0.94f)) togetherWith fadeOut(spring(stiffness = 600f)) },
                        label = "art",
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    ) { shown ->
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Cover(
                                url = shown?.thumbnail,
                                modifier = Modifier
                                    .widthIn(max = 470.dp)
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .graphicsLayer {
                                        scaleX = breathe
                                        scaleY = breathe
                                    },
                                corner = 14.dp,
                                requestSize = HeroCoverSize,
                                elevated = true,
                            )
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            AmText(track?.title.orEmpty(), style = AmTheme.type.title.copy(fontSize = 22.sp, lineHeight = 27.sp), color = Color.White, maxLines = 1)
                            LinkText(track?.artists.orEmpty(), enabled = track?.artistId != null, style = AmTheme.type.body, color = LyricsSoft) {
                                track?.artistId?.let {
                                    onClose()
                                    actions.navigate(ArtistRoute(it, track.artists.substringBefore(", "), null))
                                }
                            }
                        }
                        HeartButton(state.liked, controller::toggleLike, tint = LyricsSoft, likedTint = Color.White)
                        IconButton(AmIcons.More, tr("Plus d'options", "More options"), { track?.let { actions.menu(it, null, emptyList()) } }, tint = Color.White)
                    }
                    Spacer(Modifier.height(14.dp))
                    Progress(player)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        ModeButton(AmIcons.Shuffle, tr("Lecture aléatoire", "Shuffle"), state.shuffle, controller::toggleShuffle, tint = LyricsSoft, accent = Color.White)
                        IconButton(AmIcons.Previous, tr("Précédent", "Previous"), controller::previous, tint = Color.White, iconSize = 28.dp, size = 52.dp)
                        Tooltip(if (state.isPlaying) tr("Pause", "Pause") else tr("Lecture", "Play")) {
                            Box(Modifier.size(64.dp).pressable(scale = 0.86f, onClick = controller::toggle), contentAlignment = Alignment.Center) {
                                PlayPauseIcon(state.isPlaying, Color.White, 38.dp)
                            }
                        }
                        IconButton(AmIcons.Next, tr("Suivant", "Next"), controller::next, tint = Color.White, iconSize = 28.dp, size = 52.dp, enabled = state.hasNext)
                        ModeButton(
                            icon = if (state.repeat == RepeatMode.One) AmIcons.RepeatOne else AmIcons.Repeat,
                            label = tr("Répéter", "Repeat"),
                            active = state.repeat != RepeatMode.Off,
                            onClick = controller::cycleRepeat,
                            tint = LyricsSoft,
                            accent = Color.White,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Volume(player)
                }
                if (wide) {
                    Spacer(Modifier.width(56.dp))
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(
                                icon = AmIcons.Translate,
                                label = if (settings.translateLyrics) tr("Masquer la traduction", "Hide translation") else tr("Traduire", "Translate"),
                                onClick = { UserSettings.update { copy(translateLyrics = !translateLyrics) } },
                                tint = if (settings.translateLyrics) Color.White else LyricsSoft,
                                active = settings.translateLyrics,
                            )
                        }
                        LyricsView(player, LyricsScale.Full, Modifier.weight(1f), horizontalPadding = 12.dp)
                    }
                }
            }
        }
        IconButton(
            icon = AmIcons.ChevronDown,
            label = tr("Fermer (Échap)", "Close (Esc)"),
            onClick = onClose,
            tint = Color.White,
            size = 36.dp,
            iconSize = 20.dp,
            modifier = Modifier.align(Alignment.TopStart).padding(14.dp),
        )
    }
}

@Composable
private fun Progress(player: PlayerModel) {
    val state by player.state.collectAsState()
    val position = remember { mutableLongStateOf(player.positionMs) }
    var dragging by remember { mutableStateOf(false) }
    var dragged by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.isPlaying, state.track?.id) {
        position.longValue = player.positionMs
        while (state.isPlaying) withFrameNanos { position.longValue = player.positionMs }
    }
    val duration = state.durationMs.coerceAtLeast(1L)
    val shown = if (dragging) (dragged * duration).toLong() else position.longValue
    Column {
        ThinSlider(
            value = shown.toFloat() / duration,
            onChange = {
                dragging = true
                dragged = it
            },
            onRelease = {
                player.controller.seekTo((it * duration).toLong())
                position.longValue = (it * duration).toLong()
                dragging = false
            },
            color = Color.White,
            trackColor = Color.White.copy(alpha = 0.24f),
            thin = 5.dp,
            thick = 9.dp,
            knob = false,
        )
        Row(Modifier.fillMaxWidth()) {
            val numbers = AmTheme.type.caption.copy(fontFeatureSettings = "tnum")
            AmText(formatTime(shown), style = numbers, color = LyricsSoft, modifier = Modifier.weight(1f))
            AmText("-" + formatTime(duration - shown), style = numbers, color = LyricsSoft)
        }
    }
}

@Composable
private fun Volume(player: PlayerModel) {
    val settings by UserSettings.state.collectAsState()
    var volume by remember { mutableFloatStateOf(settings.volume) }
    LaunchedEffect(settings.volume) { volume = settings.volume }
    val set = { value: Float ->
        volume = value.coerceIn(0f, 1f)
        player.controller.volume = volume
    }
    Row(Modifier.fillMaxWidth().onWheel { set(volume - it * 0.04f) }, verticalAlignment = Alignment.CenterVertically) {
        IconButton(AmIcons.VolumeLow, tr("Moins fort", "Quieter"), { set(volume - 0.1f) }, tint = LyricsSoft, size = 28.dp, iconSize = 16.dp)
        ThinSlider(volume, set, Modifier.weight(1f), color = Color.White, trackColor = Color.White.copy(alpha = 0.24f), thin = 4.dp, thick = 7.dp, knob = false)
        IconButton(AmIcons.VolumeHigh, tr("Plus fort", "Louder"), { set(volume + 0.1f) }, tint = LyricsSoft, size = 28.dp, iconSize = 16.dp)
    }
}
