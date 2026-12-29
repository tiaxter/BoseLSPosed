package dev.tiaxter.bosepanel.bmap

import androidx.annotation.StringRes
import java.io.EOFException
import java.io.InputStream

/** Operatori BMAP. SET (0) richiede l'autenticazione Bose: qui si usano solo GET, SETGET e START. */
object Op {
    const val GET = 1
    const val SETGET = 2
    const val STATUS = 3
    const val ERROR = 4
    const val START = 5
    const val RESULT = 6
    const val PROCESSING = 7
}

/** Funzione BMAP: blocco + numero. */
data class Fn(val block: Int, val id: Int) {
    companion object {
        val VERSION = Fn(0, 1)
        val PRODUCT = Fn(0, 3)
        val FIRMWARE = Fn(0, 5)
        val NAME = Fn(1, 2)
        val PROMPTS = Fn(1, 3)
        val AUTO_OFF = Fn(1, 4)
        val CNC = Fn(1, 5)
        val ANR = Fn(1, 6)
        val EQ = Fn(1, 7)
        val BUTTONS = Fn(1, 9)
        val MULTIPOINT = Fn(1, 10)
        val SIDETONE = Fn(1, 11)
        val MOTION_OFF = Fn(1, 20)
        val AUTO_PAUSE = Fn(1, 24)
        val AUTO_ANSWER = Fn(1, 27)
        val AUTO_AWARE = Fn(1, 29)
        val TOUCH = Fn(1, 34)
        val BATTERY = Fn(2, 2)
        val PEER_CONNECT = Fn(4, 1)
        val PEER_DISCONNECT = Fn(4, 2)
        val PEERS = Fn(4, 4)
        val PEER_INFO = Fn(4, 5)
        val PAIRING = Fn(4, 8)
        val POWER = Fn(7, 4)
        val NOTIFY = Fn(9, 2)
        val ALL_MODES = Fn(31, 1)
        val CURRENT_MODE = Fn(31, 3)
        val REMEMBER_MODE = Fn(31, 5)
        val MODE_CONFIG = Fn(31, 6)
        val FAVORITES = Fn(31, 8)
        val LIVE_AUDIO = Fn(31, 10)
    }
}

/** [text] è quello da mostrare, nella lingua del telefono. */
class BmapException(@param:StringRes val text: Int) : Exception()

/** Pacchetto: blocco, funzione, operatore (4 bit bassi), lunghezza, dati. */
class Frame(val fn: Fn, val op: Int, val payload: ByteArray = ByteArray(0)) {

    fun u(index: Int): Int = payload[index].toInt() and 0xFF

    fun encode(): ByteArray {
        require(payload.size <= 255) { "Payload troppo lungo" }
        return byteArrayOf(fn.block.toByte(), fn.id.toByte(), op.toByte(), payload.size.toByte()) + payload
    }

    companion object {
        /** Legge un pacchetto; blocca finché non è completo. */
        fun read(input: InputStream): Frame {
            val head = input.exactly(4)
            val size = head[3].toInt() and 0xFF
            return Frame(
                fn = Fn(head[0].toInt() and 0xFF, head[1].toInt() and 0xFF),
                op = head[2].toInt() and 0x0F,
                payload = input.exactly(size),
            )
        }

        private fun InputStream.exactly(count: Int): ByteArray {
            val out = ByteArray(count)
            var done = 0
            while (done < count) {
                val n = read(out, done, count - done)
                if (n < 0) throw EOFException()
                done += n
            }
            return out
        }
    }
}

fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }
