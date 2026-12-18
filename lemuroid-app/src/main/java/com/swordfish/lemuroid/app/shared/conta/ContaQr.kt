package com.swordfish.lemuroid.app.shared.conta

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.nayuki.qrcodegen.QrCode

/** QR gerado no aparelho: o código de ativação nunca passa por serviço de terceiros. */
object ContaQr {
    /** Margem branca exigida pela norma para a câmera achar o código. */
    private const val MARGEM = 4

    /** Pixels ARGB do QR (um por módulo, com a margem), linha a linha, e o lado do quadrado. */
    fun pixels(texto: String): Pair<IntArray, Int> {
        val qr = QrCode.encodeText(texto, QrCode.Ecc.MEDIUM)
        val lado = qr.size + 2 * MARGEM
        val pixels =
            IntArray(lado * lado) { i ->
                // Fora do código o getModule devolve false: a margem sai branca.
                if (qr.getModule(i % lado - MARGEM, i / lado - MARGEM)) Color.BLACK else Color.WHITE
            }
        return pixels to lado
    }

    /** Um pixel por módulo: quem desenha amplia com `FilterQuality.None`. */
    fun imagem(texto: String): ImageBitmap {
        val (pixels, lado) = pixels(texto)
        return Bitmap.createBitmap(pixels, lado, lado, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}
