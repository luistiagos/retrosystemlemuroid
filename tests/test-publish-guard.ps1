<#
.SYNOPSIS
Testa a trava de versao e a retencao de APKs da publicacao (publish-guard.ps1).
.DESCRIPTION
Demanda 2026-11-20-publicacao-manual-sem-commit-versao-duplicada. Roda em Windows PowerShell 5.1
(o do dono) e no pwsh. Sai com codigo diferente de 0 na primeira falha.

Offline: tabela de decisao de Test-PublishVersionGate com anuncios injetados (limites == e +1 nos
tres modos), parse do version.json, mensagem de aborto, estado do checkout fora do git e a ordem
trava -> WriteAllText dentro do build-and-upload.ps1.
Online (pulado com -Offline): Get-AnnouncedVersion contra o anuncio real, um canal inexistente
(404 -> $null) e um host que nao resolve (lanca).
.EXAMPLE
powershell -NoProfile -File tests/test-publish-guard.ps1
.EXAMPLE
powershell -NoProfile -File tests/test-publish-guard.ps1 -Offline
#>
param(
    [switch]$Offline
)

$ErrorActionPreference = 'Stop'
$repoRoot = [IO.Path]::GetFullPath("$PSScriptRoot/..")
. (Join-Path $repoRoot 'publish-guard.ps1')

$script:passed = 0

function Fail([string]$Name, [string]$Detail) {
    Write-Host "FALHOU: $Name" -ForegroundColor Red
    Write-Host "  $Detail" -ForegroundColor Red
    exit 1
}

function Pass([string]$Name) {
    $script:passed++
    Write-Host "ok   $Name" -ForegroundColor Green
}

# Gate devolve $null (segue) ou texto (aborta).
function Assert-Gate([string]$Name, [bool]$ExpectAbort, [int]$TargetCode, [string]$Mode, $Announced, [string]$DistSha = $null) {
    $reason = Test-PublishVersionGate -TargetCode $TargetCode -Mode $Mode -Announced $Announced -DistSha $DistSha
    if ($ExpectAbort) {
        if ($null -eq $reason -or -not ($reason -is [string]) -or $reason.Length -eq 0) {
            Fail $Name "esperado abortar, a trava deixou seguir"
        }
    } elseif ($null -ne $reason) {
        Fail $Name "esperado seguir, a trava abortou: $reason"
    }
    Pass $Name
}

function Assert-Throws([string]$Name, [scriptblock]$Block, [string]$MessageLike = '*') {
    $threw = $false
    $msg = ''
    try { & $Block | Out-Null } catch { $threw = $true; $msg = $_.Exception.Message }
    if (-not $threw) { Fail $Name "esperado lancar, nao lancou" }
    if ($msg -notlike $MessageLike) { Fail $Name "mensagem '$msg' nao casa '$MessageLike'" }
    Pass $Name
}

function Assert-True([string]$Name, [bool]$Condition, [string]$Detail = '') {
    if (-not $Condition) { Fail $Name $Detail }
    Pass $Name
}

$sha = 'aa24ca6d0000000000000000000000000000000000000000000000000000beef'
$live = [PSCustomObject]@{ versionCode = 269; versionName = '1.17.38'; sha256 = $sha }
$liveSemSha = [PSCustomObject]@{ versionCode = 269; versionName = '1.17.38'; sha256 = '' }

Write-Host '--- Test-PublishVersionGate: canal sem anuncio ($null) ---'
foreach ($mode in 'Bump', 'NoBump', 'SkipBuild') {
    Assert-Gate "$mode sem anuncio segue" $false 1 $mode $null
}

Write-Host '--- Test-PublishVersionGate: Bump (TargetCode ja com o +1) ---'
Assert-Gate 'Bump 268 com 269 no ar aborta (a 268 duplicada)' $true 268 'Bump' $live
Assert-Gate 'Bump 269 com 269 no ar aborta (limite ==)'        $true 269 'Bump' $live
Assert-Gate 'Bump 270 com 269 no ar segue (limite +1)'         $false 270 'Bump' $live
Assert-Gate 'Bump 1 com 269 no ar aborta'                      $true 1 'Bump' $live

Write-Host '--- Test-PublishVersionGate: NoBump ---'
Assert-Gate 'NoBump 268 com 269 no ar aborta'          $true 268 'NoBump' $live
Assert-Gate 'NoBump 269 com 269 no ar aborta (limite ==: mesmo numero, bytes novos)' $true 269 'NoBump' $live
Assert-Gate 'NoBump 269 aborta mesmo com sha igual'    $true 269 'NoBump' $live $sha
Assert-Gate 'NoBump 270 com 269 no ar segue (limite +1)' $false 270 'NoBump' $live

Write-Host '--- Test-PublishVersionGate: SkipBuild ---'
Assert-Gate 'SkipBuild 268 com 269 no ar aborta'                          $true 268 'SkipBuild' $live $sha
Assert-Gate 'SkipBuild 269 com o mesmo binario segue (republicacao)'      $false 269 'SkipBuild' $live $sha
Assert-Gate 'SkipBuild 269 com o mesmo binario em maiusculas segue'       $false 269 'SkipBuild' $live $sha.ToUpperInvariant()
Assert-Gate 'SkipBuild 269 com outro binario aborta'                      $true 269 'SkipBuild' $live ('0' * 64)
Assert-Gate 'SkipBuild 269 sem APK em dist\ aborta'                       $true 269 'SkipBuild' $live $null
Assert-Gate 'SkipBuild 269 com anuncio sem sha256 aborta'                 $true 269 'SkipBuild' $liveSemSha $sha
Assert-Gate 'SkipBuild 270 com 269 no ar segue (limite +1)'               $false 270 'SkipBuild' $live $null

Write-Host '--- ConvertFrom-AnnouncementJson ---'
$parsed = ConvertFrom-AnnouncementJson -Content "{`"versionCode`": 269, `"versionName`": `"1.17.38`", `"sha256`": `"$sha`", `"size`": 1}" -Url 'u'
Assert-True 'JSON valido vira objeto com versionCode [int]' (($parsed.versionCode -is [int]) -and $parsed.versionCode -eq 269 -and $parsed.versionName -eq '1.17.38' -and $parsed.sha256 -eq $sha) "veio: $($parsed | ConvertTo-Json -Compress)"
$bom = [string][char]0xFEFF
$parsedBom = ConvertFrom-AnnouncementJson -Content "$bom{`"versionCode`": 7}" -Url 'u'
Assert-True 'JSON com BOM e aceito' ($parsedBom.versionCode -eq 7)
Assert-Throws 'JSON sem versionCode lanca'           { ConvertFrom-AnnouncementJson -Content '{"versionName": "1.0"}' -Url 'u' } '*versionCode inteiro*'
Assert-Throws 'versionCode string lanca'             { ConvertFrom-AnnouncementJson -Content '{"versionCode": "269"}' -Url 'u' } '*versionCode inteiro*'
Assert-Throws 'versionCode decimal lanca'            { ConvertFrom-AnnouncementJson -Content '{"versionCode": 269.5}' -Url 'u' } '*versionCode inteiro*'
Assert-Throws 'versionCode zero lanca'               { ConvertFrom-AnnouncementJson -Content '{"versionCode": 0}' -Url 'u' } '*versionCode inteiro*'
Assert-Throws 'JSON invalido lanca'                  { ConvertFrom-AnnouncementJson -Content '<html>erro</html>' -Url 'u' } '*JSON valido*'
Assert-Throws 'conteudo vazio lanca'                 { ConvertFrom-AnnouncementJson -Content '' -Url 'u' } '*vazio*'

Write-Host '--- Get-PublishCheckoutState / Assert-PublishVersionGate ---'
$tmp = Join-Path ([IO.Path]::GetTempPath()) "publish-guard-test-$([guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Path $tmp | Out-Null
try {
    $state = Get-PublishCheckoutState -RepoRoot $tmp
    Assert-True 'fora do git: commit desconhecido' ($state.Commit -eq 'desconhecido') "veio: $($state.Commit)"

    $url = 'https://versions.example/RetroGameSystem/version.json'
    $abortMsg = $null
    try {
        Assert-PublishVersionGate -TargetCode 269 -TargetName '1.17.38' -Mode Bump -Announced $live -AnnouncementUrl $url -RepoRoot $tmp
    } catch { $abortMsg = $_.Exception.Message }
    Assert-True 'Assert lanca no caso da 268 duplicada' ($null -ne $abortMsg)
    foreach ($needle in @(('versionCode 269 (1.17.38) em ' + $url),'versionCode 269 (1.17.38)', 'commit de partida:      desconhecido', 'publicado/1.17.38', 'Nada foi escrito')) {
        Assert-True "mensagem cita '$needle'" ($abortMsg.Contains($needle)) "mensagem:`n$abortMsg"
    }

    $noThrow = $true
    try {
        Assert-PublishVersionGate -TargetCode 270 -TargetName '1.17.39' -Mode Bump -Announced $live -AnnouncementUrl $url -RepoRoot $tmp
        Assert-PublishVersionGate -TargetCode 1 -Mode NoBump -Announced $null -AnnouncementUrl $url -RepoRoot $tmp
    } catch { $noThrow = $false; $err = $_.Exception.Message }
    Assert-True 'Assert nao lanca quando a trava deixa seguir' $noThrow "lancou: $err"
} finally {
    Remove-Item -LiteralPath $tmp -Recurse -Force -ErrorAction SilentlyContinue
}

$stateRepo = Get-PublishCheckoutState -RepoRoot $repoRoot
if ($stateRepo.Commit -ne 'desconhecido') {
    Assert-True 'no repo: commit curto e estado do .kts' (($stateRepo.Commit -match '^[0-9a-f]{4,}$') -and ($stateRepo.FileDirty -in @('sim', 'nao'))) "veio: $($stateRepo | ConvertTo-Json -Compress)"
}

Write-Host '--- build-and-upload.ps1: a trava vem antes de qualquer escrita ---'
$scriptText = [IO.File]::ReadAllText((Join-Path $repoRoot 'build-and-upload.ps1'))
$iRead  = $scriptText.IndexOf('$announcedVersion = Get-AnnouncedVersion')
$iGate  = $scriptText.IndexOf('-Mode Bump')
$iWrite = $scriptText.IndexOf('[System.IO.File]::WriteAllText($GRADLE_FILE')
$iSkip  = $scriptText.IndexOf('-Mode $gateMode')
$iStep1 = $scriptText.IndexOf('PASSO 1/5')
Assert-True 'anuncio lido antes da trava do bump' ($iRead -ge 0 -and $iRead -lt $iGate) "read=$iRead gate=$iGate"
Assert-True 'trava do bump antes do WriteAllText' ($iGate -ge 0 -and $iWrite -gt $iGate) "gate=$iGate write=$iWrite"
Assert-True 'trava NoBump/SkipBuild antes do passo 1' ($iSkip -gt $iWrite -and $iSkip -lt $iStep1) "skip=$iSkip passo1=$iStep1"

Write-Host '--- Get-PublishCommitReminder ---'
function Assert-Lines([string]$Name, $Reminder, [bool]$Pending, [string[]]$Expected) {
    $got = @($Reminder.Lines | Where-Object { $_ -like '  git *' } | ForEach-Object { $_.Trim() })
    $ok = ($Reminder.Pending -eq $Pending) -and ($got.Count -eq $Expected.Count)
    if ($ok) { for ($i = 0; $i -lt $Expected.Count; $i++) { if ($got[$i] -cne $Expected[$i]) { $ok = $false } } }
    Assert-True $Name $ok "pending=$($Reminder.Pending) linhas:`n$($Reminder.Lines -join "`n")"
}
$v = '1.17.39'
# A tag e do Complete-PublishContract: o lembrete so cobre o commit e o envio do bump.
Assert-Lines 'bump sem commit: add, commit e push do ramo' (Get-PublishCommitReminder -VersionName $v -Branch 'version10' -GradleDirty $true) $true @(
    'git add lemuroid-app/build.gradle.kts', 'git commit -m "chore(versao): publicado/1.17.39"', 'git push origin version10')
$done = Get-PublishCommitReminder -VersionName $v -Branch 'version10' -GradleDirty $false
Assert-Lines 'bump commitado: nenhum comando' $done $false @()
Assert-True 'bump commitado: linha ja commitada' (($done.Lines -join ' ') -like '*1.17.39 ja commitada*') ($done.Lines -join ' ')
$dirtyText = (Get-PublishCommitReminder -VersionName $v -Branch 'x' -GradleDirty $true).Lines -join "`n"
Assert-True 'aviso de nunca git add -A' ($dirtyText -like '*nunca git add -A*') $dirtyText
Assert-True 'lembrete nao pede mais git tag' ($dirtyText -notlike '*git tag*') $dirtyText
foreach ($br in @('HEAD', '', $null)) {
    $r = Get-PublishCommitReminder -VersionName $v -Branch $br -GradleDirty $true
    $t = $r.Lines -join "`n"
    Assert-True "branch '$br': <branch> literal e aviso" (($t -like '*git push origin <branch>*') -and ($t -like '*AVISO*nao esta num branch*')) $t
}
$iRem = $scriptText.IndexOf('Get-PublishCommitReminder -VersionName')
$iEnd = $scriptText.IndexOf('Todos os passos concluidos com sucesso!')
$iSum = $scriptText.IndexOf('Print-Step "RESUMO"')
Assert-True 'lembrete no resumo, antes da mensagem final' ($iRem -gt $iSum -and $iRem -lt $iEnd -and $iSum -ge 0) "sum=$iSum rem=$iRem end=$iEnd"

Write-Host '--- Get-ApkRetentionPlan ---'
function New-Anuncio([int]$Code) {
    return "{`"versionCode`": $Code, `"apkUrl`": `"https://x/R/retro-game-system-arm64-$Code.apk?v=$Code`", " +
        "`"apkUrls`": {`"arm64-v8a`": `"https://x/R/retro-game-system-arm64-$Code.apk?v=$Code`", " +
        "`"armeabi-v7a`": `"https://x/R/retro-game-system-armv7-$Code.apk?v=$Code`"}}"
}
function New-Apks([int[]]$Codes) {
    return @($Codes | ForEach-Object { "retro-game-system-arm64-$_.apk"; "retro-game-system-armv7-$_.apk" })
}
function Get-Plan([string[]]$Names, $PrevCode, [hashtable]$Ann, [int]$Current = 273) {
    $prev = if ($null -eq $PrevCode) { $null } else { [PSCustomObject]@{ versionCode = $PrevCode } }
    return Get-ApkRetentionPlan -RemoteNames $Names -CurrentCode $Current -Previous $prev `
        -AnnouncementName 'version.json' -Announcements $Ann
}
function Assert-Delete([string]$Name, $Plan, [string[]]$Expected) {
    $got = (@($Plan.Delete) | Sort-Object) -join ','
    $exp = (@($Expected) | Sort-Object) -join ','
    Assert-True $Name ($got -ceq $exp) "veio '$got', esperado '$exp'"
}
$fixos = @('version.json', 'retro-game-system-arm64.apk', 'retro-game-system-armv7.apk',
           'retro-game-system-arm64.apk.sha256', 'retro-game-system-armv7.apk.sha256')
$annOk = @{ 'version.json' = (New-Anuncio 273) }

Assert-Delete 'publicar a 273 apaga 270 e 271, mantem 272 e 273' `
    (Get-Plan ($fixos + (New-Apks 270, 271, 272, 273)) 272 $annOk) (New-Apks 270, 271)
Assert-Delete 'publicacao interrompida (273) nao toma o lugar da anterior anunciada (272)' `
    (Get-Plan ($fixos + (New-Apks 271, 272, 273, 274)) 272 @{ 'version.json' = (New-Anuncio 274) } 274) (New-Apks 271)
Assert-Delete 'numero maior que o atual fica' (Get-Plan ($fixos + (New-Apks 272, 273, 300)) 272 $annOk) @()
Assert-Delete 'comparacao numerica, nao de texto (99 < 272)' (Get-Plan ($fixos + (New-Apks 99, 273)) 272 $annOk) (New-Apks 99)
Assert-Delete 'nomes parecidos nunca sao candidatos' (Get-Plan ($fixos + @(
        'retro-game-system-arm64-100.apk.sha256', 'retro-game-system-x86-100.apk', 'outro-retro-game-system-arm64-100.apk',
        'retro-game-system-arm64-antiga.apk', 'retro-game-system-arm64-100-beta.apk', 'Retro-game-system-arm64-100.apk',
        'retro-game-system-arm64-99999999999.apk')) 272 $annOk) @()
Assert-Delete 'APK citado por outro canal fica' `
    (Get-Plan ($fixos + 'version-beta.json' + (New-Apks 270, 271, 272, 273)) 272 `
        @{ 'version.json' = (New-Anuncio 273); 'version-beta.json' = (New-Anuncio 270) }) (New-Apks 271)

$rep = Get-Plan ($fixos + (New-Apks 270, 273)) 273 $annOk
Assert-Delete 'republicacao (anunciada == atual) nao apaga nada' $rep @()
Assert-True 'republicacao diz o motivo' ($rep.Reason -like 'republicacao*') $rep.Reason
$novo = Get-Plan ($fixos + (New-Apks 270, 273)) $null $annOk
Assert-Delete 'canal sem anuncio anterior nao apaga nada' $novo @()
Assert-True 'canal novo diz o motivo' ($novo.Reason -like 'canal sem anuncio*') $novo.Reason

$comBeta = $fixos + 'version-beta.json' + (New-Apks 270, 272, 273)
Assert-Throws 'listagem vazia lanca' { Get-Plan @() 272 $annOk } '*nao aparece na listagem*'
Assert-Throws 'anuncio do canal fora da listagem lanca' { Get-Plan (New-Apks 270, 273) 272 $annOk } '*nao aparece na listagem*'
Assert-Throws 'anuncio listado e nao lido lanca' { Get-Plan $comBeta 272 $annOk } '*version-beta.json nao foi lido*'
Assert-Throws 'anuncio vazio lanca (rclone cat sai 0 sem saida)' {
    Get-Plan $comBeta 272 @{ 'version.json' = (New-Anuncio 273); 'version-beta.json' = '' } } '*vazio*'
Assert-Throws 'anuncio invalido lanca' {
    Get-Plan $comBeta 272 @{ 'version.json' = (New-Anuncio 273); 'version-beta.json' = '<html>' } } '*JSON valido*'
Assert-Throws 'anuncio sem URL de APK lanca' {
    Get-Plan $comBeta 272 @{ 'version.json' = (New-Anuncio 273); 'version-beta.json' = '{"versionCode": 270}' } } '*nao tem URL de APK*'
Assert-Throws 'anuncio do canal com outra versao lanca' {
    Get-Plan ($fixos + (New-Apks 270, 273)) 272 @{ 'version.json' = (New-Anuncio 274) } } '*anuncia 274, esperado 273*'

$iStep5 = $scriptText.IndexOf('Print-Step "PASSO 5/5: Links fixos (download manual')
$iClean = $scriptText.IndexOf('Print-Step "LIMPEZA')
$iSummary = $scriptText.IndexOf('Print-Step "RESUMO"')
Assert-True 'limpeza depois do passo 5 e antes do resumo' ($iStep5 -ge 0 -and $iClean -gt $iStep5 -and $iClean -lt $iSummary) "p5=$iStep5 limpeza=$iClean resumo=$iSummary"

Write-Host '--- build-and-upload.ps1: posicao do contrato de publicacao ---'
$iCommit   = $scriptText.IndexOf('$buildCommit = Get-PublishBuildCommit')
$iRelease  = $scriptText.IndexOf('& (Join-Path $PROJECT_ROOT "release.ps1")')
$iSave     = $scriptText.IndexOf('Save-PublishBuildRecord -ApkPath')
$iReadRec  = $scriptText.IndexOf('Read-PublishBuildRecord -ApkPath')
$iSkipR2   = $scriptText.IndexOf('if (-not $SkipR2) {')
$iJsonOk   = $scriptText.IndexOf('OK: $VERSION_JSON_NAME publicado')
$iHook     = $scriptText.IndexOf('Complete-PublishContract -RepoRoot')
$iPurgeJs  = $scriptText.IndexOf('Purge-EdgeCache @($versionJsonUrl)')
$iPubCheck = $scriptText.IndexOf('Verificando o anuncio pela URL publica')
Assert-True 'commit do build lido antes do release.ps1' ($iCommit -ge 0 -and $iCommit -lt $iRelease) "commit=$iCommit release=$iRelease"
Assert-True 'registro do commit gravado depois do build e lido no -SkipBuild' ($iSave -gt $iRelease -and $iReadRec -gt $iRelease) "save=$iSave read=$iReadRec"
Assert-True 'gancho dentro do bloco do R2 (-SkipR2 nao roda)' ($iSkipR2 -ge 0 -and $iHook -gt $iSkipR2) "skipR2=$iSkipR2 hook=$iHook"
Assert-True 'gancho depois do version.json no bucket' ($iJsonOk -ge 0 -and $iHook -gt $iJsonOk) "json=$iJsonOk hook=$iHook"
Assert-True 'gancho antes da purga e da conferencia publica (que lancam)' ($iHook -lt $iPurgeJs -and $iHook -lt $iPubCheck) "hook=$iHook purga=$iPurgeJs conferencia=$iPubCheck"
Assert-True 'gancho antes do passo 5' ($iHook -lt $iStep5) "hook=$iHook p5=$iStep5"
Assert-True 'LASTEXITCODE zerado depois do gancho' ($scriptText.IndexOf('$global:LASTEXITCODE = 0', $iHook) -gt $iHook) ''
Assert-True 'script nao consulta mais git tag no lembrete' ($scriptText.IndexOf('tag -l "publicado/') -lt 0) ''

Write-Host '--- Get-GeneratorChanges (porte de mudancas_do_gerador) ---'
$b = 'docs/bugs'
$antes = @{ "$b/aberto/outra/outra.md" = ' M'; 'lemuroid-app/x.kt' = ' M' }
$depois = @{
    "$b/aberto/outra/outra.md" = ' M'
    "$b/testado/d1/d1.md" = ' D'; "$b/testado/d1/README.md" = ' D'
    "$b/no-ar/d1/d1.md" = '??'; "$b/no-ar/d1/README.md" = '??'
    "$b/aberto/d2/README.md" = ' M'
    "$b/aberto/d2/d2.md" = ' M'
    'docs/STATUS.md' = ' M'
}
$ch = Get-GeneratorChanges -Before $antes -After $depois
$take = (@($ch.Take) | Sort-Object) -join ','
$esperado = (@("$b/testado/d1/d1.md", "$b/testado/d1/README.md", "$b/no-ar/d1/d1.md", "$b/no-ar/d1/README.md", "$b/aberto/d2/README.md", 'docs/STATUS.md') | Sort-Object) -join ','
Assert-True 'leva a demanda movida, o README e o STATUS; nao o .md editado sem mover' ($take -ceq $esperado) "veio $take"
Assert-True 'demanda movida: testado -> no-ar' ($ch.Moved['d1'] -eq 'testado -> no-ar') ($ch.Moved | ConvertTo-Json -Compress)
$sujo = Get-GeneratorChanges -Before @{ "$b/testado/d1/d1.md" = ' M'; 'docs/STATUS.md' = ' M' } -After @{
    "$b/testado/d1/d1.md" = ' D'; "$b/no-ar/d1/d1.md" = '??'; 'docs/STATUS.md' = ' M' }
Assert-True 'demanda ja suja fica fora inteira e e listada' ((@($sujo.Take).Count -eq 0) -and (@($sujo.Skipped) -join ',') -eq 'd1') "take=$($sujo.Take -join ',') skipped=$($sujo.Skipped -join ',')"
Assert-True 'STATUS.md ja sujo nao entra' (@($sujo.Take) -notcontains 'docs/STATUS.md') ''
$nada = Get-GeneratorChanges -Before @{} -After @{}
Assert-True 'sem mudanca: nada a levar' ((@($nada.Take).Count -eq 0) -and $nada.Moved.Count -eq 0) ''
$z = ConvertFrom-PorcelainZ @(" M docs/a.md`0?? docs/b c.md`0 D docs/x/y.md`0")
Assert-True 'porcelain -z vira mapa caminho -> XY' (($z['docs/a.md'] -eq ' M') -and ($z['docs/b c.md'] -eq '??') -and ($z['docs/x/y.md'] -eq ' D') -and $z.Count -eq 3) ($z | ConvertTo-Json -Compress)

if ($Offline) {
    Write-Host '--- Get-AnnouncedVersion: PULADO (-Offline) ---' -ForegroundColor Yellow
} else {
    Write-Host '--- Get-AnnouncedVersion (rede) ---'
    $real = Get-AnnouncedVersion -Url 'https://versions.digitalstoregames.com/RetroGameSystem/version.json'
    Assert-True 'anuncio real tem versionCode inteiro > 0' (($null -ne $real) -and ($real.versionCode -is [int]) -and $real.versionCode -gt 0) "veio: $($real | ConvertTo-Json -Compress)"
    Write-Host "     (no ar: $($real.versionCode) / $($real.versionName))"

    $ghost = Get-AnnouncedVersion -Url "https://versions.digitalstoregames.com/RetroGameSystem/version-canalinexistente-$([guid]::NewGuid().ToString('N')).json"
    Assert-True 'canal inexistente (404) devolve $null' ($null -eq $ghost) "veio: $($ghost | ConvertTo-Json -Compress)"

    Assert-Throws 'host que nao resolve lanca' { Get-AnnouncedVersion -Url 'https://invalido.invalid/version.json' -TimeoutSec 15 } '*Nao foi possivel ler o anuncio*'
}

Write-Host ""
Write-Host "Todos os $($script:passed) casos passaram." -ForegroundColor Green
exit 0
