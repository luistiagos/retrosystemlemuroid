---
tipo: implementacao
demandas: [2026-11-25-resolucao-interna-sistemas-3d]
depende_de: [TASK-0018]
---

# TASK-0019 — Rotular os valores de resolução dos seis sistemas e renomear as opções do N64

- **Criterio:** EARS-3, EARS-4, EARS-5, EARS-6, EARS-7, EARS-8, EARS-9
- **Toca:** `retrograde-app-shared/src/main/java/com/swordfish/lemuroid/lib/library/GameSystem.kt`,
  `retrograde-app-shared/src/main/res/values/strings.xml`, `retrograde-app-shared/src/main/res/values-pt-rBR/strings.xml`
  — design, "Portas de mão única" 1 e 3 e a tabela preenchida pela TASK-0018. Cada `ExposedSetting` de resolução
  (os cinco + as duas do N64) ganha um `ExposedSetting.Value` por valor que o core declara, **todos, sem teto**,
  com rótulo `Nativa (WxH)` / `Nx (WxH)` / `WxH`. Título com "(reiniciar)" onde a TASK-0018 viu que só aplica no boot.
  N64: títulos "Resolução interna (4:3)" / "(16:9)", chaves e valores crus inalterados.
- **Testes novos:** `lemuroid-app/src/test/java/com/swordfish/lemuroid/app/shared/game/GameSystemResolutionSettingTest.kt`
  ::valoresContidosNosDeclaradosPeloCore (todo `Value` está na lista capturada **e** toda a lista capturada tem
  `Value` — sem teto), ::n64ValoresRotulados, ::n64ChavesGravadasInalteradas — teste;
  e2e `evidencias/aceitacao.md`::*-2x-print-antes-depois (5), ::n64-titulos, ::n64-valores,
  ::n64-escolha-sobrevive-update (app publicado com 640x480 escolhido → instalar por cima → continua 640x480),
  ::tv-dpad-resolucao (AVD `lemu_tv_api25`), ::contagem-de-valores-por-sistema — e2e.
  Controle positivo de `valoresContidos…`: incluir um valor inexistente e ver o teste falhar.
- **Testes existentes:** `GameSystemResolutionSettingTest.kt` (TASK-0017), `GameSystemSingleScreenTest.kt`
- **Pronto local:** build verde + testes verdes; roteiro e2e acima no moto g86 e no AVD de TV
- **Publicacao:** próxima versão publicada pelo dono; verificação da `spec.md`
- **Rollback:** reverter o commit; as escolhas gravadas são valores crus do core e continuam válidas na versão anterior

#### Analise (2026-11-27, antes do codigo)

Simbolos abertos: `ExposedSetting.kt` (`Value(key, titleId)`, so id de string); `LemuroidCoreOption.kt::getEntries` /
`getCorrectExposedSettings` (rotulo = `getString(titleId)`, so os `Value` que o core declara, na ordem da lista do app);
`GameSystem.kt` blocos PS1 (l. 822), N64 (l. 697), DS/DeSmuME (l. 1538), 3DO (l. 2568), GC (l. 2886), Saturn (l. 2952).
`MissingTranslation` esta desligado no lint do app (`lemuroid-app/build.gradle.kts:234`).

Lista do DeSmuME: nao capturada em execucao (o aparelho abre o melonDS); lida no `.so` arm64
(`lemuroid-cores/bundled-cores/src/main/jniLibs/arm64-v8a/libdesmume_libretro_android.so`, strings apos
`desmume_internal_resolution`): `256x192|512x384|768x576|1024x768|1280x960|1536x1152|1792x1344|2048x1536|2304x1728|2560x1920`
(rotulos do core `1x (256x192)`…`10x (2560x1920)`). Conferir em execucao com o core trocado em Ajustes.

Rotulos (ordem crescente no menu, nativa primeiro; o teste compara conjunto, nao ordem):

| sistema | valor cru -> rotulo |
|---|---|
| PS1 | `disabled` Nativa, `enabled` 2x (a nativa do PS1 varia por jogo, 256..640 de largura: sem WxH) |
| GameCube | `1` Nativa (640x528), `2`..`6` Nx (640N x 528N) |
| DS | `256x192` Nativa (256x192), demais Nx (WxH) ate 10x |
| Saturn | `original` Nativa, `2x`, `4x`, `720p`, `1080p`, `4k` -> 4K; titulo "(reiniciar)": o proprio core declara "(restart)" |
| 3DO | `disabled` Nativa (320x240), `enabled` 2x (640x480) |
| N64 4:3 | `320x240` Nativa (320x240), multiplos inteiros Nx (WxH) ate 12x; `1440x1080` (4,5x) so WxH |
| N64 16:9 | so WxH, com nome padrao onde existe: 720p, 1080p, 1440p, 4K, 8K. O N64 e 4:3; nenhum valor 16:9 e "nativo" |

Strings: rotulo neutro (`2x`, `2x (512x384)`, `1440x1080`, `720p (1280x720)`) so em `values/` com
`translatable="false"`, nome `value_resolution_<rotulo>`; `value_resolution_native[_WxH]` em `values/` e `values-pt-rBR/`.
Titulos do N64: `setting_mupen64plus_43screensize`/`169screensize` mudam de texto, ids e chaves inalterados.
"(reiniciar)" nos outros quatro: pendente do teste no aparelho (TASK-0018 captura 2/2); hoje so o Saturn.
Teste: `GameSystemResolutionSettingTest` ganha `valoresContidosNosDeclaradosPeloCore` (listas da tabela do design +
DeSmuME acima), `n64ValoresRotulados`, `n64ChavesGravadasInalteradas`; `ndsExpoeResolucao` perde a assercao "DeSmuME e o
core padrao" (premissa errada, ver design).

#### Execucao
- Codigo (2026-11-27, sem commit): `GameSystem.kt` ganha `ExposedSetting.Value` nas 7 opcoes (gerado por script a
  partir da tabela acima: 4 rotulos traduziveis `value_resolution_native*`, 49 neutros `translatable="false"`);
  titulos do N64 "Resolucao interna (4:3)/(16:9)"; Saturn "Resolucao interna (reiniciar)".
- Testes executados: `./gradlew :lemuroid-app:testFreeBundleDebugUnitTest --tests "*GameSystemResolutionSettingTest"
  --tests "*GameSystemSingleScreenTest" --tests "*GameSystemGamecubeDualCoreTest"` -> 10 + 11 + 2, 0 falhas.
  Testes novos: `valoresContidosNosDeclaradosPeloCore`, `nativaPrimeiroNoMenu`, `n64ValoresRotulados`,
  `n64ChavesGravadasInalteradas`. Controle positivo: GC declarado `1|2|3|4|5|6|7` -> "10 tests completed, 1 failed";
  arquivo restaurado.
- `./gradlew ktlintCheck` verde. `retrograde-app-shared/config/ktlint/baseline.xml` regenerado: as 5 linhas de
  `no-blank-line-in-list` ja existentes no `GameSystem.kt` so mudaram de numero de linha (nenhuma linha em branco nova).
- E2E: **pendente** — moto g86 desconectado do adb em 2026-11-27. Falta tambem decidir "(reiniciar)" para PS1, GC, DS e
  3DO (TASK-0018 captura 2/2) e conferir em execucao a lista do DeSmuME (core trocado em Ajustes).
- Desvios do design: (1) PS1 e Saturn com rotulo "Nativa" sem WxH (nativa varia por jogo); (2) N64 16:9 sem "Nativa"
  nem Nx: o N64 e 4:3, rotulo WxH com 720p/1080p/1440p/4K/8K onde se aplica; (3) a spec fala em "1x (nativa)", o design
  (porta 3) em "Nativa (WxH)": seguido o design, mesmo formato do Dreamcast; (4) menu em ordem crescente, nao na do core.

#### Passagem de bastao (2026-11-27)

Estado: TASK-0017 commitada (`68316e8`), E2E pendente. TASK-0018 com valores capturados, falta a captura 2/2 (aplica na
hora?). TASK-0019 com codigo e testes verdes, E2E pendente. TASK-0021 descartada. TASK-0020 (Dreamcast pt-BR) intocada e
independente do aparelho. Tudo depende do **moto g86 conectado e destravado** (o menu do jogo nao abre sobre o keyguard).

Proximos passos, nesta ordem:
1. `adb devices` deve listar o `ZY32LMNN9B`; `adb shell svc power stayon true` durante o teste e `false` no fim.
2. `./gradlew :lemuroid-app:assembleFreeBundleDebug` e `adb install -r -t
   lemuroid-app/build/outputs/apk/freeBundle/debug/lemuroid-app-free-bundle-arm64-v8a-debug.apk`. O APK instalado hoje e
   o do `68316e8`, sem os rotulos. `install -r` mantem o banco, entao os ids abaixo continuam validos.
3. As ROMs ja estao no aparelho, em `files/roms/<systemId>/`. Ids: psx 42818, gc 26051, nds 34296, saturn 45006, 3do 147,
   n64 33998. Abrir com `MSYS_NO_PATHCONV=1 adb shell am start -W -a android.intent.action.VIEW -d
   "retrogamesystem://app.retrogamesystem.debug/play-game/id/<id>"`. `evidencias/dumpvars.sh <nome> <id>` grava o dump
   `Libretro variable:`.
4. Em cada sistema: menu ▸ Opcoes do core ▸ "Resolucao interna". Print com a nativa marcada e os rotulos (E2E das
   TASK-0017/0019). Escolher o 2o valor, voltar ao jogo, tirar print e guardar `adb logcat -d | grep "Updating core
   variable"`. Anotar se o desenho mudou sem reiniciar.
5. DS: Ajustes ▸ core do Nintendo DS = DeSmuME, reabrir o 34296, rodar o `dumpvars.sh nds-desmume 34296` e conferir os 10
   valores de `desmume_internal_resolution` contra o teste; depois repetir o passo 4. Voltar o core para melonDS no fim.
6. Preencher a coluna "aplica" do design. Onde so aplica ao reiniciar, acrescentar "(restart)"/"(reiniciar)" a
   `setting_<core>_internal_resolution` em `retrograde-app-shared/src/main/res/values{,-pt-rBR}/strings.xml`
   (`pcsx_rearmed`, `dolphin`, `desmume`, `opera`; o `yabasanshiro` ja tem).
7. Criar `evidencias/aceitacao.md` com as ancoras citadas na spec (`*-opcao-visivel`, `*-2x-print-antes-depois`,
   `aplica-na-hora-ou-reiniciar`, `n64-titulos`, `n64-valores`, `contagem-de-valores-por-sistema`).
8. `n64-escolha-sobrevive-update`: com a versao publicada instalada e 640x480 escolhido, instalar o build novo por cima e
   conferir que continua 640x480. `tv-dpad-resolucao`: AVD `lemu_tv_api25`, build com `-PdevAbi=x86`.
9. Rodar de novo os testes de `GameSystemResolutionSettingTest` e o `ktlintCheck` completo se as strings ou o
   `GameSystem.kt` mudarem.


#### E2E no moto g86 (2026-11-27, 17:39-18:05, APK do `c074701`)

Interrompido no DS: bateria do aparelho em 1%, sem carga (`dumpsys battery`: level 1, AC/USB powered false); `stayon`
voltou para `false`. Conectado por depuracao sem fio (`adb-ZY32LMNN9B-..._adb-tls-connect`), nao por USB.

Como medir "aplica na hora": o LibretroDroid loga `E libretrodroid: VIDEOFRAMES <n> data=<ptr> size=WxH` a cada ~3 s
(tambem em core de render por hardware, `data=0xffffffffffffffff`; o Dolphin nao loga). Comando:
`adb logcat -d | grep -E "VIDEOFRAMES|Updating core variable" | awk '{print $2,$NF,$(NF-1)}' | uniq -f1`.
O menu do jogo abre com toque longo (>= 500 ms, `GameViewModelTouchControls.MENU_LOADING_ANIMATION_MILLIS`) no botao
de menu: `adb shell input swipe X Y X Y 900` (PS1/Saturn/3DO X,Y = 1082,2604; GC/N64 = 1082,2389). `input tap` nao abre.

| sistema | jogo (id) | o que o menu mostra | troca em jogo | depois de reiniciar | veredito |
|---|---|---|---|---|---|
| PS1 | Crash Bandicoot - Warped (42818) | **switch** (sem rotulos) | 512x240 -> 1024x480 em ~1 s | — | aplica na hora |
| 3DO | Flashback (147) | **switch** (sem rotulos) | 320x240 -> 640x480 em ~0,2 s | — | aplica na hora |
| GameCube | Mario Kart DD (76326) | lista, 6 rotulos, `Nativa (640x528)` marcada | `dolphin_efb_scale 2` vai ao core e a imagem passa a ocupar **so o quarto inferior esquerdo** da area de video (persiste) | tela cheia, nitida | **reiniciar** |
| Saturn | Quake (45006) | lista, 6 rotulos, titulo ja "(reiniciar)" | continua 320x240 | 640x480 | reiniciar (confirmado) |
| N64 | Super Mario 64 (33998) | titulos "(4:3)"/"(16:9)" ok; 4:3 = 14 valores, 16:9 = 14 valores, rotulos conforme a tabela | continua 320x240 | 640x480 | **reiniciar** |
| DS | — | nao testado | | | pendente |

Evidencias: `evidencias/psx-opcao-switch.png`, `psx-2x-depois.png`, `3do-opcao-switch.png`, `gc-opcao-visivel.png`,
`gc-nativa-antes.png`, `gc-2x-ao-vivo-quarto-da-tela.png`, `gc-2x-reiniciado.png`, `saturn-opcao-visivel.png`,
`n64-titulos.png`, `n64-valores-43.png`, `n64-valores-169.png`, `n64-640x480-ao-vivo.png`, `n64-640x480-reiniciado.png`.

Achados que mudam o plano (decisao do dono antes de seguir):
1. **PS1 e 3DO viram switch, nao lista.** `GameMenuCoreOptionsScreen.kt:63` desenha como `LemuroidSettingsSwitch` toda
   opcao cujos valores sao exatamente `{enabled, disabled}` (`CoreOptionsPreferenceHelper.BOOLEAN_SET`); o mesmo vale nas
   prefs de Ajustes (`CoreOptionsPreferenceHelper.kt:83`). Os rotulos `value_resolution_native`/`2x` desses dois nunca
   aparecem, e o titulo "Resolucao interna" com chave liga/desliga nao diz o que "ligado" faz. Opcoes: (a) aceitar o
   switch e mudar o titulo para "Resolucao interna 2x"; (b) forcar lista para opcoes de resolucao. O teste
   `valoresContidosNosDeclaradosPeloCore` continua valido; a ancora `*-opcao-visivel` da spec nao (nao ha "valor
   nativo marcado" num switch).
2. **"(reiniciar)" vale tambem para GameCube e N64**, nao so Saturn. PS1 e 3DO aplicam na hora (sem sufixo). O N64 nao
   estava na lista da passagem de bastao (passo 6); entra: `setting_mupen64plus_43screensize`/`169screensize`.
3. **GameCube ao vivo quebra a imagem** (quarto da tela ate reiniciar). So o sufixo "(reiniciar)" avisa, mas nao evita:
   o app manda `updateVariables` na volta do menu de qualquer jeito. Opcao: nao mandar ao vivo as opcoes marcadas como
   "so no boot" (gravar e aplicar no proximo `GLRetroView`). Decisao do dono.
4. Fora do escopo (registrar a parte se confirmado): no 3DO a "Velocidade da CPU" aparece no menu como
   "1.5x (18.75 MHz)" e o valor enviado ao core e `1.0x (12.5Mhz)` (log `Updating core variable`). Hipotese nao
   verificada: `indexPreferenceState(..., entriesValues.first(), ...)` mostra o 1o item quando a pref nao existe, e o
   default do core e outro.
5. A ROM `gc/Animal Crossing (USA, Canada).rvz` (id 26051) tem 19 MB e fica em tela preta (> 5 min). **Não é ROM
   truncada** (hipótese descartada em 2026-11-27): o cabeçalho RVZ declara `wia_file_size` = 19.459.780, igual ao
   arquivo servido e ao do aparelho. Virou bug próprio, fora do escopo desta task:
   `docs/bugs/aberto/2026-11-27-gamecube-animal-crossing-tela-preta-moto-g86/`. No roteiro, usar o MKDD (76326).
6. Ajustes ▸ Alterar Nucleos ficou desabilitado por > 4 min (`CoresSelectionScreen.kt:64`, `enabled =
   !indexingInProgress`, `PendingOperationsMonitor.anyLibraryOperationInProgress()`); nao deu para trocar o DS para
   DeSmuME. A tela tambem avisa "O DeSmuME esta obsoleto e sera removido em breve" — a resolucao do DS ficou so no
   DeSmuME (TASK-0018/0021): conferir com o dono se faz sentido.

Proximo passo exato: aparelho carregado (cabo) -> esperar Alterar Nucleos habilitar -> DS = DeSmuME -> passo 5 da
passagem de bastao com o 34296 -> voltar para melonDS. Depois, com as decisoes 1 e 3 do dono, passos 6-9. As escolhas
gravadas no aparelho agora: PS1 2x, 3DO 2x, GC 2x, Saturn 2x, N64 4:3 640x480 (voltar para nativa antes do teste
`n64-escolha-sobrevive-update`, que parte da versao publicada).

#### Decisoes do dono e analise do GameCube ao vivo (2026-11-28)

**Decisao 1 (achado 1): PS1 e 3DO continuam como switch, com titulo novo.** Feito nas strings (sem build ainda):
`setting_pcsx_rearmed_internal_resolution` e `setting_opera_internal_resolution` passam a "Internal resolution 2x" /
"Resolucao interna 2x". A ancora `*-opcao-visivel` dos dois vira "switch com titulo 2x visivel" na aceitacao.

**Achado 2 aplicado:** "(restart)"/"(reiniciar)" em `setting_dolphin_internal_resolution` e em
`setting_mupen64plus_43screensize`/`169screensize` ("Resolucao interna 4:3 (reiniciar)", "... 16:9 (reiniciar)"). O
`GameSystemResolutionSettingTest` nao testa titulos (grep `R.string` no arquivo: so rotulos de valor).

**Decisao 3 (achado 3): o dono pediu para ver se da para ampliar a imagem ao tamanho certo**, em vez de deixar de enviar
a opcao durante o jogo. A analise abaixo foi feita sem o aparelho, que estava fora do adb.

Simbolos abertos no `LibretroDroid-patched/libretrodroid/src/main/cpp`:
- `LibretroDroid::onSurfaceCreated` cria o `Video` com `system_av_info.geometry.base_width/base_height`, e esse e o
  tamanho do FBO do core HW (`FramebufferRenderer`).
- `environment.cpp`: `SET_SYSTEM_AV_INFO` (l. 310) e `SET_GEOMETRY` (l. 330) gravam `gameGeometryWidth/Height` e
  `gameGeometryUpdated`. No fim do `step`, `video->updateRendererSize(...)` chama
  `FramebufferRenderer::updateRenderedResolution`, que marca `isDirty`. Depois `getFramebuffer()` (chamado pelo
  `get_current_framebuffer` do core) realoca os anexos com o tamanho novo e **mantem o nome do FBO** (correcao do Saturn).
- `videolayout.h::textureCoordinates` e fixo de 0 a 1, e `Video::renderFrame` amostra **o FBO inteiro**. O tamanho que o
  core passa no `video_cb` (`Renderer::onNewFrame` -> `lastFrameSize`) so serve para o uniform `gTextureSizeHandle` dos
  shaders e para `getScreenDensity`, nunca para recortar a textura.

Core (`libretro/dolphin`, branch master, `Source/Core/DolphinLibretro/Main.cpp`, lido pelo GitHub):
- O `retro_run`, com `IsUpdated(EFB_SCALE)`, faz `g_Config.iEFBScale = ...`, depois `retro_get_system_av_info(&info)` e
  `environ_cb(RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO, &info)` (`SET_GEOMETRY` so no D3D11/12).
- O `retro_get_system_av_info` usa `base_width = max_width = EFB_WIDTH * efbScale` e
  `base_height = EFB_HEIGHT * efbScale` (ou 480/576 com crop de overscan).
- O backbuffer e criado so na inicializacao (`ContextReset`/`Video_InitializeBackend`), com o tamanho base vezes
  `efbScale`, e o `retro_run` nunca o redimensiona. No caminho GL (`SetSystemFrameBuffer(get_current_framebuffer())`),
  o `glViewport` e o tamanho passado ao `video_cb` estao fora dos arquivos lidos: **nao confirmados**.

Leitura (coerente com `evidencias/gc-2x-ao-vivo-quarto-da-tela.png`): na mudanca ao vivo para 2x, o LibretroDroid aumenta
o FBO para 1280x1056, mas o Dolphin continua apresentando 640x528. A imagem ocupa o quarto inferior esquerdo, que e a
origem do GL, e o resto do FBO fica preto.

**O que decide se da para ampliar** e o `width x height` que o Dolphin passa no `video_cb` depois da mudanca. Isso ainda
nao foi medido.
- **Se for 640x528:** da para corrigir no LibretroDroid. As coordenadas de textura passam a ser
  `lastFrameSize / tamanho do FBO`, que e o contrato da libretro: o frontend amostra so os WxH do FBO, e o RetroArch faz
  assim. A imagem volta a ocupar a tela inteira ao vivo, ainda na resolucao antiga; a nitidez de 2x so vem depois de
  reiniciar, por isso o "(reiniciar)" continua.
  - Custo: patch nativo (`videolayout`/`Video::renderFrame`), AAR reconstruido com NDK, arquivo novo em
    `libs/libretrodroid-patches/` e passar no `verifyLibretroDroidBridge` (pitfall 13).
  - Risco: vale para todo core HW (PSP, N64, DC, Saturn, 3DS...). Todos ja funcionam no RetroArch, que segue esse
    contrato, mas o E2E tem de cobrir pelo menos um deles.
  - Escopo: e trabalho do LibretroDroid, entao vira task propria, fora da TASK-0019.
- **Se for 1280x1056** (o core reporta o novo tamanho sem desenhar nele): o frontend nao tem como acertar. Sobra a
  opcao original de nao mandar o `dolphin_efb_scale` durante o jogo (`GameViewModelRetroGameView.kt:138/512`,
  `updateVariables`) e aplicar so no proximo boot.

Medicao, com o aparelho no cabo:
1. Gravar o logcat em arquivo **antes** de abrir o jogo: `adb logcat -v time > gc-ao-vivo.log`. O g86 gira o buffer
   durante o boot do Dolphin.
2. Abrir o MKDD (76326) na resolucao nativa e esperar uma linha `VIDEOFRAMES` (`libretrodroid.cpp:63`, a cada 180 quadros
   HW) com `size=640x528`.
3. Menu -> 2x -> voltar, e ler a primeira `VIDEOFRAMES` seguinte, junto com a `Updating renderer size` (LOGD) e o
   `Core changed AV timing`.

#### Medicao no g86 (2026-11-28, 02:05-02:19, APK do `c074701`, MKDD 76326)

Foi pelo adb Wi-Fi. O celular estava em paisagem: botao de menu em (2481,900); no menu, rolar ate "Configuracoes"
(1774,983). O logcat foi gravado em arquivo antes de abrir o jogo. As linhas estao em
`evidencias/gc-ao-vivo-videoframes.txt`.

| Boot com | Troca ao vivo para | `Core changed AV timing` | `VIDEOFRAMES size` depois | Tela |
|----------|--------------------|--------------------------|---------------------------|------|
| 2x (`size=1280x1056`) | Nativa | sim, 02:15:13 | **1280x1056** (sem mudanca) | quarto inferior esquerdo ampliado e pixelado (`evidencias/gc-ao-vivo-2x-para-nativa.png`) |
| Nativa (`size=640x528`) | 2x | sim, 02:18:45 | **640x528** (sem mudanca) | quadro inteiro no quarto inferior esquerdo, resto preto (`evidencias/gc-ao-vivo-nativa-para-2x.png`) |

**Conclusao:** o Dolphin envia a geometria nova (`SET_SYSTEM_AV_INFO`), mas continua desenhando e informando no
`video_cb` o tamanho do backbuffer do boot. O `video_cb` diz a verdade sobre o que foi desenhado, entao **da para
ampliar no LibretroDroid**. Basta o `FramebufferRenderer` usar o tamanho informado:
1. **FBO** com tamanho `max(geometria, lastFrameSize)`. Sem isso, o sentido 2x -> nativa continua cortado, porque o core
   desenha 1280x1056 num FBO de 640x528. O quadro informado so chega depois do desenho, entao a realocacao vale a partir
   do quadro seguinte; isso perde um quadro, uma vez.
2. **Coordenadas de textura** = `lastFrameSize / tamanho do FBO`, e nao 0 a 1 fixo (`videolayout.h::textureCoordinates`,
   usadas em `Video::renderFrame`).

Resultado esperado: a imagem ocupa a tela inteira ao vivo, ainda no tamanho do boot; a resolucao nova so vale depois de
reiniciar. Por isso o titulo do GameCube continua com "(reiniciar)".

**Isto vira task propria (LibretroDroid), fora da TASK-0019.** Virou o bug
`docs/bugs/aberto/2026-11-28-gamecube-resolucao-ao-vivo-imagem-num-quarto-da-tela/` (commits `0bea05e` e `3171b27`),
com a causa-raiz e o plano. Mexe em codigo nativo de todos os cores HW, exige
reconstruir o AAR com NDK e criar um patch em `libs/libretrodroid-patches/` (README de la), passar no
`verifyLibretroDroidBridge` e fazer E2E em pelo menos GC (os dois sentidos), Saturn (ja passou por troca de modo de
video, ver o comentario de `FramebufferRenderer::initializeBuffers`) e um core HW sem troca (PSP ou N64). Enquanto ela
nao sai, o "(reiniciar)" no titulo e o aviso.

Estado do aparelho agora: GameCube em 2x (o jogo ficou aberto). Os demais continuam como na secao de 2026-11-27.

#### Passagem de bastao (2026-11-28)

Substitui a de 2026-11-27 (os passos 1-4 de la ja foram feitos, exceto no DS).

**Estado.** O ultimo commit de codigo da task e o `c074701`. **Nada abaixo esta commitado** (arvore compartilhada:
conferir `git status` antes de tudo):
- strings novas em `retrograde-app-shared/src/main/res/values{,-pt-rBR}/strings.xml`:
  `setting_pcsx_rearmed_internal_resolution` e `setting_opera_internal_resolution` = "Resolucao interna 2x";
  `setting_dolphin_internal_resolution` = "Resolucao interna (reiniciar)"; `setting_mupen64plus_43screensize`/`169screensize`
  = "Resolucao interna 4:3 (reiniciar)" / "16:9 (reiniciar)". Com elas, `GameSystemResolutionSettingTest`: 10 testes,
  0 falhas (2026-11-28 02:25). O `ktlintCheck` completo nao rodou (so XML mudou);
- as secoes deste arquivo de 2026-11-27 em diante;
- 16 arquivos em `evidencias/` (os 13 PNGs da tabela de 2026-11-27, `gc-ao-vivo-2x-para-nativa.png`,
  `gc-ao-vivo-nativa-para-2x.png` e `gc-ao-vivo-videoframes.txt`). O bug do GameCube ao vivo aponta para esses tres.

**Ja decidido, nao reabrir:** PS1 e 3DO ficam como switch com titulo "2x" (decisao 1). GameCube e N64 levam
"(reiniciar)". A ampliacao da imagem do GameCube ao vivo saiu da task e virou o bug
`docs/bugs/aberto/2026-11-28-gamecube-resolucao-ao-vivo-imagem-num-quarto-da-tela/`; a tela preta do Animal Crossing e o
bug `2026-11-27-gamecube-animal-crossing-tela-preta-moto-g86`. Nenhum dos dois e trabalho desta task.

**Aparelho.** moto g86 por adb sem fio: `adb connect 192.168.18.112:33455`. A porta muda quando a depuracao sem fio
reinicia; se recusar, pedir ao dono IP:porta e codigo novos (Depuracao sem fio ▸ Parear) e rodar `adb pair` antes. Em
paisagem (2712x1220): botao de menu `input swipe 2481 900 2481 900 900`; rolar o menu `input swipe 1800 1000 1800 300
400`; "Configuracoes" (1774,983). Em retrato, os pontos da secao de 2026-11-27. `svc power stayon true` durante o teste
e `false` no fim; conferir a bateria (`dumpsys battery`) antes, porque ela ja acabou uma vez no meio.
Escolhas gravadas agora: PS1 2x, 3DO 2x, GC 2x, Saturn 2x, N64 4:3 640x480; o DS continua no melonDS.

**Proximos passos, nesta ordem:**
1. `./gradlew :lemuroid-app:assembleFreeBundleDebug` e `adb install -r -t
   lemuroid-app/build/outputs/apk/freeBundle/debug/lemuroid-app-free-bundle-arm64-v8a-debug.apk` (os ids continuam:
   psx 42818, gc **76326** (MKDD, nao o 26051), nds 34296, saturn 45006, 3do 147, n64 33998).
2. Prints dos titulos novos no menu do jogo: `psx-titulo-2x.png`, `3do-titulo-2x.png`, `gc-titulo-reiniciar.png`,
   `n64-titulos-reiniciar.png`.
3. DS (passo 5 de 2026-11-27): Ajustes ▸ Alterar Nucleos so habilita sem indexacao em andamento
   (`CoresSelectionScreen.kt:64`); DS = DeSmuME, `evidencias/dumpvars.sh nds-desmume 34296`, conferir os 10 valores de
   `desmume_internal_resolution` contra o teste, trocar para o 2o valor ao vivo e medir com o `VIDEOFRAMES` se aplica
   na hora. Se so aplicar ao reiniciar, acrescentar "(restart)"/"(reiniciar)" a `setting_desmume_internal_resolution`
   nos dois `strings.xml` e rodar o passo 1 de novo. Voltar o core para melonDS.
4. Preencher a coluna "aplica" do `design.md`: PS1 e 3DO na hora; GameCube, Saturn e N64 reiniciar (GameCube com link
   para o bug do quarto da tela); DS conforme o passo 3.
5. Criar `evidencias/aceitacao.md` com as ancoras da spec: `*-opcao-visivel` (PS1/3DO = "switch com titulo 2x
   visivel"), `*-2x-print-antes-depois`, `aplica-na-hora-ou-reiniciar`, `n64-titulos`, `n64-valores`,
   `contagem-de-valores-por-sistema`, apontando para os prints existentes.
6. `n64-escolha-sobrevive-update`: voltar o N64 para nativa, instalar a versao publicada, escolher 640x480, instalar o
   build novo por cima e conferir que continua 640x480. `tv-dpad-resolucao`: AVD `lemu_tv_api25` (lancar com
   `Start-Process`), build com `-PdevAbi=x86`, navegar so com D-pad ate a opcao e trocar o valor.
7. Devolver o aparelho: todas as resolucoes para nativa, DS no melonDS, `svc power stayon false`.
8. `./gradlew :lemuroid-app:testFreeBundleDebugUnitTest --tests "*GameSystemResolutionSettingTest"` e o `ktlintCheck`
   completo; preencher o `#### Execucao` desta task. Commits: as strings com assunto `TASK-0019: ...`; o doc e as
   evidencias em seguida (so `git add -- <arquivo>`, nunca `-A`). Fechar com `chore: concluir TASK-0019` e o `gerar`
   do motor, como no roteiro do pipeline.

**Registros a parte (nao corrigir aqui):**
- 3DO "Velocidade da CPU" mostra "1.5x (18.75 MHz)" e manda `1.0x (12.5Mhz)` ao core (achado 4 de 2026-11-27): confirmar
  pelo log `Updating core variable` e abrir bug com `/pipeline-global bug`.
- "DeSmuME obsoleto" na tela de nucleos, com a resolucao do DS so no DeSmuME (achado 6): pergunta para o dono.
- O `validar` do motor reprova 5 itens que nao sao desta task (4 do bug `2026-11-20-publicacao-sobrescreve-apk-antes-do-anuncio`
  e a TASK-0021 fora do `tasks:` da feature). Ja estao em `docs/backlog/2026-11-27-validar-reprovacoes-execucao-20261120-parada.md`,
  que outra sessao esta editando; nao mexer.
