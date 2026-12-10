package app.ammusic.data.downloads

import app.ammusic.data.AppDirs
import app.ammusic.data.library.DownloadRow
import app.ammusic.data.library.DownloadState
import app.ammusic.data.library.LibraryRepository
import app.ammusic.data.library.toRow
import app.ammusic.data.library.toTrack
import app.ammusic.data.lyrics.LyricsRepository
import app.ammusic.playback.AudioCache
import app.ammusic.playback.FetchCancelled
import app.ammusic.playback.Loudness
import app.ammusic.playback.StreamFetcher
import app.ammusic.youtube.Log
import app.ammusic.youtube.model.YtTrack
import app.ammusic.youtube.stream.AudioQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

private const val Tag = "AmDownloads"
private const val Attempts = 3

class DownloadRepository(
    library: LibraryRepository,
    private val lyrics: LyricsRepository,
    private val cache: AudioCache,
) {
    private val dao = library.dao
    private val dir = AppDirs.downloads
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val completed = ConcurrentHashMap.newKeySet<String>()
    private var worker: Job? = null

    val states: StateFlow<Map<String, Int>> = dao.downloads()
        .map { rows -> rows.associate { it.trackId to it.state } }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val tracks: Flow<List<YtTrack>> = dao.downloadedTracks().map { rows -> rows.map { it.toTrack() } }

    private val _running = MutableStateFlow<Map<String, Float>>(emptyMap())
    val running: StateFlow<Map<String, Float>> = _running.asStateFlow()

    private val _bytes = MutableStateFlow(0L)
    val bytes: StateFlow<Long> = _bytes.asStateFlow()

    init {
        dir.listFiles()?.filter { it.name.endsWith(".part") }?.forEach { it.delete() }
        scope.launch {
            completed.addAll(dao.completedDownloadIds().filter { audioFile(it) != null })
            dao.requeueDownloads()
            measure()
            start()
            completed.filterNot(lyrics::isKept).forEach { id -> dao.track(id)?.toTrack()?.let { runCatching { lyrics.keep(it) } } }
        }
    }

    fun fileFor(trackId: String): File? = audioFile(trackId)?.takeIf { trackId in completed }

    fun download(tracks: List<YtTrack>) {
        if (tracks.isEmpty()) return
        scope.launch {
            val now = System.currentTimeMillis()
            dao.insertTracksIfMissing(tracks.map { it.toRow() })
            dao.insertDownloads(tracks.mapIndexed { index, track -> DownloadRow(track.id, DownloadState.Queued, 0L, now + index) })
            tracks.filter { states.value[it.id] == DownloadState.Failed }.forEach { dao.setDownloadState(it.id, DownloadState.Queued, 0L) }
            start()
        }
    }

    fun remove(trackIds: Collection<String>) {
        if (trackIds.isEmpty()) return
        scope.launch {
            completed.removeAll(trackIds.toSet())
            lyrics.forget(trackIds)
            trackIds.forEach { id -> AudioExt.forEach { File(dir, "$id$it").delete() } }
            dao.deleteDownloads(trackIds.toList())
            measure()
        }
    }

    fun removeAll() {
        scope.launch {
            completed.clear()
            lyrics.forget(states.value.keys)
            dir.listFiles()?.forEach { it.delete() }
            dao.deleteDownloads(states.value.keys.toList())
            measure()
        }
    }

    private fun start() {
        if (worker?.isActive == true) return
        worker = scope.launch { runQueue() }
    }

    private suspend fun runQueue() {
        while (coroutineContext.isActive) {
            val next = dao.nextQueuedDownload() ?: break
            val track = dao.track(next.trackId)?.toTrack()
            if (track == null) {
                dao.deleteDownloads(listOf(next.trackId))
                continue
            }
            dao.setDownloadState(track.id, DownloadState.Running, 0L)
            _running.value = mapOf(track.id to 0f)
            val size = fetch(track) { fraction -> _running.value = mapOf(track.id to fraction) }
            _running.value = emptyMap()
            if (size != null) {
                completed += track.id
                dao.setDownloadState(track.id, DownloadState.Done, size)
                runCatching { lyrics.keep(track) }
            } else {
                dao.setDownloadState(track.id, DownloadState.Failed, 0L)
            }
            measure()
        }
    }

    private suspend fun fetch(track: YtTrack, onFraction: (Float) -> Unit): Long? {
        cache.file(track.id)?.let { cached ->
            val target = File(dir, "${track.id}.${cached.extension}")
            return runCatching {
                Files.copy(cached.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                target.length()
            }.getOrNull()
        }
        val part = File(dir, "${track.id}.part")
        repeat(Attempts) { attempt ->
            try {
                val stream = StreamFetcher.resolve(track.id, AudioQuality.High)
                Loudness.put(track.id, stream.loudnessDb)
                FileOutputStream(part).use { out ->
                    StreamFetcher.fetch(track.id, AudioQuality.High, stream, out, cancelled = { !scope.isActive }) { written, total ->
                        if (total > 0) onFraction((written.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
                val target = File(dir, "${track.id}${with(StreamFetcher) { stream.fileExtension() }}")
                Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                Log.i(Tag, "${track.id} téléchargé (${target.length() / 1024} Ko)")
                return target.length()
            } catch (e: CancellationException) {
                throw e
            } catch (e: FetchCancelled) {
                part.delete()
                return null
            } catch (e: Exception) {
                Log.w(Tag, "${track.id} : essai ${attempt + 1} raté", e)
                delay(1_500L * (attempt + 1))
            }
        }
        part.delete()
        return null
    }

    private fun measure() {
        _bytes.value = dir.listFiles()?.filter { file -> AudioExt.any { file.name.endsWith(it) } }?.sumOf { it.length() } ?: 0L
    }

    private fun audioFile(trackId: String): File? =
        AudioExt.map { File(dir, "$trackId$it") }.firstOrNull { it.isFile }
}

private val AudioExt = listOf(".webm", ".m4a")
