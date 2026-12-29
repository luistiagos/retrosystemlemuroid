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

Esperado pela leitura do código, **ainda não visto na tela**: o mesmo jogo de Amiga 1200 às vezes abre com todos os disquetes na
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

- Provar o sintoma na tela: abrir "1869 (AGA)" várias vezes e comparar a lista de discos e a pasta de cache.
- Fazer a escolha ser fixa e igual em toda abertura, com um só caminho de `getGameRom` para o esquema `file` (os dois são quase
  iguais), incluindo o `.m3u`.
- Atenção ao save: o nome da ROM entregue ao núcleo muda de `.adf` para `.m3u`. Conferir se o save de quem já joga continua valendo.
- Teste JVM: zip com 2 `.adf` devolve `.m3u` por qualquer provedor que atenda `file`.
