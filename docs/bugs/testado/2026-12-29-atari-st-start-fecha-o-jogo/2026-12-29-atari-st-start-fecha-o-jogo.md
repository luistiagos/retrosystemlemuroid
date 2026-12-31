---
fecha_por: dono
movido_por: correcao fora do pipeline - 2026-12-31 - "No Lemuroid, corrija os bugs 2026-12-29-atari-st-direcional-nao-move-o-personagem-modo-mouse e 2026-12-29-atari-st-start-fecha-o-jogo: leia os documentos em docs/bugs/aberto/ e siga 'O que fazer'"
---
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

## Análise da correção (2026-12-31, antes de editar)

**Valores aceitos:** `hatari_mapper_start` aceita 120 valores (lista lida do núcleo em execução): funções (`TOGGLE_*`, `JOYSTICK_*`, `MOUSE_*`,
`ROTATE_DISKS`), teclas (`RETROK_*`) e `---`.

**Outro botão abre o painel?** Não. No binário, `TOGGLE_SETTINGS` é o padrão só do Start; os outros botões têm outra função.

**O que pôr no Start:** apertado uma vez na tela de título de 9 jogos de joystick, no moto g86 (`evidencias/03`):

| Função | Resultado |
|---|---|
| `JOYSTICK_FIRE` | inicia 7: 1943, Bubble Bobble, Buggy Boy, Death Sword, Lotus, Rick Dangerous, Speedball |
| `RETROK_SPACE` | não inicia nenhum dos 7 |
| `RETROK_RETURN` | não inicia nenhum dos 7 |

Barbarian (ainda carregava) e Kick Off 2 (qualquer tecla avança a abertura) não separam as opções.

**Hipótese descartada:** `---` (Start sem função). Em ARM, `---` injeta lixo no joystick: o Rick Dangerous pulou a abertura sozinho. A explicação está
na análise de `2026-12-29-atari-st-direcional-nao-move-o-personagem-modo-mouse`.

**Decisão:** `hatari_mapper_start=JOYSTICK_FIRE`. Start começa o jogo, que é o que o cliente espera. Em modo mouse ele não faz nada.

**Tasks**

- T1: `GameSystem.kt` (`ATARI_ST`). Prova: teste de unidade, e todos os botões no frontend em Android 7.1 x86_64, com o padrão do núcleo como controle.
- T2: aplicativo, Start segurado em dois jogos; comentário de `AtariST.kt`.

## Correção (2026-12-31)

Commit `9ef8f8e`: `hatari_mapper_start=JOYSTICK_FIRE` no `ATARI_ST` e comentário de `AtariST.kt` corrigido. Nenhum botão abre mais o painel. O
estouro do `vsprintf` continua no núcleo, mas o cliente não chega a ele.

## Validação

- Controle positivo, no frontend em Android 7.1 x86_64, Buggy Boy: com o padrão do núcleo, Start derruba o processo (saída 134, `FORTIFY: vsprintf`);
  com a correção, segue até o fim.
- Aplicativo, Android 7.1 x86_64, Start segurado 3 s: Buggy Boy vai do título à escolha de pista e à corrida; Speedball percorre menu, time e
  partida (`evidencias/04`). O processo é o mesmo do começo ao fim e o log não tem `FORTIFY` nem `Fatal signal`.
- A versão final (com a troca de L1, L3 e Select), no mesmo Android 7.1, repetiu o Buggy Boy com Start 3 s: corrida iniciada, mesmo processo,
  0 `FORTIFY`; o botão de teclado abre.
- moto g86 (Android 17, arm64), versão final: Start 3 s começa a partida no Bubble Bobble; com controle, começa o 1943.
- Todos os botões e analógicos no frontend, nos dois modos: nenhuma queda.
- `AtariStControlsTest` 5/5: nenhuma opção usa `TOGGLE_SETTINGS`.

## Limites

- ARM de 32 bits e controle físico de verdade não testados (o controle foi simulado por `uinput`).
- Em jogo que só aceita tecla (Aaargh! pede espaço), Start não inicia; é preciso o teclado virtual.
- Nada foi publicado.
