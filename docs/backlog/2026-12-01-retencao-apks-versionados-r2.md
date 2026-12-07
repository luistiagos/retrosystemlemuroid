# Publicação apaga do R2 os APKs versionados antigos (mantém a atual e a anterior)

Origem: pergunta do dono em 2026-12-01 ("por que temos tantas versões no R2?"). Pedido: aplicar a retenção recomendada
e, com tudo pronto, apagar a versão antiga. É o item 4 (opcional) de
`2026-11-20-publicacao-sobrescreve-apk-antes-do-anuncio`, que ficou fora daquela correção.

## Análise

Símbolos abertos:

- `build-and-upload.ps1`, passo 3: `copyto` para `retro-game-system-<abi>-<versionCode>.apk`, objeto novo a cada
  publicação. Nada apaga os anteriores (é a causa do acúmulo, desde `8787f69`).
- `build-and-upload.ps1`, passo 5: roda depois do anúncio verificado. Em erro, o `catch` grava `$fixedLinksError`, o
  resumo e o lembrete de commit rodam e o script sai 1. `$rclone`, `$dest`, `$s3Flags` e `$cfg` só existem dentro do
  `if (-not $SkipR2)`.
- `build-and-upload.ps1::$announcedVersion`: anúncio do **canal** lido no começo, antes do bump
  (`publish-guard.ps1::Get-AnnouncedVersion`; `$null` só em 404, qualquer outra falha lança). Na republicação
  (`-SkipBuild` do mesmo binário) ele é igual ao `$VERSION_CODE`.
- `build-and-upload.ps1::Invoke-R2Rclone`: chaves no ambiente, `try/finally` sem `catch`. Exit code diferente de 0 não
  lança: quem chama confere `$LASTEXITCODE`.
- `publish-guard.ps1::ConvertFrom-AnnouncementJson`: lança com conteúdo vazio, JSON inválido ou sem `versionCode`
  inteiro. Não olha as URLs.
- `AppUpdateManager.kt::fetchVersionInfo`: lê `apkUrls[abi]`/`apkUrl` do `version.json` a cada checagem. As prefs só
  guardam a hora da checagem e a versão recusada, nunca a URL. Só um app com o diálogo aberto ou no meio do download
  ainda usa a URL anterior.
- `tests/fake-rclone.ps1`: já emula `deletefile`; não emula `cat`.

Comandos e resultados (2026-12-01, só leitura, rclone v1.75.0):

- `rclone lsl :s3:<bucket>/RetroGameSystem`: 11 objetos, 1.455.836.087 B. Versionados: 270, 271 e 272 (dois APKs cada).
  Um único anúncio, `version.json`, que aponta para a 272. O par 270 soma 363.962.291 B.
- `rclone cat` de um objeto **inexistente**: **rc=0 e saída vazia**. O exit code não prova a leitura.
- `rclone lsjson` de uma pasta inexistente: rc=0 e lista vazia. Lista vazia também não prova nada.
- A árvore do HuggingFace (`luisluis123/versions`) tem arquivos da 1.17.36 à 1.17.41 (só os nomes foram conferidos).

Hipóteses descartadas:

- **"Manter os N maiores números"**: com uma publicação interrompida (a 273 sobe e não é anunciada, depois sai a 274),
  ficariam 274 e 273, e a 272, que os clientes estavam baixando, seria apagada. A "anterior" é a que estava
  **anunciada** quando o script começou.
- **Apagar na republicação:** o anúncio lido já é o da própria versão, e não dá para saber qual era a anterior. Não
  apaga nada; a próxima publicação limpa.
- **Regra de ciclo de vida do R2 (por idade):** apagaria a versão no ar se ficássemos muito tempo sem publicar.
- **Ler os anúncios pela URL pública:** passa pelo cache de borda. A leitura é pela API S3 (`rclone cat`).
- **Só o APK fixo, um por ABI:** traz de volta o bug de 2026-11-20.

## Regra

Um objeto só é apagado se **tudo** isto valer:

1. O nome casa exatamente `retro-game-system-(arm64|armv7)-<número>.apk`. Links fixos, `.sha256`, `version*.json` e
   qualquer outro nome nunca são candidatos.
2. O número é **menor** que o `versionCode` anunciado antes desta publicação. Ficam a atual, a anterior e tudo entre
   elas ou acima. O resto de uma publicação interrompida sai na publicação seguinte.
3. Nenhum `version*.json` da pasta cita o nome (todos os canais usam a mesma pasta). Se algum não puder ser lido, vier
   vazio, for inválido ou não tiver URL de APK, **nada** é apagado. O mesmo vale se o anúncio deste canal não estiver
   na listagem.

A limpeza só roda depois do passo 5 sem erro. Falha nela é só AVISO e não muda o exit code. Limite conhecido: em outro
canal, só a versão anunciada fica protegida, não a anterior a ela (hoje só existe o canal `default`).

## O que fazer

1. `publish-guard.ps1`: função pura `Get-ApkRetentionPlan`, que devolve os nomes a apagar ou lança.
   Prova: casos novos em `tests/test-publish-guard.ps1 -Offline`.
2. `build-and-upload.ps1`: bloco LIMPEZA depois do passo 5 (`lsjson`, `cat` de cada `version*.json`, plano,
   `deletefile` por nome exato e nova listagem para conferir). Atualizar o cabeçalho do script.
3. `tests/fake-rclone.ps1`: emular `cat`, com rc=0 e saída vazia para objeto inexistente, como o rclone real.
4. `tests/test-publicacao-anuncio.ps1`: cenários de limpeza normal, anúncio de outro canal inválido, falha ao ler um
   anúncio e falha ao apagar. No `falha-link-fixo`, nada pode ser apagado.
   Prova: o harness inteiro passa, e a limpeza normal falha com o script anterior.
5. Com tudo verde, apagar do R2 os pares **270 e 271**. Pela regra, só a 270 sairia; em 2026-12-01 o dono pediu para
   deixar agora só a versão mais recente. Foi uma limpeza pontual, e a regra do script não mudou. Conferir a listagem
   antes e depois, e as URLs da 272 e dos links fixos.

## Feito em 2026-12-01

- Itens 1 a 4 implementados. **Sem commit**: o dono não pediu.
- `powershell -NoProfile -File tests/test-publish-guard.ps1`: 69/69 (com rede). No HEAD o teste já falhava em "trava
  NoBump/SkipBuild antes do passo 1": procurava `PASSO 1/4`, e a TASK-0014 tinha mudado para `1/5`. Corrigido aqui, porque
  ele para na primeira falha e os casos novos não rodavam.
- `powershell -NoProfile -File tests/test-publicacao-anuncio.ps1` (APKs debug 272): 9/9. Com o `build-and-upload.ps1` do
  HEAD, o cenário `limpeza` falha (nenhum `deletefile`). Só Windows PowerShell 5.1; não há `pwsh` nesta máquina.
- R2: antes de apagar, os quatro APKs que ficam foram baixados pela URL pública e o SHA-256 bateu com o anúncio. Depois
  saíram 4 objetos (`arm64`/`armv7` da 270 e da 271), por `rclone deletefile`. A pasta foi de 11 para 7 objetos e de
  1.455.836.087 B para 727.916.750 B. `version.json`, os dois APKs da 272 e os links fixos respondem 200; os quatro
  apagados, 404. Só a pasta `RetroGameSystem/` foi tocada.

## Falta

- Publicação real: o bloco LIMPEZA só rodou contra o bucket falso. Na próxima (273), a 272 é a anterior e não há nada
  abaixo dela, então a saída esperada é "Nada a apagar". A primeira limpeza real é a da publicação seguinte, que apaga
  a 272.
