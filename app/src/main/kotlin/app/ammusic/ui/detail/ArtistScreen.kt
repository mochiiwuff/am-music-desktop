package app.ammusic.ui.detail

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.ammusic.data.MusicRepository
import app.ammusic.data.library.LibraryRepository
import app.ammusic.ui.ArtistRoute
import app.ammusic.ui.BrowseRoute
import app.ammusic.ui.components.AmIcon
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.BackButton
import app.ammusic.ui.components.Cover
import app.ammusic.ui.components.ErrorState
import app.ammusic.ui.components.HeroCoverSize
import app.ammusic.ui.components.LocalActions
import app.ammusic.ui.components.LocalCanGoBack
import app.ammusic.ui.components.PagePadding
import app.ammusic.ui.components.PillButton
import app.ammusic.ui.components.RowsSkeleton
import app.ammusic.ui.components.SectionHeader
import app.ammusic.ui.components.Shelf
import app.ammusic.ui.components.Tooltip
import app.ammusic.ui.components.TrackRow
import app.ammusic.ui.components.pressable
import app.ammusic.ui.shell.TopBarHeight
import app.ammusic.ui.theme.AmTheme
import app.ammusic.youtube.model.YtArtist
import app.ammusic.youtube.model.YtArtistPage
import app.ammusic.youtube.model.YtTrack
import app.ammusic.youtube.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TracksShown = 6

data class ArtistState(val name: String, val thumbnail: String?, val page: YtArtistPage? = null, val status: LoadStatus = LoadStatus.Loading)

class ArtistViewModel(val route: ArtistRoute, private val repository: MusicRepository, private val library: LibraryRepository) : ViewModel() {
    private val _state = MutableStateFlow(ArtistState(route.name, route.thumbnail))
    val state: StateFlow<ArtistState> = _state.asStateFlow()
    val savedIds = library.savedIds

    init {
        load()
    }

    fun toggleFollow() = library.toggleArtist(YtArtist(route.id, _state.value.name, _state.value.thumbnail))

    fun load() {
        _state.update { it.copy(status = LoadStatus.Loading) }
        viewModelScope.launch {
            val page = repository.artist(route.id).getOrNull()
            _state.update {
                if (page == null) {
                    it.copy(status = LoadStatus.Error)
                } else {
                    it.copy(name = page.artist.title.ifBlank { it.name }, thumbnail = page.artist.thumbnail ?: it.thumbnail, page = page, status = LoadStatus.Ready)
                }
            }
        }
    }
}

@Composable
fun ArtistScreen(viewModel: ArtistViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val savedIds by viewModel.savedIds.collectAsStateWithLifecycle()
    val route = viewModel.route
    val actions = LocalActions.current
    val list = rememberLazyListState()
    val page = state.page
    val topTracks = remember(page) {
        page?.sections?.firstOrNull { section -> section.items.all { it is YtTrack } }?.items?.filterIsInstance<YtTrack>().orEmpty()
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 56.dp)) {
            item(key = "hero", contentType = "hero") {
                Hero(
                    state = state,
                    following = route.id in savedIds,
                    scrolled = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE },
                    canPlay = topTracks.isNotEmpty(),
                    onPlay = { actions.playAll(topTracks, 0, false) },
                    onShuffle = { actions.playAll(topTracks, 0, true) },
                    onFollow = viewModel::toggleFollow,
                )
            }
            when {
                state.status == LoadStatus.Loading -> item(key = "skeleton") { RowsSkeleton(5, Modifier.padding(horizontal = PagePadding, vertical = 24.dp)) }

                state.status == LoadStatus.Error || page == null -> item(key = "error") {
                    ErrorState(tr("Artiste indisponible", "Artist unavailable"), tr("Vérifiez votre connexion.", "Check your connection."), viewModel::load)
                }

                else -> {
                    page.sections.forEachIndexed { index, section ->
                        val more = section.moreId?.let { id -> { actions.navigate(BrowseRoute(id, section.moreParams, section.title, artist = true)) } }
                        item(key = "header$index", contentType = "header") {
                            SectionHeader(section.title, Modifier.padding(horizontal = PagePadding), top = if (index == 0) 20.dp else 36.dp, onMore = more)
                        }
                        if (section.items.all { it is YtTrack }) {
                            val tracks = section.items.filterIsInstance<YtTrack>()
                            item(key = "tracks$index", contentType = "tracks") { TopTracks(tracks) }
                        } else {
                            item(key = "section$index", contentType = "shelf") { Shelf(section.items, tileWidth = if (section.items.all { it is YtArtist }) 160.dp else 176.dp) }
                        }
                    }
                    page.description?.let { description ->
                        item(key = "aboutHeader", contentType = "header") { SectionHeader(tr("À propos", "About"), Modifier.padding(horizontal = PagePadding), top = 36.dp) }
                        item(key = "about", contentType = "text") { About(description) }
                    }
                }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(top = TopBarHeight + 4.dp, bottom = 4.dp, end = 3.dp))
    }
}

@Composable
private fun Hero(
    state: ArtistState,
    following: Boolean,
    scrolled: () -> Float,
    canPlay: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onFollow: () -> Unit,
) {
    val colors = AmTheme.colors
    Box(Modifier.fillMaxWidth().height(420.dp).clipToBounds()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val offset = scrolled().coerceAtMost(size.height)
                translationY = offset * 0.4f
                alpha = 1f - (offset / size.height).coerceIn(0f, 1f) * 0.6f
            },
        ) {
            Cover(state.thumbnail, Modifier.fillMaxSize(), corner = 0.dp, requestSize = HeroCoverSize)
            Cover(state.thumbnail, Modifier.fillMaxSize(), corner = 0.dp, requestSize = 1600, placeholder = false)
        }
        Box(
            Modifier.fillMaxSize().drawBehind {
                val ground = colors.background
                drawRect(Brush.verticalGradient(listOf(ground.copy(alpha = 0.55f), Color.Transparent), endY = 140.dp.toPx()))
                drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.7f to ground.copy(alpha = 0.78f), 1f to ground, startY = size.height * 0.35f, endY = size.height))
            },
        )
        if (LocalCanGoBack.current) BackButton(Modifier.padding(start = PagePadding, top = TopBarHeight + 6.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(start = PagePadding, end = PagePadding, bottom = 18.dp)) {
            AmText(state.name, style = AmTheme.type.hero.copy(fontSize = 52.sp, lineHeight = 56.sp), maxLines = 2)
            state.page?.listeners?.let { AmText(it, style = AmTheme.type.subhead, color = colors.textSecondary, modifier = Modifier.padding(top = 4.dp)) }
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tooltip(tr("Écouter", "Play")) {
                    Box(
                        Modifier.size(48.dp).pressable(scale = 0.9f, enabled = canPlay, onClick = onPlay).clip(CircleShape).background(if (canPlay) colors.accent else colors.surfaceHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        AmIcon(AmIcons.Play, tint = Color.White, size = 20.dp, modifier = Modifier.padding(start = 3.dp))
                    }
                }
                PillButton(tr("Aléatoire", "Shuffle"), onClick = onShuffle, icon = AmIcons.Shuffle, enabled = canPlay)
                PillButton(
                    text = if (following) tr("Suivi", "Following") else tr("Suivre", "Follow"),
                    onClick = onFollow,
                    icon = if (following) AmIcons.Check else AmIcons.Plus,
                    enabled = state.status == LoadStatus.Ready,
                )
            }
        }
    }
}

@Composable
private fun TopTracks(tracks: List<YtTrack>) {
    val actions = LocalActions.current
    val shown = tracks.take(TracksShown)
    val columns = shown.chunked((shown.size + 1) / 2)
    Row(Modifier.fillMaxWidth().padding(horizontal = PagePadding - 10.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        columns.forEach { column ->
            Column(Modifier.weight(1f)) {
                column.forEach { track ->
                    TrackRow(track, showAlbum = false) { actions.playAll(tracks, tracks.indexOf(track), null) }
                }
            }
        }
        if (columns.size == 1) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun About(text: String) {
    var open by remember { mutableStateOf(false) }
    val colors = AmTheme.colors
    Column(Modifier.padding(horizontal = PagePadding).width(720.dp)) {
        AmText(text, style = AmTheme.type.body, color = colors.textSecondary, maxLines = if (open) Int.MAX_VALUE else 4)
        AmText(
            text = if (open) tr("Moins", "Less") else tr("Plus", "More"),
            style = AmTheme.type.headline,
            color = colors.accent,
            modifier = Modifier.padding(top = 6.dp).pressable(scale = 0.97f) { open = !open },
        )
    }
}
