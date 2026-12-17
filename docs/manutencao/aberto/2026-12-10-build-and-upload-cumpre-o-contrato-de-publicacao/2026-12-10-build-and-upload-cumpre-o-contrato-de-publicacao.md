---
fecha_por: dono
---

# [MANUTENCAO] O `build-and-upload.ps1` cumpre o contrato de publicacao (tag, gerador, verificacao)

**Data:** 2026-12-10
**Branch:** version10
**Origem:** contrato de publicacao (EARS-17, decisao D6 do dono) da change
`docs/modules/chatbot-whatsapp/changes/2026-12-10-problema-corrigido-pela-publicacao/` do digitalstoregamesproject
(T7). E a 3a das 6 demandas da T7. A 1a e a do pipeline-global
(`docs/backlog/pipeline-gerador-leva-demanda-sem-task-de-testado-a-no-ar-pela-tag_2026-12-10.md`, `7e9c0d7`), da
qual o passo 2 depende para a demanda sem task. So analise: a implementacao fica para uma sessao propria aqui.
**Componente:** `build-and-upload.ps1` (bump, PASSO 4/5, lembrete do fim) e `publish-guard.ps1`
(`Get-PublishCommitReminder`).

## Por que

Decisao do dono (D6), em 2026-12-10: "Em qualquer lugar posso publicar por fora da skill de pipeline, a publicacao
por ela e uma via, nao a unica via". Desde 2026-11-20 o motor nao publica aqui (`"publicacao": null` no
`.pipeline/projeto.json`); o dono publica pelo `build-and-upload.ps1`. Medido em 2026-12-10:

- `git tag -l "publicado/*"` -> 5 tags (`1.17.35` a `1.17.44`, com buracos), todas **leves** (`git for-each-ref`
  mostra `objecttype` `commit`), postas a mao pelo dono depois do lembrete. A ultima, `publicado/1.17.44`, esta em
  `a4ff1da` ("chore(versao): publicado/1.17.44", so `lemuroid-app/build.gradle.kts`).
- Publicacao sem o dono seguir o lembrete fica sem tag, e o gerador do motor nao leva a demanda a `no-ar/`. A #5
  dos problemas conhecidos do DSG esta em `testado/`, corrigida fora do motor e sem task: mesmo com a tag, ela so
  anda com a demanda do pipeline-global.

## O contrato (EARS-17)

QUANDO o `build-and-upload.ps1` termina uma publicacao com sucesso, ele DEVE, nesta ordem:

1. por a tag anotada `publicado/<versionName>` no commit publicado e envia-la ao remoto. Tag que ja existe no
   mesmo commit (inclusive as leves de hoje): segue. Tag que existe noutro commit: aviso, e os passos 2 e 3 nao
   rodam (nunca se move tag publicada);
2. rodar `python "$HOME\.claude\skills\pipeline-global\scripts\pipeline.py" --projeto <raiz> gerar --finalizacao`
   (a junction que o `instalar.ps1` do pipeline-global cria; ausente = aviso) e commitar so os
   caminhos que o gerador mudou (`git status --porcelain` antes e depois), nunca `git add -A`;
3. rodar `python "$HOME\.claude\skills\problemas-corrigidos\scripts\problemas_corrigidos.py" --executar
   --gatilho lemuroid`. Saida 0 = rodou; outra = aviso. Arquivo ausente: aviso "verificacao nao instalada nesta
   maquina: rode o `scripts/bootstrap-maquina.ps1` do retrobatnew", e a publicacao segue.

A falha de (2) ou (3) so gera aviso e nunca muda o codigo de saida da publicacao, que ja saiu. Publicacao que
falhou nao poe tag.

## As tres perguntas do D6, respondidas pela leitura do script (2026-12-10, `a4ff1da`)

1. **Qual e o commit publicado, e o script ja cria tag?** Nao cria tag nem commita. O bump grava `versionCode` e
   `versionName` em `lemuroid-app/build.gradle.kts` antes do build (`-SkipBuild` e `-NoBump` pulam). No fim,
   `Get-PublishCommitReminder` so imprime `git add`/`git commit`/`git tag`/`git push` para o dono rodar. O commit
   publicado e o commit que leva o bump do `build.gradle.kts` (hoje feito a mao, como o `a4ff1da`). Observacao: o
   build compila a arvore de trabalho, entao codigo nao commitado entra no APK e nao entra na tag.
2. **De onde sai a versao?** Do `versionName` (`X.Y.Z`) do `build.gradle.kts`, conferido contra o `aapt dump
   badging` dos APKs (`$VERSION_NAME`). E o mesmo nome das tags de hoje.
3. **Em que ponto a publicacao ja saiu?** No fim do PASSO 4/5: o `version.json` foi enviado e a leitura publica
   conferiu `versionCode`, `sha256` e `apkUrl(s)`. A partir dali todo usuario e avisado. A falha do PASSO 5 (links
   fixos do suporte) sai 1 com "PUBLICACAO INCOMPLETA: anuncio OK", mas a versao **esta** no ar: o contrato roda
   mesmo assim. Com `-SkipR2` nao ha anuncio, e o contrato nao roda (o lembrete de hoje ja so roda sem `-SkipR2`).

## Decisoes do dono (2026-12-10)

- **A tag vai no `HEAD`, sem o script commitar o bump.** Nem a saida (a) nem a (b) abaixo: o bump so muda as linhas
  `versionCode`/`versionName` do `build.gradle.kts`, que nao sao codigo, entao o `HEAD` contem todo commit de codigo
  que entrou no APK, e a `menor_tag_publicada` do DSG so precisa disso. Arvore suja (`git status --porcelain` com
  outro arquivo rastreado mudado) nao impede a tag: ela sai no `HEAD` e o aviso lista os arquivos (codigo sem commit
  entra no APK e nao na tag, o que so atrasa a versao de um fix, nunca a adianta). Fica mantida a decisao de
  2026-11-20 (nada de commit automatico na arvore compartilhada); o `Get-PublishCommitReminder` continua lembrando o
  commit do bump e deixa de lembrar o `git tag`. Diferenca para as 5 tags de hoje: elas estao no commit do bump
  (`a4ff1da`), as novas ficam no commit anterior a ele.
- **Os dois caminhos externos sao fixos, sem configuracao por maquina** (nem `.env`, nem `build.properties`, nem
  variavel de ambiente): `$HOME\.claude\skills\pipeline-global` (junction do `instalar.ps1` do pipeline-global) e
  `$HOME\.claude\skills\problemas-corrigidos` (junction para o DSG que o `scripts/bootstrap-maquina.ps1` do
  retrobatnew cria; demanda de la:
  `docs/manutencao/aberto/bootstrap-liga-a-verificacao-de-problemas-do-dsg-no-perfil_2026-12-10/`, `242b4742`). O
  script so confere se cada arquivo existe.

## Conflito com uma decisao anterior (resolvido pela decisao acima)

A demanda `docs/bugs/testado/2026-11-20-publicacao-manual-sem-commit-versao-duplicada/` descartou o **commit
automatico** do bump: "o dono publica da arvore principal, compartilhada com outras sessoes; commitar ali pode
levar trabalho alheio. Fica o lembrete." O passo 1 do contrato precisa de um commit com o bump para por a tag.
Duas saidas:

- **(a) O script commita so o `build.gradle.kts`, com trava.** `git commit -m "chore(versao): publicado/<v>" --
  lemuroid-app/build.gradle.kts` nao leva o stage alheio (so esse caminho). O risco que sobra e outra sessao ter
  mudanca nao commitada **no mesmo arquivo**. Trava: so commitar se `git diff -U0 -- lemuroid-app/build.gradle.kts`
  mudar apenas as linhas de `versionCode` e `versionName`; senao, nada de commit nem tag, e o lembrete de hoje
  continua dizendo o que falta. Proposta desta demanda.
- **(b) Manter o lembrete e so automatizar o resto.** Se o `build.gradle.kts` ja esta commitado e a tag nao
  existe, o script poe a tag; se nao, so o lembrete, e os passos 2 e 3 ficam para quando o dono commitar. A
  publicacao em que o dono esquecer continua sem tag.

## Perguntas para a sessao de implementacao

- **Branch e push:** a tag no `HEAD` leva esse commit ao remoto; o commit do bump continua com o dono. Hoje o
  lembrete manda `git push origin <branch> publicado/<v>`; o script envia a tag, e o lembrete fica com o branch.
- **Tag anotada x leve:** as 5 de hoje sao leves. O passo 1 aceita a leve que ja existe no mesmo commit; as novas
  saem anotadas (`git tag -a`), como as do motor.
- **`-SkipBuild` / `-NoBump` (republicar):** a versao e a do `build.gradle.kts` atual; se a tag ja existe no
  `HEAD`, segue; se existe noutro commit (republicacao de outra arvore), aviso e pula 2 e 3.
- O `Get-PublishCommitReminder` passa a cobrir so o que o script nao fez: o commit e o push do bump.

## Tasks (sugestao para o planning)

- **implementacao:** decisao pura no `publish-guard.ps1` (estado do git -> taguear o `HEAD` / seguir / avisar tag
  noutro commit, com a lista de arquivos sujos no aviso), coberta no `tests/test-publish-guard.ps1`; chamada no fim
  do `build-and-upload.ps1` depois do PASSO 4/5, mais os passos 2 e 3 com aviso em erro. Casos negativos: `-SkipR2`
  nao poe tag; tag noutro commit nao move e pula 2 e 3; o script nunca commita o `build.gradle.kts`; junction
  ausente vira aviso; falha do gerador ou da verificacao nao muda a saida.
- **prova:** a primeira publicacao real do dono: `git ls-remote --tags origin "publicado/<v>"` mostra a tag; o
  terminal mostra o resumo da verificacao do DSG; o problema #5 fica `corrigido` quando a demanda do pipeline-global
  tambem estiver no ar.

## Analise da implementacao (2026-12-16, sessao do bastao do DSG)

Leitura completa de `build-and-upload.ps1` (1005 linhas), `publish-guard.ps1`, `tests/test-publish-guard.ps1` e
`tests/test-publicacao-anuncio.ps1`, no `HEAD` `34b3272`. Referencias: `contrato_publicacao.py` do retrobatnew
(`mudancas_do_gerador`) e o `Complete-Release` do rgsswitch (`11dc7eb847`).

- **Ponto em que a versao esta no ar:** logo depois do `lsjson` que confirma o `version.json` no bucket (PASSO 4).
  Depois dele ainda ha tres `throw` (purga do cache, leitura publica do anuncio) e o passo 5. Se o gancho ficasse no
  fim, um desses `throw` deixaria a versao no ar sem tag. O gancho entra ali, antes da purga; falha nele so avisa.
- **Commit da tag:** o `HEAD` lido **antes do build** (decisao do dono: sem commitar o bump; commit de outra sessao
  durante o build nao esta no APK). O build grava `dist\retro-game-system-arm64.apk.commit` (`<commit> <sha256 do
  APK>`); com `-SkipBuild` o commit sai dali, e so se o sha bater. Sem registro (APK de antes desta mudanca ou
  trocado): aviso, sem tag e sem os passos 2 e 3. Arvore suja: a tag sai igual e o aviso lista os arquivos.
- **Copia fora do git** (o harness copia o script para `%TEMP%`): `rev-parse --show-toplevel` diferente da raiz =
  commit desconhecido, como o `Get-PublishCheckoutState` ja faz.
- **Passo 2:** porte de `mudancas_do_gerador` para PowerShell (funcao pura, testavel); commit so dos caminhos que o
  gerador mudou, demanda ja suja fica de fora. O commit de docs nao e enviado: o dono envia o ramo junto do bump.
  Sem workflow em `.github/`, push nenhum publica sozinho aqui.
- **Lembrete do fim:** deixa de pedir `git tag`; pede o commit do bump e `git push origin <ramo>`.
- **Hipotese descartada:** chamar o gancho no fim do script, junto do lembrete. Os `throw` da conferencia publica o
  pulariam com a versao ja anunciada.
- **Testes:** `tests/test-contrato-publicacao.ps1` (novo: repositorio git temporario com origin descartavel, gerador e
  verificacao falsos, variaveis `GIT_*` limpas); `tests/test-publish-guard.ps1` (lembrete, funcao pura do gerador,
  posicao do gancho no script); `tests/test-publicacao-anuncio.ps1` (o script real: `USERPROFILE` falso para os
  caminhos das skills, cenario com git que prova tag no commit do registro, ordem json < verificacao < links fixos e
  codigo de saida; `-SkipR2` nao roda o gancho).

## Implementacao (2026-12-16/17)

- `publish-guard.ps1`: `Get-PublishBuildCommit`, `Save-PublishBuildRecord`/`Read-PublishBuildRecord`,
  `Get-GeneratorChanges` (porte puro de `mudancas_do_gerador`), `Complete-PublishContract` (os tres passos, nunca
  lanca; devolve o resultado de cada passo para os testes). `Get-PublishCommitReminder` perdeu `-TagExists`: lembra
  so o commit do bump e `git push origin <ramo>`.
- `build-and-upload.ps1`: commit lido antes do `release.ps1`, com aviso dos arquivos sujos fora de `docs/`; registro
  `dist\retro-game-system-arm64.apk.commit` depois do build (lido no `-SkipBuild`); gancho logo depois do
  `version.json` confirmado no bucket, antes da purga e da conferencia publica; `$global:LASTEXITCODE = 0` depois.
- Sem desvio das decisoes do dono. Unica escolha desta sessao: o gancho fica antes do passo 5, e nao no fim (ver a
  hipotese descartada acima).

### Testes executados

- `powershell -NoProfile -File tests/test-publish-guard.ps1 -Offline` -> 79 casos ok (lembrete novo, funcao do
  gerador, posicao do gancho no script).
- `powershell -NoProfile -File tests/test-contrato-publicacao.ps1` -> 32 casos ok: tag anotada no commit de antes do
  build (nao no `HEAD`) e enviada ao origin descartavel; commit so da demanda movida e do `STATUS.md`; `src/` sujo,
  arquivo no indice e demanda suja de outra sessao intocados; tag leve no mesmo commit segue; tag noutro commit nao
  move e pula 2 e 3; commit desconhecido nao faz nada; skills ausentes, gerador e verificacao que falham e push que
  falha so avisam.
- Mutacao (copia fora da arvore, tag no `HEAD` em vez do commit do build) -> o caso "tag no commit de antes do build"
  falha, como devia.
- `powershell -NoProfile -File tests/test-publicacao-anuncio.ps1 -Cenario contrato` -> PASS: o script real, numa raiz
  git com origin descartavel e `USERPROFILE` falso, saiu 0, criou `publicado/<versionName>` no commit do registro,
  enviou ao origin, e o log mostra json < gerador < verificacao < link fixo.
- `powershell -NoProfile -File tests/test-publicacao-anuncio.ps1` (os 10 cenarios) -> 10/10 PASS (2026-12-17). Sem
  anuncio (`cache-velho`, `falha-upload-armv7`, `skip-r2`) o gancho nao roda; sem git ele so avisa do commit
  desconhecido e o codigo de saida nao muda (0 no `sucesso`, 1 no `falha-link-fixo`).

### Prova em producao (pendente)

A proxima publicacao do dono: `git ls-remote --tags origin "publicado/<v>"` mostra a tag; o terminal mostra o bloco
CONTRATO DE PUBLICACAO com o resumo do `problemas_corrigidos.py`.
