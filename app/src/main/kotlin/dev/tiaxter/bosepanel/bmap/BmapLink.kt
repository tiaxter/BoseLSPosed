package dev.tiaxter.bosepanel.bmap

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import androidx.annotation.StringRes
import dev.tiaxter.bosepanel.R
import java.io.IOException
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Connessione BMAP su RFCOMM. Tutti i pacchetti ricevuti passano da [onFrame];
 * [request] in più aspetta la risposta alla propria funzione.
 */
@SuppressLint("MissingPermission")
class BmapLink(
    private val device: BluetoothDevice,
    private val onFrame: (Frame) -> Unit,
    private val onLost: () -> Unit,
) {
    private class Pending(val fn: Fn) {
        val answer = CompletableFuture<Frame>()
    }

    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var pending: Pending? = null
    @Volatile private var closed = false
    @Volatile private var ready = false

    /** Prova i servizi noti e poi i canali fissi. Un canale vale solo se risponde davvero in BMAP. */
    fun open() {
        val attempts = buildList<() -> BluetoothSocket> {
            add { device.createRfcommSocketToServiceRecord(BMAP_UUID) }
            add { device.createRfcommSocketToServiceRecord(SPP_UUID) }
            for (channel in intArrayOf(8, 2, 9, 1)) add { channelSocket(channel) }
        }
        for (attempt in attempts) {
            if (closed) break
            val candidate = try {
                attempt()
            } catch (_: Exception) {
                continue
            }
            try {
                candidate.connect()
                if (closed) throw IOException()
                socket = candidate
                startReader(candidate)
                probe()
                ready = true
                return
            } catch (_: Exception) {
                socket = null
                candidate.closeQuietly()
            }
        }
        throw BmapException(R.string.not_responding)
    }

    /** Anche un ERROR è una risposta BMAP valida: conta solo che qualcuno risponda. */
    private fun probe() {
        exchange(Frame(Fn.VERSION, Op.GET), 1500)
    }

    fun request(fn: Fn, op: Int, payload: ByteArray = ByteArray(0), timeoutMs: Long = 1500): Frame {
        val answer = exchange(Frame(fn, op, payload), timeoutMs)
        if (answer.op == Op.ERROR) {
            val code = if (answer.payload.isEmpty()) -1 else answer.u(0)
            throw BmapException(errorText(code))
        }
        return answer
    }

    /** Invio senza attesa, per i comandi a cui le cuffie rispondono con molti pacchetti. */
    @Synchronized
    fun send(frame: Frame) {
        val out = socket?.outputStream ?: throw BmapException(R.string.not_connected)
        try {
            out.write(frame.encode())
            out.flush()
        } catch (_: IOException) {
            throw BmapException(R.string.connection_lost)
        }
    }

    @Synchronized
    private fun exchange(frame: Frame, timeoutMs: Long): Frame {
        val waiting = Pending(frame.fn)
        pending = waiting
        try {
            send(frame)
            return waiting.answer.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            throw BmapException(R.string.not_responding)
        } finally {
            pending = null
        }
    }

    private fun startReader(source: BluetoothSocket) {
        val reader = Thread({
            try {
                val input = source.inputStream
                while (true) {
                    val frame = Frame.read(input)
                    onFrame(frame)
                    val waiting = pending
                    if (waiting != null && waiting.fn == frame.fn && frame.op != Op.PROCESSING) {
                        waiting.answer.complete(frame)
                    }
                }
            } catch (_: Exception) {
                source.closeQuietly()
                if (socket === source && ready && !closed) onLost()
            }
        }, "bmap-reader")
        reader.isDaemon = true
        reader.start()
    }

    @SuppressLint("DiscouragedPrivateApi")
    private fun channelSocket(channel: Int): BluetoothSocket =
        BluetoothDevice::class.java
            .getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            .invoke(device, channel) as BluetoothSocket

    fun close() {
        closed = true
        socket?.closeQuietly()
        socket = null
    }

    private fun BluetoothSocket.closeQuietly() {
        try {
            close()
        } catch (_: IOException) {
        }
    }

    @StringRes
    private fun errorText(code: Int): Int = when (code) {
        3, 4 -> R.string.err_unsupported
        5 -> R.string.only_bose_app
        else -> R.string.err_refused
    }

    companion object {
        val BMAP_UUID: UUID = UUID.fromString("00000000-deca-fade-deca-deafdecacaff")
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
    }
}
