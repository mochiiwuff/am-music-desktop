package app.ammusic.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import app.ammusic.data.UserSettings
import app.ammusic.playback.RepeatMode
import app.ammusic.ui.ArtistRoute
import app.ammusic.ui.PlayerModel
import app.ammusic.ui.components.AmIcon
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
import app.ammusic.ui.theme.AmMotion
import app.ammusic.ui.theme.AmTheme
import app.ammusic.youtube.model.YtTrack
import app.ammusic.youtube.tr
import kotlinx.coroutines.launch

@Composable
fun NowPlaying(player: PlayerModel, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val state by player.state.collectAsState()
    val settings by UserSettings.state.collectAsState()
    val actions = LocalActions.current
    val density = LocalDensity.current
    val track = state.track
    val colors = rememberPlayerColors(track?.thumbnail, stiffness = 30f)
    val controller = player.controller
    val queue = state.queue
    val forward = { from: YtTrack?, to: YtTrack? ->
        val start = queue.indexOfFirst { it.id == from?.id }
        val end = queue.indexOfFirst { it.id == to?.id }
        start < 0 || end < 0 || end >= start || (start == queue.lastIndex && end == 0)
    }
    val showLyrics = settings.showFullscreenLyrics
    Box(modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
        ArtworkWash(track?.thumbnail, colors, moving = state.isPlaying)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val padH = min(72.dp, maxWidth * 0.08f)
            val padV = min(48.dp, maxHeight * 0.055f)
            val compact = maxHeight < 640.dp
            BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = padH, vertical = padV)) {
            val wide = maxWidth > 760.dp
            val lyricsOpen = wide && showLyrics
            val openWidth = minOf(maxWidth * 0.42f, 470.dp)
            val sideWidth by animateDpAsState(if (lyricsOpen) openWidth else minOf(maxWidth, 500.dp), AmMotion.settle(), label = "sideWidth")
            val bias by animateFloatAsState(if (lyricsOpen) -1f else 0f, AmMotion.settle(), label = "sideBias")
            val gapArt = if (compact) 16.dp else 28.dp
            val gapControls = if (compact) 8.dp else 14.dp
            Column(
                Modifier
                    .align(BiasAlignment(bias, 0f))
                    .then(if (wide) Modifier.width(sideWidth) else Modifier.fillMaxWidth())
                    .fillMaxHeight(),
            ) {
                val breathe by animateFloatAsState(
                    targetValue = if (state.isPlaying) 1f else 0.92f,
                    animationSpec = if (AmMotion.reduced) snap() else spring(dampingRatio = 0.72f, stiffness = 200f),
                    label = "artScale",
                )
                BoxWithConstraints(
                    Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                    contentAlignment = Alignment.Center,
                ) {
                    val art = min(min(maxWidth, maxHeight), 470.dp)
                    AnimatedContent(
                        targetState = track,
                        contentKey = { it?.id },
                        transitionSpec = {
                            val ahead = forward(initialState, targetState)
                            (AmMotion.trackEnter(density, ahead, 56) togetherWith AmMotion.trackExit(density, ahead, 56)).using(SizeTransform(clip = false))
                        },
                        label = "art",
                        modifier = Modifier.size(art),
                    ) { shown ->
                        Cover(
                            url = shown?.thumbnail,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = breathe
                                    scaleY = breathe
                                },
                            corner = min(18.dp, art * 0.04f),
                            requestSize = HeroCoverSize,
                            elevated = true,
                        )
                    }
                }
                Spacer(Modifier.height(gapArt))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnimatedContent(
                        targetState = track,
                        contentKey = { it?.id },
                        transitionSpec = {
                            val ahead = forward(initialState, targetState)
                            AmMotion.trackEnter(density, ahead, 14, delay = 100) togetherWith AmMotion.trackExit(density, ahead, 14, fade = 90)
                        },
                        label = "meta",
                        modifier = Modifier.weight(1f),
                    ) { shown ->
                        Column {
                            AmText(shown?.title.orEmpty(), style = AmTheme.type.title, color = Color.White, maxLines = 2)
                            LinkText(shown?.artists.orEmpty(), enabled = shown?.artistId != null, style = AmTheme.type.body, color = LyricsSoft) {
                                shown?.artistId?.let {
                                    onClose()
                                    actions.navigate(ArtistRoute(it, shown.artists.substringBefore(", "), null))
                                }
                            }
                        }
                    }
                    HeartButton(state.liked, controller::toggleLike, tint = LyricsSoft, likedTint = Color.White)
                    IconButton(AmIcons.More, tr("Plus d'options", "More options"), { track?.let { actions.menu(it, null, emptyList()) } }, tint = Color.White)
                }
                Spacer(Modifier.height(gapControls))
                Progress(player)
                Spacer(Modifier.height(gapControls))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    ModeButton(AmIcons.Shuffle, tr("Lecture aléatoire", "Shuffle"), state.shuffle, controller::toggleShuffle, tint = LyricsSoft, accent = Color.White)
                    SkipButton(AmIcons.Previous, tr("Précédent", "Previous"), direction = -1, enabled = track != null, onClick = controller::previous)
                    Tooltip(if (state.isPlaying) tr("Pause", "Pause") else tr("Lecture", "Play")) {
                        Box(Modifier.size(if (compact) 60.dp else 72.dp).pressable(scale = 0.88f, enabled = track != null, onClick = controller::toggle), contentAlignment = Alignment.Center) {
                            PlayPauseIcon(state.isPlaying, if (track != null) Color.White else Color.White.copy(alpha = 0.35f), if (compact) 34.dp else 42.dp)
                        }
                    }
                    SkipButton(AmIcons.Next, tr("Suivant", "Next"), direction = 1, enabled = state.hasNext, onClick = controller::next)
                    ModeButton(
                        icon = if (state.repeat == RepeatMode.One) AmIcons.RepeatOne else AmIcons.Repeat,
                        label = tr("Répéter", "Repeat"),
                        active = state.repeat != RepeatMode.Off,
                        onClick = controller::cycleRepeat,
                        tint = LyricsSoft,
                        accent = Color.White,
                    )
                }
                Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
                Volume(player)
            }
            if (wide) {
                val gap = AmMotion.shift(density, 32)
                AnimatedVisibility(
                    visible = lyricsOpen,
                    enter = fadeIn(AmMotion.enter(AmMotion.Medium, delay = 150)) + slideInHorizontally(AmMotion.enter(AmMotion.Slow, delay = 60)) { gap },
                    exit = fadeOut(AmMotion.exit(120)) + slideOutHorizontally(AmMotion.exit(180)) { gap / 2 },
                    modifier = Modifier.align(Alignment.CenterEnd).width(maxWidth - openWidth - 56.dp).fillMaxHeight(),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(
                                icon = AmIcons.Translate,
                                label = if (settings.translateLyrics) tr("Masquer la traduction", "Hide translation") else tr("Traduire", "Translate"),
                                onClick = { UserSettings.update { copy(translateLyrics = !translateLyrics) } },
                                tint = if (settings.translateLyrics) Color.White else LyricsSoft,
                                active = settings.translateLyrics,
                            )
                        }
                        Crossfade(track?.id, Modifier.weight(1f), animationSpec = AmMotion.enter(AmMotion.Medium), label = "lyrics") {
                            LyricsView(player, LyricsScale.Full, Modifier.fillMaxSize(), horizontalPadding = 12.dp)
                        }
                    }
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
        IconButton(
            icon = AmIcons.Lyrics,
            label = if (showLyrics) tr("Masquer les paroles", "Hide lyrics") else tr("Afficher les paroles", "Show lyrics"),
            onClick = { UserSettings.update { copy(showFullscreenLyrics = !showFullscreenLyrics) } },
            tint = if (showLyrics) Color.White else LyricsSoft,
            active = showLyrics,
            size = 36.dp,
            iconSize = 18.dp,
            modifier = Modifier.align(Alignment.TopEnd).padding(14.dp),
        )
    }
}

@Composable
private fun SkipButton(icon: ImageVector, label: String, direction: Int, enabled: Boolean, onClick: () -> Unit) {
    val scope = rememberCoroutineScope()
    val nudge = remember { Animatable(0f) }
    Tooltip(label) {
        Box(
            Modifier
                .size(52.dp)
                .pressable(scale = 0.88f, label = label, enabled = enabled) {
                    onClick()
                    if (!AmMotion.reduced) {
                        scope.launch {
                            nudge.animateTo(direction.toFloat(), AmMotion.enter(90))
                            nudge.animateTo(0f, AmMotion.release())
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            AmIcon(
                icon = icon,
                tint = if (enabled) Color.White else Color.White.copy(alpha = 0.3f),
                size = 30.dp,
                modifier = Modifier.graphicsLayer { translationX = nudge.value * 7.dp.toPx() },
            )
        }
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
        Spacer(Modifier.height(6.dp))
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
        ThinSlider(volume, set, Modifier.weight(1f), color = Color.White, trackColor = Color.White.copy(alpha = 0.24f), thin = 4.dp, thick = 7.dp, knob = false, animate = true)
        IconButton(AmIcons.VolumeHigh, tr("Plus fort", "Louder"), { set(volume + 0.1f) }, tint = LyricsSoft, size = 28.dp, iconSize = 16.dp)
    }
}
