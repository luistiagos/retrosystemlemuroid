# Login com a conta da Área de Membros (memberarea)

Pedido do dono (2026-12-17): planejar o login no app "de maneira semelhante" ao **webarcade**
(`D:\projects\webarcade`, feature `docs/features/implementado/2026-12-10-login-conta-memberarea/`) e ao
**retrobatnew** (`C:\projects\retrobatnew\source`, feature `docs/features/concluido/direito-de-acesso-por-conta/`).

As decisões da seção 3 foram tomadas pelo dono em 2026-12-17. O que já foi implementado está na 8.1; o que falta, na 10.

---

## 1. Problema

O Lemuroid (RetroGameSystem Android) abre para qualquer um que tenha o APK. Os outros dois produtos da loja já
pedem a conta da Área de Membros (`digitalmemberarea.digitalstoregames.com`) e conversam com a mesma API de apps
(`/api/app/...`), que o próprio backend documenta como "as rotas que os apps (RetroBat, **Lemuroid**, ...) chamam".
Falta o adaptador Android.

## 2. Análise (o que foi aberto e o que se descobriu)

### 2.1 Backend (somente leitura — não muda)

`C:\projects\digitalstoregamesproject\digitalstoregamesbackend\mysite\appapi.py` (611 linhas), blueprint
`/api/app`, base de produção `https://digitalstoregames.pythonanywhere.com`:

| Rota | Função | Respostas (o cliente escolhe a frase pelo `error`, nunca pelo `message`) |
|---|---|---|
| `POST /api/app/account/login` `{app, device_nome, lang, email, password}` | `atender_conta_login` (l. 298) | `200 {snapshot, device_token}` · `400 entrada_invalida` · `401 senha_invalida` · `403 conta_inativa` · `409 primeiro_acesso + url` · `429 muitas_tentativas` · `503 indisponivel` |
| `POST /api/app/account/session` (Bearer) `{app, device_nome, lang}` | `atender_conta_session` (l. 340) | `200 {snapshot}` · `410 revogado` (**único** código que tira da conta) · `401 nao_autorizado` (contrato: **mantém** o app aberto) · `429` · `503` |
| `POST /api/app/account/forgot-password` `{app, device_nome, lang, email}` | `atender_conta_esqueci` (l. 363) | `200 {ok}` com ou sem conta · `429` · `503` |
| `POST /api/app/device/start` `{app, device_nome}` | `atender_start` (l. 420) | `{device_code, user_code, verification_uri, verification_uri_complete, expires_in: 600, interval: 5}` |
| `POST /api/app/device/poll` `{app, device_code}` | `atender_poll` (l. 440) | `428 pendente` · `200 {snapshot, device_token}` (uma vez) · `410 expirado` · `404` · `429` |
| `POST /api/app/logout` (Bearer) `{app}` | `atender_logout` (l. 231) | `200` (repetido/desconhecido também) · `401` sem token · `503` |

- `_APP_RE = ^[a-z0-9_.-]{1,32}$` (l. 64); `device_nome` cortado em 80; `lang ∈ {ptbr, en, es}`, desconhecido vira `ptbr`.
- `LIMITES` (l. 85): `conta_login` 5/15 min por e-mail e 20/15 min por IP; `conta_session` 30/h por token;
  `start` 10/10 min por IP; `poll` 30/min por `device_code`; `conta_esqueci` 5/h por e-mail.
- `device_token` não expira (só revogação: "Sair" ou ficha do cliente no admin) — casa com "entra uma vez só".
- `snapshot` = JWS ES256 do direito (`direito.assinar`), com `systems` (mnemônicos do romsrepository) e `slices`.
  O retrobat verifica a assinatura (duas chaves públicas de produção `dsg-2026-10-a` / reserva `dsg-2026-10-b`);
  o webarcade descarta o snapshot (fase "basta ter conta").
- Página `/ativar?code=` da Área de Membros já aprova o QR ponta a ponta (usada pelos dois projetos).

### 2.2 Como os dois projetos fizeram (o que copiar)

| Aspecto | webarcade (React, Xbox) | retrobatnew (ES C++, Windows) | Para o Lemuroid |
|---|---|---|---|
| Quem precisa entrar | todos | só a edição nova `conta`; as 11 antigas não mudam (EARS-28) | **decisão D1** |
| Filtro por sistema | não (só "ter conta") | sim, pelo snapshot assinado | **decisão D2** |
| Tela | e-mail/senha padrão + botão "Entrar com o celular (QR)" | idem + "Esqueci minha senha" no app + "Crie sua senha" no navegador | igual (retrobat é o mais completo) |
| Sessão | `localStorage` `rgs.sessao.v1` | cofre DPAPI, só "Sair"/410 apagam | `SharedPreferences` privada, excluída do backup (2.4) |
| Abertura | entra na hora com o token salvo; valida em segundo plano | consulta com prazo de 5 s, sem rede abre com o último direito | entra na hora; valida em segundo plano (sem bloquear) |
| Erros que deslogam | só `410 revogado` | só `410 revogado` e "Sair" | só `410 revogado` e "Sair" |
| QR | lib local (`qrcode-generator`), nunca serviço externo | `QrComponent` local | lib local (2.5) |
| Sair | botão na barra superior, confirmação, `logout` em melhor esforço | menu "Conta: fu***@…" + "Sair da conta" | Ajustes (mobile e TV) |
| Idiomas | pt/en/es | pt-BR/en/es | `values` (en), `values-pt-rBR`, `values-es-rES` |
| `app` | `rgs-web` | (RetroBat) | **decisão D3** (sugestão `rgs-android`) |

Hipóteses que os dois já descartaram e valem aqui também:
- **Validar a sessão bloqueando a abertura**: backend fora/offline trancaria quem já entrou → não.
- **Tratar `401` da sessão como logout**: contraria o contrato do backend → não; só `410`.
- **QR por serviço externo** (`api.qrserver.com`): vaza o código para terceiro e não funciona offline de rede
  local → não.
- **Só e-mail/senha**: em TV box o teclado virtual é ruim/ausente (MXQ e clones) → QR é obrigatório como opção.

### 2.3 Lemuroid — pontos de entrada (onde o portão tem de estar)

Manifesto (`lemuroid-app/src/main/AndroidManifest.xml`):
- `mobile/feature/main/MainActivity` — `LAUNCHER`. `onCreate` (l. 200): `installSplashScreen()` →
  `enableEdgeToEdge` → `super.onCreate` → `setContent { MainScreen(...) }` → `reviewManager`, `updateViewModel.checkOnStartup()`,
  pedidos de bateria/notificação. **Portão entra antes do `setContent`.**
- `tv/main/MainTVActivity` — `LEANBACK_LAUNCHER`. `onCreate` (l. 57): `installSplashScreen()` → `super.onCreate` →
  `setContentView(activity_tv_main)` → ViewModel, permissões legadas, `TVAppUpdateDialog`, aviso de crash de core.
  **Portão entra antes do `setContentView`.**
- `shared/game/ExternalGameLauncherActivity` — **exportada**, deep link `retrogamesystem://<appId>/play-game/id/<id>`
  (gerado por `shared/deeplink/DeepLink.kt`, usado pelos atalhos fixados e pelo canal da TV). `onCreate` (l. 56) vai
  direto ao `loadGame(gameId)`. **Abre jogo sem passar pela Main → precisa do portão** (sem sessão: abre a tela de
  login e não lança o jogo).
- Atividades do `:game` (`GameActivity`, `TVGameActivity`, menus) não são exportadas: só chegam por uma das três
  acima. Não precisam de portão (e o `:game` não deve ler a sessão — 1 processo, 1 dono).
- `MainProcessInitializer` (quick-load do catálogo, workers) roda antes de qualquer UI e não fala com a loja: pode
  continuar rodando sem sessão.

### 2.4 Lemuroid — infraestrutura reaproveitável

- **HTTP**: `LemuroidApplicationModule.okHttpClient()` (l. 343) — `@PerApp`, `applyConscryptTls()` (TLS moderno em
  Android 5–7, essencial para TV box), timeouts de 1 min. O cliente da conta usa `okHttpClient.newBuilder()` com
  timeouts curtos (10 s conexão / 15 s leitura).
- **JSON**: `org.json.JSONObject`, já usado pela telemetria (`TelemetryReporter.postJson`, l. 191) — sem dependência nova.
- **Telemetria**: `TelemetryReporter.report(component, ...)` → projeto `retrogamesystem/<component>`; o retrobat
  passou a mandar `account_id` em todo erro (feature `telemetria-com-a-conta-do-cliente`). Fica como task opcional (T9).
- **Intent implícita** (abrir "Crie sua senha" no navegador): só por `startActivitySafely` com `fallbackMessage`
  mostrando a URL por extenso (pitfall 9 — TV sem navegador). Mesmo desfecho do EARS-36 do retrobat.
- **Toast**: só `displayToast` (pitfall 7).
- **Backup**: `android:allowBackup="true"` (manifesto l. 48) **sem** `fullBackupContent`/`dataExtractionRules` →
  o Auto Backup (API 23+) levaria o `device_token` para outro aparelho na restauração. Duas máquinas com o mesmo
  token = a ficha do cliente mostra um aparelho só, e "Sair" num desloga o outro no 410. **Excluir o arquivo de
  sessão do backup** (equivalente ao EARS-23 do retrobat).
- **Cripto em repouso**: Keystore AES só existe a partir da API 23 e é instável em TV box; `SharedPreferences`
  `MODE_PRIVATE` já é a fronteira (sandbox do app). Sem `EncryptedSharedPreferences` (exige API 23).
- **Design system** (mobile): `LemuroidColors`, `LocalLemuroidTypography`, `LocalDimens`, `FocusHighlight`,
  `LocalVisualQuality` — a tela de login usa só isso.
- **TV**: tokens de `leanback-colors.xml`, `TVTypography`, diálogo com `R.style.LemuroidTVDialog`.

### 2.5 QR no Android

- Biblioteca pequena, pura Java, sem API de framework: **`io.nayuki:qrcodegen`** (MIT, um arquivo) ou
  `com.google.zxing:core` **3.3.3** (a última que não exige Java 8/API 24 sem desugaring). Recomendo nayuki:
  menor, só gera (não lê). Desenho como `Canvas` / `ImageBitmap` local.
- Dependência nova ⇒ **rodar `audit_dex_api_level.py` no release** (pitfall 16, regra de convenção).

### 2.6 O que ainda não foi aberto (abrir antes da task correspondente)

- `mobile/feature/settings/general/SettingsScreen.kt` e `tv/settings/TVSettingsFragment.kt` + `res/xml/tv_settings.xml`
  → onde entra "Conta: fu***@…" / "Sair da conta" (T7).
- `shared/roms/RomSystemMapper.kt::toEndpointSystem` → mapa `systemId` → mnemônico, só se D2 = filtrar (fase 2).
- `SaveQueueManager` (retoma downloads no boot) → o que acontece com a fila depois de "Sair" (T7).
- `MainActivity.MainScreen` / navegação → se o login vira rota do `NavHost` ou Activity própria (decisão de desenho
  na T4; a recomendação abaixo é Activity própria).

---

## 3. Decisões do dono

**Decidido pelo dono em 2026-12-17:** "D1 - de acordo, D2 - de acordo, D3 - de acordo, D4 - de acordo" — as quatro
recomendações da tabela abaixo valem: (D1) login só no canal com `contaObrigatoria=true`, padrão desligado;
(D2) fase 1 sem filtro por sistema, snapshot guardado; (D3) `app = "rgs-android"`; (D4) e-mail/senha padrão também
na TV, QR em botão logo abaixo de "Entrar".

**D5, decidido pelo dono em 2026-12-17 (durante a T4):** "retire a entrada via qrcode, não faz sentido no próprio
celular". O botão "Entrar com o celular" some em telefone e continua na TV e na TV box. Critério
(`ContaPortao.ofereceQr`): é TV (`TVHelper.isTV`) **ou** não tem telefonia — e não "qual interface abriu", porque TV box
genérica que não se declara TV abre a interface de celular e é quem mais precisa do QR. Tablet sem chip mostra o QR.

| # | Pergunta | Opções | Recomendação |
|---|---|---|---|
| **D1** | Quem passa a precisar de login? | (a) todo mundo, inclusive quem já tem o app (webarcade); (b) só um canal/build novo, como a edição `conta` do retrobat | **(b)**: flag de build `contaObrigatoria` (gradle property → `BuildConfig.CONTA_OBRIGATORIA`, padrão `false`). Comprador antigo sem conta na Área de Membros ficaria trancado fora pelo update automático (`AppUpdateManager`) — e o público é TV box sem suporte fácil. Ligar para todos depois é trocar o padrão. |
| **D2** | Filtrar sistemas pelo que a conta comprou? | (a) não, basta ter conta (webarcade); (b) sim, pelo snapshot assinado (retrobat) | **(a) na fase 1**, guardando o snapshot. (b) vira fase 2: exige verificar ES256 (2 chaves), mapear mnemônico ↔ `systemId`, filtrar catálogo, busca, favoritos, Descubra, deep link e download — superfície grande. |
| **D3** | Valor de `app` (aparece na ficha do cliente) | `rgs-android`, `lemuroid`, ... | `rgs-android` (casa com `rgs-web`). |
| **D4** | Na TV, qual a entrada padrão? | (a) e-mail/senha, QR atrás de botão (igual aos outros); (b) QR primeiro | **(a)** com o botão do QR logo abaixo de "Entrar" e foco inicial no e-mail; o texto do botão diz "sem digitar". Mantém o mesmo guia de suporte para os três produtos. |

---

## 4. Visão do usuário de TV box

1. **Só com o controle**: sim. Todos os elementos são focáveis em ordem (e-mail → senha → Entrar → Esqueci →
   Entrar com o celular; na tela, o QR vem antes do Esqueci, por D4), com foco visível (`FocusHighlight`). O QR dispensa digitação. D-pad no campo de texto
   abre o IME com OK; Voltar fecha o IME antes de sair da tela.
2. **Cabe em 720p e 720×1280**: deitado = duas colunas (formulário | instrução), em pé = uma coluna com rolagem.
   O modo QR cabe sem rolar em 1280×720 (QR ≥ 180 dp para ser lido a 2 m). Prova por print nos dois.
3. **Android 5 / 1 GB**: sem API nova; HTTP pelo OkHttp+Conscrypt já usado; QR gerado em ~ms; nenhum efeito além do
   permitido em `LITE`. Relógio errado em TV box quebra TLS → cai em "sem internet" (frase do EARS-9), nunca crash.
4. **pt-BR e inglês** (`values-pt-rBR`, `values`) + espanhol (`values-es-rES`), como nos outros dois produtos.

## 5. Critérios de aceite (EARS)

Válidos quando `BuildConfig.CONTA_OBRIGATORIA = true` (D1-b). Com `false`, nada abaixo executa.

**Entrada**
- **EA-1.** QUANDO o app abre sem sessão salva (por qualquer entrada: ícone, Leanback, deep link/atalho/canal da TV),
  O SISTEMA DEVE mostrar a tela "Entrar" e NUNCA o catálogo nem um jogo.
- **EA-2.** QUANDO e-mail e senha corretos, O SISTEMA DEVE mostrar "Entrando…", gravar a sessão e abrir a tela
  principal certa (mobile ou TV) — e, se a entrada foi um deep link, abrir o jogo pedido.
- **EA-3.** SE `401 senha_invalida` → "E-mail ou senha inválidos."; `403` → "Conta inativa. Fale com o suporte.";
  `429` → "Muitas tentativas. Aguarde alguns minutos."; rede/timeout → "Sem conexão com a internet.";
  `503`/5xx → "Servidor indisponível. Tente de novo em instantes."; nunca código HTTP nem `message` cru.
- **EA-4.** SE `409 primeiro_acesso`, O SISTEMA DEVE abrir a `url` no navegador; sem navegador, mostrar a URL por
  extenso e a sugestão "ou use Entrar com o celular".
- **EA-5.** "Esqueci minha senha" pede o e-mail e chama `forgot-password`; resposta igual com ou sem conta
  ("Se houver uma conta, enviamos um e-mail."); `429`/rede/503 como no EA-3.
- **EA-6.** (só onde `ContaPortao.ofereceQr`, ver D5) "Entrar com o celular": mostra QR de `verification_uri_complete`, o `user_code` e o endereço curto;
  faz polling no `interval`; `200` entra sozinho (EA-2); `410 expirado` gera outro código sem o cliente pedir, até 6
  vezes, depois botão "Gerar novo código"; sair da tela de QR para o polling.

**Sessão**
- **EA-7.** QUANDO há sessão salva, O SISTEMA DEVE abrir direto, sem esperar a rede, e validar em segundo plano
  (`account/session`).
- **EA-8.** SE a validação responde `410 revogado`, O SISTEMA DEVE apagar a sessão e mostrar a tela de entrada com
  "Este aparelho saiu da sua conta. Entre de novo para continuar." — no próximo retorno à tela principal, nunca no
  meio de um jogo.
- **EA-9.** Rede, timeout, `401`, `429`, `503` ou resposta ilegível na validação NUNCA tiram da conta.
- **EA-10.** A sessão NÃO DEVE viajar no backup/restauração do Android para outro aparelho.
- **EA-11.** A sessão sobrevive a update do app (mesmo `applicationId`).

**Conta nos Ajustes**
- **EA-12.** Ajustes (mobile e TV) mostram "Conta: fu***@exemplo.com" e "Sair da conta".
- **EA-13.** "Sair da conta" pede confirmação; no Sim apaga a sessão local, chama `logout` em melhor esforço (rede
  caída não impede sair) e volta à tela de entrada.

**Observabilidade**
- **EA-14.** Cada desfecho de login/validação vai ao log (`Timber`) com o código, nunca com senha nem token.

## 6. Superfícies

| Superfície | O que muda |
|---|---|
| UI mobile (Compose) | nova `ContaActivity` (tela Entrar / Recuperar senha / QR), design system; item "Conta" nos Ajustes |
| UI TV (Leanback/foco) | a mesma `ContaActivity` em Compose com foco D-pad (não é Leanback; é uma tela cheia); item "Conta"/"Sair" em `tv_settings.xml` |
| processo `:game` | n/a — nunca lê a sessão; o portão fica antes dele |
| catálogo e banco | n/a na fase 1 (D2-a). Fase 2: filtro por sistema |
| download de ROM/BIOS | n/a na fase 1; decidir se "Sair" pausa a fila (T7) |
| Configurações e preferências | nova `SharedPreferences` `conta_prefs` (excluída do backup); flag de build |
| telemetria | opcional (T9): `account_id` no report; nunca e-mail |
| cores/LibretroDroid | n/a |
| publicação (`build-and-upload.ps1`) | canal com `-PcontaObrigatoria=true` (D1-b); guia do agente de suporte e manual: fora deste repo |

## 7. Desenho

Pacote novo `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/shared/conta/`:

- `ContaSessao.kt` — `ler(context): Sessao?`, `gravar(...)`, `limpar()`; prefs `conta_prefs`, chave versionada
  `sessao.v1` (JSON `{token, email, origem, snapshot, gravadaEm}`); JSON corrompido = sem sessão; leitura síncrona
  (é um `getString`, cabe na splash).
- `ContaApi.kt` — `entrarComSenha`, `esqueciSenha`, `iniciarQr`, `consultarQr`, `validarSessao`, `sair`. Retorno
  `Resultado(status: Int, json: JSONObject?)`; rede/timeout → `status = 0`; **nunca lança** (como `api.js` do
  webarcade). Base `BuildConfig.CONTA_API_URL` (padrão produção). `deviceNome()` = `"${MANUFACTURER} ${MODEL}"` ≤ 80;
  `lang()` pelo `Locale` (pt → `ptbr`, es → `es`, resto → `en`). Corpo por `org.json`, cliente
  `okHttpClient.newBuilder()` com timeouts curtos.
- `ContaPortao.kt` — `precisaEntrar(context): Boolean` = `CONTA_OBRIGATORIA && ContaSessao.ler() == null`;
  `abrirEntrada(activity, destino)` monta o Intent explícito da `ContaActivity` com o destino (`MAIN_MOBILE`,
  `MAIN_TV`, ou o `Uri` do deep link) e faz `finish()`.
- `ContaValidacao.kt` — validação em segundo plano uma vez por processo (chamada da Main e da MainTV no `onStart`);
  só `410` limpa, e só se o token ainda for o mesmo (corrida com um login novo). Emite um `StateFlow<Boolean>`
  "revogado" que as duas Mains observam para ir à entrada.
- `ContaActivity.kt` + `ContaViewModel.kt` + `ContaScreen.kt` — estados `Formulario | Enviando | Recuperar | Qr`;
  polling do QR numa corrotina do `viewModelScope` com geração (resposta velha ignorada), recua até 30 s em erro;
  `concluido` impede dupla conclusão (senha e QR juntos). `ContaQr.kt` — matriz pela lib → `ImageBitmap`.
- Integração: 3 linhas no topo de `MainActivity.onCreate`, `MainTVActivity.onCreate`,
  `ExternalGameLauncherActivity.onCreate` (depois do `super.onCreate`, antes de qualquer `setContent`/`loadGame`):
  `if (ContaPortao.precisaEntrar(this)) { ContaPortao.abrirEntrada(this, destino); return }`.
  Activity com `finish(); return` em vez de `throw` (convenção do projeto).
- Backup: `res/xml/backup_rules.xml` (`fullBackupContent`, API 23–30) e `res/xml/data_extraction_rules.xml`
  (API 31+) excluindo `sharedpref/conta_prefs.xml`; ligados no `<application>`.

## 8. Tasks e prova

| # | Task | Arquivo / símbolo | Prova |
|---|---|---|---|
| T1 | Flag de build e URL da API | `lemuroid-app/build.gradle.kts` (`buildConfigField CONTA_OBRIGATORIA`, `CONTA_API_URL`, `CONTA_APP_ID`) | build com e sem `-PcontaObrigatoria=true`; `BuildConfig` gerado |
| T2 | Sessão persistente tolerante a falha | `shared/conta/ContaSessao.kt` | `src/test/.../conta/ContaSessaoTest.kt` (grava/lê, JSON corrompido, limpar, chave ausente) — Robolectric ou prefs falsas |
| T3 | Cliente da API da conta | `shared/conta/ContaApi.kt` | `ContaApiTest.kt` com `MockWebServer`: corpo/headers/Bearer, 200/401/403/409/410/428/429/503, rede caída → 0, timeout, `deviceNome` ≤ 80, `lang` |
| T4 | Tela de entrada (form, recuperar, QR) | `shared/conta/ContaActivity/ViewModel/Screen/Qr.kt`, strings en/pt-BR/es | `ContaViewModelTest.kt` (erro por código; QR 428→200 conclui; 410 renova; resposta velha ignorada; sair do QR para o polling; dupla conclusão); prints 720p e 720×1280; navegação só por D-pad no `lemu_tv_api25` |
| T5 | Portão nas três entradas | `MainActivity.onCreate`, `MainTVActivity.onCreate`, `ExternalGameLauncherActivity.onCreate`, `ContaPortao.kt` | e2e no AVD: sem sessão, ícone/Leanback/deep link (`adb shell am start ... play-game/id/<id>`) → tela Entrar; após entrar pelo deep link, o jogo abre |
| T6 | Validação em segundo plano | `ContaValidacao.kt` + observação nas duas Mains | `ContaValidacaoTest.kt` (só 410 limpa; 0/401/429/503 mantêm; token trocado no meio não é apagado); e2e com loja falsa devolvendo 410 |
| T7 | Conta nos Ajustes + Sair | `SettingsScreen.kt` (mobile), `tv_settings.xml` + `TVSettingsFragment.kt` (abrir antes) | teste: Sair limpa e chama `logout`; rede caída também sai; e2e nos dois |
| T8 | Sessão fora do backup | `res/xml/backup_rules.xml`, `data_extraction_rules.xml`, manifesto | `adb shell bmgr backupnow <pkg>` + `adb restore`/reinstalação: sem sessão após restaurar |
| T9 (opcional) | `account_id` na telemetria | `TelemetryReporter.report` (campo novo) | teste do corpo; confere no painel admin/errors |
| T10 | Dependência do QR auditada | `deps.kt` + `audit_dex_api_level.py` no release | saída do audit sem classe nova acima da API 21 |
| T11 | Fechamento | `./gradlew ktlintCheck`, `:lemuroid-app:lintFreeBundleDebug`, testes de unidade | tudo verde; e2e no `lemu_api21_1gb`, `lemu_tv_api25` e no moto g86 (QR lido de verdade com outro celular contra a produção, com conta de teste) |

**Prova sem tocar produção** (como `prova/fake-server.js` do webarcade e `tests/direito_loja_falsa.py` do retrobat):
build de teste com `-PcontaApiUrl=http://10.0.2.2:<porta>` contra uma loja falsa local; o `network_security_config`
precisa permitir cleartext **só** no build de teste (não no release).

### 8.1 Execução

**T1 (2026-12-17) — análise antes da edição.**
- `lemuroid-app/build.gradle.kts`: os campos de `BuildConfig` saem de `readGradleProperty(key)` (l. 27,
  `providers.gradleProperty`, vazio = ausente) e são escapados por `escapeBuildConfigValue` (l. 24); ficam no
  `defaultConfig` (l. 70–84). `buildFeatures.buildConfig = true` já está ligado (l. 264). Mesmo molde para os três
  campos novos.
- `-PcontaObrigatoria` aceita só `true`/`false` (qualquer outro valor derruba o build, para um erro de digitação no
  `build-and-upload.ps1` não publicar um canal sem portão).
- `res/xml/network_security_config.xml` (main) só abre cleartext para `thumbnails.libretro.com`; no API 28+ o
  resto é HTTPS obrigatório. A loja falsa (`http://10.0.2.2:<porta>`) precisa de cleartext para `10.0.2.2`: vai num
  `network_security_config.xml` em `src/debug/res/xml/` (sobrepõe o de main só no debug, mantendo o domínio do
  libretro). O release não muda.
- Prova: `:lemuroid-app:generateFreeBundleDebugBuildConfig` com e sem a flag e leitura do `BuildConfig.java` gerado.

**T1 — feita e provada.** `BuildConfig` de `freeBundle/debug`: sem flag → `CONTA_OBRIGATORIA = false`,
`CONTA_API_URL = "https://digitalstoregames.pythonanywhere.com"`, `CONTA_APP_ID = "rgs-android"`; com
`-PcontaObrigatoria=true -PcontaApiUrl=http://10.0.2.2:8787/` → `true` e `"http://10.0.2.2:8787"` (barra final
cortada); `-PcontaObrigatoria=sim` → build falha com `-PcontaObrigatoria deve ser true ou false, veio "sim"`.
`network_security_config` de debug sai no merge do `freeBundleDebug` com `10.0.2.2`.
- ktlint: as linhas novas deslocaram o passivo do `build.gradle.kts` → baseline do `lemuroid-app` regenerado (só
  números de linha). O `ktlintGenerateBaseline` também congelaria 5 apontamentos de `CoreDownloaderUrlTest.kt:35`
  (passivo do commit `697c9a8`); corrigido em vez de congelado (linha quebrada em `rawBase`).
- **Achado fora do escopo:** `./gradlew ktlintCheck` já estava vermelho antes desta feature em
  `:retrograde-app-shared:ktlintMainSourceSetCheck` — 5 × `no-blank-line-in-list` em `GameSystem.kt`
  (l. 2714, 2784, 2812, 2842, 3574), do commit `85a4e42` (catálogo PC-FX/DOS). Não corrigido aqui; precisa ser
  limpo antes do fechamento (T11), por esta ou por outra demanda.
- Ambiente: `%USERPROFILE%\.gradle\gradle.properties` **não existe** nesta máquina (o CLAUDE.md diz que existe), e
  o `org.gradle.java.home` do projeto aponta para um JDK ausente. Rodado com
  `-Dorg.gradle.java.home=D:/DevCaches/jdk-17 "-Dorg.gradle.jvmargs=-Xmx5120m -Dfile.encoding=UTF-8 -Djava.io.tmpdir=C:/Users/luist/AppData/Local/Temp/gradle_tmp"`.

**T2/T3 — análise antes da edição.**
- Testes de unidade do app não têm Robolectric; o molde é `SharedPreferences` falsa
  (`AzaharMigrationHandlerTest.FakePreferences`, l. 224). `org.json` do `android.jar` é stub no JVM de teste
  → `testImplementation("org.json:json")` (só teste, não entra no dex). `MockWebServer` 4.9.1 (= `versions.okHttp`
  em `buildSrc/src/main/java/deps.kt`) também só em teste.
- `ContaSessao` recebe `SharedPreferences` (o `de(context)` abre `conta_prefs` `MODE_PRIVATE`), para o teste não
  precisar de `Context`.
- `ContaApi` recebe `OkHttpClient` pronto (produção: o `@PerApp` de `LemuroidApplicationModule.okHttpClient`, l. 343,
  com `applyConscryptTls`, via `newBuilder()` com timeouts curtos), `baseUrl`, `appId`, `deviceNome`, `lang` — sem
  `BuildConfig`/`Build` dentro, testável no JVM. `TelemetryReporter.postJson` (l. 191) usa `HttpURLConnection` sem
  Conscrypt; não serve de molde para a conta (TV box com Android 5–7 precisa do TLS moderno).

**T2/T3 — feitas e provadas.** `ContaSessao.kt`, `ContaApi.kt`; `:lemuroid-app:testFreeBundleDebugUnitTest --tests '*.conta.*'`
→ `ContaSessaoTest` 11/11 e `ContaApiTest` 11/11; `:lemuroid-app:ktlintCheck` verde (baseline só com números de linha).
- O payload do `snapshot` (JWS) traz `em` = e-mail já mascarado pelo backend (`direito.py::assinar`): é o que os
  Ajustes mostram, inclusive no login por QR, em que o app não sabe o e-mail (`ContaSessao.emailDoSnapshot`).
- Erro do backend = `{"error": codigo, ...extras}`; `start`/`poll` usam `_validar`, que **recusa** (400)
  `device_nome` > 80, enquanto as rotas da conta só cortam → o corte é feito no app (`ContaApi.deviceNome`).
- `java.util.Base64` é API 26 e `android.util.Base64` é stub no teste → decodificador base64url próprio.

**T4 a T7 — análise (2026-12-17; arquivos da 2.6 abertos, nenhum código escrito).** Caminhos relativos a
`lemuroid-app/src/main/java/com/swordfish/lemuroid/app/`.
- **Activity própria, não rota do `NavHost`**: `MainActivity.MainScreen` (l. 264) já monta catálogo, fila e
  ViewModels; o login teria de ficar antes de tudo isso, e a TV não usa esse `NavHost`.
- **Base da `ContaActivity`**: `RetrogradeComponentActivity` (Compose; aplica `LocaleHelper.wrapContext` no
  `attachBaseContext`). O `onCreate` dela chama `AndroidInjection.inject(this)` → **sem**
  `@PerActivity @ContributesAndroidInjector abstract fun contaActivity()` em `LemuroidApplicationModule` (junto das
  l. 110–136) a Activity crasha. Com isso, `@Inject lateinit var okHttpClient: OkHttpClient` funciona.
- **Manifesto**: `exported` falso, tema `@style/LemuroidMaterialTheme`, processo principal. `MainActivity` e
  `MainTVActivity` não têm `configChanges`: a rotação recria, então o estado fica no ViewModel.
- **Gamepad**: botão A/B não navega sozinho em Compose. Reusar `BaseTVActivity.translateGamepadNavEvent(event)`
  (companion pública) no `dispatchKeyEvent` da `ContaActivity`.
- **Idioma**: o app tem idioma próprio (`LocaleHelper`: system/en/pt). `lang` sai de
  `resources.configuration.locale` da Activity, **não** de `Locale.getDefault()`. `configuration.locales` é API 24.
- **UI**: `AppTheme { }`; `LocalDimens.current.isLandscape` decide uma ou duas colunas; foco com
  `Modifier.focusHighlight(cornerRadius)` **antes** do clickable e de qualquer `clip`.
- **`startActivitySafely(intent, fallbackMessage)`** devolve `Boolean` e só aceita `@StringRes`: para o EA-4,
  passar `null` e, em `false`, mostrar a URL por extenso na própria tela.
- **ViewModel**: coroutines 1.6.4 → `testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.6.4")`;
  injetar o dispatcher de IO, porque a `ContaApi` é bloqueante.
- **Portão (T5)**: `MainActivity` e `MainTVActivity` → logo após `super.onCreate`, antes de
  `setContent`/`setContentView`. `ExternalGameLauncherActivity` → após `super.onCreate`, antes do
  `setShowWhenLockedCompat()`, e **fora** do `if (savedInstanceState == null)`. O `MainTVActivity` também recebe o
  deep link `open-leanback` (destino `MAIN_TV`).
- **Ajustes mobile (T7)**: item em `SettingsScreen` com `LemuroidCardSettingsGroup` + `LemuroidSettingsMenuLink`
  (molde em `MiscSettings`) e `AlertDialog` do Material3. **TV**: `Preference` em `tv_settings.xml` (molde
  `pref_key_reset_catalog`), chave tratada em `TVSettingsFragment.onPreferenceTreeClick`, resumo no `onResume`,
  diálogo com `AlertDialog.Builder(activity, R.style.LemuroidTVDialog)`. Com a flag desligada, esconder os dois itens.
- **"Redefinir ajustes" não desloga**: `SettingsInteractor.resetAllSettings` limpa as prefs padrão e as do harmony;
  `conta_prefs` é outro arquivo.
- **Fila de downloads (T7)**: `SaveQueueManager` é `@PerApp` e restaura a fila no `init`, disparado pela injeção da
  `MainActivity` (no `super.onCreate`, **antes** do portão). Logo, a fila persistida retoma mesmo sem sessão.
  Recomendação para a fase 1: não mexer (D2 = sem filtro por conteúdo, e o jogo baixado não abre sem passar pelo
  portão). O dono ainda não decidiu.

**T4 — complemento da análise (webarcade lido; nenhum código escrito ainda).**
- `webarcade .../login/index.js`: o que se copia é a máquina de estados — `geracaoQr` (resposta de `start` velha é
  ignorada, mas um `200` com token de `poll` velho **vale**: o token sai uma vez só), `concluido` único, renovação
  automática 6×, erro no `start` espera 15 s (429: 60 s), erro no `poll` dobra a espera até 30 s, `428` volta ao
  intervalo base. Botões **não** são desabilitados durante o envio (desabilitado perde o foco do controle).
- `appapi.py::atender_start`: `verification_uri` e `verification_uri_complete` podem vir `null` (área não ligada) →
  cair para `https://digitalmemberarea.digitalstoregames.com/ativar?code=`. `atender_conta_login` já faz
  `strip().lower()` no e-mail.
- `io.nayuki:qrcodegen:1.8.0` está no Maven Central (200); `javap` do `QrCode`: só `java.util.List/Arrays/Objects.requireNonNull`
  (API ≤ 19). `QrSegmentAdvanced` (kanji) não é usada; conferir no audit da T10.
- `BasicTextField` do Compose abre o teclado **ao ganhar foco**; na TV isso abriria o IME a cada passada do D-pad e já
  na abertura. Solução: o campo tem uma moldura focável, e só o OK (ou o toque) põe o foco no texto; o toque é
  distinguido por `LocalInputModeManager`.
- Relógio da validade do QR: `SystemClock.elapsedRealtime` (o relógio de parede de TV box salta ao sincronizar).
- `ContaApi` é classe final: extrair a interface `ContaServidor` para o teste do ViewModel com tempo virtual.

**T4 e T5 — feitas e provadas (2026-12-17).** Código em `shared/conta/`: `ContaServidor.kt` (interface, para o teste),
`ContaViewModel.kt`, `ContaQr.kt`, `ContaScreen.kt`, `ContaActivity.kt`, `ContaPortao.kt`; strings `conta_*` em
`values`, `values-pt-rBR`, `values-es-rES`; injetor, manifesto e `deps.libs.qrcodegen`.
- Unidade: `:lemuroid-app:testFreeBundleDebugUnitTest` → 216 testes, 0 falhas (`ContaViewModelTest` 22,
  `ContaQrTest` 1, `ContaApiTest` 11, `ContaSessaoTest` 11). `:lemuroid-app:ktlintCheck` verde (baseline só com
  números de linha: nenhuma entrada nova nem removida).
- e2e com `prova/loja_falsa.py` e build `-PdevAbi=x86 -PcontaObrigatoria=true -PcontaApiUrl=http://10.0.2.2:8787`:
  - `lemu_tv_api25` a 1280×720/320 dpi (640×360 dp, o pior caso), só D-pad: ícone e deep link sem sessão caem na tela
    Entrar; teclado só abre com OK e fecha com Voltar; NEXT/DONE do teclado da TV levam à senha e enviam; 401 e 409
    sem navegador (URL por extenso) com a frase certa; QR decodificado do print (OpenCV) bate com a URL; `410` pediu
    outro código sozinho; Voltar parou o polling; **deep link → login por QR → o jogo pedido abriu** (`TVGameActivity`,
    ROM de GB vazia); reaberto com sessão, vai direto à Main.
  - `lemu_api25_2gb` a 720×1280, por toque: abre sem teclado, sem o botão do QR (D5), login → Início; 409 abre o
    navegador.
  - Prints em `prova/`.
- **Bugs achados no e2e e corrigidos** (não reintroduzir em `CampoDeTexto`): (a) até o Android 8.1 a janela foca sozinha o primeiro
  item e abria o teclado na abertura → no toque, o fundo da tela é focável; (b) tecla física tira o Android do modo de toque e
  o campo perdia o foco no meio da digitação → `editando = it.isFocused`; (c) o modo de entrada tem de ser lido na
  hora do foco, não na composição, senão o primeiro toque depois do controle não abre o campo.
- TV box genérica declara fabricante "unknown": `ContaApi.deviceNome` o ignora.
- Para testar: `adb shell input keyevent 66` com o teclado da TV aberto digita a letra destacada; navegar até NEXT/DONE.
  O deep link espera até 30 s pelas tarefas do primeiro boot antes de abrir o jogo. `lemu_tv_api25` não roda em pé.
- **Ainda não provado:** release/R8 (T10), Android 5 (`lemu_api21_1gb`), aparelho real e QR lido por outro celular
  contra a produção (T11); espanhol só por tradução, sem print; botão "Gerar novo código" só por teste de unidade.

**T6 — análise antes da edição (2026-12-17).**
- `ContaSessao.limpar(tokenEsperado)` é `@Synchronized` e só apaga se o token ainda bate: cobre a corrida com um login
  novo. `ContaApi.post` nunca lança (rede → `status 0`) e loga só rota + tipo da falha.
- `account/session` `200` devolve `{snapshot}` novo (2.1): gravar o snapshot novo, também só se o token ainda bate
  (`ContaSessao.atualizarSnapshot(token, snapshot)`, `@Synchronized`, mesmo molde do `limpar`). E-mail exibido
  recalculado do snapshot; vazio → mantém o anterior.
- `prova/loja_falsa.py` l. 38–41: `session` devolve `estado['sessao']` com `error = revogado` no 410.
- Ambas as Mains são `ComponentActivity` (`RetrogradeComponentActivity` → `ComponentActivity`; `MainTVActivity` →
  `BaseTVActivity` → `ImmersiveActivity` → `RetrogradeActivity` → `FragmentActivity`) e são injetadas por Dagger;
  `OkHttpClient` é `@PerApp` sem qualificador (`LemuroidApplicationModule` l. 345) → `@Inject lateinit var`.
- `launchOnState(STARTED)` (`retrograde-util/.../LifecycleUtils.kt`) = `repeatOnLifecycle`: o bloco roda a cada
  `onStart` → é ali que se chama a validação (guardada por "uma vez por processo") e se coleta o `revogado`. O jogo
  roda no processo `:game`; a Main fica parada e só coleta de novo quando volta → EA-8 ("nunca no meio de um jogo").
- `revogado` é um `StateFlow` do processo: depois de um login novo no mesmo processo ele continuaria `true`. Por isso
  a Main só vai à entrada com `revogado && ContaPortao.precisaEntrar(this)` (sessão nova = não vai).
- Desenho: `ContaValidacao(sessao, servidor).validar(): Desfecho` (bloqueante, testável no JVM) +
  `ContaValidacao.acompanhar(activity, destino, http)` no companion (flag desligada = nada; uma vez por processo
  num escopo próprio de IO). Desfechos: `SEM_SESSAO`, `VALIDA`, `REVOGADA`, `MANTIDA` (rede/401/429/503/410 de token
  trocado); cada um vai ao `Timber` com o código (EA-14).

**T6 — feita e provada (2026-12-17).** `shared/conta/ContaValidacao.kt` (novo), `ContaSessao.atualizarSnapshot`,
`@Inject okHttpClient` + `ContaValidacao.acompanhar(this, destino, okHttpClient)` logo depois do portão em
`MainActivity.onCreate` e `MainTVActivity.onCreate`.
- Unidade: `ContaValidacaoTest` 7/7 (sem sessão não chama; 410 apaga; 0/401/429/500/503 mantêm; 410 com token trocado
  no meio não apaga; 200 grava o snapshot novo e o `em` dele; 200 sem snapshot mantém; 200 não sobrescreve sessão
  trocada no meio). Conta inteira: 52 testes, 0 falhas. `:lemuroid-app:ktlintCheck` verde (baseline só com números
  de linha).
- e2e no `lemu_api25_2gb` (build `-PdevAbi=x86_64 -PcontaObrigatoria=true -PcontaApiUrl=http://10.0.2.2:8787`,
  `prova/loja_falsa.py`), pelo ícone, com sessão salva:
  - `/controle/status/401` → `W ContaValidacao: Conta: validação sem veredito (401 outro); sessão mantida`; fica na
    `MainActivity`; `conta_prefs` intacto.
  - `/controle/revogar` → Main abre, ~1,4 s depois `I ContaValidacao: Conta: sessão revogada (410)` e `ContaActivity`
    com "Este aparelho saiu da sua conta…" (`prova/celular-720x1280-revogado.png`); `conta_prefs` vazio.
  - Login de novo **no mesmo processo** (pid igual, `revogado` ainda `true`) → `MainActivity` e fica: a guarda
    `precisaEntrar` funciona.
- **Não provado por e2e:** a TV (o código é a mesma linha; fica para o e2e da T7 no `lemu_tv_api25`) e a resposta 410
  chegando com um jogo aberto (EA-8) — garantido pelo desenho (`repeatOnLifecycle(STARTED)` na Main, jogo no
  processo `:game`), sem atraso configurável na loja falsa para reproduzir.

**T7 — análise antes da edição (2026-12-17).** Caminhos relativos a `lemuroid-app/src/main/`.
- Mobile: `SettingsScreen` (`.../settings/general/SettingsScreen.kt`) recebe só lambdas; a `MainActivity` o monta na
  rota `MainRoute.SETTINGS` (l. ~678). Grupo novo "Conta" no fim da página, com um item no molde de
  `ResetCatalogItem` (`LemuroidSettingsMenuLink` + `AlertDialog` Material3 com `TextButton`). O e-mail e o
  "Sair" chegam por parâmetros (`contaEmail: String?` — `null` = flag desligada, grupo some; `onSairDaConta`).
- TV: os Ajustes são **outra Activity** (`TVSettingsFragment` dentro da `TVSettingsActivity`), com a
  `MainTVActivity` embaixo na pilha. `abrirEntrada` só fecha a Activity que chama → o Voltar da tela "Entrar" cairia
  de volta no catálogo. Logo, o "Sair" abre a entrada com `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TASK`
  (parâmetro novo `limparTarefa` em `ContaPortao.abrirEntrada`; o portão e a revogação da T5/T6 não mudam). Vale
  também no celular.
- TV: `Preference` com chave nova `pref_key_conta_sair` em `keys.xml`, numa `PreferenceCategory` própria no fim de
  `tv_settings.xml`; resumo ("Conta: …") no `onResume`; categoria `isVisible = CONTA_OBRIGATORIA`. Diálogo com
  `AlertDialog.Builder(activity, R.style.LemuroidTVDialog)` (regra 9 do design system; o "Restaurar catálogo"
  vizinho não segue a regra — fora do escopo).
- `TVSettingsFragment` não injeta `OkHttpClient` (injeção por `AndroidSupportInjection`; o `OkHttpClient` é `@PerApp`)
  → `@Inject lateinit var okHttpClient`.
- Lógica do "Sair" em `shared/conta/ContaSaida.kt` (testável no JVM): `limparLocal(): String?` apaga a sessão na hora
  e devolve o token; `avisarServidor(token)` chama `ContaServidor.sair` (que nunca lança) num escopo de IO do
  processo, depois de já ter navegado — rede caída não segura a saída (EA-13). Log só com o código (EA-14).
- Strings novas `conta_ajustes_*` em en/pt-BR/es.

**T7 — feita e provada (2026-12-17).** `shared/conta/ContaSaida.kt` (novo), `ContaPortao.abrirEntrada(limparTarefa)`,
`ContaPortao.emailNosAjustes`; mobile: `ContaSettings` no fim do `SettingsScreen` (parâmetros `contaEmail`/`onSairDaConta`,
ligados na `MainActivity`); TV: categoria `pref_key_conta_categoria` + `pref_key_conta_sair` em `tv_settings.xml`
(invisível por padrão), `refreshContaPreference` no `onResume` e `handleSairDaConta` no `TVSettingsFragment`, com
`@Inject okHttpClient`; strings `conta_ajustes_*` em en/pt-BR/es.
- Unidade: `ContaSaidaTest` 3/3 (sai e avisa com o token; rede caída não devolve a sessão; sem sessão não há token).
  App inteiro: 226 testes, 0 falhas. `:lemuroid-app:ktlintCheck` verde; baseline regenerado, comparado ignorando o
  número da linha: nenhuma entrada nova nem removida.
- e2e `lemu_api25_2gb` (x86_64, loja falsa): Ajustes ▸ "Conta" / "Sair da conta" / "Conta: ok***@x.com"
  (`prova/celular-720x1280-ajustes-conta.png`), diálogo (`prova/celular-720x1280-sair-confirmar.png`); Sair →
  `conta_prefs` vazio, a loja recebeu `logout` com o token, pilha só com a `ContaActivity`, Voltar → launcher. Com a
  loja **fora do ar**: a tela "Entrar" abre na hora, e o `logout` falha 10 s depois em segundo plano
  (`SocketTimeoutException` → `logout -> 0`), sem efeito na tela.
- e2e `lemu_tv_api25` (x86, só D-pad; sessão semeada direto em `conta_prefs` por `run-as`): item focável com
  "Conta: tv***@x.com" (`prova/tv-720p-ajustes-conta.png`), diálogo no `LemuroidTVDialog` com o foco inicial em
  "Cancelar" (`prova/tv-720p-sair-confirmar.png`); Sair → pilha só com a `ContaActivity` (a `MainTVActivity` saiu),
  `logout` recebido, um Voltar → launcher.
- **T6 na TV também provada**: `/controle/revogar` → `Conta: sessão revogada (410)` → `ContaActivity` com a frase
  (`prova/tv-720p-revogado.png`).
- Observação (comportamento da T4, não da T7): com o campo aberto pelo OK, o Voltar gasta até três toques (fecha o
  teclado, sai do campo, sai da tela). Um OK a mais logo depois de confirmar "Sair" cai no campo de e-mail da tela
  nova e abre o campo assim.
- Para testar na TV: o cartão "Configurações" da Início fica desabilitado enquanto a indexação roda (`TVHomeFragment`
  l. 376), o que acontece logo depois de instalar ou reabrir. Esperar até o OK abrir a tela.
- **Não provado:** os itens somem com a flag desligada — garantido por `emailNosAjustes` (`null` sem
  `CONTA_OBRIGATORIA`) e pela categoria invisível por padrão; ver no build padrão da T11.

## 9. Fora de escopo

- Filtro de sistemas pelo direito (fase 2, D2-b).
- Migrar compradores antigos para conta, limite de aparelhos, compra no app, e-mail com código.
- Guia do agente de suporte e manual (repos `digitalstoregamesproject` e afins) — avisar o dono quando o canal for ao ar.
- Mudança no backend: nenhuma necessária.

## 10. Próximo passo

T1 a T7 feitas e provadas (seção 8.1); código na árvore de trabalho, **sem commit**. Faltam T8, T10 e T11 (T9 é
opcional). A próxima sessão lê as seções 3, 5, 7 e 8 (com a 8.1) e começa pela **T8**:
1. Abrir o `<application>` do `AndroidManifest.xml` (já tem `allowBackup`/`fullBackupContent`/`dataExtractionRules`?)
   e `res/xml/` antes de escrever: `backup_rules.xml` (API 23–30) e `data_extraction_rules.xml` (API 31+) excluindo
   `sharedpref/conta_prefs.xml`, preservando o que já é incluído/excluído hoje.
2. Prova: `adb shell bmgr backupnow <pkg>` + restauração/reinstalação → sem sessão depois de restaurar; outras prefs
   continuam vindo.
3. Depois T10 (audit do dex com o `qrcodegen`) e T11 (fechamento; inclui ver os itens da conta sumirem no build
   padrão).

Os comandos de build precisam dos dois `-D` anotados na 8.1 (T1, "Ambiente"). Prints e a loja falsa em `prova/`.
