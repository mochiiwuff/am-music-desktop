package app.ammusic.ui.shell

import app.ammusic.data.library.DownloadState
import app.ammusic.ui.ArtistRoute
import app.ammusic.ui.CollectionRoute
import app.ammusic.ui.LibraryModel
import app.ammusic.ui.PlayerModel
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.AppActions
import app.ammusic.ui.components.MenuEntry
import app.ammusic.ui.components.PromptRequest
import app.ammusic.youtube.model.YtAlbum
import app.ammusic.youtube.model.YtArtist
import app.ammusic.youtube.model.YtItem
import app.ammusic.youtube.model.YtPlaylist
import app.ammusic.youtube.model.YtTrack
import app.ammusic.youtube.tr

class ItemMenus(private val player: PlayerModel, private val library: LibraryModel) {
    fun entries(item: YtItem, actions: AppActions, extras: List<MenuEntry>): List<MenuEntry> = when (item) {
        is YtTrack -> track(item, actions) + extras
        is YtAlbum -> album(item, actions)
        is YtPlaylist -> playlist(item, actions)
        is YtArtist -> artist(item, actions)
    }

    private fun track(track: YtTrack, actions: AppActions): List<MenuEntry> = buildList {
        val liked = track.id in library.likedIds.value
        val download = library.downloadStates.value[track.id]
        add(MenuEntry.Header(track.title, track.artists, track.thumbnail))
        add(MenuEntry.Divider)
        add(MenuEntry.Action(tr("Écouter", "Play"), AmIcons.Play) { actions.play(track) })
        add(MenuEntry.Action(tr("Lire ensuite", "Play next"), AmIcons.PlayNext) { actions.playNext(track) })
        add(MenuEntry.Action(tr("Ajouter à la file", "Add to queue"), AmIcons.QueueAdd) { actions.addToQueue(track) })
        add(MenuEntry.Divider)
        add(MenuEntry.Submenu(tr("Ajouter à une playlist", "Add to playlist"), AmIcons.Playlist, playlistTargets(listOf(track), actions)))
        add(MenuEntry.Action(if (liked) tr("Ne plus aimer", "Unlike") else tr("J'aime", "Like"), if (liked) AmIcons.HeartFilled else AmIcons.Heart) { library.toggleLike(track) })
        when (download) {
            DownloadState.Done -> add(MenuEntry.Action(tr("Supprimer le téléchargement", "Remove download"), AmIcons.Downloaded) { actions.removeDownloads(listOf(track.id)) })
            DownloadState.Queued, DownloadState.Running -> Unit
            else -> add(MenuEntry.Action(tr("Télécharger", "Download"), AmIcons.Download) { actions.download(listOf(track)) })
        }
        add(MenuEntry.Divider)
        add(MenuEntry.Action(tr("Lancer la radio", "Start radio"), AmIcons.Radio) { player.startRadio(track) })
        track.albumId?.let { id ->
            add(MenuEntry.Action(tr("Voir l'album", "Go to album"), AmIcons.Album) { actions.navigate(CollectionRoute(true, id, track.album.orEmpty(), track.artists, null)) })
        }
        track.artistId?.let { id ->
            add(MenuEntry.Action(tr("Voir l'artiste", "Go to artist"), AmIcons.Artist) { actions.navigate(ArtistRoute(id, track.artists.substringBefore(", "), null)) })
        }
        add(MenuEntry.Divider)
        add(MenuEntry.Action(tr("Copier le lien", "Copy link"), AmIcons.Copy) { actions.copyLink("https://music.youtube.com/watch?v=${track.id}") })
    }

    private fun album(album: YtAlbum, actions: AppActions): List<MenuEntry> = buildList {
        val saved = album.id in library.savedIds.value
        add(MenuEntry.Header(album.title, album.subtitle, album.thumbnail))
        add(MenuEntry.Divider)
        add(MenuEntry.Action(tr("Écouter", "Play"), AmIcons.Play) { actions.playItem(album) })
        add(MenuEntry.Action(tr("Lire ensuite", "Play next"), AmIcons.PlayNext) { player.queueItem(album, next = true) })
        add(MenuEntry.Action(tr("Ajouter à la file", "Add to queue"), AmIcons.QueueAdd) { player.queueItem(album, next = false) })
        add(MenuEntry.Divider)
        add(MenuEntry.Action(if (saved) tr("Retirer de la bibliothèque", "Remove from library") else tr("Ajouter à la bibliothèque", "Add to library"), if (saved) AmIcons.Check else AmIcons.Plus) { library.toggleSaved(album) })
        album.artistId?.let { id ->
            add(MenuEntry.Action(tr("Voir l'artiste", "Go to artist"), AmIcons.Artist) { actions.navigate(ArtistRoute(id, album.subtitle.substringBefore(", "), null)) })
        }
        add(MenuEntry.Divider)
        add(MenuEntry.Action(tr("Copier le lien", "Copy link"), AmIcons.Copy) { actions.copyLink("https://music.youtube.com/browse/${album.id}") })
    }

    private fun playlist(playlist: YtPlaylist, actions: AppActions): List<MenuEntry> = buildList {
        val saved = playlist.id in library.savedIds.value
        val own = library.playlists.value.firstOrNull { it.id == playlist.id }?.editable == true
        add(MenuEntry.Header(playlist.title, playlist.subtitle, playlist.thumbnail))
        add(MenuEntry.Divider)
        add(MenuEntry.Action(tr("Écouter", "Play"), AmIcons.Play) { actions.playItem(playlist) })
        add(MenuEntry.Action(tr("Lire ensuite", "Play next"), AmIcons.PlayNext) { player.queueItem(playlist, next = true) })
        add(MenuEntry.Action(tr("Ajouter à la file", "Add to queue"), AmIcons.QueueAdd) { player.queueItem(playlist, next = false) })
        add(MenuEntry.Divider)
        if (own) {
            add(
                MenuEntry.Action(tr("Renommer…", "Rename…"), AmIcons.Edit) {
                    actions.prompt(PromptRequest(tr("Renommer la playlist", "Rename playlist"), tr("Renommer", "Rename"), initial = playlist.title, thumbnail = playlist.thumbnail) { library.renamePlaylist(playlist.id, it) })
                },
            )
            add(
                MenuEntry.Action(tr("Supprimer la playlist…", "Delete playlist…"), AmIcons.Trash, destructive = true) {
                    actions.prompt(
                        PromptRequest(
                            title = tr("Supprimer « ${playlist.title} » ?", "Delete “${playlist.title}”?"),
                            confirm = tr("Supprimer", "Delete"),
                            message = tr("Cette action est définitive.", "This can't be undone."),
                            destructive = true,
                        ) { library.deletePlaylist(playlist.id) },
                    )
                },
            )
        } else {
            add(MenuEntry.Action(if (saved) tr("Retirer de la bibliothèque", "Remove from library") else tr("Ajouter à la bibliothèque", "Add to library"), if (saved) AmIcons.Check else AmIcons.Plus) { library.toggleSaved(playlist) })
        }
        if (!playlist.id.startsWith("LOCAL_")) {
            add(MenuEntry.Divider)
            add(MenuEntry.Action(tr("Copier le lien", "Copy link"), AmIcons.Copy) { actions.copyLink("https://music.youtube.com/playlist?list=${playlist.id}") })
        }
    }

    private fun artist(artist: YtArtist, actions: AppActions): List<MenuEntry> = buildList {
        val following = artist.id in library.savedIds.value
        add(MenuEntry.Header(artist.title, tr("Artiste", "Artist"), artist.thumbnail, circle = true))
        add(MenuEntry.Divider)
        add(MenuEntry.Action(tr("Ouvrir", "Open"), AmIcons.Artist) { actions.open(artist) })
        add(MenuEntry.Action(if (following) tr("Ne plus suivre", "Unfollow") else tr("Suivre", "Follow"), if (following) AmIcons.Check else AmIcons.Plus) { library.toggleSaved(artist) })
        add(MenuEntry.Divider)
        add(MenuEntry.Action(tr("Copier le lien", "Copy link"), AmIcons.Copy) { actions.copyLink("https://music.youtube.com/channel/${artist.id}") })
    }

    fun playlistTargets(tracks: List<YtTrack>, actions: AppActions): List<MenuEntry> = buildList {
        add(MenuEntry.Action(tr("Nouvelle playlist…", "New playlist…"), AmIcons.Plus) { actions.newPlaylist(tracks) })
        val targets = library.playlists.value.filter { it.editable }
        if (targets.isNotEmpty()) add(MenuEntry.Divider)
        targets.forEach { playlist ->
            add(MenuEntry.Action(playlist.title) { tracks.forEach { library.addToPlaylist(playlist.id, it) } })
        }
    }
}
