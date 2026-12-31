# [BUG] Parte dos jogos de Atari ST abre na tela verde do computador e só começa com dois cliques num programa

**Data:** 2026-12-31
**Severidade:** média — o jogo funciona, mas nada na tela diz o que fazer; no controle da TV o cliente tem de achar o botão do mouse
**Complexidade:** a definir
**Branch:** version10
**Origem:** investigação (T3 de `2026-12-29-atari-st-ipf-nao-abre-nucleo-sem-suporte`)

---

## Sintoma

O cliente abre o jogo e vê a área de trabalho do Atari ST: fundo verde, uma janela com o ícone de um programa (`GP.PRG`, `BUMPY1.PRG`) ou
nem isso. O jogo só começa se ele passar para o mouse (L1; na tela de toque, o botão Select), levar a seta até o ícone e dar dois cliques
com o Fire.

## Evidência

- Dos 213 títulos com `.ipf`, **59** param aí, com o programa na raiz do disco. Em 58 deles o setor de partida não executa e a pasta `AUTO`
  não tem programa; o Pharaoh III tem setor de partida e para mesmo assim. Conferido pela tela final e pelo diretório do disco convertido.
- Amostra de 15 desses 59, com os dois cliques feitos por roteiro: 15 abriram o jogo (`evidencias/06` do bug de origem, em `docs/bugs/testado/`).
- No aplicativo (Android 7.1, por toque): 500cc Grand Prix mostra `GP.PRG`, e os dois cliques o iniciam.
- **Não medido:** quantos dos 455 arquivos `.st` e `.stx` fazem o mesmo. O Arkanoid e o Xenon fazem (bugs irmãos de 2026-12-29), e o
  Bubble Ghost (`.stx`, `GHOST.PRG`) também, visto no aplicativo em 2026-12-31.

## Causa-raiz

O disco é assim: no Atari ST de verdade também era preciso abrir o programa com o mouse. Não é defeito do núcleo nem da conversão.

## O que fazer

Não investigado a fundo. Pistas:

- O Hatari tem início automático (`--auto`), mas na versão nova ele exige TOS 1.04 ou mais novo (`inffile.c`), e o aplicativo usa o 1.02. O
  binário do pacote contém textos de `autostart`; não verifiquei se dá para passar a opção pelo libretro.
- Alternativa mais simples: um aviso na tela quando o jogo de Atari ST parar na área de trabalho, dizendo o botão do mouse e os dois cliques.
