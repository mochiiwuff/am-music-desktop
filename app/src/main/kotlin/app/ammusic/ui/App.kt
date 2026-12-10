package app.ammusic.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.ammusic.AppGraph
import app.ammusic.data.UserSettings
import app.ammusic.platform.MediaControls
import app.ammusic.ui.account.LoginDialog
import app.ammusic.ui.components.AmIcon
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.AppActions
import app.ammusic.ui.components.DownloadsInfo
import app.ammusic.ui.components.LocalAccount
import app.ammusic.ui.components.LocalActions
import app.ammusic.ui.components.LocalCanGoBack
import app.ammusic.ui.components.LocalDownloads
import app.ammusic.ui.components.LocalEntrance
import app.ammusic.ui.components.LocalHazeState
import app.ammusic.ui.components.LocalLiked
import app.ammusic.ui.components.LocalNowPlaying
import app.ammusic.ui.components.MenuHost
import app.ammusic.ui.components.MenuRequest
import app.ammusic.ui.components.NoticeHost
import app.ammusic.ui.components.PromptHost
import app.ammusic.ui.components.PromptRequest
import app.ammusic.ui.components.TextFocus
import app.ammusic.ui.components.glass
import app.ammusic.ui.components.hovered
import app.ammusic.ui.components.pressable
import app.ammusic.ui.components.rememberEntrance
import app.ammusic.ui.components.rim
import app.ammusic.ui.components.scrollbarStyle
import app.ammusic.ui.detail.ArtistScreen
import app.ammusic.ui.detail.ArtistViewModel
import app.ammusic.ui.detail.BrowseScreen
import app.ammusic.ui.detail.BrowseViewModel
import app.ammusic.ui.detail.CollectionScreen
import app.ammusic.ui.detail.CollectionViewModel
import app.ammusic.ui.detail.ExploreScreen
import app.ammusic.ui.detail.ExploreViewModel
import app.ammusic.ui.home.HomeScreen
import app.ammusic.ui.home.HomeViewModel
import app.ammusic.ui.library.AddSongsScreen
import app.ammusic.ui.library.AddSongsViewModel
import app.ammusic.ui.library.LibraryScreen
import app.ammusic.ui.library.RecapScreen
import app.ammusic.ui.library.RecapViewModel
import app.ammusic.ui.player.NowPlaying
import app.ammusic.ui.search.SearchScreen
import app.ammusic.ui.settings.EqualizerScreen
import app.ammusic.ui.settings.SettingsScreen
import app.ammusic.ui.settings.SettingsViewModel
import app.ammusic.ui.shell.ItemMenus
import app.ammusic.ui.shell.Panel
import app.ammusic.ui.shell.PanelWidth
import app.ammusic.ui.shell.Place
import app.ammusic.ui.shell.SidePanel
import app.ammusic.ui.shell.Sidebar
import app.ammusic.ui.shell.SidebarWidth
import app.ammusic.ui.shell.TopBar
import app.ammusic.ui.shell.TopBarHeight
import app.ammusic.ui.shell.accountMenu
import app.ammusic.ui.theme.AccentChoices
import app.ammusic.ui.theme.AmMotion
import app.ammusic.ui.theme.AmShape
import app.ammusic.ui.theme.AmTheme
import app.ammusic.ui.theme.ContinuousShape
import app.ammusic.youtube.model.YtAlbum
import app.ammusic.youtube.model.YtArtist
import app.ammusic.youtube.model.YtItem
import app.ammusic.youtube.model.YtPlaylist
import app.ammusic.youtube.model.YtTrack
import app.ammusic.youtube.tr
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import app.ammusic.ui.components.NowPlaying as NowPlayingInfo

class AppUi {
    var panel by mutableStateOf<Panel?>(null)
    var fullscreen by mutableStateOf(false)
    var menu by mutableStateOf<MenuRequest?>(null)
    var prompt by mutableStateOf<PromptRequest?>(null)
    var login by mutableStateOf(false)
    var suggesting by mutableStateOf(false)
    var suggestionBounds: Rect? = null
    var pointer = Offset.Zero
    val searchFocus = FocusRequester()
    var navigator: NavHostController? = null

    fun togglePanel(target: Panel) {
        panel = if (panel == target) null else target
    }
}

@Composable
fun App(graph: AppGraph, ui: AppUi, window: ComposeWindow?, systemDark: Boolean) {
    val settings by UserSettings.state.collectAsState()
    val dark = when (settings.theme) {
        1 -> true
        2 -> false
        else -> systemDark
    }
    AmTheme(dark, AccentChoices.getOrElse(settings.accent) { AccentChoices.first() }) {
        Shell(graph, ui, window)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Shell(graph: AppGraph, ui: AppUi, window: ComposeWindow?) {
    val colors = AmTheme.colors
    val nav = rememberNavController()
    ui.navigator = nav
    val entry by nav.currentBackStackEntryAsState()
    val place = entry?.let(::placeOf) ?: Place.Home
    val playerState by graph.playerModel.state.collectAsState()
    val liked by graph.libraryModel.likedIds.collectAsState()
    val downloadStates by graph.libraryModel.downloadStates.collectAsState()
    val downloadRunning by graph.libraryModel.downloadRunning.collectAsState()
    val account by graph.libraryModel.accountState.collectAsState()
    val playlists by graph.libraryModel.playlists.collectAsState()
    val search by graph.searchModel.state.collectAsState()
    val menus = remember(graph) { ItemMenus(graph.playerModel, graph.libraryModel) }
    val haze = remember { HazeState() }

    val actions = remember(graph, nav) {
        lateinit var self: AppActions
        self = AppActions(
            open = { item -> openItem(nav, graph, item) },
            play = graph.player::play,
            playItem = graph.playerModel::playItem,
            toggleLike = graph.libraryModel::toggleLike,
            playAll = graph.player::playAll,
            playNext = { track ->
                graph.player.playNext(track)
                graph.libraryModel.announce(tr("Lu ensuite : ${track.title}", "Playing next: ${track.title}"))
            },
            addToQueue = { track ->
                graph.player.addToQueue(track)
                graph.libraryModel.announce(tr("Ajouté à la file : ${track.title}", "Added to queue: ${track.title}"))
            },
            toggle = graph.player::toggle,
            copyLink = { link ->
                Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(link), null)
                graph.libraryModel.announce(tr("Lien copié", "Link copied"))
            },
            navigate = { route ->
                ui.fullscreen = false
                nav.navigate(route)
            },
            back = { if (nav.previousBackStackEntry != null) nav.popBackStack() },
            menu = { item, at, extras -> ui.menu = MenuRequest(menus.entries(item, self, extras), at ?: ui.pointer) },
            showMenu = { entries, at -> ui.menu = MenuRequest(entries, at) },
            prompt = { ui.prompt = it },
            newPlaylist = { tracks ->
                ui.prompt = PromptRequest(
                    title = tr("Nouvelle playlist", "New playlist"),
                    confirm = tr("Créer", "Create"),
                    initial = "",
                    placeholder = tr("Nom de la playlist", "Playlist name"),
                    thumbnail = tracks.firstOrNull()?.thumbnail,
                ) { title ->
                    if (tracks.isEmpty()) graph.libraryModel.createPlaylist(title) else graph.libraryModel.addToNewPlaylist(title, tracks)
                }
            },
            download = graph.libraryModel::download,
            removeDownloads = graph.libraryModel::removeDownloads,
            notify = graph.libraryModel::announce,
            signIn = { ui.login = true },
        )
        self
    }

    LaunchedEffect(search.query) {
        if (search.query.isNotBlank() && entry?.destination?.hasRoute<SearchRoute>() != true) nav.navigate(SearchRoute) { launchSingleTop = true }
    }

    CompositionLocalProvider(
        LocalActions provides actions,
        LocalScrollbarStyle provides scrollbarStyle(),
        LocalNowPlaying provides NowPlayingInfo(playerState.track?.id, playerState.isPlaying),
        LocalLiked provides liked,
        LocalDownloads provides DownloadsInfo(downloadStates, downloadRunning),
        LocalAccount provides account,
        LocalHazeState provides haze,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(colors.background)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.firstOrNull()?.let { ui.pointer = it.position }
                            if (event.type == PointerEventType.Press && event.button == PointerButton.Back && nav.previousBackStackEntry != null) nav.popBackStack()
                            if (event.type == PointerEventType.Press && ui.suggesting && ui.suggestionBounds?.contains(ui.pointer) != true) ui.suggesting = false
                        }
                    }
                },
        ) {
            Row(Modifier.fillMaxSize()) {
                Sidebar(
                    place = place,
                    currentPlaylist = entry?.takeIf { it.destination.hasRoute<CollectionRoute>() }?.toRoute<CollectionRoute>()?.id,
                    query = search.query,
                    searchFocus = ui.searchFocus,
                    playlists = playlists,
                    onQuery = { query ->
                        ui.suggesting = true
                        graph.searchModel.onQuery(query)
                    },
                    onSubmit = {
                        ui.suggesting = false
                        graph.searchModel.submit()
                        nav.navigate(SearchRoute) { launchSingleTop = true }
                    },
                    onSearchFocus = { ui.suggesting = it },
                    onPlace = { go(nav, it) },
                    onPlaylist = { playlist -> openItem(nav, graph, playlist) },
                    onPlaylistMenu = { playlist, at -> actions.menu(playlist, at, emptyList()) },
                    onNewPlaylist = { actions.newPlaylist(emptyList()) },
                    onAccount = { at ->
                        ui.menu = MenuRequest(
                            accountMenu(
                                signedIn = account != null,
                                onSignIn = { ui.login = true },
                                onSignOut = { go(nav, Place.Settings) },
                                onSettings = { go(nav, Place.Settings) },
                            ),
                            Offset(at.x + 8f, at.y - 8f),
                        )
                    },
                )
                Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxHeight().hazeSource(haze)) {
                            Routes(nav, graph, window)
                        }
                        val width by animateDpAsState(if (ui.panel != null) PanelWidth else 0.dp, AmMotion.settle(), label = "panel")
                        if (width > 0.dp) {
                            Box(Modifier.width(width).fillMaxHeight().clipToBounds()) {
                                Box(
                                    Modifier
                                        .wrapContentWidth(Alignment.Start, unbounded = true)
                                        .width(PanelWidth)
                                        .fillMaxHeight()
                                        .padding(top = TopBarHeight, end = 8.dp, bottom = 8.dp)
                                        .clip(ContinuousShape(AmShape.panel))
                                        .rim(ContinuousShape(AmShape.panel)),
                                ) {
                                    (ui.panel ?: Panel.Queue).let { SidePanel(it, graph.playerModel) }
                                }
                            }
                        }
                    }
                    TopBar(
                        player = graph.playerModel,
                        panel = ui.panel,
                        onPanel = ui::togglePanel,
                        onExpand = { ui.fullscreen = true },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .glass(RectangleShape, tintAlpha = 0.8f, base = colors.background, fade = HazeProgressive.verticalGradient(startIntensity = 1f, endIntensity = 0f)),
                    )
                    NoticeHost(graph.libraryModel.notices, Modifier.align(Alignment.BottomCenter))
                }
            }
            AnimatedVisibility(visible = ui.fullscreen, enter = AmMotion.playerEnter(), exit = AmMotion.playerExit()) {
                NowPlaying(graph.playerModel, onClose = { ui.fullscreen = false })
            }
            Suggestions(
                visible = ui.suggesting && search.query.isNotBlank() && search.suggestions.isNotEmpty(),
                suggestions = search.suggestions,
                onBounds = { ui.suggestionBounds = it },
                onPick = { query ->
                    ui.suggesting = false
                    graph.searchModel.submit(query)
                    nav.navigate(SearchRoute) { launchSingleTop = true }
                },
            )
            MenuHost(ui.menu) { ui.menu = null }
            PromptHost(ui.prompt) { ui.prompt = null }
            if (ui.login) {
                LoginDialog(graph.account) { signedIn ->
                    ui.login = false
                    if (signedIn) graph.libraryModel.announce(tr("Connecté à YouTube Music", "Signed in to YouTube Music"))
                }
            }
        }
    }
}

private fun NavBackStackEntry.isTopLevel(): Boolean = destination.let {
    it.hasRoute<HomeRoute>() || it.hasRoute<ExploreRoute>() || it.hasRoute<SearchRoute>() ||
        it.hasRoute<LibraryRoute>() || it.hasRoute<RecapRoute>() || it.hasRoute<SettingsRoute>()
}

private inline fun <reified T : Any> NavGraphBuilder.screen(noinline content: @Composable (NavBackStackEntry) -> Unit) {
    composable<T> { entry ->
        CompositionLocalProvider(LocalEntrance provides rememberEntrance(), LocalCanGoBack provides !entry.isTopLevel()) { content(entry) }
    }
}

@Composable
private fun Routes(nav: NavHostController, graph: AppGraph, window: ComposeWindow?) {
    val density = LocalDensity.current
    NavHost(
        navController = nav,
        startDestination = HomeRoute,
        enterTransition = { AmMotion.screenEnter(density, deeper = if (targetState.isTopLevel()) null else true) },
        exitTransition = { AmMotion.screenExit() },
        popEnterTransition = { AmMotion.screenEnter(density, deeper = if (initialState.isTopLevel()) null else false) },
        popExitTransition = { AmMotion.screenExit() },
    ) {
        screen<HomeRoute> { HomeScreen(viewModel { HomeViewModel(graph.music, graph.account) }) }
        screen<ExploreRoute> { ExploreScreen(viewModel { ExploreViewModel(graph.music) }) }
        screen<SearchRoute> { SearchScreen(graph.searchModel) }
        screen<CollectionRoute> { entry ->
            val route = entry.toRoute<CollectionRoute>()
            CollectionScreen(viewModel { CollectionViewModel(route, graph.music, graph.library) })
        }
        screen<ArtistRoute> { entry ->
            val route = entry.toRoute<ArtistRoute>()
            ArtistScreen(viewModel { ArtistViewModel(route, graph.music, graph.library) })
        }
        screen<BrowseRoute> { entry ->
            val route = entry.toRoute<BrowseRoute>()
            BrowseScreen(viewModel { BrowseViewModel(route, graph.music) })
        }
        screen<LibraryRoute> { entry -> LibraryScreen(entry.toRoute<LibraryRoute>().kind, graph.libraryModel) }
        screen<RecapRoute> { RecapScreen(viewModel { RecapViewModel(graph.library) }) }
        screen<AddSongsRoute> { entry ->
            val route = entry.toRoute<AddSongsRoute>()
            AddSongsScreen(viewModel { AddSongsViewModel(route, graph.library, graph.music) })
        }
        screen<SettingsRoute> {
            SettingsScreen(viewModel { SettingsViewModel(graph.player, graph.library, graph.downloads, graph.cache, graph.backup, graph.account) }, window)
        }
        screen<EqualizerRoute> { EqualizerScreen() }
    }
}

@Composable
private fun Suggestions(visible: Boolean, suggestions: List<String>, onBounds: (Rect) -> Unit, onPick: (String) -> Unit) {
    val colors = AmTheme.colors
    AnimatedVisibility(
        visible = visible,
        enter = AmMotion.overlayEnter(),
        exit = AmMotion.overlayExit(),
        modifier = Modifier.offset(x = 18.dp, y = 56.dp),
    ) {
        Column(
            Modifier
                .width(SidebarWidth - 60.dp)
                .onGloballyPositioned { onBounds(it.boundsInWindow()) }
                .shadow(24.dp, ContinuousShape(12.dp), ambientColor = Color(0x59000000), spotColor = Color(0x73000000))
                .clip(ContinuousShape(12.dp))
                .background(colors.surfaceHigh)
                .border(0.5.dp, colors.hairline, ContinuousShape(12.dp))
                .padding(5.dp),
        ) {
            suggestions.take(8).forEach { suggestion ->
                val source = remember(suggestion) { MutableInteractionSource() }
                val hovered = source.hovered()
                val background by animateColorAsState(if (hovered) colors.hover else Color.Transparent, AmMotion.hover(), label = "suggestion")
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .clip(ContinuousShape(7.dp))
                        .background(background)
                        .pressable(scale = 1f, source = source) { onPick(suggestion) }
                        .padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AmIcon(AmIcons.Search, tint = colors.textTertiary, size = 14.dp)
                    AmText(suggestion, style = AmTheme.type.subhead, maxLines = 1, modifier = Modifier.padding(start = 9.dp))
                }
            }
        }
    }
}

private fun openItem(nav: NavHostController, graph: AppGraph, item: YtItem) {
    when (item) {
        is YtTrack -> graph.player.play(item)
        is YtAlbum -> nav.navigate(CollectionRoute(true, item.id, item.title, item.subtitle, item.thumbnail))
        is YtPlaylist -> nav.navigate(CollectionRoute(false, item.id, item.title, item.subtitle, item.thumbnail))
        is YtArtist -> nav.navigate(ArtistRoute(item.id, item.title, item.thumbnail))
    }
}

private fun go(nav: NavHostController, place: Place) {
    val route: Any = when (place) {
        Place.Home -> HomeRoute
        Place.Explore -> ExploreRoute
        Place.Search -> SearchRoute
        Place.Liked -> LibraryRoute(LibraryKind.Liked)
        Place.Albums -> LibraryRoute(LibraryKind.Albums)
        Place.Artists -> LibraryRoute(LibraryKind.Artists)
        Place.Playlists -> LibraryRoute(LibraryKind.Playlists)
        Place.Downloads -> LibraryRoute(LibraryKind.Downloads)
        Place.History -> LibraryRoute(LibraryKind.History)
        Place.Recap -> RecapRoute
        Place.Settings -> SettingsRoute
        Place.Other -> return
    }
    nav.navigate(route) {
        popUpTo<HomeRoute>()
        launchSingleTop = true
    }
}

private fun placeOf(entry: NavBackStackEntry): Place {
    val destination = entry.destination
    return when {
        destination.hasRoute<HomeRoute>() -> Place.Home
        destination.hasRoute<ExploreRoute>() -> Place.Explore
        destination.hasRoute<SearchRoute>() -> Place.Search
        destination.hasRoute<RecapRoute>() -> Place.Recap
        destination.hasRoute<SettingsRoute>() -> Place.Settings
        destination.hasRoute<LibraryRoute>() -> when (entry.toRoute<LibraryRoute>().kind) {
            LibraryKind.Liked -> Place.Liked
            LibraryKind.Albums -> Place.Albums
            LibraryKind.Artists -> Place.Artists
            LibraryKind.Playlists -> Place.Playlists
            LibraryKind.Downloads -> Place.Downloads
            else -> Place.History
        }
        else -> Place.Other
    }
}

fun AppUi.handleKey(event: KeyEvent, graph: AppGraph): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val player = graph.player
    return when {
        event.key == Key.Escape -> when {
            menu != null -> {
                menu = null
                true
            }
            suggesting -> {
                suggesting = false
                true
            }
            fullscreen -> {
                fullscreen = false
                true
            }
            else -> false
        }
        event.isCtrlPressed && event.key == Key.L -> {
            togglePanel(Panel.Lyrics)
            true
        }
        event.isCtrlPressed && event.key == Key.U -> {
            togglePanel(Panel.Queue)
            true
        }
        event.isCtrlPressed && event.isShiftPressed && event.key == Key.F -> {
            fullscreen = !fullscreen
            true
        }
        event.isCtrlPressed && event.key == Key.F -> {
            if (UserSettings.current.sidebarCompact) UserSettings.update { copy(sidebarCompact = false) }
            runCatching { searchFocus.requestFocus() }
            true
        }
        event.isCtrlPressed && event.key == Key.B -> {
            UserSettings.update { copy(sidebarCompact = !sidebarCompact) }
            true
        }
        event.key == Key.F11 -> {
            fullscreen = !fullscreen
            true
        }
        event.key == Key.MediaPlayPause && !MediaControls.active -> {
            player.toggle()
            true
        }
        event.key == Key.MediaNext && !MediaControls.active -> {
            player.next()
            true
        }
        event.key == Key.MediaPrevious && !MediaControls.active -> {
            player.previous()
            true
        }
        TextFocus.active || prompt != null -> false
        event.key == Key.Spacebar -> {
            player.toggle()
            true
        }
        event.isCtrlPressed && event.key == Key.DirectionRight -> {
            player.next()
            true
        }
        event.isCtrlPressed && event.key == Key.DirectionLeft -> {
            player.previous()
            true
        }
        event.isCtrlPressed && event.key == Key.DirectionUp -> {
            player.volume = player.volume + 0.06f
            true
        }
        event.isCtrlPressed && event.key == Key.DirectionDown -> {
            player.volume = player.volume - 0.06f
            true
        }
        event.isShiftPressed && event.key == Key.DirectionRight -> {
            player.seekTo(player.positionMs + 10_000)
            true
        }
        event.isShiftPressed && event.key == Key.DirectionLeft -> {
            player.seekTo(player.positionMs - 10_000)
            true
        }
        event.isAltPressed && event.key == Key.DirectionLeft -> {
            navigator?.let { if (it.previousBackStackEntry != null) it.popBackStack() }
            true
        }
        event.isCtrlPressed && event.key == Key.Comma -> {
            navigator?.navigate(SettingsRoute) { launchSingleTop = true }
            true
        }
        else -> false
    }
}
