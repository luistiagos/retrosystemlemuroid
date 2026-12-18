package com.swordfish.lemuroid.app.shared.conta

/** As rotas da conta vistas por quem decide a tela. Bloqueantes e sem exceção: ver [ContaApi]. */
interface ContaServidor {
    fun entrarComSenha(
        email: String,
        senha: String,
    ): ContaApi.Resultado

    fun esqueciSenha(email: String): ContaApi.Resultado

    fun validarSessao(token: String): ContaApi.Resultado

    fun iniciarQr(): ContaApi.Resultado

    fun consultarQr(deviceCode: String): ContaApi.Resultado

    fun sair(token: String): ContaApi.Resultado
}
