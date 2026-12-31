---
fecha_por: dono
movido_por: correcao fora do pipeline - 2026-12-29 - "No Lemuroid, corrija o bug 2026-12-29-atari-st-nao-abre-falta-tos-img: leia o documento em docs/bugs/aberto/ e siga O que fazer"
---
# [BUG] Nenhum jogo de Atari ST testado abre: falta a BIOS, e o aplicativo não a baixa

**Data:** 2026-12-29
**Severidade:** alta — os 2 jogos testados não abrem; o catálogo tem 734 títulos de Atari ST
**Complexidade:** media — a BIOS é uma entrada de configuração; o som exige mexer no LibretroDroid
**Branch:** version10
**Origem:** investigação (T3 de `2026-12-29-dos-congela-quando-o-jogo-troca-o-modo-de-video`)

---

## Sintoma

O cliente abre um jogo de Atari ST já baixado e recebe "Algo ruim aconteceu durante o carregamento da sua partida. Certifique-se de que a
ROM é suportada". A ROM está boa: o que falta é a BIOS, e o aviso não diz isso.

Visto em dois AVDs x86_64: 1.17.53-DEBUG no Android 7.1 e 1.17.55-DEBUG no Android 14. **Aparelho físico não foi testado.**

## Evidência

- "Kick Off 2 (1991)(Anco).stx" e "Lotus Esprit Turbo Challenge (1990)(Gremlin).stx" caem na tela de erro nas duas versões
  (`evidencias/01`).
- Log do núcleo: `TOS image '.../files/system/tos.img' not found. Content cannot be loaded`.
- Contraprova: com o EmuTOS 1.3 (`etos256uk.img`, livre) copiado para `files/system/tos.img`, os dois passam a carregar.
- `git grep -i "tos\.img\|emutos"` nos `.kt`, `.xml`, `.json` e `.txt` do repositório: só um comentário, em `GameSystem.kt:3554`.
- **O depósito de BIOS do projeto já tem o arquivo:** `tos.img`, 196.608 bytes, MD5 `C1C57CE48E8EE4135885CEE9E63A68A2`, CRC32 `D3C32283`,
  TOS 1.02 pelo cabeçalho. **Não testado no jogo.**

## Causa-raiz

- `GameSystem.kt`, sistema `ATARI_ST`: o `SystemCoreConfig` do Hatari não declara `requiredBIOSFiles`. O comentário diz "Hatari ships
  built-in EmuTOS; real TOS ROMs are optional", e o log do núcleo desmente isso.
- Sem a declaração, `BiosManager` não acusa falta e `BiosDownloader` não baixa nada.

## Segundo defeito, no mesmo sistema: sem som

O Hatari entrega o som uma amostra por vez (`audio_cb` em `retro_run`, no código público). Em `libretrodroid.cpp`,
`callback_audio_sample` só grava `callback audio sample (left, right) has been called` no log e descarta a amostra. Essa linha aparece em
massa no log do AVD. O silêncio em si não foi medido. Não verifiquei se outro núcleo do catálogo usa a mesma entrega.

## Hipóteses descartadas

- **ROM estragada:** a mesma ROM carrega quando a BIOS está no lugar.
- **O congelamento da troca de ritmo:** vem depois. Com a BIOS e o AAR anterior, o jogo para na troca de 60 para 50; o commit `cb104c3`
  resolve isso.

## O que fazer

- **T1:** declarar `requiredBIOSFiles = listOf("tos.img")` no `ATARI_ST`, incluir a entrada em `BiosManager.SUPPORTED_BIOS` com o MD5 e o
  CRC32 acima e corrigir o comentário. Na tela: apagar a BIOS no AVD, abrir um jogo e ver o aplicativo baixá-la sozinho.
- **T2:** em `callback_audio_sample`, juntar as amostras e mandá-las pelo mesmo caminho de `callback_set_audio_sample_batch`, sem linha de
  log por amostra. Patch em `libs/libretrodroid-patches/`, AAR novo comparado, e som medido na gravação do emulador.
- **T3:** jogar alguns títulos com o TOS 1.02. Com o EmuTOS, o Kick Off 2 mostrou "Low memory allocated ERROR"; não sei se é do EmuTOS, da
  memória configurada ou do disco.

## Análise da correção (2026-12-29, antes de editar)

**Símbolos abertos**

- `GameLoader.kt` (`load`) — chama `BiosManager.getMissingBiosFiles`; lista não vazia vira `GameLoaderError.MissingBiosFiles`.
- `GameViewModelRetroGameView.kt` — nesse erro, mostra a mensagem de carregamento da BIOS, chama `BiosDownloader.downloadMissing` uma vez e
  tenta de novo. Se o download falha, mostra `game_loader_error_missing_bios`. Celular e TV usam este mesmo caminho.
- `BiosDownloader.downloadSingle` — busca `<depósito>/tos.img` na raiz e confere o MD5 de `SUPPORTED_BIOS`; MD5 errado apaga e dá erro.
- `BiosManager.isBiosFileAvailable` — `tos.img` com outro MD5 é apagado e baixado de novo. Vale para quem pôs um TOS próprio na pasta; é a
  regra de todas as BIOS do aplicativo.
- `libretrodroid.cpp::step` — roda `retro_run` até `frames * frameSpeed` vezes. É o fim de cada chamada que encerra um lote de amostras.
- `audio.cpp::Audio::write` — grava na fila sem conferir se ela existe. Se a saída de som não abre, `fifoBuffer` é nulo e a chamada derruba o
  jogo. Os núcleos de amostra única nunca passavam por aqui; com a T2 passam, então a proteção entra junto.

**Medições**

- `curl .../bios/resolve/main/tos.img`: 196.608 bytes, MD5 e CRC32 iguais aos da Evidência; cabeçalho `602e 0102`, data 22/04/1987.
- `llvm-objdump --disassemble-symbols=retro_set_audio_sample_batch` no Hatari empacotado (x86_64): só `retq`. O núcleo ignora a entrega em
  lote; a de amostra única é a única saída de som dele.
- **Outros núcleos com a mesma entrega**, pelo desensamblado dos 52 `.so` x86_64 (quem lê o ponteiro guardado e chama por ele): FreeIntv
  (Intellivision), atari800, Caprice32 (Amstrad CPC), SameDuck (Mega Duck) e Uzem (Uzebox). Ter a chamada não prova que ela é usada: falta
  medir o som de cada um, antes e depois. FreeChaF e Vircon32 guardam o ponteiro e não o leem. Citra não exporta o símbolo e não foi visto.
- Catálogo de Atari ST, `catalog_manifest.txt`: 734 linhas — 279 `.ipf`, 224 `.stx`, 231 `.st`.

**Tasks**

- T1: `GameSystem.kt` (`ATARI_ST`) e `BiosManager.SUPPORTED_BIOS`. Prova: teste de unidade e AVD sem a BIOS.
- T2: `libretrodroid.cpp/.h` (juntar e descarregar no fim de cada `retro_run`, na ordem certa se o núcleo misturar as duas entregas) e
  `Audio::write`. Prova: teste nativo contra o `.so` do AAR, com o anterior como controle, e gravação do emulador.
- T3: títulos `.st`, `.stx` e `.ipf` com o TOS 1.02.

## Análise da T3 (2026-12-29, antes de editar)

**Como foi medido:** pelo aplicativo no AVD e por um frontend mínimo que carrega o mesmo `libhatari_libretro_android.so` x86_64, sem limite
de velocidade. O frontend permite repetir a abertura muitas vezes, com sementes diferentes do `rand()` que o Hatari usa na posição do disco.

- **O TOS 1.02 da T1 serve.** O TOS 1.02 britânico, o 1.04 e a opção de partida rápida (`hatari_fastboot`) não melhoram a abertura.
- **"Low memory allocated ERROR" é do EmuTOS.** O mesmo Kick Off 2, com a mesma memória, abre no TOS 1.02. No EmuTOS o erro continua com 2 MB.
- **Terceiro defeito: o disquete rápido (`hatari_fastfdc`, ligado por padrão no núcleo) quebra a abertura por sorteio.** Rick Dangerous
  terminou na área de trabalho do ST em 1 de 2 aberturas concluídas no aplicativo. No frontend, com o mesmo sorteio nos dois lados: 10 falhas em 60 com
  `hatari_fastfdc=true` e 0 em 60 com `false`; as 10 sementes ruins falharam de novo em 2 repetições e abriram com `false`. Bubble Bobble:
  1 em 20 contra 0 em 20.
- **Medição descartada:** a primeira comparação (11 falhas em 45, e "as mesmas 11 sementes") não era pareada. O núcleo chama `srand` com a
  hora, e a semente do frontend não valia. O frontend passou a fornecer `rand`/`srand`, e aí o resultado se repete.
- **Tela branca longa não é travamento.** Kick Off 2 só mostra a primeira imagem no quadro 2.850 (47 s a 60 quadros por segundo).
- `CoreVariablesManager.getOptionsForCore` — junta `defaultSettings` do `SystemCoreConfig` com as escolhas do usuário; é por onde a opção
  chega ao núcleo. O PUAE (Amiga) já usa.

**Decisão:** `defaultSettings = listOf(CoreVariable("hatari_fastfdc", "false"))` no `ATARI_ST`. A carga fica mais longa; em troca, o mesmo
jogo abre sempre. Prova: teste de unidade, comparação ligado/desligado em todos os títulos baixados e abertura no aplicativo.

**Fora deste bug, com registro próprio em `aberto/`:** `.ipf` não abre porque o núcleo não tem suporte
(`2026-12-29-atari-st-ipf-nao-abre-nucleo-sem-suporte`); o núcleo começa em modo mouse e o direcional não move o personagem
(`2026-12-29-atari-st-direcional-nao-move-o-personagem-modo-mouse`).

## Correção (2026-12-29)

- **T1** `9669d4a`: `tos.img` obrigatório no `ATARI_ST` e registrado no `BiosManager`; o aplicativo baixa sozinho e confere o MD5.
- **T2** `92e5116`: o LibretroDroid junta as amostras avulsas e as entrega em bloco, sem uma linha de log por amostra.
- **T3** `e1a733f`: `hatari_fastfdc=false` por padrão no `ATARI_ST`.

## Validação

- `AtariStBiosTest` 4/4; ktlint dos dois módulos passou; teste nativo do som: 9 de 9 no AAR novo, só o controle passa no anterior.
- Aplicativo sem `tos.img` no aparelho: baixou o arquivo, MD5 conferido, e o jogo abriu.
- Abrem no aplicativo (`evidencias/02`): Buggy Boy, Lotus, Bubble Bobble 1 e 2, 1943, Aaargh!, Lemmings, Rick Dangerous e **Kick Off 2**
  (`evidencias/03`). Versão final reaberta com Rick Dangerous, Kick Off 2 e Buggy Boy; os outros, com o disquete rápido ainda ligado e, no
  frontend, 5 de 5 aberturas com ele desligado.
- Som na gravação do emulador, segundos com RMS de 100 ou mais: Bubble Bobble 45 de 56, Rick Dangerous 14 de 51. Antes, 0.
- Outros sistemas que a T2 destravou, antes e depois: Atari 800 0 de 16 e 15 de 21; Mega Duck 0 de 16 e 14 de 19; Uzebox 0 de 19 e 2 de 21;
  Amstrad CPC 0 de 10 e 2 de 18. **Intellivision sem prova de som:** o Astrosmash abre e não descarta amostra, mas a tela de título gravada é muda.

## Aparelho físico (2026-12-31)

moto g86 5G, Android 17, arm64, 1.17.55-DEBUG instalado do zero com o mesmo código dos commits acima:

- Primeira abertura, sem `tos.img`: `MissingBiosFiles` às 11:19:43, download em 2 s, `MD5 OK`, e o Kick Off 2 abriu (`evidencias/04`).
- Rick Dangerous, Buggy Boy e Bubble Bobble também abrem. Os três primeiros a 60 quadros por segundo e com 0 amostra descartada; no
  Bubble Bobble não medi isso.
- Som: no `dumpsys media.audio_flinger`, a saída que toca a faixa do jogo registra cerca de -40 dB no Rick Dangerous, a partir do momento em
  que a imagem aparece, e -37 dB na abertura do Bubble Bobble. O volume do celular foi zerado depois disso.

## Limites

- Provado em AVD x86_64 (Android 7.1) e em um aparelho arm64 (moto g86). ARM de 32 bits não testado. Nada foi publicado.
- A carga ficou mais longa: a primeira imagem do Kick Off 2 vai do quadro ~2.880 (48 s) ao ~3.960 (66 s), com a tela branca e sem aviso.
- Arkanoid para na área de trabalho, porque o disco não inicia sozinho. Xenon 2 não abriu em nenhuma configuração; causa não encontrada.
- `.ipf`, direcional em modo mouse e Start que fecha o jogo têm registro próprio em `aberto/`.
