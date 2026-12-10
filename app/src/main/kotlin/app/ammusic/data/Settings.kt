package app.ammusic.data

import app.ammusic.youtube.Log
import app.ammusic.youtube.YouTubeMusic
import app.ammusic.youtube.appLanguage
import app.ammusic.youtube.isFrench
import app.ammusic.youtube.stream.AudioQuality
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale

@Serializable
data class Settings(
    val theme: Int = 0,
    val accent: Int = 0,
    val language: String = "",
    val quality: AudioQuality = AudioQuality.Auto,
    val autoplay: Boolean = true,
    val skipSegments: Boolean = false,
    val lyricsSize: Int = 1,
    val wordByWord: Boolean = true,
    val historyPaused: Boolean = false,
    val cacheMb: Int = 1024,
    val eqPreset: String = "off",
    val eqCustom: List<Int> = List(5) { 0 },
    val translateLyrics: Boolean = false,
    val showFullscreenLyrics: Boolean = false,
    val normalizeVolume: Boolean = true,
    val sendHistory: Boolean = true,
    val crossfadeSeconds: Int = 0,
    val volume: Float = 0.8f,
    val outputDevice: String? = null,
    val closeToTray: Boolean = false,
    val sidebarCompact: Boolean = false,
    val collapsedGroups: Set<String> = emptySet(),
)

val CacheChoicesMb = listOf(512, 1024, 2048, 4096)

object UserSettings {
    private val file = File(AppDirs.data, "settings.json")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }
    private val _state = MutableStateFlow(Settings())
    val state: StateFlow<Settings> = _state.asStateFlow()
    val current: Settings get() = _state.value

    fun load() {
        val stored = runCatching { json.decodeFromString(Settings.serializer(), file.readText()) }.getOrNull() ?: Settings()
        _state.value = stored.sanitized()
        appLanguage = current.language.ifEmpty { null }
    }

    fun update(change: Settings.() -> Settings) {
        val previous = current
        val next = previous.change().sanitized()
        if (next == previous) return
        _state.value = next
        runCatching { file.writeAtomically(json.encodeToString(Settings.serializer(), next)) }
            .onFailure { Log.w("AmSettings", "réglages non enregistrés", it) }
        if (next.language != previous.language) {
            appLanguage = next.language.ifEmpty { null }
            YouTubeMusic.setLanguage(Locale.getDefault().country.ifEmpty { "US" }, if (isFrench) "fr" else "en")
        }
    }

    private fun Settings.sanitized() = copy(
        theme = theme.coerceIn(0, 2),
        accent = accent.coerceAtLeast(0),
        lyricsSize = lyricsSize.coerceIn(0, 2),
        cacheMb = cacheMb.takeIf { it in CacheChoicesMb } ?: 1024,
        eqCustom = eqCustom.takeIf { it.size == 5 } ?: List(5) { 0 },
        crossfadeSeconds = crossfadeSeconds.coerceIn(0, 12),
        volume = volume.coerceIn(0f, 1f),
    )
}
