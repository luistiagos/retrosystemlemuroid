---
fecha_por: dono
movido_por: correcao fora do pipeline - 2026-12-29 - "Corrija o bug [...] siga O que fazer, na ordem T1, T2, T3"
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

## Correção

Commits em `version10`, enviados ao origin em 2026-12-29: `65a561f` (T1) e `9cb9b93` (T2).

- **T1:** `GameCacheUtils.hasZipSignature` olha os 4 primeiros bytes. `GameCacheUtils.getRawRomNamedAsZip` devolve uma cópia em cache
  com a extensão do sistema quando o arquivo tem nome `.zip` e não é zip. `AllFilesStorageProvider.getGameRom` e
  `LocalStorageProvider.getGameRom` chamam essa função logo depois do `isZipped()`, antes de qualquer `ZipFile`. A cópia é refeita se
  o tamanho mudou ou se o original é mais novo. Zip de verdade, arquivo vazio, arcade e DOS seguem o caminho antigo.
- **T2:** 12 linhas `ngc/*.zip` fora dos dois manifestos; King of Fighters R-2 e Pocket Tennis Color passaram a representante;
  `MANIFEST_SCHEMA_VERSION` 53; tabela do `CLAUDE.md`. O `.pipeline/projeto.md` não diz mais que os dois manifestos são idênticos.
- **`StorageAccessFrameworkProvider` não mudou:** com pasta do usuário, o arquivo cru já abria (ver Validação).

**O que a análise errou ou deixou em aberto**
- `uniqueExtensions.first()` quebraria os sistemas em que essa lista é vazia, e a condição pegava o DOS (`dosz`). Ficou
  `firstOrNull()`, com DOS excluído pelo nome.
- "Quem vence é o `StorageProviderRegistry`" não é fixo. O conjunto do Dagger é um `HashSet`, e o provedor que atende muda de um
  processo para outro. Corrigir os dois era obrigatório. O efeito disso nos jogos de vários disquetes virou o bug
  `2026-12-29-amiga-varios-disquetes-provedor-de-arquivo-nao-e-fixo`.
- O core NGP aceita ROM Color com extensão `.ngp`: abre e roda em cores.

**Efeito para quem já tinha baixado um dos 12 `.zip` do Pocket Color:** a linha sai da lista e fica o par `.ngc`, a baixar de novo
(0,5 a 2 MB). O arquivo antigo continua no aparelho sem uso. Nenhum save se perde, porque esses jogos nunca abriram.

## Validação

AVD `lemu_api25_2gb` (Android 7.1, x86_64), 2026-12-29. Antes = 1.17.53-DEBUG; depois = 1.17.55-DEBUG com a correção. O APK de teste
foi compilado com mudanças sem commit de outra sessão na árvore (login e publicação), que não tocam nestes arquivos.

| Prova | Resultado |
|---|---|
| Antes, pela tela: Magical Drop Pocket (NGP), Salvar e Jogar | 1.048.576 bytes, "está pronto", tela de erro, `ZipException` |
| Depois, pela tela, do zero: o mesmo jogo | baixa, "está pronto", abre (`04`) |
| Arquivo baixado pela versão antiga, app atualizado por cima | abre sem baixar de novo |
| Os 24 mais os 2 controles | 26 de 26 com imagem do jogo (`05`, `resultado-lote-depois.txt`) |
| Zip de verdade (SNES, 7th Saga) e arcade (CPS1, 1941) | abrem |
| Cada provedor com a ROM crua, 20 aberturas | 8 pelo `AllFilesStorageProvider`, 12 pelo `LocalStorageProvider`; 20 abriram |
| Pasta escolhida pelo usuário, com a ROM crua `.zip` | abre (`06`) |
| King of Fighters R-2 `.ngc` (promovido), pela tela | aparece na busca, baixa e abre (`07`) |
| Catálogo depois de atualizar | 82.031 jogos; `ngc` 104 linhas, 0 `.zip`; `ngp` 21 linhas, 12 `.zip` |
| Testes JVM (`testFreeBundleDebugUnitTest`) | 237 testes, 0 falhas, 1 pulado; 7 novos em `RawRomNamedAsZipTest` |
| `ktlintCheck` | reprova só por 5 achados antigos em `GameSystem.kt`, arquivo não tocado; nenhum nos arquivos desta correção |

- **WebArcade:** o código de catálogo do site (igual ao publicado, `ea372a2`) rodou com o manifesto do ramo e a API ao vivo, depois do
  push. Os 12 títulos continuam no Pocket Color; a lista vai de 87 para 85 porque saíram repetidos. A tela do site não foi vista:
  ela pede login de cliente. Quem já abriu o site recebe a lista nova quando o cache de 24 h vencer.
- **1 das 8 aberturas do SNES** na medição dos provedores não registrou nem carga nem erro em ~30 s; as 4 seguintes abriram. O app
  ainda não tinha extraído a ROM, o que combina com a espera de até 30 s da partida fria. Causa não provada.
- **Não testado:** aparelho físico e TV box.
- **Achado à parte:** um DOS do lote não abre, igual na versão antiga. Virou o bug
  `2026-12-29-dos-zip-com-compressao-antiga-implode-nao-abre`.

## Lição

- Nome de arquivo não diz o formato: quem baixa de fonte externa decide pelo conteúdo.
- Dois provedores para o mesmo esquema de endereço: a ordem de declaração no Dagger não garante qual atende. Medir pela pasta de
  cache gravada, não pela leitura.

## Estado

Corrigido, provado no AVD e no ramo `version10`. Falta publicar: os clientes recebem na próxima versão do app que o dono publicar.
