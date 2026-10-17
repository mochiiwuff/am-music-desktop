package app.ammusic.playback

import app.ammusic.data.Prefs
import kotlin.math.pow

object Loudness {
    private val prefs by lazy { Prefs("loudness") }

    fun put(trackId: String, decibels: Double?) {
        if (decibels == null || prefs.float(trackId) == decibels.toFloat()) return
        prefs.put(trackId, decibels.toFloat())
    }

    fun gain(trackId: String?): Float {
        val decibels = trackId?.let(prefs::float) ?: return 1f
        if (decibels.isNaN()) return 1f
        return 10f.pow(-decibels / 20f).coerceIn(0.1f, 1f)
    }
}
