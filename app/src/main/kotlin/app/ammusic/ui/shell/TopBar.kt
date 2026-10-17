package app.ammusic.ui.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.ammusic.data.UserSettings
import app.ammusic.playback.PlayerState
import app.ammusic.playback.RepeatMode
import app.ammusic.ui.ArtistRoute
import app.ammusic.ui.CollectionRoute
import app.ammusic.ui.PlayerModel
import app.ammusic.ui.components.AmIcon
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.Cover
import app.ammusic.ui.components.IconButton
import app.ammusic.ui.components.LinkText
import app.ammusic.ui.components.ListCoverSize
import app.ammusic.ui.components.LocalActions
import app.ammusic.ui.components.ThinSlider
import app.ammusic.ui.components.Tooltip
import app.ammusic.ui.components.hovered
import app.ammusic.ui.components.onSecondaryClick
import app.ammusic.ui.components.onWheel
import app.ammusic.ui.components.pressable
import app.ammusic.ui.player.PlayPauseIcon
import app.ammusic.ui.player.formatTime
import app.ammusic.ui.theme.AmTheme
import app.ammusic.youtube.tr

val TopBarHeight = 64.dp

enum class Panel { Lyrics, Queue }

@Composable
fun TopBar(player: PlayerModel, panel: Panel?, onPanel: (Panel) -> Unit, onExpand: () -> Unit, modifier: Modifier = Modifier) {
    val state by player.state.collectAsState()
    Row(
        modifier.fillMaxWidth().height(TopBarHeight).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Transport(player, state, Modifier.width(212.dp))
        Box(Modifier.weight(1f).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Lcd(player, state, onExpand, Modifier.widthIn(max = 640.dp).fillMaxWidth())
        }
        Row(Modifier.width(212.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            VolumeControl(player, Modifier.width(128.dp))
            Spacer(Modifier.width(6.dp))
            IconButton(AmIcons.Lyrics, tr("Paroles", "Lyrics"), { onPanel(Panel.Lyrics) }, tint = if (panel == Panel.Lyrics) AmTheme.colors.accent else AmTheme.colors.textSecondary, active = panel == Panel.Lyrics)
            IconButton(AmIcons.Queue, tr("À suivre", "Up next"), { onPanel(Panel.Queue) }, tint = if (panel == Panel.Queue) AmTheme.colors.accent else AmTheme.colors.textSecondary, active = panel == Panel.Queue)
        }
    }
}

@Composable
private fun Transport(player: PlayerModel, state: PlayerState, modifier: Modifier) {
    val colors = AmTheme.colors
    val controller = player.controller
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        ModeButton(AmIcons.Shuffle, tr("Lecture aléatoire", "Shuffle"), state.shuffle, controller::toggleShuffle)
        IconButton(AmIcons.Previous, tr("Précédent", "Previous"), controller::previous, iconSize = 20.dp, size = 36.dp, enabled = state.track != null)
        Tooltip(if (state.isPlaying) tr("Pause", "Pause") else tr("Lecture", "Play")) {
            Box(
                Modifier.size(42.dp).pressable(scale = 0.86f, enabled = state.track != null, onClick = controller::toggle),
                contentAlignment = Alignment.Center,
            ) {
                PlayPauseIcon(playing = state.isPlaying, color = if (state.track != null) colors.text else colors.textTertiary, size = 26.dp)
            }
        }
        IconButton(AmIcons.Next, tr("Suivant", "Next"), controller::next, iconSize = 20.dp, size = 36.dp, enabled = state.hasNext)
        ModeButton(
            icon = if (state.repeat == RepeatMode.One) AmIcons.RepeatOne else AmIcons.Repeat,
            label = when (state.repeat) {
                RepeatMode.Off -> tr("Répéter", "Repeat")
                RepeatMode.All -> tr("Répéter le titre", "Repeat song")
                RepeatMode.One -> tr("Ne plus répéter", "Repeat off")
            },
            active = state.repeat != RepeatMode.Off,
            onClick = controller::cycleRepeat,
        )
    }
}

@Composable
fun ModeButton(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit, tint: Color = AmTheme.colors.textSecondary, accent: Color = AmTheme.colors.accent) {
    val color by animateColorAsState(if (active) accent else tint, spring(stiffness = 700f), label = "mode")
    val dot by animateFloatAsState(if (active) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 700f), label = "dot")
    Box(contentAlignment = Alignment.Center) {
        IconButton(icon, label, onClick, tint = color, iconSize = 16.dp, size = 32.dp)
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 1.dp)
                .size(4.dp)
                .graphicsLayer {
                    scaleX = dot
                    scaleY = dot
                    alpha = dot
                }
                .clip(CircleShape)
                .background(accent),
        )
    }
}

@Composable
private fun Lcd(player: PlayerModel, state: PlayerState, onExpand: () -> Unit, modifier: Modifier) {
    val colors = AmTheme.colors
    val actions = LocalActions.current
    val track = state.track
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    Box(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(colors.text.copy(alpha = if (colors.isDark) 0.05f else 0.04f))
            .border(0.5.dp, colors.hairline, RoundedCornerShape(9.dp))
            .hoverable(source)
            .onSecondaryClick { at -> track?.let { actions.menu(it, at, emptyList()) } },
    ) {
        if (track == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                AmIcon(AmIcons.Song, tint = colors.textTertiary, size = 20.dp)
            }
            return@Box
        }
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Tooltip(tr("Lecture en cours", "Now playing")) {
                Box(Modifier.size(48.dp).pressable(scale = 0.94f, onClick = onExpand)) {
                    Cover(track.thumbnail, Modifier.fillMaxSize(), corner = 0.dp, requestSize = ListCoverSize)
                    if (hovered) {
                        Box(Modifier.fillMaxSize().background(Color(0x66000000)), contentAlignment = Alignment.Center) {
                            AmIcon(AmIcons.Expand, tint = Color.White, size = 16.dp)
                        }
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                AnimatedContent(
                    targetState = track,
                    transitionSpec = { fadeIn(spring(stiffness = 500f)) togetherWith fadeOut(spring(stiffness = 900f)) },
                    contentKey = { it.id },
                    label = "lcd",
                    modifier = Modifier.fillMaxSize().padding(horizontal = 44.dp),
                ) { shown ->
                    Column(Modifier.fillMaxSize().padding(bottom = 5.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        AmText(shown.title, style = AmTheme.type.headline.copy(fontSize = AmTheme.type.subhead.fontSize), maxLines = 1, textAlign = TextAlign.Center)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LinkText(shown.artists, enabled = shown.artistId != null, style = AmTheme.type.footnote) {
                                shown.artistId?.let { actions.navigate(ArtistRoute(it, shown.artists.substringBefore(", "), null)) }
                            }
                            shown.album?.takeIf { it.isNotBlank() }?.let { album ->
                                AmText(" — ", style = AmTheme.type.footnote, color = colors.textTertiary)
                                LinkText(album, enabled = shown.albumId != null, style = AmTheme.type.footnote) {
                                    shown.albumId?.let { actions.navigate(CollectionRoute(true, it, album, shown.artists, null)) }
                                }
                            }
                        }
                    }
                }
                LcdProgress(player, state, hovered, Modifier.align(Alignment.BottomCenter).fillMaxWidth())
                if (hovered) {
                    Row(Modifier.align(Alignment.CenterEnd).padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            icon = if (state.liked) AmIcons.HeartFilled else AmIcons.Heart,
                            label = if (state.liked) tr("Ne plus aimer", "Unlike") else tr("J'aime", "Like"),
                            onClick = player.controller::toggleLike,
                            tint = if (state.liked) colors.accent else colors.textSecondary,
                            size = 28.dp,
                            iconSize = 15.dp,
                        )
                        IconButton(AmIcons.More, tr("Plus d'options", "More options"), { actions.menu(track, null, emptyList()) }, tint = colors.textSecondary, size = 28.dp, iconSize = 15.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun LcdProgress(player: PlayerModel, state: PlayerState, hovered: Boolean, modifier: Modifier) {
    val colors = AmTheme.colors
    val position = remember { mutableLongStateOf(player.positionMs) }
    var dragging by remember { mutableStateOf(false) }
    var dragged by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.isPlaying, state.track?.id) {
        position.longValue = player.positionMs
        while (state.isPlaying) withFrameNanos { position.longValue = player.positionMs }
    }
    val duration = state.durationMs.coerceAtLeast(1L)
    val grow by animateFloatAsState(if (hovered || dragging) 1f else 0f, spring(dampingRatio = 0.9f, stiffness = 700f), label = "grow")
    Box(modifier.height(18.dp)) {
        if (grow > 0.01f) {
            val shownMs = if (dragging) (dragged * duration).toLong() else position.longValue
            AmText(formatTime(shownMs), style = AmTheme.type.caption, color = colors.textSecondary, modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp).graphicsLayer { alpha = grow })
            AmText("-" + formatTime(duration - shownMs), style = AmTheme.type.caption, color = colors.textSecondary, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).graphicsLayer { alpha = grow })
        }
        Canvas(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(10.dp)
                .padding(horizontal = 44.dp)
                .pointerHoverIcon(PointerIcon.Hand)
                .pointerInput(duration) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        dragging = true
                        dragged = (down.position.x / size.width).coerceIn(0f, 1f)
                        drag(down.id) { change ->
                            dragged = (change.position.x / size.width).coerceIn(0f, 1f)
                            change.consume()
                        }
                        player.controller.seekTo((dragged * duration).toLong())
                        position.longValue = (dragged * duration).toLong()
                        dragging = false
                    }
                },
        ) {
            val thickness = (2.5f + 1.5f * grow) * density
            val top = size.height - thickness - 3f * density
            val fraction = if (dragging) dragged else (position.longValue.toFloat() / duration).coerceIn(0f, 1f)
            drawRoundRect(colors.text.copy(alpha = 0.12f), Offset(0f, top), Size(size.width, thickness), CornerRadius(thickness / 2))
            drawRoundRect(if (state.isLoading) colors.textTertiary else colors.textSecondary, Offset(0f, top), Size(size.width * fraction, thickness), CornerRadius(thickness / 2))
        }
    }
}

@Composable
private fun VolumeControl(player: PlayerModel, modifier: Modifier) {
    val colors = AmTheme.colors
    val settings by UserSettings.state.collectAsState()
    var volume by remember { mutableFloatStateOf(settings.volume) }
    var before by remember { mutableFloatStateOf(0.8f) }
    LaunchedEffect(settings.volume) { volume = settings.volume }
    val set = { value: Float ->
        volume = value.coerceIn(0f, 1f)
        player.controller.volume = volume
    }
    Row(modifier.onWheel { delta -> set(volume - delta * 0.04f) }, verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            icon = when {
                volume <= 0f -> AmIcons.VolumeMute
                volume < 0.5f -> AmIcons.VolumeLow
                else -> AmIcons.VolumeHigh
            },
            label = if (volume <= 0f) tr("Rétablir le son", "Unmute") else tr("Couper le son", "Mute"),
            onClick = {
                if (volume > 0f) {
                    before = volume
                    set(0f)
                } else {
                    set(before.coerceAtLeast(0.1f))
                }
            },
            tint = colors.textSecondary,
            size = 28.dp,
            iconSize = 17.dp,
        )
        ThinSlider(volume, onChange = set, modifier = Modifier.weight(1f), color = colors.textSecondary, thin = 3.dp, thick = 5.dp)
    }
}
