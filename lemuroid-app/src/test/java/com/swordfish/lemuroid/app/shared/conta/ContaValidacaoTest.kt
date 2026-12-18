package com.swordfish.lemuroid.app.shared.conta

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContaValidacaoTest {
    private val conta = ContaSessao(FakePrefs())

    private fun sessao(token: String = "tok-1") =
        ContaSessao.Sessao(
            token = token,
            emailMascarado = "fu***@exemplo.com",
            origem = ContaSessao.Origem.SENHA,
            snapshot = "a.b.c",
            gravadaEm = 1L,
        )

    /** Responde [status]; [durante] roda no meio da chamada, como um login novo na outra tela. */
    private class ServidorFalso(
        private val status: Int,
        private val json: JSONObject? = null,
        private val durante: () -> Unit = {},
    ) : ContaServidor {
        val tokensValidados = mutableListOf<String>()

        override fun validarSessao(token: String): ContaApi.Resultado {
            tokensValidados += token
            durante()
            return ContaApi.Resultado(status, json)
        }

        override fun entrarComSenha(
            email: String,
            senha: String,
        ) = error("não usado")

        override fun esqueciSenha(email: String) = error("não usado")

        override fun iniciarQr() = error("não usado")

        override fun consultarQr(deviceCode: String) = error("não usado")

        override fun sair(token: String) = error("não usado")
    }

    @Test
    fun semSessaoNaoChamaOServidor() {
        val servidor = ServidorFalso(200)
        assertEquals(ContaValidacao.Desfecho.SEM_SESSAO, ContaValidacao(conta, servidor).validar())
        assertEquals(emptyList<String>(), servidor.tokensValidados)
    }

    @Test
    fun revogadoApagaASessao() {
        conta.gravar(sessao())
        val servidor = ServidorFalso(410, JSONObject().put("error", "revogado"))
        assertEquals(ContaValidacao.Desfecho.REVOGADA, ContaValidacao(conta, servidor).validar())
        assertEquals(listOf("tok-1"), servidor.tokensValidados)
        assertNull(conta.ler())
    }

    @Test
    fun redeEErrosQueNaoSaoRevogacaoMantemASessao() {
        for (status in listOf(0, 401, 429, 500, 503)) {
            conta.gravar(sessao())
            val desfecho = ContaValidacao(conta, ServidorFalso(status)).validar()
            assertEquals("status $status", ContaValidacao.Desfecho.MANTIDA, desfecho)
            assertEquals("status $status", sessao(), conta.ler())
        }
    }

    @Test
    fun tokenTrocadoNoMeioNaoEApagadoPor410() {
        conta.gravar(sessao("velho"))
        val servidor = ServidorFalso(410, durante = { conta.gravar(sessao("novo")) })
        assertEquals(ContaValidacao.Desfecho.MANTIDA, ContaValidacao(conta, servidor).validar())
        assertEquals(listOf("velho"), servidor.tokensValidados)
        assertEquals(sessao("novo"), conta.ler())
    }

    @Test
    fun validaGuardaOSnapshotNovoComOEmailDele() {
        conta.gravar(sessao())
        val payload = base64Url("""{"em":"ci***@novo.com"}""")
        val novo = "h.$payload.s"
        val servidor = ServidorFalso(200, JSONObject().put("snapshot", novo))
        assertEquals(ContaValidacao.Desfecho.VALIDA, ContaValidacao(conta, servidor).validar())
        assertEquals(sessao().copy(snapshot = novo, emailMascarado = "ci***@novo.com"), conta.ler())
    }

    @Test
    fun validaSemSnapshotMantemOAnterior() {
        conta.gravar(sessao())
        assertEquals(ContaValidacao.Desfecho.VALIDA, ContaValidacao(conta, ServidorFalso(200)).validar())
        assertEquals(sessao(), conta.ler())
    }

    @Test
    fun snapshotNaoSobrescreveSessaoTrocadaNoMeio() {
        conta.gravar(sessao("velho"))
        val servidor =
            ServidorFalso(200, JSONObject().put("snapshot", "x.y.z"), durante = { conta.gravar(sessao("novo")) })
        assertEquals(ContaValidacao.Desfecho.VALIDA, ContaValidacao(conta, servidor).validar())
        assertEquals(sessao("novo"), conta.ler())
    }

    private fun base64Url(texto: String): String {
        val alfabeto = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        val bytes = texto.toByteArray(Charsets.UTF_8)
        val saida = StringBuilder()
        var acumulado = 0
        var bits = 0
        for (b in bytes) {
            acumulado = (acumulado shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 6) {
                bits -= 6
                saida.append(alfabeto[(acumulado shr bits) and 0x3F])
            }
        }
        if (bits > 0) saida.append(alfabeto[(acumulado shl (6 - bits)) and 0x3F])
        return saida.toString()
    }
}
