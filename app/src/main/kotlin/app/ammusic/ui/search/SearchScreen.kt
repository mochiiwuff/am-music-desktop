package app.ammusic.ui.search

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.ammusic.ui.SearchModel
import app.ammusic.ui.SearchResults
import app.ammusic.ui.components.AmIcon
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.Cover
import app.ammusic.ui.components.EmptyState
import app.ammusic.ui.components.ErrorState
import app.ammusic.ui.components.IconButton
import app.ammusic.ui.components.ItemTile
import app.ammusic.ui.components.LocalActions
import app.ammusic.ui.components.Page
import app.ammusic.ui.components.PagePadding
import app.ammusic.ui.components.RowsSkeleton
import app.ammusic.ui.components.SectionHeader
import app.ammusic.ui.components.Shelf
import app.ammusic.ui.components.TileWidth
import app.ammusic.ui.components.TrackRow
import app.ammusic.ui.components.caption
import app.ammusic.ui.components.hovered
import app.ammusic.ui.components.onSecondaryClick
import app.ammusic.ui.components.pressable
import app.ammusic.ui.theme.AmMotion
import app.ammusic.ui.theme.AmTheme
import app.ammusic.ui.theme.ContinuousShape
import app.ammusic.youtube.model.YtArtist
import app.ammusic.youtube.model.YtItem
import app.ammusic.youtube.model.YtSearchFilter
import app.ammusic.youtube.model.YtTrack
import app.ammusic.youtube.tr

private val Filters get() = listOf(
    null to tr("Tout", "All"),
    YtSearchFilter.Songs to tr("Titres", "Songs"),
    YtSearchFilter.Albums to "Albums",
    YtSearchFilter.Artists to tr("Artistes", "Artists"),
    YtSearchFilter.Playlists to "Playlists",
    YtSearchFilter.Videos to tr("Clips", "Videos"),
)

private val SectionFilters get() = mapOf(
    tr("Titres", "Songs") to YtSearchFilter.Songs,
    tr("Clips", "Videos") to YtSearchFilter.Videos,
    "Albums" to YtSearchFilter.Albums,
    tr("Artistes", "Artists") to YtSearchFilter.Artists,
    tr("Playlists de la communauté", "Community playlists") to YtSearchFilter.Playlists,
    tr("Playlists YouTube", "YouTube playlists") to YtSearchFilter.Playlists,
)

@Composable
fun SearchScreen(model: SearchModel) {
    val state by model.state.collectAsState()
    val actions = LocalActions.current
    val list = rememberLazyListState()
    val atEnd by remember { derivedStateOf { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= list.layoutInfo.totalItemsCount - 4 } == true } }
    LaunchedEffect(atEnd, state.results) { if (atEnd) model.loadMore() }

    Page(state = list, title = if (state.submitted.isBlank()) tr("Rechercher", "Search") else state.submitted) {
        if (state.query.isBlank() && state.submitted.isBlank()) {
            if (state.history.isEmpty()) {
                item(key = "hint") {
                    EmptyState(AmIcons.Search, tr("Trouvez votre musique", "Find your music"), text = tr("Titres, albums, artistes, playlists. Tapez dans le champ en haut à gauche (Ctrl+F).", "Songs, albums, artists, playlists. Type in the field at the top left (Ctrl+F)."))
                }
            } else {
                item(key = "historyHeader") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = PagePadding).padding(top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        AmText(tr("Recherches récentes", "Recent searches"), style = AmTheme.type.section, modifier = Modifier.weight(1f))
                        AmText(
                            text = tr("Effacer", "Clear"),
                            style = AmTheme.type.subhead,
                            color = AmTheme.colors.accent,
                            modifier = Modifier.pressable(label = tr("Effacer l'historique", "Clear history"), onClick = model::clearHistory).padding(4.dp),
                        )
                    }
                }
                itemsIndexed(state.history, key = { _, entry -> "h:$entry" }) { _, entry ->
                    HistoryRow(entry, onClick = { model.submit(entry) }, onRemove = { model.forget(entry) })
                }
            }
            return@Page
        }
        item(key = "filters", contentType = "filters") { FilterBar(state.filter, model::onFilter) }
        when (val results = state.results) {
            SearchResults.None, SearchResults.Loading -> item(key = "loading") { RowsSkeleton(8, Modifier.padding(horizontal = PagePadding, vertical = 20.dp)) }

            SearchResults.Error -> item(key = "error") {
                ErrorState(tr("Recherche impossible", "Search failed"), tr("Vérifiez votre connexion.", "Check your connection."), { model.submit() })
            }

            is SearchResults.Content -> {
                if (results.sections.isEmpty()) {
                    item(key = "none") { EmptyState(AmIcons.Search, tr("Aucun résultat", "No results"), text = tr("Essayez d'autres mots.", "Try different words.")) }
                }
                results.sections.forEachIndexed { index, section ->
                    val filter = SectionFilters[section.title]
                    item(key = "header$index", contentType = "header") {
                        SectionHeader(section.title, Modifier.padding(horizontal = PagePadding), top = if (index == 0) 18.dp else 34.dp, onMore = filter?.let { { model.onFilter(it) } })
                    }
                    when {
                        index == 0 && section.items.size <= 4 -> item(key = "top", contentType = "top") { TopResults(section.items) }
                        section.items.all { it is YtTrack } -> {
                            val tracks = section.items.filterIsInstance<YtTrack>()
                            itemsIndexed(tracks, key = { _, track -> "$index:${track.id}" }, contentType = { _, _ -> "track" }) { position, track ->
                                TrackRow(track, Modifier.padding(horizontal = PagePadding - 10.dp)) { actions.playAll(tracks, position, null) }
                            }
                        }
                        else -> item(key = "section$index", contentType = "shelf") {
                            Shelf(section.items, tileWidth = if (section.items.all { it is YtArtist }) 160.dp else TileWidth)
                        }
                    }
                }
            }

            is SearchResults.Filtered -> {
                if (results.items.isEmpty()) {
                    item(key = "none") { EmptyState(AmIcons.Search, tr("Aucun résultat", "No results")) }
                } else if (results.items.all { it is YtTrack }) {
                    val tracks = results.items.filterIsInstance<YtTrack>()
                    itemsIndexed(tracks, key = { _, track -> track.id }, contentType = { _, _ -> "track" }) { position, track ->
                        TrackRow(track, Modifier.padding(horizontal = PagePadding - 10.dp)) { actions.playAll(tracks, position, null) }
                    }
                } else {
                    item(key = "grid", contentType = "grid") { TileGrid(results.items) }
                }
                if (results.continuation != null) item(key = "more") { RowsSkeleton(2, Modifier.padding(horizontal = PagePadding, vertical = 16.dp)) }
            }
        }
    }
}

@Composable
private fun FilterBar(selected: YtSearchFilter?, onSelect: (YtSearchFilter?) -> Unit) {
    Row(Modifier.padding(horizontal = PagePadding).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Filters.forEach { (filter, label) ->
            val active = filter == selected
            val colors = AmTheme.colors
            val source = remember { MutableInteractionSource() }
            val hovered = source.hovered()
            val background by animateColorAsState(
                when {
                    active -> colors.accent
                    hovered -> colors.selection
                    else -> colors.text.copy(alpha = 0.07f)
                },
                AmMotion.hover(),
                label = "filter",
            )
            Box(
                Modifier
                    .height(34.dp)
                    .hoverable(source)
                    .pressable(scale = 0.95f, label = label, source = source) { onSelect(filter) }
                    .clip(CircleShape)
                    .background(background)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                AmText(label, style = AmTheme.type.subhead.copy(fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal), color = if (active) colors.onAccent else colors.text)
            }
        }
    }
}

@Composable
private fun TopResults(items: List<YtItem>) {
    val actions = LocalActions.current
    val colors = AmTheme.colors
    val first = items.first()
    val rest = items.drop(1)
    Row(Modifier.fillMaxWidth().padding(horizontal = PagePadding), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        val source = remember { MutableInteractionSource() }
        val hovered = source.hovered()
        Column(
            Modifier
                .width(380.dp)
                .clip(ContinuousShape(20.dp))
                .background(if (hovered) colors.surfaceHigh else colors.surface)
                .hoverable(source)
                .onSecondaryClick { at -> actions.menu(first, at, emptyList()) }
                .pressable(scale = 0.98f, source = source) { actions.open(first) }
                .padding(20.dp),
        ) {
            Cover(first.thumbnail, Modifier.size(168.dp), corner = 16.dp, circle = first is YtArtist, elevated = true)
            AmText(first.title, style = AmTheme.type.title, maxLines = 2, modifier = Modifier.padding(top = 16.dp))
            AmText(first.caption(), style = AmTheme.type.subhead, color = colors.textSecondary, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
            if (first !is YtArtist) {
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier.size(42.dp).pressable(scale = 0.9f, label = tr("Écouter", "Play")) { actions.playItem(first) }.clip(CircleShape).background(colors.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    AmIcon(AmIcons.Play, tint = colors.onAccent, size = 18.dp, modifier = Modifier.padding(start = 2.dp))
                }
            }
        }
        if (rest.isNotEmpty()) {
            Column(Modifier.weight(1f)) {
                rest.forEach { item ->
                    if (item is YtTrack) {
                        TrackRow(item, showAlbum = false) { actions.play(item) }
                    } else {
                        Box(Modifier.width(150.dp).padding(bottom = 12.dp)) { ItemTile(item) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TileGrid(items: List<YtItem>) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = PagePadding)) {
        val columns = ((maxWidth + 20.dp) / (TileWidth + 20.dp)).toInt().coerceAtLeast(2)
        Column(verticalArrangement = Arrangement.spacedBy(26.dp)) {
            items.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    row.forEach { item -> ItemTile(item, Modifier.weight(1f)) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(entry: String, onClick: () -> Unit, onRemove: () -> Unit) {
    val colors = AmTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    Row(
        Modifier
            .padding(horizontal = PagePadding - 10.dp)
            .width(560.dp)
            .height(40.dp)
            .clip(ContinuousShape(8.dp))
            .background(if (hovered) colors.hover else Color.Transparent)
            .hoverable(source)
            .pressable(scale = 0.99f, source = source, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AmIcon(AmIcons.Clock, tint = colors.textTertiary, size = 16.dp)
        AmText(entry, style = AmTheme.type.body, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 12.dp))
        if (hovered) IconButton(AmIcons.Close, tr("Retirer", "Remove"), onRemove, tint = colors.textSecondary, size = 26.dp, iconSize = 12.dp)
    }
}
