package app.ammusic.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import app.ammusic.data.UserSettings
import app.ammusic.playback.PlayerState
import app.ammusic.ui.PlayerModel
import app.ammusic.ui.components.AmIcon
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.AppActions
import app.ammusic.ui.components.Cover
import app.ammusic.ui.components.EmptyState
import app.ammusic.ui.components.IconButton
import app.ammusic.ui.components.LocalActions
import app.ammusic.ui.components.MenuEntry
import app.ammusic.ui.components.PromptRequest
import app.ammusic.ui.components.RowCoverSize
import app.ammusic.ui.components.SegmentedControl
import app.ammusic.ui.components.hovered
import app.ammusic.ui.components.onSecondaryClick
import app.ammusic.ui.components.pressable
import app.ammusic.ui.player.ArtworkWash
import app.ammusic.ui.player.LyricsScale
import app.ammusic.ui.player.LyricsSoft
import app.ammusic.ui.player.LyricsView
import app.ammusic.ui.player.rememberPlayerColors
import app.ammusic.ui.theme.AmMotion
import app.ammusic.ui.theme.AmTheme
import app.ammusic.youtube.model.YtTrack
import app.ammusic.youtube.tr
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

val PanelWidth = 340.dp

@Composable
fun SidePanel(panel: Panel, player: PlayerModel, modifier: Modifier = Modifier) {
    when (panel) {
        Panel.Lyrics -> LyricsPanel(player, modifier)
        Panel.Queue -> QueuePanel(player, modifier)
    }
}

@Composable
private fun LyricsPanel(player: PlayerModel, modifier: Modifier) {
    val state by player.state.collectAsState()
    val settings by UserSettings.state.collectAsState()
    val colors = rememberPlayerColors(state.track?.thumbnail)
    Box(modifier.fillMaxSize()) {
        ArtworkWash(state.track?.thumbnail, colors, moving = state.isPlaying)
        Column(Modifier.fillMaxSize().padding(top = TopBarHeight)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AmText(tr("Paroles", "Lyrics"), style = AmTheme.type.headline, color = Color.White, modifier = Modifier.weight(1f))
                IconButton(
                    icon = AmIcons.Translate,
                    label = if (settings.translateLyrics) tr("Masquer la traduction", "Hide translation") else tr("Traduire", "Translate"),
                    onClick = { UserSettings.update { copy(translateLyrics = !translateLyrics) } },
                    tint = if (settings.translateLyrics) Color.White else LyricsSoft,
                    active = settings.translateLyrics,
                )
            }
            if (state.track == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AmText(tr("Rien en lecture", "Nothing playing"), style = AmTheme.type.headline, color = LyricsSoft)
                }
            } else {
                LyricsView(player, LyricsScale.Panel, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun QueuePanel(player: PlayerModel, modifier: Modifier) {
    val colors = AmTheme.colors
    val actions = LocalActions.current
    val state by player.state.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    Column(modifier.fillMaxSize().background(colors.sidebar).padding(top = TopBarHeight)) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SegmentedControl(listOf(tr("À suivre", "Up next"), tr("Historique", "History")), tab, Modifier.weight(1f)) { tab = it }
            var anchor by remember { mutableStateOf(Offset.Zero) }
            IconButton(
                icon = AmIcons.More,
                label = tr("Plus d'options", "More options"),
                onClick = { actions.showMenu(queueMenu(player, state, actions), anchor) },
                tint = colors.textSecondary,
                modifier = Modifier.padding(start = 6.dp).onGloballyPositioned { anchor = it.positionInWindow() + Offset(-220f, it.size.height + 4f) },
            )
        }
        if (state.track == null) {
            EmptyState(AmIcons.Queue, tr("La file est vide", "The queue is empty"), text = tr("Les titres que vous écoutez apparaîtront ici.", "Songs you play will show up here."))
            return@Column
        }
        if (tab == 0) UpNext(player, state) else History(player, state)
    }
}

private fun queueMenu(player: PlayerModel, state: PlayerState, actions: AppActions): List<MenuEntry> = listOf(
    MenuEntry.Action(tr("Enregistrer en playlist", "Save as playlist"), AmIcons.Plus) {
        actions.prompt(
            PromptRequest(
                title = tr("Nouvelle playlist", "New playlist"),
                confirm = tr("Créer", "Create"),
                initial = tr("File du moment", "Current queue"),
                thumbnail = state.track?.thumbnail,
            ) { title -> player.saveQueue(title) },
        )
    },
    MenuEntry.Action(tr("Effacer la suite", "Clear up next"), AmIcons.Trash, destructive = true) { player.controller.clearUpcoming() },
)

@Composable
private fun UpNext(player: PlayerModel, state: PlayerState) {
    val colors = AmTheme.colors
    val start = state.index + 1
    var upcoming by remember { mutableStateOf(state.queue.drop(start)) }
    val list = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(list) { from, to ->
        val fromIndex = (from.index - 1).coerceAtLeast(0)
        val toIndex = (to.index - 1).coerceAtLeast(0)
        upcoming = upcoming.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
        player.controller.move(start + fromIndex, start + toIndex)
    }
    LaunchedEffect(state.queue, state.index) {
        if (!reorder.isAnyItemDragging) upcoming = state.queue.drop(start)
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 14.dp, bottom = 24.dp)) {
            item(key = "now") {
                state.track?.let { track ->
                    Column(Modifier.padding(bottom = 10.dp)) {
                        AmText(tr("En lecture", "Now playing"), style = AmTheme.type.label, color = colors.textTertiary, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
                        QueueRow(track, current = true, lifted = false, onPlay = {}, onRemove = null)
                        if (upcoming.isNotEmpty()) {
                            AmText(tr("À suivre", "Up next"), style = AmTheme.type.label, color = colors.textTertiary, modifier = Modifier.padding(start = 8.dp, top = 16.dp))
                        }
                    }
                }
            }
            itemsIndexed(upcoming, key = { _, track -> track.id }) { offset, track ->
                ReorderableItem(reorder, key = track.id) { dragging ->
                    QueueRow(
                        track = track,
                        current = false,
                        lifted = dragging,
                        onPlay = { player.controller.playAt(start + offset) },
                        onRemove = {
                            upcoming = upcoming.filterNot { it.id == track.id }
                            player.controller.remove(start + offset)
                        },
                        handle = Modifier.draggableHandle(),
                    )
                }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}

@Composable
private fun History(player: PlayerModel, state: PlayerState) {
    val colors = AmTheme.colors
    val played = state.queue.take(state.index).withIndex().reversed()
    if (played.isEmpty()) {
        EmptyState(AmIcons.Clock, tr("Rien pour l'instant", "Nothing yet"), text = tr("Les titres déjà joués dans cette file s'afficheront ici.", "Songs already played in this queue will show up here."))
        return
    }
    val list = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 14.dp, bottom = 24.dp)) {
            item { AmText(tr("Déjà écoutés", "Played"), style = AmTheme.type.label, color = colors.textTertiary, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp)) }
            itemsIndexed(played, key = { _, entry -> entry.value.id }) { _, entry ->
                QueueRow(entry.value, current = false, lifted = false, onPlay = { player.controller.playAt(entry.index) }, onRemove = null)
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}

@Composable
private fun QueueRow(
    track: YtTrack,
    current: Boolean,
    lifted: Boolean,
    onPlay: () -> Unit,
    onRemove: (() -> Unit)?,
    handle: Modifier = Modifier,
) {
    val colors = AmTheme.colors
    val actions = LocalActions.current
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val background by animateColorAsState(
        when {
            lifted -> colors.surfaceHigh
            current -> colors.selection
            hovered -> colors.hover
            else -> Color.Transparent
        },
        AmMotion.hover(),
        label = "queueRow",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val lift = if (lifted) 1.02f else 1f
                scaleX = lift
                scaleY = lift
            }
            .then(if (lifted) Modifier.shadow(12.dp, RoundedCornerShape(9.dp)) else Modifier)
            .clip(RoundedCornerShape(9.dp))
            .background(background)
            .hoverable(source)
            .onSecondaryClick { at -> actions.menu(track, at, emptyList()) }
            .pressable(scale = 0.99f, source = source, onDoubleClick = onPlay, onClick = {})
            .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).pressable(scale = 0.94f, label = tr("Écouter", "Play"), onClick = onPlay)) {
            Cover(track.thumbnail, Modifier.fillMaxSize(), corner = 5.dp, requestSize = RowCoverSize)
            if (hovered && !current) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(5.dp)).background(Color(0x8C000000)), contentAlignment = Alignment.Center) {
                    AmIcon(AmIcons.Play, tint = Color.White, size = 14.dp)
                }
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            AmText(track.title, style = AmTheme.type.subhead, color = if (current) colors.accent else colors.text, maxLines = 1)
            AmText(track.artists, style = AmTheme.type.footnote, color = colors.textSecondary, maxLines = 1)
        }
        if (onRemove != null && hovered) {
            IconButton(AmIcons.Close, tr("Retirer de la file", "Remove from queue"), onRemove, tint = colors.textSecondary, size = 26.dp, iconSize = 13.dp)
        }
        if (onRemove != null) {
            Box(handle.size(width = 22.dp, height = 32.dp), contentAlignment = Alignment.Center) {
                if (hovered || lifted) AmIcon(AmIcons.Grip, tint = colors.textTertiary, size = 16.dp)
            }
        }
    }
}
