---
fecha_por: dono
movido_por: correcao fora do pipeline - 2026-12-29 - "corrija o bug 2026-12-29-dos-congela-quando-o-jogo-troca-o-modo-de-video [...] siga 'O que fazer', na ordem T1, T2, T3"
---
# [BUG] Jogo de DOS congela logo depois de iniciar, quando troca o modo de vídeo

**Data:** 2026-12-29
**Severidade:** alta — os 2 jogos testados congelam; o catálogo tem 11.966 títulos de DOS (não medido quantos trocam de modo)
**Complexidade:** media — a condição é de uma linha, mas exige recompilar o AAR do LibretroDroid nas 4 ABIs
**Branch:** version10
**Origem:** investigação (prova de `2026-12-29-dos-zip-com-compressao-antiga-implode-nao-abre`)

---

## Sintoma

O cliente abre um jogo de DOS, escolhe o programa no menu, e o jogo para para sempre: tela preta ou imagem quebrada, nenhum botão
responde e não aparece aviso. O menu do aplicativo não foi testado nesse estado.

Visto no AVD `lemu_api25_2gb` (Android 7.1, x86_64, tela de 60 Hz), 1.17.55-DEBUG, controles na tela. **Aparelho físico não foi testado.**

## Evidência

- "'Nam 1965-1975" (`NAM.EXE` e `NAMEGA.BAT`) e "Commander Keen 7" (`KEEN7.BAT`, zip comum do catálogo) congelam (`evidencias/01`).
- Log do núcleo nessa hora, nos dois: `Resolution changed 640x400 @ 70.087Hz => 640x200` (no Keen, `320x200`). Em seguida, no Keen, o
  LibretroDroid registra `Applying core AV timing change: fps 70.086594 -> 70.086304`.
- Pilha da thread de vídeo congelada, no Keen (`debuggerd -b`): `nanosleep` <- `sleep_for` <- `FPSSync::wait` <- `LibretroDroid::step`.
- **Tempo pedido ao `nanosleep`**, no Keen, lido em `/proc/<pid>/mem`: 9.223.370.453 segundos, ou 292 anos.
- **Contraprova:** com a primeira instrução de `FPSSync::wait` trocada por `ret` só na memória do processo, os dois jogos passam desse
  ponto e chegam à tela de abertura (`evidencias/02`).
- **Já está com os clientes:** as versões publicadas 1.17.53 e 1.17.55 têm os 11.966 títulos de DOS e o mesmo `libretrodroid-patched.aar`
  (blob `ef18ea4`). A troca de ritmo aparece no AAR desde `36aa389` (2026-09-03); no anterior, `5743485`, não existe.

## Causa-raiz

Em `../LibretroDroid-patched/libretrodroid/src/main/cpp`:

- `libretrodroid.cpp::step`: chama `advanceFrames`, roda o núcleo, aplica `updateSystemAVTiming` se o ritmo mudou e termina em
  `fpsSync->wait()`.
- `updateSystemAVTiming`: recria o `FPSSync`, que nasce com `lastFrame = TimePoint::min()`. A tolerância é 0,00001, então a diferença de
  0,0003 entre dois modos de vídeo do DOS já conta como mudança.
- `FPSSync::wait`: faz `sleep_until(lastFrame)`. O `min()` menos a hora atual estoura e vira uma espera enorme. Quem troca o `min()` pela
  hora certa é `advanceFrames`, que só rodaria no quadro seguinte.
- Só acontece sem vsync, isto é, com 5 Hz ou mais entre jogo e tela. O DOS roda a 70 Hz numa tela de 60.

## Hipóteses descartadas

- **Zip em "implode":** o Keen 7 do catálogo usa zip comum e congela; o 'Nam regravado em zip comum congela igual.
- **Botão que não chega ao núcleo:** no Keen, antes da troca de modo, o botão de teclado abre o menu do
  DOSBox Pure por cima do jogo; depois dela, nada.
- **O mesmo defeito ao voltar do menu ou de segundo plano:** `resume` também zera o `FPSSync`, mas roda na fila da thread de vídeo, entre
  dois `step`, e o `advanceFrames` seguinte acerta a hora antes da espera.
- **Mudar a tolerância de 0,00001 em `updateSystemAVTiming`:** esconderia só o caso do DOS (diferença de 0,0003). O Atari ST vai de 60
  para 50 e continuaria congelando. Não foi alterada.

## O que fazer

- **T1:** `FPSSync::wait` volta na hora se `lastFrame == MIN_TIME`. Guardar como patch em `libs/libretrodroid-patches/` e gerar o AAR
  novo, comparando com o atual como nas correções anteriores.
- **T2:** na tela, 'Nam e Keen 7 até a abertura, com som, no AVD e num aparelho de 60 Hz. Repetir numa tela de 90 ou 120 Hz.
- **T3:** ver se outro sistema muda de ritmo no meio do jogo com a tela longe dele (ex.: jogo europeu de 50 Hz).

## Correção

Commit `cb104c3`. `FPSSync::wait` volta na hora se `lastFrame == MIN_TIME`; o quadro seguinte é agendado por `advanceFrames`, como já era.

- Patch em `libs/libretrodroid-patches/fpssync-troca-de-ritmo.patch`; receita de compilação no `README.md` da mesma pasta.
- **AAR novo x anterior** (sha256 `dcd8f38f…` x `64ee4912…`): só os 4 `jni/*/liblibretrodroid.so` mudam. Dentro deles, os símbolos
  exportados são os mesmos e só `FPSSync::wait` muda de tamanho (arm64 100 -> 112 bytes, armv7 84 -> 104, x86 115 -> 131, x86_64 83 -> 93).
- Antes de mexer, os 4 `.so` do último build do checkout eram idênticos, byte a byte, aos do AAR anterior: nada além desta correção entrou.

## Validação (2026-12-29)

**Teste nativo** (`tests/native/test-fpssync-vsync.ps1`, AVD x86_64), com 5 casos novos de troca de ritmo:

- AAR anterior: 4 deles falham com `wait() did not return` (DOS em tela de 60, 90 e 120 Hz, e 59,94 -> 50 em 60 Hz).
- AAR novo: 9 de 9 passam. DOS a 69,42 / 70,45 / 70,70 quadros por segundo em 60 / 90 / 120 Hz; 59,94 -> 50 a 50,05.

**Na tela**, mesmo aplicativo e mesmos toques, trocando só o `.so`:

| Caso | AAR anterior | AAR novo |
|---|---|---|
| 'Nam, 60 Hz (Android 7.1) | para na troca de modo; thread de vídeo em `hrtimer_nanosleep` | abertura; menu do núcleo abre e fecha por cima |
| Keen 7, 60 Hz (Android 7.1) | idem | abertura e dentro do jogo |
| 'Nam, 120 Hz (Android 14) | para na troca de modo | abertura, 59 a 69 quadros por segundo |
| Keen 7, 120 Hz (Android 14) | idem | abertura e dentro do jogo, 60 a 70 quadros por segundo |

Imagens em `evidencias/03` e `evidencias/04`. A 120 Hz, o log diz `on a screen with refresh rate 120.000008`. O Android 7.1 ignora
`-vsync-rate` e fica em 60; a prova de 120 saiu de um AVD Android 14 temporário, com `min_refresh_rate` em 120.

**Som** (gravação WAV do emulador): no Keen 7 a 60 Hz, 32 de 32 segundos têm som. A 120 Hz, mudo no menu e com som da abertura em diante,
mais baixo que a 60 (causa não medida). O 'Nam ficou em silêncio na tela de título, com a trilha ativa e sem falhas de entrega
(`UndFrmCnt 0`); não passei da escolha de idioma, então não sei se ele tem som depois.

**Build do aplicativo:** `:lemuroid-app:assembleFreeBundleDebug` passa (`BUILD SUCCESSFUL`, com `verifyLibretroDroidBridge`), e o
`liblibretrodroid.so` de cada APK gerado é o do AAR novo (MD5 igual em arm64, armv7 e x86_64).

**Não testado:** aparelho físico (nenhum ligado ao PC), tela de 90 Hz na tela (só no teste nativo) e as ABIs de ARM em execução.

## T3: outros sistemas

**Sim, o Atari ST.** O núcleo Hatari troca o ritmo de 60 para 50 logo na abertura. Medido a 60 Hz com "Kick Off 2" e "Lotus Esprit Turbo
Challenge", usando o EmuTOS 1.3 como `tos.img`:

- AAR anterior: `Applying core AV timing change: fps 60.000000 -> 50.000000`, thread de vídeo em `hrtimer_nanosleep` e tela preta, nos dois.
- AAR novo: segue. No Kick Off 2, o EmuTOS abre e o jogo mostra uma mensagem própria (`evidencias/05`). Do Lotus há só o log, que passa da
  troca. Nenhum dos dois chegou a ser jogado.
- Hoje o cliente não chega nesse ponto: falta a BIOS, e o jogo nem abre (`2026-12-29-atari-st-nao-abre-falta-tos-img`).

**Rodaram a 50 quadros em tela de 60 Hz sem trocar de ritmo**, em cerca de 20 segundos cada: "Air Hockey" e "100% Star" (PS1 europeu),
"Lotus Turbo Challenge 2" e "Pinball I.Q." (Amiga), "Alien Soldier" (Mega Drive europeu), "Chase H.Q." e "Batman" (ZX Spectrum).

**Pelo código público dos núcleos** (a versão empacotada pode ser outra), também podem trocar no meio do jogo: Flycast (Dreamcast), Dolphin
(GameCube e Wii, ao escolher 60 Hz num jogo europeu), Genesis Plus GX, PicoDrive, PUAE (Amiga) e VICE. **Não provado em tela.** A correção
vale para todos, porque está na espera comum.

## Estado

Corrigido no código e provado em emulador. **Não publicado.** Os clientes nas versões 1.17.53 e 1.17.55 continuam com o defeito até a
próxima versão. Falta a prova num aparelho físico de 60 Hz, que a T2 pedia.
