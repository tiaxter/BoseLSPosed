package dev.tiaxter.bosepanel.hook

import android.bluetooth.BluetoothDevice
import java.lang.reflect.Field
import java.lang.reflect.Modifier

/**
 * Trova il BluetoothDevice dietro una riga della lista senza conoscere i nomi delle classi:
 * lo cerca per tipo tra i campi della preferenza e, un livello sotto, dei suoi oggetti
 * (di solito CachedBluetoothDevice). Così regge anche se ColorOS offusca o rinomina.
 */
internal object DeviceFinder {

    private val fieldsOf = HashMap<Class<*>, List<Field>>()

    fun find(preference: Any): BluetoothDevice? {
        val fields = fields(preference.javaClass)
        fields.firstNotNullOfOrNull { read(it, preference) as? BluetoothDevice }?.let { return it }
        for (field in fields) {
            val value = read(field, preference) ?: continue
            if (isPlatform(value.javaClass)) continue
            fields(value.javaClass)
                .filter { it.type == BluetoothDevice::class.java }
                .firstNotNullOfOrNull { read(it, value) as? BluetoothDevice }
                ?.let { return it }
        }
        return null
    }

    @Synchronized
    private fun fields(type: Class<*>): List<Field> = fieldsOf.getOrPut(type) {
        generateSequence<Class<*>>(type) { it.superclass }
            .takeWhile { !isPlatform(it) }
            .flatMap { it.declaredFields.asSequence() }
            .filter { !Modifier.isStatic(it.modifiers) && !it.type.isPrimitive }
            .onEach { it.isAccessible = true }
            .toList()
    }

    private fun isPlatform(type: Class<*>): Boolean =
        type.isArray || PLATFORM.any { type.name.startsWith(it) }

    private fun read(field: Field, owner: Any): Any? = try {
        field.get(owner)
    } catch (_: Exception) {
        null
    }

    private val PLATFORM = listOf("java.", "android.", "androidx.", "kotlin.", "kotlinx.")
}
