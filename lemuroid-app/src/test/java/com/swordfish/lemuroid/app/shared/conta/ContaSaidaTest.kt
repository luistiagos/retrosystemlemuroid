package com.swordfish.lemuroid.app.shared.conta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContaSaidaTest {
    private val conta = ContaSessao(FakePrefs())

    private class ServidorFalso(private val status: Int) : ContaServidor {
        val logouts = mutableListOf<String>()

        override fun sair(token: String): ContaApi.Resultado {
            logouts += token
            return ContaApi.Resultado(status, null)
        }

        override fun entrarComSenha(
            email: String,
            senha: String,
        ) = error("não usado")

        override fun esqueciSenha(email: String) = error("não usado")

        override fun validarSessao(token: String) = error("não usado")

        override fun iniciarQr() = error("não usado")

        override fun consultarQr(deviceCode: String) = error("não usado")
    }

    private fun entrar() =
        conta.gravar(ContaSessao.Sessao("tok-1", "fu***@x.com", ContaSessao.Origem.SENHA, "a.b.c", 1L))

    @Test
    fun sairApagaASessaoEAvisaOServidorComOToken() {
        entrar()
        val servidor = ServidorFalso(200)
        val saida = ContaSaida(conta, servidor)

        val token = saida.limparLocal()
        assertEquals("tok-1", token)
        // A sessão some antes de qualquer rede.
        assertNull(conta.ler())
        assertEquals(emptyList<String>(), servidor.logouts)

        assertEquals(200, saida.avisarServidor(token!!))
        assertEquals(listOf("tok-1"), servidor.logouts)
    }

    @Test
    fun redeCaidaNoLogoutNaoDevolveASessao() {
        entrar()
        val saida = ContaSaida(conta, ServidorFalso(0))
        val token = saida.limparLocal()
        assertEquals(0, saida.avisarServidor(token!!))
        assertNull(conta.ler())
    }

    @Test
    fun semSessaoNaoHaTokenParaAvisar() {
        assertNull(ContaSaida(conta, ServidorFalso(200)).limparLocal())
        assertNull(conta.ler())
    }
}
