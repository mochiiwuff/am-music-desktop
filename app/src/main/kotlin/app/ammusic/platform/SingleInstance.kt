package app.ammusic.platform

import app.ammusic.data.AppDirs
import java.io.File
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import kotlin.concurrent.thread

object SingleInstance {
    private var channel: FileChannel? = null
    private var lock: FileLock? = null
    private var server: ServerSocket? = null

    fun acquire(onActivate: () -> Unit): Boolean {
        val portFile = File(AppDirs.local, "instance.port")
        val opened = RandomAccessFile(File(AppDirs.local, "instance.lock"), "rw").channel
        val held = runCatching { opened.tryLock() }.getOrNull()
        if (held == null) {
            opened.close()
            runCatching {
                val port = portFile.readText().trim().toInt()
                Socket(InetAddress.getLoopbackAddress(), port).use { it.getOutputStream().write(1) }
            }
            return false
        }
        channel = opened
        lock = held
        val socket = ServerSocket(0, 4, InetAddress.getLoopbackAddress())
        server = socket
        portFile.writeText(socket.localPort.toString())
        thread(name = "instance", isDaemon = true) {
            while (!socket.isClosed) {
                runCatching { socket.accept().use { onActivate() } }
            }
        }
        return true
    }
}
