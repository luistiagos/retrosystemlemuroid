# [BACKLOG] Levantamento de viabilidade: novos sistemas Libretro (dez sistemas)

**Data:** 2026-12-08  
**Origem:** Solicitação do dono para avaliar inclusão de `pcfx`, `dos`, `scummvm`, `quake`, `prboom`, `apple2`, `apple2gs`, `cdi`, `astrocade` e `jaguarcd`  
**Tipo:** Levantamento técnico / Backlog  
**Relacionado:** [`sistemas-adicionaveis-libretro.md`](sistemas-adicionaveis-libretro.md) · [`adicionar-novo-sistema-libretro.md`](../prompts/adicionar-novo-sistema-libretro.md)

---

## 1. Resumo da avaliação

Conferência feita em 2026-12-08 contra `SystemID.kt`, `CoreID.kt`, `lemuroid-cores`, `catalog_manifest.txt`, o índice oficial do buildbot Android do Libretro (`https://buildbot.libretro.com/nightly/android/latest/<abi>/`) e os arquivos `.info` de `libretro/libretro-core-info`.

| Sistema | Situação no repo | Core Libretro Android (buildbot) | Complexidade | Recomendação |
|---|---|---|---|---|
| **pcfx** | **Já implementado** (0 entradas no catálogo) | `mednafen_pcfx` (já empacotado, 4 ABIs) | **Nula no código** | Popular catálogo via `romsrepository` |
| **dos** | **Já implementado** (0 entradas no catálogo) | `dosbox_pure` (já empacotado, 4 ABIs) | **Baixa** | Popular catálogo + ajuste `.zip` / `mnemonico_map.json` |
| **jaguarcd** | Não existe (`jaguar` cartucho já existe) | `virtualjaguar` v3.10.0 (4 ABIs; `.so` empacotado está defasado) | **Fácil** | Atualizar `.so` do `virtualjaguar` e registrar variante |
| **prboom** (Doom) | Não existe | `prboom` (4 ABIs) | **Fácil a Moderada** | Requer `prboom.wad` no `BiosManager` e layout touch FPS |
| **apple2** | Não existe | `applewin` (4 ABIs, sem BIOS externa) | **Moderada** | Forte dependência de teclado + paddles/mouse |
| **quake** | Não existe | `tyrquake` (4 ABIs, sem savestate) | **Moderada a Complexa** | Exige extração de zip preservando árvore `id1/*.pak` + layout FPS |
| **scummvm** | Não existe | `scummvm` (4 ABIs, sem savestate) | **Complexa** | Jogos em pastas multi-arquivo + assets `theme/`/`extra/` + mouse/teclado |
| **cdi** | Não existe | `same_cdi` (`arm64-v8a`, `armeabi-v7a`, `x86_64`; **sem `x86`**) | **Complexa / Desaconselhada** | BIOS MAME (`cdimono1.zip`), instável/pesado (Tier 4) |
| **astrocade** | Não existe | Sem core dedicado (só `mamemess`, **sem `x86`**) | **Complexa** | Core MAME/MESS gigante + softlist XML + BIOS MAME |
| **apple2gs** | Não existe | Sem `kegs`/`gsplus` no buildbot Android (só `mamemess`) | **Complexa / Inviável no fluxo padrão** | Exigiria portar core nativo ou usar `mamemess` |

---

## 2. Notas técnicas por sistema

### Já implementados (objeto da feature `2026-12-08-catalogo-pcfx-dos-romsrepository`)
- **`pcfx` (NEC PC-FX):** já possui `SystemID.PCFX`, `CoreID.MEDNAFEN_PCFX`, `MetaSystemID.PCFX`, `ControllerConfigs.PCFX`, `PCFX.kt`, `BiosManager` (`pcfx.rom`), `mnemonico_map.json` (`"pcfx": "pcfx"`) e logos normal/hover. Faltava apenas popular o catálogo (74 títulos `.chd` no `romsrepository`, 72 com capa).
- **`dos` (MS-DOS):** já possui `SystemID.DOS`, `CoreID.DOSBOX_PURE`, `MetaSystemID.DOS`, `ControllerConfigs.DOS_AUTO`, `DOS.kt` e logos normal/hover. Faltavam entradas no catálogo (11.966 `.zip` no `romsrepository`, 3.188 com capa), a entrada `"dos": "dos"` em `mnemonico_map.json`, `"zip"` em `GameSystem.DOS.supportedExtensions` e proteção contra extração indevida em `RomOnDemandManager.extractMultiDiscZipIfNeeded`.

### Próximos candidatos viáveis
- **`jaguarcd` (Atari Jaguar CD):**
  - O `libvirtualjaguar_libretro_android.so` atualmente empacotado em `lemuroid-cores` expõe apenas `j64|jag|rom|abs|cof|bin|prg`.
  - O binário atual do buildbot (`virtualjaguar` v3.10.0) já suporta `cue|cdi|chd` e traz a BIOS de CD embutida (sem BIOS externa obrigatória).
  - Não aceita `.iso` puro (apenas `.cue`/`.bin`, `.cdi` ou `.chd` com metadados `CHSE`).
  - Logos já existem em `logos_extracted/all-systems/077-jaguarcd__theme-atarijaguarcd-*.png`.
  - Custo: atualizar as 4 ABIs no `lemuroid-cores` (nova tag) + `SystemID`/variante reutilizando `CoreID.VIRTUALJAGUAR`.

- **`prboom` (Doom):**
  - Core `prboom_libretro_android.so` disponível nas 4 ABIs; extensões `wad|iwad|pwad|pk3`; `savestate = true`, `needs_fullpath = true`.
  - Exige `prboom.wad` no diretório `system/` (ou `system/prboom/`), facilmente atendido via `BiosManager`.
  - Principal esforço: desenhar layout touch confortável para FPS (movimento, strafe/virar, tiro, usar, trocar arma) e confirmar mapeamento RetroPad do PrBoom.
  - Logos já existem em `logos_extracted/all-systems/134-prboom-*.png`.

### Candidatos com adaptação arquitetural
- **`apple2` (Apple II — `applewin`):**
  - Disponível nas 4 ABIs, sem BIOS externa, extensões `bin|do|dsk|nib|po|gz|woz|zip|2mg|2img|iie|apl|hdv|yaml|m3u`.
  - Dificuldade principal: quase todo o acervo exige **teclado** (e parte usa paddles/mouse). É necessário validar se o core expõe teclado virtual interno via RetroPad ou implementar suporte de entrada adequado no Lemuroid, além de eventual suporte a `.m3u` para múltiplos disquetes em `.zip`.
  - Logos já existem em `logos_extracted/all-systems/068-apple2-*.png`.

- **`quake` (Quake 1 — `tyrquake`):**
  - Disponível nas 4 ABIs, extensão `.pak`, `savestate = false`, `needs_fullpath = true`.
  - Dificuldade principal: exige árvore de diretórios (`id1/pak0.pak`, `pak1.pak`, expansões `hipnotic/`, `rogue/`, `music/`). O `RomOnDemandManager.extractMultiDiscZipIfNeeded` atual só extrai `.zip` com `.cue/.gdi/.iso/.chd` e achata diretórios; seria preciso estender a extração para preservar subpastas e apontar para o `.pak` principal, além de criar layout touch de FPS 3D.
  - Logos já existem em `logos_extracted/all-systems/138-quake-*.png`.

- **`scummvm` (ScummVM):**
  - Disponível nas 4 ABIs, extensão `.scummvm`, `savestate = false`, `needs_fullpath = true`.
  - Dificuldade principal:
    1. Cada jogo é uma pasta completa com dezenas/centenas de arquivos + lançador `.scummvm` — foge do modelo 1 arquivo = 1 ROM do catálogo atual e requer extração preservando árvore de pastas.
    2. Exige pacote de temas/extras (`scummvm/theme/*`, `scummvm/extra/*`) em `system/`, exigindo descompactação de assets de sistema pelo `BiosManager` (ou `AssetsManager`).
    3. Jogabilidade point-and-click (mouse) + teclado virtual interno.
  - Logos já existem em `logos_extracted/all-systems/126-scummvm-*.png`.

### Não recomendados no momento
- **`cdi` (Philips CD-i — `same_cdi`):** ausente na ABI `x86`; exige BIOS MAME (`same_cdi/bios/cdimono1.zip` + `vmpega.rom`); já classificado como Tier 4 (parcial/instável/pesado no Android) em [`sistemas-adicionaveis-libretro.md`](sistemas-adicionaveis-libretro.md).
- **`astrocade` (Bally Astrocade):** sem core dedicado no buildbot; dependeria de `mamemess_libretro_android.so` (ausente em `x86`, binário muito grande), BIOS `astrocde.zip`, `mame/hash/astrocade.xml` e nomenclatura estrita de software list.
- **`apple2gs` (Apple IIgs):** `kegs` e `gsplus` não existem no buildbot Android do Libretro; dependeria de compilação/port próprio para as 4 ABIs ou de `mamemess` (mesmos entraves do Astrocade + dependência de teclado e mouse).
