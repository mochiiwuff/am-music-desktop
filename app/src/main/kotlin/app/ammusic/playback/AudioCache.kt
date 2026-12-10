package app.ammusic.playback

import app.ammusic.audio.FileInput
import app.ammusic.audio.GrowingInput
import app.ammusic.audio.MediaInput
import app.ammusic.data.AppDirs
import app.ammusic.data.UserSettings
import app.ammusic.youtube.Log
import app.ammusic.youtube.stream.StreamInfo
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

private const val Tag = "AmPlayback"
private val AudioExt = listOf(".webm", ".m4a")

class AudioCache(private val dir: File = AppDirs.cache) {
    init {
        dir.listFiles()?.filter { it.name.endsWith(".part") }?.forEach { it.delete() }
    }

    val bytes: Long get() = files().sumOf { it.length() }

    fun file(videoId: String): File? = AudioExt.map { File(dir, "$videoId$it") }.firstOrNull { it.isFile }

    fun open(videoId: String, onStream: (StreamInfo) -> Unit): MediaInput {
        file(videoId)?.let { cached ->
            cached.setLastModified(System.currentTimeMillis())
            return FileInput(cached)
        }
        val quality = UserSettings.current.quality
        val stream = StreamFetcher.resolve(videoId, quality)
        Log.i(Tag, "flux $videoId via ${stream.source}/${stream.client} (${stream.mimeType})")
        onStream(stream)
        val part = File(dir, "$videoId.${UUID.randomUUID().toString().take(8)}.part")
        val finished = AtomicBoolean(false)
        val input = GrowingInput(part) { last -> if (finished.get() && last.name.endsWith(".part")) last.delete() }
        input.expect(stream.contentLength ?: -1L)
        val extension = with(StreamFetcher) { stream.fileExtension() }
        thread(name = "fetch-$videoId", isDaemon = true) {
            try {
                FileOutputStream(part).use { out ->
                    StreamFetcher.fetch(videoId, quality, stream, out, cancelled = { input.isClosed }) { written, _ -> input.advance(written) }
                }
                finished.set(true)
                input.finish(moveTo = File(dir, "$videoId$extension"))
                if (input.isClosed) part.delete()
                trim()
            } catch (error: FetchCancelled) {
                part.delete()
            } catch (error: Exception) {
                Log.w(Tag, "téléchargement de $videoId interrompu", error)
                input.fail(error)
                if (input.isClosed) part.delete()
                finished.set(true)
            }
        }
        return input
    }

    fun clear(keep: String? = null) {
        files().filterNot { keep != null && it.name.startsWith(keep) }.forEach { it.delete() }
    }

    fun trim() {
        val limit = UserSettings.current.cacheMb * 1024L * 1024L
        var size = bytes
        if (size <= limit) return
        for (file in files().sortedBy { it.lastModified() }) {
            val length = file.length()
            if (file.delete()) size -= length
            if (size <= limit) break
        }
    }

    private fun files(): List<File> = dir.listFiles()?.filter { file -> AudioExt.any { file.name.endsWith(it) } }.orEmpty()
}
