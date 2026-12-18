package com.swordfish.lemuroid.app.shared.conta

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.app.mobile.feature.main.MainActivity
import com.swordfish.lemuroid.app.shared.game.ExternalGameLauncherActivity
import com.swordfish.lemuroid.app.tv.main.MainTVActivity
import com.swordfish.lemuroid.app.tv.shared.TVHelper
import okhttp3.OkHttpClient

/**
 * O portão da conta: as três entradas do app (ícone, Leanback e deep link de jogo) perguntam
 * [precisaEntrar] antes de montar qualquer conteúdo. No canal sem `contaObrigatoria` nunca pede.
 */
object ContaPortao {
    /** Para onde ir depois de entrar. */
    enum class Destino(val activity: Class<out Activity>) {
        MOBILE(MainActivity::class.java),
        TV(MainTVActivity::class.java),

        /** Deep link de atalho ou do canal da TV; o `data` da Intent original segue junto. */
        JOGO(ExternalGameLauncherActivity::class.java),
    }

    private const val EXTRA_DESTINO = "conta_destino"
    private const val EXTRA_REVOGADO = "conta_revogado"

    fun precisaEntrar(context: Context): Boolean =
        BuildConfig.CONTA_OBRIGATORIA && ContaSessao.de(context).ler() == null

    /**
     * Troca [activity] pela tela "Entrar". Quem chama dá `return` em seguida. [limparTarefa]
     * fecha também o que estiver embaixo na pilha (o "Sair" dos Ajustes da TV).
     */
    fun abrirEntrada(
        activity: Activity,
        destino: Destino,
        revogado: Boolean = false,
        limparTarefa: Boolean = false,
    ) {
        val intent =
            Intent(activity, ContaActivity::class.java)
                .putExtra(EXTRA_DESTINO, destino.name)
                .putExtra(EXTRA_REVOGADO, revogado)
        if (destino == Destino.JOGO) intent.data = activity.intent.data
        if (limparTarefa) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        activity.startActivity(intent)
        activity.finish()
    }

    /** Segue para a entrada original, lida da [Intent] da tela de login. */
    fun seguir(activity: Activity) {
        val nome = activity.intent.getStringExtra(EXTRA_DESTINO)
        val destino = Destino.values().firstOrNull { it.name == nome } ?: Destino.MOBILE
        activity.startActivity(Intent(activity, destino.activity).setData(activity.intent.data))
        activity.finish()
    }

    /**
     * "Entrar com o celular" só onde há outro celular para ler o código: no próprio telefone não
     * faz sentido. O teste é a telefonia, e não a interface aberta: muita TV box genérica não se
     * declara TV, abre a interface de celular, e é quem mais precisa do QR.
     */
    fun ofereceQr(context: Context): Boolean =
        TVHelper.isTV(context) || !context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    /**
     * O e-mail mascarado para os Ajustes: `null` quando o canal não usa conta (o item some),
     * vazio quando a sessão não trouxe e-mail.
     */
    fun emailNosAjustes(context: Context): String? {
        if (!BuildConfig.CONTA_OBRIGATORIA) return null
        return ContaSessao.de(context).ler()?.emailMascarado.orEmpty()
    }

    fun revogado(intent: Intent): Boolean = intent.getBooleanExtra(EXTRA_REVOGADO, false)

    /** [context] deve ser a Activity: o idioma escolhido no app vale por ela, não pelo processo. */
    fun servidor(
        context: Context,
        http: OkHttpClient,
    ): ContaServidor {
        // `configuration.locales` é API 24.
        @Suppress("DEPRECATION")
        val locale = context.resources.configuration.locale
        return ContaApi(
            baseUrl = BuildConfig.CONTA_API_URL,
            appId = BuildConfig.CONTA_APP_ID,
            deviceNome = ContaApi.deviceNome(Build.MANUFACTURER, Build.MODEL),
            lang = ContaApi.lang(locale),
            http = http,
        )
    }
}
