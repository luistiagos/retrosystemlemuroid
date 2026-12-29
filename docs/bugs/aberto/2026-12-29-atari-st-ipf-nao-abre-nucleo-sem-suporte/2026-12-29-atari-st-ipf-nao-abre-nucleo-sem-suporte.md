# [BUG] Jogos de Atari ST em .ipf não abrem: terminam numa tela verde de computador, sem aviso

**Data:** 2026-12-29
**Severidade:** alta — 279 dos 734 arquivos de Atari ST do catálogo são `.ipf`; 212 dos 658 títulos só existem nesse formato
**Complexidade:** alta — recompilar o núcleo com a biblioteca de IPF, trocar as fontes ou tirar os títulos do catálogo
**Branch:** version10
**Origem:** investigação (T3 de `2026-12-29-atari-st-nao-abre-falta-tos-img`)

---

## Sintoma

O cliente baixa o jogo, abre, vê a tela branca por quase um minuto e depois a área de trabalho do Atari ST (fundo verde, dois disquetes e a
lixeira). O jogo nunca começa e nenhum aviso aparece.

## Evidência

- "500cc Grand Prix (Europe).ipf" e "Action Service (Europe).ipf" com o TOS 1.02: brancos no quadro 1.500, área de trabalho no 3.600 e no
  5.400 (`evidencias/01`), num frontend mínimo com o mesmo `.so` do aplicativo. No aplicativo (1.17.55-DEBUG, AVD Android 7.1) os dois
  ficaram brancos nos ~45 s observados.
- Log do núcleo ao abrir: `Warning: CAPS support for IPS files not in this build` (o texto do núcleo diz IPS).
- `libhatari_libretro_android.so` das 4 ABIs contém "This version of Hatari was not built with IPF support, this disk image can't be
  handled" e nenhuma referência a `CAPSInit`.
- `catalog_manifest.txt`, linhas `atarist/`: 734 (279 `.ipf`, 224 `.stx`, 231 `.st`); 658 títulos distintos, 212 só em `.ipf`.

## Causa-raiz

O núcleo Hatari do pacote foi compilado sem a biblioteca de IPF (CAPS). `GameSystem.kt` anuncia `ipf` em `supportedExtensions` do
`ATARI_ST`, e o catálogo oferece os arquivos.

## O que fazer

Decisão do dono, porque uma das saídas tira títulos do catálogo:

- **A (recomendada):** procurar fonte `.stx`/`.st` para os 212 títulos e tirar do catálogo os que ficarem sem fonte.
- **B:** recompilar o Hatari com a biblioteca CAPS. Conferir a licença dela antes: não verifiquei se permite uso comercial.
- Nos dois casos, `ipf` sai de `supportedExtensions` enquanto o núcleo não o ler.
