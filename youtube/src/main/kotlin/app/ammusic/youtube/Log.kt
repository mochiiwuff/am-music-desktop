package app.ammusic.youtube

import java.time.LocalTime
import java.time.format.DateTimeFormatter

object Log {
    @Volatile
    var verbose = System.getProperty("ammusic.verbose") == "true"

    @Volatile
    var sink: ((String) -> Unit)? = null

    private val clock = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")

    fun d(tag: String, message: String) {
        if (verbose) write('D', tag, message, null)
    }

    fun i(tag: String, message: String) = write('I', tag, message, null)

    fun w(tag: String, message: String, error: Throwable? = null) = write('W', tag, message, error)

    fun e(tag: String, message: String, error: Throwable? = null) = write('E', tag, message, error)

    private fun write(level: Char, tag: String, message: String, error: Throwable?) {
        val line = buildString {
            append(LocalTime.now().format(clock)).append(' ').append(level).append('/').append(tag).append(": ").append(message)
            if (error != null) append(" (").append(error.javaClass.simpleName).append(": ").append(error.message.orEmpty().take(300)).append(')')
        }
        System.err.println(line)
        sink?.invoke(line)
    }
}
