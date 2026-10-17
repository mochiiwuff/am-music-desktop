package app.ammusic.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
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
import app.ammusic.ui.theme.AmTheme
import app.ammusic.youtube.model.YtPlaylist
import app.ammusic.youtube.tr

val SidebarWidth = 244.dp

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
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 8.dp),
        )
        Box(Modifier.weight(1f)) {
            LazyColumn(state = list, modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
                item { NavItem(AmIcons.Home, tr("Accueil", "Home"), place == Place.Home) { onPlace(Place.Home) } }
                item { NavItem(AmIcons.Browse, tr("Explorer", "Browse"), place == Place.Explore) { onPlace(Place.Explore) } }
                item { GroupLabel(tr("Bibliothèque", "Library")) }
                item { NavItem(AmIcons.Heart, tr("Titres aimés", "Liked songs"), place == Place.Liked) { onPlace(Place.Liked) } }
                item { NavItem(AmIcons.Album, "Albums", place == Place.Albums) { onPlace(Place.Albums) } }
                item { NavItem(AmIcons.Artist, tr("Artistes", "Artists"), place == Place.Artists) { onPlace(Place.Artists) } }
                item { NavItem(AmIcons.Downloaded, tr("Téléchargés", "Downloaded"), place == Place.Downloads) { onPlace(Place.Downloads) } }
                item { NavItem(AmIcons.Clock, tr("Récemment écoutés", "Recently played"), place == Place.History) { onPlace(Place.History) } }
                item { NavItem(AmIcons.Chart, tr("Récap", "Recap"), place == Place.Recap) { onPlace(Place.Recap) } }
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { GroupLabel(tr("Playlists", "Playlists"), padded = false) }
                        IconButton(AmIcons.Plus, label = tr("Nouvelle playlist", "New playlist"), onClick = onNewPlaylist, tint = colors.textSecondary, size = 24.dp, iconSize = 13.dp)
                    }
                }
                item { NavItem(AmIcons.Playlist, tr("Toutes les playlists", "All playlists"), place == Place.Playlists) { onPlace(Place.Playlists) } }
                items(playlists, key = { it.id }) { playlist ->
                    PlaylistItem(playlist, selected = currentPlaylist == playlist.id, onClick = { onPlaylist(playlist) }, onMenu = { onPlaylistMenu(playlist, it) })
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
            VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp, horizontal = 2.dp))
        }
        AccountRow(place == Place.Settings, onSettings = { onPlace(Place.Settings) }, onAccount = onAccount)
    }
}

@Composable
private fun GroupLabel(text: String, padded: Boolean = true) {
    AmText(
        text = text,
        style = AmTheme.type.label,
        color = AmTheme.colors.textTertiary,
        modifier = if (padded) Modifier.padding(start = 10.dp, top = 18.dp, bottom = 4.dp) else Modifier.padding(start = 10.dp),
    )
}

@Composable
private fun NavItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = AmTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val background by animateColorAsState(
        when {
            selected -> colors.selection
            hovered -> colors.hover
            else -> Color.Transparent
        },
        spring(stiffness = 1000f),
        label = "nav",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(background)
            .hoverable(source)
            .pressable(scale = 0.985f, label = label, source = source, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AmIcon(icon, tint = colors.accent, size = 17.dp)
        AmText(label, style = AmTheme.type.subhead, color = colors.text, maxLines = 1, modifier = Modifier.padding(start = 11.dp))
    }
}

@Composable
private fun PlaylistItem(playlist: YtPlaylist, selected: Boolean, onClick: () -> Unit, onMenu: (Offset) -> Unit) {
    val colors = AmTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val background by animateColorAsState(
        when {
            selected -> colors.selection
            hovered -> colors.hover
            else -> Color.Transparent
        },
        spring(stiffness = 1000f),
        label = "playlist",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(background)
            .hoverable(source)
            .onSecondaryClick(onMenu)
            .pressable(scale = 0.985f, label = playlist.title, source = source, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(playlist.thumbnail, Modifier.size(22.dp), corner = 4.dp, requestSize = ListCoverSize / 2, glyph = AmIcons.Playlist)
        AmText(playlist.title, style = AmTheme.type.subhead, color = colors.text, maxLines = 1, modifier = Modifier.padding(start = 10.dp))
    }
}

@Composable
private fun AccountRow(selected: Boolean, onSettings: () -> Unit, onAccount: (Offset) -> Unit) {
    val colors = AmTheme.colors
    val account = LocalAccount.current
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawLine(colors.hairline, Offset(0f, 0f), Offset(size.width, 0f), 1f) }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        var anchor by remember { mutableStateOf(Offset.Zero) }
        Row(
            Modifier
                .weight(1f)
                .height(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (hovered) colors.hover else Color.Transparent)
                .onGloballyPositioned { anchor = it.positionInWindow() }
                .hoverable(source)
                .onSecondaryClick(onAccount)
                .pressable(scale = 0.98f, label = account?.name ?: tr("Se connecter", "Sign in"), source = source) { onAccount(anchor) }
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (account?.avatar != null) {
                Cover(account.avatar, Modifier.size(28.dp), circle = true, requestSize = 96)
            } else {
                Box(Modifier.size(28.dp).clip(CircleShape).background(colors.surfaceHigh), contentAlignment = Alignment.Center) {
                    AmIcon(AmIcons.User, tint = colors.textSecondary, size = 16.dp)
                }
            }
            Column(Modifier.padding(start = 10.dp)) {
                AmText(account?.name ?: tr("Se connecter", "Sign in"), style = AmTheme.type.subhead, maxLines = 1)
                AmText(
                    text = if (account != null) account.email ?: "YouTube Music" else tr("Synchroniser votre bibliothèque", "Sync your library"),
                    style = AmTheme.type.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
        IconButton(AmIcons.Settings, label = tr("Réglages", "Settings"), onClick = onSettings, tint = if (selected) colors.accent else colors.textSecondary, active = selected)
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
