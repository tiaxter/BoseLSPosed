package dev.tiaxter.bosepanel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoseDevicesTest {

    private fun named(name: String) = BoseDevices.product(null, name)

    @Test
    fun `le generazioni si distinguono dal nome`() {
        assertEquals("QC Ultra 2 Earbuds", named("Bose QC Ultra 2 Earbuds").name)
        assertEquals("QC Ultra Earbuds", named("Bose QC Ultra Earbuds").name)
        assertTrue(named("Bose QC Ultra 2 Earbuds").earbuds)
        assertEquals("QC Ultra Headphones", named("Bose QC Ultra Headphones").name)
        assertEquals("QC Ultra 2 Headphones", named("Bose QC Ultra 2 Headphones").name)
    }

    @Test
    fun `nomi abbreviati ed estesi coincidono`() {
        assertEquals("QuietComfort 45", named("Bose QC45").name)
        assertEquals("QC Earbuds II", named("Bose QC Earbuds II").name)
        assertEquals("QuietComfort Headphones", named("Bose QC Headphones").name)
    }

    @Test
    fun `un nome sconosciuto resta senza foto`() {
        assertNull(named("Cuffie di Jerry").photo)
    }

    private val earbuds = BoseDevices.product(16482, null)
    private val headphones = BoseDevices.product(16486, null)

    @Test
    fun `una variante nota dà il suo colore`() {
        val expected = listOf("black", "white_smoke", "deep_plum", "midnight_violet", "desert_gold")
        assertEquals(expected, (1..5).map { earbuds.shownColor(null, it)?.key })
        assertEquals("lunar_blue", headphones.shownColor(null, 5)?.key)
        assertEquals("deep_plum", headphones.shownColor(null, 6)?.key)
    }

    @Test
    fun `ogni variante porta a un colore con la foto`() {
        for (product in listOf(earbuds, headphones)) {
            assertEquals(product.colors.map { it.key }.toSet(), product.variants.values.toSet())
        }
    }

    @Test
    fun `una variante sconosciuta o senza foto non si indovina`() {
        for ((product, variant) in listOf(earbuds to 99, headphones to 4)) {
            assertNull(product.knownColor(null, variant))
            assertEquals("black", product.shownColor(null, variant)?.key)
        }
    }

    @Test
    fun `senza variante si mostra il primo colore`() {
        assertNull(earbuds.knownColor(null, null))
        assertEquals("black", earbuds.shownColor(null, null)?.key)
    }

    @Test
    fun `la scelta dell'utente vince sul colore riconosciuto`() {
        assertEquals("desert_gold", earbuds.knownColor("desert_gold", 3)?.key)
        assertEquals("desert_gold", earbuds.shownColor("desert_gold", 3)?.key)
    }

    @Test
    fun `una scelta non più valida lascia il colore riconosciuto`() {
        assertEquals("deep_plum", earbuds.shownColor("sandstone", 3)?.key)
    }

    @Test
    fun `i modelli con una sola foto non hanno colori`() {
        assertNull(BoseDevices.product(16498, null).shownColor(null, 2))
    }
}
