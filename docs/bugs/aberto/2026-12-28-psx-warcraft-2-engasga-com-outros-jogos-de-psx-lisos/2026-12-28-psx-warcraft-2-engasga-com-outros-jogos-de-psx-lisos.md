---
fecha_por: dono
---
# [BUG] WarCraft II de PlayStation 1 engasga no celular, e outros jogos do mesmo console rodam lisos

**Data:** 2026-12-28
**Status:** aberto
**Severidade:** baixa — um jogo, um cliente; ele reinstalou o jogo e segue sem solução
**Complexidade:** baixa para confirmar (comparar duas regiões do mesmo jogo); a correção depende da causa
**Branch:** version10
**Problema:** #118
**Origem:** triagem do chamado de suporte #686 (sessão `275621003452487@lid`, conta 2575)

---

## Sintoma

Realme C75 (Helio G92 Max, 8 GB, Android 16). O Warcraft 2 dá *"umas travadas"* no PlayStation 1 (`[260702]`, `[260704]`), enquanto
Resident Evil, no mesmo console, roda liso. Reinstalar não mudou (`[260722]`, `[260723]`). O cliente diz que no "DC" acontece o mesmo.

## Evidência

- O catálogo do app só tem uma versão de PlayStation 1: `psx/WarCraft II - The Dark Saga (Europe) (En,Fr,De,Es,It).chd`
  (`catalog_manifest.txt`, linha 44687). Há também `saturn/WarCraft II (USA)`.
- Não há WarCraft no catálogo de Dreamcast. O "DC" do cliente não foi identificado: pode ser o Saturn.
- A versão do app e o vídeo do engasgo não aparecem na conversa. **Versão não determinada.**

## Hipóteses — nenhuma verificada

1. A versão é europeia (50 quadros por segundo) numa tela de 60 Hz, o que repete quadros em intervalo irregular. É a mesma classe do doc
   do app de PC `psx-pal-50hz-em-tela-60hz-judder-syphon-filter_2026-09-13`. **Contra ela:** se o "DC" for o Saturn, aquela versão é
   americana e também engasga.
2. O aparelho não segura este jogo específico.

## Correcao

Não definida. Se for a hipótese 1, trocar a versão do catálogo pela americana é o caminho mais barato.

## Validacao

Num celular, comparar a versão europeia com a americana no mesmo trecho, com o contador de quadros ligado; depois, o jogo de Saturn.

## Licao

Sem lição até a causa ser provada.
