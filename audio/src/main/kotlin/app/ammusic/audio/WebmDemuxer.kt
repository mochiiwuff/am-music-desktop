package app.ammusic.audio

import java.io.EOFException
import java.io.IOException

class OpusTrack(val number: Long, val channels: Int, val preSkip: Int, val codecDelayNs: Long)

class Packet(val timeNs: Long, val data: ByteArray)

private class CuePoint(val time: Long, val position: Long)

private object Ids {
    const val Ebml = 0x1A45DFA3L
    const val Segment = 0x18538067L
    const val SeekHead = 0x114D9B74L
    const val Seek = 0x4DBBL
    const val SeekId = 0x53ABL
    const val SeekPosition = 0x53ACL
    const val Info = 0x1549A966L
    const val TimecodeScale = 0x2AD7B1L
    const val Duration = 0x4489L
    const val Tracks = 0x1654AE6BL
    const val TrackEntry = 0xAEL
    const val TrackNumber = 0xD7L
    const val TrackType = 0x83L
    const val CodecId = 0x86L
    const val CodecPrivate = 0x63A2L
    const val CodecDelay = 0x56AAL
    const val Audio = 0xE1L
    const val Channels = 0x9FL
    const val Cues = 0x1C53BB6BL
    const val CuePoint = 0xBBL
    const val CueTime = 0xB3L
    const val CueTrackPositions = 0xB7L
    const val CueClusterPosition = 0xF1L
    const val Cluster = 0x1F43B675L
    const val Timecode = 0xE7L
    const val SimpleBlock = 0xA3L
    const val BlockGroup = 0xA0L
    const val Block = 0xA1L
}

class WebmDemuxer(input: MediaInput) {
    private val reader = ByteReader(input)
    private var segmentStart = 0L
    private var segmentEnd = Long.MAX_VALUE
    private var timecodeScale = 1_000_000L
    private var durationUnits = -1.0
    private var firstCluster = -1L
    private var cuesPosition = -1L
    private var cues = emptyList<CuePoint>()
    private var clusterTimecode = 0L
    private val pending = ArrayDeque<Packet>()

    lateinit var track: OpusTrack
        private set

    val durationMs: Long get() = if (durationUnits < 0) -1L else (durationUnits * timecodeScale / 1_000_000).toLong()

    fun open() {
        reader.seek(0)
        if (reader.elementId() != Ids.Ebml) throw IOException("ce fichier n'est pas un WebM")
        reader.skip(reader.elementSize())
        while (true) {
            val id = reader.elementId()
            val size = reader.elementSize()
            if (id == Ids.Segment) {
                segmentStart = reader.position
                if (size != UnknownSize) segmentEnd = segmentStart + size
                break
            }
            if (size == UnknownSize) throw IOException("en-tête WebM inattendu")
            reader.skip(size)
        }
        var found: OpusTrack? = null
        while (reader.position < segmentEnd) {
            val start = reader.position
            val id = reader.elementId()
            val size = reader.elementSize()
            val end = if (size == UnknownSize) segmentEnd else reader.position + size
            when (id) {
                Ids.SeekHead -> readSeekHead(end)
                Ids.Info -> readInfo(end)
                Ids.Tracks -> found = readTracks(end) ?: found
                Ids.Cues -> cues = readCues(end)
                Ids.Cluster -> {
                    firstCluster = start
                    break
                }
            }
            reader.seek(end)
        }
        track = found ?: throw IOException("aucune piste Opus")
        if (firstCluster < 0) throw IOException("aucune donnée audio")
        rewind()
    }

    fun rewind() {
        pending.clear()
        reader.seek(firstCluster)
    }

    fun seek(timeMs: Long) {
        if (cues.isEmpty() && cuesPosition >= 0) {
            val back = reader.position
            runCatching {
                reader.seek(cuesPosition)
                if (reader.elementId() == Ids.Cues) {
                    val size = reader.elementSize()
                    cues = readCues(reader.position + size)
                }
            }
            reader.seek(back)
            cuesPosition = -1L
        }
        val units = timeMs * 1_000_000 / timecodeScale
        val cue = cues.lastOrNull { it.time <= units }
        pending.clear()
        reader.seek(cue?.position ?: firstCluster)
    }

    fun nextPacket(): Packet? {
        pending.removeFirstOrNull()?.let { return it }
        try {
            while (reader.position < segmentEnd) {
                val id = reader.elementId()
                val size = reader.elementSize()
                val start = reader.position
                when (id) {
                    Ids.Cluster, Ids.BlockGroup -> continue
                    Ids.Timecode -> clusterTimecode = reader.unsigned(size)
                    Ids.SimpleBlock, Ids.Block -> {
                        readBlock(start + size)
                        reader.seek(start + size)
                        pending.removeFirstOrNull()?.let { return it }
                    }
                    else -> {
                        if (size == UnknownSize) return null
                        reader.seek(start + size)
                    }
                }
            }
        } catch (_: EOFException) {
            return null
        }
        return null
    }

    private fun readBlock(end: Long) {
        val (number, _) = reader.vint()
        val relative = ((reader.byte() shl 8) or reader.byte()).toShort().toInt()
        val flags = reader.byte()
        if (number != track.number) return
        val timeNs = (clusterTimecode + relative) * timecodeScale - track.codecDelayNs
        val lacing = (flags shr 1) and 3
        if (lacing == 0) {
            pending += Packet(timeNs, reader.bytes((end - reader.position).toInt()))
            return
        }
        val count = reader.byte() + 1
        val sizes = IntArray(count)
        when (lacing) {
            1 -> for (index in 0 until count - 1) {
                var size = 0
                do {
                    val part = reader.byte()
                    size += part
                } while (part == 255)
                sizes[index] = size
            }
            3 -> {
                sizes[0] = reader.vint().first.toInt()
                for (index in 1 until count - 1) sizes[index] = sizes[index - 1] + reader.signedVint().toInt()
            }
        }
        val remaining = (end - reader.position).toInt()
        if (lacing == 2) {
            sizes.fill(remaining / count)
        } else {
            sizes[count - 1] = remaining - sizes.take(count - 1).sum()
        }
        sizes.forEach { size -> pending += Packet(timeNs, reader.bytes(size)) }
    }

    private fun readSeekHead(end: Long) {
        children(end) { id, size ->
            if (id != Ids.Seek) return@children false
            var target = 0L
            var position = -1L
            children(reader.position + size) { child, childSize ->
                when (child) {
                    Ids.SeekId -> target = reader.unsigned(childSize)
                    Ids.SeekPosition -> position = reader.unsigned(childSize)
                    else -> return@children false
                }
                true
            }
            if (target == Ids.Cues && position >= 0) cuesPosition = segmentStart + position
            true
        }
    }

    private fun readInfo(end: Long) {
        children(end) { id, size ->
            when (id) {
                Ids.TimecodeScale -> timecodeScale = reader.unsigned(size)
                Ids.Duration -> durationUnits = reader.float(size)
                else -> return@children false
            }
            true
        }
    }

    private fun readTracks(end: Long): OpusTrack? {
        var result: OpusTrack? = null
        children(end) { id, size ->
            if (id != Ids.TrackEntry || result != null) return@children false
            var number = 0L
            var type = 0L
            var codec = ""
            var private: ByteArray? = null
            var delay = 0L
            var channels = 2
            children(reader.position + size) { child, childSize ->
                when (child) {
                    Ids.TrackNumber -> number = reader.unsigned(childSize)
                    Ids.TrackType -> type = reader.unsigned(childSize)
                    Ids.CodecId -> codec = reader.string(childSize)
                    Ids.CodecPrivate -> private = reader.bytes(childSize.toInt())
                    Ids.CodecDelay -> delay = reader.unsigned(childSize)
                    Ids.Audio -> children(reader.position + childSize) { audio, audioSize ->
                        if (audio != Ids.Channels) return@children false
                        channels = reader.unsigned(audioSize).toInt()
                        true
                    }
                    else -> return@children false
                }
                true
            }
            if (type == 2L && codec == "A_OPUS") {
                val head = private
                val preSkip = if (head != null && head.size >= 12) (head[10].toInt() and 0xFF) or ((head[11].toInt() and 0xFF) shl 8) else 312
                if (head != null && head.size >= 10) channels = head[9].toInt() and 0xFF
                result = OpusTrack(number, channels, preSkip, delay.takeIf { it > 0 } ?: (preSkip * 1_000_000_000L / 48_000))
            }
            true
        }
        return result
    }

    private fun readCues(end: Long): List<CuePoint> {
        val points = ArrayList<CuePoint>()
        children(end) { id, size ->
            if (id != Ids.CuePoint) return@children false
            var time = -1L
            var position = -1L
            children(reader.position + size) { child, childSize ->
                when (child) {
                    Ids.CueTime -> time = reader.unsigned(childSize)
                    Ids.CueTrackPositions -> children(reader.position + childSize) { inner, innerSize ->
                        if (inner != Ids.CueClusterPosition || position >= 0) return@children false
                        position = reader.unsigned(innerSize)
                        true
                    }
                    else -> return@children false
                }
                true
            }
            if (time >= 0 && position >= 0) points += CuePoint(time, segmentStart + position)
            true
        }
        return points.sortedBy { it.time }
    }

    private inline fun children(end: Long, handle: (id: Long, size: Long) -> Boolean) {
        while (reader.position < end) {
            val id = reader.elementId()
            val size = reader.elementSize()
            if (size == UnknownSize) throw IOException("taille inconnue dans l'en-tête")
            val start = reader.position
            if (!handle(id, size) || reader.position != start + size) reader.seek(start + size)
        }
    }
}
