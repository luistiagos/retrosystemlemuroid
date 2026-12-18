package com.swordfish.lemuroid.app.shared.conta

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import timber.log.Timber
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Cliente das rotas `/api/app/...` da Área de Membros (backend `appapi.py`).
 *
 * **Nunca lança**: rede caída, timeout, TLS recusado (relógio errado em TV box) ou corpo
 * ilegível viram [Resultado] com `status = 0` (ou o HTTP com `json = null`). Quem chama decide
 * a frase pelo `error` da resposta, nunca pelo `message`. Chamadas bloqueantes: rodar fora da
 * main thread.
 */
class ContaApi(
    baseUrl: String,
    private val appId: String,
    private val deviceNome: String,
    private val lang: String,
    http: OkHttpClient,
) : ContaServidor {
    data class Resultado(val status: Int, val json: JSONObject?) {
        val ok: Boolean get() = status in 200..299
        val erro: String get() = json?.optString("error", "").orEmpty()

        fun texto(campo: String): String = json?.optString(campo, "").orEmpty()
    }

    private val base = baseUrl.trimEnd('/')

    private val http: OkHttpClient =
        http.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()

    override fun entrarComSenha(
        email: String,
        senha: String,
    ): Resultado = post("/api/app/account/login", corpoConta().put("email", email.trim()).put("password", senha))

    override fun esqueciSenha(email: String): Resultado =
        post("/api/app/account/forgot-password", corpoConta().put("email", email.trim()))

    override fun validarSessao(token: String): Resultado = post("/api/app/account/session", corpoConta(), token)

    override fun iniciarQr(): Resultado = post("/api/app/device/start", corpoApp().put("device_nome", deviceNome))

    override fun consultarQr(deviceCode: String): Resultado =
        post("/api/app/device/poll", corpoApp().put("device_code", deviceCode))

    override fun sair(token: String): Resultado = post("/api/app/logout", corpoApp(), token)

    private fun corpoApp(): JSONObject = JSONObject().put("app", appId)

    private fun corpoConta(): JSONObject = corpoApp().put("device_nome", deviceNome).put("lang", lang)

    private fun post(
        caminho: String,
        corpo: JSONObject,
        token: String? = null,
    ): Resultado {
        return try {
            val request =
                Request.Builder()
                    .url(base + caminho)
                    .post(corpo.toString().toRequestBody(JSON))
                    .header("Accept", "application/json")
                    .apply { if (token != null) header("Authorization", "Bearer $token") }
                    .build()
            http.newCall(request).execute().use { resposta ->
                val texto = resposta.body?.string().orEmpty()
                val json =
                    try {
                        if (texto.isBlank()) null else JSONObject(texto)
                    } catch (e: Exception) {
                        null
                    }
                Resultado(resposta.code, json)
            }
        } catch (e: Exception) {
            // Nunca logar corpo nem token: só a rota e o tipo da falha (EA-14).
            Timber.w("Conta: %s falhou na rede (%s)", caminho, e.javaClass.simpleName)
            Resultado(0, null)
        }
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
        const val DEVICE_NOME_MAX = 80

        /** `"<fabricante> <modelo>"` sem repetir o fabricante, cortado em 80 (limite do backend). */
        fun deviceNome(
            fabricante: String?,
            modelo: String?,
        ): String {
            // TV box genérica declara o fabricante como "unknown".
            val fab = fabricante?.trim().orEmpty().takeUnless { it.equals("unknown", ignoreCase = true) }.orEmpty()
            val mod = modelo?.trim().orEmpty()
            val nome =
                when {
                    mod.isEmpty() -> fab
                    fab.isEmpty() || mod.startsWith(fab, ignoreCase = true) -> mod
                    else -> "$fab $mod"
                }
            return nome.ifEmpty { "Android" }.take(DEVICE_NOME_MAX)
        }

        /** Idioma do backend: pt -> `ptbr`, es -> `es`, o resto -> `en`. */
        fun lang(locale: Locale): String =
            when (locale.language.lowercase(Locale.ROOT)) {
                "pt" -> "ptbr"
                "es" -> "es"
                else -> "en"
            }
    }
}
