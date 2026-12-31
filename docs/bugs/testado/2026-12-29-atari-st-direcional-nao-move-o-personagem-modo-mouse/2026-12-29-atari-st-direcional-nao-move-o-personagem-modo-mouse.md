---
fecha_por: dono
movido_por: correcao fora do pipeline - 2026-12-31 - "No Lemuroid, corrija os bugs 2026-12-29-atari-st-direcional-nao-move-o-personagem-modo-mouse e 2026-12-29-atari-st-start-fecha-o-jogo: leia os documentos em docs/bugs/aberto/ e siga 'O que fazer'"
---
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

## Análise da correção (2026-12-31, antes de editar)

**Como foi medido:** frontend mínimo com os mesmos `libhatari_libretro_android.so` do aplicativo, no moto g86 (arm64), com 14 títulos baixados
das fontes do aplicativo. Fonte do núcleo: `libretro/hatari`, ramo `hitari2014-mercurial`, commit `d7703b7` (o binário é de 09/06/2026).

**Símbolos abertos**

- `hatari-mapper.c::update_input` — em modo joystick, só o botão mapeado para `JOYSTICK_*` move o joystick; em modo mouse, o direcional move
  o mouse e B clica. Select (`TOGGLE_JOYMOUSE`) alterna ao soltar.
- `hatari-mapper.c::Process_key` — percorre as teclas e aperta a que estiver mapeada em cada botão ou analógico. `---` é a tecla 0.
- `hatari-mapper.c::hatari_mapper_serialize_bidi` — grava o modo (mouse ou joystick) no save state: quem salva em modo mouse volta nele.
- `GameViewModelInput.kt::sendMergedMotionEvents` — com `mergeDPADAndLeftStickEvents` (caso do `ATARI_ST`), o direcional do controle físico
  vai ao núcleo como direcional **e** como analógico esquerdo. O toque manda só o direcional.
- `environment.cpp` do LibretroDroid não trata `RETRO_ENVIRONMENT_SET_MESSAGE`: o "Mouse Mode" do núcleo não aparece para o cliente.

**Achado: em ARM, `---` não é "sem função", é lixo no joystick.** A tabela `SDLKeyToSTScanCode` é `const char` com `-1` para "sem tecla". Em ARM o
`char` não tem sinal, o `-1` vira 255 e a comparação com `-1` nunca casa; o núcleo envia o byte `0xFF`, que no Atari é o cabeçalho dos dados do
joystick 1. O efeito foi medido em arm64; a causa vem da leitura do código, sem
desmontar o binário. Vêm em `---`: L3 e os dois analógicos. Medido no Bubble Bobble, DIREITA por 90 quadros (`evidencias/03`):

| Entrada | Modo joystick, sem mais nada | Com os analógicos mapeados |
|---|---|---|
| só o direcional (toque) | anda | anda |
| direcional + analógico esquerdo (controle físico) | pula e atira sozinho, e segue andando depois de solto | igual ao direcional |
| analógico direito | personagem se mexe sozinho | não medido à parte |
| L3 | personagem se mexe sozinho | abre o teclado |

**Três jogos com a entrada do controle físico** (`evidencias/04`):

| Jogo | Hoje | Só `hatari_start_in_mouse_mode=false` | Configuração escolhida |
|---|---|---|---|
| 1943 | avião parado | anda | anda |
| Rick Dangerous | não sai do título | personagem não anda | anda |
| Buggy Boy | corrida não começa | corrida cai para o placar | corre |

**Joystick ou mouse:** dos 14 títulos, 9 são de joystick, 2 de mouse (Lemmings, Dungeon Master), 2 param na área de trabalho e precisam do mouse
(Arkanoid, Xenon) e 1 pede a barra de espaço (Aaargh!). É uma amostra escolhida por mim, não uma proporção do catálogo.

**Hipótese descartada:** a T1 sozinha resolve. Resolve o toque; com controle físico, em ARM, troca um defeito por outro.

**Tasks**

- T1: `GameSystem.kt` (`ATARI_ST`), `hatari_start_in_mouse_mode=false` e os oito sentidos dos analógicos (`hatari_mapper_lu` a `hatari_mapper_rr`)
  em `JOYSTICK_*`. Prova: teste de unidade, inclusive que nenhum botão fica em `---`, e o aplicativo por toque e por controle.
- T2: `hatari_mapper_l3=TOGGLE_VKBD` e o comentário de `AtariST.kt`. Conferir no aplicativo se o atalho de menu L3+R3 deixa o teclado aberto.
  **Deixa**: o plano mudou, ver Correção.
- T3: aplicativo, por toque e por controle: jogo de joystick anda sem apertar nada antes; Lemmings jogável com a troca para mouse.

## Correção (2026-12-31)

Commit `9ef8f8e`:

- **T1:** o Atari ST começa em modo joystick, e os oito sentidos dos analógicos têm função.
- **T2:** o botão de teclado do controle na tela envia X, que abre o teclado virtual. Comentário de `AtariST.kt` corrigido.
- **Diferente do que a T1 e a T2 pediam: Select e L3 ficam sem efeito, e a troca joystick/mouse passa para o L1.** O aplicativo abre o menu com
  L3+R3, ou com Select+Start em controle sem L3/R3, e o primeiro botão chega também ao núcleo. Medido no moto g86, com L3 no teclado e
  Select na troca: depois do menu, o teclado cobria o jogo ou o direcional deixava de responder. No controle na tela nada muda: o mesmo
  botão, no mesmo lugar, continua alternando (agora envia L1). L1 antes só mostrava a barra técnica do Hatari.
- L3 e Select recebem `RETROK_LCTRL` (tecla Control), e não `---`, por causa do lixo no joystick em ARM.

## Validação

- `AtariStControlsTest` 5/5; suíte do módulo com 257 testes, 0 falhas, 1 pulado; `ktlintCheck` do projeto passou.
- moto g86 (Android 17, arm64), aplicativo com o APK desse código (MD5 conferido):
  - toque, Bubble Bobble (`evidencias/05`): anda sem apertar nada antes; o botão Select alterna para mouse e volta; o teclado abre e fecha;
  - controle (`evidencias/06`): no Bubble Bobble, direcional e analógico andam sem pular nem atirar sozinho, e ao soltar o direcional ele para; no
    1943, o avião obedece depois de L3+R3 e de Select+Start;
  - Lemmings com controle (`evidencias/07`): L1, clique em "1 PLAYER", fase 1 rodando e a mira se movendo.
- Android 7.1 x86_64, por toque, com a versão anterior à troca de L1/L3/Select: Buggy Boy escolhe a pista, acelera e vira; Lemmings chega à fase 1.
- Todos os botões e analógicos, nos dois modos, no frontend em arm64: nenhuma queda.

## Limites

- O controle foi **simulado** no celular por `uinput` (o Android o vê como um controle USB). Nenhum controle de verdade foi testado, nem TV box.
- ARM de 32 bits não testado; o achado do `---` deve valer lá também, mas não medi.
- Nada na tela avisa que jogos de mouse pedem a troca de modo: o cliente do Lemmings ainda precisa descobrir o botão.
- Um save state feito em modo mouse volta em modo mouse. Nenhuma versão publicada abria Atari ST, então não há save antigo de cliente.
- Nada foi publicado.
