---
fecha_por: dono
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

## O que fazer

- **T1:** `FPSSync::wait` volta na hora se `lastFrame == MIN_TIME`. Guardar como patch em `libs/libretrodroid-patches/` e gerar o AAR
  novo, comparando com o atual como nas correções anteriores.
- **T2:** na tela, 'Nam e Keen 7 até a abertura, com som, no AVD e num aparelho de 60 Hz. Repetir numa tela de 90 ou 120 Hz.
- **T3:** ver se outro sistema muda de ritmo no meio do jogo com a tela longe dele (ex.: jogo europeu de 50 Hz). Não medido.
