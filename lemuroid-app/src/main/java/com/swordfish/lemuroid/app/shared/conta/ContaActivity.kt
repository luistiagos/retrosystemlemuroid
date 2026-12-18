package com.swordfish.lemuroid.app.shared.conta

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.tv.shared.BaseTVActivity
import com.swordfish.lemuroid.app.utils.android.startActivitySafely
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.coroutines.safeCollect
import com.swordfish.lemuroid.lib.android.RetrogradeComponentActivity
import okhttp3.OkHttpClient
import javax.inject.Inject

/**
 * Tela "Entrar" com a conta da Área de Membros, a mesma no celular e na TV. Só é aberta pelo
 * [ContaPortao]; ao concluir, segue para a entrada que o cliente tinha pedido.
 */
class ContaActivity : RetrogradeComponentActivity() {
    @Inject
    lateinit var okHttpClient: OkHttpClient

    private val viewModel: ContaViewModel by viewModels {
        ContaViewModel.Factory(
            ContaPortao.servidor(this, okHttpClient),
            ContaSessao.de(this),
            ContaPortao.revogado(intent),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            SystemBarStyle.dark(Color.TRANSPARENT),
            SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        // Já entrou por outra porta (atalho e ícone abertos juntos): não pedir de novo.
        if (!ContaPortao.precisaEntrar(this)) {
            ContaPortao.seguir(this)
            return
        }

        val ofereceQr = ContaPortao.ofereceQr(this)
        setContent {
            AppTheme {
                ContaScreen(viewModel, ofereceQr)
            }
        }

        launchOnState(Lifecycle.State.STARTED) {
            viewModel.concluido.safeCollect { concluido ->
                if (concluido && !isFinishing) ContaPortao.seguir(this@ContaActivity)
            }
        }
        launchOnState(Lifecycle.State.STARTED) {
            viewModel.abrirUrl.safeCollect { url ->
                if (url != null) {
                    val abriu = startActivitySafely(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    viewModel.urlTratada(abriu)
                }
            }
        }
    }

    // O Compose não entende os botões A e B do gamepad: viram OK e Voltar, como nas telas de TV.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        super.dispatchKeyEvent(BaseTVActivity.translateGamepadNavEvent(event) ?: event)
}
