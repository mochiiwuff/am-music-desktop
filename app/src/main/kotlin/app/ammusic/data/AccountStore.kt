package app.ammusic.data

import app.ammusic.data.library.LibraryRepository
import app.ammusic.youtube.Log
import app.ammusic.youtube.YouTubeMusic
import app.ammusic.youtube.model.YtAccount
import app.ammusic.youtube.model.YtSession
import app.ammusic.youtube.tr
import com.sun.jna.platform.win32.Crypt32Util
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class SavedAccount(
    val cookie: String,
    val visitorData: String?,
    val dataSyncId: String?,
    val name: String,
    val email: String?,
    val avatar: String?,
)

class AccountStore(private val library: LibraryRepository) {
    private val file = File(AppDirs.data, "account.bin")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _account = MutableStateFlow<YtAccount?>(null)
    val account: StateFlow<YtAccount?> = _account.asStateFlow()

    fun restore() {
        val saved = runCatching {
            val text = Crypt32Util.cryptUnprotectData(file.readBytes()).decodeToString()
            Json.decodeFromString(SavedAccount.serializer(), text)
        }.getOrNull() ?: return
        YouTubeMusic.signIn(YtSession(saved.cookie, saved.visitorData, saved.dataSyncId))
        _account.value = YtAccount(saved.name, saved.email, saved.avatar)
        scope.launch { library.sync() }
    }

    suspend fun signIn(session: YtSession) = withContext(Dispatchers.IO) {
        YouTubeMusic.signIn(session)
        val info = YouTubeMusic.account().getOrNull() ?: YtAccount(tr("Mon compte", "My account"), null, null)
        val saved = SavedAccount(session.cookie, session.visitorData, session.dataSyncId, info.name, info.email, info.avatar)
        runCatching { file.writeBytes(Crypt32Util.cryptProtectData(Json.encodeToString(SavedAccount.serializer(), saved).toByteArray())) }
            .onFailure { Log.w("AmAccount", "session non enregistrée", it) }
        _account.value = info
        scope.launch { library.sync() }
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        YouTubeMusic.signIn(null)
        file.delete()
        AppDirs.login.deleteRecursively()
        library.clearRemote()
        _account.value = null
    }
}
