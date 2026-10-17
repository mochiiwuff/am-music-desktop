package timber.log

import app.ammusic.youtube.Log

object Timber {
    fun d(message: String) = Log.d("InnerTube", message)

    fun w(message: String) = Log.w("InnerTube", message)

    fun e(error: Throwable, message: String) = Log.e("InnerTube", message, error)
}
