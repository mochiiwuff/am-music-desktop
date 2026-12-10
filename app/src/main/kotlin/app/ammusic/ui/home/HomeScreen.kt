package app.ammusic.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.ammusic.data.AccountStore
import app.ammusic.data.MusicRepository
import app.ammusic.ui.BrowseRoute
import app.ammusic.ui.components.AmIcon
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.Cover
import app.ammusic.ui.components.ErrorState
import app.ammusic.ui.components.HeroCoverSize
import app.ammusic.ui.components.LocalActions
import app.ammusic.ui.components.Page
import app.ammusic.ui.components.PagePadding
import app.ammusic.ui.components.ScrollRow
import app.ammusic.ui.components.SectionHeader
import app.ammusic.ui.components.Shelf
import app.ammusic.ui.components.TilesSkeleton
import app.ammusic.ui.components.TrackRow
import app.ammusic.ui.components.cascade
import app.ammusic.ui.components.hovered
import app.ammusic.ui.components.onSecondaryClick
import app.ammusic.ui.components.pressable
import app.ammusic.ui.components.shimmer
import app.ammusic.ui.player.rememberPlayerColors
import app.ammusic.ui.theme.AmMotion
import app.ammusic.ui.theme.AmTheme
import app.ammusic.ui.theme.ContinuousShape
import app.ammusic.youtube.model.YtAlbum
import app.ammusic.youtube.model.YtArtist
import app.ammusic.youtube.model.YtItem
import app.ammusic.youtube.model.YtMood
import app.ammusic.youtube.model.YtPlaylist
import app.ammusic.youtube.model.YtSection
import app.ammusic.youtube.model.YtTrack
import app.ammusic.youtube.tr
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

sealed interface HomeState {
    data object Loading : HomeState
    data object Error : HomeState
    data class Content(val sections: List<YtSection>, val moods: List<YtMood>) : HomeState
}

class HomeViewModel(private val repository: MusicRepository, account: AccountStore) : ViewModel() {
    private val _state = MutableStateFlow<HomeState>(HomeState.Loading)
    val state: StateFlow<HomeState> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch { account.account.map { it != null }.distinctUntilChanged().drop(1).collect { load() } }
    }

    fun load() {
        _state.value = HomeState.Loading
        viewModelScope.launch {
            val moods = async { repository.moods().getOrDefault(emptyList()) }
            _state.value = repository.home().fold(
                onSuccess = { HomeState.Content(it, moods.await()) },
                onFailure = { HomeState.Error },
            )
        }
    }
}

@Composable
fun HomeScreen(viewModel: HomeViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Page(title = tr("Accueil", "Home")) {
        when (val current = state) {
            HomeState.Loading -> item(key = "skeleton") { HomeSkeleton() }

            HomeState.Error -> item(key = "error") {
                ErrorState(tr("Accueil indisponible", "Home unavailable"), tr("Vérifiez votre connexion.", "Check your connection."), viewModel::load)
            }

            is HomeState.Content -> {
                val hero = current.sections.indexOfFirst { section -> section.items.none { it is YtTrack } }
                current.sections.forEachIndexed { index, section ->
                    item(key = "header$index", contentType = "header") {
                        SectionHeader(section.title, Modifier.padding(horizontal = PagePadding).cascade(index * 2), top = if (index == 0) 14.dp else 38.dp)
                    }
                    item(key = "section$index", contentType = "section") {
                        Box(Modifier.cascade(index * 2 + 1)) {
                            when {
                                section.items.all { it is YtTrack } -> QuickPicks(section.items.filterIsInstance<YtTrack>())
                                index == hero -> HeroRow(section.items)
                                else -> Shelf(section.items)
                            }
                        }
                    }
                }
                if (current.moods.isNotEmpty()) {
                    item(key = "moodsHeader", contentType = "header") {
                        SectionHeader(tr("Humeurs et genres", "Moods and genres"), Modifier.padding(horizontal = PagePadding), top = 38.dp)
                    }
                    item(key = "moods", contentType = "moods") { MoodShelf(current.moods.take(24)) }
                }
            }
        }
    }
}

private fun YtItem.kind(): String = when (this) {
    is YtTrack -> tr("Titre", "Song")
    is YtAlbum -> "Album"
    is YtPlaylist -> "Playlist"
    is YtArtist -> tr("Artiste", "Artist")
}

@Composable
private fun HeroRow(items: List<YtItem>) {
    val list = rememberLazyListState()
    ScrollRow(list, arrowTop = 150.dp) {
        LazyRow(state = list, contentPadding = PaddingValues(horizontal = PagePadding), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            items(items, key = { it.key }) { item -> HeroCard(item) }
        }
    }
}

@Composable
private fun HeroCard(item: YtItem, modifier: Modifier = Modifier) {
    val actions = LocalActions.current
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val zoom by animateFloatAsState(if (hovered) 1.04f else 1f, spring(dampingRatio = 1f, stiffness = 260f), label = "zoom")
    val tint = rememberPlayerColors(item.thumbnail, stiffness = 300f).base
    val playReveal by animateFloatAsState(if (hovered && item !is YtArtist) 1f else 0f, AmMotion.enter(AmMotion.Quick), label = "heroPlay")
    Box(
        modifier
            .size(320.dp)
            .hoverable(source)
            .onSecondaryClick { at -> actions.menu(item, at, emptyList()) }
            .pressable(scale = 0.98f, label = item.title, source = source) { actions.open(item) }
            .clip(ContinuousShape(20.dp))
            .drawBehind { drawRect(tint) },
    ) {
        Cover(
            url = item.thumbnail,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoom
                scaleY = zoom
            },
            corner = 0.dp,
            requestSize = HeroCoverSize,
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(168.dp)
                .drawBehind {
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.28f to Color.Black.copy(alpha = 0.35f),
                            0.7f to Color.Black.copy(alpha = 0.72f),
                            1f to Color.Black.copy(alpha = 0.88f),
                        ),
                    )
                },
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            AmText(item.kind(), style = AmTheme.type.caption.copy(fontWeight = FontWeight.SemiBold), color = Color(0xB3FFFFFF))
            AmText(item.title, style = AmTheme.type.section, color = Color.White, maxLines = 2, modifier = Modifier.padding(top = 3.dp))
            if (item.subtitle.isNotBlank()) AmText(item.subtitle, style = AmTheme.type.subhead, color = Color(0xCCFFFFFF), maxLines = 1, modifier = Modifier.padding(top = 2.dp))
        }
        if (playReveal > 0.01f) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(14.dp)
                    .size(38.dp)
                    .graphicsLayer {
                        alpha = playReveal
                        val s = 0.75f + 0.25f * playReveal
                        scaleX = s
                        scaleY = s
                    }
                    .pressable(scale = 0.88f, label = tr("Écouter", "Play")) { actions.playItem(item) }
                    .clip(CircleShape)
                    .background(Color(0x66000000)),
                contentAlignment = Alignment.Center,
            ) {
                AmIcon(AmIcons.Play, tint = Color.White, size = 16.dp, modifier = Modifier.padding(start = 2.dp))
            }
        }
    }
}

@Composable
private fun QuickPicks(tracks: List<YtTrack>) {
    val actions = LocalActions.current
    val rows = tracks.size.coerceIn(1, 4)
    val grid = rememberLazyGridState()
    Box(Modifier.fillMaxWidth().height((56 * rows).dp)) {
        LazyHorizontalGrid(
            rows = GridCells.Fixed(rows),
            state = grid,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = PagePadding - 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(tracks, key = { it.id }) { track ->
                TrackRow(track, Modifier.width(380.dp), showAlbum = false) {
                    actions.playAll(tracks, tracks.indexOf(track), false)
                }
            }
        }
    }
}

@Composable
private fun MoodShelf(moods: List<YtMood>) {
    val actions = LocalActions.current
    val list = rememberLazyListState()
    val columns = moods.chunked(2)
    ScrollRow(list, arrowTop = 60.dp) {
        LazyRow(state = list, contentPadding = PaddingValues(horizontal = PagePadding), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(columns, key = { it.first().title }) { pair ->
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    pair.forEach { mood -> MoodTile(mood, Modifier.width(220.dp)) { actions.navigate(BrowseRoute(mood.browseId, mood.params, mood.title, artist = false)) } }
                }
            }
        }
    }
}

@Composable
fun MoodTile(mood: YtMood, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val color = Color(mood.color.toInt()).copy(alpha = 1f)
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val glow by animateFloatAsState(if (hovered) 1f else 0f, spring(stiffness = 500f), label = "glow")
    Box(
        modifier
            .height(108.dp)
            .hoverable(source)
            .pressable(scale = 0.97f, label = mood.title, source = source, onClick = onClick)
            .clip(ContinuousShape(12.dp))
            .background(AmTheme.colors.surface)
            .drawBehind {
                drawRect(Brush.linearGradient(listOf(color.copy(alpha = 0.9f), color.copy(alpha = 0.3f + 0.2f * glow))))
            },
    ) {
        AmText(mood.title, style = AmTheme.type.headline, color = Color.White, maxLines = 2, modifier = Modifier.align(Alignment.BottomStart).padding(14.dp))
    }
}

@Composable
private fun HomeSkeleton() {
    Column(Modifier.padding(start = PagePadding, top = 18.dp)) {
        Box(Modifier.width(200.dp).height(22.dp).shimmer(ContinuousShape(7.dp)))
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            repeat(4) { Box(Modifier.size(332.dp, 440.dp).shimmer(ContinuousShape(20.dp))) }
        }
        Spacer(Modifier.height(40.dp))
        Box(Modifier.width(240.dp).height(22.dp).shimmer(ContinuousShape(7.dp)))
        Spacer(Modifier.height(14.dp))
        TilesSkeleton(count = 7)
    }
}
