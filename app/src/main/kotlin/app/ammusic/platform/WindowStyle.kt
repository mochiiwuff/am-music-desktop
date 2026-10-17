package app.ammusic.platform

import androidx.compose.ui.graphics.Color
import com.sun.jna.Native
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinReg
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import java.awt.Window

private interface Dwm : StdCallLibrary {
    fun DwmSetWindowAttribute(hwnd: WinDef.HWND, attribute: Int, value: IntByReference, size: Int): Int
}

object WindowStyle {
    private const val ImmersiveDarkMode = 20
    private const val BorderColor = 34
    private const val CaptionColor = 35
    private const val TextColor = 36

    private val dwm: Dwm? by lazy { runCatching { Native.load("dwmapi", Dwm::class.java, W32APIOptions.DEFAULT_OPTIONS) }.getOrNull() }

    val systemDark: Boolean
        get() = runCatching {
            Advapi32Util.registryGetIntValue(WinReg.HKEY_CURRENT_USER, "Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize", "AppsUseLightTheme") == 0
        }.getOrDefault(true)

    fun apply(window: Window, dark: Boolean, caption: Color, text: Color) {
        val api = dwm ?: return
        runCatching {
            val hwnd = WinDef.HWND(Native.getWindowPointer(window))
            api.DwmSetWindowAttribute(hwnd, ImmersiveDarkMode, IntByReference(if (dark) 1 else 0), 4)
            api.DwmSetWindowAttribute(hwnd, CaptionColor, IntByReference(caption.colorRef()), 4)
            api.DwmSetWindowAttribute(hwnd, TextColor, IntByReference(text.colorRef()), 4)
            api.DwmSetWindowAttribute(hwnd, BorderColor, IntByReference(caption.colorRef()), 4)
        }
    }

    private fun Color.colorRef(): Int {
        val r = (red * 255).toInt()
        val g = (green * 255).toInt()
        val b = (blue * 255).toInt()
        return (b shl 16) or (g shl 8) or r
    }
}
