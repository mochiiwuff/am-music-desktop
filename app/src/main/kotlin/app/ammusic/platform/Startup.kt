package app.ammusic.platform

import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg

object Startup {
    private const val RunKey = "Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    private const val Name = "AM Music"

    val executable: String? = System.getProperty("jpackage.app-path")?.takeIf { it.isNotBlank() }

    val available: Boolean get() = executable != null

    var enabled: Boolean
        get() = runCatching { Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, RunKey, Name) }.getOrDefault(false)
        set(value) {
            runCatching {
                if (value) {
                    val path = executable ?: return
                    Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, RunKey, Name, "\"$path\" --minimized")
                } else if (Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, RunKey, Name)) {
                    Advapi32Util.registryDeleteValue(WinReg.HKEY_CURRENT_USER, RunKey, Name)
                }
            }
        }
}
