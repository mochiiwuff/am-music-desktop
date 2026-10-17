package app.ammusic.ui.detail

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.ammusic.data.MusicRepository
import app.ammusic.data.library.CoverSeparator
import app.ammusic.data.library.DownloadState
import app.ammusic.data.library.LibraryRepository
import app.ammusic.data.library.songCount
import app.ammusic.ui.AddSongsRoute
import app.ammusic.ui.ArtistRoute
import app.ammusic.ui.CollectionRoute
import app.ammusic.ui.components.AmIcon
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.AppActions
import app.ammusic.ui.components.BackButton
import app.ammusic.ui.components.Cover
import app.ammusic.ui.components.EmptyState
import app.ammusic.ui.components.ErrorState
import app.ammusic.ui.components.HeroCoverSize
import app.ammusic.ui.components.IconButton
import app.ammusic.ui.components.LinkText
import app.ammusic.ui.components.LocalActions
import app.ammusic.ui.components.LocalCanGoBack
import app.ammusic.ui.components.LocalDownloads
import app.ammusic.ui.components.LocalNowPlaying
import app.ammusic.ui.components.MenuEntry
import app.ammusic.ui.components.PagePadding
import app.ammusic.ui.components.PillButton
import app.ammusic.ui.components.ProgressRing
import app.ammusic.ui.components.PromptRequest
import app.ammusic.ui.components.RowsSkeleton
import app.ammusic.ui.components.SectionHeader
import app.ammusic.ui.components.Shelf
import app.ammusic.ui.components.Tooltip
import app.ammusic.ui.components.TrackRow
import app.ammusic.ui.components.hovered
import app.ammusic.ui.components.pressable
import app.ammusic.ui.player.rememberPlayerColors
import app.ammusic.ui.shell.TopBarHeight
import app.ammusic.ui.theme.AmTheme
import app.ammusic.youtube.model.YtAlbum
import app.ammusic.youtube.model.YtPlaylist
import app.ammusic.youtube.model.YtTrack
import app.ammusic.youtube.tr
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private const val MaxPlaylistPages = 20

data class CollectionState(
    val isAlbum: Boolean,
    val title: String,
    val subtitle: String,
    val thumbnail: String?,
    val artistId: String? = null,
    val year: Int? = null,
    val description: String? = null,
    val tracks: List<YtTrack> = emptyList(),
    val otherVersions: List<YtAlbum> = emptyList(),
    val status: LoadStatus = LoadStatus.Loading,
    val playlistId: String = "",
    val editable: Boolean = false,
)

class CollectionViewModel(
    val route: CollectionRoute,
    private val repository: MusicRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    private val local = !route.album && library.isLocal(route.id)
    private val _state = MutableStateFlow(CollectionState(route.album, route.title, route.subtitle, route.thumbnail))
    val state: StateFlow<CollectionState> = _state.asStateFlow()
    val savedIds = library.savedIds
    private var job: Job? = null
    private var mirrored = false

    init {
        load()
    }

    fun load() {
        job?.cancel()
        _state.update { it.copy(status = LoadStatus.Loading) }
        job = viewModelScope.launch {
            when {
                route.album -> loadAlbum()
                local || library.isMine(route.id) -> watchMirror()
                else -> loadPlaylist()
            }
        }
    }

    private suspend fun watchMirror() = coroutineScope {
        mirrored = true
        val refresh = MutableStateFlow(if (local) true else null)
        if (!local) launch { refresh.value = library.refreshPlaylist(route.id) }
        combine(library.playlistWithTracks(route.id), refresh) { (playlist, tracks), refreshed -> Triple(playlist, tracks, refreshed) }
            .collect { (playlist, tracks, refreshed) ->
                _state.update {
                    it.copy(
                        title = playlist?.title ?: it.title,
                        subtitle = "",
                        thumbnail = if (playlist != null) playlist.thumbnail else it.thumbnail,
                        tracks = tracks,
                        editable = true,
                        status = when {
                            tracks.isNotEmpty() || refreshed == true -> LoadStatus.Ready
                            refreshed == false -> LoadStatus.Error
                            else -> LoadStatus.Loading
                        },
                    )
                }
            }
    }

    fun toggleSaved() {
        val current = _state.value
        if (current.isAlbum) {
            library.toggleAlbum(YtAlbum(route.id, current.playlistId, current.title, current.subtitle, current.thumbnail, current.artistId, current.year))
        } else {
            library.togglePlaylist(YtPlaylist(route.id, current.title, current.subtitle, current.thumbnail))
        }
    }

    fun rename(title: String) {
        if (title.isBlank()) return
        _state.update { it.copy(title = title.trim()) }
        library.renamePlaylist(route.id, title.trim())
    }

    fun delete() = library.deletePlaylist(route.id)

    fun reorder(tracks: List<YtTrack>) = library.reorderPlaylist(route.id, tracks)

    fun remove(track: YtTrack) {
        if (!mirrored) _state.update { it.copy(tracks = it.tracks - track) }
        library.removeFromPlaylist(route.id, track)
    }

    private suspend fun loadAlbum() {
        val page = repository.album(route.id).getOrElse { return fail() }
        _state.update {
            it.copy(
                title = page.album.title,
                subtitle = page.album.subtitle.ifBlank { it.subtitle },
                thumbnail = it.thumbnail ?: page.album.thumbnail,
                artistId = page.album.artistId,
                year = page.album.year,
                tracks = page.tracks,
                otherVersions = page.otherVersions,
                playlistId = page.album.playlistId,
                status = LoadStatus.Ready,
            )
        }
    }

    private suspend fun loadPlaylist() {
        val page = repository.playlist(route.id).getOrElse { return fail() }
        _state.update {
            it.copy(
                title = page.playlist.title,
                subtitle = page.playlist.subtitle.ifBlank { it.subtitle },
                thumbnail = it.thumbnail ?: page.playlist.thumbnail,
                description = page.description,
                editable = page.playlist.editable,
                tracks = page.tracks,
                status = LoadStatus.Ready,
            )
        }
        var token = page.continuation
        var pages = 0
        while (token != null && pages++ < MaxPlaylistPages) {
            val (tracks, next) = repository.playlistMore(token).getOrNull() ?: break
            _state.update { it.copy(tracks = (it.tracks + tracks).distinctBy(YtTrack::id)) }
            token = next
        }
    }

    private fun fail() = _state.update { it.copy(status = LoadStatus.Error) }
}

@Composable
fun CollectionScreen(viewModel: CollectionViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val savedIds by viewModel.savedIds.collectAsStateWithLifecycle()
    val route = viewModel.route
    val actions = LocalActions.current
    val list = rememberLazyListState()
    val now = LocalNowPlaying.current
    val active = remember(now.id, state.tracks) { now.id != null && state.tracks.any { it.id == now.id } }
    var order by remember { mutableStateOf<List<YtTrack>?>(null) }
    val shown = order ?: state.tracks
    LaunchedEffect(state.tracks) { order = null }
    val reorder = rememberReorderableLazyListState(list, onMove = { from, to ->
        val current = order ?: state.tracks
        val start = current.indexOfFirst { it.id == from.key }
        val end = current.indexOfFirst { it.id == to.key }
        if (start >= 0 && end >= 0) order = current.toMutableList().apply { add(end, removeAt(start)) }
    })
    LaunchedEffect(reorder.isAnyItemDragging) {
        if (!reorder.isAnyItemDragging) order?.let { if (it != state.tracks) viewModel.reorder(it) }
    }
    val playlistMenu = playlistEntries(state, route, viewModel)

    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 56.dp)) {
            item(key = "header", contentType = "header") {
                Header(
                    state = state,
                    saved = route.id in savedIds,
                    active = active,
                    playing = now.playing,
                    menu = playlistMenu,
                    onPlay = { if (active) actions.toggle() else actions.playAll(state.tracks, 0, false) },
                    onShuffle = { actions.playAll(state.tracks, 0, true) },
                    onSave = viewModel::toggleSaved,
                )
            }
            when (state.status) {
                LoadStatus.Loading -> item(key = "skeleton") { RowsSkeleton(8, Modifier.padding(horizontal = PagePadding, vertical = 12.dp)) }

                LoadStatus.Error -> item(key = "error") {
                    ErrorState(
                        title = if (state.isAlbum) tr("Album indisponible", "Album unavailable") else tr("Playlist indisponible", "Playlist unavailable"),
                        message = tr("Vérifiez votre connexion.", "Check your connection."),
                        onRetry = viewModel::load,
                    )
                }

                LoadStatus.Ready -> {
                    if (!state.isAlbum && shown.isNotEmpty()) item(key = "columns", contentType = "columns") { ColumnLabels() }
                    itemsIndexed(shown, key = { _, track -> track.id }, contentType = { _, _ -> "track" }) { index, track ->
                        val play = { actions.playAll(shown, index, null) }
                        val rowModifier = Modifier.padding(horizontal = PagePadding - 10.dp)
                        when {
                            state.isAlbum -> TrackRow(track, rowModifier, number = index + 1, onPlay = play)
                            state.editable -> ReorderableItem(reorder, key = track.id) { lifted ->
                                TrackRow(
                                    track = track,
                                    modifier = rowModifier,
                                    extras = listOf(
                                        MenuEntry.Divider,
                                        MenuEntry.Action(tr("Retirer de cette playlist", "Remove from this playlist"), AmIcons.Remove, destructive = true) { viewModel.remove(track) },
                                    ),
                                    dragHandle = Modifier.draggableHandle(),
                                    lifted = lifted,
                                    onPlay = play,
                                )
                            }
                            else -> TrackRow(track, rowModifier, onPlay = play)
                        }
                    }
                    if (state.editable) {
                        item(key = "addSongs", contentType = "addSongs") {
                            AddSongsRow { actions.navigate(AddSongsRoute(route.id, state.title)) }
                        }
                    }
                    if (state.tracks.isEmpty() && state.editable) {
                        item(key = "empty", contentType = "empty") { EmptyState(AmIcons.Playlist, tr("Cette playlist est vide", "This playlist is empty")) }
                    } else if (state.tracks.isNotEmpty()) {
                        item(key = "footer", contentType = "text") {
                            AmText(summary(state), style = AmTheme.type.footnote, color = AmTheme.colors.textTertiary, modifier = Modifier.padding(horizontal = PagePadding, vertical = 18.dp))
                        }
                    }
                    if (state.otherVersions.isNotEmpty()) {
                        item(key = "othersHeader", contentType = "header") {
                            SectionHeader(tr("Autres versions", "Other versions"), Modifier.padding(horizontal = PagePadding), top = 16.dp)
                        }
                        item(key = "others", contentType = "shelf") { Shelf(state.otherVersions) }
                    }
                }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(top = TopBarHeight + 4.dp, bottom = 4.dp, end = 3.dp))
    }
}

private fun playlistEntries(state: CollectionState, route: CollectionRoute, viewModel: CollectionViewModel): (AppActions) -> List<MenuEntry> = { actions ->
    buildList {
        add(MenuEntry.Action(tr("Lire ensuite", "Play next"), AmIcons.PlayNext) { state.tracks.asReversed().forEach(actions.playNext) })
        add(MenuEntry.Action(tr("Ajouter à la file", "Add to queue"), AmIcons.QueueAdd) { state.tracks.forEach(actions.addToQueue) })
        add(MenuEntry.Action(tr("Télécharger", "Download"), AmIcons.Download) { actions.download(state.tracks) })
        if (state.editable) {
            add(MenuEntry.Divider)
            add(MenuEntry.Action(tr("Ajouter des titres", "Add songs"), AmIcons.Plus) { actions.navigate(AddSongsRoute(route.id, state.title)) })
            add(
                MenuEntry.Action(tr("Renommer…", "Rename…"), AmIcons.Edit) {
                    actions.prompt(PromptRequest(tr("Renommer la playlist", "Rename playlist"), tr("Renommer", "Rename"), initial = state.title, thumbnail = state.thumbnail, onConfirm = viewModel::rename))
                },
            )
            add(
                MenuEntry.Action(tr("Supprimer la playlist…", "Delete playlist…"), AmIcons.Trash, destructive = true) {
                    actions.prompt(
                        PromptRequest(
                            title = tr("Supprimer « ${state.title} » ?", "Delete “${state.title}”?"),
                            confirm = tr("Supprimer", "Delete"),
                            message = tr("Cette action est définitive.", "This can't be undone."),
                            destructive = true,
                        ) {
                            viewModel.delete()
                            actions.back()
                        },
                    )
                },
            )
        }
        add(MenuEntry.Divider)
        add(MenuEntry.Action(tr("Copier le lien", "Copy link"), AmIcons.Copy) { actions.copyLink(if (state.isAlbum) "https://music.youtube.com/browse/${route.id}" else "https://music.youtube.com/playlist?list=${route.id}") })
    }
}

private fun summary(state: CollectionState): String {
    val tracks = state.tracks
    val seconds = tracks.sumOf { it.durationSeconds ?: return songCount(tracks.size) }
    val minutes = (seconds + 30) / 60
    val duration = if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
    return "${songCount(tracks.size)} · $duration"
}

@Composable
private fun Header(
    state: CollectionState,
    saved: Boolean,
    active: Boolean,
    playing: Boolean,
    menu: (AppActions) -> List<MenuEntry>,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onSave: () -> Unit,
) {
    val colors = AmTheme.colors
    val actions = LocalActions.current
    val palette = rememberPlayerColors(state.thumbnail?.substringBefore(CoverSeparator), stiffness = 90f)
    val strength = if (colors.isDark) 0.55f else 0.28f
    val drift = rememberInfiniteTransition(label = "aura")
    val a by drift.animateFloat(0f, 1f, infiniteRepeatable(tween(13_000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a")
    val b by drift.animateFloat(0f, 1f, infiniteRepeatable(tween(19_000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    val ready = state.status == LoadStatus.Ready && state.tracks.isNotEmpty()
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val radius = size.width * 0.7f
                drawRect(Brush.radialGradient(listOf(palette.glow.copy(alpha = strength), palette.glow.copy(alpha = 0f)), Offset(lerp(size.width * 0.05f, size.width * 0.5f, a), lerp(0f, size.height * 0.4f, b)), radius))
                drawRect(Brush.radialGradient(listOf(palette.shade.copy(alpha = strength * 0.8f), palette.shade.copy(alpha = 0f)), Offset(lerp(size.width, size.width * 0.55f, b), lerp(size.height * 0.6f, size.height * 0.2f, a)), radius))
                drawRect(Brush.verticalGradient(listOf(colors.background.copy(alpha = 0f), colors.background), startY = size.height * 0.45f, endY = size.height))
            }
            .padding(start = PagePadding, end = PagePadding, top = TopBarHeight + 6.dp, bottom = 26.dp),
    ) {
        if (LocalCanGoBack.current) BackButton(Modifier.padding(bottom = 10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Cover(
                url = state.thumbnail,
                modifier = Modifier.size(232.dp),
                corner = 10.dp,
                requestSize = HeroCoverSize,
                elevated = true,
                glyph = if (state.isAlbum) AmIcons.Album else AmIcons.Playlist,
            )
            Column(Modifier.weight(1f).padding(start = 28.dp)) {
                AmText(
                    text = if (state.isAlbum) "ALBUM" else "PLAYLIST",
                    style = AmTheme.type.label.copy(letterSpacing = 0.1.em),
                    color = colors.textSecondary,
                )
                AmText(
                    text = state.title,
                    style = AmTheme.type.largeTitle.copy(fontSize = 34.sp, lineHeight = 40.sp),
                    maxLines = 2,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (state.subtitle.isNotBlank()) {
                    LinkText(
                        text = state.subtitle,
                        enabled = state.artistId != null,
                        style = AmTheme.type.section.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.accent,
                    ) { state.artistId?.let { actions.navigate(ArtistRoute(it, state.subtitle.substringBefore(", "), null)) } }
                }
                val meta = listOfNotNull(state.year?.toString(), if (state.status == LoadStatus.Ready) summary(state) else null).joinToString(" · ")
                if (meta.isNotBlank()) AmText(meta, style = AmTheme.type.footnote, color = colors.textSecondary, modifier = Modifier.padding(top = 6.dp))
                state.description?.let {
                    AmText(it, style = AmTheme.type.footnote, color = colors.textSecondary, maxLines = 3, modifier = Modifier.padding(top = 8.dp).width(560.dp))
                }
                Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(
                        text = if (active && playing) tr("Pause", "Pause") else tr("Écouter", "Play"),
                        icon = if (active && playing) AmIcons.Pause else AmIcons.Play,
                        onClick = onPlay,
                        filled = true,
                        enabled = ready,
                        modifier = Modifier.width(132.dp),
                    )
                    PillButton(tr("Aléatoire", "Shuffle"), onClick = onShuffle, icon = AmIcons.Shuffle, enabled = ready, modifier = Modifier.width(132.dp))
                    Spacer(Modifier.width(4.dp))
                    if (!state.editable) {
                        IconButton(
                            icon = if (saved) AmIcons.Check else AmIcons.Plus,
                            label = if (saved) tr("Retirer de la bibliothèque", "Remove from library") else tr("Ajouter à la bibliothèque", "Add to library"),
                            onClick = onSave,
                            tint = colors.accent,
                            size = 34.dp,
                            enabled = state.status == LoadStatus.Ready,
                        )
                    }
                    DownloadButton(state.tracks, enabled = ready)
                    var anchor by remember { mutableStateOf(Offset.Zero) }
                    IconButton(
                        icon = AmIcons.More,
                        label = tr("Plus d'options", "More options"),
                        onClick = { actions.showMenu(menu(actions), anchor) },
                        tint = colors.accent,
                        size = 34.dp,
                        enabled = ready || state.editable,
                        modifier = Modifier.onGloballyPositioned { anchor = it.positionInWindow() + Offset(0f, it.size.height + 6f) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ColumnLabels() {
    val colors = AmTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PagePadding)
            .drawBehind { drawLine(colors.hairline, Offset(0f, size.height), Offset(size.width, size.height), 1f) }
            .padding(start = 60.dp, end = 44.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AmText(tr("TITRE", "SONG"), style = AmTheme.type.label, color = colors.textTertiary, modifier = Modifier.weight(1.5f))
        AmText("ALBUM", style = AmTheme.type.label, color = colors.textTertiary, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(30.dp))
        AmIcon(AmIcons.Clock, tint = colors.textTertiary, size = 13.dp, modifier = Modifier.width(46.dp))
    }
}

@Composable
private fun AddSongsRow(onClick: () -> Unit) {
    val colors = AmTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    Row(
        Modifier
            .padding(horizontal = PagePadding - 10.dp)
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (hovered) colors.hover else Color.Transparent)
            .hoverable(source)
            .pressable(scale = 0.99f, label = tr("Ajouter des titres", "Add songs"), source = source, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(5.dp)).background(colors.surfaceHigh), contentAlignment = Alignment.Center) {
            AmIcon(AmIcons.Plus, tint = colors.accent, size = 18.dp)
        }
        AmText(tr("Ajouter des titres", "Add songs"), style = AmTheme.type.body, color = colors.accent, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
fun DownloadButton(tracks: List<YtTrack>, enabled: Boolean) {
    val colors = AmTheme.colors
    val actions = LocalActions.current
    val info = LocalDownloads.current
    val states = tracks.map { info.states[it.id] }
    val done = states.count { it == DownloadState.Done }
    val pending = states.count { it == DownloadState.Queued || it == DownloadState.Running }
    val complete = tracks.isNotEmpty() && done == tracks.size
    val fraction = if (tracks.isEmpty()) 0f else (done + tracks.sumOf { (info.running[it.id] ?: 0f).toDouble() }.toFloat()) / tracks.size
    val label = when {
        complete -> tr("Supprimer les téléchargements", "Remove downloads")
        pending > 0 -> tr("Téléchargement en cours", "Downloading")
        else -> tr("Télécharger", "Download")
    }
    Tooltip(label) {
        Box(
            Modifier
                .size(34.dp)
                .pressable(scale = 0.9f, label = label, enabled = enabled) {
                    when {
                        pending > 0 -> Unit
                        complete -> actions.removeDownloads(tracks.map { it.id })
                        else -> actions.download(tracks)
                    }
                }
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (pending > 0 || (done > 0 && !complete)) ProgressRing(fraction, colors.accent, Modifier.size(26.dp), stroke = 2.dp)
            AnimatedContent(
                targetState = complete,
                transitionSpec = { (fadeIn(spring(stiffness = 420f)) + scaleIn(spring(dampingRatio = 1f, stiffness = 420f), 0.7f)) togetherWith fadeOut(spring(stiffness = 520f)) },
                label = "download",
            ) { saved ->
                AmIcon(if (saved) AmIcons.Downloaded else AmIcons.Download, tint = if (enabled) colors.accent else colors.textTertiary, size = if (pending > 0) 13.dp else 19.dp)
            }
        }
    }
}
