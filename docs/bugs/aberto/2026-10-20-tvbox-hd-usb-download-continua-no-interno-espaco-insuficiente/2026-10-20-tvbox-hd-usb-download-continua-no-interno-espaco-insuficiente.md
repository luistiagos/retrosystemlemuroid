# [BUG] Mi Box com HD USB: download de PS1 diz "Espaco insuficiente. Necessario: 355 MB, disponivel: 177 MB" mesmo com o HD escolhido no app

**Data:** 2026-10-20
**Status:** corrigido e validado (2026-12-09) — aguardando arquivamento pelo pipeline
**Severidade:** alta para TV box com pouca memoria interna — o cliente comprou para usar com HD externo, trocou de HD,
formatou em exFAT, escolheu as tres opcoes de "Diretorio" e desistiu do Android ("Ja escolhi as 3 e mudei de hd"),
migrando para o PC
**Complexidade:** media — o destino e decidido em dois lugares (`SmartStoragePicker` e o `fileUri` da linha do
catalogo), nenhum ligado ao "Diretorio"
**Branch:** version10 (reportado em version9)
**Origem:** triagem do chamado de suporte #206 (sessao `252990820729054@lid`)

## Sintoma

Xiaomi Mi Box (Google TV; tela de armazenamento com marca TCL no print 144098), app instalado pelo APK armv7.
HD externo plugado antes de abrir o app. Todo download de PlayStation falha:
"Baixar ROM. Falha no download: Espaco insuficiente no dispositivo. Necessario: 355 MB, disponivel: 177 MB."

## Evidencia

Wpp_proccess (UTC, 15/10):

- 143953 23:03 — *"Mas ta dizendo que nao tem espaco"*; 143959 — Configuracoes da Mi Box mostram o HD.
- 144024 23:16 — print do erro: Necessario 355 MB, **disponivel 177 MB** (HD WD Blue 1 TB, um volume so).
- 144032 — segundo HD (500 GB) formatado em exFAT. 144098 — o app lista "Armazenamento Principal
  /storage/emulated/0", "Armazenamento secundario 1 /storage/AE40-9992", "Armazenamento secundario 2
  /storage/9230-344C". 144103 — dentro de `/storage/9230-344C` existe `Android/` (o sistema criou a pasta de app).
- 144113 — *"Selecionou e voltou prai"* (tela com "Verificar novamente" e "Diretorio").
- 144125 23:35 — mesmo erro, **disponivel 179 MB**.
- 144131 — armazenamento da Mi Box: interno 5,4 GB, "HD Games" 499 GB, "disk" 367 MB.
- 144138 — *"no HD de 1 tera que nao ta particionado deu o mesmo erro"*; 144163/144165 — *"Ja escolhi as 3 e mudei
  de hd"*.

O "disponivel" ficou em ~177-179 MB com dois HDs diferentes e com as tres escolhas de diretorio. Isso aponta para um
mesmo volume (provavelmente o interno), nao para o HD.

Codigo aberto:
- `RomOnDemandManager.downloadToFile` (~777): `available = destFile.parentFile?.usableSpace`; e dai que sai a
  mensagem.
- `RomOnDemandManager.resolveDestFile`: `destFile` = `Uri.parse(game.fileUri).path`; so cai em
  `DirectoriesManager.getInternalRomsDirectory()/<systemId>` quando a linha nao tem path.
- `DirectoriesManager.cachedRoms` = `by lazy { SmartStoragePicker.getBestRomsDirectory(appContext) }`; desde
  `done/2026-10-02-smartstoragepicker-pasta-roms-alterna-entre-volumes.md` a escolha e fixa entre processos.

## Causa raiz (hipoteses confirmadas no codigo)

Todas as tres hipoteses se confirmaram e ainda apareceram dois bloqueios adicionais:

1. **Escolha presa no interno (`RomsDirChoice.choose`)**: quando o primeiro start rodou sem o HD montado/gravavel
   (ex.: HD plugado depois, ou 1o HD em FS nao gravavel), `smart_storage_prefs.roms_dir` salvou `/storage/emulated/0/...`.
   Como o interno esta sempre montado (`stored.parentFile in volumes == true`), o picker nunca mais trocava para o HD
   externo — e ao trocar um HD por outro (`stored` ausente), tambem caia sempre no interno em vez de usar o outro
   volume removivel maior.
2. **Cache `by lazy` no processo (`DirectoriesManager.cachedRoms` e `LemuroidLibrary.romsUriPrefix`)**: mesmo que
   `SmartStoragePicker.invalidateCache()` fosse chamado em hot-plug ou troca de pasta, `DirectoriesManager` continuava
   devolvendo o volume antigo ate matar o processo.
3. **"Diretorio" desconectado do destino de download (`TVFolderPickerLauncher` e `StorageFrameworkPickerLauncher`)**:
   ambos gravavam apenas a preferencia de varredura (`pref_key_legacy_external_folder` / `pref_key_extenral_folder`),
   sem fixar o volume no `SmartStoragePicker` nem disparar o realinhamento do catalogo.
4. **Download preso ao `fileUri` antigo (`RomOnDemandManager.downloadRom`)**: `resolveDestFile` seguia o `fileUri` da
   linha mesmo quando ela era apenas placeholder e o volume ativo ja havia mudado (ou um HD maior acabara de ser
   montado em Android 8+, onde `ACTION_MEDIA_MOUNTED` estatico nao e entregue).

## Correcao

1. **`RomsDirChoice` + `SmartStoragePicker`**:
   - Promocao unilateral (`primary -> removivel`): se a escolha salva automaticamente for o interno (`!userPinned`) e
     existir volume removivel gravavel com mais espaco livre, promove uma unica vez para o removivel e persiste. Depois
     de ir para removivel continua travado la (sem alternancia/flapping entre volumes, preservando a invariante de 02/10).
   - Troca de HD (`stored` ausente): se outro volume removivel gravavel estiver montado com mais espaco livre que o
     interno, usa esse volume neste processo sem sobrescrever a escolha original.
   - Fixacao explicita pelo usuario (`selectVolumeForPath` / `selectVolumeForSafTreeId` + `roms_dir_user_pinned`,
     limpo em `SettingsInteractor.resetAllSettings`) e `refreshBestRomsDirectory()`.
   - Rejeita explicitamente mounts `MEDIA_MOUNTED_READ_ONLY` em `writableVolumes`.
2. **Sem cache preso no processo**:
   - `DirectoriesManager.getInternalRomsDirectory()` delega direto ao cache `@Volatile` do `SmartStoragePicker`.
   - `LemuroidLibrary.romsUriPrefix` passa a getter dinamico.
   - `ManifestQuickLoader.load()` serializado com `Mutex` para evitar corrida entre boot, `MediaMountedReceiver`,
     troca de diretorio e pos-download.
3. **Seletores "Diretorio" + hot-plug ligados ao destino de download**:
   - `TVFolderPickerLauncher` e `StorageFrameworkPickerLauncher` mapeiam a pasta/SAF escolhida para o volume gravavel
     correspondente (`SmartStoragePicker`) e disparam `LibraryIndexScheduler.triggerCatalogQuickLoadAsync()` para
     realinhar os placeholders do catalogo.
   - `TVFolderPickerStorageFragment` exibe o espaco livre junto de cada volume (ajudando a distinguir particoes
     pequenas do HD principal).
   - `MediaMountedReceiver` invalida o cache do `SmartStoragePicker` e agenda o realinhamento do catalogo junto do scan.
   - `SettingsScreen` (`SmartStorageInfoItem`) mostra o espaco livre do volume removivel efetivamente ativo.
4. **Redirecionamento imediato no download + diagnostico claro (`RomOnDemandManager`)**:
   - Antes de baixar, reavalia `SmartStoragePicker.refreshBestRomsDirectory(context)` e redireciona placeholders
     gerenciados (`RomsDirChoice.resolveManagedDownloadTarget`) para `<activeRomsDir>/<systemId>/<fileName>`,
     atualizando `games.fileUri` apos o download (tratando colisao se o realinhamento em background ja atualizou).
   - Valida `parentDir.mkdirs()` e inclui o caminho do volume medido (`RomsDirChoice.displayVolumeLabel`) na mensagem
     de `InsufficientSpaceException` (ex.: `Espaco insuficiente em /storage/emulated/0. Necessario: 366 MB, disponivel: 269 MB.`).

## Validacao

- **Testes unitarios** (`./gradlew :lemuroid-app:testFreeBundleDebugUnitTest`): 168 testes, 0 falhas (`RomsDirChoiceTest`
  15/15 incluindo 9 novos cobrindo promocao unilateral, bloqueio por `userPinned`, troca de HD, mapeamento de path/SAF,
  redirecionamento de placeholder e rotulo de volume; `RomsRootRealignerTest` 7/7).
- **`ktlint`**: `:lemuroid-app:ktlintMainSourceSetCheck` verde; em `retrograde-app-shared` e `lemuroid-app` test,
  zero violacoes em todos os arquivos tocados.
- **AVD `lemu_api25_2gb` (`x86_64`) com SD virtual de 1 GB (`mksdcard -l LEMUSD 1024M`)**:
  1. Primeiro boot **sem** o SD montado (interno preenchido ate ~211 MB livres): `SmartStoragePicker` gravou
     `/storage/emulated/0/Android/data/app.retrogamesystem.debug/files/roms` e `ManifestQuickLoader` reescreveu as
     90.111 URIs para o interno.
  2. Montagem do SD (`sm mount public:253,64`, 1019 MB livres) em execucao: promocao imediata para
     `/storage/0000-0000/Android/data/app.retrogamesystem.debug/files/roms`, realinhamento de todas as 90.111 linhas
     sem duplicatas (`90111|90111`) e FTS desfragmentado.
  3. Download real de PSX maior que o interno livre (*Castlevania: Symphony of the Night*, 366 MB vs 211 MB livres no
     interno): `downloadToFile HTTP 200 contentLength=384249945` gravando diretamente em
     `/storage/0000-0000/Android/data/app.retrogamesystem.debug/files/roms/psx/Castlevania - Symphony of the Night (Europe).chd.download`
     (pasta `psx/` no interno intacta/inexistente).
  4. Controle positivo (SD desmontado, interno com ~269 MB livres, catalogo ainda apontando para `0000-0000`):
     `RomOnDemandManager` redirecionou para o interno, falhou rapido com
     `InsufficientSpaceException: Espaco insuficiente em /storage/emulated/0. Necessario: 366 MB, disponivel: 269 MB.`
     e preservou `0000-0000` em `smart_storage_prefs.xml`.
  5. Controle oposto (`pm clear`, apenas interno com 6,2 GB livres): escolheu e salvou `/storage/emulated/0/.../roms`.
- **E2E em Android TV — AVD `lemu_tv_api25` (`x86`, Leanback UI) com SD virtual de 1 GB (`public:253,48` / `0000-0000`)**:
  1. **Primeiro boot sem mídia externa** (`E2E-TV-1`): `SmartStoragePicker` salvou `/storage/emulated/0/.../roms` e
     `ManifestQuickLoader` reescreveu as 90.111 URIs para o interno.
  2. **Controle positivo no diálogo da TV** (`E2E-TV-2`, interno reduzido a ~195 MB livres, sem SD): tentativa de baixar
     *Castlevania: Symphony of the Night* (PSX, 366 MB) abriu o `TVRomDownloadDialog` com
     `Download failed: Espaço insuficiente em /storage/emulated/0. Necessário: 366 MB, disponível: 195 MB.`.
  3. **Montagem da mídia externa + download PSX > interno + download 100% completo** (`E2E-TV-3`): com o interno em
     **177 MB livres** e SD montado em `/storage/0000-0000` (911 MB livres), o picker promoveu para `0000-0000`,
     realinhou todas as 90.111 linhas (`90111|90111`, zero duplicatas), o download de *Castlevania: Symphony of the
     Night* (366 MB) avançou em `/storage/0000-0000/.../roms/psx/` (atingindo 185 MB sem tocar o interno), e o download
     completo de *Super Mario World 7* gravou 256 KB finais em `/storage/0000-0000/.../roms/gb/`, registrou em
     `downloaded_roms` e manteve `games.fileUri` em `0000-0000`.
  4. **Menu "Diretório" na TV (`TVFolderPickerStorageFragment` + `TVFolderPickerLauncher`)** (`E2E-TV-4`): a tela
     exibiu `Primary storage (167 MB)` (`/storage/emulated/0`) e `Secondary storage 1 (834 MB)` (`/storage/0000-0000`).
     Selecionar `Primary storage` gravou `roms_dir_user_pinned=true`, manteve o pin mesmo após reiniciar o app com o SD
     maior montado e realinhou apenas os 90.110 placeholders para o interno preservando a 1 ROM já baixada em
     `0000-0000`; selecionar `Secondary storage 1` em seguida fixou `/storage/0000-0000/.../roms` (`834 MB free`).
  5. **Controle oposto na TV** (`E2E-TV-6`, SD desmontado, interno com 6,9 GB livres): escolheu e salvou
     `/storage/emulated/0/.../roms`.

## Licao

O "disponivel" da mensagem e a pista mais barata: quando ele nao muda trocando de HD, o app nao esta olhando o HD.
A mensagem deveria dizer o caminho do volume que mediu.

Ver tambem (lado do agente): `digitalstoregamesproject/docs/modules/chatbot-whatsapp/areas/prompt-kb/bugs/2026-10-20-agente-afirma-windows-7-8-suportado-e-diagnostica-tls-errado.md`
(secao Escopo, o "Diretorio" repetido seis vezes).
