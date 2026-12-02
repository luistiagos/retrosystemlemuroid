---
movido_por: Luis Tiago - 2026-12-02 - "pode mover e comitar" (corrigido em RomOnDemandManager; Digimon Grey.gba baixou da fonte 9 no moto g86)
---
# [BUG] Jogos do catalogo dao "ROM nao disponivel" embora o repositorio tenha o arquivo em outra fonte

**Data:** 2026-12-02
**Severidade:** media
**Complexidade:** alta
**Branch:** version10
**Origem:** investigacao (feature `2026-12-02-catalogo-igual-lemuroid` do projeto webarcade, T3); o dono classificou como
bug do Lemuroid: "Todos os source_id devem entrar, so nao pode repetir. O projeto retrobatnew ja tem essa solucao."

## Sintoma

O usuario escolhe um jogo do catalogo e o download sob demanda termina em "ROM nao disponivel" (`DownloadResult.NotFound`),
embora o arquivo exista no romsrepository. Isso vale para todo arquivo que o banco so tem numa fonte diferente da 1. O caso
medido sao **377 jogos de Game Boy Advance** (hacks, `Emuladores/romshack` no Hugging Face) que estao no catalogo do app e nunca
baixam. Acontece em qualquer aparelho e com qualquer controle: a falha vem da consulta e nao depende do hardware.

## Evidencia

- `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/shared/roms/RomOnDemandManager.kt:187` (`downloadRom`) e `:656`
  (`ensureArcadeDependencies`, para as dependencias de arcade): a consulta e sempre
  `find_by_file?path=<arquivo>&source_id=1&system=<endpoint>`, com `source_id=1` fixo.
- Servidor `romsrepository/mysite/dao.py::find_by_file` (287): com `source_id` preenchido, a consulta filtra
  `rom.source_id = %s`. As outras fontes nunca sao consultadas e o resultado e 404.
- Consulta ao banco em 2026-12-02 (`/api/executeQuery`), nos 34 sistemas do catalogo que o webarcade usa:
  `select rom.source_id, <host>, count(*) ... group by source_id, host` → fonte 1: HF 30.633 + archive.org 1.771; fonte 3:
  archive.org 119; fonte 9: HF 377. Em `gba`: fonte 1 com 2.584, fonte 9 com **377**. Exemplo: `Digimon Grey.gba` so existe
  na fonte 9 (`https://huggingface.co/datasets/Emuladores/romshack/resolve/main/gba/Digimon%20Grey.gba`).
- Conferido contra o endpoint real em 2026-12-02: as 377 de GBA dao 404 no
  `find_by_file ... source_id=1` (webarcade, `resolver-urls.js --conferir`, 0 divergencias em 525 consultas).
- A solucao ja existe no retrobatnew: `source/emulatorlauncher/emulatorLauncher/RomDownloadManager.Chain.cs::ResolveRepositorySources`
  (915) chama `GET /api/roms/download_sources?path=&system=` **sem `source_id`**. O servidor
  (`dao.py::get_download_sources`) devolve todas as fontes, com Hugging Face primeiro e depois `source_id` crescente. O cliente
  tira os links repetidos (`seenLinks`) e tenta um por vez ate um baixar. Se a lista vier vazia, cai no `find_by_file` legado.
  Depois disso tenta os prefixos de `hf-system-paths.json` (`RomDownloadManager.cs::BuildFallbackUrls`).

## Analise (etapa analitica, 2026-12-02)

Simbolos abertos:
- `RomOnDemandManager.kt::downloadRom` (171) — monta `find_by_file?...&source_id=1`, chama `resolveDownloadUrl` (so 1 URL), depois
  `downloadToFile` uma vez. Em erro de lookup: `Failure`; URL vazia: `NotFound`; `IOException` do download: `Failure`.
- `RomOnDemandManager.kt::resolveDownloadUrl` (265) — GET texto puro; 404/corpo vazio = `null`; 429 com retry; outros HTTP = `IOException`.
- `RomOnDemandManager.kt::downloadToFile` (723) — 4xx (exceto 429) = `PermanentHttpException`; falta de espaco tambem
  vira `PermanentHttpException` (linhas ~782 e ~839); apaga o `.download` parcial em qualquer erro.
- `ensureArcadeDependencies` (585), passo 2 (~650) — mesmo `source_id=1` fixo.
- retrobatnew `RomDownloadManager.Chain.cs::ResolveRepositorySources` (922): `GET /api/roms/download_sources?path=&system=`
  (sem `source_id`), JSON `{"sources":[{"link","source_id","format","senha"}],"success":true}`; erro de rede = lista vazia.

Comando que provou o contrato (2026-12-02):
`curl "https://emuladores.pythonanywhere.com/api/roms/download_sources?path=Digimon%20Grey.gba&system=gba"` →
`{"sources":[{"format":"gba","link":"https://huggingface.co/datasets/Emuladores/romshack/resolve/main/gba/Digimon%20Grey.gba","senha":null,"source_id":9}],"success":true}`
(a mesma ROM da 404 no `find_by_file ... source_id=1`).

Hipotese descartada: filtrar por `source_id` no cliente. O servidor ja ordena (HF primeiro, depois `source_id` crescente) e o
cliente so precisa dedupe de link.

## O que fazer

1. `RomOnDemandManager::resolveDownloadUrls(fileName, endpointSystem)`: chama `download_sources`, dedupe por link mantendo a ordem;
   lista vazia ou falha de rede cai no `find_by_file` legado (`source_id=1`), que mantem o comportamento anterior.
2. `downloadRom` e `ensureArcadeDependencies`: tentam as URLs em ordem ate uma baixar. `PermanentHttpException` de HTTP (4xx) passa
   para a proxima; falta de espaco (`InsufficientSpaceException`, subclasse nova) e cancelamento interrompem.
3. Prova: build `:lemuroid-app:compileFreeBundleDebugKotlin` + conferir no aparelho/AVD um GBA so da fonte 9 (ex.: `Digimon Grey.gba`).

## Implementacao (2026-12-02)

- `RomOnDemandManager.kt`: `resolveDownloadUrls` (download_sources, dedupe, fallback `find_by_file` source_id=1),
  `downloadFromAnySource` (tenta em ordem; para em `InsufficientSpaceException` e cancelamento), usados em `downloadRom` e no passo 2 de
  `ensureArcadeDependencies`. `PermanentHttpException` virou `open`; `InsufficientSpaceException` e subclasse nova.
- `./gradlew :lemuroid-app:compileFreeBundleDebugKotlin` OK; `ktlintMainSourceSetCheck` OK (baseline do modulo regenerado: 3 linhas
  de passivo deslocadas, nenhuma linha nova com violacao).
- **Prova em aparelho (moto g86, debug arm64, 2026-12-02):** busca "Digimon Grey" > tocar > Salvar. Logcat:
  `On-demand download URLs for Digimon Grey.gba: [https://huggingface.co/datasets/Emuladores/romshack/resolve/main/gba/Digimon%20Grey.gba]`,
  `downloadToFile HTTP 200 contentLength=33554432`, `ROM downloaded successfully: Digimon Grey.gba (33554432 bytes)`; o arquivo
  existe em `files/roms/gba/` com 33.554.432 bytes. Antes da correcao esse jogo dava `NotFound`.
- Nao exercitado em aparelho: o encadeamento de varias fontes (so havia uma URL para esse jogo) e as dependencias de arcade.
- Obs.: o deep link `play-game/id/<id>` NAO serve para testar download; cai no dialogo "Arquivo da ROM nao encontrado" (fluxo de arquivo local).
