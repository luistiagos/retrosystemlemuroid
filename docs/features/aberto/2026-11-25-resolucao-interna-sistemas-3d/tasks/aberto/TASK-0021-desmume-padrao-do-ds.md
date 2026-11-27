---
tipo: implementacao
demandas: [2026-11-25-resolucao-interna-sistemas-3d]
depende_de: [TASK-0018]
---

# TASK-0021 — DeSmuME como core padrão do DS

Decisão do dono (2026-11-26), depois do achado da TASK-0018: o melonDS (padrão de fato) não declara resolução; a opção
da TASK-0017 só existe no DeSmuME. Escolhida "trocar o core padrão para DeSmuME" entre: deixar só no DeSmuME / tirar o
DS do escopo / trocar o padrão.

## Análise (2026-11-26, antes de qualquer código)

Símbolos abertos:
- `retrograde-app-shared/.../lib/core/CoresSelection.kt::getDefaultCoreForSystem` — NDS: DeSmuME só se
  `desmumeMigrationHandler.hasPendingDesmumeSaves()` (há `.dsv` não vazio na pasta de saves), senão melonDS.
  `getSelectedCoreNameForSystem` **grava** esse padrão em `pref_key_core_selection_nds` na primeira leitura.
- Quem lê primeiro: `HomeViewModel.desmumeWarningNotification` → `coresSelection.getSelectedCores()` (todo sistema com
  mais de um core) ao abrir a Início. **Consequência: todo usuário que já abriu a Início tem `melonds` gravado**; mudar
  `getDefaultCoreForSystem` só alcança instalação nova (e quem nunca abriu a Início).
- `lib/migration/DesmumeMigrationHandler.kt::resolveSaveData` — melonDS: `.srm` ou `.dsv` mais novo convertido em raw;
  **DeSmuME: só `.dsv`** (o `.srm` é ignorado). `SavesManager` sempre grava `.srm`. Trocar um usuário existente de
  melonDS para DeSmuME = o jogo abre sem o save dele (o arquivo fica no disco, mas não é lido).
- `lib/saves/StatesManager.kt` — save state por `coreID.coreName`: estados do melonDS não aparecem no DeSmuME.
- `lib/library/CoreID.kt` — `DESMUME(isDeprecated = true)`. Usado por `CoreFallbackPolicy.findNextFallbackCore`
  (`allowDeprecated = false` em `GameLaunchTaskHandler.kt:134` e `:483`: o fallback automático pula o DeSmuME).
- `lemuroid-app/.../home/HomeViewModel.kt::desmumeWarningNotification` — com DeSmuME selecionado, a Início mostra
  `home_notification_desmume_deprecated_*` ("DeSmuME se aposentando em breve… mude para melonDS"). Com DeSmuME padrão,
  toda instalação nova veria o aviso para sair do padrão.
- `GameSystem.kt` (NDS) — DeSmuME: `defaultSettings` `desmume_frameskip=1`, `desmume_pointer_type=touch`,
  `desmume_internal_resolution=256x192`; **sem** `supportsMicrophone` (só o melonDS tem). `statesVersion` só no melonDS.

Binários (arm64, `lemuroid-cores/bundled-cores/src/main/jniLibs/arm64-v8a/`, leitura de strings):
- DeSmuME: `desmume_cpu_mode` declara só `interpreter` (sem JIT no arm64). `desmume_internal_resolution` com rótulos
  `1x (256x192)`, `2x (512x384)`, … `desmume_opengl_mode` existe.
- melonDS: `melonds_jit_enable` presente; nenhuma chave de resolução (`melonds_render_mode`, `melonds_opengl_filtering`).
  Hipótese descartada: ativar resolução no melonDS — o core empacotado não tem a opção.

Custos que vêm com a troca (para o dono aceitar ou mitigar):
1. Sem microfone no DS por padrão (jogos de soprar/falar).
2. Desempenho: DeSmuME é interpretador no arm64; melonDS tem JIT. **Não medido** — medir FPS do mesmo jogo nos dois
   cores no moto g86 e, se possível, num aparelho fraco (TV box armeabi-v7a).

## Decisão final do dono (2026-11-26): NÃO implementar

Depois de saber que o DeSmuME vem marcado como descontinuado (rótulo `"DeSmuME (Deprecated)"`, aviso da Início e
`TODO … as soon as Desmume is gone` herdados do Lemuroid original no commit `1071b08`; flag `isDeprecated` em
`ec4e2f6`, bug `2026-11-18-3ds-azahar-trava-sem-crash-nao-aciona-fallback-citra-legacy`), o dono revogou a troca:
"se ele foi descontinuado no projeto deve ter tido algum motivo que é melhor não pagarmos para ver". O melonDS segue
padrão. Nenhum código foi escrito nesta task. O motivo do autor original não está registrado no repositório.

## Decisões que ficaram sem efeito
- A. Alcance: só instalação nova (recomendado: nenhum save fica invisível) × migrar todos (exige converter
  `.srm`→`.dsv` e aceitar perda dos save states do melonDS).
- B. Marca de descontinuado: tirar `isDeprecated` do DeSmuME e o aviso da Início (recomendado) × manter.

## Plano (descartado)
- `CoresSelection.getDefaultCoreForSystem`: NDS → DeSmuME. Teste: padrão do NDS sem pref gravada = `desmume`; com
  `melonds` gravado continua `melonds`.
- Conforme B: `CoreID.DESMUME.isDeprecated`, `HomeViewModel.desmumeWarningNotification`, `CoreFallbackPolicyTest`.
- E2E no moto g86: instalação limpa → jogo de DS abre no DeSmuME, "Resolução interna" no menu; FPS anotado.

#### Execucao
- Build: --
- Testes executados: --
- E2E: --
- Desvios do design: --
