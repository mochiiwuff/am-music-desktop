package app.ammusic.data

import java.io.File
import java.io.StringWriter
import java.util.Properties

class Prefs(name: String) {
    private val file = File(AppDirs.data, "$name.properties")
    private val values = Properties().apply {
        runCatching { file.inputStream().use(::load) }
    }

    @Synchronized
    fun string(key: String): String? = values.getProperty(key)

    fun boolean(key: String, default: Boolean = false): Boolean = string(key)?.toBooleanStrictOrNull() ?: default

    fun float(key: String): Float? = string(key)?.toFloatOrNull()

    @Synchronized
    fun put(key: String, value: Any?) {
        if (value == null) values.remove(key) else values.setProperty(key, value.toString())
        val text = StringWriter().also { values.store(it, null) }.toString()
        runCatching { file.writeAtomically(text) }
    }
}
