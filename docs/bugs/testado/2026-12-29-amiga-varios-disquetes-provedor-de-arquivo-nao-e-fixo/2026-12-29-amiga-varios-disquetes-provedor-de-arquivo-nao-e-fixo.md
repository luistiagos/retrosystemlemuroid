---
fecha_por: dono
movido_por: correcao fora do pipeline - 2026-12-29 - "termine os bugs [...] faça as provas que faltam, mova para testado/ e dê push do commit aa5f89c"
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
- o que já estiver em `all-files-storage-games` é aproveitado, não extraído de novo (movido no `aa5f89c`; usado no lugar
  desde o `75d927a`, ver T4);
- `CacheCleaner.clean` passa a enxergar a pasta antiga.

**T2 — teste JVM:** 2 `.adf` devolve `.m3u`; disquete do cache antigo é aproveitado; zip comum, arcade e ROM crua como antes.

**T3 — tela:** "1869" com "Trocar disco"; save rápido feito na versão antiga (só disco 1) carrega na nova; SNES, arcade e NGP sem
regressão.

**Fora:** `StorageAccessFrameworkProvider` (pasta escolhida pelo usuário) também não monta `.m3u`, em todos os casos.

## Achado na prova de 2026-12-29: mover o disquete quebra o save rápido antigo

Medido no AVD `lemu_api25_2gb` com o "1869 (AGA)", pelos `.adf` abertos em `/proc/<pid>/fd` e a posição de leitura em `fdinfo`.

- O save rápido guarda o caminho do disquete: descompactado (gzip), traz 3 vezes `.../cache/all-files-storage-games/amiga1200/1869
  (AGA)_Disk1.adf`. A versão do commit `aa5f89c` move esse arquivo, então o caminho deixa de existir.
- **Save antigo com o Disco 1 na unidade: funciona.** O núcleo recoloca o disco que já estava lá e o jogo lê o Disk1 na mesma
  sequência da versão antiga (420352, 431616, 380928 ... 59904).
- **Save antigo com outro disco na unidade: falha.** Fica sem disquete e o jogo mostra "1869A has a read error on disk block 721".
  Escolher "Disco 1" no menu não resolve, porque o núcleo acha que ele já está posto (lido no código, não testado na tela).
- **Controle:** o mesmo roteiro com um save feito na versão nova (caminho válido) lê normalmente.

**Símbolos abertos**
- `disk.c::restore_disk` (libretro-uae): abre o caminho do save; se não existe, tenta o que está em `currprefs`; se também não há,
  "faking inserted disk".
- `libretro-core.c::retro_disk_set_eject_state` + `disk.c::DISK_reinsert`: a troca esvazia a unidade na hora e só recoloca o disco
  cerca de 2 s depois (`2 * 50 * 312`).
- `GameViewModelSaves.loadSaveState`: chama `changeDisk` e, em seguida, `unserializeState`; cai dentro desses 2 s.

**Descartado:** esperar um quadro depois do `changeDisk` (não basta, são 2 s); inverter a ordem (mudaria PS1, Saturn e outros); deixar
um atalho no caminho antigo (a limpeza de cache contaria o arquivo duas vezes).

**T4 — não mover.** O disquete do cache antigo passa a ser usado onde está: `resolveLocalRom` devolve esse arquivo, e o `.m3u` aponta
para ele pelo caminho completo (`libretro-dc.c` aceita). Prova: o roteiro que falhou, com o jogo lendo o Disk1; testes JVM.

## Correção

Commits `aa5f89c` e `75d927a`.

- `GameCacheUtils.resolveLocalRom`, chamada por `AllFilesStorageProvider` e `LocalStorageProvider`: o resultado é o mesmo com qualquer
  um dos dois. Cache único em `local-storage-games`; `CacheCleaner.clean` enxerga a pasta antiga.
- `findLegacyCacheFile`: disquete deixado em `all-files-storage-games` é usado onde está. O `.m3u` leva o caminho completo dele e é
  refeito quando um disco muda de lugar.

## Validação (2026-12-29, AVD `lemu_api25_2gb`, Android 7.1 x86_64, app atualizado por cima)

Versão final (`75d927a`), "1869 (AGA)", com o cache e os saves feitos pela versão antiga:

- Antes: só o `Disk1`, menu sem "Alterar Disco", jogo parado em "PLEASE INSERT DISK D!". Depois: 4 discos abertos ao iniciar e
  "Alterar Disco" com 4 opções (`evidencias/01` e `02`).
- O `Disk1` antigo ficou intacto no lugar (md5 igual) e o `.m3u` aponta para ele.
- **Save antigo com o Disco 4 na unidade**, o roteiro que falhava: o `Disk1` é reaberto no caminho original e lido até o fim; trocando
  para o Disco 4, o jogo segue até o logotipo da Max Design (`evidencias/03`: erro no `aa5f89c`, depois a versão final).
- Sem regressão na tela: arcade 1941, Magical Drop Pocket (NGP cru) e 7th Saga (SNES) (`evidencias/04`).
- Suíte: 248 testes, 0 falhas, 1 pulado; `LocalRomResolutionTest` 11 de 11. `ktlintCheck`: só os 5 achados antigos de `GameSystem.kt`.
- Risco de um jogo pegar o disquete antigo de outro (a pasta antiga é uma só por sistema): nos 119 zips de `amiga1200/`, nenhum nome de
  primeiro disquete se repete. `amiga500` não foi medido.

## Limite conhecido

Se a limpeza de cache apagar o disquete antigo, o caminho gravado no save antigo deixa de existir. Aí o save carregado **com outro disco
na unidade** pode voltar a dar erro de leitura; com o Disco 1 na unidade funciona, e é ele que está lá ao abrir o jogo. Lido no código e
visto com o `aa5f89c`; não refeito com a versão final.

## Estado

Corrigido e provado no emulador. Não publicado. Não provado em aparelho físico.
