package dev.tiaxter.bosepanel.hook

import android.bluetooth.BluetoothDevice
import android.view.View
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.WeakHashMap

/**
 * Intercetta il disegno di ogni riga della lista Bluetooth.
 * La lista viene ridisegnata da Impostazioni a ogni cambio di connessione, quindi l'ingranaggio
 * compare e sparisce da solo.
 */
internal object BluetoothListHook {

    /** Dispositivo mostrato ora da ogni riga: le righe vengono riciclate. */
    private val bound = WeakHashMap<View, BluetoothDevice?>()
    private val reported = Collections.synchronizedSet(HashSet<String>())

    fun install(loader: ClassLoader) {
        // Non XposedHelpers.findClassIfExists: in com.oplus.wirelesssettings non trova la classe, che però esiste.
        val preference = try {
            Class.forName("androidx.preference.Preference", false, loader)
        } catch (e: ClassNotFoundException) {
            log("androidx.preference non trovato in $loader: $e")
            return
        }
        // onBindViewHolder riconosciuto dalla firma, perché anche i nomi di metodo e parametro possono
        // essere offuscati: un solo argomento, che è un ViewHolder (cioè contiene una View).
        val targets = preference.declaredMethods.filter {
            !Modifier.isStatic(it.modifiers) && !Modifier.isAbstract(it.modifiers) &&
                it.returnType == Void.TYPE && it.parameterTypes.size == 1 && isViewHolder(it.parameterTypes[0])
        }
        val hook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                guarded("riga") { onBind(param.thisObject, param.args[0]) }
            }
        }
        targets.forEach { XposedBridge.hookMethod(it, hook) }
        log("metodi agganciati: ${targets.map { it.name }}")
    }

    private fun onBind(preference: Any, holder: Any) {
        val row = itemView(holder) ?: return
        val device = DeviceFinder.find(preference)
        bound[row] = device
        if (device == null && !GearButton.isOn(row)) return
        if (device != null && reported.add(preference.javaClass.name)) {
            log("righe Bluetooth: ${preference.javaClass.name}")
        }
        // Dopo il bind della sottoclasse e il layout, quando la (i) ha già una posizione.
        row.post { guarded("ingranaggio") { GearButton.update(row, bound[row]) } }
    }

    private fun isViewHolder(type: Class<*>): Boolean =
        !type.isPrimitive && !type.name.startsWith("android.") && !type.name.startsWith("java.") &&
            generateSequence<Class<*>>(type) { it.superclass }
                .any { c -> c.declaredFields.any { it.type == View::class.java && !Modifier.isStatic(it.modifiers) } }

    private fun itemView(holder: Any): View? {
        val byName = runCatching { XposedHelpers.getObjectField(holder, "itemView") as? View }.getOrNull()
        if (byName != null) return byName
        return generateSequence<Class<*>>(holder.javaClass) { it.superclass }
            .flatMap { it.declaredFields.asSequence() }
            .firstOrNull { it.type == View::class.java }
            ?.let { it.isAccessible = true; it.get(holder) as? View }
    }
}
