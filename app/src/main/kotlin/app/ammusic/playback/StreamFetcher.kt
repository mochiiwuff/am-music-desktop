package app.ammusic.playback

import app.ammusic.youtube.Log
import app.ammusic.youtube.YouTubeMusic
import app.ammusic.youtube.stream.AudioQuality
import app.ammusic.youtube.stream.StreamInfo
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.TimeUnit

private const val Tag = "AmPlayback"
private const val DefaultChunk = 4L * 1024 * 1024
private const val MaxAttempts = 4

class UnsupportedStreamException(message: String) : IOException(message)

class FetchCancelled : IOException("téléchargement annulé")

object StreamFetcher {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun resolve(videoId: String, quality: AudioQuality, sticky: Boolean = false): StreamInfo = runBlocking {
        var stream = YouTubeMusic.streams.resolve(videoId, quality, sticky)
        repeat(4) {
            if (stream.isPlayable()) return@runBlocking stream
            Log.i(Tag, "$videoId : format ${stream.mimeType} ignoré (${stream.source}/${stream.client})")
            YouTubeMusic.streams.reject(videoId)
            stream = YouTubeMusic.streams.resolve(videoId, AudioQuality.Auto)
        }
        if (!stream.isPlayable()) throw UnsupportedStreamException("aucun flux audio pour $videoId")
        stream
    }

    fun fetch(
        videoId: String,
        quality: AudioQuality,
        first: StreamInfo,
        out: OutputStream,
        cancelled: () -> Boolean,
        onProgress: (written: Long, total: Long) -> Unit,
    ): Long {
        var stream = first
        var total = stream.contentLength ?: -1L
        var written = 0L
        var failures = 0
        val buffer = ByteArray(64 * 1024)
        if (total > 0) onProgress(0L, total)
        while (total < 0 || written < total) {
            if (cancelled()) throw FetchCancelled()
            val chunk = if (stream.chunkBytes > 0) stream.chunkBytes else DefaultChunk
            val end = if (total > 0) minOf(written + chunk, total) - 1 else written + chunk - 1
            val request = Request.Builder().url(stream.url).apply {
                stream.headers.forEach { (name, value) -> header(name, value) }
                header("Range", "bytes=$written-$end")
            }.build()
            val response = try {
                client.newCall(request).execute()
            } catch (error: IOException) {
                if (++failures >= MaxAttempts) throw error
                Thread.sleep(800L * failures)
                continue
            }
            response.use {
                if (response.code in setOf(403, 410, 416)) {
                    if (++failures >= MaxAttempts) throw IOException("flux refusé (${response.code})")
                    Log.i(Tag, "$videoId : adresse refusée (${response.code}), nouvelle demande")
                    runBlocking { YouTubeMusic.streams.reject(videoId) }
                    stream = resolve(videoId, quality, sticky = true)
                    if (total < 0) total = stream.contentLength ?: -1L
                    return@use
                }
                if (!response.isSuccessful) {
                    if (++failures >= MaxAttempts) throw IOException("réponse ${response.code}")
                    Thread.sleep(800L * failures)
                    return@use
                }
                val input = response.body.byteStream()
                if (response.code == 200 && written > 0) input.skipNBytes(written)
                if (total < 0) {
                    total = response.header("Content-Range")?.substringAfter('/')?.toLongOrNull()
                        ?: if (response.code == 200) response.body.contentLength() else -1L
                    if (total > 0) onProgress(written, total)
                }
                var read = 0L
                while (true) {
                    if (cancelled()) throw FetchCancelled()
                    val count = input.read(buffer)
                    if (count < 0) break
                    out.write(buffer, 0, count)
                    read += count
                    written += count
                    onProgress(written, total)
                }
                if (read == 0L) {
                    if (++failures >= MaxAttempts) throw IOException("aucune donnée reçue")
                    return@use
                }
                failures = 0
                if (total < 0 && read < end - (written - read) + 1) total = written
                if (response.code == 200) total = written
            }
        }
        return written
    }

    fun StreamInfo.fileExtension(): String = if (isAac()) ".m4a" else ".webm"
}

internal fun StreamInfo.isPlayable(): Boolean = isOpus() || isAac()

internal fun StreamInfo.isOpus(): Boolean =
    mimeType?.contains("webm", ignoreCase = true) == true ||
        (mimeType.isNullOrBlank() && url.contains("mime=audio%2Fwebm", ignoreCase = true))

internal fun StreamInfo.isAac(): Boolean {
    val mime = mimeType.orEmpty()
    if (mime.contains("mp4", ignoreCase = true) || mime.contains("m4a", ignoreCase = true) || mime.contains("aac", ignoreCase = true)) {
        return true
    }
    return mime.isBlank() && (
        url.contains("mime=audio%2Fmp4", ignoreCase = true) ||
            url.contains("mime=audio%2Faac", ignoreCase = true)
        )
}
