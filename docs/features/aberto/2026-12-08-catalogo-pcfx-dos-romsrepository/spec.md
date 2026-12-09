---
criado_em: 2026-12-08
aprovado_por: dono (pedido direto em 2026-12-08: "utilize os já implementado e adicione os jogos no catalogo, vem de romsrepository, antes abra uma funcionalidade para isto")
verificacao: |
  No aparelho ou AVD:
  1. Abrir o catálogo e entrar em **NEC PC-FX**: listar os títulos em `.chd` com capas, tocar em um jogo, confirmar o download da BIOS `pcfx.rom` (se ausente) e da ROM e validar o boot no core Beetle PC-FX.
  2. Entrar em **DOS**: listar os jogos em `.zip`, tocar em um título e confirmar que o download on-demand conclui com o `.zip` intacto na pasta `dos/` e o jogo abre no core DosBox Pure.
---

# [FEATURE] Popular catálogo de NEC PC-FX e DOS a partir do romsrepository

## Problema

Os sistemas **NEC PC-FX (`pcfx`)** e **DOS (`dos`)** já estão implementados no código do app (`SystemID`, `CoreID`, `MetaSystemID`, `GameSystem`, layouts touch, paleta, shaders e cores empacotados em `lemuroid-cores`), mas o catálogo embutido (`catalog_manifest.txt`) não contém nenhum jogo para esses dois sistemas — fazendo com que eles nunca apareçam na lista de sistemas para usuários sem ROMs locais.

Além disso, o sistema `dos` apresenta três lacunas que impediriam o funcionamento via catálogo on-demand:
1. Não há entrada `"dos"` em `lemuroid-app/src/main/assets/mnemonico_map.json`, fazendo `RomSystemMapper.toEndpointSystem` retornar `null` e abortar o download.
2. `GameSystem.DOS` declara apenas `uniqueExtensions = listOf("dosz")` (e `supportedExtensions` herda esse valor), enquanto todo o acervo do `dos` no `romsrepository` (11.966 jogos) está em `.zip`.
3. `RomOnDemandManager.extractMultiDiscZipIfNeeded` extrai qualquer `.zip` que contenha `.cue`/`.iso`/`.chd` e apaga o `.zip`; para DOS, o core DosBox Pure monta `.zip` diretamente (inclusive quando há `.iso` dentro).

O repositório central `romsrepository` (`https://emuladores.pythonanywhere.com`) já hospeda ambos os acervos completos e verificáveis (`pcfx`: 74 jogos `.chd`; `dos`: 11.966 jogos `.zip`).

## Visão do usuário de TV box

1. **Dá para fazer só com o controle remoto/gamepad, sem toque, com foco visível em cada passo?** Sim. Os sistemas `pcfx` e `dos` entram na grade de sistemas e catálogo existentes da UI TV (Leanback) e mobile sem nenhum componente de tela novo; na TV, toda navegação e disparo de download seguem o foco D-pad já existente.
2. **Cabe numa TV 720p e num celular 720x1280 sem cortar texto?** Sim. Usa os mesmos cartões de sistema e catálogo existentes, com `game_system_title_pcfx`/`dos` e `game_system_abbr_pcfx`/`dos` já presentes em `strings-game-system.xml` e títulos limpos das tags de região/ano.
3. **Roda em Android 5 (API 21) com 1 GB de RAM, ou diz o que acontece lá?** Sim. Não há filtro de sistema por RAM (regra do projeto); o banco prebuilt cresce ~12 mil linhas (~15%), continuando carregado pelo `PrebuiltDbGenerator` sem inserções linha a linha na primeira abertura, e tanto Beetle PC-FX quanto DosBox Pure já rodam em `arm64-v8a` e `armeabi-v7a` com `minSdk 21`.
4. **O texto está em pt-BR e em inglês (`values-pt-rBR` e `values`)?** Sim. As strings de sistema, controle e download já existem em ambos os idiomas e nenhuma string nova visível ao usuário precisa ser criada.

## Decisões do dono pendentes

Nenhuma.

## Critérios de aceite

EARS-1. QUANDO o app inicia (instalação nova via `retrograde-prebuilt.db` ou atualização via bump de `MANIFEST_SCHEMA_VERSION`), O SISTEMA DEVE conter os jogos de `pcfx` (74 entradas `.chd`) e `dos` (11.966 entradas `.zip`, agrupadas por título limpo via `isRepresentative`) no banco `games` e visíveis na lista de sistemas.
*prova: teste `lemuroid-app/src/test/java/com/swordfish/lemuroid/app/shared/roms/PcfxDosCatalogTest.kt` + build `:lemuroid-app:generateFreeBundleDebugPrebuiltDb`*

EARS-2. QUANDO o usuário toca em um jogo de `dos` no catálogo, O SISTEMA DEVE resolver `"dos"` em `RomSystemMapper` via `mnemonico_map.json`, baixar o `.zip` do `romsrepository` e preservá-lo como `.zip` na pasta `dos/` sem descompactá-lo via `extractMultiDiscZipIfNeeded`.
*prova: teste `PcfxDosCatalogTest.kt` + inspeção de `RomOnDemandManager.prepareGameForLaunch`/`extractMultiDiscZipIfNeeded` e `GameSystem.DOS`*

EARS-3. QUANDO `GameSystem.findByIdOrNull("dos")` é consultado pelo scanner ou pelo `LocalStorageProvider`, O SISTEMA DEVE reconhecer `"zip"` em `supportedExtensions` (mantendo `uniqueExtensions = listOf("dosz")`) para que jogos `.zip` na pasta `dos/` sejam aceitos e entregues ao `CoreID.DOSBOX_PURE` sem exigir conversão para `.dosz`.
*prova: teste `PcfxDosCatalogTest.kt`*

EARS-4. QUANDO o usuário toca em um jogo de `pcfx` no catálogo, O SISTEMA DEVE resolver `"pcfx"` via `mnemonico_map.json`, baixar o `.chd` do `romsrepository`, garantir a BIOS `pcfx.rom` via `BiosManager` e iniciar no `CoreID.MEDNAFEN_PCFX`.
*prova: teste `PcfxDosCatalogTest.kt` (configuração estática e mapeamento) + verificação manual em aparelho/AVD*

## Superfícies

| Superfície | Decisão | Onde |
|---|---|---|
| UI mobile (Compose) | n/a — usa a grade de sistemas e catálogo existentes | — |
| UI TV (Leanback/foco) | n/a — usa a grade Leanback existente | — |
| processo `:game` | muda apenas suporte a `.zip` em `GameSystem.DOS` (core DosBox Pure já lê `.zip`) | `GameSystem.kt` |
| catálogo e banco | muda: +74 linhas `pcfx/` e +11.966 linhas `dos/` nos dois `catalog_manifest.txt`, bump `MANIFEST_SCHEMA_VERSION` 50 → 51 | `catalog_manifest.txt`, `lemuroid-app/src/main/assets/catalog_manifest.txt`, `ManifestQuickLoader.kt` |
| download de ROM/BIOS | muda: adiciona `"dos": "dos"` em `mnemonico_map.json` e impede `extractMultiDiscZipIfNeeded` de extrair `.zip` de `dos` | `mnemonico_map.json`, `RomOnDemandManager.kt` |
| Configurações e preferências | n/a — sem novas preferências | — |
| telemetria | n/a — sem eventos novos | — |
| cores/LibretroDroid | n/a — `.so` de `mednafen_pcfx` e `dosbox_pure` já estão empacotados | — |
| publicação | muda: distribuído na próxima versão publicada pelo dono (`build-and-upload.ps1`) | — |

## Fora de escopo

- Implementação dos demais 8 sistemas analisados (`jaguarcd`, `prboom`, `apple2`, `quake`, `scummvm`, `cdi`, `astrocade`, `apple2gs`), registrados no backlog [`2026-12-08-viabilidade-novos-sistemas-libretro.md`](../../../backlog/2026-12-08-viabilidade-novos-sistemas-libretro.md).
- Scraping adicional de capas além das já presentes no `romsrepository` (3.188 capas no `dos` e 72 capas no `pcfx`) ou cálculo externo de popularidade.
- Alteração de `.so` no submódulo `lemuroid-cores`.
