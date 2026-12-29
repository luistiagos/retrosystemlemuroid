---
fecha_por: dono
---
# [BUG] Amiga 1200: jogo de vários disquetes pode abrir só com o primeiro, porque quem abre o arquivo não é fixo

**Data:** 2026-12-29
**Severidade:** media — 108 dos 119 jogos de Amiga 1200 do catálogo têm 2 ou mais disquetes
**Complexidade:** media — decidir qual dos 2 provedores de arquivo local atende, sem mudar o cache de quem já joga
**Branch:** version10
**Origem:** investigação (prova da correção de `2026-12-28-neo-geo-pocket-24-jogos-baixam-e-nao-abrem-arquivo-cru-com-nome-zip`)

---

## Sintoma

O mesmo jogo de Amiga 1200 às vezes abre com todos os disquetes na
lista de troca e às vezes só com o primeiro, sem o cliente mudar nada. Quando vem só o primeiro, o jogo para no pedido do disco 2.

## Evidência

- **O provedor muda.** 28 aberturas no AVD `lemu_api25_2gb` (1.17.55-DEBUG), renomeando a pasta de cache entre uma e outra para ver
  quem grava. A mesma ROM de Neo Geo Pocket saiu 8 de 8 vezes do `AllFilesStorageProvider` num emulador e 12 de 12 do
  `LocalStorageProvider` no outro, onde minutos antes tinha saído do primeiro. O zip de SNES saiu 7 de 7 do `LocalStorageProvider`
  (a 8ª não registrou carga). Não é meio a meio a cada abertura: tende a repetir e muda com a situação do processo. Lista em
  `evidencias/provedor-por-abertura.txt`.
- **Alcance:** lido por HTTP Range o índice dos 119 zips de `amiga1200/` de `assets/catalog_manifest.txt`: 119 lidos por inteiro, 108
  com 2 ou mais arquivos de disquete (`adf`, `adz`, `dms`, `ipf`, `fdi`). Ex.: "1869 (AGA)", 4 discos.

## Causa-raiz

- `AllFilesStorageProvider` e `LocalStorageProvider` declaram o mesmo esquema `file`. `StorageProviderRegistry.providersByScheme`
  monta um mapa a partir do conjunto injetado: fica o último.
- O conjunto vem do `SetFactory` do Dagger, que cria um `HashSet` (conferido no bytecode de `DaggerCollections`). A ordem dele depende
  do `hashCode` de identidade dos objetos, não da ordem de declaração. Por isso o vencedor muda.
- Só `LocalStorageProvider.getGameRom` chama `GameCacheUtils.extractMultiFloppyM3u`, que extrai todos os discos e cria o `.m3u`.
  `AllFilesStorageProvider.getGameRom` extrai só a primeira entrada compatível.

## O que fazer

Aprovado pelo dono em 2026-12-29, junto com `2026-12-29-dos-zip-com-compressao-antiga-implode-nao-abre`.

**Reproduzido na tela (2026-12-29, 1.17.55-DEBUG):** "1869 (AGA)" (4 discos no zip) atendido pelo `AllFilesStorageProvider`. O cache fica
só com `1869 (AGA)_Disk1.adf` e o menu do jogo não tem "Trocar disco".

**Símbolos abertos**
- `GameCacheUtils.extractMultiFloppyM3u`: não olha o sistema; em erro, a `ZipException` sobe.
- `AllFilesStorageProvider.getGameRom` / `LocalStorageProvider.getGameRom`: iguais, menos o `.m3u` e a pasta de cache.
- `CacheCleaner.clean`: a limpeza por tamanho não conhece `all-files-storage-games`; só `cleanAll` a apaga.
- `SavesManager` / `StatesManager`: o nome vem de `game.fileName` (catálogo), não da ROM entregue ao núcleo.
- `GameViewModelSaves.loadSaveState`: só troca de disco se há mais de um; `diskIndex` 0 de save antigo é o disco 1.
- O núcleo `puae` tem `puae_floppy_write_protection` e `puae_floppy_write_redirect`, e o app não define nenhuma: o jogo pode gravar no
  `.adf` do cache. Trocar a pasta sem aproveitar o arquivo antigo perderia esse progresso.

**T1 — função única.** `GameCacheUtils.resolveLocalRom(context, game, originalFile)`, chamada pelos dois provedores, com a pasta
`local-storage-games`:
- `.m3u` só em sistema que declara `m3u`;
- o que já estiver em `all-files-storage-games` é movido, não extraído de novo;
- `CacheCleaner.clean` passa a enxergar a pasta antiga.

**T2 — teste JVM:** 2 `.adf` devolve `.m3u`; disquete do cache antigo é aproveitado; zip comum, arcade e ROM crua como antes.

**T3 — tela:** "1869" com "Trocar disco"; save rápido feito na versão antiga (só disco 1) carrega na nova; SNES, arcade e NGP sem
regressão.

**Fora:** `StorageAccessFrameworkProvider` (pasta escolhida pelo usuário) também não monta `.m3u`, em todos os casos.

## Correção

`GameCacheUtils.resolveLocalRom`, chamada por `AllFilesStorageProvider` e `LocalStorageProvider`; cache único em `local-storage-games`;
arquivo do cache antigo é movido; `CacheCleaner.clean` enxerga a pasta antiga. Testes: `LocalRomResolutionTest` (9).

## Validação (parcial, 2026-12-29, 2 AVDs `lemu_api25_2gb`, app atualizado por cima)

- "1869 (AGA)": antes só o `Disk1` e menu sem "Alterar Disco"; depois os 4 discos nas unidades DF0 a DF3 e "Alterar Disco" com 4
  opções. Trocar para o Disco 2 e voltar ao 1 funcionou (log do núcleo).
- Disquete do cache antigo com 1 byte alterado (md5 `52edd98b...`) foi mantido na pasta nova.
- Save rápido feito na versão antiga (só disco 1) carrega na nova.
- SNES "7th Saga" abre. Suíte: 246 testes, 0 falhas, 1 pulado. `ktlintCheck`: só os 5 achados antigos de `GameSystem.kt`.

## Estado

Código pronto. **Falta provar:** (1) depois de carregar o save antigo, o jogo ainda lê os disquetes: o save pode guardar o caminho da
pasta antiga, e a abertura do "1869" não passou da apresentação; (2) arcade (1941) e NGP cru (Magical Drop Pocket) na tela com este
código. Depois: completar esta seção, mover para `testado/` com `movido_por`.
