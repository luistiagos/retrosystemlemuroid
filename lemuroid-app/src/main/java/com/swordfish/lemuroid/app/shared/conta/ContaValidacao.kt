package com.swordfish.lemuroid.app.shared.conta

import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.coroutines.safeCollect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Confere em segundo plano se a sessão salva ainda vale (EA-7 a EA-9). O app abre antes, sem
 * esperar a rede; só `410` tira da conta. Rede, timeout, `401`, `429`, `503` ou resposta
 * ilegível mantêm a sessão — o contrato do backend diz que `401` aqui não é revogação.
 */
class ContaValidacao(
    private val sessao: ContaSessao,
    private val servidor: ContaServidor,
) {
    enum class Desfecho { SEM_SESSAO, VALIDA, REVOGADA, MANTIDA }

    /** Bloqueante: chamar fora da main thread. */
    fun validar(): Desfecho {
        val token = sessao.ler()?.token ?: return Desfecho.SEM_SESSAO
        val resposta = servidor.validarSessao(token)
        // Nunca logar o token nem o corpo (EA-14): só o código.
        return when {
            resposta.status == 410 -> {
                // Só apaga se ninguém entrou de novo enquanto a resposta vinha.
                if (sessao.limpar(token)) {
                    Timber.i("Conta: sessão revogada (410)")
                    Desfecho.REVOGADA
                } else {
                    Timber.i("Conta: 410 de uma sessão já trocada; a atual fica")
                    Desfecho.MANTIDA
                }
            }
            resposta.ok -> {
                sessao.atualizarSnapshot(token, resposta.texto("snapshot"))
                Timber.i("Conta: sessão válida (%d)", resposta.status)
                Desfecho.VALIDA
            }
            else -> {
                Timber.w("Conta: validação sem veredito (%d %s); sessão mantida", resposta.status, resposta.erro)
                Desfecho.MANTIDA
            }
        }
    }

    companion object {
        private val iniciada = AtomicBoolean(false)
        private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val revogadoFlow = MutableStateFlow(false)

        /** `true` depois que a validação deste processo apagou a sessão por `410`. */
        val revogado: StateFlow<Boolean> = revogadoFlow.asStateFlow()

        /**
         * Chamado no `onCreate` das duas telas principais, depois do portão. A cada `onStart`
         * dispara a validação (uma vez por processo) e, se a sessão foi revogada, troca a tela
         * pela entrada. Como a Main fica parada enquanto o jogo roda (processo `:game`), isso
         * só acontece na volta à tela principal, nunca no meio de um jogo (EA-8).
         */
        fun acompanhar(
            activity: ComponentActivity,
            destino: ContaPortao.Destino,
            http: OkHttpClient,
        ) {
            if (!BuildConfig.CONTA_OBRIGATORIA) return
            activity.launchOnState(Lifecycle.State.STARTED) {
                iniciarUmaVez(activity, http)
                revogadoFlow.safeCollect { revogado ->
                    // Depois de um login novo no mesmo processo o flag continua `true`: só a
                    // ausência de sessão decide.
                    if (revogado && !activity.isFinishing && ContaPortao.precisaEntrar(activity)) {
                        ContaPortao.abrirEntrada(activity, destino, revogado = true)
                    }
                }
            }
        }

        private fun iniciarUmaVez(
            activity: ComponentActivity,
            http: OkHttpClient,
        ) {
            if (!iniciada.compareAndSet(false, true)) return
            val validacao = ContaValidacao(ContaSessao.de(activity), ContaPortao.servidor(activity, http))
            escopo.launch {
                if (validacao.validar() == Desfecho.REVOGADA) revogadoFlow.value = true
            }
        }
    }
}
