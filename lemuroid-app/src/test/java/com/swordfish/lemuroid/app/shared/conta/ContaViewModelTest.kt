package com.swordfish.lemuroid.app.shared.conta

import com.swordfish.lemuroid.app.shared.conta.ContaViewModel.Mensagem
import com.swordfish.lemuroid.app.shared.conta.ContaViewModel.Modo
import com.swordfish.lemuroid.app.shared.conta.ContaViewModel.Qr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ContaViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val sessao = ContaSessao(FakePrefs())
    private val servidor = ServidorFalso()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun teste(corpo: suspend TestScope.(ContaViewModel) -> Unit) =
        runTest(dispatcher) {
            corpo(ContaViewModel(servidor, sessao, false, dispatcher) { currentTime })
        }

    private fun ContaViewModel.preencher() {
        email = " fulano@x.com "
        senha = "segredo"
    }

    // -------------------------------------------------------------- e-mail e senha

    @Test
    fun loginOkGravaASessaoEConclui() =
        teste { vm ->
            servidor.login = { r(200, """{"snapshot":"s","device_token":"tok"}""") }
            vm.preencher()
            vm.entrar()
            assertTrue(vm.estado.value.enviando)
            advanceUntilIdle()
            assertTrue(vm.concluido.value)
            val gravada = sessao.ler()!!
            assertEquals("tok", gravada.token)
            assertEquals("fu***@x.com", gravada.emailMascarado)
            assertEquals(ContaSessao.Origem.SENHA, gravada.origem)
            assertEquals("", vm.senha)
        }

    @Test
    fun cadaErroDoLoginTemASuaFrase() =
        teste { vm ->
            vm.preencher()
            val casos =
                mapOf(
                    0 to Mensagem.REDE,
                    400 to Mensagem.PREENCHER,
                    401 to Mensagem.SENHA,
                    403 to Mensagem.INATIVA,
                    429 to Mensagem.LIMITE,
                    500 to Mensagem.INDISPONIVEL,
                    503 to Mensagem.INDISPONIVEL,
                )
            casos.forEach { (status, mensagem) ->
                servidor.login = { r(status) }
                vm.entrar()
                advanceUntilIdle()
                assertEquals("status $status", mensagem, vm.estado.value.mensagem)
                assertFalse(vm.estado.value.enviando)
            }
            assertNull(sessao.ler())
            assertFalse(vm.concluido.value)
        }

    @Test
    fun respostaOkSemTokenNaoEntra() =
        teste { vm ->
            servidor.login = { r(200, """{"snapshot":"s"}""") }
            vm.preencher()
            vm.entrar()
            advanceUntilIdle()
            assertEquals(Mensagem.INDISPONIVEL, vm.estado.value.mensagem)
            assertNull(sessao.ler())
        }

    @Test
    fun camposVaziosNaoChamamOServidor() =
        teste { vm ->
            vm.email = "a@b.c"
            vm.entrar()
            advanceUntilIdle()
            assertEquals(Mensagem.PREENCHER, vm.estado.value.mensagem)
            assertEquals(0, servidor.logins)
        }

    @Test
    fun entrarDuasVezesMandaUmPedidoSo() =
        teste { vm ->
            servidor.login = { r(401) }
            vm.preencher()
            vm.entrar()
            vm.entrar()
            advanceUntilIdle()
            assertEquals(1, servidor.logins)
        }

    @Test
    fun primeiroAcessoAbreAPaginaESemNavegadorMostraOEndereco() =
        teste { vm ->
            servidor.login = { r(409, """{"error":"primeiro_acesso","url":"https://area/criar"}""") }
            vm.preencher()
            vm.entrar()
            advanceUntilIdle()
            assertEquals("https://area/criar", vm.abrirUrl.value)
            assertEquals(Mensagem.PRIMEIRO_ACESSO, vm.estado.value.mensagem)
            assertNull(vm.estado.value.urlPorExtenso)

            vm.urlTratada(abriu = false)
            assertNull(vm.abrirUrl.value)
            assertEquals(Mensagem.PRIMEIRO_ACESSO_SEM_NAVEGADOR, vm.estado.value.mensagem)
            assertEquals("https://area/criar", vm.estado.value.urlPorExtenso)
        }

    @Test
    fun primeiroAcessoNaoAbreEnderecoQueNaoSejaHttps() =
        teste { vm ->
            servidor.login = { r(409, """{"url":"intent://x"}""") }
            vm.preencher()
            vm.entrar()
            advanceUntilIdle()
            assertNull(vm.abrirUrl.value)
            assertEquals(Mensagem.INDISPONIVEL, vm.estado.value.mensagem)
        }

    @Test
    fun recuperarConfirmaComOuSemConta() =
        teste { vm ->
            vm.abrirRecuperar()
            vm.recuperar()
            assertEquals(Mensagem.PREENCHER_EMAIL, vm.estado.value.mensagem)
            vm.email = "a@b.c"
            mapOf(200 to Mensagem.ESQUECI_OK, 429 to Mensagem.LIMITE, 0 to Mensagem.REDE, 503 to Mensagem.INDISPONIVEL)
                .forEach { (status, mensagem) ->
                    servidor.esqueci = { r(status) }
                    vm.recuperar()
                    advanceUntilIdle()
                    assertEquals("status $status", mensagem, vm.estado.value.mensagem)
                }
            assertEquals(Modo.RECUPERAR, vm.estado.value.modo)
        }

    @Test
    fun aparelhoRevogadoAbreComOAviso() =
        runTest(dispatcher) {
            val vm = ContaViewModel(servidor, sessao, true, dispatcher) { currentTime }
            assertEquals(Mensagem.REVOGADO, vm.estado.value.mensagem)
        }

    // -------------------------------------------------------------- QR

    @Test
    fun semAbrirOQrNenhumCodigoEPedido() =
        teste {
            advanceTimeBy(60_000)
            assertEquals(0, servidor.starts)
        }

    @Test
    fun qrPendenteDepoisAprovadoEntra() =
        teste { vm ->
            servidor.poll = { n -> if (n < 3) r(428) else r(200, """{"snapshot":"s","device_token":"tokqr"}""") }
            vm.abrirQr()
            runCurrent()
            val qr = vm.estado.value.qr as Qr.Esperando
            assertEquals("COD-1", qr.codigo)
            assertEquals("https://area/ativar?code=COD-1", qr.url)
            assertEquals("area/ativar", qr.endereco)
            advanceTimeBy(10_001)
            assertFalse(vm.concluido.value)
            advanceTimeBy(5_000)
            assertTrue(vm.concluido.value)
            assertEquals("tokqr", sessao.ler()!!.token)
            assertEquals(ContaSessao.Origem.QR, sessao.ler()!!.origem)
            advanceUntilIdle()
            assertEquals(3, servidor.polls)
        }

    @Test
    fun semEnderecoDoServidorUsaOPadrao() =
        teste { vm ->
            servidor.start = { r(200, """{"device_code":"d","user_code":"K7QX-M2PA","verification_uri":null}""") }
            vm.abrirQr()
            runCurrent()
            val qr = vm.estado.value.qr as Qr.Esperando
            assertEquals("${ContaViewModel.ATIVAR_PADRAO}?code=K7QX-M2PA", qr.url)
            vm.voltarAoFormulario()
        }

    @Test
    fun codigoExpiradoRenovaSeisVezesEDepoisPedeOBotao() =
        teste { vm ->
            servidor.poll = { r(410) }
            vm.abrirQr()
            advanceUntilIdle()
            assertEquals(1 + ContaViewModel.RENOVACOES_AUTOMATICAS, servidor.starts)
            assertEquals(Qr.Expirado(pedeBotao = true), vm.estado.value.qr)

            servidor.poll = { r(428) }
            vm.novoQr()
            runCurrent()
            assertTrue(vm.estado.value.qr is Qr.Esperando)
            vm.voltarAoFormulario()
        }

    @Test
    fun codigoVenceNoRelogioMesmoSemRede() =
        teste { vm ->
            servidor.poll = { r(0) }
            vm.abrirQr()
            runCurrent()
            advanceTimeBy(599_000)
            assertEquals(1, servidor.starts)
            // 5, 10, 20 e depois de 30 em 30 s: a espera dobra até o teto.
            assertEquals(21, servidor.polls)
            advanceTimeBy(31_000)
            assertEquals(2, servidor.starts)
            vm.voltarAoFormulario()
        }

    @Test
    fun erroAoGerarTentaDeNovoSozinho() =
        teste { vm ->
            servidor.start = { n -> if (n == 1) r(503) else codigo(n) }
            vm.abrirQr()
            runCurrent()
            assertEquals(Qr.Erro(pedeBotao = false), vm.estado.value.qr)
            advanceTimeBy(ContaViewModel.ESPERA_APOS_ERRO_MS + 1)
            assertEquals("COD-2", (vm.estado.value.qr as Qr.Esperando).codigo)
            vm.voltarAoFormulario()
        }

    @Test
    fun sairDoQrParaOPolling() =
        teste { vm ->
            vm.abrirQr()
            runCurrent()
            advanceTimeBy(5_001)
            assertEquals(1, servidor.polls)
            vm.voltarAoFormulario()
            advanceTimeBy(600_000)
            assertEquals(1, servidor.polls)
            assertEquals(1, servidor.starts)
            assertEquals(Modo.FORMULARIO, vm.estado.value.modo)
        }

    @Test
    fun codigoDeUmaGeracaoVelhaEIgnorado() =
        teste { vm ->
            vm.abrirQr()
            runCurrent()
            vm.voltarAoFormulario()
            vm.abrirQr()
            runCurrent()
            assertEquals("COD-2", (vm.estado.value.qr as Qr.Esperando).codigo)
            advanceTimeBy(5_001)
            assertEquals("só a geração atual consulta", listOf("dc-2"), servidor.consultados)
            vm.voltarAoFormulario()
        }

    @Test
    fun startEmVooDeUmQrFechadoNaoMostraCodigo() =
        teste { vm ->
            servidor.start = { n ->
                // O cliente volta ao formulário enquanto o servidor ainda responde.
                vm.voltarAoFormulario()
                codigo(n)
            }
            vm.abrirQr()
            advanceUntilIdle()
            assertEquals(Qr.Carregando, vm.estado.value.qr)
            assertEquals(0, servidor.polls)
        }

    @Test
    fun tokenEntregueDepoisDeVoltarAoFormularioAindaVale() =
        teste { vm ->
            servidor.poll = {
                vm.voltarAoFormulario()
                r(200, """{"device_token":"tokqr"}""")
            }
            vm.abrirQr()
            advanceUntilIdle()
            assertTrue(vm.concluido.value)
            assertEquals("tokqr", sessao.ler()!!.token)
        }

    @Test
    fun senhaEQrJuntosConcluemUmaVezSo() =
        teste { vm ->
            servidor.start = { codigo(it) }
            servidor.login = { r(200, """{"device_token":"toksenha"}""") }
            // As duas respostas chegam com token; a do QR é entregue depois da senha.
            servidor.poll = {
                vm.voltarAoFormulario()
                r(200, """{"device_token":"tokqr"}""")
            }
            vm.abrirQr()
            runCurrent()
            vm.voltarAoFormulario()
            vm.preencher()
            vm.entrar()
            advanceUntilIdle()
            assertEquals("toksenha", sessao.ler()!!.token)

            vm.abrirQr()
            vm.preencher()
            vm.entrar()
            advanceUntilIdle()
            assertEquals(1, servidor.starts)
            assertEquals(1, servidor.logins)
            assertEquals("toksenha", sessao.ler()!!.token)
        }

    @Test
    fun segundoTokenNaoSobrescreveOPrimeiro() =
        teste { vm ->
            val entregues = mutableListOf<String>()

            fun entregar(token: String): ContaApi.Resultado {
                entregues += token
                return r(200, """{"device_token":"$token"}""")
            }
            servidor.login = { entregar("toksenha") }
            servidor.poll = { entregar("tokqr") }
            vm.abrirQr()
            runCurrent()
            // Senha enviada no mesmo instante em que a consulta do QR dispara.
            advanceTimeBy(5_000)
            vm.preencher()
            vm.entrar()
            advanceUntilIdle()
            assertEquals("os dois tokens foram entregues", 2, entregues.size)
            assertEquals(entregues.first(), sessao.ler()!!.token)
        }

    @Test
    fun erroDaSenhaNaoApareceNoQr() =
        teste { vm ->
            servidor.login = { r(409, """{"url":"https://area/criar"}""") }
            vm.preencher()
            vm.entrar()
            vm.abrirQr()
            runCurrent()
            assertNull(vm.abrirUrl.value)
            assertNull(vm.estado.value.mensagem)
            assertFalse(vm.estado.value.enviando)
            vm.voltarAoFormulario()
        }

    private class ServidorFalso : ContaServidor {
        var login: () -> ContaApi.Resultado = { r(401) }
        var esqueci: () -> ContaApi.Resultado = { r(200) }
        var start: (Int) -> ContaApi.Resultado = { codigo(it) }
        var poll: (Int) -> ContaApi.Resultado = { r(428) }
        var logins = 0
        var starts = 0
        var polls = 0
        val consultados = mutableListOf<String>()

        override fun entrarComSenha(
            email: String,
            senha: String,
        ): ContaApi.Resultado {
            logins++
            return login()
        }

        override fun esqueciSenha(email: String) = esqueci()

        override fun validarSessao(token: String) = r(200)

        override fun iniciarQr() = start(++starts)

        override fun consultarQr(deviceCode: String): ContaApi.Resultado {
            consultados += deviceCode
            return poll(++polls)
        }

        override fun sair(token: String) = r(200)
    }

    private companion object {
        fun r(
            status: Int,
            corpo: String = "{}",
        ) = ContaApi.Resultado(status, if (status == 0) null else JSONObject(corpo))

        fun codigo(n: Int) =
            r(
                200,
                """{"device_code":"dc-$n","user_code":"COD-$n","verification_uri":"https://area/ativar",
                "verification_uri_complete":"https://area/ativar?code=COD-$n","expires_in":600,"interval":5}""",
            )
    }
}
