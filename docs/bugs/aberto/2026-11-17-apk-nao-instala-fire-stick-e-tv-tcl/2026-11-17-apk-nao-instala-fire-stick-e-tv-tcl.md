---
movido_por: triagem - 2026-12-31 - "Bug corrigido que volta: conferir a versao do cliente e reabrir"
versao_minima: 1.17.44
---
# [BUG] APK (`retro-game-system-armv7.apk`) não instala no Fire TV Stick e na Smart TV TCL Android

**Data:** 2026-11-17
**Severidade:** alta — impede a instalação do app na TV em dois chamados distintos; no #397 o cliente desistiu de tentar na TV após várias tentativas
**Complexidade:** alta — envolve tamanho/empacotamento dos cores em `:bundled-cores` (`libmamearcade_libretro_android.so` de 168,9 MiB) e ativos em `lemuroid-app/src/main/assets/`, ou investigação de rejeição do `PackageInstaller` em Fire OS / Android TV
**Branch:** version10
**Origem:** triagem dos chamados #344 (sessão `159056077574279@lid`) e #397 (sessão `50380083839110@lid`)
**REABERTO em 2026-12-31:** a mesma mensagem numa Smart TV TCL, com o APK já enxuto (chamado #696; o cliente citou "3,7 GB de espaço", sem dizer se livre ou total)

---

## Reaberto 2026-12-31 — chamado #696 (Smart TV TCL 43)

Problema: #5 (no painel ainda consta como `corrigido` na 1.17.44; reabrir é do operador, na tela).

Sessão `81578743054339@lid`, conta 3767, horários UTC.

- `[255775]` 25/12 00:07: o cliente informa a TV, *"TCL 43"*.
- `[264824]` 31/12 02:43: foto da TV com *"Retro Game System"*, *"O app não foi instalado."* e o botão *"CONCLUÍDO"*.
- `[264828]` 02:44: baixou *"pelo Downloader"*, com o código 2835763 (`[264825]`).
- `[264836]` 02:46: *"3,7 GB de espaço"*.
- `[264837]` 02:46: o agente passou o caso ao suporte. Nenhum humano respondeu até 31/12 17:35.

**A versão dele contém a correção.** Medido em 2026-12-31: `https://go.aftvnews.com/2835763` aponta para
`https://versions.digitalstoregames.com/RetroGameSystem/retro-game-system-armv7.apk`, que responde `Content-Length: 103709082` e
`Last-Modified: Mon, 21 Dec 2026 20:04:27 GMT`. É o APK enxuto (a correção saiu na 1.17.44, em 11/12), e o download foi dez dias
depois. A validação que faltava ("confirmar instalação via Downloader em TCL Android TV") deu negativa.

**O que muda na análise.** A triagem leu *"3,7 GB de espaço"* como espaço livre e descartou armazenamento. A leitura não se
sustenta (ver a análise abaixo): o cliente já tinha dito *"Mas ela tem pouco armazenamento"* (`[255779]`, 25/12 00:09), a frase
não diz se é livre ou total, e a mensagem genérica **é** a de falta de espaço até o Android 12.

### Análise de 2026-12-31 (2ª passada, antes de editar código)

**1. O que a frase "O app não foi instalado." quer dizer** (fonte AOSP `packages/PackageInstaller`, aberta nesta data):

| Android | Falta de espaço aparece como | Onde |
|---|---|---|
| 9 a 11 | "O app não foi instalado." (**toda** falha aparece assim) | `InstallInstalling::launchFailure(legacyStatus, msg)` não envia `EXTRA_STATUS`; `InstallFailed` assume `STATUS_FAILURE` |
| 12 | "O app não foi instalado." | `InstallInstalling::onCreate`: `createSession(params)` lança `IOException` (`PackageHelper.resolveInstallVolume`, "no room on allowed volumes") -> `launchFailure(STATUS_FAILURE, INSTALL_FAILED_INTERNAL_ERROR)` |
| 14 | "Ocorreu um problema ao analisar o pacote." | `InstallStaging::showError` |

O diálogo "Sem espaço" só sai quando a falta aparece **depois** de a sessão ser criada. A frase não exclui espaço.

**2. Quanto espaço o instalador com tela exige.** O caminho do Downloader (`content://`) guarda mais uma cópia do APK do que o
`pm install` usado na prova A/B abaixo. Livre antes do download >= **4 x APK + 2 x `lib/` extraído + reserva**: download, cópia de preparo
(só apagada em `DeleteStagedFileOnResult::onDestroy`, depois do resultado), cópia da sessão, e mais APK + `lib/` que a conferência final
exige (`PackageManagerServiceUtils::getMinimalPackageInfo`). A reserva é `min(5% da partição, 500 MiB)`
(`StorageManager::getStorageLowBytes`; 415 MB neste AVD), não 500 MB fixos. Previsão: 1.220 MB para a 1.17.55 e 788 MB sem os 5 núcleos.

**3. Reproduzido com a 1.17.55 publicada**, Android 12 de TV 32-bit (AVD `lemu_api31_32bit`, `/data` de 8,3 GB, Play Protect ativo),
pela tela do instalador. APK `armv7` com `lib/armeabi-v7a` renomeado para `lib/x86` e reassinado com a mesma chave:

| APK | Livre antes do download | Tela |
|---|---|---|
| 1.17.55 (106 MB) | 7,4 GB | App installed. |
| 1.17.55 (106 MB) | 850 MB | **App not installed. / Done** (`InstallFailed: Installation status code: 1`) |
| 1.17.55 sem os 5 maiores núcleos (62 MB) | 850 MB | App installed. |
| 1.17.55 | 1.190 MB | Out of space |
| 1.17.55 | 1.240 MB | App installed. |
| APK novo do Gradle (release, 61,1 MB) | 760 MB | Out of space |
| APK novo do Gradle (release, 61,1 MB) | 810 MB | App installed. |

Com menos espaço sai a frase genérica; perto do limite sai "Out of space". Uma rodada anterior deu 760 MB como suficiente e 1.190 MB
para a atual: estava contaminada por cópia do teste anterior apagada no meio. As quatro linhas finais conferem as 2 cópias na tela.
É a mesma tela da foto `[264824]`. O corte de novembro diminuiu o consumo, mas não o bastante.

**4. Casos de campo que o doc não tinha** (`/diag/query`, `Wpp_proccess`):
- **Espaço confirmado como causa:** `120959315009705@lid`, TV Box, 04/12, APK antigo. `[217346]` *"Avail size :0,97 GB"*; `[217537]`
  *"O app não foi instalado."*; `[217553]` *"Vou liberar espaço"*; `[217570]` 11:29 *"Consegui instalar na TV Box"*.
- **Mesmo APK, mesma marca, funcionou:** `109465965727871@lid`, TCL Android, 25/12, código 2835763 (1.17.55, publicada em 21/12).
  `[256241]`: app aberto, controle movendo a seleção (`[256239]` *"Funcionou bem"*). A TCL não recusa este APK.
- `226096222060615@lid`, TCL, 30/11: *"Esse não instala"* (APK antigo; sem desfecho na conversa).
- Telemetria (`errors`): a 1.17.55 `armeabi-v7a` rodou numa KTC 4K SMART TV com Android 14 em 22/12. Nenhuma TCL com 1.17.44 ou mais
  nova; a tabela só registra erro, então isso não prova que nenhuma instalou.

**5. Hipóteses descartadas nesta passada:**
- *Assinatura trocada entre versões:* o certificado (`ce3ebf1d972c0958...`, v2 e v3) é o mesmo em 1.17.34, 35, 38, 41, 42, 44, 47, 50, 53, 55,
  na edição `conta` e no arquivo do ar.
- *`targetSdk 35`, chave de debug ou Play Protect recusando o APK:* a 1.17.55 instalou com o Play Protect ativo no Android 12 de TV.
  O Play Protect age mesmo em TV (bloqueou um APK de teste com `targetSdk 30`, com tela própria *"Unsafe app blocked"*).
- *Verificação de desenvolvedor do Google no Brasil (30/09/2026):* o FAQ oficial
  (developer.android.com/developer-verification/guides/faq) diz que sideload ainda não é afetado e que a cobrança vale só para celular e tablet.
- *Símbolos de depuração sobrando nos `.so`:* 0 MiB removíveis nos 52 arquivos.

**6. O que continua sem prova:** que a TV do #696 estava sem espaço. Falta o print de Configurações > Armazenamento (livre **e** total).

**O que fazer:**
- **T1** `lemuroid-app/build.gradle.kts`: tirar do split `armeabi-v7a` os núcleos acima de 10 MiB (`fbneo` 48,3, `mame2003_plus` 23,3, `puae` 17,7,
  `ppsspp` 16,8, `flycast` 16,2: 122 dos 181,7 MiB). Baixam no 1º jogo pelo `CoreDownloader`, como o MAME 0.289. O `arm64` não muda.
  Os 5 existem na tag `1.24.0` com o mesmo blob do disco e respondem 200 com o tamanho exato. Prova: A/B da tabela acima com o APK do Gradle.
- **T2** `GameLoader::findLibrary` e `CoreDownloader::downloadCore`: a busca lenta varre `filesDir` pelo nome, então depois de subir `CORES_VERSION` ela
  acharia o núcleo da versão velha para sempre, e a pasta velha ficaria ocupando espaço. Ignorar e apagar versões antigas. Prova: teste de unidade.
- **T3** `buildSrc`: `ApkFootprintVerifier`, que derruba o build de release se o APK `armeabi-v7a` passar do orçamento de espaço. É a 3ª vez
  que o tamanho cresce sem ninguém ver (julho, novembro, agora). Prova: o APK 1.17.55 tem de reprovar e o novo passar.

### Implementação e validação (2026-12-31; integrado na `version10` em 2027-01-01, ainda não publicado)

- **T1** feita (`coresSobDemanda32`). `armeabi-v7a`: 103,7 -> 61,1 MB; `lib/` 190,5 -> 62,2 MB. O `arm64-v8a` segue com os 5 núcleos.
- **T2** feita (`DownloadedCores`). Mais um ponto achado: o `CoreUpdateWork`, 2 min depois de abrir o app, baixaria em lote os núcleos
  ausentes. Num APK que traz núcleos ele não baixa mais; só o jogo aberto pede o seu.
- **T3** feita (`ApkFootprintVerifier`, limite 420 MB fora a reserva): reprova a 1.17.55 (795 MB) e aprova o novo (368 MB).
  O `BundledCoresVerifier` passou a exigir na tag também os núcleos `armeabi-v7a`.
- **Jogo:** atualização por cima da 1.17.55 e abertura do KOF 97 no Android 12 de TV (bibliotecas x86): baixou o FBNeo e rodou.

**Contrapartida:** no 32 bits, o 1º jogo de arcade, PSP, Dreamcast ou Amiga exige internet, inclusive para quem já jogava offline e atualizar. Aceito pelo dono em 2027-01-01.

**Não validado:** instalação em TV TCL ou Fire TV real e Dreamcast em ARM real (ver o teste com o APK ARM, abaixo).

#### Teste dos 5 núcleos sob demanda em emulador (2027-01-01)

APK de release do commit `8868afa`, repacotado com bibliotecas x86/x86_64 e sem os 5 núcleos. ROM copiada por `adb`; núcleo baixado pelo app.

| Núcleo | Android 7.1 TV, atualização (x86) | Android 12 TV, instalação limpa (x86) | Android 5.0.2, 1 GB (x86_64) |
|---|---|---|---|
| MAME 2003 Plus | abriu (Yie Ar Kung-Fu) | abriu, na luta | abriu |
| PUAE | não testado | abriu (Zyconix; Kickstart baixado sozinho) | não testado |
| PPSSPP | baixou; caiu | baixou; caiu | abriu (Puzzle Bobble Pocket) |
| Flycast | baixou; abriu 1 de 4 | não testado | não testado |
| FBNeo | não testado | abriu (KOF 97) | não testado |

- **As quedas não vêm do download.** Controle no 7.1 com os mesmos núcleos embutidos no APK: o PPSSPP cai no mesmo ponto (`0x15ba2f0`, endereço
  `0x2020`) e o Flycast cai em 2 de 3 (`Verify Failed: bm_GetCode(...)`, `blockmanager.cpp:222`). Os arquivos baixados têm o MD5 dos do repositório.
  São falhas dos núcleos x86 de 32 bits; não dizem nada sobre os ARM, que usam outro dynarec.
- **Sem internet** (Android 12, KOF 97): depois das tentativas, a tela diz que o núcleo não foi carregado e pede para conferir a internet. Com a rede de
  volta, o mesmo jogo baixou o núcleo e abriu.
- **Achado à parte, não corrigido:** em inglês dos EUA o aviso de download aparece como "……" (`lemuroid-app-ext-free/src/main/res/values-en-rUS/strings.xml`).
  Em pt-BR o texto é "Baixando núcleo…".

#### Teste com o APK ARM de 32 bits, sem alteração (2027-01-01)

Android 11, 2 GB de RAM e 8 GB de armazenamento: AVD `lemu_api30_arm32`, imagem `android-30;google_apis;x86`, que traz tradutor de ARM
(`ro.product.cpu.abilist=x86,armeabi-v7a,armeabi`, `libndk_translation.so`). APK de release do `8868afa`, instalado como `primaryCpuAbi=armeabi-v7a`.

**Instalação pelo app Arquivos e pela tela do instalador, com 975 MB livres antes do download:**

| APK | Tamanho | Livre exigido pela conta | Resultado |
|---|---|---|---|
| 1.17.55 publicado | 103,7 MB | ~1.190 MB | "App not installed.", sem falar em espaço |
| novo | 61,1 MB | ~763 MB | "App installed."; abriu |

**Jogos, com o núcleo ARM baixado pelo app** (os 5 com o MD5 dos do repositório):

| Núcleo | Resultado |
|---|---|
| MAME 2003 Plus | rodou (Yie Ar Kung-Fu) |
| PPSSPP | rodou e respondeu ao X (Puzzle Bobble Pocket) |
| FBNeo | rodou (KOF 97); o download tinha sido interrompido aos 22 de 50,6 MB ao desligar o emulador, e terminou na abertura seguinte |
| PUAE | rodou (Zyconix) |
| Flycast | baixou e carregou; caiu em 3 de 3 (Chu-Chu Rocket!) |

- **A queda do Flycast não vem do download.** Com a 1.17.55, que traz o mesmo núcleo embutido, caiu no mesmo ponto: `memmove_generic` da libc x86
  do sistema (`0x5656b`), `SEGV_ACCERR`. Foi 1 queda; nas outras 2 aberturas o núcleo não chegou a carregar no tempo medido, e elas não contam.
  Hipótese, não provada: o Flycast protege páginas de memória e trata a falha no próprio handler de sinal, o que não funciona quando a escrita parte
  do código x86 do tradutor. Dreamcast em ARM só se confirma em aparelho real.
- ROM copiada por `adb` como root precisa de `restorecon`, senão o app acusa arquivo ausente.

---

## Sintoma

Dois clientes relataram falha ao instalar o APK distribuído para TV (`retro-game-system-armv7.apk`, código `2835763` do Downloader e URL direta):

1. **Chamado #344 (2026-11-08, Fire TV Stick Lite):** baixou pelo Downloader (`2835763`); ao instalar, a tela do sistema exibiu `"O aplicativo não foi instalado."`. Persistiu mesmo após limpar cache/dados do Downloader e conferir instalação anterior.
2. **Chamado #397 (2026-11-17, Amazon Fire TV Stick + Smart TV TCL Android):**
   - **Fire TV Stick** (com **1,8 GB livres** em Configurações > Meu Fire TV > Sobre > Armazenamento e permissão de apps desconhecidos ativada para o Downloader): baixou `retro-game-system-armv7.apk` (`158,5 MB`, provavelmente `1.17.35`), abriu o instalador (`CANCELAR` / `INSTALAR`), a barra azul foi até o fim e exibiu apenas tela branca com `"CONCLUÍDO"` (sem botão `"ABRIR"` e sem mensagem de erro visível); o app não aparece em *Gerenciar aplicativos instalados*. O mesmo arquivo instalou normalmente no celular Android do cliente.
   - **Smart TV TCL Android:** instalou o Downloader, baixou via código `2835763` (`armv7`), depois testou `retro-game-system-arm64.apk` e também o link direto `armv7` pelo navegador da TV — em todas as tentativas exibiu `"O app não foi instalado."` (`"Retro Game System"`, `"CONCLUÍDO"`).

---

## Evidência

### Conversas (`Wpp_proccess`, UTC)

- **#344 (`159056077574279@lid`, Fire TV Stick Lite):**
  - `[172688]` 2026-11-08 15:46 customer: *"Ele pega no fire tv stick lait"*
  - `[172748]` 16:14 customer: print *"Retro Game System — O aplicativo não foi instalado."* (após código `2835763` no Downloader)
  - `[172772]` 16:31 customer: *"E o com o código ele não estala"*
  - `[172774]` 16:33 customer: *"Ele baixa mais na hora de instalar não instalar"*
  - `[172796]` 16:37, `[172824]` 16:45 customer: novos prints de *"O aplicativo não foi instalado."* após verificar apps instalados e limpar cache/dados do Downloader (`[172829]`, `[172831]` *"Mais não instalar"*).
- **#397 (`50380083839110@lid`, Fire TV Stick + TCL Android TV):**
  - `[186331]` 2026-11-17 14:39 customer: print de *Gerenciar aplicativos instalados* sem o Retro Game System.
  - `[186350]` 14:52 customer: *"Depois que cliquei em instalar, a barrinha dele vai até o final e depois mostra essa tela de concluído, mas não mostra tecla abrir"* (print `[186347]`: tela branca com `"Retro Game System"` e `"CONCLUÍDO"`).
  - `[186527]` 17:34 customer (na **TCL Android**): print *"O app não foi instalado."* (`"Retro Game System"`, `"CONCLUÍDO"`) com código `2835763`.
  - `[186535]` 17:54 customer (na **TCL Android**, após testar `retro-game-system-arm64.apk`): *"Dá a mesma msg que deu com o codigo"*.
  - `[186537]` 17:55 customer (na **TCL Android**, link direto `armv7` no navegador): *"App não foi instalado"*.
  - `[186658]` 18:38 customer (Fire Stick): print do Downloader/Files mostrando `/sdcard/Download/Downloader/retro-game-system-armv7.apk`, `17 de nov. de 2026 15:12, 158,5 MB`.
  - `[186667]` 18:39 customer: tela do instalador com `"Retro Game System"`, `"CANCELAR"`, `"INSTALAR"`.
  - `[186682]` 18:41 customer: *"A linha azul de instalando chega ao final e fica apenas a tecla concluído"* (print `[186684]` tela branca com `"CONCLUÍDO"`).
  - `[186767]` 19:11 customer: *"Tenho 1,8 gb livre"* (e `[186547]` *"O downloader está ativo sim"*).
  - `[186651]` 18:36 customer: *"Sim eu até já instalei no celular"* (confirma que o app instala no celular).

### Inspeção do APK publicado e do código-fonte

Conferido localmente em `dist/retro-game-system-armv7.apk` (`1.17.36`, `versionCode 267`, `163.525.849` bytes — o de `1.17.35` no print `[186658]` tinha `158,5 MB`):

- **Splits ABI e assinatura:** `aapt2 dump badging` confirma `native-code: 'armeabi-v7a'`, `package: name='app.retrogamesystem'`, `minSdkVersion:'21'`, `targetSdkVersion:'35'`, `uses-feature` todos `required="false"` (apenas OpenGL ES 2.0). `apksigner verify --verbose` verifica OK em v1, v2 e v3 (assinado com `debug.keystore` conforme `lemuroid-app/build.gradle.kts`). Logo, a regressão anterior de APK universal/debug descrita em `docs/bugs/no-ar/apk-nao-instala-smarttv-tcl-splits-abi/apk-nao-instala-smarttv-tcl-splits-abi.md` continua corrigida no build.
- **Crescimento expressivo do footprint do APK `armv7` desde jul/2026 (`90,3 MB` APK / `~176 MB` `.so` → `158,5–163,5 MB` APK / `350,62 MiB` `.so`):**
  - `lib/armeabi-v7a/` soma **350,62 MiB** descomprimidos (com `android:extractNativeLibs="true"` em `lemuroid-app/src/main/AndroidManifest.xml`), puxado sobretudo por **`libmamearcade_libretro_android.so`** (**177.130.180 bytes = 168,92 MiB descomprimidos / 54,87 MiB comprimidos**). Embora o commit `b631880` (2026-10-16) descreva o MAME 0.289 como *on-demand*, a variante `freeBundle` (`bundleImplementation(project(":bundled-cores"))`) e a task `materializeNativeLibs` em `lemuroid-cores/bundled-cores/build.gradle.kts` empacotam todos os `lemuroid_core_*` dentro do APK.
  - `assets/` soma **97,43 MiB** descomprimidos (`23,01 MiB` comprimidos): `retrograde-prebuilt.db` (`45,25 MiB`), `catalog_manifest.txt` (`9,55 MiB`) e **4 backups não rastreados** (`catalog_manifest.txt.bak_20261004_*` e `20261014_*`) presentes em `lemuroid-app/src/main/assets/` somando **31,7 MB** descomprimidos.
  - Stubs de symlink em `lib/armeabi-v7a/`: `libcitra_libretro_android.so` (92 B) e `libcitra_legacy_libretro_android.so` (106 B) estão presentes como texto de symlink dentro do APK `armv7` (3DS é `arm64-v8a` apenas).
- **Telemetria (`errors`):** últimas entradas em `Amazon AFTKRT` chegaram até `1.17.25` (2026-11-04) e em `TCL Smart TV Pro` (`armeabi-v7a`) até `1.17.28` (2026-11-11); ainda não há registros de `1.17.34`–`1.17.36` nesses dispositivos.

### Evidência anexada em 2026-12-08 — chamado #553 (TV Box MXQ PRO, 8 GB)

Triagem `triagem-chamados` do chamado #553, sessão `162810147401924@lid` (horários UTC). Mesmo aparelho-alvo
(TV Box Android de 8 GB, APK `armv7` pelo código `2835763` do Downloader, baixado em 2026-12-08). Versão do APK
não determinada: é a publicada em 2026-12-08, porque não existe print do arquivo.

- `[227168]` 00:40: o agente manda o `retro-game-system-armv7.apk` e o código `2835763`.
- `[227301]` 02:00 customer: *"O app quando ta perto de instalar a tela escurece e sair"*; `[227303]` *"Não aparece nada só sair"*.
- `[227306]` 02:06 customer: *"O tv box tem 8g e já usei 7.6"* (≈0,4 GB livres).
- `[227309]` 02:19: *"Já abriu a tela de instala mais ai a tela fica preta e sair"*; `[227312]` 02:21, depois de liberar espaço: *"De novo liberei mais ainda cai"*.
- `[227314]` 02:22: *"Dessa vez até a TV box desligou"*.
- `[227346]` 02:56: print da TV com o modelo **MXQ PRO** visível, tela do Android *"Instalando..."* com barra de progresso; `[227348]` *"Ela fica assim e depois escurece a tela"* (depois de formatar a TV Box, `[227328]`).
- `[227355]` 03:00: *"não está aparecendo mais a memória da TV ta diminuindo como se estivesse baixado"*.

O que este caso acrescenta às hipóteses: a TV Box tem 8 GB como a TCL da hipótese 1 e o problema seguiu depois de
liberar espaço e até de formatar. A tela some sem mensagem e uma vez a TV Box desligou, o que não é a tela
*"O app não foi instalado"* dos casos #344/#397. Não foi medido quanto espaço ficou livre depois da formatação, nem há `logcat`;
a hipótese 1 continua sem prova.

### Evidência anexada em 2026-12-09 — chamado #559 (Fire TV, APK anterior ao fix)

Problema: #5

Triagem `triagem-chamados` do chamado #559, sessão `132418455531658@lid` (horários UTC; registro em
`retrobatnew/source/docs/triagem/registros/2026-12-09_1358_triagem-chamados_chamados-lote-a-547-562.md`).

- `[229024]` 12:38: o agente manda `retro-game-system-armv7.apk`; `[229049]` 12:48 customer: *"Fiz pelo downloader. Tá terminando de baixar o arquivo"*.
- `[229052]` 12:52 customer, foto de uma TV AOC: *"Quando tá quase finalizando a instalação, aparece essa mensagem"*, *"O aplicativo não foi instalado"*.
- `[229055]` 12:54: print do armazenamento, *"1,4 GB de 5,35 GB disponíveis"* (interno de 5,35 GB, sem USB).

**Versão do cliente: anterior ao fix.** O APK publicado em `https://versions.digitalstoregames.com/RetroGameSystem/retro-game-system-armv7.apk`
tem hoje `Content-Length: 103799635` (o build enxuto de `103,80 MB` da Validação) e `Last-Modified: Wed, 09 Dec 2026 16:33:29 GMT`
(conferido com `curl -sI` às 17:05 UTC). O download do cliente foi às 12:48 UTC, então ele recebeu o APK antigo de ~163 MB.
Com 1,4 GB livres está perto do limite de `~1,21 GB` medido na prova A/B para o APK antigo (Downloader + `mMemLowThreshold`).
É evidência de cliente desatualizado e o doc fica em `testado/`. É também o candidato natural à verificação pós-publicação
pendente: o mesmo cliente (Fire TV, 1,4 GB livres) pode tentar de novo pelo código `2835763` com o APK novo.

---

## Causa-raiz

**Regressão de footprint no APK (`freeBundle`) introduzida em out/2026**, dobrando o espaço em `/data` e o tempo/I/O de instalação em dispositivos 32-bit de 8 GB ROM / 1 GB RAM (Fire TV Stick, Smart TV TCL Android e TV Box MXQ PRO — que antes funcionavam sem problemas até a `1.17.25`/`1.17.26`):

1. **`libmamearcade_libretro_android.so` (MAME 0.289) empacotado por engano no `freeBundle` (`b631880` / `lemuroid-cores@2d21ba7`, 2026-10-16):**
   - O backlog (`docs/backlog/2026-10-16-inclusao-core-mamearcade-0289-on-demand.md`) definia o MAME 0.289 (`VERY_HEAVY`) como estritamente *on-demand*, mas o binário entrou em `bundled-cores` e passou a ser empacotado em todo APK de release.
   - Sozinho, ele tem **168,92 MiB (177,1 MB) descomprimidos / 54,87 MiB comprimidos** em `armeabi-v7a` (**48,2%** de todas as 55 `.so` juntas, dobrando `lib/` de `181,7 MiB` → `350,62 MiB`) e **245,04 MiB descomprimidos / 58,28 MiB comprimidos** em `arm64-v8a`.
2. **4 backups lixo vazados para `assets/` (`2026-10-04` e `2026-10-14`):**
   - `lemuroid-app/src/main/assets/catalog_manifest.txt.bak_*` somavam **30,22 MiB descomprimidos (`4,78 MiB` comprimidos)** dentro de todo APK. Como `.gitignore` ignora `catalog_manifest*.bak_*`, eles ficavam invisíveis no `git status` enquanto o AGP (`mergeAssets`) empacotava todos.
3. **Causa secundária que impedia remover o MAME 0.289 do bundle (`CoreDownloader.kt`):**
   - `CoreDownloader.CORES_BASE_URL` apontava para `https://raw.githubusercontent.com/luistiagos/libretrocores/`, que para arquivos em Git LFS (`*mamearcade_libretro_android.so` em `lemuroid-cores/.gitattributes`) devolve apenas o ponteiro LFS de 134 bytes em vez do binário ELF. Além disso, o download gravava direto em `destFile` (sem `.part` atômico), o que deixaria um ELF truncado passar pelo `isElfCompatible` em caso de interrupção.

### Prova empírica A/B (`lemu_tv_api25`, Android 7.1 TV, API 25, 32-bit, 1 GB RAM, 8 GB `/data`)

Comparação direta do APK `1.17.41` publicado (`dist/retro-game-system-armv7.apk`, repacotado para `x86` mantendo os mesmos 55 `.so`, manifesto, DEX e assinatura v1+v2+v3) contra a versão sem `libmamearcade`, sem os 4 `.bak_*` e sem os 2 stubs `libcitra*.so`:

- **APK atual (`163,6 MB` / `167,7 MB` repacotado):** ocupa **`550,3 MB` (`524,8 MiB`)** em `/data` após instalado + `163,6 MB` do APK no Downloader = **`713,9 MB`** de pico em `/data`; somando o `mMemLowThreshold = 500 MB` do `DeviceStorageMonitor`, exige **`~1,21 GB` livres** para instalação limpa. Levou **60,2 s** no emulador x86.
- **APK enxuto (`103,3 MB`):** ocupa **`308,9 MB` (`294,6 MiB`)** em `/data` (**-241,4 MB / -44%**) + `103,3 MB` no Downloader = **`412,2 MB`** (**-301,7 MB no pico**). Levou **34,3 s** (**-43%**).
- **Teste A/B com `~1,05 GB` livres em `/data` (via `pm install -r` com o APK dentro de `/data`, simulando Downloader):**
  - APK atual: **`Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE]`**.
  - APK enxuto (mesmo espaço livre): **`Success`** (sobraram `657 MB` livres em `/data`).

---

## Hipóteses descartadas

- **Assinatura (`debug.keystore`) e `enableV3Signing = true`:** ativos desde mai–jun/2026 (`c433e49`, `f7ac9b6`), certificado válido até 2045; já presentes quando MXQ 4K e Fire TV Stick funcionavam. Verificados OK (`apksigner verify v1+v2+v3`) e instalados sem erro no Android 7.1 TV.
- **`targetSdkVersion = 35` / `minSdkVersion = 21` / DEX:** ativos desde mar–abr/2026 (`1071b08`, `25a4b58`); `classes*.dex` são `dex 035`.
- **`AndroidManifest.xml` (`PROPERTY_SPECIAL_USE_FGS_SUBTYPE`, `grammaticalGender`, permissões):** `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` entrou em 03/09 (`36aa389`, antes da `1.17.25` funcional no Fire TV); `grammaticalGender` (`325bab6`, 10/11) entrou depois do chamado `#344` (08/11). Manifesto validado sem erro de parse no Android 7.1 TV.
- **Stubs `libcitra*.so` (92–106 B) em `armeabi-v7a`:** `libcitra_legacy` entrou em 17/11 (depois do `#344`); ambos instalaram sem erro no `NativeLibraryHelper` do Android 7.1 TV (API 25) e do Android 12 (API 31). Ainda assim foram removidos do split `armeabi-v7a` na correção.

---

## Correção

1. **Remoção dos 4 backups em `lemuroid-app/src/main/assets/`** (`catalog_manifest.txt.bak_*`, `-30,22 MiB`) e inclusão de `androidResources { ignoreAssetsPattern = "...:!*bak:!*bak_*" }` em `lemuroid-app/build.gradle.kts` para impedir que backups ignorados no `.gitignore` voltem a entrar no APK.
2. **Exclusão de `libmamearcade_libretro_android.so` do empacotamento padrão** (ambas ABIs) e dos stubs `armeabi-v7a/libcitra*_libretro_android.so` em `lemuroid-app/build.gradle.kts` (`packagingOptions.jniLibs.excludes`).
3. **Correção do download sob demanda de cores em Git LFS (`retrograde-app-shared/.../CoreDownloader.kt`):**
   - `CORES_BASE_URL` alterado de `https://raw.githubusercontent.com/luistiagos/libretrocores/` para `https://github.com/luistiagos/libretrocores/raw/` (redireciona `302` arquivos LFS como `mamearcade` para `media.githubusercontent.com` — confirmado `200 OK` com `177.130.180` B em `armeabi-v7a` e `256.938.184` B com `206 Partial Content` em `arm64-v8a` — e arquivos comuns como `snes9x` para `raw.githubusercontent.com`).
   - Download via arquivo temporário `.part` com validação de tamanho mínimo + ELF antes do rename atômico para `destFile`, evitando que um download interrompido de 177–257 MB deixe um `.so` truncado passar como válido.
4. **Teste unitário** em `lemuroid-app/src/test/java/com/swordfish/lemuroid/app/shared/game/CoreDownloaderUrlTest.kt`.

---

## Validação

- **Build de release (`./gradlew :lemuroid-app:assembleFreeBundleRelease`):**
  - `lemuroid-app-free-bundle-armeabi-v7a-release.apk`: **`103,80 MB` (`98,99 MiB`)** (antes `163,57 MB`, **-59,77 MB**); `lib/` = **`181,69 MiB`** (`52` `.so`, antes `350,62 MiB`); `assets/` sem `.bak_*`; sem `libmamearcade` nem stubs `libcitra*`; `apksigner verify` v1+v2+v3 OK.
  - `lemuroid-app-free-bundle-arm64-v8a-release.apk`: **`137,03 MB` (`130,68 MiB`)** (antes `200,38 MB`, **-63,35 MB**); `lib/` = **`341,16 MiB`** (`55` `.so`, antes `586,20 MiB`); `apksigner verify` v1+v2+v3 OK.
- **Testes de unidade (`:lemuroid-app:testFreeBundleDebugUnitTest`):** `162` testes, `0` falhas, `0` erros, `1` pulado (incluindo `CoreDownloaderUrlTest`).
- **Estilo (`ktlint`):** `:lemuroid-app:ktlintKotlinScriptCheck`, `:lemuroid-app:ktlintTestSourceSetCheck` e `CoreDownloader.kt` sem apontamentos novos.
- **Teste E2E em emulador de TV Box (`lemu_tv_api25`, Android 7.1 TV, API 25, 32-bit `x86`, 1 GB RAM, 8 GB `/data`):**
  - Build release real com `-PdevAbi=x86` (`lemuroid-app-free-bundle-x86-release.apk`: `108,90 MB`, `forbidden entries: []`).
  - Com **`~1,05 GB` livres** em `/data` (mesmo cenário em que o APK `1.17.41` publicado falhou com `INSTALL_FAILED_INSUFFICIENT_STORAGE`), `pm install -r` concluiu com **`Success` em `16,3 s`**, restando `615 MB` livres em `/data`.
  - Abertura da UI de TV (`MainTVActivity`) em 1 GB RAM: processo vivo (`TOTAL PSS ~143 MB`), permissão aceita via D-Pad, sistemas carregados na tela inicial sem crash/ANR.
- **Teste E2E em aparelho real (`moto g86 5G`, `ZY32LMNN9B`, Android 17 / SDK 37, `arm64-v8a`, 2026-12-09):**
  - Instalação da build release `lemuroid-app-free-bundle-arm64-v8a-release.apk` (`137,03 MB`) via `adb install -r -d`: **`Success` em `30,3 s`**.
  - Pegada em `/data/app`: `472 MB` totais (`342 MB` em `lib/arm64`), confirmado sem `libmamearcade_libretro_android.so` empacotado.
  - Abertura da `MainActivity` em `+460 ms` sem crashes ou erros; tela inicial e lista de sistemas carregaram normalmente.
  - **Download sob demanda do MAME 0.289:** ao abrir `'88 Games` em *MAME 0.289*, o app exibiu *"Baixando núcleo…"*, baixou o binário via GitHub LFS (`~49 s` no Wi-Fi) para `/data/data/app.retrogamesystem/files/cores/1.24.0/libmamearcade_libretro_android.so`, carregou o core com sucesso (`avc: granted { execute }` no Android 17) e rodou o jogo a **`60,00 FPS`** estáveis (`1800` frames `320x224` + áudio inicializado, vídeo verificado por captura de tela).
- **Validação pós-publicação pendente (`verificacao:`):** após publicação do novo APK, confirmar instalação via Downloader (`2835763`) em Fire TV Stick / TCL Android TV 8 GB / MXQ PRO 8 GB.

---

## Lição

1. Core muito grande (`> 100 MiB`, como MAME 0.289) nunca deve entrar no bundle padrão de `freeBundle`, especialmente no split `armeabi-v7a` voltado para TVs/TV Boxes de 8 GB e 1 GB RAM; o `BundledCoresVerifier` não substitui checar o tamanho final do APK.
2. Padrões em `.gitignore` (como `catalog_manifest*.bak_*`) escondem lixo do `git status`, mas **não** impedem o AGP de empacotá-lo em `assets/` — qualquer arquivo temporário que possa surgir em `src/main/assets/` precisa também de regra em `androidResources.ignoreAssetsPattern`.
3. `raw.githubusercontent.com` não resolve Git LFS (devolve o ponteiro de 134 bytes); URLs de download direto do GitHub que possam incluir LFS devem usar `https://github.com/<owner>/<repo>/raw/<ref>/...`.
