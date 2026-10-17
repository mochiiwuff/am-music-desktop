package app.ammusic.data

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

object AppDirs {
    private val custom = System.getenv("AM_MUSIC_HOME")?.takeIf { it.isNotBlank() }?.let(::File)

    val data: File = (custom ?: File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "AM Music")).apply { mkdirs() }

    val local: File = (custom ?: File(System.getenv("LOCALAPPDATA") ?: data.path, "AM Music")).apply { mkdirs() }

    val cache: File = File(local, "Cache").apply { mkdirs() }

    val downloads: File = File(local, "Downloads").apply { mkdirs() }

    val lyrics: File = File(local, "Lyrics").apply { mkdirs() }

    val login: File = File(local, "Login")
}

fun File.writeAtomically(text: String) {
    parentFile?.mkdirs()
    val temp = File(parentFile, "$name.tmp")
    temp.writeText(text)
    Files.move(temp.toPath(), toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
}
