package app.ammusic.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ammusic.data.library.CoverSeparator
import app.ammusic.data.library.DownloadState
import app.ammusic.ui.ArtistRoute
import app.ammusic.ui.CollectionRoute
import app.ammusic.ui.theme.AmMotion
import app.ammusic.ui.theme.AmShape
import app.ammusic.ui.theme.AmTheme
import app.ammusic.ui.theme.ContinuousShape
import app.ammusic.youtube.model.YtAlbum
import app.ammusic.youtube.model.YtArtist
import app.ammusic.youtube.model.YtItem
import app.ammusic.youtube.model.YtPlaylist
import app.ammusic.youtube.model.YtTrack
import app.ammusic.youtube.model.thumbnailAt
import app.ammusic.youtube.tr
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import kotlin.math.PI
import kotlin.math.sin

const val RowCoverSize = 120
const val ListCoverSize = 240
const val TileCoverSize = 480
const val HeroCoverSize = 900

val TileWidth = 200.dp

@Composable
fun Cover(
    url: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 8.dp,
    requestSize: Int = TileCoverSize,
    elevated: Boolean = false,
    circle: Boolean = false,
    placeholder: Boolean = true,
    glyph: ImageVector? = null,
) {
    val shape: Shape = if (circle) CircleShape else ContinuousShape(corner)
    val fill = if (placeholder) Modifier.background(AmTheme.colors.surface) else Modifier
    val shadow = if (elevated) {
        Modifier.shadow(28.dp, shape, clip = false, ambientColor = Color(0x66000000), spotColor = Color(0x99000000))
    } else {
        Modifier
    }
    val frame = modifier.then(shadow).graphicsLayer {
        this.shape = shape
        clip = true
    }.then(fill)
    val parts = remember(url) { url?.split(CoverSeparator)?.filter { it.isNotBlank() }.orEmpty() }
    when {
        parts.size >= 4 -> Column(frame) {
            repeat(2) { row ->
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    repeat(2) { column -> CoverImage(parts[row * 2 + column], requestSize / 2, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }

        parts.isEmpty() && glyph != null -> Box(frame, contentAlignment = Alignment.Center) {
            Image(glyph, contentDescription = null, modifier = Modifier.fillMaxSize(0.38f), colorFilter = ColorFilter.tint(AmTheme.colors.textTertiary))
        }

        else -> CoverImage(parts.firstOrNull(), requestSize, frame)
    }
}

@Composable
private fun CoverImage(url: String?, requestSize: Int, modifier: Modifier) {
    val context = LocalPlatformContext.current
    var resizedFailed by remember(url, requestSize) { mutableStateOf(false) }
    val request = remember(url, requestSize, resizedFailed) {
        val data = if (resizedFailed) url else url?.thumbnailAt(requestSize)
        ImageRequest.Builder(context).data(data).size(coil3.size.Size.ORIGINAL).build()
    }
    AsyncImage(
        model = request,
        onError = { resizedFailed = true },
        contentDescription = null,
        contentScale = ContentScale.Crop,
        filterQuality = FilterQuality.Medium,
        modifier = modifier,
    )
}

fun Modifier.shimmer(shape: Shape): Modifier = composed {
    val colors = AmTheme.colors
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "shimmer")
    clip(shape).drawBehind {
        val band = size.width.coerceAtLeast(1f) * 1.5f
        val x = -band + progress * (size.width + 2 * band)
        drawRect(Brush.linearGradient(listOf(colors.surface, colors.surfaceHigh, colors.surface), Offset(x, 0f), Offset(x + band, size.height)))
    }
}

@Composable
fun ErrorState(title: String, message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AmTheme.colors
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        AmText(title, style = AmTheme.type.section, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        AmText(message, color = colors.textSecondary, style = AmTheme.type.subhead, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        PillButton(tr("Réessayer", "Retry"), onClick = onRetry, filled = true)
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, modifier: Modifier = Modifier, text: String? = null, action: (@Composable () -> Unit)? = null) {
    val colors = AmTheme.colors
    Column(modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        AmIcon(icon, tint = colors.textTertiary, size = 44.dp)
        AmText(title, style = AmTheme.type.section, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
        if (text != null) {
            AmText(text, style = AmTheme.type.subhead, color = colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp).width(380.dp))
        }
        if (action != null) Box(Modifier.padding(top = 20.dp)) { action() }
    }
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    filled: Boolean = false,
    enabled: Boolean = true,
) {
    val colors = AmTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val background by animateColorAsState(
        when {
            filled -> if (hovered) colors.accent.copy(alpha = 0.9f) else colors.accent
            hovered -> colors.text.copy(alpha = if (colors.isDark) 0.16f else 0.1f)
            else -> colors.text.copy(alpha = if (colors.isDark) 0.1f else 0.06f)
        },
        AmMotion.hover(),
        label = "pill",
    )
    val content = if (filled) colors.onAccent else colors.accent
    Row(
        modifier
            .height(36.dp)
            .pressable(scale = 0.96f, label = text, enabled = enabled, source = source, onClick = onClick)
            .clip(CircleShape)
            .background(background)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            AmIcon(icon, tint = content, size = 14.dp)
            Spacer(Modifier.width(6.dp))
        }
        AmText(text, style = AmTheme.type.headline.copy(fontSize = AmTheme.type.subhead.fontSize), color = content, maxLines = 1)
    }
}

@Composable
fun TrackRow(
    track: YtTrack,
    modifier: Modifier = Modifier,
    number: Int? = null,
    showAlbum: Boolean = true,
    extras: List<MenuEntry> = emptyList(),
    dragHandle: Modifier? = null,
    lifted: Boolean = false,
    onPlay: () -> Unit,
) {
    val actions = LocalActions.current
    val colors = AmTheme.colors
    val nowPlaying = LocalNowPlaying.current
    val current = nowPlaying.id == track.id
    val liked = track.id in LocalLiked.current
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val overlay by animateFloatAsState(if (hovered || current) 1f else 0f, AmMotion.hover(), label = "rowOverlay")
    val background by animateColorAsState(
        when {
            lifted -> colors.surfaceHigh
            hovered -> colors.hover
            else -> Color.Transparent
        },
        AmMotion.hover(),
        label = "row",
    )
    val numeric = AmTheme.type.subhead.copy(fontFeatureSettings = "tnum")
    Row(
        modifier
            .fillMaxWidth()
            .height(if (number != null) 48.dp else 64.dp)
            .then(if (number != null && dragHandle == null) Modifier.hairlineBelow(colors.hairline, start = 54.dp, end = 10.dp) else Modifier)
            .clip(ContinuousShape(AmShape.control))
            .background(background)
            .hoverable(source)
            .onSecondaryClick { at -> actions.menu(track, at, extras) }
            .pressable(scale = 0.995f, source = source, onDoubleClick = onPlay, onClick = {})
            .padding(start = if (dragHandle != null) 0.dp else 10.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dragHandle != null) {
            Box(dragHandle.width(22.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                if (hovered || lifted) AmIcon(AmIcons.Grip, tint = colors.textTertiary, size = 14.dp)
            }
        }
        Box(Modifier.width(if (number != null) 34.dp else 48.dp), contentAlignment = Alignment.CenterStart) {
            if (number != null) {
                when {
                    hovered -> AmIcon(AmIcons.Play, tint = colors.text, size = 14.dp, modifier = Modifier.pressable(scale = 0.85f, label = tr("Écouter", "Play"), onClick = onPlay))
                    current -> NowPlayingBars(nowPlaying.playing, colors.accent, Modifier.size(14.dp))
                    else -> AmText(number.toString(), style = numeric, color = colors.textTertiary)
                }
            } else {
                Box(Modifier.size(48.dp).pressable(scale = 0.94f, label = tr("Écouter", "Play"), onClick = onPlay), contentAlignment = Alignment.Center) {
                    Cover(track.thumbnail, Modifier.fillMaxSize(), corner = 6.dp, requestSize = RowCoverSize)
                    if (overlay > 0.01f) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = overlay }
                                .clip(ContinuousShape(6.dp))
                                .background(Color(0x8C000000)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (hovered) {
                                AmIcon(AmIcons.Play, tint = Color.White, size = 15.dp, modifier = Modifier.graphicsLayer { val s = 0.82f + 0.18f * overlay; scaleX = s; scaleY = s })
                            } else {
                                NowPlayingBars(nowPlaying.playing, Color.White, Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.weight(1.5f).padding(start = 10.dp, end = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AmText(track.title, style = AmTheme.type.body, color = if (current) colors.accent else colors.text, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                DownloadMark(track.id, Modifier.padding(start = 6.dp))
            }
            if (number == null) {
                LinkText(track.artists, enabled = track.artistId != null, style = AmTheme.type.footnote) {
                    track.artistId?.let { actions.navigate(ArtistRoute(it, track.artists.substringBefore(", "), null)) }
                }
            }
        }
        if (showAlbum && number == null) {
            Box(Modifier.weight(1f).padding(end = 16.dp)) {
                LinkText(track.album.orEmpty(), enabled = track.albumId != null, style = AmTheme.type.footnote) {
                    track.albumId?.let { actions.navigate(CollectionRoute(true, it, track.album.orEmpty(), track.artists, null)) }
                }
            }
        }
        Box(Modifier.width(30.dp), contentAlignment = Alignment.Center) {
            if (hovered || liked) {
                AmIcon(
                    icon = if (liked) AmIcons.HeartFilled else AmIcons.Heart,
                    tint = if (liked) colors.accent else colors.textSecondary,
                    size = 15.dp,
                    modifier = Modifier.pressable(scale = 0.8f, label = if (liked) tr("Ne plus aimer", "Unlike") else tr("J'aime", "Like")) { actions.toggleLike(track) },
                )
            }
        }
        AmText(
            text = track.durationSeconds?.let(::formatSeconds).orEmpty(),
            style = numeric,
            color = colors.textSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.width(46.dp),
        )
        Box(Modifier.width(34.dp), contentAlignment = Alignment.CenterEnd) {
            if (hovered) {
                IconButton(
                    icon = AmIcons.More,
                    label = tr("Plus d'options", "More options"),
                    onClick = { actions.menu(track, null, extras) },
                    tint = colors.textSecondary,
                    size = 28.dp,
                    iconSize = 16.dp,
                )
            }
        }
    }
}

@Composable
fun LinkText(text: String, enabled: Boolean, style: TextStyle, color: Color = AmTheme.colors.textSecondary, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered() && enabled
    AmText(
        text = text,
        style = if (hovered) style.copy(textDecoration = TextDecoration.Underline) else style,
        color = if (hovered) AmTheme.colors.text else color,
        maxLines = 1,
        modifier = if (enabled) Modifier.pressable(scale = 1f, source = source, onClick = onClick) else Modifier,
    )
}

fun formatSeconds(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

fun YtItem.caption(): String = subtitle.ifBlank { (this as? YtAlbum)?.year?.toString().orEmpty() }

@Composable
fun ItemTile(item: YtItem, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val actions = LocalActions.current
    val colors = AmTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val lift by animateFloatAsState(if (hovered) 1f else 0f, spring(dampingRatio = 1f, stiffness = 500f), label = "lift")
    val circle = item is YtArtist
    val playable = item !is YtArtist
    Column(
        modifier
            .hoverable(source)
            .onSecondaryClick { at -> actions.menu(item, at, emptyList()) }
            .pressable(scale = 0.97f, label = item.title, source = source, onClick = onClick ?: { actions.open(item) }),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            Cover(
                url = item.thumbnail,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val scale = 1f + 0.015f * lift
                    scaleX = scale
                    scaleY = scale
                },
                corner = AmShape.art,
                requestSize = TileCoverSize,
                elevated = !circle,
                circle = circle,
                glyph = if (item is YtPlaylist) AmIcons.Playlist else null,
            )
            val playReveal by animateFloatAsState(if (hovered && playable) 1f else 0f, AmMotion.enter(AmMotion.Quick), label = "tilePlay")
            if (lift > 0.01f) {
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = lift }
                        .clip(if (circle) CircleShape else ContinuousShape(AmShape.art))
                        .background(Brush.verticalGradient(listOf(Color(0x14000000), Color(0x73000000)))),
                ) {
                    if (playable && playReveal > 0.01f) {
                        Box(
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                                .size(42.dp)
                                .graphicsLayer {
                                    alpha = playReveal
                                    val s = 0.7f + 0.3f * playReveal
                                    scaleX = s
                                    scaleY = s
                                }
                                .pressable(scale = 0.88f, label = tr("Écouter", "Play")) { actions.playItem(item) }
                                .clip(CircleShape)
                                .background(colors.accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            AmIcon(AmIcons.Play, tint = colors.onAccent, size = 15.dp, modifier = Modifier.padding(start = 2.dp))
                        }
                    }
                    Box(
                        Modifier
                            .align(if (playable) Alignment.BottomEnd else Alignment.TopEnd)
                            .padding(10.dp)
                            .size(30.dp)
                            .pressable(scale = 0.88f, label = tr("Plus d'options", "More options")) { actions.menu(item, null, emptyList()) }
                            .clip(CircleShape)
                            .background(Color(0x59000000)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AmIcon(AmIcons.More, tint = Color.White, size = 16.dp)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        AmText(item.title, style = AmTheme.type.headline, maxLines = 1, textAlign = if (circle) TextAlign.Center else TextAlign.Unspecified, modifier = Modifier.fillMaxWidth())
        AmText(
            text = item.caption(),
            style = AmTheme.type.footnote,
            color = colors.textSecondary,
            maxLines = 1,
            textAlign = if (circle) TextAlign.Center else TextAlign.Unspecified,
            modifier = Modifier.fillMaxWidth().padding(top = 1.dp),
        )
    }
}

@Composable
fun Shelf(items: List<YtItem>, modifier: Modifier = Modifier, tileWidth: Dp = TileWidth, padding: Dp = PagePadding) {
    val list = rememberLazyListState()
    ScrollRow(list, arrowTop = tileWidth / 2 - 18.dp, modifier = modifier) {
        LazyRow(state = list, contentPadding = PaddingValues(horizontal = padding), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            items(items, key = { it.key }) { item -> ItemTile(item, Modifier.width(tileWidth)) }
        }
    }
}

@Composable
fun NowPlayingBars(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val phase = if (playing) {
        rememberInfiniteTransition(label = "bars").animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "bars")
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val level by animateFloatAsState(if (playing) 1f else 0f, spring(stiffness = 180f), label = "level")
    Canvas(modifier.size(16.dp)) {
        val bar = size.width / 5f
        repeat(3) { index ->
            val wave = (sin((phase.value + index * 0.31f) * 2f * PI.toFloat()) + 1f) / 2f
            val height = size.height * (0.24f + (0.2f + 0.56f * wave) * level)
            drawRoundRect(color, Offset(index * 2f * bar, size.height - height), Size(bar, height), CornerRadius(bar / 2f))
        }
    }
}

@Composable
fun RowsSkeleton(count: Int, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(count) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).shimmer(ContinuousShape(5.dp)))
                Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Box(Modifier.width(260.dp).height(13.dp).shimmer(ContinuousShape(5.dp)))
                    Box(Modifier.width(160.dp).height(11.dp).shimmer(ContinuousShape(5.dp)))
                }
            }
        }
    }
}

@Composable
fun TilesSkeleton(modifier: Modifier = Modifier, count: Int = 6, tileWidth: Dp = TileWidth) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        repeat(count) {
            Column(Modifier.width(tileWidth)) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).shimmer(ContinuousShape(14.dp)))
                Box(Modifier.padding(top = 10.dp).fillMaxWidth(0.8f).height(12.dp).shimmer(ContinuousShape(5.dp)))
                Box(Modifier.padding(top = 6.dp).fillMaxWidth(0.5f).height(10.dp).shimmer(ContinuousShape(5.dp)))
            }
        }
    }
}

@Composable
fun DownloadMark(trackId: String, modifier: Modifier = Modifier) {
    val colors = AmTheme.colors
    val info = LocalDownloads.current
    val state = info.states[trackId] ?: return
    val running = info.running[trackId]
    Box(modifier.size(13.dp), contentAlignment = Alignment.Center) {
        when {
            state == DownloadState.Done -> AmIcon(AmIcons.Downloaded, tint = colors.textTertiary, size = 13.dp)
            state == DownloadState.Failed -> AmIcon(AmIcons.Download, tint = colors.accent, size = 13.dp)
            running != null -> ProgressRing(running, colors.accent, Modifier.size(12.dp))
            else -> AmIcon(AmIcons.Download, tint = colors.textTertiary, size = 13.dp)
        }
    }
}

@Composable
fun ProgressRing(fraction: Float, color: Color, modifier: Modifier = Modifier, stroke: Dp = 1.6.dp) {
    val shown by animateFloatAsState(fraction.coerceIn(0f, 1f), spring(dampingRatio = 1f, stiffness = 120f), label = "ring")
    val track = AmTheme.colors.hairline
    Canvas(modifier) {
        val width = stroke.toPx()
        val inset = width / 2f
        val arc = Size(size.width - width, size.height - width)
        drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(width))
        drawArc(color, -90f, 360f * shown, false, Offset(inset, inset), arc, style = Stroke(width, cap = StrokeCap.Round))
    }
}

val PagePadding = 48.dp

fun itemGlyph(item: YtItem): ImageVector = when (item) {
    is YtTrack -> AmIcons.Song
    is YtAlbum -> AmIcons.Album
    is YtArtist -> AmIcons.Artist
    is YtPlaylist -> AmIcons.Playlist
}
