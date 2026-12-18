# [BUG] Jogos de arcade (MAME, FBNeo, Neo Geo, CPS) sem capa

**Data:** 2026-12-07
**Severidade:** media
**Complexidade:** media
**Branch:** version10
**Origem:** relato do dono

## Sintoma

"Diversos jogos estão sem cover2d, principalmente os de MAME." (relato do dono, 2026-12-07; aparelho e versão do app
não informados). Vale para as UIs mobile e TV: sem imagem, o app mostra a capa gerada.

## Evidencia

Medido em 2026-12-07, do PC, com `User-Agent: okhttp/4.12.0` (e conferido com UA de navegador Android):

- URL do catálogo `https://adb.arcadeitalia.net/?mame=<rom>&type=title&resize=0`: **HTTP 200 `text/html`** (a página do
  site, ~29 KB) em todas as sorteadas. Nenhuma imagem.
- `https://adb.arcadeitalia.net/service_scraper.php?ajax=query_mame&game_name=growl` (API oficial, resposta em gzip)
  informa o formato novo: `url_image_title = https://adb.arcadeitalia.net/media/mame/machines/growl/title`.
- Formato novo: 100/100 sorteadas (seed 42) e amostra por sistema (até 20 de cada um dos 17) → `200 image/png`
  (2 falhas de conexão em `cave`, 200 na repetição). ROM inexistente → 404.
- Manifest: **15.943** linhas com a URL antiga, todas no mesmo formato exato e com `<rom>` em `[a-z0-9_]`
  (`mame289` 12.788, `fbneo` 1.814, `mame2003Plus` 942, `neogeo` 102, `galaxian` 49, `cps2` 47, `taito` 44,
  `dataeast` 36, `cps1` 29, `pgm` 16, `seta` 15, `psikyo` 14, `toaplan` 14, `cps3` 10, `kaneko` 9, `cave` 8,
  `technos` 6).
- Outros 1.480 do `mame289` não têm capa no manifest de propósito
  (`docs/bugs/no-ar/2026-10-17-mame289-capas-pretas-arcadeitalia/`).
- Controle dos outros hosts (25 de cada): igdb, hfsplay, romsportugues, pokebat → todos imagem;
  `raw.githubusercontent.com` → 22 imagem, 2 HTTP 404, 1 `text`.

## Causa-raiz

O arcadeitalia (terceiro) trocou o formato das URLs de imagem; o antigo passou a devolver HTML com status 200. O app
faz *hotlink* direto dessa URL: o Coil não decodifica o HTML, `LemuroidGameImage` cai no `GeneratedCover`
(`onError`).

Símbolos abertos:

- `ManifestQuickLoader::load` — grava `coverFrontUrl` no `INSERT OR IGNORE` e sincroniza as linhas existentes por
  `updateManifestFieldsWithTitle` (casa por `fileUri` da pasta de ROMs atual). Só faz a passada completa se mudar
  `versionCode` ou `MANIFEST_SCHEMA_VERSION` (49).
- `GameDao::updateManifestFieldsWithTitle` — capa do manifest não nula vence; vazia apaga só URL
  `https://adb.arcadeitalia.net/%` (o formato novo continua nesse prefixo).
- `ManifestQuickLoader::realignManagedRoots` + `RomsRootRealigner::plan` — jogo baixado em outro volume: a linha
  antiga (com arquivo) sobrevive e o placeholder novo é apagado; `merge` só leva favorito e último jogado. **Essa linha
  manteria a URL morta** mesmo com o manifest corrigido.
- `ThrottleFailedThumbnailsInterceptor` — só memoriza resposta não-2xx, em memória; não afeta a URL nova.

## Hipoteses descartadas

- **Bloqueio por User-Agent / `Accept`:** mesmo HTML com UA okhttp, UA de navegador e `Accept: image/*`.
- **Defeito do app (Coil/TLS):** a resposta já vem errada no `curl`/`urllib` do PC.
- **Outro host de capa fora do ar:** os demais maiores respondem imagem (amostra acima).
- **Trocar para flyer (capa 2D de verdade) nesta correção:** só 44/100 sorteadas têm
  (`/media/mame/machines/<rom>/flyer`), o testado pesa 2,5 MB (1000×1307) e `?resize=` não tem efeito. Fica como
  feature separada, com imagens reduzidas hospedadas por nós.

## O que fazer

1. `catalog_manifest.txt` e `lemuroid-app/src/main/assets/catalog_manifest.txt`: trocar as 15.943 URLs para
   `https://adb.arcadeitalia.net/media/mame/machines/<rom>/title`. Prova: 0 URLs antigas, 15.943 novas, nenhum outro
   campo alterado, os dois arquivos iguais.
2. `GameDao`: query que converte a URL antiga em qualquer linha (inclusive de outro volume), chamada na passada
   completa do `ManifestQuickLoader::load`. Prova: a SQL aplicada a um banco com as URLs antigas produz exatamente as
   URLs do manifest novo.
3. `MANIFEST_SCHEMA_VERSION` 49 → 50, histórico no `.kt` e tabela do `CLAUDE.md`.
4. Validar: `ktlintCheck`, build, e atualização por cima de uma instalação com o manifest antigo (banco antes/depois e
   captura da tela).

## Correcao

Itens 1 a 3 de "O que fazer" aplicados em 2026-12-07.

**Pendente: imagens de aviso.** No formato novo, jogo sem tela de título não dá 404: devolve a imagem "Mechanical —
This set has no Title Snapshot". Os pixels são iguais entre jogos e o arquivo não, então a detecção é pelo MD5 dos
pixels RGB (`92f04e810171e83ce868ce17f4e93737`, 640×480). Das 13.471 URLs distintas, a varredura leu 1.011 (as
primeiras em ordem alfabética) e achou 146 com o aviso e 0 pretas. Parada em 2026-12-08: o site deixou de aceitar
conexões deste PC (`curl` estoura em 21 s), provavelmente pelo volume das varreduras (não confirmado). Retomar com
poucas conexões, ou pela API `service_scraper.php` se ela informar a ausência (não testado).

## Aviso do romsrepository (2026-12-16): capas de arcade corrigidas na fonte

O banco central (`emuladores$Roms`, tabela `INFO`) foi corrigido em 2026-12-16 (T1c). Registro completo em
`D:\projects\romsrepository\docs\backlog\2026-12-12-estrategia-metadados-e-capas.md`, §14.26 a §14.28. **O app não
muda sozinho:** o `catalog_manifest.txt` continua com as URLs `title` do arcadeitalia.

- **`INFO.cover2d_url` agora:** 5.708 capas novas (3.835 do libretro, 1.873 flyers do LaunchBox); 5.956 telas de título
  aprovadas, espelhadas no dataset do Hugging Face (sem hotlink do arcadeitalia); null onde a imagem era aviso, vazia,
  404 ou fora de proporção. Thumbnail, marquee, `cover3d_url` e parte da `image_url` seguem no arcadeitalia, no formato
  novo.
- **Responde à pendência das imagens de aviso (seção Correcao).** Cruzando as 13.471 URLs `title` distintas do manifest
  (15.943 linhas) com as leituras da T1c: 4.569 boas, **3.147 com o aviso "no Title Snapshot"**, 1.188 com menos de
  2.000 bytes (na amostra de 12, telas vazias ou só texto), 386 fora de proporção, 24 pequenas demais e 4.157 não
  lidas aqui.
- **Sugestão (a decidir neste projeto):** regenerar a capa das linhas de arcade a partir de `INFO.cover2d_url`, em vez
  de varrer o site de novo. Onde ela for null, deixar sem capa para o app mostrar a capa gerada. Conferir antes como
  `GameDao::updateManifestFieldsWithTitle` trata a capa vazia: pelo registro acima, ela só apaga URL do arcadeitalia,
  que é o caso destas linhas.

## Validacao

- `ktlintCheck` completo e `:lemuroid-app:assembleFreeBundleDebug -PdevAbi=x86_64` passaram (baseline do
  `retrograde-app-shared` regenerado: só violações antigas que mudaram de linha).
- A SQL de `rewriteLegacyArcadeItaliaCovers`, aplicada ao prebuilt antigo, mudou 15.943 linhas e ficou igual ao
  prebuilt novo capa por capa.
- AVD `lemu_api25_2gb`, atualização por cima da 1.17.41-DEBUG: de 15.943 URLs antigas para 0 antigas e 15.943 novas,
  0 `FATAL`, 78.071 jogos. Uma linha movida de propósito para um segundo volume falso foi convertida e sobreviveu ao
  realinhamento. Início e catálogo do MAME 0.289 mostrando as telas de título.
- Não testado: aparelho físico e UI de TV.

## Licao

- Capa por *hotlink* de terceiro quebra sem erro HTTP: conferir o conteúdo, não só o status 200.
- Para achar imagem genérica, comparar os pixels; o arquivo pode variar entre jogos.
- Varrer milhares de imagens num site de terceiro precisa de ritmo baixo desde o começo.
