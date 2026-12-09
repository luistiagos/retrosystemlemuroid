---
spec: spec.md
---

# Design — Popular catálogo de NEC PC-FX e DOS a partir do romsrepository

## Símbolos tocados

- `lemuroid-app/src/main/assets/mnemonico_map.json` — adicionar `"dos": "dos"` (`"pcfx": "pcfx"` já existe).
- `retrograde-app-shared/src/main/java/com/swordfish/lemuroid/lib/library/GameSystem.kt` — em `SystemID.DOS`, adicionar `supportedExtensions = listOf("dosz", "zip")` mantendo `uniqueExtensions = listOf("dosz")`.
- `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/shared/roms/RomOnDemandManager.kt` — em `extractMultiDiscZipIfNeeded` (ou `shouldExtractMultiDiscZip`), pular extração quando `game.systemId == SystemID.DOS.dbname`, mantendo o `.zip` intacto para o `dosbox_pure`.
- `catalog_manifest.txt` (raiz) e `lemuroid-app/src/main/assets/catalog_manifest.txt` — anexar exatamente as mesmas 74 linhas `pcfx/*.chd` e 11.966 linhas `dos/*.zip` obtidas de `https://emuladores.pythonanywhere.com/api/roms/fetch_roms_data`.
- `retrograde-app-shared/src/main/java/com/swordfish/lemuroid/lib/library/catalog/ManifestQuickLoader.kt` — bumpar `MANIFEST_SCHEMA_VERSION` de `50` para `51` com entrada no histórico inline.

## Caminho

1. **Build time (`PrebuiltDbGenerator`):** lê `lemuroid-app/src/main/assets/catalog_manifest.txt`, valida todos os `systemId` contra `SystemID.kt` (`pcfx` e `dos` já existem), codifica `fileUri` com `encodeUriPath` e gera `retrograde-prebuilt.db` com as novas entradas e índice FTS4.
2. **Runtime (instalação existente):** `ManifestQuickLoader.load()` detecta `loadedSchema (50) != MANIFEST_SCHEMA_VERSION (51)`, insere as novas linhas via `INSERT OR IGNORE` e atualiza o índice FTS4.
3. **Download sob demanda:** ao tocar num jogo de `dos` ou `pcfx`, `RomSystemMapper.toEndpointSystem` consulta `mnemonico_map.json` (`"dos"` → `"dos"`, `"pcfx"` → `"pcfx"`), consulta `download_sources`/`find_by_file` e baixa o `.zip` (DOS) ou `.chd` (PC-FX).
4. **Preparo / launch:** `extractMultiDiscZipIfNeeded` não mexe no `.zip` de `dos`; `LocalStorageProvider.resolveZipEntryName` busca apenas extensões internas em `getInnerRomExtensions(system)` (que para DOS retorna `["dosz"]`), então `.zip` sem `.dosz` dentro retorna `null` e é entregue diretamente ao `dosbox_pure`. Para `pcfx`, o `.chd` vai direto ao `mednafen_pcfx` após validação da BIOS `pcfx.rom` pelo `BiosManager`.

## Geração do manifesto a partir do `romsrepository`

- Fonte: `POST https://emuladores.pythonanywhere.com/api/roms/fetch_roms_data` para `mnemonicos = ["pcfx", "dos"]` com `infos = ["cover2d_url", "cover2d", "image_url", "thumbnail_url"]`.
- Formato: `system/filename|title|coverUrl|popularityIndex|isRepresentative`.
- Limpeza de título:
  - Remover extensão final e tags entre `(...)` e `[...]` (preservando sufixos como `- CD1` / `- CD2` no PC-FX para que múltiplos discos não colidam).
- Agrupamento `isRepresentative`:
  - Agrupar por `(systemId, title)`.
  - Escolher exatamente 1 representante (`1`) por grupo priorizando: (1) possui capa não vazia, (2) sem tag de idioma não-inglês, (3) menor nome de arquivo e ordem alfabética. Demais variantes recebem `0`.
- Sanitização de capas: descartar qualquer URL compartilhada por ≥ 3 títulos distintos (verificado: 0 ocorrências em ambos os sistemas).

## Comportamento em erro

- Se o endpoint `download_sources` / `find_by_file` falhar, `RomOnDemandManager` segue o fluxo existente de fallback/retry e exibe erro ao usuário.
- Se `pcfx.rom` estiver ausente, `GameLoader` dispara o fluxo existente de download automático de BIOS do HuggingFace.

## Rollback

Reverter o commit (ou remover as linhas `pcfx/` e `dos/` dos dois `catalog_manifest.txt`, reverter `mnemonico_map.json`/`GameSystem.DOS`/`RomOnDemandManager` e bumpar `MANIFEST_SCHEMA_VERSION` para que a limpeza de órfãos do `ManifestQuickLoader` remova as linhas do banco em instalações existentes).
