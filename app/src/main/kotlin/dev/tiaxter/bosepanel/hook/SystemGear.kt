package dev.tiaxter.bosepanel.hook

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.util.TypedValue

/** L'ingranaggio disegnato dal produttore del telefono, per avere lo stesso stile delle altre icone. */
internal object SystemGear {

    private const val SETTINGS = "com.android.settings"

    /** Prima i nomi dei produttori, letti nelle loro Impostazioni; quelli di Android valgono per tutti gli altri. */
    private val ICONS = listOf(
        "drawable/menu_settings_icon_normal", // OPPO, OnePlus, realme: stesso tratto della (i)
        "drawable/sec_bluetooth_list_settings", // Samsung
        "drawable/privacypassword_setting_icon", // Xiaomi: un carattere di un font di simboli
        "attr/os_ic_settings", // Infinix, Tecno, itel: il tema sceglie il disegno del marchio
        "drawable/ic_public_settings", // Honor
        "drawable/ic_settings_accent", // Android, Nothing, vivo
        "drawable/ic_settings_24dp",
    )
    private var reported = false

    /** Null se il telefono non ne ha uno utilizzabile. */
    fun load(host: Context, color: Int): Drawable? {
        val sources = listOfNotNull(host, settings(host)).distinctBy { it.packageName }
        for (name in ICONS) for (source in sources) {
            val icon = runCatching { find(source, name, color) }.getOrNull() ?: continue
            report("$name da ${source.packageName}")
            return icon
        }
        report("disegno del modulo")
        return null
    }

    /** Con il suo tema: i colori delle icone sono spesso attributi, e senza tema non si caricano. */
    private fun settings(host: Context): Context? = runCatching {
        host.createPackageContext(SETTINGS, 0).createConfigurationContext(host.resources.configuration)
            .apply { setTheme(host.packageManager.getApplicationInfo(SETTINGS, 0).theme) }
    }.getOrNull()

    @SuppressLint("DiscouragedApi") // Risorse di un'altra app: si possono cercare solo per nome.
    private fun find(source: Context, name: String, color: Int): Drawable? {
        var id = source.resources.getIdentifier(name, null, source.packageName)
        if (id != 0 && name.startsWith("attr/")) {
            val value = TypedValue()
            id = if (source.theme.resolveAttribute(id, value, true)) value.resourceId else 0
        }
        if (id == 0) return null
        val icon = source.getDrawable(id)?.mutate() ?: return null
        val own = maxAlpha(icon)
        // Un colore non risolto dà un'icona trasparente, che la tinta non può recuperare.
        if (own < 128) return null
        // La trasparenza dell'icona si moltiplica per quella della tinta: senza compenso verrebbe più spenta della (i).
        val alpha = (Color.alpha(color) * 255 / own).coerceAtMost(255)
        icon.setTint(Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color)))
        return icon
    }

    private fun maxAlpha(icon: Drawable): Int {
        val side = 96 // abbastanza grande perché il tratto copra pixel interi
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, side, side)
        icon.draw(Canvas(bitmap))
        val pixels = IntArray(side * side).also { bitmap.getPixels(it, 0, side, 0, 0, side, side) }
        bitmap.recycle()
        return pixels.maxOf { Color.alpha(it) }
    }

    private fun report(source: String) {
        if (reported) return
        reported = true
        log("ingranaggio: $source")
    }
}
