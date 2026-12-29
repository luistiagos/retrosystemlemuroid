---
fecha_por: dono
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
