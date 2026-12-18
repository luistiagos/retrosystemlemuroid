package com.swordfish.lemuroid.app.shared.conta

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale
import java.util.concurrent.TimeUnit

class ContaApiTest {
    private lateinit var server: MockWebServer
    private lateinit var api: ContaApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = ContaApi(server.url("/").toString(), "rgs-android", "Xiaomi Redmi A1", "ptbr", OkHttpClient())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun responder(
        codigo: Int,
        corpo: String,
    ) = server.enqueue(MockResponse().setResponseCode(codigo).setBody(corpo))

    @Test
    fun loginMandaCorpoCompletoSemBearer() {
        responder(200, """{"snapshot":"a.b.c","device_token":"tok"}""")
        val r = api.entrarComSenha(" fu@x.com ", "segredo")
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/api/app/account/login", req.path)
        assertNull(req.getHeader("Authorization"))
        assertTrue(req.getHeader("Content-Type")!!.startsWith("application/json"))
        val corpo = JSONObject(req.body.readUtf8())
        assertEquals("rgs-android", corpo.getString("app"))
        assertEquals("Xiaomi Redmi A1", corpo.getString("device_nome"))
        assertEquals("ptbr", corpo.getString("lang"))
        assertEquals("fu@x.com", corpo.getString("email"))
        assertEquals("segredo", corpo.getString("password"))
        assertTrue(r.ok)
        assertEquals("tok", r.texto("device_token"))
    }

    @Test
    fun sessaoEValidadaComBearer() {
        responder(200, """{"snapshot":"a.b.c"}""")
        api.validarSessao("tok-1")
        val req = server.takeRequest()
        assertEquals("/api/app/account/session", req.path)
        assertEquals("Bearer tok-1", req.getHeader("Authorization"))
    }

    @Test
    fun logoutEBearerSoComApp() {
        responder(200, "{}")
        api.sair("tok-1")
        val req = server.takeRequest()
        assertEquals("/api/app/logout", req.path)
        assertEquals("Bearer tok-1", req.getHeader("Authorization"))
        assertEquals("""{"app":"rgs-android"}""", req.body.readUtf8())
    }

    @Test
    fun qrStartEPollUsamOsCaminhosECamposDoBackend() {
        responder(200, """{"device_code":"dc","user_code":"ABCD-EFGH","interval":5}""")
        responder(428, """{"error":"pendente","message":"x"}""")
        assertEquals("dc", api.iniciarQr().texto("device_code"))
        val poll = api.consultarQr("dc")
        val start = server.takeRequest()
        assertEquals("/api/app/device/start", start.path)
        assertEquals("Xiaomi Redmi A1", JSONObject(start.body.readUtf8()).getString("device_nome"))
        val pollReq = server.takeRequest()
        assertEquals("/api/app/device/poll", pollReq.path)
        assertEquals("dc", JSONObject(pollReq.body.readUtf8()).getString("device_code"))
        assertEquals(428, poll.status)
        assertEquals("pendente", poll.erro)
    }

    @Test
    fun esqueciMandaEmail() {
        responder(200, """{"ok":true}""")
        assertTrue(api.esqueciSenha("fu@x.com").ok)
        val req = server.takeRequest()
        assertEquals("/api/app/account/forgot-password", req.path)
        assertEquals("fu@x.com", JSONObject(req.body.readUtf8()).getString("email"))
    }

    @Test
    fun cadaCodigoDeErroChegaComOErrorDoCorpo() {
        val casos =
            listOf(
                401 to "senha_invalida",
                403 to "conta_inativa",
                409 to "primeiro_acesso",
                410 to "revogado",
                429 to "muitas_tentativas",
                503 to "indisponivel",
            )
        for ((codigo, erro) in casos) {
            responder(codigo, """{"error":"$erro","url":"https://area/x"}""")
            val r = api.entrarComSenha("a@b.c", "s")
            assertEquals(codigo, r.status)
            assertEquals(erro, r.erro)
            assertFalse(r.ok)
        }
    }

    @Test
    fun corpoIlegivelMantemOStatusSemJson() {
        responder(502, "<html>bad gateway</html>")
        val r = api.validarSessao("t")
        assertEquals(502, r.status)
        assertNull(r.json)
        assertEquals("", r.erro)
    }

    @Test
    fun redeCaidaViraStatusZeroSemLancar() {
        server.shutdown()
        val r = api.entrarComSenha("a@b.c", "s")
        assertEquals(0, r.status)
        assertNull(r.json)
    }

    @Test
    fun timeoutViraStatusZeroSemLancar() {
        val rapido =
            ContaApi(
                server.url("/").toString(),
                "rgs-android",
                "x",
                "en",
                OkHttpClient.Builder().build(),
            )
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val inicio = System.nanoTime()
        val r = rapido.validarSessao("t")
        assertEquals(0, r.status)
        // O timeout de leitura da conta (15 s) vale mesmo com cliente base sem timeout.
        assertTrue(TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - inicio) < 30)
    }

    @Test
    fun deviceNomeSemRepetirFabricanteECortadoEm80() {
        assertEquals("Xiaomi Redmi A1", ContaApi.deviceNome("Xiaomi", "Redmi A1"))
        assertEquals("MXQ-4K", ContaApi.deviceNome("unknown", "MXQ-4K"))
        assertEquals("motorola moto g86", ContaApi.deviceNome("motorola", "motorola moto g86"))
        assertEquals("Android", ContaApi.deviceNome(null, " "))
        assertEquals(80, ContaApi.deviceNome("A".repeat(50), "B".repeat(50)).length)
    }

    @Test
    fun langPeloLocale() {
        assertEquals("ptbr", ContaApi.lang(Locale("pt", "BR")))
        assertEquals("ptbr", ContaApi.lang(Locale("pt", "PT")))
        assertEquals("es", ContaApi.lang(Locale("es", "ES")))
        assertEquals("en", ContaApi.lang(Locale.US))
        assertEquals("en", ContaApi.lang(Locale.JAPAN))
    }
}
