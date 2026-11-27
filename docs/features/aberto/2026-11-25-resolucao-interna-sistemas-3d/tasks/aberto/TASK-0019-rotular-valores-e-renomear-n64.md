---
tipo: implementacao
demandas: [2026-11-25-resolucao-interna-sistemas-3d]
depende_de: [TASK-0018]
---

# TASK-0019 — Rotular os valores de resolução dos seis sistemas e renomear as opções do N64

- **Criterio:** EARS-3, EARS-4, EARS-5, EARS-6, EARS-7, EARS-8, EARS-9
- **Toca:** `retrograde-app-shared/src/main/java/com/swordfish/lemuroid/lib/library/GameSystem.kt`,
  `retrograde-app-shared/src/main/res/values/strings.xml`, `retrograde-app-shared/src/main/res/values-pt-rBR/strings.xml`
  — design, "Portas de mão única" 1 e 3 e a tabela preenchida pela TASK-0018. Cada `ExposedSetting` de resolução
  (os cinco + as duas do N64) ganha um `ExposedSetting.Value` por valor que o core declara, **todos, sem teto**,
  com rótulo `Nativa (WxH)` / `Nx (WxH)` / `WxH`. Título com "(reiniciar)" onde a TASK-0018 viu que só aplica no boot.
  N64: títulos "Resolução interna (4:3)" / "(16:9)", chaves e valores crus inalterados.
- **Testes novos:** `lemuroid-app/src/test/java/com/swordfish/lemuroid/app/shared/game/GameSystemResolutionSettingTest.kt`
  ::valoresContidosNosDeclaradosPeloCore (todo `Value` está na lista capturada **e** toda a lista capturada tem
  `Value` — sem teto), ::n64ValoresRotulados, ::n64ChavesGravadasInalteradas — teste;
  e2e `evidencias/aceitacao.md`::*-2x-print-antes-depois (5), ::n64-titulos, ::n64-valores,
  ::n64-escolha-sobrevive-update (app publicado com 640x480 escolhido → instalar por cima → continua 640x480),
  ::tv-dpad-resolucao (AVD `lemu_tv_api25`), ::contagem-de-valores-por-sistema — e2e.
  Controle positivo de `valoresContidos…`: incluir um valor inexistente e ver o teste falhar.
- **Testes existentes:** `GameSystemResolutionSettingTest.kt` (TASK-0017), `GameSystemSingleScreenTest.kt`
- **Pronto local:** build verde + testes verdes; roteiro e2e acima no moto g86 e no AVD de TV
- **Publicacao:** próxima versão publicada pelo dono; verificação da `spec.md`
- **Rollback:** reverter o commit; as escolhas gravadas são valores crus do core e continuam válidas na versão anterior

#### Analise (2026-11-27, antes do codigo)

Simbolos abertos: `ExposedSetting.kt` (`Value(key, titleId)`, so id de string); `LemuroidCoreOption.kt::getEntries` /
`getCorrectExposedSettings` (rotulo = `getString(titleId)`, so os `Value` que o core declara, na ordem da lista do app);
`GameSystem.kt` blocos PS1 (l. 822), N64 (l. 697), DS/DeSmuME (l. 1538), 3DO (l. 2568), GC (l. 2886), Saturn (l. 2952).
`MissingTranslation` esta desligado no lint do app (`lemuroid-app/build.gradle.kts:234`).

Lista do DeSmuME: nao capturada em execucao (o aparelho abre o melonDS); lida no `.so` arm64
(`lemuroid-cores/bundled-cores/src/main/jniLibs/arm64-v8a/libdesmume_libretro_android.so`, strings apos
`desmume_internal_resolution`): `256x192|512x384|768x576|1024x768|1280x960|1536x1152|1792x1344|2048x1536|2304x1728|2560x1920`
(rotulos do core `1x (256x192)`…`10x (2560x1920)`). Conferir em execucao com o core trocado em Ajustes.

Rotulos (ordem crescente no menu, nativa primeiro; o teste compara conjunto, nao ordem):

| sistema | valor cru -> rotulo |
|---|---|
| PS1 | `disabled` Nativa, `enabled` 2x (a nativa do PS1 varia por jogo, 256..640 de largura: sem WxH) |
| GameCube | `1` Nativa (640x528), `2`..`6` Nx (640N x 528N) |
| DS | `256x192` Nativa (256x192), demais Nx (WxH) ate 10x |
| Saturn | `original` Nativa, `2x`, `4x`, `720p`, `1080p`, `4k` -> 4K; titulo "(reiniciar)": o proprio core declara "(restart)" |
| 3DO | `disabled` Nativa (320x240), `enabled` 2x (640x480) |
| N64 4:3 | `320x240` Nativa (320x240), multiplos inteiros Nx (WxH) ate 12x; `1440x1080` (4,5x) so WxH |
| N64 16:9 | so WxH, com nome padrao onde existe: 720p, 1080p, 1440p, 4K, 8K. O N64 e 4:3; nenhum valor 16:9 e "nativo" |

Strings: rotulo neutro (`2x`, `2x (512x384)`, `1440x1080`, `720p (1280x720)`) so em `values/` com
`translatable="false"`, nome `value_resolution_<rotulo>`; `value_resolution_native[_WxH]` em `values/` e `values-pt-rBR/`.
Titulos do N64: `setting_mupen64plus_43screensize`/`169screensize` mudam de texto, ids e chaves inalterados.
"(reiniciar)" nos outros quatro: pendente do teste no aparelho (TASK-0018 captura 2/2); hoje so o Saturn.
Teste: `GameSystemResolutionSettingTest` ganha `valoresContidosNosDeclaradosPeloCore` (listas da tabela do design +
DeSmuME acima), `n64ValoresRotulados`, `n64ChavesGravadasInalteradas`; `ndsExpoeResolucao` perde a assercao "DeSmuME e o
core padrao" (premissa errada, ver design).

#### Execucao
- Codigo (2026-11-27, sem commit): `GameSystem.kt` ganha `ExposedSetting.Value` nas 7 opcoes (gerado por script a
  partir da tabela acima: 4 rotulos traduziveis `value_resolution_native*`, 49 neutros `translatable="false"`);
  titulos do N64 "Resolucao interna (4:3)/(16:9)"; Saturn "Resolucao interna (reiniciar)".
- Testes executados: `./gradlew :lemuroid-app:testFreeBundleDebugUnitTest --tests "*GameSystemResolutionSettingTest"
  --tests "*GameSystemSingleScreenTest" --tests "*GameSystemGamecubeDualCoreTest"` -> 10 + 11 + 2, 0 falhas.
  Testes novos: `valoresContidosNosDeclaradosPeloCore`, `nativaPrimeiroNoMenu`, `n64ValoresRotulados`,
  `n64ChavesGravadasInalteradas`. Controle positivo: GC declarado `1|2|3|4|5|6|7` -> "10 tests completed, 1 failed";
  arquivo restaurado.
- `./gradlew ktlintCheck` verde. `retrograde-app-shared/config/ktlint/baseline.xml` regenerado: as 5 linhas de
  `no-blank-line-in-list` ja existentes no `GameSystem.kt` so mudaram de numero de linha (nenhuma linha em branco nova).
- E2E: **pendente** — moto g86 desconectado do adb em 2026-11-27. Falta tambem decidir "(reiniciar)" para PS1, GC, DS e
  3DO (TASK-0018 captura 2/2) e conferir em execucao a lista do DeSmuME (core trocado em Ajustes).
- Desvios do design: (1) PS1 e Saturn com rotulo "Nativa" sem WxH (nativa varia por jogo); (2) N64 16:9 sem "Nativa"
  nem Nx: o N64 e 4:3, rotulo WxH com 720p/1080p/1440p/4K/8K onde se aplica; (3) a spec fala em "1x (nativa)", o design
  (porta 3) em "Nativa (WxH)": seguido o design, mesmo formato do Dreamcast; (4) menu em ordem crescente, nao na do core.

#### Passagem de bastao (2026-11-27)

Estado: TASK-0017 commitada (`68316e8`), E2E pendente. TASK-0018 com valores capturados, falta a captura 2/2 (aplica na
hora?). TASK-0019 com codigo e testes verdes, E2E pendente. TASK-0021 descartada. TASK-0020 (Dreamcast pt-BR) intocada e
independente do aparelho. Tudo depende do **moto g86 conectado e destravado** (o menu do jogo nao abre sobre o keyguard).

Proximos passos, nesta ordem:
1. `adb devices` deve listar o `ZY32LMNN9B`; `adb shell svc power stayon true` durante o teste e `false` no fim.
2. `./gradlew :lemuroid-app:assembleFreeBundleDebug` e `adb install -r -t
   lemuroid-app/build/outputs/apk/freeBundle/debug/lemuroid-app-free-bundle-arm64-v8a-debug.apk`. O APK instalado hoje e
   o do `68316e8`, sem os rotulos. `install -r` mantem o banco, entao os ids abaixo continuam validos.
3. As ROMs ja estao no aparelho, em `files/roms/<systemId>/`. Ids: psx 42818, gc 26051, nds 34296, saturn 45006, 3do 147,
   n64 33998. Abrir com `MSYS_NO_PATHCONV=1 adb shell am start -W -a android.intent.action.VIEW -d
   "retrogamesystem://app.retrogamesystem.debug/play-game/id/<id>"`. `evidencias/dumpvars.sh <nome> <id>` grava o dump
   `Libretro variable:`.
4. Em cada sistema: menu ▸ Opcoes do core ▸ "Resolucao interna". Print com a nativa marcada e os rotulos (E2E das
   TASK-0017/0019). Escolher o 2o valor, voltar ao jogo, tirar print e guardar `adb logcat -d | grep "Updating core
   variable"`. Anotar se o desenho mudou sem reiniciar.
5. DS: Ajustes ▸ core do Nintendo DS = DeSmuME, reabrir o 34296, rodar o `dumpvars.sh nds-desmume 34296` e conferir os 10
   valores de `desmume_internal_resolution` contra o teste; depois repetir o passo 4. Voltar o core para melonDS no fim.
6. Preencher a coluna "aplica" do design. Onde so aplica ao reiniciar, acrescentar "(restart)"/"(reiniciar)" a
   `setting_<core>_internal_resolution` em `retrograde-app-shared/src/main/res/values{,-pt-rBR}/strings.xml`
   (`pcsx_rearmed`, `dolphin`, `desmume`, `opera`; o `yabasanshiro` ja tem).
7. Criar `evidencias/aceitacao.md` com as ancoras citadas na spec (`*-opcao-visivel`, `*-2x-print-antes-depois`,
   `aplica-na-hora-ou-reiniciar`, `n64-titulos`, `n64-valores`, `contagem-de-valores-por-sistema`).
8. `n64-escolha-sobrevive-update`: com a versao publicada instalada e 640x480 escolhido, instalar o build novo por cima e
   conferir que continua 640x480. `tv-dpad-resolucao`: AVD `lemu_tv_api25`, build com `-PdevAbi=x86`.
9. Rodar de novo os testes de `GameSystemResolutionSettingTest` e o `ktlintCheck` completo se as strings ou o
   `GameSystem.kt` mudarem.

