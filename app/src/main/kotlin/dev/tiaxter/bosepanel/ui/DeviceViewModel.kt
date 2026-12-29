package dev.tiaxter.bosepanel.ui

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.tiaxter.bosepanel.BoseDevices
import dev.tiaxter.bosepanel.ProductColor
import dev.tiaxter.bosepanel.R
import dev.tiaxter.bosepanel.SystemActions
import dev.tiaxter.bosepanel.bmap.BmapException
import dev.tiaxter.bosepanel.bmap.BmapLink
import dev.tiaxter.bosepanel.bmap.Fn
import dev.tiaxter.bosepanel.bmap.Frame
import dev.tiaxter.bosepanel.bmap.HeadphonesState
import dev.tiaxter.bosepanel.bmap.LinkStatus
import dev.tiaxter.bosepanel.bmap.Mode
import dev.tiaxter.bosepanel.bmap.Op
import dev.tiaxter.bosepanel.bmap.Peer
import dev.tiaxter.bosepanel.bmap.ShortcutButton
import dev.tiaxter.bosepanel.bmap.VoicePrompts
import dev.tiaxter.bosepanel.bmap.addressBytes
import dev.tiaxter.bosepanel.bmap.bytes
import dev.tiaxter.bosepanel.bmap.notifyPayload
import dev.tiaxter.bosepanel.bmap.readAddress
import dev.tiaxter.bosepanel.bmap.reduce
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Profili audio di Android per queste cuffie; null finché il sistema non risponde. */
data class AudioProfiles(val media: Boolean? = null, val calls: Boolean? = null)

@SuppressLint("MissingPermission")
class DeviceViewModel(app: Application) : AndroidViewModel(app) {

    private val adapter = app.getSystemService(BluetoothManager::class.java).adapter

    /** Le cuffie gestiscono una richiesta alla volta. */
    private val worker = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

    private val _state = MutableStateFlow(HeadphonesState())
    val state: StateFlow<HeadphonesState> = _state

    private val _profiles = MutableStateFlow(AudioProfiles())
    val profiles: StateFlow<AudioProfiles> = _profiles

    private val _device = MutableStateFlow<BluetoothDevice?>(null)
    val device: StateFlow<BluetoothDevice?> = _device

    /** Id dei testi: si traducono al momento di mostrarli. */
    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val messages: SharedFlow<Int> = _messages

    private val saved = app.getSharedPreferences("pannello", Context.MODE_PRIVATE)

    private val _showAllModes = MutableStateFlow(saved.getBoolean(SHOW_ALL_MODES, false))
    val showAllModes: StateFlow<Boolean> = _showAllModes

    /** Sfondo dietro la foto: si cambia toccandola. */
    var photoShape: Int
        get() = saved.getInt(PHOTO_SHAPE, 0)
        set(value) = saved.edit().putInt(PHOTO_SHAPE, value).apply()

    /** Colori scelti, per modello e variante (vedi [colorIds]). */
    private val _colors = MutableStateFlow(
        saved.all.filterKeys { it.startsWith(COLOR) }.mapValues { it.value.toString() },
    )
    val colors: StateFlow<Map<String, String>> = _colors

    @Volatile private var link: BmapLink? = null

    /** Le risposte di una connessione precedente non devono toccare lo stato nuovo. */
    @Volatile private var session = 0
    private val peersQueued = AtomicBoolean(false)
    private val proxies = HashMap<Int, BluetoothProfile>()

    /** Le cuffie possono collegarsi o scollegarsi mentre la schermata è aperta. */
    private val linkChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            @Suppress("DEPRECATION")
            val changed = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
            if (changed == null || changed != _device.value) return
            viewModelScope.launch {
                // Il sistema aggiorna lo stato, e le cuffie i loro servizi, poco dopo l'avviso.
                delay(SETTLE_MS)
                checkLink()
            }
        }
    }

    init {
        val filter = IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED)
        filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        app.registerReceiver(linkChanges, filter)
    }

    fun pairedHeadphones(): List<BluetoothDevice> =
        adapter?.bondedDevices.orEmpty().filter(BoseDevices::isBoseHeadphones)

    /** L'indirizzo arriva da fuori: si accettano solo dispositivi già accoppiati. */
    fun open(address: String) {
        if (_device.value?.address == address) {
            checkLink()
            return
        }
        val target = adapter?.bondedDevices.orEmpty().firstOrNull { it.address == address } ?: return
        _device.value = target
        connect()
        watchProfiles()
    }

    fun connect() {
        val target = _device.value ?: return
        if (BoseDevices.connection(target) == false) {
            goOffline(target)
            return
        }
        link?.close()
        val current = ++session
        _state.value = HeadphonesState(name = target.name)
        viewModelScope.launch(worker) {
            val fresh = BmapLink(
                device = target,
                onFrame = { frame ->
                    if (current == session) {
                        _state.update { it.reduce(frame) }
                        if (frame.fn in PEER_CHANGES) refreshPeers()
                    }
                },
                onLost = { if (current == session) _state.update { it.copy(link = LinkStatus.LOST) } },
            )
            link = fresh
            try {
                fresh.open()
            } catch (e: BmapException) {
                _messages.tryEmit(e.text)
                if (current == session) _state.update { it.copy(link = LinkStatus.FAILED) }
                return@launch
            }
            if (current != session) {
                fresh.close()
                return@launch
            }
            // Prima delle letture, così nessun cambiamento va perso. I modelli che non lo supportano rispondono errore.
            runCatching { fresh.request(Fn.NOTIFY, Op.SETGET, notifyPayload()) }
            // Ogni funzione non supportata risponde con un errore e la sua sezione resta nascosta.
            for (fn in READ_ON_OPEN) runCatching { fresh.request(fn, Op.GET) }
            runCatching { fresh.send(Frame(Fn.ALL_MODES, Op.START)) }
            delay(600)
            if (_state.value.allModes.isEmpty()) {
                // Alcuni modelli non inviano l'elenco: si legge una posizione alla volta.
                for (slot in 0..10) {
                    if (runCatching { fresh.request(Fn.MODE_CONFIG, Op.GET, bytes(slot)) }.isFailure) break
                }
            }
            runCatching { fresh.request(Fn.CURRENT_MODE, Op.GET) }
            _state.update { if (it.link == LinkStatus.CONNECTING) it.copy(link = LinkStatus.READY) else it }
            _state.value.let { Log.i("BosePanel", "prodotto ${it.productId} variante ${it.variant} preferite ${it.favorites}") }
            viewModelScope.launch { refreshProfiles() }
            readPeers(fresh)
        }
    }

    /** Modello e variante restano: servono per la foto. */
    private fun goOffline(target: BluetoothDevice) {
        session++
        link?.close()
        link = null
        _state.update {
            HeadphonesState(
                link = LinkStatus.OFFLINE,
                name = it.name ?: target.name,
                productId = it.productId,
                variant = it.variant,
            )
        }
    }

    private fun checkLink() {
        val target = _device.value ?: return
        when (BoseDevices.connection(target)) {
            false -> if (!_state.value.link.offline) goOffline(target)
            // Durante LINKING ci pensa linkDevice().
            true -> if (_state.value.link == LinkStatus.OFFLINE || _state.value.link == LinkStatus.LINK_FAILED) connect()
            null -> Unit
        }
    }

    /** Chiede al sistema di collegare le cuffie al telefono, poi legge le impostazioni. */
    fun linkDevice() {
        val target = _device.value ?: return
        if (_state.value.link == LinkStatus.LINKING) return
        _state.update { it.copy(link = LinkStatus.LINKING) }
        viewModelScope.launch {
            if (SystemActions.connect(getApplication(), target.address)) {
                repeat(LINK_ATTEMPTS) {
                    delay(500)
                    if (_state.value.link != LinkStatus.LINKING) return@launch
                    if (BoseDevices.connection(target) == true) {
                        delay(SETTLE_MS)
                        connect()
                        return@launch
                    }
                }
            } else {
                _messages.emit(R.string.err_unavailable)
            }
            _state.update { if (it.link == LinkStatus.LINKING) it.copy(link = LinkStatus.LINK_FAILED) else it }
        }
    }

    /** Un dispositivo si è collegato o scollegato dalle cuffie: gli avvisi ravvicinati valgono una sola lettura. */
    private fun refreshPeers() {
        if (_state.value.link != LinkStatus.READY || !peersQueued.compareAndSet(false, true)) return
        viewModelScope.launch(worker) {
            delay(500)
            peersQueued.set(false)
            link?.let(::readPeers)
        }
    }

    private fun readPeers(link: BmapLink) {
        if (_state.value.multipoint == null) return
        runCatching {
            // Primo byte: contatore; poi un indirizzo da 6 byte per dispositivo.
            val list = link.request(Fn.PEERS, Op.GET).payload
            val known = (1..list.size - 6 step 6).map { readAddress(list, it) }.toSet()
            _state.update { it.copy(peers = it.peers.filterKeys(known::contains)) }
            for (start in 1..list.size - 6 step 6) {
                val address = list.copyOfRange(start, start + 6)
                runCatching { link.request(Fn.PEER_INFO, Op.GET, address) }
            }
        }
    }

    fun setShowAllModes(on: Boolean) {
        _showAllModes.value = on
        saved.edit().putBoolean(SHOW_ALL_MODES, on).apply()
    }

    /**
     * Le cuffie uguali condividono la scelta: basta indicare il colore una volta.
     * L'indirizzo serve durante la connessione, prima che le cuffie dicano modello e variante.
     */
    private fun colorIds(state: HeadphonesState): List<String> = buildList {
        if (state.productId != null && state.variant != null) add("$COLOR${state.productId}/${state.variant}")
        _device.value?.let { add(COLOR + it.address) }
    }

    fun savedColor(state: HeadphonesState, colors: Map<String, String>): String? =
        colorIds(state).firstNotNullOfOrNull { colors[it] }

    fun setColor(color: ProductColor) {
        val ids = colorIds(_state.value)
        saved.edit().apply { ids.forEach { putString(it, color.key) } }.apply()
        _colors.update { it + ids.associateWith { color.key } }
    }

    // ---- Impostazioni delle cuffie ----

    /** Si rilegge l'elenco subito prima di scriverlo, perché può essere cambiato dall'app Bose. */
    fun setFavorite(index: Int, on: Boolean) = command {
        it.request(Fn.FAVORITES, Op.GET)
        val current = _state.value.favorites ?: return@command
        if (index in current == on) return@command
        try {
            it.request(Fn.FAVORITES, Op.SETGET, current.with(index, on).encode())
        } catch (e: BmapException) {
            throw if (on) e else BmapException(R.string.err_favorites)
        }
        it.request(Fn.FAVORITES, Op.GET)
    }

    fun selectMode(index: Int) = command {
        it.request(Fn.CURRENT_MODE, Op.START, bytes(index, 0), timeoutMs = 3000)
        it.request(Fn.CURRENT_MODE, Op.GET)
    }

    fun editMode(mode: Mode) = command {
        it.request(Fn.MODE_CONFIG, Op.SETGET, mode.encode())
    }

    fun setDirectNoise(level: Int) {
        val cnc = _state.value.cnc ?: return
        write(Fn.CNC, cnc.max - level, 1)
    }

    fun setAnr(value: Int) = write(Fn.ANR, value)

    fun setEq(values: Map<Int, Int>) = command { link ->
        for ((band, value) in values) link.request(Fn.EQ, Op.SETGET, bytes(value, band))
        link.request(Fn.EQ, Op.GET)
    }

    fun setSidetone(value: Int) = write(Fn.SIDETONE, 1, value)

    fun setShortcut(button: ShortcutButton, action: Int) = write(Fn.BUTTONS, button.id, button.event, action)

    /** Vale subito e fino al prossimo cambio di modalità: la modalità salvata non cambia. */
    fun setLiveSpatial(value: Int) {
        val audio = _state.value.liveAudio ?: return
        write(Fn.LIVE_AUDIO, audio.copy(spatial = value).encode())
    }

    fun connectPeer(peer: Peer) = peerCommand(Fn.PEER_CONNECT, bytes(0) + addressBytes(peer.address))

    fun disconnectPeer(peer: Peer) = peerCommand(Fn.PEER_DISCONNECT, addressBytes(peer.address))

    /** Le cuffie impiegano qualche secondo a collegarsi a un altro dispositivo. */
    private fun peerCommand(fn: Fn, payload: ByteArray) = command {
        try {
            it.request(fn, Op.START, payload, timeoutMs = 10_000)
        } finally {
            readPeers(it)
        }
    }

    fun startPairing() = command {
        it.request(Fn.PAIRING, Op.START, bytes(1), timeoutMs = 3000)
        _messages.tryEmit(R.string.pairing_on)
    }

    fun setMultipoint(on: Boolean) = write(Fn.MULTIPOINT, on.bit)

    fun setAutoPause(on: Boolean) = write(Fn.AUTO_PAUSE, on.bit)

    fun setAutoAnswer(on: Boolean) = write(Fn.AUTO_ANSWER, on.bit)

    fun setAutoAware(on: Boolean) = write(Fn.AUTO_AWARE, on.bit)
    fun setTouch(on: Boolean) = write(Fn.TOUCH, on.bit)

    fun setMotionOff(on: Boolean) = write(Fn.MOTION_OFF, on.bit)

    fun setPrompts(prompts: VoicePrompts) = write(Fn.PROMPTS, prompts.encode())

    fun setAutoOff(minutes: Int) {
        val current = _state.value.autoOff ?: return
        write(Fn.AUTO_OFF, current.copy(minutes = minutes).encode())
    }

    fun setRememberMode(on: Boolean) = write(Fn.REMEMBER_MODE, on.bit)

    fun rename(name: String) = command {
        it.request(Fn.NAME, Op.SETGET, name.toByteArray(Charsets.UTF_8))
        it.request(Fn.NAME, Op.GET)
    }

    fun powerOff(onDone: () -> Unit) = command {
        try {
            it.request(Fn.POWER, Op.START, bytes(0), timeoutMs = 3000)
        } catch (e: BmapException) {
            // Possono spegnersi prima di rispondere: la connessione caduta vale come conferma.
            if (_state.value.link != LinkStatus.LOST && !_state.value.link.offline) throw e
        }
        viewModelScope.launch { onDone() }
    }

    /** Scrive e rilegge: sullo schermo compare solo ciò che le cuffie confermano. */
    private fun write(fn: Fn, vararg payload: Int) = write(fn, bytes(*payload))

    private fun write(fn: Fn, payload: ByteArray) {
        command {
            it.request(fn, Op.SETGET, payload)
            it.request(fn, Op.GET)
        }
    }

    private fun command(block: (BmapLink) -> Unit) {
        viewModelScope.launch(worker) {
            try {
                block(link ?: throw BmapException(R.string.not_connected))
            } catch (e: BmapException) {
                _messages.tryEmit(e.text)
            }
            _state.update { it.copy(revision = it.revision + 1) }
        }
    }

    // ---- Azioni di sistema, eseguite da Impostazioni tramite il modulo ----

    fun disconnect(onDone: () -> Unit) = system(onDone) { SystemActions.disconnect(getApplication(), it) }

    fun unpair(onDone: () -> Unit) = system(onDone) { SystemActions.unpair(getApplication(), it) }

    fun setProfile(profile: Int, on: Boolean) = system(onDone = {
        delay(1500)
        refreshProfiles()
    }) { SystemActions.setProfile(getApplication(), it, profile, on) }

    private fun system(onDone: suspend () -> Unit, action: suspend (String) -> Boolean) {
        val address = _device.value?.address ?: return
        viewModelScope.launch {
            if (action(address)) onDone()
            else _messages.emit(R.string.err_unavailable)
        }
    }

    private fun watchProfiles() {
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                proxies[profile] = proxy
                refreshProfiles()
            }

            override fun onServiceDisconnected(profile: Int) {
                proxies.remove(profile)
            }
        }
        for (profile in intArrayOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET)) {
            if (profile !in proxies) adapter?.getProfileProxy(getApplication(), listener, profile)
        }
    }

    private fun refreshProfiles() {
        val target = _device.value ?: return
        fun active(profile: Int): Boolean? = proxies[profile]?.let {
            it.getConnectionState(target) == BluetoothProfile.STATE_CONNECTED
        }
        _profiles.value = AudioProfiles(active(BluetoothProfile.A2DP), active(BluetoothProfile.HEADSET))
    }

    override fun onCleared() {
        getApplication<Application>().unregisterReceiver(linkChanges)
        link?.close()
        proxies.forEach { (id, proxy) -> adapter?.closeProfileProxy(id, proxy) }
        worker.close()
    }

    private val Boolean.bit: Int get() = if (this) 1 else 0

    private companion object {
        const val SHOW_ALL_MODES = "tutte_le_modalita"
        const val PHOTO_SHAPE = "forma_foto"
        const val COLOR = "colore/"
        const val SETTLE_MS = 1000L

        /** Uno ogni mezzo secondo. */
        const val LINK_ATTEMPTS = 24
        val READ_ON_OPEN = listOf(
            Fn.PRODUCT, Fn.BATTERY, Fn.NAME, Fn.CNC, Fn.ANR, Fn.EQ,
            Fn.SIDETONE, Fn.BUTTONS, Fn.MULTIPOINT, Fn.AUTO_PAUSE, Fn.AUTO_ANSWER, Fn.PROMPTS, Fn.AUTO_OFF, Fn.REMEMBER_MODE, Fn.FAVORITES,
            Fn.AUTO_AWARE, Fn.TOUCH, Fn.MOTION_OFF, Fn.FIRMWARE, Fn.LIVE_AUDIO, Fn.POWER,
        )

        /** Senza PEERS e PEER_INFO, che arrivano anche in risposta alla rilettura. */
        val PEER_CHANGES = setOf(Fn.PEER_CONNECT, Fn.PEER_DISCONNECT)
    }
}
