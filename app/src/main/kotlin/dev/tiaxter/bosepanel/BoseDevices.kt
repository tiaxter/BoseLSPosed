package dev.tiaxter.bosepanel

import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import dev.tiaxter.bosepanel.bmap.BmapLink

/** [key] è il nome con cui si salva la scelta. */
data class ProductColor(val key: String, @param:StringRes val label: Int, val swatch: Long, @param:DrawableRes val photo: Int)

data class Product(
    val name: String,
    @param:DrawableRes val photo: Int?,
    val earbuds: Boolean = false,
    /** Vuoto per i modelli di cui c'è una sola foto. */
    val colors: List<ProductColor> = emptyList(),
    /** Numero di variante dato dalle cuffie → [ProductColor.key], come nell'app Bose 13.4.2. Solo colori con la foto. */
    val variants: Map<Int, String> = emptyMap(),
) {
    /** Il colore dichiarato dalle cuffie; null se la variante manca o non è in [variants]. */
    fun recognizedColor(variant: Int?): ProductColor? = variants[variant]?.let(::color)

    /** Il colore scelto dall'utente, altrimenti quello riconosciuto; null se non c'è nessuno dei due. */
    fun knownColor(chosen: String?, variant: Int?): ProductColor? =
        chosen?.let(::color) ?: recognizedColor(variant)

    /** Il colore da mostrare: in mancanza d'altro il primo. */
    fun shownColor(chosen: String?, variant: Int?): ProductColor? =
        knownColor(chosen, variant) ?: colors.firstOrNull()

    private fun color(key: String) = colors.firstOrNull { it.key == key }
}

object BoseDevices {

    private val ultraHeadphonesColors = listOf(
        ProductColor("black", R.string.black, 0xFF1F1F22, R.drawable.photo_lonestarr),
        ProductColor("white_smoke", R.string.white_smoke, 0xFFDEDBD5, R.drawable.photo_lonestarr_white_smoke),
        ProductColor("sandstone", R.string.sandstone, 0xFFB9A78F, R.drawable.photo_lonestarr_sandstone),
        ProductColor("lunar_blue", R.string.lunar_blue, 0xFF7F95A6, R.drawable.photo_lonestarr_lunar_blue),
        ProductColor("deep_plum", R.string.deep_plum, 0xFF4F2C44, R.drawable.photo_lonestarr_deep_plum),
    )

    private val ultraEarbuds2Colors = listOf(
        ProductColor("black", R.string.black, 0xFF1F1F22, R.drawable.photo_edith_black),
        ProductColor("white_smoke", R.string.white_smoke, 0xFFDEDBD5, R.drawable.photo_edith_white_smoke),
        ProductColor("deep_plum", R.string.deep_plum, 0xFF6A3F5C, R.drawable.photo_edith_deep_plum),
        ProductColor("desert_gold", R.string.desert_gold, 0xFFB89A74, R.drawable.photo_edith_desert_gold),
        ProductColor("midnight_violet", R.string.midnight_violet, 0xFF4A4678, R.drawable.photo_edith_midnight_violet),
    )

    /** La 4 è l'edizione "Diamond 60th", di cui manca la foto. */
    private val ultraHeadphonesVariants =
        mapOf(1 to "black", 2 to "white_smoke", 3 to "sandstone", 5 to "lunar_blue", 6 to "deep_plum")

    private val ultraEarbuds2Variants =
        mapOf(1 to "black", 2 to "white_smoke", 3 to "deep_plum", 4 to "midnight_violet", 5 to "desert_gold")

    private val byId = mapOf(
        16482 to Product("QC Ultra 2 Earbuds", R.drawable.photo_edith_black, earbuds = true, colors = ultraEarbuds2Colors, variants = ultraEarbuds2Variants),
        16396 to Product("QuietComfort 35", null),
        16416 to Product("QuietComfort 35 II", null),
        16420 to Product("NC 700 Headphones", R.drawable.photo_goodyear),
        16441 to Product("QuietComfort 45", R.drawable.photo_duran),
        16501 to Product("QuietComfort Headphones", R.drawable.photo_prince),
        16486 to Product("QC Ultra Headphones", R.drawable.photo_lonestarr, colors = ultraHeadphonesColors, variants = ultraHeadphonesVariants),
        16514 to Product("QC Ultra 2 Headphones", R.drawable.photo_lonestarr),
        16429 to Product("Sport Earbuds", R.drawable.photo_revel, earbuds = true),
        16431 to Product("QuietComfort Earbuds", R.drawable.photo_lando, earbuds = true),
        16442 to Product("Sport Open Earbuds", R.drawable.photo_gwen, earbuds = true),
        16484 to Product("QC Earbuds II", R.drawable.photo_smalls, earbuds = true),
        16488 to Product("Ultra Open Earbuds", R.drawable.photo_serena, earbuds = true),
        16498 to Product("QC Ultra Earbuds", R.drawable.photo_scotty, earbuds = true),
    )

    /** L'ID arriva dalle cuffie; il nome serve solo finché non sono collegate. */
    fun product(id: Int?, name: String?): Product {
        byId[id]?.let { return it }
        val wanted = words(name.orEmpty())
        // Vince il nome più specifico: "QC Ultra 2 Earbuds" trova "QC Ultra Earbuds".
        return byId.values.sortedByDescending { words(it.name).size }
            .firstOrNull { wanted.containsAll(words(it.name)) }
            ?: Product(name ?: "Bose", null, earbuds = "earbuds" in wanted)
    }

    /** "QC45" e "QuietComfort 45" diventano entrambi [qc, 45]. */
    private fun words(name: String): Set<String> =
        Regex("[a-z]+|[0-9]+").findAll(name.lowercase().replace("quietcomfort", "qc"))
            .map { it.value }
            .filter { it != "bose" }
            .toSet()

    /** Cuffie e auricolari Bose, anche se rinominati: l'UUID BMAP non dipende dal nome. */
    @SuppressLint("MissingPermission")
    fun isBoseHeadphones(device: BluetoothDevice): Boolean = try {
        val type = device.bluetoothClass?.deviceClass
        val speaker = type == BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER ||
            type == BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO ||
            type == BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO
        val bmap = device.uuids.orEmpty().any { it.uuid == BmapLink.BMAP_UUID }
        !speaker && (bmap || device.name.orEmpty().contains("bose", ignoreCase = true))
    } catch (_: SecurityException) {
        false
    }

    /** In caso di dubbio risponde false. */
    fun isConnected(device: BluetoothDevice): Boolean = connection(device) == true

    /** isConnected() è nascosto ma accessibile; null se il sistema non risponde. */
    fun connection(device: BluetoothDevice): Boolean? = try {
        BluetoothDevice::class.java.getMethod("isConnected").invoke(device) as Boolean
    } catch (_: Exception) {
        null
    }
}
