package dev.tiaxter.bosepanel.hook

import android.R as AndroidR
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import dev.tiaxter.bosepanel.BoseDevices
import dev.tiaxter.bosepanel.ui.EXTRA_MAC
import java.util.WeakHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** L'ingranaggio inserito subito prima della (i). */
internal object GearButton {

    private const val APP = "dev.tiaxter.bosepanel"
    private const val ACTIVITY = "dev.tiaxter.bosepanel.ui.DeviceActivity"

    private val gears = WeakHashMap<View, ImageView>()
    private var layoutReported = false

    fun isOn(row: View) = gears.containsKey(row)

    fun update(row: View, device: BluetoothDevice?) {
        if (device == null || !BoseDevices.isBoseHeadphones(device) || !BoseDevices.isConnected(device)) {
            gears[row]?.let { it.visibility = View.GONE }
            return
        }
        if (row !is ViewGroup) return
        val existing = gears[row]?.takeIf { it.isInside(row) }
        val gear = existing ?: insert(row) ?: return
        gears[row] = gear
        gear.visibility = View.VISIBLE
        gear.setOnClickListener { guarded("apertura") { openPanel(it.context, device.address) } }
    }

    private fun openPanel(context: Context, address: String) {
        val intent = Intent().setClassName(APP, ACTIVITY).putExtra(EXTRA_MAC, address)
        val inActivity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }.any { it is Activity }
        if (!inActivity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun insert(row: ViewGroup): ImageView? {
        if (row.width == 0) return null // riga non ancora misurata: ci penserà il prossimo bind
        val gear = create(row.context, titleColor(row) ?: textColor(row.context), hasOwnGear(row))
        val size = row.dp(48)
        val info = findInfo(row)
        if (info == null) {
            if (row is LinearLayout && row.orientation == LinearLayout.HORIZONTAL) {
                row.addView(gear, LinearLayout.LayoutParams(size, size).apply { gravity = Gravity.CENTER_VERTICAL })
                return gear
            }
            reportLayout(row, "icona (i) non trovata")
            return null
        }
        val parent = info.parent as ViewGroup
        val position = parent.indexOfChild(info)
        when {
            parent is LinearLayout && parent.orientation == LinearLayout.HORIZONTAL ->
                parent.addView(
                    gear,
                    position,
                    LinearLayout.LayoutParams(size, size).apply { gravity = Gravity.CENTER_VERTICAL },
                )

            parent is RelativeLayout && info.id != View.NO_ID ->
                parent.addView(
                    gear,
                    RelativeLayout.LayoutParams(size, size).apply {
                        addRule(RelativeLayout.START_OF, info.id)
                        addRule(RelativeLayout.CENTER_VERTICAL)
                    },
                )

            else -> {
                // Altri layout: ingranaggio e (i) prendono insieme il posto della (i).
                val slot = info.layoutParams
                val infoSize = LinearLayout.LayoutParams(info.width, info.height)
                parent.removeView(info)
                val pair = LinearLayout(row.context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(gear, LinearLayout.LayoutParams(size, size))
                    addView(info, infoSize)
                }
                slot.width = ViewGroup.LayoutParams.WRAP_CONTENT
                parent.addView(pair, position, slot)
                reportLayout(row, "layout ${parent.javaClass.name}, uso il contenitore di riserva")
            }
        }
        return gear
    }

    /** Molti telefoni hanno già un ingranaggio nella riga, per i dettagli Bluetooth: due uguali si confondono. */
    @SuppressLint("DiscouragedApi") // Gli id sono di Impostazioni.
    private fun hasOwnGear(row: View): Boolean {
        val host = row.context
        fun exists(name: String) = host.resources.getIdentifier(name, null, host.packageName) != 0
        fun shows(name: String): Boolean {
            val id = host.resources.getIdentifier(name, "id", host.packageName)
            return id != 0 && row.findViewById<View>(id)?.isShown == true
        }
        // Android e derivati; poi Samsung. Anche Xiaomi ha deviceDetails, ma con una freccia.
        return shows("settings_button") ||
            (shows("deviceDetails") && exists("drawable/sec_bluetooth_list_settings"))
    }

    /** L'icona più vicina al bordo finale della riga, con il suo eventuale contenitore. */
    private fun findInfo(row: ViewGroup): View? {
        val rtl = row.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val rowX = IntArray(2).also(row::getLocationInWindow)[0]
        fun fromStart(view: View): Int {
            val center = IntArray(2).also(view::getLocationInWindow)[0] - rowX + view.width / 2
            return if (rtl) row.width - center else center
        }
        var view: View = row.descendants()
            .filter { it is ImageView && it.isShown && it.width > 0 && it.id != AndroidR.id.icon }
            .filter { fromStart(it) > row.width / 2 }
            .maxByOrNull(::fromStart) ?: return null
        while (true) {
            val parent = view.parent as? ViewGroup ?: return view
            if (parent === row || parent.width > row.width * 0.3f) return view
            view = parent
        }
    }

    private fun create(context: Context, color: Int, sliders: Boolean) = ImageView(context).apply {
        setImageDrawable(
            if (sliders) SlidersDrawable(color, dp(24))
            else SystemGear.load(context, color) ?: GearDrawable(color, dp(24)),
        )
        // Le icone di sistema non sono tutte da 24 dp: il margine le porta alla stessa misura.
        scaleType = ImageView.ScaleType.FIT_CENTER
        setPadding(dp(12), dp(12), dp(12), dp(12))
        contentDescription = label(context)
        val ripple = TypedValue()
        context.theme.resolveAttribute(AndroidR.attr.selectableItemBackgroundBorderless, ripple, true)
        if (ripple.resourceId != 0) setBackgroundResource(ripple.resourceId)
    }

    /** Qui le risorse sono quelle di Impostazioni: il testo va chiesto all'app, nella stessa lingua. */
    private fun label(context: Context): String = runCatching {
        val own = context.createPackageContext(APP, 0).createConfigurationContext(context.resources.configuration)
        @SuppressLint("DiscouragedApi") // Dopo un aggiornamento gli id possono cambiare, i nomi no.
        val id = own.resources.getIdentifier("gear", "string", APP)
        own.getString(id)
    }.getOrDefault("Bose")

    /** Il colore del titolo della riga: su ColorOS textColorPrimary è nero anche con il tema scuro. */
    private fun titleColor(row: View): Int? = row.findViewById<TextView>(AndroidR.id.title)?.currentTextColor

    private fun textColor(context: Context): Int {
        val styled = context.obtainStyledAttributes(intArrayOf(AndroidR.attr.textColorPrimary))
        return try {
            styled.getColor(0, 0xFF808080.toInt())
        } finally {
            styled.recycle()
        }
    }

    /** Una sola volta, senza testi né nomi: serve per adattare il modulo a un layout imprevisto. */
    private fun reportLayout(row: ViewGroup, reason: String) {
        if (layoutReported) return
        layoutReported = true
        val tree = StringBuilder()
        describe(row, 0, tree)
        log("$reason$tree")
    }

    private fun describe(view: View, depth: Int, out: StringBuilder) {
        val id = runCatching { view.resources.getResourceEntryName(view.id) }.getOrNull() ?: "-"
        val indent = "  ".repeat(depth)
        out.append("\n$indent${view.javaClass.name} #$id ${view.width} x ${view.height} vis=${view.visibility}")
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) describe(view.getChildAt(i), depth + 1, out)
        }
    }

    private fun ViewGroup.descendants(): Sequence<View> = sequence {
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            yield(child)
            if (child is ViewGroup) yieldAll(child.descendants())
        }
    }

    private fun View.isInside(row: View): Boolean =
        generateSequence(parent) { it.parent }.any { it === row }

    private fun View.dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}

/** Icone a tratto disegnate a codice: le risorse del modulo non sono visibili dentro Impostazioni. */
private abstract class LineDrawable(color: Int, private val size: Int) : Drawable() {
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    /** [unit] è un ventiquattresimo del lato, [cx] e [cy] il centro. */
    protected abstract fun drawLines(canvas: Canvas, unit: Float, cx: Float, cy: Float)

    override fun draw(canvas: Canvas) {
        val unit = min(bounds.width(), bounds.height()) / 24f
        drawLines(canvas, unit, bounds.exactCenterX(), bounds.exactCenterY())
    }

    override fun getIntrinsicWidth() = size
    override fun getIntrinsicHeight() = size
    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter }

    @Deprecated("Richiesto da Drawable")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Di riserva, se [SystemGear] non trova nulla. */
private class GearDrawable(color: Int, size: Int) : LineDrawable(color, size) {
    override fun drawLines(canvas: Canvas, unit: Float, cx: Float, cy: Float) {
        val path = Path()
        for (tooth in 0 until 8) {
            val angle = tooth * PI / 4
            for ((offset, radius) in OUTLINE) {
                val x = cx + (radius * unit * sin(angle + offset)).toFloat()
                val y = cy - (radius * unit * cos(angle + offset)).toFloat()
                if (path.isEmpty) path.moveTo(x, y) else path.lineTo(x, y)
            }
        }
        path.close()
        paint.strokeWidth = 1.8f * unit
        canvas.drawPath(path, paint)
        canvas.drawCircle(cx, cy, 3f * unit, paint)
    }

    private companion object {
        val OUTLINE = listOf(-0.27 to 7.0, -0.17 to 9.6, 0.17 to 9.6, 0.27 to 7.0)
    }
}

/** Tre cursori da equalizzatore, dove la riga ha già il suo ingranaggio. */
private class SlidersDrawable(color: Int, size: Int) : LineDrawable(color, size) {
    override fun drawLines(canvas: Canvas, unit: Float, cx: Float, cy: Float) {
        paint.strokeWidth = 1.5f * unit
        val end = 9f * unit
        val knob = 2.2f * unit
        for ((row, position) in KNOBS) {
            val y = cy + row * unit
            val x = cx + position * unit
            // La linea si ferma al bordo del cursore, che resta vuoto.
            canvas.drawLine(cx - end, y, x - knob, y, paint)
            canvas.drawCircle(x, y, knob, paint)
            canvas.drawLine(x + knob, y, cx + end, y, paint)
        }
    }

    private companion object {
        val KNOBS = listOf(-6.5f to 3.5f, 0f to -3.5f, 6.5f to 2f)
    }
}
