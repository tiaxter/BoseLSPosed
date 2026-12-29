package dev.tiaxter.bosepanel.bmap

enum class LinkStatus {
    CONNECTING, READY, FAILED, LOST,

    /** Cuffie scollegate dal telefono; connessione chiesta al sistema; connessione non riuscita. */
    OFFLINE, LINKING, LINK_FAILED;

    val offline: Boolean get() = this >= OFFLINE
}

data class Battery(
    val main: Int? = null,
    val left: Int? = null,
    val right: Int? = null,
    val case: Int? = null,
)

/**
 * Una modalità audio. Attenzione: gli offset in lettura e in scrittura sono diversi, e i modelli
 * con lettura da 47 byte non hanno il campo ANC (scrittura da 39 byte invece di 40).
 */
data class Mode(
    val index: Int,
    val name: String,
    val editable: Boolean,
    val configured: Boolean,
    val prompt: Int,
    /** 0 = cancellazione massima, 10 = minima. */
    val rawCnc: Int,
    val spatial: Int,
    val wind: Boolean,
    val anc: Int?,
) {
    /** Livello mostrato all'utente: 10 = cancellazione massima. */
    val noiseLevel: Int get() = 10 - rawCnc

    fun encode(): ByteArray {
        val out = ByteArray(if (anc == null) 39 else 40)
        out[0] = index.toByte()
        out[1] = (prompt shr 8).toByte()
        out[2] = prompt.toByte()
        val text = name.toByteArray(Charsets.UTF_8)
        text.copyInto(out, 3, 0, minOf(text.size, 32))
        out[35] = rawCnc.toByte()
        out[36] = 0 // autoCNC: le cuffie rifiutano 1
        out[37] = spatial.toByte()
        out[38] = if (wind) 1 else 0
        if (anc != null) out[39] = anc.toByte()
        return out
    }

    companion object {
        fun decode(f: Frame): Mode? {
            if (f.payload.size < 47) return null
            return Mode(
                index = f.u(0),
                prompt = (f.u(1) shl 8) or f.u(2),
                editable = f.u(3) != 0,
                configured = f.u(4) != 0,
                name = String(f.payload, 6, 32, Charsets.UTF_8).substringBefore('\u0000').trim(),
                rawCnc = f.u(42).coerceIn(0, 10),
                spatial = f.u(44),
                wind = f.u(46) != 0,
                anc = if (f.payload.size >= 48) f.u(47) else null,
            )
        }
    }
}

/**
 * Modalità preferite, quelle che si scorrono dai comandi delle cuffie: un bit per posizione.
 * [slots] e [width] vanno rimandati identici, e la scrittura sostituisce l'intero elenco.
 */
data class Favorites(val slots: Int, val mask: Int, val width: Int) {
    operator fun contains(index: Int): Boolean = (mask ushr index) and 1 == 1

    fun with(index: Int, on: Boolean): Favorites =
        copy(mask = if (on) mask or (1 shl index) else mask and (1 shl index).inv())

    fun encode(): ByteArray =
        bytes(slots, *IntArray(width) { mask ushr (8 * (width - 1 - it)) })
}

/** Cancellazione del rumore diretta [1.5], per i modelli senza modalità. */
data class DirectCnc(val steps: Int, val raw: Int) {
    val max: Int get() = steps - 1
    val level: Int get() = max - raw
}

data class EqBand(val id: Int, val min: Int, val max: Int, val value: Int)

data class ShortcutButton(val id: Int, val event: Int, val action: Int, val supported: Int)

/** Audio in uso adesso [31.10]: può differire da quello salvato nella modalità. */
data class LiveAudio(val rawCnc: Int, val spatial: Int, val wind: Int, val anc: Int) {
    // Il secondo byte è autoCNC: le cuffie rifiutano 1.
    fun encode(): ByteArray = bytes(rawCnc, 0, spatial, wind, anc)
}

/**
 * Attiva gli aggiornamenti spontanei [9.2] per i blocchi usati dal pannello, un bit per blocco.
 * Senza, le cuffie non avvisano di ciò che cambia dai loro comandi.
 */
fun notifyPayload(): ByteArray {
    val mask = listOf(0, 1, 2, 4, 5, 31).fold(0) { bits, block -> bits or (1 shl block) }
    return bytes(1, mask ushr 24, mask ushr 16, mask ushr 8, mask)
}

/**
 * [battery] è null sui modelli che non annunciano la batteria all'accensione.
 * I modelli recenti dichiarano cosa si può cambiare: il resto lo accettano senza errori ma lo ignorano.
 */
data class VoicePrompts(
    val enabled: Boolean,
    val language: Int,
    val battery: Boolean? = null,
    val canToggle: Boolean = true,
    /** Un bit per lingua; null se le cuffie non mandano l'elenco. */
    val languages: Int? = null,
) {
    fun speaks(code: Int): Boolean = languages == null || (languages ushr code) and 1 == 1

    fun encode(): ByteArray {
        val first = (if (enabled) 0x20 else 0) or language
        return if (battery == null) bytes(first) else bytes(first, if (battery) 1 else 0)
    }
}

/** I modelli recenti usano 3 byte (basso, 0, alto), gli altri uno solo. */
data class AutoOff(val minutes: Int, val wide: Boolean) {
    fun encode(): ByteArray = if (wide) bytes(minutes, 0, minutes shr 8) else bytes(minutes)
}

data class Multipoint(val enabled: Boolean, val canChange: Boolean)

data class Peer(val address: String, val name: String, val connected: Boolean, val self: Boolean)

/** Stato completo. Un campo null significa che le cuffie non hanno (ancora) risposto a quella funzione. */
data class HeadphonesState(
    val link: LinkStatus = LinkStatus.CONNECTING,
    /** Cambia dopo ogni scrittura: i controlli si riallineano al valore reale. */
    val revision: Int = 0,
    val productId: Int? = null,
    /** Variante del prodotto: con ogni probabilità il colore. */
    val variant: Int? = null,
    val name: String? = null,
    val battery: Battery? = null,
    val allModes: Map<Int, Mode> = emptyMap(),
    val modeIndex: Int? = null,
    val favorites: Favorites? = null,
    val cnc: DirectCnc? = null,
    val anr: Int? = null,
    val eq: Map<Int, EqBand> = emptyMap(),
    val sidetone: Int? = null,
    /** Gli auricolari hanno un tasto rapido per lato. */
    val buttons: Map<Int, ShortcutButton> = emptyMap(),
    val multipoint: Multipoint? = null,
    val peers: Map<String, Peer> = emptyMap(),
    val autoPause: Boolean? = null,
    val autoAnswer: Boolean? = null,
    val autoAware: Boolean? = null,
    val touch: Boolean? = null,
    val motionOff: Boolean? = null,
    val firmware: String? = null,
    /** Le cuffie rispondono alla funzione di accensione, quindi si possono spegnere da qui. */
    val hasPower: Boolean = false,
    val liveAudio: LiveAudio? = null,
    val prompts: VoicePrompts? = null,
    val autoOff: AutoOff? = null,
    val rememberMode: Boolean? = null,
) {
    val modes: List<Mode>
        get() = allModes.values
            .filter { it.name.isNotEmpty() && it.name != "None" && (it.configured || !it.editable || it.index == modeIndex) }
            .sortedBy { it.index }

    /** Le preferite, più quella in uso: non deve mai sparire dallo schermo. */
    val favoriteModes: List<Mode>
        get() = favorites?.let { saved -> modes.filter { it.index in saved || it.index == modeIndex } } ?: modes

    val mode: Mode? get() = modeIndex?.let(allModes::get)
}

/** Applica un pacchetto ricevuto, che sia una risposta o una notifica spontanea delle cuffie. */
fun HeadphonesState.reduce(f: Frame): HeadphonesState {
    if (f.op != Op.STATUS && f.op != Op.RESULT) return this
    if (f.payload.isEmpty()) return this
    return try {
        merge(f)
    } catch (_: IndexOutOfBoundsException) {
        this // risposta più corta del previsto: meglio nascondere la voce che mostrare dati sbagliati
    }
}

private fun HeadphonesState.merge(f: Frame): HeadphonesState = when (f.fn) {
    Fn.PRODUCT -> copy(
        productId = (f.u(0) shl 8) or f.u(1),
        variant = if (f.payload.size >= 3) f.u(2) else null,
    )
    Fn.NAME -> {
        // In lettura il primo byte è un flag.
        val text = String(f.payload, 1, f.payload.size - 1, Charsets.UTF_8).trim('\u0000', ' ')
        if (text.isEmpty()) this else copy(name = text)
    }
    Fn.PROMPTS -> {
        // Come nell'app Bose: stato (bit 7 modificabile, 6 lingua predefinita, 5 attivo, 0-4 lingua),
        // lingue disponibili (4 byte) e, solo su alcuni modelli, annuncio batteria supportato e attivo.
        val detailed = f.payload.size >= 5
        val battery = f.payload.size == 7 && f.u(5) and 1 != 0
        copy(
            prompts = VoicePrompts(
                enabled = f.u(0) and 0x20 != 0,
                language = f.u(0) and 0x1F,
                battery = if (battery) f.u(6) and 1 != 0 else null,
                canToggle = !detailed || f.u(0) and 0x80 != 0,
                languages = if (detailed) (f.u(1) shl 24) or (f.u(2) shl 16) or (f.u(3) shl 8) or f.u(4) else null,
            ),
        )
    }
    Fn.AUTO_OFF -> {
        val wide = f.payload.size >= 3
        copy(autoOff = AutoOff(if (wide) f.u(0) or (f.u(2) shl 8) else f.u(0), wide))
    }
    Fn.REMEMBER_MODE -> copy(rememberMode = f.u(0) != 0)
    Fn.CNC -> if (f.u(0) < 2) this else copy(cnc = DirectCnc(f.u(0), f.u(1).coerceIn(0, f.u(0) - 1)))
    Fn.ANR -> copy(anr = f.u(0))
    Fn.EQ -> copy(eq = eq + readEq(f).associateBy { it.id })
    Fn.BUTTONS -> copy(
        buttons = buttons + (f.u(0) to ShortcutButton(
            id = f.u(0),
            event = f.u(1),
            action = f.u(2),
            supported = if (f.payload.size >= 7) {
                (f.u(3) shl 24) or (f.u(4) shl 16) or (f.u(5) shl 8) or f.u(6)
            } else {
                0
            },
        )),
    )
    Fn.MULTIPOINT -> {
        val bits = f.u(0)
        if (bits and 0x02 == 0) copy(multipoint = null)
        else copy(multipoint = Multipoint(bits and 0x01 != 0, bits and 0x04 != 0))
    }
    Fn.SIDETONE -> copy(sidetone = f.u(1))
    Fn.AUTO_PAUSE -> copy(autoPause = f.u(0) != 0)
    Fn.AUTO_ANSWER -> copy(autoAnswer = f.u(0) != 0)
    Fn.AUTO_AWARE -> copy(autoAware = f.u(0) != 0)
    // L'app Bose la chiama "DisableCaptouch", ma 1 vuol dire touch attivo.
    Fn.TOUCH -> copy(touch = f.u(0) and 1 == 1)
    Fn.MOTION_OFF -> copy(motionOff = f.u(0) != 0)
    Fn.POWER -> copy(hasPower = true)
    Fn.FIRMWARE -> copy(firmware = String(f.payload, Charsets.UTF_8).trim('\u0000', ' ').substringBefore('+'))
    Fn.LIVE_AUDIO -> copy(liveAudio = LiveAudio(f.u(0), f.u(2), f.u(3), f.u(4)))
    Fn.BATTERY -> copy(battery = readBattery(f))
    Fn.PEER_INFO -> {
        val address = readAddress(f.payload, 0)
        val status = f.u(6)
        val start = if (status and 0x04 != 0) 10 else 9 // un byte in più per i dispositivi Bose
        val peerName = String(f.payload, start, f.payload.size - start, Charsets.UTF_8).trim('\u0000', ' ')
        copy(peers = peers + (address to Peer(address, peerName, status and 0x01 != 0, status and 0x02 != 0)))
    }
    // 0xFF: modalità attiva modificata al volo, l'indice resta quello noto.
    Fn.CURRENT_MODE -> if (f.u(0) == 0xFF) this else copy(modeIndex = f.u(0))
    Fn.FAVORITES -> {
        val width = f.payload.size - 1
        if (width !in 1..4) this
        else copy(favorites = Favorites(f.u(0), (1..width).fold(0) { mask, i -> (mask shl 8) or f.u(i) }, width))
    }
    Fn.MODE_CONFIG -> Mode.decode(f)?.let { copy(allModes = allModes + (it.index to it)) } ?: this
    else -> this
}

private fun readEq(f: Frame): List<EqBand> =
    (0..f.payload.size - 4 step 4).map { i ->
        EqBand(id = f.u(i + 3), min = f.payload[i].toInt(), max = f.payload[i + 1].toInt(), value = f.payload[i + 2].toInt())
    }

private fun readBattery(f: Frame): Battery {
    if (f.payload.size < 4) return Battery(main = f.u(0))
    var out = Battery()
    for (i in 0..f.payload.size - 4 step 4) {
        val level = f.u(i).takeIf { it <= 100 } ?: continue
        out = when (f.u(i + 3)) {
            1 -> out.copy(right = level)
            2 -> out.copy(left = level)
            3 -> out.copy(case = level)
            else -> out.copy(main = level)
        }
    }
    return out
}

fun readAddress(data: ByteArray, offset: Int): String =
    (0 until 6).joinToString(":") { "%02X".format(data[offset + it].toInt() and 0xFF) }

fun addressBytes(address: String): ByteArray =
    address.split(':').map { it.toInt(16).toByte() }.toByteArray()
