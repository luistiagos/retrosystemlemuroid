package com.swordfish.lemuroid.app.shared.conta

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.R
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.net.URLEncoder

/**
 * Tela "Entrar": e-mail e senha (padrão), recuperar a senha e o QR do celular.
 *
 * Senha e QR podem concluir ao mesmo tempo: só o primeiro token grava a sessão ([concluir]).
 * Todo o estado é tocado só na main thread; a rede vai para [io].
 */
class ContaViewModel(
    private val servidor: ContaServidor,
    private val sessao: ContaSessao,
    revogado: Boolean,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val relogio: () -> Long = { SystemClock.elapsedRealtime() },
) : ViewModel() {
    enum class Modo { FORMULARIO, RECUPERAR, QR }

    enum class Mensagem(
        @StringRes val texto: Int,
        val erro: Boolean = true,
    ) {
        PREENCHER(R.string.conta_erro_preencher),
        PREENCHER_EMAIL(R.string.conta_erro_preencher_email),
        SENHA(R.string.conta_erro_senha),
        INATIVA(R.string.conta_erro_inativa),
        LIMITE(R.string.conta_erro_limite),
        REDE(R.string.conta_erro_rede),
        INDISPONIVEL(R.string.conta_erro_indisponivel),
        REVOGADO(R.string.conta_revogado),
        PRIMEIRO_ACESSO(R.string.conta_primeiro_acesso, erro = false),
        PRIMEIRO_ACESSO_SEM_NAVEGADOR(R.string.conta_primeiro_acesso_sem_navegador, erro = false),
        ESQUECI_OK(R.string.conta_esqueci_ok, erro = false),
    }

    sealed class Qr {
        object Carregando : Qr()

        data class Esperando(val url: String, val codigo: String, val endereco: String) : Qr()

        /** [pedeBotao]: acabaram as renovações automáticas, agora só com "Gerar novo código". */
        data class Expirado(val pedeBotao: Boolean) : Qr()

        data class Erro(val pedeBotao: Boolean) : Qr()
    }

    data class Estado(
        val modo: Modo = Modo.FORMULARIO,
        val enviando: Boolean = false,
        val mensagem: Mensagem? = null,
        /** Endereço por extenso, quando o aparelho não tem navegador para abri-lo (EA-4). */
        val urlPorExtenso: String? = null,
        val qr: Qr = Qr.Carregando,
    )

    // Fora do StateFlow: campo de texto do Compose perde caracteres com estado que volta atrasado.
    // E fora do savedInstanceState: a senha não vai para o disco.
    var email by mutableStateOf("")
    var senha by mutableStateOf("")

    private val _estado = MutableStateFlow(Estado(mensagem = if (revogado) Mensagem.REVOGADO else null))
    val estado: StateFlow<Estado> = _estado

    private val _concluido = MutableStateFlow(false)
    val concluido: StateFlow<Boolean> = _concluido

    /** Página "Crie sua senha" a abrir no navegador; a Activity responde com [urlTratada]. */
    private val _abrirUrl = MutableStateFlow<String?>(null)
    val abrirUrl: StateFlow<String?> = _abrirUrl

    private var geracaoQr = 0
    private var renovacoes = 0

    // ---------------------------------------------------------------- e-mail e senha

    fun entrar() {
        if (_estado.value.enviando || _concluido.value) return
        val emailDigitado = email.trim()
        val senhaDigitada = senha
        if (emailDigitado.isEmpty() || senhaDigitada.isEmpty()) {
            mostrar(Mensagem.PREENCHER)
            return
        }
        enviar()
        viewModelScope.launch {
            val r = withContext(io) { servidor.entrarComSenha(emailDigitado, senhaDigitada) }
            registrar("login", r)
            if (concluir(r, ContaSessao.Origem.SENHA, emailDigitado)) return@launch
            // Quem já foi para o QR não pode ser jogado no navegador nem ver erro de outra tela.
            if (_estado.value.modo != Modo.FORMULARIO) {
                _estado.update { it.copy(enviando = false) }
                return@launch
            }
            if (r.status == 409) primeiroAcesso(r.texto("url")) else mostrar(mensagemDoLogin(r.status))
        }
    }

    private fun primeiroAcesso(url: String) {
        // Só https: o endereço vem da rede e vai para uma Intent VIEW.
        if (!url.startsWith("https://")) {
            mostrar(Mensagem.INDISPONIVEL)
            return
        }
        mostrar(Mensagem.PRIMEIRO_ACESSO)
        _abrirUrl.value = url
    }

    fun urlTratada(abriu: Boolean) {
        val url = _abrirUrl.value ?: return
        _abrirUrl.value = null
        if (!abriu) {
            _estado.update { it.copy(mensagem = Mensagem.PRIMEIRO_ACESSO_SEM_NAVEGADOR, urlPorExtenso = url) }
        }
    }

    // ---------------------------------------------------------------- recuperar senha

    fun abrirRecuperar() {
        if (_estado.value.enviando || _concluido.value) return
        _estado.value = Estado(modo = Modo.RECUPERAR)
    }

    fun recuperar() {
        if (_estado.value.enviando || _concluido.value) return
        val emailDigitado = email.trim()
        if (emailDigitado.isEmpty()) {
            mostrar(Mensagem.PREENCHER_EMAIL)
            return
        }
        enviar()
        viewModelScope.launch {
            val r = withContext(io) { servidor.esqueciSenha(emailDigitado) }
            registrar("esqueci", r)
            if (_estado.value.modo != Modo.RECUPERAR) return@launch
            mostrar(
                when (r.status) {
                    in 200..299 -> Mensagem.ESQUECI_OK
                    0 -> Mensagem.REDE
                    400 -> Mensagem.PREENCHER_EMAIL
                    429 -> Mensagem.LIMITE
                    else -> Mensagem.INDISPONIVEL
                },
            )
        }
    }

    // ---------------------------------------------------------------- QR

    /** Só aqui o código é pedido: quem fica no e-mail e senha não gera nenhum. */
    fun abrirQr() {
        if (_concluido.value) return
        _estado.update { Estado(modo = Modo.QR, enviando = it.enviando) }
        novoQr()
    }

    fun novoQr() {
        if (_concluido.value) return
        renovacoes = 0
        val geracao = ++geracaoQr
        viewModelScope.launch { cicloDoQr(geracao) }
    }

    /** Volta ao formulário e para de consultar o QR. */
    fun voltarAoFormulario() {
        geracaoQr++
        // O login em voo (aberto antes do QR) continua contando; o pedido de nova senha, não.
        _estado.update { Estado(enviando = it.enviando && it.modo != Modo.RECUPERAR) }
    }

    private fun vale(geracao: Int) = geracao == geracaoQr && !_concluido.value

    private suspend fun cicloDoQr(geracao: Int) {
        while (vale(geracao)) {
            mostrarQr(Qr.Carregando)
            val r = withContext(io) { servidor.iniciarQr() }
            registrar("qr/start", r)
            if (!vale(geracao)) return

            val espera =
                if (r.ok && r.texto("device_code").isNotBlank() && r.texto("user_code").isNotBlank()) {
                    if (!acompanhar(geracao, r)) return
                    mostrarQr(Qr.Expirado(pedeBotao = renovacoes >= RENOVACOES_AUTOMATICAS))
                    0L
                } else {
                    mostrarQr(Qr.Erro(pedeBotao = renovacoes >= RENOVACOES_AUTOMATICAS))
                    if (r.status == 429) ESPERA_APOS_LIMITE_MS else ESPERA_APOS_ERRO_MS
                }
            if (renovacoes >= RENOVACOES_AUTOMATICAS) return
            renovacoes++
            delay(espera)
        }
    }

    /** Consulta o código até ele vencer (`true`: peça outro) ou deixar de interessar (`false`). */
    private suspend fun acompanhar(
        geracao: Int,
        inicio: ContaApi.Resultado,
    ): Boolean {
        val deviceCode = inicio.texto("device_code")
        val validade = (inicio.json?.optLong("expires_in", 0L) ?: 0L).takeIf { it > 0 } ?: 600L
        val intervaloPedido = (inicio.json?.optLong("interval", 0L) ?: 0L) * 1000L
        val intervalo = intervaloPedido.coerceIn(INTERVALO_MIN_MS, INTERVALO_MAX_MS)
        val limite = relogio() + validade.coerceIn(60L, 3600L) * 1000L
        mostrarQr(qrPronto(inicio))

        var espera = intervalo
        while (true) {
            delay(espera)
            if (!vale(geracao)) return false
            if (relogio() >= limite) return true
            val r = withContext(io) { servidor.consultarQr(deviceCode) }
            // O token sai uma vez só: mesmo que o cliente já tenha voltado ao formulário, vale.
            if (concluir(r, ContaSessao.Origem.QR, null)) return false
            if (!vale(geracao)) return false
            if (r.status == 428) {
                espera = intervalo
                continue
            }
            registrar("qr/poll", r)
            if (r.status == 410 || r.status == 404) return true
            espera = (espera * 2).coerceAtMost(INTERVALO_MAX_MS)
        }
    }

    private fun qrPronto(inicio: ContaApi.Resultado): Qr.Esperando {
        val codigo = inicio.texto("user_code")
        val curta = inicio.texto("verification_uri").takeIf { it.startsWith("https://") } ?: ATIVAR_PADRAO
        val completa =
            inicio.texto("verification_uri_complete").takeIf { it.startsWith("https://") }
                ?: "$curta?code=${URLEncoder.encode(codigo, "UTF-8")}"
        return Qr.Esperando(url = completa, codigo = codigo, endereco = curta.removePrefix("https://"))
    }

    // ---------------------------------------------------------------- comum

    /** Grava a sessão se [r] trouxe o token; `true` quando não há mais nada a fazer na tela. */
    private fun concluir(
        r: ContaApi.Resultado,
        origem: ContaSessao.Origem,
        emailDigitado: String?,
    ): Boolean {
        if (_concluido.value) return true
        val token = r.texto("device_token")
        if (!r.ok || token.isBlank()) return false
        geracaoQr++
        val snapshot = r.texto("snapshot")
        val exibido = ContaSessao.emailDoSnapshot(snapshot).ifEmpty { ContaSessao.mascarar(emailDigitado.orEmpty()) }
        sessao.gravar(ContaSessao.Sessao(token, exibido, origem, snapshot, System.currentTimeMillis()))
        senha = ""
        Timber.i("Conta: entrou (%s)", origem.valor)
        _concluido.value = true
        return true
    }

    private fun enviar() = _estado.update { it.copy(enviando = true, mensagem = null, urlPorExtenso = null) }

    private fun mostrar(mensagem: Mensagem) =
        _estado.update { it.copy(enviando = false, mensagem = mensagem, urlPorExtenso = null) }

    private fun mostrarQr(qr: Qr) = _estado.update { it.copy(qr = qr) }

    // Só rota e código: nunca e-mail, senha ou token (EA-14).
    private fun registrar(
        rota: String,
        r: ContaApi.Resultado,
    ) = Timber.i("Conta: %s -> %d %s", rota, r.status, r.erro)

    class Factory(
        private val servidor: ContaServidor,
        private val sessao: ContaSessao,
        private val revogado: Boolean,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ContaViewModel(servidor, sessao, revogado) as T
    }

    companion object {
        /** 6 códigos de 10 minutos: uma hora parado na tela antes de pedir o botão. */
        const val RENOVACOES_AUTOMATICAS = 6
        const val INTERVALO_MIN_MS = 5_000L
        const val INTERVALO_MAX_MS = 30_000L
        const val ESPERA_APOS_ERRO_MS = 15_000L
        const val ESPERA_APOS_LIMITE_MS = 60_000L
        const val ATIVAR_PADRAO = "https://digitalmemberarea.digitalstoregames.com/ativar"

        fun mensagemDoLogin(status: Int): Mensagem =
            when (status) {
                0 -> Mensagem.REDE
                400 -> Mensagem.PREENCHER
                401 -> Mensagem.SENHA
                403 -> Mensagem.INATIVA
                429 -> Mensagem.LIMITE
                else -> Mensagem.INDISPONIVEL
            }
    }
}
