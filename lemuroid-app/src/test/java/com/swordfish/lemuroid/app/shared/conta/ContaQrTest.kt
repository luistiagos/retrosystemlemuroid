package com.swordfish.lemuroid.app.shared.conta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContaQrTest {
    private val preto = 0xFF000000.toInt()
    private val branco = 0xFFFFFFFF.toInt()

    @Test
    fun temMargemBrancaEMarcadorNoCanto() {
        val (pixels, lado) = ContaQr.pixels("https://digitalmemberarea.digitalstoregames.com/ativar?code=K7QX-M2PA")
        assertEquals(lado * lado, pixels.size)
        for (i in 0 until lado) {
            for (m in 0 until 4) {
                assertEquals(branco, pixels[m * lado + i])
                assertEquals(branco, pixels[i * lado + m])
                assertEquals(branco, pixels[(lado - 1 - m) * lado + i])
            }
        }
        // Primeira linha do marcador: 7 módulos pretos e 1 branco de separação.
        for (x in 4 until 11) assertEquals(preto, pixels[4 * lado + x])
        assertEquals(branco, pixels[4 * lado + 11])
        assertTrue(lado <= 45)
    }
}
