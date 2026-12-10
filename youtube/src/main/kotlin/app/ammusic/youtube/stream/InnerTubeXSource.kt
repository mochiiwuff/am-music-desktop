package app.ammusic.youtube.stream

import app.ammusic.youtube.Log
import com.metrolist.innertube.YouTube
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.ExtractedStream
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.YtConfigParser
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.extraction.generateClientPlaybackNonce
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.ExperimentalTime
import com.metrolist.innertubex.extraction.AudioQuality as XAudioQuality

private const val TAG = "InnerTubeXSource"
private const val CLIENT_FAILURE_TTL_MS = 5 * 60 * 1000L
private const val DEFAULT_TTL_MS = 5 * 60 * 1000L
private const val PLAYER_CONFIG_URL =
    "https://raw.githubusercontent.com/ZemerTeam/zemer-cipher/master/library/src/main/assets/player_configs.json"

private val OpusFallbacks = listOf(
    "TVHTML5_SIMPLY",
    "WEB_EMBEDDED_PLAYER",
    "ANDROID_VR_NO_AUTH",
)

class InnerTubeXSource(private val configFile: File) : StreamSource {
    override val name = "innertubex"

    private val bundleMutex = Mutex()
    private val failures = ConcurrentHashMap<String, FailedClients>()

    @Volatile
    private var currentBundle: ExtractionBundle? = null

    @OptIn(ExperimentalTime::class)
    override suspend fun resolve(videoId: String, quality: AudioQuality): StreamInfo {
        val excluded = failedClients(videoId).toMutableSet()
        extractPreferred(videoId, excluded, opusOnly = true)?.let { return it }
        if (excluded.isNotEmpty()) {
            Log.i(TAG, "$videoId : clients épuisés (${excluded.joinToString()}), nouvel essai")
            failures.remove(videoId)
            extractPreferred(videoId, mutableSetOf(), opusOnly = true)?.let { return it }
        }
        Log.i(TAG, "$videoId : aucun Opus, essai AAC")
        failures.remove(videoId)
        extractPreferred(videoId, mutableSetOf(), opusOnly = false)?.let { return it }
        error("innertubex n'a renvoyé aucun flux audio pour $videoId")
    }

    override suspend fun onRejected(videoId: String, stream: StreamInfo) {
        failures.compute(videoId) { _, old -> FailedClients(old?.names.orEmpty() + stream.client, System.currentTimeMillis()) }
        if (bundle().cipherService.refreshAfterStreamRejection()) failures.clear()
    }

    override fun forget(videoId: String) {
        failures.remove(videoId)
    }

    @OptIn(ExperimentalTime::class)
    private suspend fun extractPreferred(videoId: String, excluded: MutableSet<String>, opusOnly: Boolean): StreamInfo? {
        var lastError: Exception? = null
        val overrides = listOf<String?>(null) + OpusFallbacks
        for (overrideId in overrides) {
            try {
                val stream = extract(videoId, excluded, overrideId) ?: continue
                val info = toInfo(stream)
                if (info.isWebm()) return info
                if (!opusOnly && info.isMp4()) {
                    Log.i(TAG, "$videoId : AAC via ${info.client}")
                    return info
                }
                Log.i(TAG, "$videoId : ${info.mimeType} via ${info.client}, on cherche Opus")
                if (info.client.isNotBlank()) excluded += info.client
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (e.message?.contains("No playable stream", ignoreCase = true) == true && excluded.isNotEmpty()) {
                    break
                }
            }
        }
        if (lastError != null) Log.w(TAG, "$videoId : extraction impossible", lastError)
        return null
    }

    @OptIn(ExperimentalTime::class)
    private suspend fun extract(
        videoId: String,
        excluded: Set<String>,
        overrideId: String?,
    ): ExtractedStream? {
        val base = ContentHints().withStreamCapabilities(allowHls = false, allowSabr = false, allowBoundedRange = true)
        val hints = if (overrideId == null) base else base.copy(playbackClientOverrideId = overrideId)
        val stream = bundle().extractor.extract(
            videoId = videoId,
            hints = hints,
            excludedClients = excluded,
            audioQuality = XAudioQuality.AUTO,
            clientPlaybackNonce = generateClientPlaybackNonce(),
        ) ?: return null
        check(stream.sabrBootstrap == null) { "Flux SABR non pris en charge" }
        return stream
    }

    @OptIn(ExperimentalTime::class)
    private fun toInfo(stream: ExtractedStream): StreamInfo {
        val chunked = stream.requireBoundedRange || stream.useRangeChunks
        return StreamInfo(
            url = stream.audioUrl,
            headers = stream.headers,
            expiresAtMs = stream.expiresAt?.toEpochMilliseconds() ?: (System.currentTimeMillis() + DEFAULT_TTL_MS),
            source = name,
            client = stream.clientName,
            chunkBytes = if (chunked) stream.rangeChunkSizeBytes else 0L,
            loudnessDb = stream.loudnessDb,
            contentLength = stream.contentLengthBytes,
            mimeType = stream.mimeType,
        )
    }

    private fun StreamInfo.isWebm(): Boolean =
        mimeType?.contains("webm", ignoreCase = true) == true ||
            (mimeType.isNullOrBlank() && url.contains("mime=audio%2Fwebm", ignoreCase = true))

    private fun StreamInfo.isMp4(): Boolean {
        val mime = mimeType.orEmpty()
        if (mime.contains("mp4", ignoreCase = true) || mime.contains("m4a", ignoreCase = true) || mime.contains("aac", ignoreCase = true)) {
            return true
        }
        return mime.isBlank() && (
            url.contains("mime=audio%2Fmp4", ignoreCase = true) ||
                url.contains("mime=audio%2Faac", ignoreCase = true)
            )
    }

    private fun failedClients(videoId: String): Set<String> {
        val failed = failures[videoId] ?: return emptySet()
        if (System.currentTimeMillis() - failed.atMs !in 0 until CLIENT_FAILURE_TTL_MS) {
            failures.remove(videoId, failed)
            return emptySet()
        }
        return failed.names
    }

    private suspend fun bundle(): ExtractionBundle {
        val transport = YouTube.extractionTransport()
        currentBundle?.takeIf { it.generation == transport.generation }?.let { return it }
        return bundleMutex.withLock {
            val latest = YouTube.extractionTransport()
            currentBundle?.takeIf { it.generation == latest.generation }?.let { return@withLock it }
            try {
                currentBundle?.cipherService?.dispose()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Fermeture de l'ancien déchiffreur impossible", e)
            }
            val remoteStore = RemotePlayerConfigStore(latest.httpClient, configRepository, logger)
            val cipherService = YouTubeCipherService(latest.httpClient, remoteStore, logger)
            val extractor = InnerTubeExtractor(
                configParser = YtConfigParserImpl(latest.httpClient, latest.innerTube, remoteStore, logger).withEmbeddedFallback(),
                cipherService = cipherService,
                innerTube = latest.innerTube,
                logger = logger,
            )
            ExtractionBundle(latest.generation, cipherService, extractor).also { currentBundle = it }
        }
    }

    private val configRepository: PlayerConfigRepository by lazy { FileConfigRepository(configFile) }

    private val logger = InnerTubeLogger { event ->
        if (event.level == InnerTubeLogLevel.WARN || event.level == InnerTubeLogLevel.ERROR) {
            Log.w(event.tag, event.message + event.details.entries.joinToString(prefix = " [", postfix = "]") { "${it.key}=${it.value}" })
        }
    }

    private fun YtConfigParser.withEmbeddedFallback(): YtConfigParser = object : YtConfigParser by this {
        override suspend fun fetchConfig(videoId: String, useLoginCookies: Boolean) =
            try {
                this@withEmbeddedFallback.fetchConfig(videoId, useLoginCookies)
            } catch (_: IllegalStateException) {
                this@withEmbeddedFallback.fetchEmbeddedConfig(videoId, useLoginCookies = false)
            }
    }

    private class ExtractionBundle(val generation: Long, val cipherService: YouTubeCipherService, val extractor: InnerTubeExtractor)

    private class FailedClients(val names: Set<String>, val atMs: Long)
}

private class FileConfigRepository(private val file: File) : PlayerConfigRepository {
    private val values = Properties().apply {
        runCatching { file.inputStream().use(::load) }
    }

    override val enabled = true
    override val sourceUrl = PLAYER_CONFIG_URL
    override val defaultSourceUrl = PLAYER_CONFIG_URL

    override var cachedJson: String
        get() = values.getProperty("json", "")
        set(value) = put("json", value)

    override var cachedAtMs: Long
        get() = values.getProperty("cachedAt", "0").toLongOrNull() ?: 0L
        set(value) = put("cachedAt", value.toString())

    override var cachedSourceUrl: String
        get() = values.getProperty("sourceUrl", "")
        set(value) = put("sourceUrl", value)

    override var cachedEtag: String
        get() = values.getProperty("etag", "")
        set(value) = put("etag", value)

    @Synchronized
    private fun put(key: String, value: String) {
        values.setProperty(key, value)
        runCatching {
            file.parentFile?.mkdirs()
            file.outputStream().use { values.store(it, null) }
        }.onFailure { Log.w(TAG, "configuration du lecteur non enregistrée", it) }
    }
}
