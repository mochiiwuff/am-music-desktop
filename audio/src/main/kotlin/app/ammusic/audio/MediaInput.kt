package app.ammusic.audio

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

interface MediaInput : Closeable {
    val length: Long

    fun read(position: Long, buffer: ByteArray, offset: Int, size: Int): Int
}

class FileInput(val file: File) : MediaInput {
    private val raf = RandomAccessFile(file, "r")

    override val length: Long = raf.length()

    @Synchronized
    override fun read(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= length) return -1
        raf.seek(position)
        return raf.read(buffer, offset, size)
    }

    override fun close() = raf.close()
}

class GrowingInput(file: File, private val onClose: (File) -> Unit = {}) : MediaInput {
    private val lock = Object()
    private var file = file
    private var raf: RandomAccessFile? = null
    private var available = 0L
    private var total = -1L
    private var failure: Throwable? = null
    private var closed = false

    override val length: Long get() = synchronized(lock) { total }

    val path: File get() = synchronized(lock) { file }

    val downloaded: Long get() = synchronized(lock) { available }

    val isClosed: Boolean get() = synchronized(lock) { closed }

    fun awaitBytes(needed: Long, timeoutMs: Long = 30_000L) = synchronized(lock) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!closed && failure == null && available < needed && (total < 0 || available < total)) {
            val wait = (deadline - System.currentTimeMillis()).coerceAtMost(250L)
            if (wait <= 0L) break
            lock.wait(wait)
        }
        failure?.let { throw IOException("téléchargement interrompu", it) }
        if (closed) throw IOException("lecture interrompue")
        available
    }

    fun awaitFinished(timeoutMs: Long = 120_000L) = synchronized(lock) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!closed && failure == null && (total < 0 || available < total)) {
            val wait = (deadline - System.currentTimeMillis()).coerceAtMost(250L)
            if (wait <= 0L) break
            lock.wait(wait)
        }
        failure?.let { throw IOException("téléchargement interrompu", it) }
        if (closed) throw IOException("lecture interrompue")
        if (total < 0 || available < total) throw IOException("téléchargement incomplet")
    }

    fun expect(length: Long) = synchronized(lock) {
        if (total < 0 && length > 0) total = length
    }

    fun advance(bytes: Long) = synchronized(lock) {
        available = bytes
        lock.notifyAll()
    }

    fun finish(moveTo: File? = null) = synchronized(lock) {
        raf?.close()
        raf = null
        if (moveTo != null && !moveTo.exists() && file.renameTo(moveTo)) file = moveTo
        total = available
        lock.notifyAll()
    }

    fun fail(error: Throwable) = synchronized(lock) {
        failure = error
        lock.notifyAll()
    }

    override fun read(position: Long, buffer: ByteArray, offset: Int, size: Int): Int = synchronized(lock) {
        while (!closed && failure == null && position >= available && (total < 0 || position < total)) lock.wait(250)
        if (closed) throw IOException("lecture interrompue")
        if (position >= available) {
            failure?.let { throw IOException("téléchargement interrompu", it) }
            return -1
        }
        val handle = raf ?: RandomAccessFile(file, "r").also { raf = it }
        handle.seek(position)
        handle.read(buffer, offset, minOf(size.toLong(), available - position).toInt())
    }

    override fun close() {
        val last = synchronized(lock) {
            if (closed) return
            closed = true
            raf?.close()
            raf = null
            lock.notifyAll()
            file
        }
        onClose(last)
    }
}
