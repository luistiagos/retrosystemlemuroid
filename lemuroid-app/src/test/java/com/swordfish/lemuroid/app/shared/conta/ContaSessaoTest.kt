package com.swordfish.lemuroid.app.shared.conta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContaSessaoTest {
    private val prefs = FakePrefs()
    private val conta = ContaSessao(prefs)

    private fun sessao(token: String = "tok-1") =
        ContaSessao.Sessao(
            token = token,
            emailMascarado = "fu***@exemplo.com",
            origem = ContaSessao.Origem.QR,
            snapshot = "a.b.c",
            gravadaEm = 1234L,
        )

    @Test
    fun gravaELeAMesmaSessao() {
        conta.gravar(sessao())
        assertEquals(sessao(), conta.ler())
    }

    @Test
    fun chaveAusenteESemSessao() {
        assertNull(conta.ler())
    }

    @Test
    fun jsonCorrompidoESemSessaoSemLancar() {
        prefs.valores[ContaSessao.CHAVE] = "{nao e json"
        assertNull(conta.ler())
    }

    @Test
    fun tokenVazioESemSessao() {
        prefs.valores[ContaSessao.CHAVE] = """{"token":"","email":"x"}"""
        assertNull(conta.ler())
    }

    @Test
    fun origemDesconhecidaCaiEmSenha() {
        prefs.valores[ContaSessao.CHAVE] = """{"token":"t","origem":"outra"}"""
        assertEquals(ContaSessao.Origem.SENHA, conta.ler()?.origem)
    }

    @Test
    fun limparApagaASessao() {
        conta.gravar(sessao())
        assertTrue(conta.limpar())
        assertNull(conta.ler())
    }

    @Test
    fun limparComTokenDeOutraSessaoNaoApaga() {
        conta.gravar(sessao("tok-novo"))
        assertFalse(conta.limpar(tokenEsperado = "tok-velho"))
        assertEquals("tok-novo", conta.ler()?.token)
    }

    @Test
    fun emailDoSnapshotLeOCampoEmDoPayload() {
        // payload {"em":"fu***@exemplo.com","systems":[]} em base64url sem padding
        val payload = "eyJlbSI6ImZ1KioqQGV4ZW1wbG8uY29tIiwic3lzdGVtcyI6W119"
        assertEquals("fu***@exemplo.com", ContaSessao.emailDoSnapshot("eyJhbGciOiJFUzI1NiJ9.$payload.assinatura"))
    }

    @Test
    fun emailDoSnapshotIlegivelEVazio() {
        assertEquals("", ContaSessao.emailDoSnapshot(null))
        assertEquals("", ContaSessao.emailDoSnapshot("sem-pontos"))
        assertEquals("", ContaSessao.emailDoSnapshot("a.!!!.c"))
    }

    @Test
    fun base64UrlDecodeIgualAoPadrao() {
        val textos = listOf("", "a", "ab", "abc", "ação ~?>", "{\"em\":\"x\"}")
        for (t in textos) {
            val codificado =
                java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(t.toByteArray(Charsets.UTF_8))
            assertEquals(t, String(ContaSessao.base64UrlDecode(codificado), Charsets.UTF_8))
        }
    }

    @Test
    fun mascararEmail() {
        assertEquals("fu***@exemplo.com", ContaSessao.mascarar(" fulano@exemplo.com "))
        assertEquals("a***@x.com", ContaSessao.mascarar("a@x.com"))
        assertEquals("", ContaSessao.mascarar("sem-arroba"))
    }
}
