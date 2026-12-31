# [BUG] No Atari ST, apertar Start fecha o jogo ou abre o painel técnico do emulador, em inglês

**Data:** 2026-12-29
**Severidade:** alta — Start é o botão natural para começar, e ele derruba a partida
**Complexidade:** baixa — trocar a função do botão; corrigir o estouro exige recompilar o núcleo
**Branch:** version10
**Origem:** investigação (T3 de `2026-12-29-atari-st-nao-abre-falta-tos-img`)

---

## Sintoma

O cliente segura Start por um instante. No emulador Android 7.1 o jogo some, com a caixa "Retro Game System has stopped". No moto g86
(Android 17) o jogo é coberto pelo "Hatari main menu", um painel técnico em inglês; apertar Start de novo volta ao jogo.

## Evidência

- Aplicativo 1.17.55-DEBUG, AVD x86_64 com Android 7.1, Buggy Boy na tela de título: Start segurado por 400 ms na tela e o processo do jogo
  morreu (`evidencias/01`). Log: `FORTIFY: vsprintf: prevented write past end of buffer`, `Fatal signal 6 (SIGABRT)` na `GLThread`.
- Frontend mínimo com o mesmo `.so`, Speedball, Start no quadro 800: mesmo abort (saída 133). Sem Start, a partida segue até o fim.
- moto g86 5G, Android 17, arm64, 2026-12-31, Buggy Boy, Start por 400 ms: o processo continua vivo e o painel abre; o segundo Start o fecha
  (`evidencias/02`). Um aparelho só: não prova que o fechamento não aconteça em outros.
- Um `input tap` instantâneo não reproduziu no emulador. **Não testado:** controle físico e ARM de 32 bits.

## Causa-raiz

`hatari_mapper_start=TOGGLE_SETTINGS` é o padrão do núcleo: Start abre o painel interno do Hatari, e o desenho dele escreve além de um buffer
com `vsprintf`. A função exata não foi identificada (o `.so` não tem símbolos).

## O que fazer

- **T1:** em `ATARI_ST` (`GameSystem.kt`), dar outra função ao Start por `CoreVariable("hatari_mapper_start", ...)`. Conferir na descrição da
  variável, no log do aplicativo, quais valores o núcleo aceita. Conferir também se outro botão abre o mesmo painel.
- **T2:** provar no aplicativo, segurando Start em dois jogos, e corrigir o comentário de `AtariST.kt`.
