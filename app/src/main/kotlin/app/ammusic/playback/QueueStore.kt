package app.ammusic.playback

import app.ammusic.data.AppDirs
import app.ammusic.data.writeAtomically
import app.ammusic.youtube.model.YtTrack
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class StoredTrack(
    val id: String,
    val title: String,
    val artists: String,
    val album: String? = null,
    val thumbnail: String? = null,
    val durationSeconds: Int? = null,
    val artistId: String? = null,
    val albumId: String? = null,
)

@Serializable
private data class StoredQueue(
    val tracks: List<StoredTrack>,
    val index: Int,
    val positionMs: Long,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.Off,
    val original: List<String>? = null,
)

class SavedQueue(
    val tracks: List<YtTrack>,
    val index: Int,
    val positionMs: Long,
    val shuffle: Boolean,
    val repeat: RepeatMode,
    val original: List<String>?,
)

object QueueStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val file = File(AppDirs.data, "queue.json")

    fun save(queue: SavedQueue) {
        if (queue.tracks.isEmpty()) {
            file.delete()
            return
        }
        val stored = StoredQueue(
            tracks = queue.tracks.map { StoredTrack(it.id, it.title, it.artists, it.album, it.thumbnail, it.durationSeconds, it.artistId, it.albumId) },
            index = queue.index,
            positionMs = queue.positionMs,
            shuffle = queue.shuffle,
            repeat = queue.repeat,
            original = queue.original,
        )
        runCatching { file.writeAtomically(json.encodeToString(StoredQueue.serializer(), stored)) }
    }

    fun load(): SavedQueue? = runCatching {
        val stored = json.decodeFromString(StoredQueue.serializer(), file.readText())
        val tracks = stored.tracks.map { YtTrack(it.id, it.title, it.artists, it.album, it.thumbnail, it.durationSeconds, it.artistId, it.albumId) }
        if (tracks.isEmpty()) null else SavedQueue(tracks, stored.index.coerceIn(0, tracks.lastIndex), stored.positionMs, stored.shuffle, stored.repeat, stored.original)
    }.getOrNull()
}
