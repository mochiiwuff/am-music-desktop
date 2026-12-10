package app.ammusic.audio

import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class Mp4Aac(private val raf: RandomAccessFile) {
    data class Sample(val offset: Long, val size: Int)

    val samples: List<Sample>
    val decoderConfig: ByteArray
    val sampleRate: Int
    val channels: Int
    val durationMs: Long
    val timescale: Long

    private var index = 0

    init {
        val root = parseTree(0L, raf.length())
        val moov = root.children("moov").firstOrNull() ?: throw IOException("moov manquant")
        val audio = moov.children("trak").firstOrNull { trak ->
            trak.descendants("hdlr").any { hdlr ->
                raf.seek(hdlr.contentStart + 8)
                readType() == "soun"
            }
        } ?: throw IOException("piste audio manquante")
        val mdhd = audio.descendants("mdhd").firstOrNull() ?: throw IOException("mdhd manquant")
        val (scale, duration) = readMdhd(mdhd)
        timescale = scale
        durationMs = if (scale > 0) duration * 1000 / scale else 0L
        val stbl = audio.descendants("stbl").firstOrNull() ?: throw IOException("stbl manquant")
        val stsd = stbl.children("stsd").firstOrNull() ?: throw IOException("stsd manquant")
        val entry = findAudioEntry(stsd) ?: throw IOException("entrée AAC manquante")
        channels = entry.channels
        sampleRate = entry.sampleRate
        decoderConfig = entry.config
        samples = buildSamples(stbl)
        if (samples.isEmpty()) throw IOException("aucun échantillon AAC")
    }

    fun hasMore(): Boolean = index < samples.size

    fun readNext(): ByteArray? {
        if (index >= samples.size) return null
        val sample = samples[index++]
        val data = ByteArray(sample.size)
        raf.seek(sample.offset)
        raf.readFully(data)
        return data
    }

    fun seekMs(positionMs: Long) {
        if (samples.isEmpty() || timescale <= 0) {
            index = 0
            return
        }
        val target = positionMs.coerceAtLeast(0L) * timescale / 1000
        var acc = 0L
        var i = 0
        while (i < samples.size && acc + sampleDurations[i] <= target) {
            acc += sampleDurations[i]
            i++
        }
        index = i.coerceIn(0, samples.size)
    }

    private var sampleDurations: LongArray = LongArray(0)

    private data class AudioEntry(val channels: Int, val sampleRate: Int, val config: ByteArray)

    private data class Box(
        val type: String,
        val start: Long,
        val size: Long,
        val contentStart: Long,
        val contentEnd: Long,
        val children: List<Box>,
    ) {
        fun children(type: String) = children.filter { it.type == type }
        fun descendants(type: String): List<Box> = buildList {
            fun walk(box: Box) {
                if (box.type == type) add(box)
                box.children.forEach(::walk)
            }
            walk(this@Box)
        }
    }

    private fun parseTree(from: Long, to: Long): Box {
        val kids = mutableListOf<Box>()
        var pos = from
        while (pos + 8 <= to) {
            raf.seek(pos)
            var size = readU32()
            val type = readType()
            var header = 8L
            if (size == 1L) {
                if (pos + 16 > to) break
                size = readU64()
                header = 16L
            } else if (size == 0L) {
                size = to - pos
            }
            if (size < header || pos + size > to) break
            val contentStart = pos + header
            val contentEnd = pos + size
            val children = if (type in ContainerTypes) {
                parseTree(contentStart, contentEnd).children
            } else {
                emptyList()
            }
            kids += Box(type, pos, size, contentStart, contentEnd, children)
            pos = contentEnd
        }
        return Box("root", from, to - from, from, to, kids)
    }

    private fun findAudioEntry(stsd: Box): AudioEntry? {
        raf.seek(stsd.contentStart)
        readU32()
        val count = readU32().toInt()
        var entryPos = stsd.contentStart + 8
        repeat(count) {
            if (entryPos + 8 > stsd.contentEnd) return null
            raf.seek(entryPos)
            var size = readU32()
            val type = readType()
            var header = 8L
            if (size == 1L) {
                size = readU64()
                header = 16L
            }
            val contentStart = entryPos + header
            val contentEnd = entryPos + size
            if (type == "mp4a" || type == "enca") {
                raf.seek(contentStart + 16)
                val channels = readU16().coerceAtLeast(1)
                raf.seek(contentStart + 24)
                val rate = (readU32() ushr 16).toInt().coerceAtLeast(1)
                val kids = parseTree(contentStart + 28, contentEnd).children
                val esds = kids.firstOrNull { it.type == "esds" }
                    ?: kids.flatMap { it.descendants("esds") }.firstOrNull()
                    ?: throw IOException("esds manquant")
                val config = readDecoderConfig(esds)
                return AudioEntry(channels, rate, config)
            }
            entryPos = contentEnd
        }
        return null
    }

    private fun readDecoderConfig(esds: Box): ByteArray {
        val data = ByteArray((esds.contentEnd - esds.contentStart).toInt())
        raf.seek(esds.contentStart)
        raf.readFully(data)
        val start = if (data.size >= 4 && data[0] == 0.toByte()) 4 else 0
        return findDecoderSpecific(data, start, data.size)
            ?: throw IOException("DecoderSpecificInfo manquant")
    }

    private fun findDecoderSpecific(data: ByteArray, from: Int, to: Int): ByteArray? {
        var i = from
        while (i + 2 <= to) {
            val tag = data[i++].toInt() and 0xFF
            val (len, lenSize) = readDescrLen(data, i)
            i += lenSize
            val end = (i + len).coerceAtMost(to)
            when (tag) {
                0x05 -> return data.copyOfRange(i, end)
                0x03 -> {
                    var p = i + 2
                    if (p >= end) return null
                    val flags = data[p++].toInt() and 0xFF
                    if (flags and 0x80 != 0) p += 2
                    if (flags and 0x40 != 0 && p < end) {
                        val url = data[p++].toInt() and 0xFF
                        p += url
                    }
                    if (flags and 0x20 != 0) p += 2
                    findDecoderSpecific(data, p, end)?.let { return it }
                }
                0x04 -> {
                    val p = i + 13
                    if (p < end) findDecoderSpecific(data, p, end)?.let { return it }
                }
            }
            i = end
        }
        return null
    }

    private fun readDescrLen(data: ByteArray, start: Int): Pair<Int, Int> {
        var i = start
        var len = 0
        var bytes = 0
        do {
            if (i >= data.size || bytes >= 4) break
            val b = data[i++].toInt() and 0xFF
            len = (len shl 7) or (b and 0x7F)
            bytes++
            if (b and 0x80 == 0) break
        } while (true)
        return len to bytes
    }

    private fun readMdhd(mdhd: Box): Pair<Long, Long> {
        raf.seek(mdhd.contentStart)
        val version = readU8()
        raf.skipBytes(3)
        return if (version == 1) {
            raf.skipBytes(16)
            readU64() to readU64()
        } else {
            raf.skipBytes(8)
            readU32() to readU32()
        }
    }

    private fun buildSamples(stbl: Box): List<Sample> {
        val stsz = stbl.children("stsz").firstOrNull() ?: throw IOException("stsz manquant")
        val stsc = stbl.children("stsc").firstOrNull() ?: throw IOException("stsc manquant")
        val stco = stbl.children("stco").firstOrNull()
        val co64 = stbl.children("co64").firstOrNull()
        val stts = stbl.children("stts").firstOrNull()
        val sizes = readSampleSizes(stsz)
        val chunkOffsets = when {
            stco != null -> readChunkOffsets32(stco)
            co64 != null -> readChunkOffsets64(co64)
            else -> throw IOException("stco manquant")
        }
        val entries = readSampleToChunk(stsc)
        sampleDurations = if (stts != null) readSampleDurations(stts, sizes.size) else LongArray(sizes.size) { 1024L }
        val out = ArrayList<Sample>(sizes.size)
        var sample = 0
        var entry = 0
        for (chunk in chunkOffsets.indices) {
            while (entry + 1 < entries.size && chunk + 1 >= entries[entry + 1].firstChunk) entry++
            val perChunk = entries[entry].samplesPerChunk
            var offset = chunkOffsets[chunk]
            repeat(perChunk) {
                if (sample >= sizes.size) return out
                val size = sizes[sample++]
                out += Sample(offset, size)
                offset += size.toLong()
            }
        }
        return out
    }

    private data class Stsc(val firstChunk: Int, val samplesPerChunk: Int)

    private fun readSampleSizes(stsz: Box): IntArray {
        raf.seek(stsz.contentStart + 4)
        val fixed = readU32().toInt()
        val count = readU32().toInt()
        if (fixed > 0) return IntArray(count) { fixed }
        return IntArray(count) { readU32().toInt() }
    }

    private fun readChunkOffsets32(stco: Box): LongArray {
        raf.seek(stco.contentStart + 4)
        val count = readU32().toInt()
        return LongArray(count) { readU32() }
    }

    private fun readChunkOffsets64(co64: Box): LongArray {
        raf.seek(co64.contentStart + 4)
        val count = readU32().toInt()
        return LongArray(count) { readU64() }
    }

    private fun readSampleToChunk(stsc: Box): List<Stsc> {
        raf.seek(stsc.contentStart + 4)
        val count = readU32().toInt()
        return List(count) {
            val first = readU32().toInt()
            val per = readU32().toInt()
            readU32()
            Stsc(first, per)
        }
    }

    private fun readSampleDurations(stts: Box, sampleCount: Int): LongArray {
        raf.seek(stts.contentStart + 4)
        val entries = readU32().toInt()
        val out = LongArray(sampleCount)
        var i = 0
        repeat(entries) {
            val n = readU32().toInt()
            val dur = readU32()
            repeat(n) {
                if (i < sampleCount) out[i++] = dur
            }
        }
        return out
    }

    private fun readU8(): Int = raf.read() and 0xFF
    private fun readU16(): Int {
        val b = ByteArray(2)
        raf.readFully(b)
        return ByteBuffer.wrap(b).order(ByteOrder.BIG_ENDIAN).short.toInt() and 0xFFFF
    }

    private fun readU32(): Long {
        val b = ByteArray(4)
        raf.readFully(b)
        return ByteBuffer.wrap(b).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFFFFFFL
    }

    private fun readU64(): Long {
        val b = ByteArray(8)
        raf.readFully(b)
        return ByteBuffer.wrap(b).order(ByteOrder.BIG_ENDIAN).long
    }

    private fun readType(): String {
        val b = ByteArray(4)
        raf.readFully(b)
        return String(b, Charsets.ISO_8859_1)
    }

    companion object {
        private val ContainerTypes = setOf(
            "moov", "trak", "mdia", "minf", "stbl", "dinf", "edts", "mvex",
        )
    }
}
