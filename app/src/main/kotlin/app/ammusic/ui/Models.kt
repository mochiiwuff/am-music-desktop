package app.ammusic.ui

import app.ammusic.data.AccountStore
import app.ammusic.data.MusicRepository
import app.ammusic.data.SearchHistory
import app.ammusic.data.downloads.DownloadRepository
import app.ammusic.data.library.LibraryRepository
import app.ammusic.data.lyrics.Lyrics
import app.ammusic.data.lyrics.LyricsRepository
import app.ammusic.data.lyrics.Translation
import app.ammusic.playback.PlayerController
import app.ammusic.youtube.isFrench
import app.ammusic.youtube.model.YtAlbum
import app.ammusic.youtube.model.YtArtist
import app.ammusic.youtube.model.YtItem
import app.ammusic.youtube.model.YtPlaylist
import app.ammusic.youtube.model.YtSearchFilter
import app.ammusic.youtube.model.YtSection
import app.ammusic.youtube.model.YtTrack
import app.ammusic.youtube.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withTimeoutOrNull

class PlayerModel(
    val controller: PlayerController,
    private val lyricsRepository: LyricsRepository,
    private val library: LibraryRepository,
    private val music: MusicRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)
    val state = controller.state
    val sleep = controller.sleep

    private val _lyrics = MutableStateFlow<Lyrics?>(null)
    val lyrics: StateFlow<Lyrics?> = _lyrics.asStateFlow()
    private var lyricsFor: String? = null
    private var lyricsJob: Job? = null
    private val _translation = MutableStateFlow<Translation?>(null)
    val translation: StateFlow<Translation?> = _translation.asStateFlow()
    private var translationFor: String? = null

    val positionMs: Long get() = controller.positionMs

    fun loadLyrics() {
        val track = state.value.track ?: return
        if (lyricsFor == track.id) return
        lyricsFor = track.id
        _lyrics.value = null
        _translation.value = null
        translationFor = null
        lyricsJob?.cancel()
        lyricsJob = scope.launch {
            val duration = withTimeoutOrNull(3_000) { state.first { it.track?.id == track.id && it.durationMs > 0 }.durationMs } ?: 0L
            _lyrics.value = lyricsRepository.find(track, duration)
        }
    }

    fun loadTranslation(lines: List<String>) {
        val key = lyricsFor ?: return
        if (translationFor == key) return
        translationFor = key
        scope.launch {
            val result = lyricsRepository.translate(lines, if (isFrench) "fr" else "en")
            if (translationFor != key) return@launch
            _translation.value = result
            if (result == null) translationFor = null
        }
    }

    fun saveQueue(title: String) {
        val tracks = state.value.queue
        if (tracks.isEmpty()) return
        scope.launch { library.createPlaylist(title)?.let { id -> library.addAllToPlaylist(id, title, tracks) } }
    }

    fun playItem(item: YtItem) {
        if (item is YtTrack) {
            controller.play(item)
            return
        }
        scope.launch { tracksOf(item)?.let { controller.playAll(it, 0, false) } }
    }

    fun queueItem(item: YtItem, next: Boolean) {
        scope.launch {
            val tracks = tracksOf(item) ?: return@launch
            if (next) tracks.asReversed().forEach(controller::playNext) else tracks.forEach(controller::addToQueue)
            library.announce(if (next) tr("Lu ensuite : ${item.title}", "Playing next: ${item.title}") else tr("Ajouté à la file : ${item.title}", "Added to queue: ${item.title}"))
        }
    }

    private suspend fun tracksOf(item: YtItem): List<YtTrack>? {
        val result = when (item) {
            is YtTrack -> Result.success(listOf(item))
            is YtAlbum -> music.album(item.id).map { it.tracks }
            is YtPlaylist -> {
                val local = library.playlistWithTracks(item.id).first().second
                if (local.isNotEmpty()) Result.success(local) else music.playlist(item.id).map { it.tracks }
            }
            else -> Result.success(emptyList())
        }
        return result.onFailure { library.announce(failed()) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun startRadio(track: YtTrack) {
        scope.launch {
            val more = music.radio(track.id).getOrNull().orEmpty().filterNot { it.id == track.id }
            controller.playAll(listOf(track) + more, 0, false)
        }
    }

    private fun failed() = tr("Lecture impossible pour le moment", "Can't play this right now")
}

sealed interface SearchResults {
    data object None : SearchResults
    data object Loading : SearchResults
    data object Error : SearchResults
    data class Content(val sections: List<YtSection>) : SearchResults
    data class Filtered(val items: List<YtItem>, val continuation: String?) : SearchResults
}

data class SearchState(
    val query: String = "",
    val submitted: String = "",
    val suggestions: List<String> = emptyList(),
    val results: SearchResults = SearchResults.None,
    val filter: YtSearchFilter? = null,
    val history: List<String> = emptyList(),
)

@OptIn(FlowPreview::class)
class SearchModel(private val repository: MusicRepository, private val history: SearchHistory) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)
    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state.asStateFlow()
    private val typed = MutableStateFlow("")
    private var search: Job? = null
    private var more: Job? = null

    init {
        scope.launch { history.entries.collect { entries -> _state.update { it.copy(history = entries) } } }
        scope.launch {
            typed.debounce(220).collectLatest { query ->
                val suggestions = if (query.isBlank()) emptyList() else repository.suggestions(query).getOrDefault(emptyList())
                _state.update { if (it.query == query) it.copy(suggestions = suggestions) else it }
            }
        }
        scope.launch {
            typed.debounce(650).collectLatest { query ->
                if (query.isNotBlank() && query.trim() != _state.value.submitted) launchSearch(query.trim(), remember = false)
            }
        }
    }

    fun onQuery(query: String) {
        typed.value = query
        _state.update {
            it.copy(
                query = query,
                suggestions = if (query.isBlank()) emptyList() else it.suggestions,
                results = if (query.isBlank()) SearchResults.None else it.results,
                submitted = if (query.isBlank()) "" else it.submitted,
            )
        }
        if (query.isBlank()) search?.cancel()
    }

    fun submit(query: String = _state.value.query) {
        if (query.isBlank()) return
        typed.value = query
        _state.update { it.copy(query = query, suggestions = emptyList()) }
        launchSearch(query.trim(), remember = true)
    }

    fun onFilter(filter: YtSearchFilter?) {
        if (_state.value.filter == filter) return
        _state.update { it.copy(filter = filter) }
        val query = _state.value.submitted.ifBlank { _state.value.query.trim() }
        if (query.isNotBlank()) launchSearch(query, remember = false)
    }

    fun forget(query: String) = history.remove(query)

    fun clearHistory() = history.clear()

    private fun launchSearch(query: String, remember: Boolean) {
        if (remember) history.add(query)
        val filter = _state.value.filter
        search?.cancel()
        more?.cancel()
        _state.update { it.copy(submitted = query, results = SearchResults.Loading) }
        search = scope.launch {
            val results = if (filter == null) {
                repository.search(query).fold({ SearchResults.Content(it) }, { SearchResults.Error })
            } else {
                repository.search(query, filter).fold({ SearchResults.Filtered(it.items, it.continuation) }, { SearchResults.Error })
            }
            _state.update { if (it.submitted == query) it.copy(results = results) else it }
        }
    }

    fun loadMore() {
        val current = _state.value.results as? SearchResults.Filtered ?: return
        val token = current.continuation ?: return
        if (more?.isActive == true) return
        more = scope.launch {
            val next = repository.searchMore(token).fold(
                onSuccess = { page -> SearchResults.Filtered((current.items + page.items).distinctBy { it.key }, page.continuation) },
                onFailure = { current.copy(continuation = null) },
            )
            _state.update { if (it.results === current) it.copy(results = next) else it }
        }
    }
}

class LibraryModel(
    private val library: LibraryRepository,
    private val downloads: DownloadRepository,
    private val account: AccountStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)
    val liked = library.liked.shared()
    val history = library.history.shared()
    val albums = library.albums.shared()
    val artists = library.artists.shared()
    val playlists = library.playlists.shared()
    val likedIds = library.likedIds
    val savedIds = library.savedIds
    val notices = library.notices
    val downloadStates = downloads.states
    val downloadRunning = downloads.running
    val downloadBytes = downloads.bytes
    val downloaded = downloads.tracks.shared()
    val accountState = account.account

    private fun <T> Flow<List<T>>.shared(): StateFlow<List<T>> = stateIn(scope, SharingStarted.Eagerly, emptyList())

    fun refresh() {
        scope.launch { library.sync(force = false) }
    }

    fun toggleLike(track: YtTrack) = library.toggleLike(track)

    fun toggleSaved(item: YtItem) {
        when (item) {
            is YtAlbum -> library.toggleAlbum(item)
            is YtPlaylist -> library.togglePlaylist(item)
            is YtArtist -> library.toggleArtist(item)
            is YtTrack -> library.toggleLike(item)
        }
    }

    fun addToPlaylist(playlistId: String, track: YtTrack) = library.addToPlaylist(playlistId, track)

    fun removeFromPlaylist(playlistId: String, track: YtTrack) = library.removeFromPlaylist(playlistId, track)

    fun createPlaylist(title: String, then: (String) -> Unit = {}) {
        scope.launch { library.createPlaylist(title)?.let(then) }
    }

    fun renamePlaylist(id: String, title: String) = library.renamePlaylist(id, title)

    fun deletePlaylist(id: String) = library.deletePlaylist(id)

    fun addToNewPlaylist(title: String, tracks: List<YtTrack>) = createPlaylist(title) { id -> library.addAllToPlaylist(id, title, tracks) }

    fun clearHistory() = library.clearHistory()

    fun download(tracks: List<YtTrack>) = downloads.download(tracks)

    fun removeDownloads(ids: Collection<String>) = downloads.remove(ids)

    fun announce(text: String) = library.announce(text)
}

