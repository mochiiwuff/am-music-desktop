package app.ammusic.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.ammusic.data.UserSettings
import app.ammusic.ui.components.AmIcon
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.AmTextField
import app.ammusic.ui.components.Cover
import app.ammusic.ui.components.IconButton
import app.ammusic.ui.components.ListCoverSize
import app.ammusic.ui.components.LocalAccount
import app.ammusic.ui.components.MenuEntry
import app.ammusic.ui.components.Tooltip
import app.ammusic.ui.components.hovered
import app.ammusic.ui.components.onSecondaryClick
import app.ammusic.ui.components.pressable
import app.ammusic.ui.components.rim
import app.ammusic.ui.theme.AmMotion
import app.ammusic.ui.theme.AmShape
import app.ammusic.ui.theme.AmTheme
import app.ammusic.ui.theme.ContinuousShape
import app.ammusic.youtube.model.YtPlaylist
import app.ammusic.youtube.tr
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

val SidebarWidth = 248.dp
private val RailWidth = 76.dp

enum class Place { Home, Explore, Search, Liked, Albums, Artists, Playlists, Downloads, History, Recap, Settings, Other }

private const val LibraryGroup = "library"
private const val PlaylistsGroup = "playlists"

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
    val settings by UserSettings.state.collectAsState()
    val compact = settings.sidebarCompact
    val width by animateDpAsState(if (compact) RailWidth else SidebarWidth, AmMotion.settle(), label = "sidebarWidth")
    val labels by animateFloatAsState(if (compact) 0f else 1f, if (compact) AmMotion.exit(AmMotion.Hover) else AmMotion.enter(AmMotion.Medium, delay = 80), label = "sidebarLabels")
    val list = rememberLazyListState()
    val marks = remember { SelectionMarks() }
    val scope = rememberCoroutineScope()
    val selected: Any? = when (place) {
        Place.Other -> currentPlaylist
        Place.Search, Place.Settings -> null
        else -> place
    }
    val libraryOpen = compact || LibraryGroup !in settings.collapsedGroups
    val playlistsOpen = compact || PlaylistsGroup !in settings.collapsedGroups
    val toggleGroup = { group: String -> UserSettings.update { copy(collapsedGroups = if (group in collapsedGroups) collapsedGroups - group else collapsedGroups + group) } }
    val toggleCompact = { UserSettings.update { copy(sidebarCompact = !sidebarCompact) } }
    CompositionLocalProvider(LocalRail provides Rail(compact, labels)) {
        Column(
            modifier
                .width(width)
                .fillMaxHeight()
                .padding(start = 8.dp, top = 8.dp, bottom = 8.dp)
                .clip(ContinuousShape(AmShape.panel))
                .background(colors.sidebar)
                .rim(ContinuousShape(AmShape.panel)),
        ) {
            if (compact) {
                Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(AmIcons.Sidebar, tr("Afficher la barre latérale (Ctrl+B)", "Show sidebar (Ctrl+B)"), toggleCompact, tint = colors.textSecondary, size = 34.dp, iconSize = 18.dp)
                    IconButton(
                        icon = AmIcons.Search,
                        label = tr("Rechercher (Ctrl+F)", "Search (Ctrl+F)"),
                        onClick = {
                            toggleCompact()
                            scope.launch {
                                withFrameNanos { }
                                runCatching { searchFocus.requestFocus() }
                            }
                        },
                        tint = colors.textSecondary,
                        size = 34.dp,
                        iconSize = 17.dp,
                    )
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AmTextField(
                        value = query,
                        onChange = onQuery,
                        placeholder = tr("Rechercher", "Search"),
                        focus = searchFocus,
                        onSubmit = onSubmit,
                        onFocus = onSearchFocus,
                        height = 34.dp,
                        modifier = Modifier.weight(1f).graphicsLayer { alpha = labels },
                    )
                    IconButton(AmIcons.Sidebar, tr("Masquer la barre latérale (Ctrl+B)", "Hide sidebar (Ctrl+B)"), toggleCompact, tint = colors.textTertiary, size = 32.dp, iconSize = 17.dp, modifier = Modifier.padding(start = 4.dp))
                }
            }
            Box(Modifier.weight(1f).clipToBounds().onGloballyPositioned { marks.origin = it.positionInRoot() }) {
                SelectionPill(marks, selected)
                LazyColumn(state = list, modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                    item { NavItem(AmIcons.Home, tr("Accueil", "Home"), Place.Home, place, marks, onPlace) }
                    item { NavItem(AmIcons.Browse, tr("Explorer", "Browse"), Place.Explore, place, marks, onPlace) }
                    item { GroupHeader(tr("Bibliothèque", "Library"), libraryOpen, onToggle = { toggleGroup(LibraryGroup) }) }
                    item {
                        Folding(libraryOpen) {
                            Column {
                                NavItem(AmIcons.Heart, tr("Titres aimés", "Liked songs"), Place.Liked, place, marks, onPlace)
                                NavItem(AmIcons.Album, "Albums", Place.Albums, place, marks, onPlace)
                                NavItem(AmIcons.Artist, tr("Artistes", "Artists"), Place.Artists, place, marks, onPlace)
                                NavItem(AmIcons.Download, tr("Téléchargés", "Downloaded"), Place.Downloads, place, marks, onPlace)
                                NavItem(AmIcons.Clock, tr("Récemment écoutés", "Recently played"), Place.History, place, marks, onPlace)
                                NavItem(AmIcons.Chart, tr("Récap", "Recap"), Place.Recap, place, marks, onPlace)
                            }
                        }
                    }
                    item {
                        GroupHeader(tr("Playlists", "Playlists"), playlistsOpen, onToggle = { toggleGroup(PlaylistsGroup) }) {
                            IconButton(AmIcons.Plus, label = tr("Nouvelle playlist", "New playlist"), onClick = onNewPlaylist, tint = colors.textTertiary, size = 22.dp, iconSize = 12.dp)
                        }
                    }
                    item {
                        Folding(playlistsOpen) {
                            Column {
                                NavItem(AmIcons.Playlist, tr("Toutes les playlists", "All playlists"), Place.Playlists, place, marks, onPlace)
                                playlists.forEach { playlist ->
                                    key(playlist.id) {
                                        PlaylistItem(playlist, selected = selected == playlist.id, marks = marks, onClick = { onPlaylist(playlist) }, onMenu = { onPlaylistMenu(playlist, it) })
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(10.dp)) }
                }
                VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp, horizontal = 1.dp))
            }
            AccountRow(place == Place.Settings, onSettings = { onPlace(Place.Settings) }, onAccount = onAccount)
        }
    }
}

@Immutable
private class Rail(val compact: Boolean, val labels: Float)

private val LocalRail = staticCompositionLocalOf { Rail(false, 1f) }

@Composable
private fun Folding(open: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = open,
        enter = expandVertically(AmMotion.settle(), expandFrom = Alignment.Top) + fadeIn(AmMotion.enter(AmMotion.Quick, delay = 60)),
        exit = shrinkVertically(AmMotion.settle(), shrinkTowards = Alignment.Top) + fadeOut(AmMotion.exit(AmMotion.Hover)),
    ) { content() }
}

@Composable
private fun GroupHeader(text: String, open: Boolean, onToggle: () -> Unit, trailing: @Composable () -> Unit = {}) {
    val colors = AmTheme.colors
    val rail = LocalRail.current
    if (rail.compact) {
        Box(Modifier.fillMaxWidth().height(17.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.width(20.dp).height(1.dp).background(colors.hairline))
        }
        return
    }
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val turn by animateFloatAsState(if (open) 90f else 0f, AmMotion.settle(), label = "disclosure")
    val chevron by animateFloatAsState(if (hovered || !open) 1f else 0f, AmMotion.hover(), label = "disclosureAlpha")
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp).height(24.dp).graphicsLayer { alpha = rail.labels },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(ContinuousShape(6.dp))
                .hoverable(source)
                .pressable(scale = 1f, label = text, source = source, onClick = onToggle)
                .padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AmText(text, style = AmTheme.type.label, color = colors.textTertiary, maxLines = 1)
            AmIcon(
                AmIcons.ChevronRight,
                tint = colors.textTertiary,
                size = 10.dp,
                modifier = Modifier.padding(start = 5.dp).graphicsLayer {
                    rotationZ = turn
                    alpha = chevron
                },
            )
        }
        trailing()
    }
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
            .clip(ContinuousShape(8.dp))
            .background(AmTheme.colors.selection),
    )
}

@Composable
private fun NavItem(icon: ImageVector, label: String, target: Place, place: Place, marks: SelectionMarks, onPlace: (Place) -> Unit) {
    val selected = place == target
    SidebarRow(label, selected, marks, target, onClick = { onPlace(target) }) {
        AmIcon(icon, tint = AmTheme.colors.accent, size = 17.dp)
    }
}

@Composable
private fun PlaylistItem(playlist: YtPlaylist, selected: Boolean, marks: SelectionMarks, onClick: () -> Unit, onMenu: (Offset) -> Unit) {
    SidebarRow(playlist.title, selected, marks, playlist.id, onClick = onClick, onMenu = onMenu) {
        Cover(playlist.thumbnail, Modifier.size(20.dp), corner = 4.dp, requestSize = ListCoverSize / 2, glyph = AmIcons.Playlist)
    }
}

@Composable
private fun SidebarRow(
    label: String,
    selected: Boolean,
    marks: SelectionMarks,
    key: Any,
    onClick: () -> Unit,
    onMenu: ((Offset) -> Unit)? = null,
    leading: @Composable () -> Unit,
) {
    val colors = AmTheme.colors
    val rail = LocalRail.current
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val background by animateColorAsState(if (hovered && !selected) colors.hover else Color.Transparent, AmMotion.hover(), label = "sidebarRow")
    val inset by animateDpAsState(if (rail.compact) 16.dp else 10.dp, AmMotion.settle(), label = "sidebarInset")
    Tooltip(if (rail.compact) label else null) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(32.dp)
                .marked(marks, key)
                .clip(ContinuousShape(8.dp))
                .background(background)
                .hoverable(source)
                .then(if (onMenu != null) Modifier.onSecondaryClick(onMenu) else Modifier)
                .pressable(scale = 0.99f, label = label, source = source, onClick = onClick)
                .padding(start = inset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { leading() }
            if (rail.labels > 0.01f) {
                AmText(
                    label,
                    style = AmTheme.type.subhead,
                    color = colors.text,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 9.dp, end = 8.dp).graphicsLayer { alpha = rail.labels },
                )
            }
        }
    }
}

@Composable
private fun AccountRow(selected: Boolean, onSettings: () -> Unit, onAccount: (Offset) -> Unit) {
    val colors = AmTheme.colors
    val rail = LocalRail.current
    val account = LocalAccount.current
    val source = remember { MutableInteractionSource() }
    val hovered = source.hovered()
    val background by animateColorAsState(if (hovered) colors.hover else Color.Transparent, AmMotion.hover(), label = "account")
    val name = account?.name ?: tr("Se connecter", "Sign in")
    var anchor by remember { mutableStateOf(Offset.Zero) }
    val avatar = @Composable {
        if (account?.avatar != null) {
            Cover(account.avatar, Modifier.size(26.dp), circle = true, requestSize = 96)
        } else {
            Box(Modifier.size(26.dp).clip(CircleShape).background(colors.surfaceHigh), contentAlignment = Alignment.Center) {
                AmIcon(AmIcons.User, tint = colors.textTertiary, size = 14.dp)
            }
        }
    }
    val settings = @Composable {
        IconButton(AmIcons.Settings, label = tr("Réglages", "Settings"), onClick = onSettings, tint = if (selected) colors.text else colors.textTertiary, active = selected, size = 28.dp, iconSize = 15.dp)
    }
    if (rail.compact) {
        Column(
            Modifier
                .fillMaxWidth()
                .drawBehind { drawLine(colors.hairline, Offset(14.dp.toPx(), 0f), Offset(size.width - 14.dp.toPx(), 0f), 1f) }
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            settings()
            Tooltip(name) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(background)
                        .onGloballyPositioned { anchor = it.positionInWindow() }
                        .hoverable(source)
                        .pressable(scale = 0.96f, label = name, source = source) { onAccount(anchor) },
                    contentAlignment = Alignment.Center,
                ) { avatar() }
            }
        }
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawLine(colors.hairline, Offset(12.dp.toPx(), 0f), Offset(size.width - 12.dp.toPx(), 0f), 1f) }
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .graphicsLayer { alpha = rail.labels },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .height(36.dp)
                .clip(ContinuousShape(8.dp))
                .background(background)
                .onGloballyPositioned { anchor = it.positionInWindow() }
                .hoverable(source)
                .onSecondaryClick(onAccount)
                .pressable(scale = 0.99f, label = name, source = source) { onAccount(anchor) }
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            avatar()
            Column(Modifier.padding(start = 8.dp)) {
                AmText(name, style = AmTheme.type.subhead, maxLines = 1)
                AmText(
                    text = if (account != null) account.email ?: "YouTube Music" else tr("Synchroniser votre bibliothèque", "Sync your library"),
                    style = AmTheme.type.caption,
                    color = colors.textTertiary,
                    maxLines = 1,
                )
            }
        }
        settings()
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
