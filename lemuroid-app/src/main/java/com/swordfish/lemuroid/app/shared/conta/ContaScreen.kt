package com.swordfish.lemuroid.app.shared.conta

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidColors
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalDimens
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.effects.focusHighlight
import com.swordfish.lemuroid.app.shared.conta.ContaViewModel.Modo
import com.swordfish.lemuroid.app.shared.conta.ContaViewModel.Qr

private val LarguraMaxima = 440.dp
private val RaioBotao = 24.dp
private val RaioCampo = 4.dp

@Composable
fun ContaScreen(
    viewModel: ContaViewModel,
    ofereceQr: Boolean,
) {
    val estado by viewModel.estado.collectAsState()

    val entrada = LocalInputModeManager.current

    BackHandler(enabled = estado.modo != Modo.FORMULARIO, onBack = viewModel::voltarAoFormulario)

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(LemuroidColors.Background)
                // Até o Android 8.1 a janela foca sozinha o primeiro item: no toque, que seja o
                // fundo, e não o campo de e-mail, que abriria o teclado por cima da tela.
                .focusProperties { canFocus = entrada.emToque }
                .focusable()
                .safeDrawingPadding()
                .imePadding(),
    ) {
        // De onde o cliente voltou: o foco do controle retorna ao botão que abriu a outra tela.
        var anterior by remember { mutableStateOf(Modo.FORMULARIO) }
        when (estado.modo) {
            Modo.FORMULARIO ->
                DuasPartes(
                    titulo = stringResource(R.string.conta_titulo),
                    texto = stringResource(R.string.conta_subtitulo),
                ) {
                    Formulario(
                        estado = estado,
                        ofereceQr = ofereceQr,
                        email = viewModel.email,
                        senha = viewModel.senha,
                        vindoDe = anterior,
                        onEmail = { viewModel.email = it },
                        onSenha = { viewModel.senha = it },
                        onEntrar = viewModel::entrar,
                        onEsqueci = {
                            anterior = Modo.RECUPERAR
                            viewModel.abrirRecuperar()
                        },
                        onQr = {
                            anterior = Modo.QR
                            viewModel.abrirQr()
                        },
                    )
                }
            Modo.RECUPERAR ->
                DuasPartes(
                    titulo = stringResource(R.string.conta_recuperar_titulo),
                    texto = stringResource(R.string.conta_recuperar_texto),
                ) {
                    Recuperar(
                        estado = estado,
                        email = viewModel.email,
                        onEmail = { viewModel.email = it },
                        onEnviar = viewModel::recuperar,
                        onVoltar = viewModel::voltarAoFormulario,
                    )
                }
            Modo.QR ->
                EntrarComQr(
                    qr = estado.qr,
                    onNovo = viewModel::novoQr,
                    onVoltar = viewModel::voltarAoFormulario,
                )
        }
    }
}

/** Deitado, a explicação fica ao lado do formulário; em pé, em cima. As duas rolam se faltar altura. */
@Composable
private fun DuasPartes(
    titulo: String,
    texto: String,
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    val dimens = LocalDimens.current
    if (dimens.isLandscape) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = dimens.screenMargin * 2),
            horizontalArrangement = Arrangement.spacedBy(dimens.screenMargin * 2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cabecalho(titulo, texto, Modifier.weight(1f))
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = dimens.screenMargin, horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = conteudo,
            )
        }
    } else {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = dimens.screenMargin, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Cabecalho(titulo, texto, Modifier.widthIn(max = LarguraMaxima).fillMaxWidth())
            Column(
                modifier = Modifier.widthIn(max = LarguraMaxima).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = conteudo,
            )
        }
    }
}

@Composable
private fun Cabecalho(
    titulo: String,
    texto: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.lemuroid_name),
            style = MaterialTheme.typography.titleMedium,
            color = LemuroidColors.Accent,
        )
        Text(text = titulo, style = MaterialTheme.typography.headlineSmall, color = LemuroidColors.Text)
        Text(text = texto, style = MaterialTheme.typography.bodyMedium, color = LemuroidColors.TextSupport)
    }
}

@Composable
private fun Formulario(
    estado: ContaViewModel.Estado,
    ofereceQr: Boolean,
    email: String,
    senha: String,
    vindoDe: Modo,
    onEmail: (String) -> Unit,
    onSenha: (String) -> Unit,
    onEntrar: () -> Unit,
    onEsqueci: () -> Unit,
    onQr: () -> Unit,
) {
    val focoEmail = remember { FocusRequester() }
    val focoSenha = remember { FocusRequester() }
    val focoEntrar = remember { FocusRequester() }
    val focoEsqueci = remember { FocusRequester() }
    val focoQr = remember { FocusRequester() }

    FocoInicial(
        when (vindoDe) {
            Modo.FORMULARIO -> focoEmail
            Modo.RECUPERAR -> focoEsqueci
            Modo.QR -> focoQr
        },
    )

    CampoDeTexto(
        valor = email,
        rotulo = stringResource(R.string.conta_email),
        onValor = onEmail,
        foco = focoEmail,
        teclado = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        proximo = focoSenha,
    )
    CampoDeTexto(
        valor = senha,
        rotulo = stringResource(R.string.conta_senha),
        onValor = onSenha,
        foco = focoSenha,
        teclado = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        proximo = focoEntrar,
        transformacao = PasswordVisualTransformation(),
        onConcluir = onEntrar,
    )
    Aviso(estado, ofereceQr)
    BotaoPrincipal(
        texto = stringResource(if (estado.enviando) R.string.conta_entrando else R.string.conta_entrar),
        foco = focoEntrar,
        onClick = onEntrar,
    )
    if (ofereceQr) BotaoSecundario(stringResource(R.string.conta_usar_qr), focoQr, onQr)
    BotaoSecundario(stringResource(R.string.conta_esqueci), focoEsqueci, onEsqueci)
}

@Composable
private fun Recuperar(
    estado: ContaViewModel.Estado,
    email: String,
    onEmail: (String) -> Unit,
    onEnviar: () -> Unit,
    onVoltar: () -> Unit,
) {
    val focoEmail = remember { FocusRequester() }
    val focoEnviar = remember { FocusRequester() }
    FocoInicial(focoEmail)

    CampoDeTexto(
        valor = email,
        rotulo = stringResource(R.string.conta_email),
        onValor = onEmail,
        foco = focoEmail,
        teclado = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
        proximo = focoEnviar,
        onConcluir = onEnviar,
    )
    Aviso(estado)
    BotaoPrincipal(
        texto =
            stringResource(
                if (estado.enviando) R.string.conta_recuperar_enviando else R.string.conta_recuperar_enviar,
            ),
        foco = focoEnviar,
        onClick = onEnviar,
    )
    BotaoSecundario(stringResource(R.string.conta_voltar), remember { FocusRequester() }, onVoltar)
}

@Composable
private fun EntrarComQr(
    qr: Qr,
    onNovo: () -> Unit,
    onVoltar: () -> Unit,
) {
    val dimens = LocalDimens.current
    if (dimens.isLandscape) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = dimens.screenMargin, vertical = 12.dp)) {
            // Grande o bastante para ler do sofá, sem tomar a coluna das instruções.
            val lado = minOf(maxHeight, maxWidth * 0.4f, 360.dp)
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(dimens.screenMargin, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ImagemDoQr(qr, Modifier.size(lado))
                Column(
                    modifier =
                        Modifier
                            .weight(1f, fill = false)
                            .widthIn(max = LarguraMaxima)
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp),
                    // TV de 720p pode ter só 360 dp de altura: tudo tem de caber sem rolar.
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PassosDoQr(qr, onNovo, onVoltar)
                }
            }
        }
    } else {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = dimens.screenMargin, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ImagemDoQr(qr, Modifier.size(240.dp))
            Column(
                modifier = Modifier.widthIn(max = LarguraMaxima).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PassosDoQr(qr, onNovo, onVoltar)
            }
        }
    }
}

@Composable
private fun ImagemDoQr(
    qr: Qr,
    modifier: Modifier,
) {
    if (qr is Qr.Esperando) {
        val imagem = remember(qr.url) { ContaQr.imagem(qr.url) }
        Image(
            bitmap = imagem,
            contentDescription = stringResource(R.string.conta_qr_descricao),
            modifier = modifier,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.None,
        )
    } else {
        Box(modifier.background(LemuroidColors.Surface))
    }
}

@Composable
private fun PassosDoQr(
    qr: Qr,
    onNovo: () -> Unit,
    onVoltar: () -> Unit,
) {
    val focoVoltar = remember { FocusRequester() }
    val focoNovo = remember { FocusRequester() }
    val pedeBotao = (qr as? Qr.Expirado)?.pedeBotao == true || (qr as? Qr.Erro)?.pedeBotao == true
    FocoInicial(if (pedeBotao) focoNovo else focoVoltar)

    val corpo = MaterialTheme.typography.bodyMedium
    Text(
        text = stringResource(R.string.conta_qr_titulo),
        style = MaterialTheme.typography.titleLarge,
        color = LemuroidColors.Text,
    )
    if (qr is Qr.Esperando) {
        Text(stringResource(R.string.conta_qr_passo_1), style = corpo, color = LemuroidColors.Text)
        Text(stringResource(R.string.conta_qr_passo_2, qr.endereco), style = corpo, color = LemuroidColors.Text)
        Text(qr.codigo, style = MaterialTheme.typography.headlineMedium, color = LemuroidColors.Accent)
        Text(stringResource(R.string.conta_qr_passo_3), style = corpo, color = LemuroidColors.Text)
    }
    Text(
        text =
            stringResource(
                when (qr) {
                    is Qr.Carregando -> R.string.conta_qr_carregando
                    is Qr.Esperando -> R.string.conta_qr_esperando
                    is Qr.Expirado -> R.string.conta_qr_expirado
                    is Qr.Erro -> R.string.conta_qr_erro
                },
            ),
        style = corpo,
        color = LemuroidColors.TextSupport,
    )
    if (pedeBotao) BotaoPrincipal(stringResource(R.string.conta_qr_novo), focoNovo, onNovo)
    BotaoSecundario(stringResource(R.string.conta_voltar), focoVoltar, onVoltar)
}

@Composable
private fun Aviso(
    estado: ContaViewModel.Estado,
    ofereceQr: Boolean = false,
) {
    val mensagem = estado.mensagem ?: return
    val texto =
        if (mensagem == ContaViewModel.Mensagem.PRIMEIRO_ACESSO_SEM_NAVEGADOR && !ofereceQr) {
            R.string.conta_primeiro_acesso_so_endereco
        } else {
            mensagem.texto
        }
    Text(
        text = stringResource(texto),
        style = MaterialTheme.typography.bodyMedium,
        color = if (mensagem.erro) MaterialTheme.colorScheme.error else LemuroidColors.Text,
    )
    estado.urlPorExtenso?.let {
        SelectionContainer {
            Text(text = it, style = MaterialTheme.typography.bodyMedium, color = LemuroidColors.Accent)
        }
    }
}

@Composable
private fun BotaoPrincipal(
    texto: String,
    foco: FocusRequester,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().focusHighlight(RaioBotao).focusRequester(foco),
    ) {
        Text(texto, textAlign = TextAlign.Center)
    }
}

@Composable
private fun BotaoSecundario(
    texto: String,
    foco: FocusRequester,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().focusHighlight(RaioBotao).focusRequester(foco),
    ) {
        Text(texto, textAlign = TextAlign.Center)
    }
}

/** Foco para o controle. No toque não faz nada: focar o campo abriria o teclado sem pedir. */
@Composable
private fun FocoInicial(foco: FocusRequester) {
    val entrada = LocalInputModeManager.current
    LaunchedEffect(foco) {
        if (!entrada.emToque) foco.requestFocus()
    }
}

private val InputModeManager.emToque: Boolean get() = inputMode == InputMode.Touch

private val KeyEvent.ehOk: Boolean
    get() = key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter

/**
 * Campo de texto para controle e para toque.
 *
 * O campo do Compose abre o teclado assim que ganha foco: passando pelo D-pad, o teclado cobriria
 * a TV a cada campo. Por isso quem recebe o foco do controle é a moldura, e o texto só o ganha
 * com OK. No toque a moldura não existe e o campo se comporta como sempre.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CampoDeTexto(
    valor: String,
    rotulo: String,
    onValor: (String) -> Unit,
    foco: FocusRequester,
    teclado: KeyboardOptions,
    proximo: FocusRequester,
    transformacao: VisualTransformation = VisualTransformation.None,
    onConcluir: () -> Unit = {},
) {
    // Lido na hora, nunca guardado na composição: o mesmo toque que muda o modo já pede o foco.
    val entrada = LocalInputModeManager.current
    val gerenteDeFoco = LocalFocusManager.current
    val tecladoVirtual = LocalSoftwareKeyboardController.current
    val focoDoTexto = remember { FocusRequester() }
    var editando by remember { mutableStateOf(false) }

    LaunchedEffect(editando) {
        if (editando) focoDoTexto.requestFocus()
    }

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .focusHighlight(RaioCampo)
                .focusRequester(foco)
                .focusProperties { canFocus = !entrada.emToque }
                .onKeyEvent {
                    // No soltar: o OK que abre o campo não pode chegar ao texto já focado.
                    if (!editando && it.ehOk && it.type == KeyEventType.KeyUp) {
                        editando = true
                        true
                    } else {
                        false
                    }
                }
                .focusable(),
    ) {
        OutlinedTextField(
            value = valor,
            onValueChange = onValor,
            label = { Text(rotulo) },
            singleLine = true,
            visualTransformation = transformacao,
            keyboardOptions = teclado,
            keyboardActions =
                KeyboardActions(
                    onNext = {
                        if (entrada.emToque) gerenteDeFoco.moveFocus(FocusDirection.Next) else proximo.requestFocus()
                    },
                    onDone = {
                        tecladoVirtual?.hide()
                        if (entrada.emToque) gerenteDeFoco.clearFocus() else proximo.requestFocus()
                        onConcluir()
                    },
                ),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .focusRequester(focoDoTexto)
                    .focusProperties { canFocus = entrada.emToque || editando }
                    // Também no toque: teclado físico tira o Android do modo de toque no meio da
                    // digitação, e sem isto o campo perderia o foco e as letras seguintes.
                    .onFocusChanged { editando = it.isFocused }
                    .onPreviewKeyEvent { tecla ->
                        val sentido =
                            when (tecla.key) {
                                Key.DirectionUp -> FocusDirection.Up
                                Key.DirectionDown -> FocusDirection.Down
                                else -> null
                            }
                        when {
                            sentido != null -> {
                                if (tecla.type == KeyEventType.KeyDown) gerenteDeFoco.moveFocus(sentido)
                                true
                            }
                            // Teclado fechado com Voltar: o OK do controle abre de novo.
                            tecla.key == Key.DirectionCenter -> {
                                if (tecla.type == KeyEventType.KeyUp) tecladoVirtual?.show()
                                true
                            }
                            else -> false
                        }
                    },
        )
    }
}
