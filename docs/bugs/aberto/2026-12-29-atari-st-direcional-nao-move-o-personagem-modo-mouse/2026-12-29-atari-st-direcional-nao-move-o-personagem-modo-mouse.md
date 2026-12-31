# [BUG] No Atari ST o direcional não move o personagem até o cliente apertar Select

**Data:** 2026-12-29
**Severidade:** alta — o jogo abre e não responde ao direcional; o catálogo tem 734 arquivos de Atari ST
**Complexidade:** media — mapeamento de controle; o valor padrão é uma linha, mas os jogos de mouse precisam continuar jogáveis
**Branch:** version10
**Origem:** investigação (T3 de `2026-12-29-atari-st-nao-abre-falta-tos-img`)

---

## Sintoma

O cliente abre um jogo de joystick, aperta Fire, a partida começa e o personagem não anda. Nada na tela diz que o direcional está movendo
o mouse do computador. Vale para toque, controle e TV: é o estado inicial do núcleo.

## Evidência

- Log do aplicativo (1.17.55-DEBUG, AVD Android 7.1), linhas `Libretro variable`: `hatari_start_in_mouse_mode=true` e
  `hatari_mapper_select=TOGGLE_JOYMOUSE`.
- O mesmo `libhatari_libretro_android.so` x86_64, num frontend mínimo no AVD, com Bubble Bobble: Fire para começar e depois DIREITA segurada
  por 96 quadros. No padrão o personagem fica parado, e o Fire ainda inscreve o segundo jogador. Com `hatari_start_in_mouse_mode=false` ele
  anda e só um jogador entra (`evidencias/01`).
- Botões, no mesmo frontend: L3 (o que o botão de teclado envia) não faz nada; X abre o teclado virtual; Start derruba o núcleo
  (`2026-12-29-atari-st-start-fecha-o-jogo`).
- Aplicativo no moto g86 5G (Android 17, arm64), 2026-12-31, por toque: na partida, DIREITA segurada por 1,5 s não move o personagem; depois de
  um Select ele anda (`evidencias/02`).
- **Não testado:** controle físico.

## Causa-raiz

- `GameSystem.kt`, `ATARI_ST`: o `SystemCoreConfig` não tem `defaultSettings`, então vale o padrão do núcleo, que começa em modo mouse.
- `AtariST.kt` (controle na tela) descreve um mapeamento que o núcleo não usa. Pelas variáveis do log: Start abre o painel do núcleo
  (`TOGGLE_SETTINGS`), e não Return; L mostra a barra de estado, e não o teclado; o botão de teclado manda L3, que não tem função (`---`).
  O teclado virtual está em X, que o controle na tela não tem.

## O que fazer

- **T1:** decidir o modo inicial. Recomendo joystick (`CoreVariable("hatari_start_in_mouse_mode", "false")`). Jogos de mouse (Lemmings) e
  discos que param na área de trabalho (Arkanoid) precisam do mouse, e aí o Select alterna. Não medi quantos títulos são de cada tipo.
- **T2:** fazer o botão de teclado do controle na tela abrir o teclado virtual (`hatari_mapper_l3=TOGGLE_VKBD`) e corrigir o comentário de
  `AtariST.kt`. Vários jogos pedem tecla: 1943 usa F1 e F2, Aaargh! usa espaço.
- **T3:** provar no aplicativo, por toque e por controle: um jogo de joystick anda sem apertar nada antes, e o Lemmings continua jogável.
