package com.swordfish.lemuroid.app.shared.conta

import android.app.Activity
import com.swordfish.lemuroid.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import timber.log.Timber

/**
 * "Sair da conta" nos Ajustes (EA-13). A sessão local some na hora; o `logout` no servidor é
 * melhor esforço e vem depois, fora da tela: rede caída não impede sair.
 */
class ContaSaida(
    private val sessao: ContaSessao,
    private val servidor: ContaServidor,
) {
    /** Apaga a sessão deste aparelho e devolve o token que estava salvo (`null` se não havia). */
    fun limparLocal(): String? {
        val token = sessao.ler()?.token
        sessao.limpar()
        return token
    }

    /** Bloqueante. Devolve o código do `logout` (0 = sem rede); nunca lança. */
    fun avisarServidor(token: String): Int {
        val status = servidor.sair(token).status
        // Só o código: nunca o token (EA-14).
        Timber.i("Conta: logout -> %d", status)
        return status
    }

    companion object {
        private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Sai da conta e troca a pilha inteira pela tela "Entrar". */
        fun executar(
            activity: Activity,
            destino: ContaPortao.Destino,
            http: OkHttpClient,
        ) {
            if (!BuildConfig.CONTA_OBRIGATORIA) return
            val saida = ContaSaida(ContaSessao.de(activity), ContaPortao.servidor(activity, http))
            val token = saida.limparLocal()
            Timber.i("Conta: saiu pelos Ajustes")
            // Na TV os Ajustes são outra Activity, com a principal embaixo: sem limpar a tarefa, o
            // Voltar da tela "Entrar" cairia de volta no catálogo.
            ContaPortao.abrirEntrada(activity, destino, limparTarefa = true)
            if (token != null) escopo.launch { saida.avisarServidor(token) }
        }
    }
}
