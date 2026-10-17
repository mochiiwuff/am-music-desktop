package app.ammusic.platform

import app.ammusic.youtube.Log
import com.sun.jna.CallbackReference
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.Guid
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.LongByReference
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import java.awt.EventQueue
import java.awt.Window
import java.util.concurrent.Executors

private interface Combase : StdCallLibrary {
    fun RoInitialize(type: Int): Int

    fun RoGetActivationFactory(classId: Pointer?, iid: Guid.REFIID, factory: PointerByReference): Int

    fun WindowsCreateString(source: WString, length: Int, string: PointerByReference): Int

    fun WindowsDeleteString(string: Pointer?): Int
}

private interface QueryInterface : StdCallLibrary.StdCallCallback {
    fun invoke(self: Pointer, iid: Pointer, out: Pointer): Int
}

private interface Counter : StdCallLibrary.StdCallCallback {
    fun invoke(self: Pointer): Int
}

private interface Handler : StdCallLibrary.StdCallCallback {
    fun invoke(self: Pointer, sender: Pointer?, args: Pointer?): Int
}

enum class MediaButton { Play, Pause, Next, Previous, Stop }

class MediaInfo(val title: String, val artist: String, val album: String?, val artwork: String?)

object MediaControls {
    private const val InteropIid = "{ddb0472d-c911-4a1f-86d9-dc3d71a95f5a}"
    private const val ControlsIid = "{99fa3ff4-1742-42a6-902e-087d41f965ec}"
    private const val HandlerIid = "{0557e996-7b23-5bae-aa81-ea0d671143a4}"
    private const val UnknownIid = "{00000000-0000-0000-c000-000000000046}"
    private const val AgileIid = "{94ea2b94-e9cc-49e0-c0ff-ee64ca8f5b90}"
    private const val UriFactoryIid = "{44a9796f-723e-4fdf-a218-033e75b0c084}"
    private const val StreamReferenceIid = "{857309dc-3fbf-4e7d-986f-ef3b1a07a964}"
    private const val NoInterface = 0x80004002.toInt()

    private val worker = Executors.newSingleThreadExecutor { Thread(it, "media-controls").apply { isDaemon = true } }
    private val combase: Combase? by lazy { runCatching { Native.load("combase", Combase::class.java) }.getOrNull() }
    private var controls: Pointer? = null
    private var updater: Pointer? = null
    private val kept = ArrayList<Any>()
    private var onButton: (MediaButton) -> Unit = {}
    private var lastArtwork: String? = null

    @Volatile
    var active = false
        private set

    fun attach(window: Window, handler: (MediaButton) -> Unit) {
        onButton = handler
        val hwnd = runCatching { Native.getWindowPointer(window) }.getOrNull() ?: return
        worker.execute {
            runCatching { connect(hwnd) }
                .onSuccess { active = true }
                .onFailure { Log.w("AmMedia", "contrôles multimédia de Windows indisponibles", it) }
        }
    }

    fun update(info: MediaInfo?, playing: Boolean, hasNext: Boolean, hasPrevious: Boolean) {
        worker.execute {
            val smtc = controls ?: return@execute
            val display = updater ?: return@execute
            runCatching {
                smtc.call(7, if (info == null) 0 else if (playing) 3 else 4)
                smtc.call(27, if (hasNext) 1 else 0)
                smtc.call(25, if (hasPrevious || info != null) 1 else 0)
                if (info == null) {
                    display.call(16)
                    display.call(17)
                    lastArtwork = null
                    return@runCatching
                }
                display.call(7, 1)
                val music = PointerByReference()
                check(display.call(12, music) == 0)
                music.value.apply {
                    withString(info.title) { call(7, it) }
                    withString(info.artist) { call(11, it) }
                    withString(info.album.orEmpty()) { call(9, it) }
                    call(2)
                }
                if (info.artwork != lastArtwork) {
                    lastArtwork = info.artwork
                    info.artwork?.let { url -> artwork(url)?.let { reference -> display.call(11, reference).also { reference.call(2) } } }
                }
                display.call(17)
            }.onFailure { Log.w("AmMedia", "mise à jour des contrôles impossible", it) }
        }
    }

    private fun connect(hwnd: Pointer) {
        val api = combase ?: error("combase introuvable")
        api.RoInitialize(1)
        val interop = factory("Windows.Media.SystemMediaTransportControls", InteropIid)
        val smtc = PointerByReference()
        check(interop.call(6, hwnd, Guid.REFIID(Guid.IID(ControlsIid)).pointer, smtc) == 0) { "GetForWindow a échoué" }
        interop.call(2)
        val instance = smtc.value
        instance.call(11, 1)
        instance.call(13, 1)
        instance.call(17, 1)
        instance.call(27, 1)
        instance.call(25, 1)
        instance.call(15, 1)
        val display = PointerByReference()
        check(instance.call(8, display) == 0)
        display.value.call(7, 1)
        display.value.call(17)
        instance.call(32, handler(), LongByReference())
        controls = instance
        updater = display.value
    }

    private fun handler(): Pointer {
        val unknown = Guid.GUID(UnknownIid)
        val agile = Guid.GUID(AgileIid)
        val delegate = Guid.GUID(HandlerIid)
        val vtable = Memory(4L * Native.POINTER_SIZE)
        val self = Memory(Native.POINTER_SIZE.toLong())
        val query = object : QueryInterface {
            override fun invoke(self: Pointer, iid: Pointer, out: Pointer): Int {
                val asked = Guid.GUID(iid)
                return if (asked == unknown || asked == agile || asked == delegate) {
                    out.setPointer(0, self)
                    0
                } else {
                    out.setPointer(0, Pointer.NULL)
                    NoInterface
                }
            }
        }
        val count = object : Counter {
            override fun invoke(self: Pointer): Int = 1
        }
        val invoke = object : Handler {
            override fun invoke(self: Pointer, sender: Pointer?, args: Pointer?): Int {
                val button = IntByReference()
                if (args != null && args.call(6, button) == 0) {
                    val pressed = when (button.value) {
                        0 -> MediaButton.Play
                        1 -> MediaButton.Pause
                        2 -> MediaButton.Stop
                        6 -> MediaButton.Next
                        7 -> MediaButton.Previous
                        else -> null
                    }
                    if (pressed != null) EventQueue.invokeLater { onButton(pressed) }
                }
                return 0
            }
        }
        vtable.setPointer(0, CallbackReference.getFunctionPointer(query))
        vtable.setPointer(Native.POINTER_SIZE.toLong(), CallbackReference.getFunctionPointer(count))
        vtable.setPointer(2L * Native.POINTER_SIZE, CallbackReference.getFunctionPointer(count))
        vtable.setPointer(3L * Native.POINTER_SIZE, CallbackReference.getFunctionPointer(invoke))
        self.setPointer(0, vtable)
        kept.addAll(listOf(vtable, self, query, count, invoke))
        return self
    }

    private fun artwork(url: String): Pointer? = runCatching {
        val uris = factory("Windows.Foundation.Uri", UriFactoryIid)
        val uri = PointerByReference()
        withString(url) { check(uris.call(6, it, uri) == 0) }
        uris.call(2)
        val references = factory("Windows.Storage.Streams.RandomAccessStreamReference", StreamReferenceIid)
        val reference = PointerByReference()
        check(references.call(7, uri.value, reference) == 0)
        references.call(2)
        uri.value.call(2)
        reference.value
    }.getOrNull()

    private fun factory(className: String, iid: String): Pointer {
        val api = combase ?: error("combase introuvable")
        val result = PointerByReference()
        withString(className) { name -> check(api.RoGetActivationFactory(name, Guid.REFIID(Guid.IID(iid)), result) == 0) { "fabrique $className indisponible" } }
        return result.value
    }

    private inline fun <T> withString(text: String, block: (Pointer?) -> T): T {
        val api = combase ?: error("combase introuvable")
        val handle = PointerByReference()
        check(api.WindowsCreateString(WString(text), text.length, handle) == 0)
        try {
            return block(handle.value)
        } finally {
            api.WindowsDeleteString(handle.value)
        }
    }

    private fun Pointer.call(index: Int, vararg args: Any?): Int {
        val vtable = getPointer(0)
        val function = Function.getFunction(vtable.getPointer(index.toLong() * Native.POINTER_SIZE))
        return function.invokeInt(arrayOf(this, *args))
    }
}
