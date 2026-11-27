---
tipo: implementacao
demandas: [2026-11-26-gamecube-mario-kart-double-dash-trava-tela-dolby-s20-fe]
depende_de: []
---

# TASK-0022 — GameCube: expor "Modo dual-core" no menu do jogo

Feita **à mão, fora do pipeline** (decisão do dono, 2026-11-26): caminho B do modo `bug` do motor.
Plano e símbolos já abertos: seção "O que fazer" da demanda
(`../../2026-11-26-gamecube-mario-kart-double-dash-trava-tela-dolby-s20-fe.md`). Não refazer a análise.

## O que muda

- `retrograde-app-shared/src/main/java/com/swordfish/lemuroid/lib/library/GameSystem.kt`, bloco
  `SystemID.GAMECUBE` / `CoreID.DOLPHIN`, `exposedSettings`: + `ExposedSetting("dolphin_main_cpu_thread",
  R.string.setting_dolphin_dual_core)`, sem `values` (vira switch pelo `BOOLEAN_SET`). `defaultSettings` **não muda**.
- `retrograde-app-shared/src/main/res/values/strings.xml`: `setting_dolphin_dual_core` = "Dual-core mode".
- `retrograde-app-shared/src/main/res/values-pt-rBR/strings.xml`: `setting_dolphin_dual_core` = "Modo dual-core".
- `retrograde-app-shared/config/ktlint/baseline.xml`: regenerar se a inserção deslocar passivo do `GameSystem.kt`
  (pitfall do baseline por `linha:coluna`, `CLAUDE.md`), conferindo que só passivo antigo se moveu.

## Teste que prova

- Unidade (`lemuroid-app/src/test/java/com/swordfish/lemuroid/app/shared/game/`): `dolphin_main_cpu_thread` está nas
  `exposedSettings` de GAMECUBE/DOLPHIN e **não** está nas `defaultSettings`. Controle positivo: o teste falha no
  código de antes (rodar contra cópia/worktree da base, nunca `git stash`).
- E2E no moto g86: MKDD (Europe `.rvz`) ▸ menu ▸ opções: switch "Modo dual-core" ligado; desligar, sair, reabrir; no
  `logcat` do PID do `:game`, `CPU Thread separate = No`; o jogo passa da abertura. Religar e conferir
  `CPU Thread separate = Yes`. O mesmo switch aparece na UI de TV (mesmo `CoreOptionsPreferenceHelper`), se houver
  como abrir.
- `./gradlew ktlintCheck` completo e `:lemuroid-app:testFreeBundleDebugUnitTest` verdes.

#### Execucao

- Build: commit `812345a` (`TASK-0022: feat(cores): ...`). `./gradlew :lemuroid-app:assembleFreeBundleDebug
  :lemuroid-app:testFreeBundleDebugUnitTest ktlintCheck` (2026-11-26) → BUILD SUCCESSFUL, saída 0. Baseline do
  `retrograde-app-shared` regenerado com `:retrograde-app-shared:ktlintGenerateBaseline` (só o módulo: o global
  escreveria nos módulos do submódulo `lemuroid-cores`); diff = uma linha, o passivo antigo `no-blank-line-in-list`
  do `GameSystem.kt` deslocado de 3324 para 3331 pela inserção. Nenhum apontamento novo.
- Testes executados: `GameSystemGamecubeDualCoreTest` (novo, `lemuroid-app/src/test/.../shared/game/`):
  `gamecubeExpoeDualCore` (a chave está em `exposedSettings`, sem `values`) e `gamecubeNaoMudaPadraoDoDualCore` (fora
  de `defaultSettings`). Controle positivo: com o teste já escrito e o `GameSystem.kt` ainda sem a mudança,
  `gamecubeExpoeDualCore` falhou com `dolphin_main_cpu_thread não exposta: [dolphin_efb_scale]`. Suíte inteira do
  `testFreeBundleDebugUnitTest`: 146 testes, 0 falhas, 1 ignorado (já era).
- E2E: moto g86 (`ZY32LMNN9B`, Android 16), APK `lemuroid-app-free-bundle-arm64-v8a-debug.apk`, MKDD (Europe) `.rvz`
  (id 76326; ROM de 486.999.460 bytes obtida pelo mesmo `find_by_file` do app e posta por `adb push` na pasta de
  ROMs do debug). Evidência em `../../evidencias/TASK-0022/` (`logcat-e2e-g86.txt`, `menu-switch-ligado.jpg`,
  `dualcore-desligado-tela-titulo.jpg`).
  1. Padrão (sem preferência gravada): `CPU Thread separate = Yes`, `dolphin_main_cpu_thread=enabled`; passa do logo
     Dolby até a tela de título e a demo.
  2. Menu ▸ Configurações: "Resolução interna" e **"Modo dual-core"**, switch ligado. Desligado → preferência
     `cv_gc_dolphin_main_cpu_thread` gravada no Harmony (`files/harmony_prefs/harmony_options`). Menu ▸ Sair.
  3. Reaberto: `Updating core variable: dolphin_main_cpu_thread disabled`, `CPU Thread separate = No`; o jogo passa
     do logo Dolby e chega ao "PRESS START".
  4. Religado pelo mesmo caminho, sair, reabrir: `CPU Thread separate = Yes`, o jogo chega à demo. A preferência ficou
     ligada (estado de padrão).
- Desvios:
  - Controle positivo rodado na própria árvore de trabalho **antes** da edição do `GameSystem.kt` (só o teste novo
    escrito), não numa cópia/`git worktree`. Sem `git stash`; o código testado era o da base `3eac8f7`.
  - UI de TV não testada (nenhum AVD de TV aberto). Ela usa o mesmo `CoreOptionsPreferenceHelper.convertToPreference`
    (`BOOLEAN_SET` → `SwitchPreference`) que o menu mobile (`GameMenuCoreOptionsScreen`, mesmo teste de `BOOLEAN_SET`).
  - Ao desligar com o jogo rodando, o `updateVariables` chegou ao core na mesma sessão (o core não estava travado), mas
    o Dolphin só lê o dual-core no boot: o efeito apareceu ao reabrir, como previsto na demanda.
  - Para automação: o ≡ do pad só abre o menu segurado ≥ 500 ms (`MENU_LOADING_ANIMATION_MILLIS`); `input tap` e
    `input swipe` não abrem, `input motionevent DOWN`/`UP` com 1,2 s abre. `KEYCODE_BUTTON_MODE` por `input keyevent`
    no g86 vai para a tela inicial do sistema.
