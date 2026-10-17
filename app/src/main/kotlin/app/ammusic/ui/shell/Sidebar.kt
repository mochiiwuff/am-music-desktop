package app.ammusic.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.ammusic.ui.components.AmIcon
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.AmTextField
import app.ammusic.ui.components.Cover
import app.ammusic.ui.components.IconButton
import app.ammusic.ui.components.ListCoverSize
import app.ammusic.ui.components.LocalAccount
import app.ammusic.ui.components.MenuEntry
import app.ammusic.ui.components.hovered
import app.ammusic.ui.components.onSecondaryClick
import app.ammusic.ui.components.pressable
import app.ammusic.ui.theme.AmMotion
import app.ammusic.ui.theme.AmTheme
import app.ammusic.youtube.model.YtPlaylist
import app.ammusic.youtube.tr
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

val SidebarWidth = 248.dp

enum class Place { Home, Explore, Search, Liked, Albums, Artists, Playlists, Downloads, History, Recap, Settings, Other }

@Composable
fun Sidebar(
    place: Place,
    currentPlaylist: String?,
    query: String,
    searchFocus: FocusRequester,
    playlists: List<YtPlaylist>,
    onQuery: (String) -> Unit,
    onSubmit: () -> Unit,
    onSearchFocus: (Boolean) -> Unit,
    onPlace: (Place) -> Unit,
    onPlaylist: (YtPlaylist) -> Unit,
    onPlaylistMenu: (YtPlaylist, Offset) -> Unit,
    onNewPlaylist: () -> Unit,
    onAccount: (Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AmTheme.colors
    val list = rememberLazyListState()
    val marks = remember { SelectionMarks() }
    val selected: Any? = when (place) {
        Place.Other -> currentPlaylist
        Place.Search, Place.Settings -> null
        else -> place
    }
    Column(
        modifier
            .width(SidebarWidth)
            .fillMaxHeight()
            .background(colors.sidebar)
            .drawBehind { drawLine(colors.hairline, Offset(size.width - 0.5f, 0f), Offset(size.width - 0.5f, size.height), 1f) },
    ) {
        AmTextField(
            value = query,
            onChange = onQuery,
            placeholder = tr("Rechercher", "Search"),
            focus = searchFocus,
            onSubmit = onSubmit,
            onFocus = onSearchFocus,
            height = 34.dp,
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 8.dp),
        )
        Box(Modifier.weight(1f).clipToBounds().onGloballyPositioned { marks.origin = it.positionInRoot() }) {
            SelectionPill(marks, selected)
            LazyColumn(state = list, modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
                item { NavItem(AmIcons.Home, tr("Accueil", "Home"), Place.Home, place, marks, onPlace) }
                item { NavItem(AmIcons.Browse, tr("Explorer", "Browse"), Place.Explore, place, marks, onPlace) }
                item { GroupLabel(tr("Bibliothèque", "Library")) }
                item { NavItem(AmIcons.Heart, tr("Titres aimés", "Liked songs"), Place.Liked, place, marks, onPlace) }
                item { NavItem(AmIcons.Album, "Albums", Place.Albums, place, marks, onPlace) }
                item { NavItem(AmIcons.Artist, tr("Artistes", "Artists"), Place.Artists, place, marks, onPlace) }
                item { NavItem(AmIcons.Download, tr("Téléchargés", "Downloaded"), Place.Downloads, place, marks, onPlace) }
                item { NavItem(AmIcons.Clock, tr("Récemment écoutés", "Recently played"), Place.History, place, marks, onPlace) }
                item { NavItem(AmIcons.Chart, tr("Récap", "Recap"), Place.Recap, place, marks, onPlace) }
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { GroupLabel(tr("Playlists", "Playlists"), padded = false) }
                        IconButton(AmIcons.Plus, label = tr("Nouvelle playlist", "New playlist"), onClick = onNewPlaylist, tint = colors.textTertiary, size = 22.dp, iconSize = 12.dp)
                    }
                }
                item { NavItem(AmIcons.Playlist, tr("Toutes les playlists", "All playlists"), Place.Playlists, place, marks, onPlace) }
                items(playlists, key = { it.id }) { playlist ->
                    PlaylistItem(playlist, selected = selected == playlist.id, marks = marks, onClick = { onPlaylist(playlist) }, onMenu = { onPlaylistMenu(playlist, it) })
                }
                item { Spacer(Modifier.height(10.dp)) }
            }
            VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp, horizontal = 1.dp))
        }
        AccountRow(place == Place.Settings, onSettings = { onPlace(Place.Settings) }, onAccount = onAccount)
    }
}

@Composable
private fun GroupLabel(text: String, padded: Boolean = true) {
    AmText(
        text = text,
        style = AmTheme.type.label.copy(fontWeight = FontWeight.SemiBold),
        color = AmTheme.colors.textTertiary,
        modifier = if (padded) Modifier.padding(start = 12.dp, top = 16.dp, bottom = 4.dp) else Modifier.padding(start = 12.dp),
    )
}

private class SelectionMarks {
    var origin by mutableStateOf(Offset.Zero)
    val bounds = mutableStateMapOf<Any, Rect>()
}

@Composable
private fun Modifier.marked(marks: SelectionMarks, key: Any): Modifier {
    DisposableEffect(key) { onDispose { marks.bounds.remove(key) } }
    return onGloballyPositioned { marks.bounds[key] = it.boundsInRoot() }
}

@Composable
private fun SelectionPill(marks: SelectionMarks, selected: Any?) {
    val target = selected?.let { marks.bounds[it] }?.translate(-marks.origin)
    val top = remember { Animatable(0f) }
    val height = remember { Animatable(0f) }
    var shownFor by remember { mutableStateOf<Any?>(null) }
    val alpha by animateFloatAsState(if (target != null) 1f else 0f, AmMotion.enter(AmMotion.Quick), label = "pill")
    LaunchedEffect(selected, target) {
        val goal = target ?: return@LaunchedEffect
        if (shownFor == null || shownFor == selected || AmMotion.reduced) {
            top.snapTo(goal.top)
            height.snapTo(goal.height)
        } else {
            launch { height.animateTo(goal.height, AmMotion.settle()) }
            top.animateTo(goal.top, AmMotion.settle())
        }
        shownFor = selected
    }
    val bounds = target ?: return
    Box(
        Modifier
            .offset { IntOffset(bounds.left.roundToInt(), top.value.roundToInt()) }
            .size(with(LocalDensity.current) { DpSize(bounds.width.toDp(), height.value.toDp()) })
            .graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(8.dp))
            .background(AmTheme.colors.selection),
    )
}

@Composable
private fun NavItem(icon: ImageVector, label: String, target: Place, place: Place, marks: SelectionMarks, onPlace: (Place) -> Unit) {
    val colors = AmTheme.colors
    val selected = place == target
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val background by animateColorAsState(if (hovered && !selected) colors.hover else Color.Transparent, AmMotion.hover(), label = "nav")
    val textColor by animateColorAsState(
        if (selected) colors.text else colors.textSecondary,
        AmMotion.hover(),
        label = "navText",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
            .marked(marks, target)
            .clip(RoundedCornerShape(8.dp))
            .background(background)
            .hoverable(source)
            .pressable(scale = 0.99f, label = label, source = source) { onPlace(target) }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AmIcon(icon, tint = colors.accent, size = 17.dp)
        AmText(
            label,
            style = AmTheme.type.subhead.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

@Composable
private fun PlaylistItem(playlist: YtPlaylist, selected: Boolean, marks: SelectionMarks, onClick: () -> Unit, onMenu: (Offset) -> Unit) {
    val colors = AmTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val background by animateColorAsState(if (hovered && !selected) colors.hover else Color.Transparent, AmMotion.hover(), label = "playlist")
    val textColor by animateColorAsState(
        if (selected) colors.text else colors.textSecondary,
        AmMotion.hover(),
        label = "playlistText",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
            .marked(marks, playlist.id)
            .clip(RoundedCornerShape(8.dp))
            .background(background)
            .hoverable(source)
            .onSecondaryClick(onMenu)
            .pressable(scale = 0.99f, label = playlist.title, source = source, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(playlist.thumbnail, Modifier.size(22.dp), corner = 4.dp, requestSize = ListCoverSize / 2, glyph = AmIcons.Playlist)
        AmText(
            playlist.title,
            style = AmTheme.type.subhead.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

@Composable
private fun AccountRow(selected: Boolean, onSettings: () -> Unit, onAccount: (Offset) -> Unit) {
    val colors = AmTheme.colors
    val account = LocalAccount.current
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val background by animateColorAsState(if (hovered) colors.hover else Color.Transparent, AmMotion.hover(), label = "account")
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawLine(colors.hairline, Offset(0f, 0f), Offset(size.width, 0f), 1f) }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        var anchor by remember { mutableStateOf(Offset.Zero) }
        Row(
            Modifier
                .weight(1f)
                .height(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(background)
                .onGloballyPositioned { anchor = it.positionInWindow() }
                .hoverable(source)
                .onSecondaryClick(onAccount)
                .pressable(scale = 0.99f, label = account?.name ?: tr("Se connecter", "Sign in"), source = source) { onAccount(anchor) }
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (account?.avatar != null) {
                Cover(account.avatar, Modifier.size(26.dp), circle = true, requestSize = 96)
            } else {
                Box(Modifier.size(26.dp).clip(CircleShape).background(colors.surfaceHigh), contentAlignment = Alignment.Center) {
                    AmIcon(AmIcons.User, tint = colors.textTertiary, size = 14.dp)
                }
            }
            Column(Modifier.padding(start = 8.dp)) {
                AmText(account?.name ?: tr("Se connecter", "Sign in"), style = AmTheme.type.subhead, maxLines = 1)
                AmText(
                    text = if (account != null) account.email ?: "YouTube Music" else tr("Synchroniser votre bibliothèque", "Sync your library"),
                    style = AmTheme.type.caption,
                    color = colors.textTertiary,
                    maxLines = 1,
                )
            }
        }
        IconButton(AmIcons.Settings, label = tr("Réglages", "Settings"), onClick = onSettings, tint = if (selected) colors.text else colors.textTertiary, active = selected, size = 28.dp, iconSize = 15.dp)
    }
}

fun accountMenu(signedIn: Boolean, onSignIn: () -> Unit, onSignOut: () -> Unit, onSettings: () -> Unit): List<MenuEntry> = buildList {
    if (signedIn) {
        add(MenuEntry.Action(tr("Réglages", "Settings"), AmIcons.Settings, onClick = onSettings))
        add(MenuEntry.Divider)
        add(MenuEntry.Action(tr("Se déconnecter", "Sign out"), AmIcons.SignOut, destructive = true, onClick = onSignOut))
    } else {
        add(MenuEntry.Action(tr("Se connecter à YouTube Music", "Sign in to YouTube Music"), AmIcons.SignIn, onClick = onSignIn))
        add(MenuEntry.Action(tr("Réglages", "Settings"), AmIcons.Settings, onClick = onSettings))
    }
}
