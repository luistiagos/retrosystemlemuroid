---
fecha_por: dono
---
# [BUG] 24 jogos de Neo Geo Pocket e Pocket Color baixam, o app diz "está pronto" e não abrem

**Data:** 2026-12-28
**Severidade:** media — 12 títulos em 2 sistemas nunca abrem; em Neo Geo Pocket é a única versão da lista
**Complexidade:** media — a abertura muda nos 2 provedores de arquivo local; o catálogo perde 12 linhas
**Branch:** version10
**Origem:** pedido do dono, depois do mesmo defeito no RGS de PC (retrobatnew, bug
`ngp-ngpc-titulo-zip-do-catalogo-recebe-ngc-cru-e-nao-abre_2026-12-27`)

O dono aprovou em 2026-12-28 as duas correções: reconhecer o jogo pelo conteúdo e tirar os 12 repetidos do Pocket Color.

---

## Sintoma

O cliente busca "Magical Drop Pocket", toca na versão NGP e em Salvar. O app baixa e pergunta "Magical Drop Pocket está pronto.
Jogar agora?". Ao abrir, aparece "Parece que o núcleo do Libretro teve um problema inesperado", com o conselho de limpar cache e
fazer a formatação de fábrica. Nada disso resolve.

## Evidência

Medido em 2026-12-28, AVD `lemu_api25_2gb` (Android 7.1, x86_64), APK debug 1.17.53 de 2026-12-21. O código de download e de
abertura não mudou até a 1.17.55: último commit de `lib/storage/local` = `73e0aee` (2026-06-10); de `RomOnDemandManager.kt` =
`a8cb4dc` (2026-12-09).

- **24 de 24 falham** com `java.util.zip.ZipException: error in opening zip file`; **2 de 2 controles abrem** (um `.ngp` e um
  `.ngc`). Lista em `evidencias/resultado-24-jogos-avd.txt`. Os arquivos foram postos por `adb push` no caminho e com o nome do
  catálogo, e abertos pelo deep link.
- **Pela UI, de ponta a ponta** (Magical Drop Pocket, NGP): 1.048.576 bytes gravados como `.zip`, "está pronto", tela de erro.
  Prints `01` e `02`; o `03` mostra os 2 controles e um dos erros.
- **O conteúdo é a ROM crua:** baixados os 24 pelo primeiro link de `/api/roms/download_sources`, nenhum começa com `PK`; todos
  começam com `COPYRIGHT BY` ou ` LICENSED BY` (cabeçalho SNK) e o link termina em `.ngc`.
- **Alcance no catálogo:** cruzadas todas as linhas `.zip` de `assets/catalog_manifest.txt` com `/api/roms/catalog`, só `ngp` (12)
  e `ngc` (12) têm link de outra extensão. Não conferidas: 355 linhas de arcade sem linha correspondente na API (cps2 193,
  cps1 100, neogeo 59, cave 3).
- **Telemetria:** 0 relatos em 498 registros `retrogamesystem*` desde 2026-10-01. Não prova ausência: este caminho não envia
  nada (ver Causa-raiz).

## Causa-raiz

O app decide se o arquivo é zip pelo nome, não pelo conteúdo.

- `retrograde-util/.../common/kotlin/FileKt.kt:80` `File.isZipped()` é só `extension == "zip"`.
- `lib/storage/local/AllFilesStorageProvider.kt::getGameRom` (é o provedor do stack trace): nome `.zip` -> `resolveZipEntryName` ->
  `GameCacheUtils.findInnerRomEntry`, que faz `ZipFile(zipFile)` sem tratar erro. O arquivo cru lança `ZipException`.
- `lib/storage/local/LocalStorageProvider.kt::getGameRom`: mesmo defeito, e lança antes, em
  `GameCacheUtils.extractMultiFloppyM3u` (também abre `ZipFile`). Os dois provedores atendem o esquema `file`; quem vence é o
  `StorageProviderRegistry`. **Corrigir os dois.**
- `GameLoader.load` captura a exceção e relança `GameLoaderError.Generic`; `GameViewModelRetroGameView` (`.catch`, ~linha 195) chama
  `requestFailureFinish` e `BaseGameActivity.performErrorFinish` só devolve o resultado. Nenhum deles chama `TelemetryReporter`.
- `RomOnDemandManager.downloadToFile` grava os bytes com o nome do catálogo, sem olhar o conteúdo.
  `extractMultiDiscZipIfNeeded` também tenta `ZipFile`, mas captura o erro e devolve o jogo como estava: não é a causa.

## Hipóteses descartadas

- **Download corrompido ou link quebrado:** os 24 baixam inteiros, e o WebArcade abre os mesmos 24 links (o `Unzip` dele, ao não
  reconhecer o zip, usa o arquivo como veio).
- **Core NGP com defeito:** os controles abrem no mesmo core.
- **Corrigir só o catálogo:** não serve. Em `ngp` o `.zip` é a única versão, e quem já baixou continuaria com o arquivo que não abre.

## O que fazer

**T1 — abrir pelo conteúdo** (resolve os 24 e quem já baixou, sem baixar de novo)
- Em `GameCacheUtils`, função que lê os 4 primeiros bytes e diz se é zip (`PK\x03\x04`; `PK\x05\x06` = zip vazio).
- Em `AllFilesStorageProvider.getGameRom` e `LocalStorageProvider.getGameRom`, logo depois do `isZipped()` e **antes** de qualquer
  `ZipFile`: se não é zip e `getInnerRomExtensions(system)` não é vazia, entregar a ROM com a extensão do sistema
  (`uniqueExtensions.first()`), copiada para o cache como já se faz com a extraída (`getCacheFileForGame`).
- Não mudar sistemas que recebem o `.zip` inteiro (arcade, DOS) nem o zip de verdade.
- A conferir: se o core NGP aceita ROM Color com extensão `.ngp` (os 12 de `ngp` são ROM `.ngc`). Não foi testado aqui.
- `StorageAccessFrameworkProvider` usa `ZipInputStream`, que devolve entrada nula em vez de lançar; por leitura, entrega o arquivo
  cru com nome `.zip`. Não foi testado: conferir com uma pasta do usuário.
- Teste JVM em `lemuroid-app/src/test/java/com/swordfish/lemuroid/app/shared/roms/` (modelo: `PcfxDosCatalogTest`): ROM crua com
  nome `.zip`, zip de verdade, arquivo vazio e sistema de arcade.

**T2 — tirar os 12 `.zip` de `ngc/` do catálogo** (os 12 de `ngp/` ficam)
- Cada um tem um par `.ngc` no catálogo com o **mesmo link**: conferido nos 12, nenhum jogo se perde.
- **Passar o campo 5 (`isRepresentative`) para 1 no par de 2 deles**, senão o jogo some da lista: `King of Fighters R-2 - Pocket
  Fighting Series (WR).ngc` e `Pocket Tennis Color - Pocket Sports Series (WR).ngc`. Nos outros 10 o título do par já tem
  representante.
- Editar por linha os dois arquivos: `catalog_manifest.txt` (raiz) e `lemuroid-app/src/main/assets/catalog_manifest.txt`.
  **Não copiar um sobre o outro:** hoje são diferentes (a raiz tem 8.068 linhas a mais e 56.195 capas antigas); o que vai no app é o
  de `assets`. O `.pipeline/projeto.md` ainda diz que são idênticos. Os dois usam LF.
- Subir `MANIFEST_SCHEMA_VERSION` 52 -> 53 em `ManifestQuickLoader.kt` (com o comentário) e a tabela do `CLAUDE.md`.
- **O WebArcade lê este `assets/catalog_manifest.txt` direto do ramo `version10`:** o push muda o catálogo do site. Conferir lá que
  os 12 títulos continuam na lista do Pocket Color.
- Não apagar as linhas `.zip` do banco (romsrepository): as versões já instaladas do app dependem delas.

**T3 — prova ponta a ponta**
- Antes e depois, pela UI: baixar e abrir Magical Drop Pocket (NGP). Depois, os 24 e os 2 controles; mais um zip de verdade
  (ex.: SNES) e um arcade, que não podem regredir.
- Arquivo já baixado pela versão antiga abre depois de atualizar o app por cima.
- Receita usada: AVD com `-read-only -no-window -no-snapshot`; ids por `run-as app.retrogamesystem.debug sqlite3
  databases/retrograde`; abrir com `retrogamesystem://app.retrogamesystem.debug/play-game/id/<id>`. O deep link não baixa a ROM e
  espera até 30 s de "Preparando o ambiente" a cada partida fria (~43 s por jogo).

**Fora deste bug (observado):** a tela genérica culpa o núcleo e sugere formatação de fábrica quando o defeito é do arquivo, e a
falha não chega à telemetria. Parente: `2026-12-23-aviso-de-crash-manda-trocar-nucleo-em-sistema-de-nucleo-unico`.

## Estado

Só análise e registro. Nenhum código nem catálogo foi alterado. Próximo passo: T1.
