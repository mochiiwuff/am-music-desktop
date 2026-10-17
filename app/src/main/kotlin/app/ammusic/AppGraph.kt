package app.ammusic

import app.ammusic.data.AccountStore
import app.ammusic.data.Backup
import app.ammusic.data.MusicRepository
import app.ammusic.data.SearchHistory
import app.ammusic.data.SkipSegments
import app.ammusic.data.downloads.DownloadRepository
import app.ammusic.data.library.LibraryRepository
import app.ammusic.data.lyrics.LyricsRepository
import app.ammusic.playback.AudioCache
import app.ammusic.playback.PlayerController
import app.ammusic.ui.LibraryModel
import app.ammusic.ui.PlayerModel
import app.ammusic.ui.SearchModel

class AppGraph {
    val music = MusicRepository()
    val library = LibraryRepository()
    val lyrics = LyricsRepository()
    val cache = AudioCache()
    val downloads = DownloadRepository(library, lyrics, cache)
    val player = PlayerController(music, library, SkipSegments(), downloads, cache)
    val account = AccountStore(library)
    val backup = Backup(library)
    val playerModel = PlayerModel(player, lyrics, library, music)
    val searchModel = SearchModel(music, SearchHistory())
    val libraryModel = LibraryModel(library, downloads, account)
}
