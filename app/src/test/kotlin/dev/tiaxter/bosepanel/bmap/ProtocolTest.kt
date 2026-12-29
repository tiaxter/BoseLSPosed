package dev.tiaxter.bosepanel.bmap

import java.io.ByteArrayInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolTest {

    private fun status(fn: Fn, vararg payload: Int) = Frame(fn, Op.STATUS, bytes(*payload))

    private fun modeFrame(size: Int) = ByteArray(size).also {
        it[0] = 5
        it[2] = 9
        it[3] = 1
        it[4] = 1
        "Ufficio".toByteArray().copyInto(it, 6)
        it[42] = 3
        it[44] = 2
        it[46] = 1
        if (size > 47) it[47] = 1
    }

    @Test
    fun `un pacchetto torna uguale dopo codifica e lettura`() {
        val encoded = Frame(Fn.CURRENT_MODE, Op.START, bytes(2, 0)).encode()
        assertArrayEquals(bytes(31, 3, 5, 2, 2, 0), encoded)
        val read = Frame.read(ByteArrayInputStream(encoded))
        assertEquals(Fn.CURRENT_MODE, read.fn)
        assertArrayEquals(bytes(2, 0), read.payload)
    }

    @Test
    fun `equalizzatore con valori negativi`() {
        val s = HeadphonesState().reduce(status(Fn.EQ, 0xF6, 0x0A, 0x05, 0, 0xF6, 0x0A, 0xFE, 2))
        assertEquals(EqBand(0, -10, 10, 5), s.eq[0])
        assertEquals(-2, s.eq[2]?.value)
    }

    @Test
    fun `batteria delle cuffie e degli auricolari`() {
        assertEquals(80, HeadphonesState().reduce(status(Fn.BATTERY, 0x50, 0xFF, 0xFF, 0)).battery?.main)
        val buds = HeadphonesState().reduce(status(Fn.BATTERY, 80, 0, 0, 1, 85, 0, 0, 2, 45, 0, 0, 3)).battery
        assertEquals(Battery(left = 85, right = 80, case = 45), buds)
    }

    @Test
    fun `modalita da 48 byte si scrive in 40 con altri offset`() {
        val mode = Mode.decode(Frame(Fn.MODE_CONFIG, Op.STATUS, modeFrame(48)))!!
        assertEquals("Ufficio", mode.name)
        assertEquals(7, mode.noiseLevel)
        val out = mode.encode()
        assertEquals(40, out.size)
        assertEquals(9, out[2].toInt())
        assertEquals("Ufficio", String(out, 3, 7))
        assertArrayEquals(bytes(3, 0, 2, 1, 1), out.copyOfRange(35, 40))
    }

    @Test
    fun `modalita da 47 byte si scrive in 39`() {
        val mode = Mode.decode(Frame(Fn.MODE_CONFIG, Op.STATUS, modeFrame(47)))!!
        assertNull(mode.anc)
        assertEquals(39, mode.encode().size)
    }

    @Test
    fun `multipoint e voce guida leggono i bit giusti`() {
        assertEquals(Multipoint(true, true), HeadphonesState().reduce(status(Fn.MULTIPOINT, 7)).multipoint)
        assertFalse(HeadphonesState().reduce(status(Fn.MULTIPOINT, 6)).multipoint!!.enabled)
        assertTrue(HeadphonesState().reduce(status(Fn.PROMPTS, 0x23)).prompts!!.enabled)
        assertEquals(3, HeadphonesState().reduce(status(Fn.PROMPTS, 0x23)).prompts!!.language)
    }

    @Test
    fun `errori e risposte troppo corte non cambiano lo stato`() {
        val s = HeadphonesState()
        assertEquals(s, s.reduce(Frame(Fn.EQ, Op.ERROR, bytes(4))))
        assertEquals(s, s.reduce(status(Fn.SIDETONE, 1)))
    }

    @Test
    fun `voce guida con annuncio della batteria`() {
        val read = HeadphonesState().reduce(status(Fn.PROMPTS, 0xA6, 0, 1, 0x81, 0x5E, 1, 1)).prompts!!
        assertEquals(VoicePrompts(true, 6, battery = true, canToggle = true, languages = 0x1815E), read)
        assertArrayEquals(bytes(0x26, 0), read.copy(battery = false).encode())
        assertArrayEquals(bytes(0x23), VoicePrompts(true, 3).encode())
    }

    @Test
    fun `voce guida che gli auricolari non lasciano cambiare`() {
        // Risposta reale delle QC Ultra 2 Earbuds: ogni scrittura viene accettata e ignorata.
        val read = HeadphonesState().reduce(status(Fn.PROMPTS, 0x0F, 0, 0, 0x81, 2, 0, 0)).prompts!!
        assertFalse(read.canToggle)
        assertNull(read.battery)
        assertEquals(listOf(1, 8, 15), (0..31).filter(read::speaks))
        // Senza i byte della batteria valgono comunque il bit 7 e l'elenco delle lingue.
        val short = HeadphonesState().reduce(status(Fn.PROMPTS, 0x21, 0, 0, 0, 2)).prompts!!
        assertEquals(VoicePrompts(true, 1, battery = null, canToggle = false, languages = 2), short)
        assertTrue(HeadphonesState().reduce(status(Fn.PROMPTS, 0x23)).prompts!!.canToggle)
    }

    @Test
    fun `spegnimento automatico oltre i 255 minuti`() {
        val day = HeadphonesState().reduce(status(Fn.AUTO_OFF, 0xA0, 0, 5)).autoOff!!
        assertEquals(1440, day.minutes)
        assertArrayEquals(bytes(0xA0, 0, 5), day.encode())
        assertArrayEquals(bytes(40), AutoOff(40, wide = false).encode())
    }

    @Test
    fun `le posizioni vuote non compaiono tra le modalita`() {
        val empty = modeFrame(47).also {
            "None".padEnd(7, '\u0000').toByteArray().copyInto(it, 6)
            it[4] = 0
        }
        assertTrue(HeadphonesState().reduce(Frame(Fn.MODE_CONFIG, Op.STATUS, empty)).modes.isEmpty())
    }

    @Test
    fun `preferite lette e riscritte senza perdere le altre posizioni`() {
        val saved = HeadphonesState().reduce(status(Fn.FAVORITES, 0x0A, 0, 7)).favorites!!
        assertTrue(1 in saved)
        assertFalse(3 in saved)
        assertArrayEquals(bytes(0x0A, 0, 5), saved.with(1, false).encode())
        assertArrayEquals(bytes(0x0A, 1, 7), saved.with(8, true).encode())
        assertArrayEquals(bytes(4, 5), HeadphonesState().reduce(status(Fn.FAVORITES, 4, 7)).favorites!!.with(1, false).encode())
    }

    @Test
    fun `la modalita in uso resta visibile anche se non e preferita`() {
        val state = HeadphonesState()
            .reduce(Frame(Fn.MODE_CONFIG, Op.STATUS, modeFrame(48)))
            .reduce(status(Fn.FAVORITES, 0x0A, 0, 1))
        assertTrue(state.favoriteModes.isEmpty())
        assertEquals(1, state.reduce(status(Fn.CURRENT_MODE, 5)).favoriteModes.size)
    }

    @Test
    fun `gli avvisi delle cuffie aggiornano modalita e audio`() {
        // Pacchetti reali delle QC Ultra 2 Earbuds quando si cambia modalità.
        assertArrayEquals(bytes(1, 0x80, 0, 0, 0x37), notifyPayload())
        val s = HeadphonesState(modeIndex = 1).reduce(status(Fn.CURRENT_MODE, 2)).reduce(status(Fn.LIVE_AUDIO, 0, 0, 2, 0, 1))
        assertEquals(2, s.modeIndex)
        assertEquals(LiveAudio(0, 2, 0, 1), s.liveAudio)
        assertArrayEquals(bytes(0, 0, 1, 0, 1), s.liveAudio!!.copy(spatial = 1).encode())
    }

    @Test
    fun `ogni auricolare ha il suo tasto rapido`() {
        val s = HeadphonesState()
            .reduce(status(Fn.BUTTONS, 3, 9, 17, 0, 0x0B, 0x40, 2))
            .reduce(status(Fn.BUTTONS, 4, 9, 14, 0, 0x0B, 0x40, 2))
        assertEquals(listOf(17, 14), listOf(3, 4).map { s.buttons[it]?.action })
        assertEquals(listOf(1, 14, 16, 17, 19), (0..31).filter { (s.buttons[3]!!.supported ushr it) and 1 == 1 })
    }

    @Test
    fun `indirizzo letto e riscritto uguale`() {
        val raw = bytes(0x02, 0xA0, 0xFF, 0x10, 0x00, 0x7F)
        assertArrayEquals(raw, addressBytes(readAddress(raw, 0)))
    }

    @Test
    fun `si spengono solo le cuffie che rispondono alla funzione`() {
        assertTrue(HeadphonesState().reduce(status(Fn.POWER, 1)).hasPower)
        assertFalse(HeadphonesState().reduce(Frame(Fn.POWER, Op.ERROR, bytes(4))).hasPower)
    }

    @Test
    fun `il prodotto comunica anche la variante`() {
        val state = HeadphonesState().reduce(status(Fn.PRODUCT, 0x40, 0x66, 3))
        assertEquals(0x4066, state.productId)
        assertEquals(3, state.variant)
    }
}
