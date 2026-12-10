package app.ammusic.playback

import app.ammusic.audio.AudioEngine
import app.ammusic.audio.DecodedTrack
import app.ammusic.audio.EngineListener
import app.ammusic.audio.EqualizerFrequencies
import app.ammusic.audio.FileInput
import app.ammusic.audio.MediaInput
import app.ammusic.data.MusicRepository
import app.ammusic.data.SkipSegment
import app.ammusic.data.SkipSegments
import app.ammusic.data.UserSettings
import app.ammusic.data.downloads.DownloadRepository
import app.ammusic.data.equalizerGains
import app.ammusic.data.gainAt
import app.ammusic.data.library.LibraryRepository
import app.ammusic.youtube.Log
import app.ammusic.youtube.YouTubeMusic
import app.ammusic.youtube.model.YtTrack
import app.ammusic.youtube.model.isVideoThumbnail
import app.ammusic.youtube.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

private const val Tag = "AmPlayback"
private const val CountAfterMs = 30_000L
private const val PrepareAheadMs = 25_000L
private const val RestartAfterMs = 3_000L
private const val MaxRetries = 3

@Serializable
enum class RepeatMode { Off, All, One }

data class SleepTimer(val endsAtMs: Long? = null, val endOfTrack: Boolean = false, val minutes: Int? = null) {
    val active: Boolean get() = endsAtMs != null || endOfTrack
}

data class PlayerState(
    val track: YtTrack? = null,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val failed: Boolean = false,
    val durationMs: Long = 0L,
    val queue: List<YtTrack> = emptyList(),
    val index: Int = 0,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.Off,
    val liked: Boolean = false,
)

private class Session(val trackId: String, val serial: Long)

class PlayerController(
    private val repository: MusicRepository,
    private val library: LibraryRepository,
    private val segments: SkipSegments,
    private val downloads: DownloadRepository,
    private val cache: AudioCache,
) : EngineListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)
    private val engine = AudioEngine(this)
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()
    private val _sleep = MutableStateFlow(SleepTimer())
    val sleep: StateFlow<SleepTimer> = _sleep.asStateFlow()

    private var queue = listOf<YtTrack>()
    private var original: List<String>? = null
    private var index = 0
    private var repeat = RepeatMode.Off
    private var playing = false
    private var failed = false
    private var serial = 0L
    private var session: Session? = null
    private var current: DecodedTrack? = null
    private var upcoming: DecodedTrack? = null
    private var parkedPositionMs = 0L
    private var lastPositionMs = 0L
    private val retries = HashMap<String, Int>()
    private val suggested = HashSet<String>()
    private val covers = HashMap<String, String?>()
    private var radio: Job? = null
    private var coverJob: Job? = null
    private var skipJob: Job? = null
    private var sleepJob: Job? = null
    private var saveJob: Job? = null
    private var volumeJob: Job? = null
    private var skipParts = emptyList<SkipSegment>()
    private var listening: Listening? = null

    val positionMs: Long
        get() = if (isLoaded()) engine.positionMs else parkedPositionMs

    var volume: Float
        get() = engine.volume
        set(value) {
            engine.volume = value.coerceIn(0f, 1f)
            volumeJob?.cancel()
            volumeJob = scope.launch {
                delay(600)
                UserSettings.update { copy(volume = engine.volume) }
            }
        }

    init {
        engine.volume = UserSettings.current.volume
        QueueStore.load()?.let { saved ->
            queue = saved.tracks
            index = saved.index
            parkedPositionMs = saved.positionMs
            repeat = saved.repeat
            original = saved.original.takeIf { saved.shuffle }
        }
        scope.launch { UserSettings.state.map { it.equalizerGains() }.distinctUntilChanged().collect(::applyEqualizer) }
        scope.launch { UserSettings.state.map { it.crossfadeSeconds }.distinctUntilChanged().collect { engine.crossfadeMs = it * 1_000L } }
        scope.launch { UserSettings.state.map { it.outputDevice }.distinctUntilChanged().collect { engine.setDevice(it) } }
        scope.launch { UserSettings.state.map { it.normalizeVolume }.distinctUntilChanged().collect { refreshGains() } }
        scope.launch { library.likedIds.collect { publish() } }
        scope.launch {
            while (true) {
                delay(250)
                tick()
            }
        }
        scope.launch {
            while (true) {
                delay(10_000)
                if (playing) save()
            }
        }
        publish()
    }

    fun play(track: YtTrack) = load(listOf(track), 0, shuffled = false)

    fun playAll(tracks: List<YtTrack>, startIndex: Int = 0, shuffle: Boolean? = null) {
        val items = tracks.distinctBy { it.id }
        if (items.isEmpty()) return
        val wanted = shuffle ?: (original != null)
        val first = if (shuffle == true) items.indices.random() else items.indexOfFirst { it.id == tracks.getOrNull(startIndex)?.id }.coerceAtLeast(0)
        load(items, first, wanted)
    }

    private fun load(items: List<YtTrack>, first: Int, shuffled: Boolean) {
        radio?.cancel()
        suggested.clear()
        if (shuffled) {
            original = items.map { it.id }
            queue = listOf(items[first]) + (items - items[first]).shuffled()
            index = 0
        } else {
            original = null
            queue = items
            index = first
        }
        start(0L, true)
    }

    fun playNext(track: YtTrack) = insert(track) { index + 1 }

    fun addToQueue(track: YtTrack) = insert(track) { queue.size }

    private fun insert(track: YtTrack, position: () -> Int) {
        if (queue.isEmpty()) {
            play(track)
            return
        }
        if (queue.getOrNull(index)?.id == track.id) return
        val existing = queue.indexOfFirst { it.id == track.id }
        val list = queue.toMutableList()
        if (existing >= 0) {
            list.removeAt(existing)
            if (existing < index) index--
        }
        queue = list
        list.add(position().coerceIn(0, list.size), track)
        queue = list.toList()
        original = original?.let { it.filterNot { id -> id == track.id } + track.id }
        changed()
    }

    fun toggle() {
        when {
            playing -> {
                engine.pause()
                playing = false
            }
            isLoaded() -> {
                engine.resume()
                playing = true
            }
            queue.isNotEmpty() -> start(parkedPositionMs, true)
        }
        trackListening()
        publish()
        saveSoon()
    }

    fun pause() {
        if (playing) toggle()
    }

    fun next() {
        val target = when {
            index + 1 < queue.size -> index + 1
            repeat != RepeatMode.Off && queue.isNotEmpty() -> 0
            else -> return
        }
        index = target
        start(0L, playing || !isLoaded())
    }

    fun previous() {
        if (positionMs > RestartAfterMs) seekTo(0L) else previousTrack()
    }

    fun previousTrack() {
        when {
            index > 0 -> index--
            repeat == RepeatMode.All && queue.size > 1 -> index = queue.lastIndex
            else -> {
                seekTo(0L)
                return
            }
        }
        start(0L, playing || !isLoaded())
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        if (isLoaded()) engine.seek(target) else parkedPositionMs = target
        lastPositionMs = target
        publish()
    }

    fun playAt(position: Int) {
        if (position !in queue.indices) return
        index = position
        start(0L, true)
    }

    fun move(from: Int, to: Int) {
        if (from !in queue.indices || to !in queue.indices || from == to) return
        val list = queue.toMutableList()
        list.add(to, list.removeAt(from))
        index = when (index) {
            from -> to
            in (from + 1)..to -> index - 1
            in to until from -> index + 1
            else -> index
        }
        queue = list
        changed()
    }

    fun remove(position: Int) {
        if (position !in queue.indices) return
        if (position == index) {
            queue = queue.toMutableList().apply { removeAt(position) }
            if (queue.isEmpty()) {
                stop()
                return
            }
            index = index.coerceAtMost(queue.lastIndex)
            start(0L, playing)
            return
        }
        queue = queue.toMutableList().apply { removeAt(position) }
        if (position < index) index--
        changed()
    }

    fun clearUpcoming() {
        if (index + 1 >= queue.size) return
        queue = queue.take(index + 1)
        changed()
    }

    fun stop() {
        finishListening()
        engine.stop()
        session = null
        current = null
        upcoming = null
        playing = false
        queue = emptyList()
        original = null
        index = 0
        parkedPositionMs = 0L
        publish()
        save()
    }

    fun toggleShuffle() {
        val playingTrack = queue.getOrNull(index) ?: return
        if (original == null) {
            original = queue.map { it.id }
            queue = queue.take(index + 1) + queue.drop(index + 1).shuffled()
        } else {
            val order = original.orEmpty().withIndex().associate { it.value to it.index }
            queue = queue.sortedBy { order[it.id] ?: Int.MAX_VALUE }
            index = queue.indexOfFirst { it.id == playingTrack.id }.coerceAtLeast(0)
            original = null
        }
        changed()
    }

    fun cycleRepeat() {
        repeat = when (repeat) {
            RepeatMode.Off -> {
                radio?.cancel()
                val kept = queue.filterIndexed { position, track -> position <= index || track.id !in suggested }
                queue = kept
                RepeatMode.All
            }
            RepeatMode.All -> RepeatMode.One
            RepeatMode.One -> RepeatMode.Off
        }
        if (repeat == RepeatMode.Off) extendQueue()
        changed()
    }

    fun toggleLike() {
        queue.getOrNull(index)?.let(library::toggleLike)
    }

    fun sleepIn(minutes: Int?) {
        sleepJob?.cancel()
        if (minutes == null) {
            _sleep.value = SleepTimer()
            prepareNext()
            return
        }
        _sleep.value = SleepTimer(endsAtMs = System.currentTimeMillis() + minutes * 60_000L, minutes = minutes)
        prepareNext()
        sleepJob = scope.launch {
            delay(minutes * 60_000L)
            if (playing) {
                val start = engine.volume
                repeat(24) { step ->
                    engine.volume = start * (1f - (step + 1) / 24f)
                    delay(150)
                }
                pause()
                delay(200)
                engine.volume = start
            }
            _sleep.value = SleepTimer()
        }
    }

    fun sleepAtEndOfTrack() {
        sleepJob?.cancel()
        _sleep.value = SleepTimer(endOfTrack = true)
        upcoming = null
        engine.queue(null)
    }

    fun save() = QueueStore.save(SavedQueue(queue, index, positionMs, original != null, repeat, original))

    fun shutdown() {
        finishListening()
        save()
        engine.shutdown()
    }

    override fun onTransition(key: Any?) {
        scope.launch {
            val arrived = key as? Session ?: return@launch
            val position = queue.indexOfFirst { it.id == arrived.trackId }
            if (position < 0) return@launch
            finishListening()
            index = position
            session = arrived
            current = upcoming?.takeIf { it.key === arrived }
            upcoming = null
            parkedPositionMs = 0L
            retries.clear()
            arrivedOn()
        }
    }

    override fun onEnded(key: Any?) {
        scope.launch {
            if (key !== session) return@launch
            finishListening()
            session = null
            current = null
            parkedPositionMs = 0L
            if (_sleep.value.endOfTrack) {
                _sleep.value = SleepTimer()
                val following = nextIndex()
                playing = false
                if (following != null) {
                    index = following
                    publish()
                }
            } else {
                playing = false
            }
            publish()
            save()
        }
    }

    override fun onFailed(key: Any?, error: Throwable) {
        scope.launch {
            val failedSession = key as? Session ?: return@launch
            if (failedSession !== session) return@launch
            val trackId = failedSession.trackId
            val attempt = retries.getOrDefault(trackId, 0)
            Log.w(Tag, "lecture de $trackId impossible (essai ${attempt + 1})", error)
            session = null
            current = null
            withContext(Dispatchers.IO) { runCatching { YouTubeMusic.streams.reject(trackId) } }
            if (attempt + 1 >= MaxRetries) {
                retries.remove(trackId)
                failed = true
                val title = queue.firstOrNull { it.id == trackId }?.title
                library.announce(
                    if (title != null) {
                        tr("Lecture impossible : $title", "Can't play: $title")
                    } else {
                        tr("Lecture impossible pour le moment", "Can't play this right now")
                    },
                )
                YouTubeMusic.streams.forget(trackId)
                if (index + 1 < queue.size) {
                    index++
                    start(0L, true)
                } else {
                    playing = false
                    publish()
                }
                return@launch
            }
            retries[trackId] = attempt + 1
            delay(700L * (attempt + 1))
            if (queue.getOrNull(index)?.id == trackId && session == null) start(lastPositionMs, playing)
        }
    }

    override fun onDeviceFailed(error: Throwable) {
        scope.launch {
            Log.w(Tag, "sortie audio indisponible", error)
            playing = false
            failed = true
            publish()
        }
    }

    private fun isLoaded(): Boolean = session != null && engine.currentKey === session

    private fun start(positionMs: Long, play: Boolean) {
        val track = queue.getOrNull(index) ?: return
        finishListening()
        if (retries[track.id] == null) YouTubeMusic.streams.forget(track.id)
        val key = Session(track.id, ++serial)
        val decoded = DecodedTrack(key, { open(track) }, positionMs).also { it.gain = gainFor(track.id) }
        session = key
        current = decoded
        upcoming = null
        engine.queue(null)
        engine.play(decoded, play)
        playing = play
        failed = false
        parkedPositionMs = positionMs
        lastPositionMs = positionMs
        arrivedOn()
    }

    private fun arrivedOn() {
        publish()
        trackListening()
        extendQueue()
        fixCover()
        watchSegments()
        saveSoon()
    }

    private fun open(track: YtTrack): MediaInput {
        downloads.fileFor(track.id)?.let { return FileInput(it) }
        return cache.open(track.id) { stream ->
            Loudness.put(track.id, stream.loudnessDb)
            scope.launch { refreshGains() }
        }
    }

    private fun gainFor(trackId: String): Float = if (UserSettings.current.normalizeVolume) Loudness.gain(trackId) else 1f

    private fun refreshGains() {
        current?.let { track -> (track.key as? Session)?.let { track.gain = gainFor(it.trackId) } }
        upcoming?.let { track -> (track.key as? Session)?.let { track.gain = gainFor(it.trackId) } }
    }

    private fun applyEqualizer(gains: List<Int>?) {
        engine.setEqualizer(gains?.let { values -> EqualizerFrequencies.map { gainAt(values, it) } })
    }

    private fun nextIndex(): Int? = when {
        queue.isEmpty() -> null
        repeat == RepeatMode.One -> index
        index + 1 < queue.size -> index + 1
        repeat == RepeatMode.All -> 0
        else -> null
    }

    private fun prepareNext() {
        if (!isLoaded()) return
        val target = nextIndex()?.takeUnless { _sleep.value.endOfTrack }?.let(queue::getOrNull)
        if (target == null) {
            if (upcoming != null) {
                upcoming = null
                engine.queue(null)
            }
            return
        }
        if (target.id == (upcoming?.key as? Session)?.trackId) return
        if (upcoming == null) {
            val duration = engine.durationMs.takeIf { it > 0 } ?: ((queue.getOrNull(index)?.durationSeconds ?: 0) * 1_000L)
            val ahead = maxOf(PrepareAheadMs, UserSettings.current.crossfadeSeconds * 1_000L + 10_000L)
            if (duration - engine.positionMs > ahead) return
        }
        val key = Session(target.id, ++serial)
        val decoded = DecodedTrack(key, { open(target) }).also { it.gain = gainFor(target.id) }
        upcoming = decoded
        engine.queue(decoded)
    }

    private fun changed() {
        prepareNext()
        publish()
        saveSoon()
    }

    private fun tick() {
        if (!isLoaded()) {
            if (_state.value.isLoading) publish()
            return
        }
        lastPositionMs = engine.positionMs
        prepareNext()
        val parts = skipParts
        if (parts.isNotEmpty() && playing) {
            val position = lastPositionMs
            parts.firstOrNull { position >= it.startMs && position < it.endMs - 300 }?.let { part ->
                Log.d(Tag, "passage sauté : ${part.startMs} → ${part.endMs} ms")
                engine.seek(part.endMs)
            }
        }
        val loading = playing && engine.isBuffering
        val duration = engine.durationMs
        if (loading != _state.value.isLoading || (duration > 0 && duration != _state.value.durationMs)) publish()
    }

    private fun saveSoon() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(1_000)
            withContext(Dispatchers.IO) { save() }
        }
    }

    private fun extendQueue() {
        if (!UserSettings.current.autoplay || repeat == RepeatMode.All) return
        if (radio?.isActive == true || queue.isEmpty()) return
        if (queue.size - index > 3) return
        val seed = queue.last().id
        radio = scope.launch {
            val known = queue.mapTo(HashSet()) { it.id }
            val more = repository.radio(seed).getOrNull().orEmpty().filter { known.add(it.id) }
            if (more.isNotEmpty() && repeat != RepeatMode.All) {
                suggested += more.map { it.id }
                queue = queue + more
                original = original?.let { it + more.map { track -> track.id } }
                changed()
            }
        }
    }

    private fun fixCover() {
        val track = queue.getOrNull(index) ?: return
        if (track.thumbnail?.isVideoThumbnail() != true) return
        coverJob?.cancel()
        coverJob = scope.launch {
            if (track.id !in covers) covers[track.id] = repository.songCover(track).getOrElse { return@launch }
            val cover = covers[track.id] ?: return@launch
            queue = queue.map { if (it.id == track.id) it.copy(thumbnail = cover) else it }
            publish()
        }
    }

    private fun watchSegments() {
        skipJob?.cancel()
        skipParts = emptyList()
        if (!UserSettings.current.skipSegments) return
        val id = queue.getOrNull(index)?.id ?: return
        skipJob = scope.launch {
            val found = segments.find(id)
            if (queue.getOrNull(index)?.id == id) skipParts = found
        }
    }

    private fun trackListening() {
        val track = queue.getOrNull(index)?.takeIf { session != null }
        if (listening?.track?.id != track?.id) {
            finishListening()
            listening = track?.let { Listening(it, System.currentTimeMillis()) }
        }
        val now = System.currentTimeMillis()
        val active = listening ?: return
        if (playing && active.resumedAt == null) {
            active.resumedAt = now
            if (!active.recorded && !UserSettings.current.historyPaused) {
                active.recorded = true
                library.recordPlay(active.track)
            }
        } else if (!playing && active.resumedAt != null) {
            active.listenedMs += now - (active.resumedAt ?: now)
            active.resumedAt = null
        }
    }

    private fun finishListening() {
        val done = listening ?: return
        listening = null
        val total = done.listenedMs + (done.resumedAt?.let { System.currentTimeMillis() - it } ?: 0L)
        if (total < CountAfterMs || UserSettings.current.historyPaused) return
        library.recordListen(done.track, done.startedAt, total)
        if (UserSettings.current.sendHistory) {
            scope.launch {
                withContext(Dispatchers.IO) { repository.registerListen(done.track.id) }
                    .onFailure { Log.w(Tag, "écoute non envoyée au compte : ${it.message?.take(120)}") }
            }
        }
    }

    private fun publish() {
        val track = queue.getOrNull(index)
        val duration = engine.durationMs.takeIf { isLoaded() && it > 0 } ?: ((track?.durationSeconds ?: 0) * 1_000L)
        _state.value = PlayerState(
            track = track,
            isPlaying = playing,
            isLoading = playing && (!isLoaded() || engine.isBuffering),
            hasNext = index + 1 < queue.size || (repeat != RepeatMode.Off && queue.isNotEmpty()),
            hasPrevious = index > 0,
            failed = failed,
            durationMs = duration,
            queue = queue,
            index = index,
            shuffle = original != null,
            repeat = repeat,
            liked = track?.id in library.likedIds.value,
        )
    }
}

private class Listening(val track: YtTrack, val startedAt: Long) {
    var listenedMs = 0L
    var resumedAt: Long? = null
    var recorded = false
}
