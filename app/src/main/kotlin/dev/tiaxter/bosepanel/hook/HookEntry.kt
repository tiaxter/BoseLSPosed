package dev.tiaxter.bosepanel.hook

import android.util.Log
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import dev.tiaxter.bosepanel.SystemActions

/** Punto di ingresso, indicato in assets/xposed_init. */
class HookEntry : IXposedHookLoadPackage {
    override fun handleLoadPackage(param: XC_LoadPackage.LoadPackageParam) {
        if (param.packageName !in SystemActions.HOSTS) return
        log("caricato in ${param.processName}")
        guarded("lista Bluetooth") { BluetoothListHook.install(param.classLoader) }
        if (param.processName == param.packageName) guarded("azioni di sistema") { SystemBridge.install() }
    }
}

internal fun log(message: String) = XposedBridge.log("BosePanel: $message")

/** Un errore del modulo non deve mai far chiudere Impostazioni. */
internal inline fun guarded(what: String, block: () -> Unit) {
    try {
        block()
    } catch (t: Throwable) {
        log("$what: ${Log.getStackTraceString(t)}")
    }
}
