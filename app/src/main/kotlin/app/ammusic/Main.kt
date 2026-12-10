package app.ammusic

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.ammusic.data.AppDirs
import app.ammusic.data.Prefs
import app.ammusic.data.UserSettings
import app.ammusic.platform.LogFile
import app.ammusic.platform.MediaButton
import app.ammusic.platform.MediaControls
import app.ammusic.platform.MediaInfo
import app.ammusic.platform.SingleInstance
import app.ammusic.platform.WindowStyle
import app.ammusic.ui.App
import app.ammusic.ui.AppUi
import app.ammusic.ui.handleKey
import app.ammusic.ui.theme.AmGround
import app.ammusic.youtube.Log
import app.ammusic.youtube.YouTubeMusic
import app.ammusic.youtube.isFrench
import app.ammusic.youtube.model.thumbnailAt
import app.ammusic.youtube.tr
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import okio.Path.Companion.toOkioPath
import java.awt.Dimension
import java.awt.EventQueue
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import java.util.Locale

fun main(args: Array<String>) {
    if (System.getenv("SKIKO_RENDER_API") == null) System.setProperty("skiko.renderApi", "OPENGL")
    var activate: () -> Unit = {}
    if (!SingleInstance.acquire { EventQueue.invokeLater { activate() } }) return
    LogFile.start()
    UserSettings.load()
    YouTubeMusic.init(AppDirs.data, Locale.getDefault().country.ifEmpty { "FR" }, if (isFrench) "fr" else "en")
    Log.i("AmApp", "démarrage, données dans ${AppDirs.data}")
    val graph = AppGraph()
    graph.account.restore()
    val ui = AppUi()
    val placement = Prefs("window")

    application {
        setSingletonImageLoaderFactory { context ->
            ImageLoader.Builder(context)
                .components { add(OkHttpNetworkFetcherFactory()) }
                .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.2).build() }
                .diskCache { DiskCache.Builder().directory(File(AppDirs.local, "Images").toOkioPath()).maxSizeBytes(300L * 1024 * 1024).build() }
                .crossfade(true)
                .build()
        }
        val state = rememberWindowState(
            placement = if (placement.boolean("maximized")) WindowPlacement.Maximized else WindowPlacement.Floating,
            size = DpSize((placement.float("width") ?: 1280f).dp, (placement.float("height") ?: 820f).dp),
            position = placement.float("x")?.let { x -> WindowPosition(x.dp, (placement.float("y") ?: 80f).dp) } ?: WindowPosition(Alignment.Center),
        )
        var visible by remember { mutableStateOf("--minimized" !in args) }
        val windowIcon = remember { resourcePainter("icons/am-music.png") }
        val trayIcon = remember { resourcePainter("icons/tray.png") }
        val playerState by graph.player.state.collectAsState()
        val quit = {
            placement.put("maximized", state.placement == WindowPlacement.Maximized)
            if (state.placement == WindowPlacement.Floating) {
                placement.put("width", state.size.width.value)
                placement.put("height", state.size.height.value)
                placement.put("x", state.position.x.value)
                placement.put("y", state.position.y.value)
            }
            graph.player.shutdown()
            exitApplication()
        }
        Window(
            onCloseRequest = { if (UserSettings.current.closeToTray) visible = false else quit() },
            state = state,
            visible = visible,
            title = "AM Music",
            icon = windowIcon,
            onPreviewKeyEvent = { ui.handleKey(it, graph) },
        ) {
            var systemDark by remember { mutableStateOf(WindowStyle.systemDark) }
            val settings by UserSettings.state.collectAsState()
            val dark = when (settings.theme) {
                1 -> true
                2 -> false
                else -> systemDark
            }
            val raise = {
                window.isMinimized = false
                window.isAlwaysOnTop = true
                window.toFront()
                window.requestFocus()
                window.isAlwaysOnTop = false
            }
            activate = {
                visible = true
                EventQueue.invokeLater { raise() }
            }
            LaunchedEffect(Unit) {
                window.minimumSize = Dimension(980, 640)
                if (visible) EventQueue.invokeLater { raise() }
                MediaControls.attach(window) { button ->
                    val player = graph.player
                    when (button) {
                        MediaButton.Play -> if (!player.state.value.isPlaying) player.toggle()
                        MediaButton.Pause, MediaButton.Stop -> player.pause()
                        MediaButton.Next -> player.next()
                        MediaButton.Previous -> player.previous()
                    }
                }
            }
            LaunchedEffect(playerState.track, playerState.isPlaying, playerState.hasNext) {
                val track = playerState.track
                MediaControls.update(
                    info = track?.let { MediaInfo(it.title, it.artists, it.album, it.thumbnail?.thumbnailAt(600)) },
                    playing = playerState.isPlaying,
                    hasNext = playerState.hasNext,
                    hasPrevious = playerState.hasPrevious,
                )
            }
            LaunchedEffect(dark, visible) {
                WindowStyle.apply(window, dark, if (dark) AmGround.Dark else AmGround.Light, if (dark) AmGround.DarkInk else AmGround.LightInk)
            }
            DisposableEffect(window) {
                val listener = object : WindowAdapter() {
                    override fun windowActivated(event: WindowEvent) {
                        systemDark = WindowStyle.systemDark
                    }
                }
                window.addWindowListener(listener)
                onDispose { window.removeWindowListener(listener) }
            }
            App(graph, ui, window, systemDark)
        }
        Tray(
            icon = trayIcon,
            tooltip = playerState.track?.let { "${it.title} — ${it.artists}" } ?: "AM Music",
            onAction = { activate() },
            menu = {
                Item(if (playerState.isPlaying) tr("Pause", "Pause") else tr("Lecture", "Play"), enabled = playerState.track != null, onClick = graph.player::toggle)
                Item(tr("Suivant", "Next"), enabled = playerState.hasNext, onClick = graph.player::next)
                Item(tr("Précédent", "Previous"), enabled = playerState.track != null, onClick = graph.player::previous)
                Separator()
                Item(tr("Afficher AM Music", "Show AM Music"), onClick = { activate() })
                Item(tr("Quitter", "Quit"), onClick = quit)
            },
        )
    }
}

private fun resourcePainter(path: String): Painter {
    val bytes = Thread.currentThread().contextClassLoader.getResourceAsStream(path)!!.use { it.readAllBytes() }
    return BitmapPainter(bytes.decodeToImageBitmap())
}
