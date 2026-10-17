package app.ammusic.ui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ammusic.data.library.songCount
import app.ammusic.ui.LibraryKind
import app.ammusic.ui.LibraryModel
import app.ammusic.ui.components.AmIcon
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.AmTextField
import app.ammusic.ui.components.AppActions
import app.ammusic.ui.components.EmptyState
import app.ammusic.ui.components.GridPage
import app.ammusic.ui.components.ItemTile
import app.ammusic.ui.components.LocalActions
import app.ammusic.ui.components.Page
import app.ammusic.ui.components.PagePadding
import app.ammusic.ui.components.PillButton
import app.ammusic.ui.components.PromptRequest
import app.ammusic.ui.components.TrackRow
import app.ammusic.ui.components.cascade
import app.ammusic.ui.components.fullWidth
import app.ammusic.ui.components.hovered
import app.ammusic.ui.components.pressable
import app.ammusic.ui.theme.AmTheme
import app.ammusic.youtube.model.YtItem
import app.ammusic.youtube.model.YtTrack
import app.ammusic.youtube.tr
import java.text.Normalizer

private val Marks = Regex("\\p{M}+")

fun String.searchKey(): String = Marks.replace(Normalizer.normalize(this, Normalizer.Form.NFD), "").lowercase().trim()

fun storageSize(bytes: Long): String {
    val megabytes = bytes / (1024f * 1024f)
    return when {
        megabytes >= 1024f -> "%.1f".format(megabytes / 1024f) + tr(" Go", " GB")
        else -> "${megabytes.toInt()}" + tr(" Mo", " MB")
    }
}

private fun <T : YtItem> List<T>.matching(query: String): List<T> {
    val key = query.searchKey()
    if (key.isEmpty()) return this
    return filter { item ->
        item.title.searchKey().contains(key) || item.subtitle.searchKey().contains(key) || ((item as? YtTrack)?.album?.searchKey()?.contains(key) == true)
    }
}

@Composable
fun LibraryScreen(kind: String, model: LibraryModel) {
    when (kind) {
        LibraryKind.Liked -> TrackPage(
            title = tr("Titres aimés", "Liked songs"),
            tracks = model.liked.collectAsState().value,
            empty = tr("Les titres que vous aimez apparaîtront ici.", "Songs you like will show up here."),
            icon = AmIcons.Heart,
        )
        LibraryKind.History -> TrackPage(
            title = tr("Récemment écoutés", "Recently played"),
            tracks = model.history.collectAsState().value,
            empty = tr("Ce que vous écoutez apparaîtra ici.", "What you listen to will show up here."),
            icon = AmIcons.Clock,
            trailing = {
                PillButton(tr("Effacer", "Clear"), onClick = {
                    it.prompt(
                        PromptRequest(
                            title = tr("Effacer l'historique ?", "Clear history?"),
                            confirm = tr("Effacer", "Clear"),
                            message = tr("Le récap n'est pas touché.", "Your recap is kept."),
                            destructive = true,
                        ) { model.clearHistory() },
                    )
                })
            },
        )
        LibraryKind.Downloads -> {
            val bytes by model.downloadBytes.collectAsState()
            TrackPage(
                title = tr("Téléchargés", "Downloaded"),
                tracks = model.downloaded.collectAsState().value,
                empty = tr("Téléchargez un album ou une playlist pour l'écouter sans connexion.", "Download an album or playlist to listen offline."),
                icon = AmIcons.Downloaded,
                note = if (bytes > 0) tr("${storageSize(bytes)} sur ce PC", "${storageSize(bytes)} on this PC") else null,
                trailing = { actions ->
                    val tracks = model.downloaded.value
                    if (tracks.isNotEmpty()) {
                        PillButton(tr("Tout supprimer", "Remove all"), onClick = {
                            actions.prompt(
                                PromptRequest(
                                    title = tr("Supprimer les téléchargements ?", "Remove downloads?"),
                                    confirm = tr("Supprimer", "Remove"),
                                    message = tr("Les titres resteront dans votre bibliothèque.", "Songs stay in your library."),
                                    destructive = true,
                                ) { actions.removeDownloads(tracks.map { it.id }) },
                            )
                        })
                    }
                },
            )
        }
        LibraryKind.Albums -> TilePage(tr("Albums", "Albums"), model.albums.collectAsState().value, AmIcons.Album, tr("Ajoutez des albums à votre bibliothèque avec le bouton +.", "Add albums to your library with the + button."))
        LibraryKind.Artists -> TilePage(tr("Artistes", "Artists"), model.artists.collectAsState().value, AmIcons.Artist, tr("Suivez des artistes pour les retrouver ici.", "Follow artists to find them here."), minSize = 150.dp)
        LibraryKind.Playlists -> PlaylistsPage(model)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackPage(
    title: String,
    tracks: List<YtTrack>,
    empty: String,
    icon: ImageVector,
    note: String? = null,
    trailing: (@Composable (AppActions) -> Unit)? = null,
) {
    val actions = LocalActions.current
    var query by remember { mutableStateOf("") }
    val shown = remember(tracks, query) { tracks.matching(query) }
    Page(title = title) {
        item(key = "toolbar") {
            Row(Modifier.fillMaxWidth().padding(horizontal = PagePadding).padding(top = 4.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(tr("Écouter", "Play"), onClick = { actions.playAll(shown, 0, false) }, icon = AmIcons.Play, filled = true, enabled = shown.isNotEmpty(), modifier = Modifier.width(124.dp))
                PillButton(tr("Aléatoire", "Shuffle"), onClick = { actions.playAll(shown, 0, true) }, icon = AmIcons.Shuffle, enabled = shown.isNotEmpty(), modifier = Modifier.width(124.dp))
                trailing?.invoke(actions)
                Column(Modifier.weight(1f)) {
                    AmText(songCount(tracks.size) + (note?.let { " · $it" } ?: ""), style = AmTheme.type.footnote, color = AmTheme.colors.textSecondary, modifier = Modifier.padding(start = 6.dp))
                }
                AmTextField(query, { query = it }, placeholder = tr("Filtrer", "Filter"), modifier = Modifier.width(220.dp))
            }
        }
        if (tracks.isEmpty()) {
            item(key = "empty") { EmptyState(icon, tr("Rien pour l'instant", "Nothing yet"), text = empty) }
        } else if (shown.isEmpty()) {
            item(key = "none") { EmptyState(AmIcons.Search, tr("Aucun titre ne correspond", "No matching songs")) }
        }
        itemsIndexed(shown, key = { _, track -> track.id }, contentType = { _, _ -> "track" }) { index, track ->
            TrackRow(track, Modifier.padding(horizontal = PagePadding - 10.dp).cascade(index).animateItem()) { actions.playAll(shown, index, null) }
        }
    }
}

@Composable
private fun <T : YtItem> TilePage(title: String, items: List<T>, icon: ImageVector, empty: String, minSize: Dp = 168.dp) {
    var query by remember { mutableStateOf("") }
    val shown = remember(items, query) { items.matching(query) }
    GridPage(title = title, minSize = minSize, trailing = {
        if (items.isNotEmpty()) AmTextField(query, { query = it }, placeholder = tr("Filtrer", "Filter"), modifier = Modifier.width(220.dp))
    }) {
        if (items.isEmpty()) {
            fullWidth("empty") { EmptyState(icon, tr("Rien pour l'instant", "Nothing yet"), text = empty) }
        }
        itemsIndexed(shown, key = { _, item -> item.key }) { index, item -> ItemTile(item, Modifier.cascade(index)) }
    }
}

@Composable
private fun PlaylistsPage(model: LibraryModel) {
    val playlists by model.playlists.collectAsState()
    val actions = LocalActions.current
    var query by remember { mutableStateOf("") }
    val shown = remember(playlists, query) { playlists.matching(query) }
    GridPage(title = tr("Playlists", "Playlists"), trailing = {
        if (playlists.isNotEmpty()) AmTextField(query, { query = it }, placeholder = tr("Filtrer", "Filter"), modifier = Modifier.width(220.dp))
    }) {
        if (query.isBlank()) {
            item(key = "new") { NewPlaylistTile { actions.newPlaylist(emptyList()) } }
        }
        itemsIndexed(shown, key = { _, item -> item.key }) { index, item -> ItemTile(item, Modifier.cascade(index)) }
    }
}

@Composable
private fun NewPlaylistTile(onClick: () -> Unit) {
    val colors = AmTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    Column(Modifier.hoverable(source).pressable(scale = 0.97f, label = tr("Nouvelle playlist", "New playlist"), source = source, onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(if (hovered) colors.surfaceHigh else colors.surface),
            contentAlignment = Alignment.Center,
        ) {
            AmIcon(AmIcons.Plus, tint = colors.accent, size = 34.dp)
        }
        Spacer(Modifier.height(9.dp))
        AmText(tr("Nouvelle playlist", "New playlist"), style = AmTheme.type.subhead, color = colors.accent)
    }
}
