package com.swordfish.lemuroid.app.shared.conta

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Sessão da conta da Área de Membros neste aparelho.
 *
 * Mora em `conta_prefs` (MODE_PRIVATE), arquivo excluído do backup do Android (EA-10): o
 * `device_token` não pode viajar para outro aparelho. Só [limpar] apaga a sessão — chamado no
 * "Sair" e no `410 revogado`; nenhuma falha de rede passa por aqui.
 *
 * Leitura tolerante: JSON corrompido, chave ausente ou token vazio = sem sessão, nunca exceção.
 */
class ContaSessao(private val prefs: SharedPreferences) {
    data class Sessao(
        val token: String,
        /** E-mail mascarado para exibir ("fu***@exemplo.com"); vazio quando desconhecido. */
        val emailMascarado: String,
        val origem: Origem,
        /** JWS do direito, guardado para a fase 2 (filtro por sistema); não é verificado na fase 1. */
        val snapshot: String,
        val gravadaEm: Long,
    )

    enum class Origem(val valor: String) {
        SENHA("senha"),
        QR("qr"),
        ;

        companion object {
            fun de(valor: String?): Origem = values().firstOrNull { it.valor == valor } ?: SENHA
        }
    }

    fun ler(): Sessao? {
        val bruto = prefs.getString(CHAVE, null) ?: return null
        return try {
            val json = JSONObject(bruto)
            val token = json.optString("token", "")
            if (token.isBlank()) return null
            Sessao(
                token = token,
                emailMascarado = json.optString("email", ""),
                origem = Origem.de(json.optString("origem", "")),
                snapshot = json.optString("snapshot", ""),
                gravadaEm = json.optLong("gravadaEm", 0L),
            )
        } catch (e: Exception) {
            null
        }
    }

    fun gravar(sessao: Sessao) {
        val json =
            JSONObject()
                .put("token", sessao.token)
                .put("email", sessao.emailMascarado)
                .put("origem", sessao.origem.valor)
                .put("snapshot", sessao.snapshot)
                .put("gravadaEm", sessao.gravadaEm)
        // commit (síncrono): a Main abre logo em seguida e lê a sessão no onCreate.
        prefs.edit().putString(CHAVE, json.toString()).commit()
    }

    /** Apaga a sessão só se o token ainda for [tokenEsperado] (null = apaga qualquer uma). */
    @Synchronized
    fun limpar(tokenEsperado: String? = null): Boolean {
        if (tokenEsperado != null && ler()?.token != tokenEsperado) return false
        prefs.edit().remove(CHAVE).commit()
        return true
    }

    /**
     * Troca o snapshot pelo que a validação trouxe, só se a sessão ainda for a de [token] (um
     * login novo no meio da validação não é sobrescrito). O e-mail exibido sai do snapshot novo;
     * se ele não trouxer, fica o anterior.
     */
    @Synchronized
    fun atualizarSnapshot(
        token: String,
        snapshot: String,
    ): Boolean {
        val atual = ler() ?: return false
        if (atual.token != token || snapshot.isBlank()) return false
        val email = emailDoSnapshot(snapshot).ifEmpty { atual.emailMascarado }
        gravar(atual.copy(snapshot = snapshot, emailMascarado = email))
        return true
    }

    companion object {
        const val PREFS = "conta_prefs"
        const val CHAVE = "sessao.v1"

        fun de(context: Context): ContaSessao =
            ContaSessao(context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE))

        /**
         * O e-mail mascarado que o servidor pôs no payload do snapshot (`em`), sem verificar a
         * assinatura — serve só para exibir. Vazio se o snapshot não for um JWS legível.
         */
        fun emailDoSnapshot(snapshot: String?): String {
            val partes = snapshot?.split('.') ?: return ""
            if (partes.size != 3) return ""
            return try {
                val payload = String(base64UrlDecode(partes[1]), Charsets.UTF_8)
                JSONObject(payload).optString("em", "")
            } catch (e: Exception) {
                ""
            }
        }

        /** Máscara local, igual em espírito à do servidor: "fulano@x.com" -> "fu***@x.com". */
        fun mascarar(email: String): String {
            val limpo = email.trim()
            val arroba = limpo.indexOf('@')
            if (arroba <= 0) return ""
            val nome = limpo.substring(0, arroba)
            return nome.take(2) + "***" + limpo.substring(arroba)
        }

        // java.util.Base64 é API 26 e android.util.Base64 é stub no teste de unidade: decodificador
        // próprio, só para o payload do JWS.
        internal fun base64UrlDecode(texto: String): ByteArray {
            val alfabeto = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
            val saida = java.io.ByteArrayOutputStream(texto.length * 3 / 4)
            var acumulado = 0
            var bits = 0
            for (c in texto) {
                if (c == '=') break
                val normalizado =
                    when (c) {
                        '+' -> '-'
                        '/' -> '_'
                        else -> c
                    }
                val valor = alfabeto.indexOf(normalizado)
                require(valor >= 0) { "caractere inválido em base64url" }
                acumulado = (acumulado shl 6) or valor
                bits += 6
                if (bits >= 8) {
                    bits -= 8
                    saida.write((acumulado shr bits) and 0xFF)
                }
            }
            return saida.toByteArray()
        }
    }
}
