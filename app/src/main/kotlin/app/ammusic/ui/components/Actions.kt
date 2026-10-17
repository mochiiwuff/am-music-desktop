package app.ammusic.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import app.ammusic.youtube.model.YtAccount
import app.ammusic.youtube.model.YtItem
import app.ammusic.youtube.model.YtTrack

@Immutable
class AppActions(
    val open: (YtItem) -> Unit,
    val play: (YtTrack) -> Unit,
    val playItem: (YtItem) -> Unit,
    val toggleLike: (YtTrack) -> Unit,
    val playAll: (tracks: List<YtTrack>, index: Int, shuffle: Boolean?) -> Unit,
    val playNext: (YtTrack) -> Unit,
    val addToQueue: (YtTrack) -> Unit,
    val toggle: () -> Unit,
    val copyLink: (String) -> Unit,
    val navigate: (Any) -> Unit,
    val back: () -> Unit,
    val menu: (item: YtItem, at: Offset?, extras: List<MenuEntry>) -> Unit,
    val showMenu: (entries: List<MenuEntry>, at: Offset) -> Unit,
    val prompt: (PromptRequest) -> Unit,
    val newPlaylist: (List<YtTrack>) -> Unit,
    val download: (List<YtTrack>) -> Unit,
    val removeDownloads: (Collection<String>) -> Unit,
    val notify: (String) -> Unit,
    val signIn: () -> Unit,
)

val LocalActions = staticCompositionLocalOf<AppActions> { error("AppActions manquant") }

@Immutable
data class NowPlaying(val id: String? = null, val playing: Boolean = false)

val LocalNowPlaying = compositionLocalOf { NowPlaying() }

val LocalAccount = compositionLocalOf<YtAccount?> { null }

val LocalLiked = compositionLocalOf { emptySet<String>() }

@Immutable
data class DownloadsInfo(val states: Map<String, Int> = emptyMap(), val running: Map<String, Float> = emptyMap())

val LocalDownloads = compositionLocalOf { DownloadsInfo() }
