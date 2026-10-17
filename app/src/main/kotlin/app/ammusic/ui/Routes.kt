package app.ammusic.ui

import kotlinx.serialization.Serializable

@Serializable data object HomeRoute

@Serializable data object ExploreRoute

@Serializable data object SearchRoute

@Serializable data object SettingsRoute

@Serializable data object EqualizerRoute

@Serializable data object RecapRoute

@Serializable
data class CollectionRoute(val album: Boolean, val id: String, val title: String, val subtitle: String, val thumbnail: String?)

@Serializable
data class ArtistRoute(val id: String, val name: String, val thumbnail: String?)

@Serializable
data class BrowseRoute(val browseId: String, val params: String?, val title: String, val artist: Boolean)

@Serializable
data class LibraryRoute(val kind: String)

@Serializable
data class AddSongsRoute(val playlistId: String, val title: String)

object LibraryKind {
    const val Liked = "liked"
    const val Albums = "albums"
    const val Artists = "artists"
    const val Playlists = "playlists"
    const val Downloads = "downloads"
    const val History = "history"
}
