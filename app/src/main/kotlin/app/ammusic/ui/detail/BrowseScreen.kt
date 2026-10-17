package app.ammusic.ui.detail

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.ammusic.data.MusicRepository
import app.ammusic.ui.BrowseRoute
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.ErrorState
import app.ammusic.ui.components.GridPage
import app.ammusic.ui.components.ItemTile
import app.ammusic.ui.components.LocalActions
import app.ammusic.ui.components.Page
import app.ammusic.ui.components.PagePadding
import app.ammusic.ui.components.RowsSkeleton
import app.ammusic.ui.components.SectionHeader
import app.ammusic.ui.components.Shelf
import app.ammusic.ui.components.TrackRow
import app.ammusic.ui.components.fullWidth
import app.ammusic.ui.home.MoodTile
import app.ammusic.ui.theme.AmTheme
import app.ammusic.youtube.model.YtBrowsePage
import app.ammusic.youtube.model.YtMood
import app.ammusic.youtube.model.YtTrack
import app.ammusic.youtube.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LoadStatus { Loading, Ready, Error }

data class BrowseState(val title: String, val page: YtBrowsePage? = null, val status: LoadStatus = LoadStatus.Loading)

class BrowseViewModel(private val route: BrowseRoute, private val repository: MusicRepository) : ViewModel() {
    private val _state = MutableStateFlow(BrowseState(route.title))
    val state: StateFlow<BrowseState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(status = LoadStatus.Loading) }
        viewModelScope.launch {
            val result = if (route.artist) repository.artistItems(route.browseId, route.params) else repository.mood(route.browseId, route.params)
            _state.update { state ->
                result.fold(
                    onSuccess = { state.copy(title = state.title.ifBlank { it.title }, page = it, status = LoadStatus.Ready) },
                    onFailure = { state.copy(status = LoadStatus.Error) },
                )
            }
        }
    }
}

@Composable
fun BrowseScreen(viewModel: BrowseViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions = LocalActions.current
    val sections = state.page?.sections.orEmpty()
    val single = sections.singleOrNull()?.items

    if (state.status == LoadStatus.Ready && single != null && single.none { it is YtTrack }) {
        GridPage(title = state.title) {
            items(single, key = { it.key }) { item -> ItemTile(item) }
        }
        return
    }

    Page(title = state.title) {
        when {
            state.status == LoadStatus.Loading -> item(key = "skeleton") { RowsSkeleton(8, Modifier.padding(horizontal = PagePadding, vertical = 16.dp)) }

            state.status == LoadStatus.Error -> item(key = "error") {
                ErrorState(tr("Contenu indisponible", "Content unavailable"), tr("Vérifiez votre connexion.", "Check your connection."), viewModel::load)
            }

            sections.isEmpty() -> item(key = "empty") {
                AmText(
                    text = tr("Rien à afficher ici pour le moment.", "Nothing to show here yet."),
                    color = AmTheme.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = PagePadding, vertical = 32.dp),
                )
            }

            single != null -> {
                val tracks = single.filterIsInstance<YtTrack>()
                itemsIndexed(tracks, key = { _, track -> track.id }, contentType = { _, _ -> "track" }) { index, track ->
                    TrackRow(track, Modifier.padding(horizontal = PagePadding - 10.dp)) { actions.playAll(tracks, index, null) }
                }
            }

            else -> sections.forEachIndexed { index, section ->
                item(key = "header$index", contentType = "header") {
                    SectionHeader(section.title, Modifier.padding(horizontal = PagePadding), top = if (index == 0) 12.dp else 36.dp)
                }
                item(key = "section$index", contentType = "shelf") { Shelf(section.items) }
            }
        }
    }
}

class ExploreViewModel(private val repository: MusicRepository) : ViewModel() {
    private val _moods = MutableStateFlow<List<YtMood>?>(null)
    val moods: StateFlow<List<YtMood>?> = _moods.asStateFlow()
    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed.asStateFlow()

    init {
        load()
    }

    fun load() {
        _failed.value = false
        viewModelScope.launch {
            repository.moods().fold(onSuccess = { _moods.value = it }, onFailure = { _failed.value = true })
        }
    }
}

@Composable
fun ExploreScreen(viewModel: ExploreViewModel) {
    val moods by viewModel.moods.collectAsStateWithLifecycle()
    val failed by viewModel.failed.collectAsStateWithLifecycle()
    val actions = LocalActions.current
    GridPage(title = tr("Explorer", "Browse"), minSize = 210.dp) {
        when {
            failed -> fullWidth("error") {
                ErrorState(tr("Explorer indisponible", "Browse unavailable"), tr("Vérifiez votre connexion.", "Check your connection."), viewModel::load)
            }
            moods == null -> fullWidth("skeleton") { RowsSkeleton(6) }
            else -> {
                fullWidth("subtitle") {
                    AmText(tr("Humeurs, genres et classements", "Moods, genres and charts"), style = AmTheme.type.subhead, color = AmTheme.colors.textSecondary)
                }
                items(moods.orEmpty(), key = { it.title }) { mood ->
                    MoodTile(mood, Modifier.fillMaxWidth()) { actions.navigate(BrowseRoute(mood.browseId, mood.params, mood.title, artist = false)) }
                }
            }
        }
    }
}

