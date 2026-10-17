package app.ammusic.platform

import app.ammusic.data.AppDirs
import app.ammusic.youtube.Log
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.time.LocalDate

object LogFile {
    private const val MaxBytes = 2L * 1024 * 1024

    fun start() {
        val file = File(AppDirs.local, "am-music.log")
        if (file.length() > MaxBytes) file.renameTo(File(AppDirs.local, "am-music.old.log").apply { delete() })
        val writer = PrintWriter(FileOutputStream(file, true).bufferedWriter(), true)
        writer.println("--- ${LocalDate.now()} ---")
        Log.sink = { line -> synchronized(writer) { writer.println(line) } }
        Thread.setDefaultUncaughtExceptionHandler { thread, error -> Log.e("AmCrash", "erreur dans ${thread.name}", error) }
    }
}
