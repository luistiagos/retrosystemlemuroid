# [BUG] GameCube: trocar a resolucao interna durante o jogo deixa a imagem num quarto da tela

**Data:** 2026-11-28
**Severidade:** media
**Complexidade:** alta
**Branch:** version10
**Origem:** investigacao (E2E da TASK-0019 da feature `2026-11-25-resolucao-interna-sistemas-3d`; o dono pediu demanda
separada para "ampliar a tela para o tamanho correto")

## Sintoma

Durante um jogo de GameCube, o usuario abre o menu ▸ Configuracoes ▸ "Resolucao interna" e troca o valor. Ao voltar ao
jogo, a imagem nao ocupa mais a tela inteira:

- **Nativa ▸ 2x:** o quadro inteiro do jogo encolhe para o quarto inferior esquerdo da tela e o resto fica preto.
- **2x ▸ Nativa:** so o quarto inferior esquerdo do jogo aparece, ampliado e pixelado, ocupando a tela toda.

Fica assim ate fechar e abrir o jogo de novo. Depois de reiniciar, a resolucao escolhida vale e a imagem fica certa.
Enquanto o bug nao e corrigido, o titulo da opcao avisa: "Resolucao interna (reiniciar)" (`setting_dolphin_internal_resolution`,
TASK-0019).

Aparelho: moto g86 (ZY32LMNN9B), Android 17, toque; APK debug do commit `c074701`; Mario Kart - Double Dash!! (gameId
76326). Nao foi testado em TV box nem com controle.

## Evidencia

Logcat gravado em arquivo antes de abrir o jogo (`adb logcat -v time`), 2026-11-28 02:05-02:19. As linhas estao em
`docs/features/aberto/2026-11-25-resolucao-interna-sistemas-3d/evidencias/gc-ao-vivo-videoframes.txt`. A linha
`VIDEOFRAMES` (`libretrodroid.cpp:63`) sai a cada 180 quadros HW, com o tamanho que o core passou no `video_cb`.

| Boot com | Troca ao vivo | Linhas | `VIDEOFRAMES size` depois da troca | Print |
|----------|---------------|--------|------------------------------------|-------|
| 2x | Nativa | `02:15:13.332 Updating core variable: dolphin_efb_scale 1`, `02:15:13.351 Core changed AV timing` | `1280x1056` (VIDEOFRAMES 6840 a 7560, igual ao boot) | `evidencias/gc-ao-vivo-2x-para-nativa.png` |
| Nativa | 2x | `02:18:45.880 Updating core variable: dolphin_efb_scale 2`, `02:18:45.899 Core changed AV timing` | `640x528` (VIDEOFRAMES 1440, igual ao boot) | `evidencias/gc-ao-vivo-nativa-para-2x.png` |

Os prints estao na pasta de evidencias da feature (`docs/features/aberto/2026-11-25-resolucao-interna-sistemas-3d/evidencias/`),
junto com `gc-2x-ao-vivo-quarto-da-tela.png` (o primeiro registro, de 2026-11-27) e `gc-2x-reiniciado.png` (2x depois de
reiniciar, tela certa).

## Causa-raiz

Sao duas metades: o core muda a geometria sem mudar o que desenha, e o LibretroDroid confia na geometria e amostra o
FBO inteiro.

**1. O Dolphin anuncia o tamanho novo e continua desenhando no tamanho do boot.** `libretro/dolphin`, branch master,
`Source/Core/DolphinLibretro/Main.cpp` (lido pelo GitHub em 2026-11-28): no `retro_run`, com `IsUpdated(EFB_SCALE)`, ele
grava `g_Config.iEFBScale`, chama `retro_get_system_av_info` (`base_width = max_width = EFB_WIDTH * efbScale`) e
`environ_cb(RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO, ...)`. O backbuffer so e criado na inicializacao
(`ContextReset`/`Video_InitializeBackend`) e o `retro_run` nunca o redimensiona. A medicao confirma: depois da troca, o
`video_cb` continua informando o tamanho do boot (tabela da Evidencia). O `video_cb` diz a verdade sobre o que foi
desenhado; a geometria, nao.

**2. O LibretroDroid dimensiona o FBO pela geometria e amostra a textura toda.** Simbolos abertos em
`../LibretroDroid-patched/libretrodroid/src/main/cpp`:
- `environment.cpp`, `SET_SYSTEM_AV_INFO` (l. 310) e `SET_GEOMETRY` (l. 330): gravam `gameGeometryWidth/Height`. No fim
  do `step`, `libretrodroid.cpp:518` chama `Video::updateRendererSize` (`video.cpp:273`), que chama
  `FramebufferRenderer::updateRenderedResolution` (`renderers/es3/framebufferrenderer.cpp:93`): troca `width/height` e
  marca `isDirty`.
- `FramebufferRenderer::getFramebuffer` (l. 80), chamado pelo `get_current_framebuffer` do core antes de desenhar, roda
  `reallocateIfDirty` -> `initializeBuffers` (l. 44): realoca os anexos e os passes de shader
  (`ES3Utils::buildShaderPasses(width, height, ...)`) no tamanho da geometria, **mantendo o nome do FBO** (correcao do
  Saturn, comentario na l. 47).
- `Renderer::onNewFrame` (`renderers/renderer.cpp:22`) so guarda `lastFrameSize`. Ele e lido apenas por
  `Video::getTextureWidth/Height` (`video.cpp:247/251`), para o uniform `gTextureSizeHandle` dos shaders e o
  `getScreenDensity`. Nunca recorta a textura.
- `Video::renderFrame` (`video.cpp:140`, l. 208): toda passada usa `videoLayout.getTextureCoordinates()`, que e o array
  fixo de 0 a 1 de `videolayout.h:95`. A textura amostrada e o FBO inteiro.

Junto: na troca Nativa ▸ 2x, o FBO vai para 1280x1056 e o Dolphin desenha 640x528 a partir da origem do GL (canto
inferior esquerdo). A tela mostra o FBO inteiro, entao o quadro fica num quarto e o resto preto. Na troca 2x ▸ Nativa, o
FBO vai para 640x528 e o core desenha 1280x1056 nele: o que cabe e o quarto inferior esquerdo do quadro, esticado para a
tela toda.

O contrato da libretro e o do segundo item ao contrario: o frontend amostra so os `width x height` que o core passou no
`video_cb`, dentro de um FBO de `max_width x max_height`. O RetroArch faz assim, e por isso o mesmo core nao mostra o
defeito la.

## Hipoteses descartadas

- **O Dolphin passa o tamanho novo no `video_cb` sem desenhar nele** (o que deixaria o frontend sem saida): descartada
  pela medicao. Nos dois sentidos o `size` do `VIDEOFRAMES` ficou igual ao do boot.
- **O LibretroDroid nao recebe a geometria nova:** descartada. `Core changed AV timing` sai 19 ms depois do
  `Updating core variable` nos dois sentidos, e o FBO muda de tamanho (o quadro encolhe ou estica).
- **FBO com nome novo, core desenhando no antigo** (o bug do Saturn): descartada. Nesse caso a tela fica preta. Aqui o
  quadro aparece, so que na escala errada. O `initializeBuffers` ja reaproveita o nome.
- **Resolver no app, sem mandar `dolphin_efb_scale` durante o jogo** (`GameViewModelRetroGameView.kt:138/512`,
  `updateVariables`): funcionaria para o GameCube, mas e a opcao que o dono trocou por "ampliar a imagem". Fica como
  plano B se o patch nativo for recusado.
- **A ROM ou o jogo:** a troca reproduz com o MKDD (76326), que roda normal nas duas resoluções depois de reiniciar
  (`gc-2x-reiniciado.png`, `gc-nativa-antes.png`).

## O que fazer

Uma task de implementacao no LibretroDroid (JNI, complexidade alta). O resultado esperado e a imagem ocupar a tela
inteira ao vivo, **ainda no tamanho do boot**; a nitidez nova so vem depois de reiniciar, porque o Dolphin nao recria o
backbuffer. Por isso o "(reiniciar)" do titulo continua depois da correcao.

1. **`FramebufferRenderer` usa o tamanho que o core informa** (`renderers/es3/framebufferrenderer.cpp`):
   - `onNewFrame` (l. 40): se o `width x height` recebido passa do FBO atual, guardar e marcar `isDirty`, para o FBO
     ficar com `max(geometria, lastFrameSize)`. Sem isso o sentido 2x ▸ Nativa continua cortado, porque o core desenha
     1280x1056 num FBO de 640x528. O tamanho so chega depois do desenho, entao a realocacao vale a partir do quadro
     seguinte (via `getFramebuffer`); isso perde um quadro, uma vez.
   - Expor ao `Video` a fracao usada do FBO: `lastFrameSize / (width, height)`.
2. **Coordenadas de textura recortadas so para o FBO do core** (`video.cpp::Video::renderFrame`, l. 208, e
   `videolayout.h::textureCoordinates`): na leitura de `renderer->getTexture()`, usar `0..u` e `0..v` com a fracao do item
   1. **Cuidado com os passes:** a mesma `coordinates` serve tambem para a `gPreviousPassTextureHandle`, cujas texturas
   (`buildShaderPasses`) sao do tamanho cheio. Recortar o array inteiro deixaria shaders de varias passadas lendo um
   pedaco do passe anterior. Ou o recorte vale so no primeiro passe, ou os passes intermediarios passam a ter o tamanho
   do quadro informado. Decidir lendo `ES3Utils::buildShaderPasses` e `getPassData` antes de escrever.
3. **Cores por software nao mudam:** `ImageRendererES2/ES3` ja realocam a textura pelo tamanho do quadro
   (`imagerendereres3.cpp:34`). O recorte vale so para o `FramebufferRenderer`.
4. **Empacotamento** (pitfall 13 do `CLAUDE.md`): o checkout externo `../LibretroDroid-patched` tem mudancas nao
   commitadas (`git status`: `core.cpp`, `environment.cpp`, `libretrodroid.cpp`, `es3utils.cpp`...). **Antes de editar,
   confirmar que ele reproduz o `libs/libretrodroid-patched.aar` atual** (compilar sem mudanca e comparar os `.so`, ou
   conferir os simbolos que o `verifyLibretroDroidBridge` exige). Depois: reconstruir o AAR com NDK, gravar o diff em
   `libs/libretrodroid-patches/<nome>.patch` com a entrada no `README.md` de la, e passar no `verifyLibretroDroidBridge`.

**Prova (E2E no aparelho, logcat em arquivo antes de abrir o jogo):**
- GameCube (MKDD 76326), os dois sentidos: Nativa ▸ 2x e 2x ▸ Nativa ao vivo, com print de tela cheia e o
  `VIDEOFRAMES` igual ao do boot. Controle positivo: os prints `gc-ao-vivo-*.png` do APK do `c074701` (antes do patch).
- Saturn: troca de modo de video no jogo (o caso do comentario de `initializeBuffers`) e "Resolucao interna" ao vivo.
- Um core HW sem troca de tamanho (PSP ou N64), com shader de varias passadas ligado, para provar o item 2.
- Um core por software (SNES ou PS1), para provar que nada mudou ali.
- TV box ou AVD `lemu_tv_api25` (`-PdevAbi=x86`) com o GameCube, porque o publico e esse.
