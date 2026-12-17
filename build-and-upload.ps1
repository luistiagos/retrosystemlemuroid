<#
.SYNOPSIS
    Build release (celular + smart TV) + upload para HuggingFace (versionado) e R2 (distribuicao).

.DESCRIPTION
    Passo a passo completo:

    1. BUILD
       - Executa .\release.ps1 (assembleFreeBundleRelease com splits por ABI)
       - Gera dist\retro-game-system-arm64.apk (celular) e dist\retro-game-system-armv7.apk (smart TV)

    2. UPLOAD PARA HUGGINGFACE (historico versionado)
       - Repo: luisluis123/versions (dataset)
       - Pasta: RetroGameSystem/
       - Arquivos: retro-game-system-<versionName>-arm64.apk / -armv7.apk
       - Token: lido do build.properties (HF_TOKEN) ou variavel de ambiente HF_TOKEN

    3. UPLOAD PARA R2 (caminho VERSIONADO, o que o anuncio aponta)
       - Mesmo bucket "versions" usado pelo GODSend, pasta propria RetroGameSystem/
       - Envia retro-game-system-arm64-<versionCode>.apk / -armv7-<versionCode>.apk
         via rclone: objeto NOVO por versao, nunca o que o anuncio no ar aponta
       - Verificacao pela API S3, purga do cache de borda e verificacao pela URL
         publica versionada (a unica que prova o que o cliente baixa)
       - Credenciais: build.properties/r2-config.json locais, com fallback para
         E:\projects\GODSend\r2-config.json (mesma conta R2)

    4. ANUNCIO DA VERSAO (RetroGameSystem/version.json)
       - E o mecanismo de atualizacao: o AppUpdateManager do app le esta URL,
         compara o versionCode e oferece a atualizacao a quem esta atrasado.
       - Gerado a partir dos APKs recem-publicados (versionCode/versionName/
         channel/apkUrls por ABI = URLs versionadas/sha256/size), entao nunca
         anuncia uma versao que nao esta no ar.
       - So vai ao ar depois que os APKs versionados passaram na verificacao
         pela URL publica.
       - Logo depois do version.json no bucket: contrato de publicacao (Complete-PublishContract,
         publish-guard.ps1): tag publicado/<versionName> no commit de antes do build, gerador do
         pipeline-global e problemas_corrigidos.py do DSG. Falha ali so avisa.
       - Ate 2026-08-13 o app consultava https://emuladores.pythonanywhere.com/app_version,
         que responde 404 - por isso ninguem nunca recebeu aviso de versao nova.
         Aquele JSON era so impresso no fim deste script para ser colado a mao
         naquela rota, passo manual que nunca aconteceu.

    5. LINKS FIXOS (o link manual que o suporte manda)
       - Copia cada APK versionado para retro-game-system-arm64.apk / -armv7.apk
         (sem numero de versao), sobe os sidecars .sha256, purga e confere.
       - ULTIMO passo, de proposito: falha aqui nao quebra a atualizacao in-app
         (o anuncio ja aponta para o versionado); o script avisa e sai != 0.
       - Ordem decidida em 2026-11-20 (demanda
         2026-11-20-publicacao-sobrescreve-apk-antes-do-anuncio): sobrescrever o
         nome fixo antes do anuncio deixava o version.json no ar descrevendo
         bytes que nao eram mais os dele, e todo download in-app falhava.

    LIMPEZA (depois do passo 5, so se ele deu certo)
       - Apaga do R2 os APKs versionados mais antigos que a versao que estava
         anunciada: ficam a atual e a anterior. Nunca apaga o que algum
         version*.json cita; se algum nao puder ser lido, nao apaga nada.
       - Falha aqui e so aviso, nao muda o exit code.
       - docs/backlog/2026-12-01-retencao-apks-versionados-r2.md

.PARAMETER SkipBuild
    Pula o build (usa APKs existentes em dist\).

.PARAMETER SkipHF
    Pula upload para HuggingFace.

.PARAMETER SkipR2
    Pula upload para R2.

.EXAMPLE
    .\build-and-upload.ps1
    Executa tudo: build + HF + R2.

.EXAMPLE
    .\build-and-upload.ps1 -SkipBuild
    Usa APKs existentes em dist\ e faz upload para ambos.

.EXAMPLE
    .\build-and-upload.ps1 -SkipR2
    Build + upload apenas para HuggingFace.

.NOTES
    Pre-requisitos:
    - Mesmos do release.ps1 (gradlew, release.jks) quando nao usar -SkipBuild
    - rclone (winget install Rclone.Rclone) - necessario so para R2
    - hf CLI / huggingface_hub (pip install huggingface_hub) - necessario so para HF
    - Arquivo build.properties na raiz (veja build.properties.example) com HF_TOKEN
      e, opcionalmente, R2_*. Sem R2_* local, cai no r2-config.json do GODSend.
#>

[CmdletBinding()]
param(
    [switch]$SkipBuild,
    [switch]$SkipHF,
    [switch]$SkipR2,
    [switch]$SkipPublicVerify,
    [switch]$NoBump,
    [string]$VersionName = ""
)

$ErrorActionPreference = "Stop"

# ─── CONFIG ──────────────────────────────────────────
$PROJECT_ROOT = Split-Path -Parent $MyInvocation.MyCommand.Path
$DIST_DIR = Join-Path $PROJECT_ROOT "dist"
$ENV_FILE = Join-Path $PROJECT_ROOT "build.properties"
$GRADLE_FILE = Join-Path $PROJECT_ROOT "lemuroid-app\build.gradle.kts"

# Recupera JAVA_HOME/GRADLE_USER_HOME/ANDROID_HOME gravados no escopo User que um
# terminal ja aberto nao herdou. Feito aqui, e nao so no release.ps1, porque a
# conferencia do versionCode com aapt2 (mais abaixo) procura o SDK em ANDROID_HOME /
# ANDROID_SDK_ROOT: sem eles ela vira um aviso e o upload perde a unica trava que
# impede publicar um APK velho — inclusive com -SkipBuild, que nem chama o release.ps1.
. (Join-Path $PROJECT_ROOT "build-env.ps1")
Initialize-BuildEnv

# Trava de versao (Get-AnnouncedVersion / Assert-PublishVersionGate), usada antes do bump, e
# retencao dos APKs no R2 (Get-ApkRetentionPlan), usada depois do passo 5.
. (Join-Path $PROJECT_ROOT "publish-guard.ps1")

# Load build.properties
if (Test-Path -LiteralPath $ENV_FILE) {
    Get-Content -LiteralPath $ENV_FILE -Encoding UTF8 | ForEach-Object {
        if ($_ -match '^\s*([^#=]+)=(.*)\s*$') {
            $k = $matches[1].Trim()
            $v = $matches[2].Trim().Trim('"', "'")
            Set-Variable -Name $k -Value $v -Scope Script
        }
    }
}

# R2 (mesmo bucket "versions" do GODSend, pasta propria)
$R2_FOLDER = "RetroGameSystem"

# Canal de atualizacao. Precisa bater com BuildConfig.APP_UPDATE_CHANNEL
# (lemuroid-app/build.gradle.kts) - o app recusa um version.json de canal
# diferente. Canal != default publica version-<canal>.json, entao um build de
# teste nunca dispara atualizacao nos clientes do canal estavel.
$UPDATE_CHANNEL = if ($env:APP_UPDATE_CHANNEL) { $env:APP_UPDATE_CHANNEL } else { "default" }
$LOCAL_R2_CONFIG = Join-Path $PROJECT_ROOT "r2-config.json"
$GODSEND_R2_CONFIG = "E:\projects\GODSend\r2-config.json"

# ─── CONFIG R2 (resolvida sempre, e antes do bump: a trava de versao precisa
# da URL do anuncio, e o JSON do anuncio e gerado mesmo com -SkipR2) ──
# So le arquivos locais; sem nenhum, $cfg fica $null e quem precisa dele
# (passo 3) lanca la.
$usingGodsendFallback = $false
if ($Script:R2_ACCESS_KEY_ID -and $Script:R2_SECRET_ACCESS_KEY -and $Script:R2_ENDPOINT -and $Script:R2_BUCKET) {
    $cfg = [PSCustomObject]@{
        accessKeyId     = $Script:R2_ACCESS_KEY_ID
        secretAccessKey = $Script:R2_SECRET_ACCESS_KEY
        endpoint        = $Script:R2_ENDPOINT
        bucket          = $Script:R2_BUCKET
        publicBaseUrl   = if ($Script:R2_PUBLIC_URL) { $Script:R2_PUBLIC_URL } else { "" }
    }
} elseif (Test-Path -LiteralPath $LOCAL_R2_CONFIG) {
    $cfg = Get-Content -LiteralPath $LOCAL_R2_CONFIG -Raw -Encoding UTF8 | ConvertFrom-Json
} elseif (Test-Path -LiteralPath $GODSEND_R2_CONFIG) {
    $cfg = Get-Content -LiteralPath $GODSEND_R2_CONFIG -Raw -Encoding UTF8 | ConvertFrom-Json
    $usingGodsendFallback = $true
} else {
    $cfg = $null
}

# ─── URLs PUBLICAS ──────────────────────────────────
# O bucket "versions" e servido em versions.digitalstoregames.com. Antes isso
# so saia se publicBaseUrl/R2_PUBLIC_URL estivesse preenchido - e nao esta em
# lugar nenhum, entao o JSON do /app_version nunca era gerado e as URLs eram
# montadas na mao. O fallback abaixo resolve.
$PUBLIC_BASE_DEFAULT = "https://versions.digitalstoregames.com"
$publicBase = if ($cfg -and $cfg.publicBaseUrl) { $cfg.publicBaseUrl.TrimEnd('/') } else { $PUBLIC_BASE_DEFAULT }

$VERSION_JSON_NAME = if ($UPDATE_CHANNEL -eq "default") { "version.json" } else { "version-$UPDATE_CHANNEL.json" }
$versionJsonFile = Join-Path $DIST_DIR $VERSION_JSON_NAME
$versionJsonUrl  = "$publicBase/$R2_FOLDER/$VERSION_JSON_NAME"

# ─── VERSAO NO AR (trava de versao) ─────────────────
# [[2026-11-20-publicacao-manual-sem-commit-versao-duplicada]]: o bump abaixo nao
# e commitado por este script. Quando ele se perde (outra arvore, outra maquina,
# lane que parte do origin), a proxima publicacao repete o numero - foi assim que
# sairam duas 1.17.37 / 268 com bytes diferentes, e o app compara so o versionCode.
# Por isso le o anuncio no ar AQUI, antes de escrever qualquer coisa, e recusa um
# versionCode que nao passe dele. Vale com -SkipR2/-SkipHF: a trava protege o
# numero, nao o upload. So o 404 (canal sem anuncio) segue sem comparar; qualquer
# outra falha de leitura lanca dentro do Get-AnnouncedVersion.
Write-Host "Lendo a versao no ar: $versionJsonUrl" -ForegroundColor Yellow
$announcedVersion = Get-AnnouncedVersion -Url $versionJsonUrl
if ($null -eq $announcedVersion) {
    Write-Host "  canal $UPDATE_CHANNEL sem anuncio em ${versionJsonUrl}: seguindo (canal novo)" -ForegroundColor Yellow
} else {
    Write-Host "  no ar: versionCode $($announcedVersion.versionCode) ($($announcedVersion.versionName))" -ForegroundColor DarkGray
}

# ─── BUMP DE VERSAO ─────────────────────────────────
# Sobe versionCode (+1) e o patch do versionName ANTES de qualquer coisa: a
# leitura logo abaixo precisa ja pegar os valores novos, e o build precisa
# sair com eles. versionName sobe junto de proposito - se so o code subisse,
# o dialogo de atualizacao no app diria "a versao 1.17.0 esta disponivel,
# voce tem a 1.17.0". Use -VersionName para saltos que nao sejam de patch.
if ($SkipBuild) {
    Write-Host "Bump de versao: PULADO (-SkipBuild usa os APKs que ja existem)" -ForegroundColor Yellow
} elseif ($NoBump) {
    Write-Host "Bump de versao: PULADO (-NoBump)" -ForegroundColor Yellow
} else {
    $bumpRaw = [System.IO.File]::ReadAllText($GRADLE_FILE)

    # Sem ancora $ de proposito: o arquivo e CRLF e o $ multiline exige estar
    # logo antes do \n, mas [^\r\n]* nao consome o \r - nunca casaria.
    # \b evita casar 'versionNameSuffix' (existe mais abaixo no arquivo).
    $bumpCodeLine = [regex]::Match($bumpRaw, '(?m)^[^\r\n]*\bversionCode\b[^\r\n]*').Value
    $bumpNameLine = [regex]::Match($bumpRaw, '(?m)^[^\r\n]*\bversionName\b[^\r\n]*').Value
    if (-not $bumpCodeLine -or -not $bumpNameLine) {
        throw "Nao encontrei versionCode/versionName em $GRADLE_FILE"
    }

    $bumpNums = [regex]::Matches($bumpCodeLine, '\d+')
    if ($bumpNums.Count -ne 1) {
        throw "A linha do versionCode tem $($bumpNums.Count) numeros; nao da para incrementar com seguranca:`n  $bumpCodeLine"
    }
    $bumpOldCode = [int]$bumpNums[0].Value
    $bumpNewCode = $bumpOldCode + 1

    # A linha do versionName tem um comentario no fim ("// Always remember...")
    # sem aspas duplas, entao a primeira string entre aspas e mesmo a versao.
    $bumpNameMatch = [regex]::Match($bumpNameLine, '"([^"]+)"')
    if (-not $bumpNameMatch.Success) {
        throw "Nao encontrei o versionName entre aspas duplas:`n  $bumpNameLine"
    }
    $bumpOldName = $bumpNameMatch.Groups[1].Value

    if ($VersionName) {
        $bumpNewName = $VersionName
    } elseif ($bumpOldName -match '^(\d+)\.(\d+)\.(\d+)$') {
        $bumpNewName = "$($matches[1]).$($matches[2]).$([int]$matches[3] + 1)"
    } else {
        throw "versionName '$bumpOldName' nao segue X.Y.Z; passe -VersionName <valor> para definir a nova versao."
    }

    # Trava ANTES do WriteAllText: abortar aqui deixa o .kts intacto.
    Assert-PublishVersionGate -TargetCode $bumpNewCode -TargetName $bumpNewName -Mode Bump `
        -Announced $announcedVersion -AnnouncementUrl $versionJsonUrl -RepoRoot $PROJECT_ROOT

    Write-Host "Subindo versao:" -ForegroundColor Yellow
    Write-Host "  versionCode: $bumpOldCode -> $bumpNewCode" -ForegroundColor White
    Write-Host "  versionName: $bumpOldName -> $bumpNewName" -ForegroundColor White

    $bumpNewCodeLine = $bumpCodeLine -replace '\d+', $bumpNewCode
    $bumpNewNameLine = $bumpNameLine -replace '"[^"]+"', "`"$bumpNewName`""
    # Replace no texto bruto preserva as quebras de linha originais do arquivo.
    $bumpUpdated = $bumpRaw.Replace($bumpCodeLine, $bumpNewCodeLine).Replace($bumpNameLine, $bumpNewNameLine)
    [System.IO.File]::WriteAllText($GRADLE_FILE, $bumpUpdated, (New-Object System.Text.UTF8Encoding($false)))
    Write-Host "  build.gradle.kts atualizado" -ForegroundColor Green
}

# Versao: lida do build.gradle.kts, fonte de verdade do versionamento do app.
$gradleContent = Get-Content -LiteralPath $GRADLE_FILE -Raw
if ($gradleContent -notmatch 'versionCode\s*=\s*(\d+)') {
    throw "versionCode nao encontrado em $GRADLE_FILE"
}
$VERSION_CODE = $matches[1]
if ($gradleContent -notmatch 'versionName\s*=\s*"([^"]+)"') {
    throw "versionName nao encontrado em $GRADLE_FILE"
}
$VERSION_NAME = $matches[1]

# Sem bump o numero vem do .kts como esta: a trava vale igual (recompilar o
# numero no ar gera bytes novos com o mesmo versionCode - a 268 duplicada).
# -SkipBuild so pode republicar o numero no ar se dist\ tiver o MESMO binario.
if ($SkipBuild -or $NoBump) {
    $gateMode = if ($SkipBuild) { "SkipBuild" } else { "NoBump" }
    $gateDistSha = $null
    $gateDistArm64 = Join-Path $DIST_DIR "retro-game-system-arm64.apk"
    if ($SkipBuild -and (Test-Path -LiteralPath $gateDistArm64)) {
        $gateDistSha = (Get-FileHash -LiteralPath $gateDistArm64 -Algorithm SHA256).Hash.ToLower()
    }
    Assert-PublishVersionGate -TargetCode ([int]$VERSION_CODE) -TargetName $VERSION_NAME -Mode $gateMode `
        -Announced $announcedVersion -DistSha $gateDistSha -AnnouncementUrl $versionJsonUrl -RepoRoot $PROJECT_ROOT
}

# HuggingFace
$HF_REPO = if ($env:HF_REPO) { $env:HF_REPO } elseif ($Script:HF_REPO) { $Script:HF_REPO } else { "luisluis123/versions" }
$HF_REPO_TYPE = "dataset"
$HF_FOLDER = "RetroGameSystem"
$HF_TOKEN = if ($env:HF_TOKEN) { $env:HF_TOKEN } elseif ($Script:HF_TOKEN) { $Script:HF_TOKEN } else { "" }

# ABIs distribuidas (celular = arm64-v8a, smart TV / TV box antiga = armeabi-v7a)
$AbiMap = [ordered]@{ "arm64-v8a" = "arm64"; "armeabi-v7a" = "armv7" }
$DeviceLabel = [ordered]@{ "arm64-v8a" = "Celular / tablet"; "armeabi-v7a" = "Smart TV / TV box antiga" }

# ─── HELPERS ─────────────────────────────────────────
function Print-Step {
    param([string]$Message, [string]$Color = "Cyan")
    Write-Host ""
    Write-Host "========================================" -ForegroundColor $Color
    Write-Host "  $Message" -ForegroundColor $Color
    Write-Host "========================================" -ForegroundColor $Color
}

# Purga URLs no cache de borda do Cloudflare. Retorna $true se purgou.
# Precisa de CF_API_TOKEN e CF_ZONE_ID no build.properties. A permissao no
# token e de ZONA: "Cache" -> acao "Purge"; token com escopo de conta inteira
# nem enxerga essa permissao e falha com erro 10000.
function Purge-EdgeCache {
    param([string[]]$Urls)

    $cfToken = $Script:CF_API_TOKEN
    $cfZone  = $Script:CF_ZONE_ID

    if ([string]::IsNullOrWhiteSpace($cfToken) -or [string]::IsNullOrWhiteSpace($cfZone)) {
        Write-Host "Purga do cache: PULADA (defina CF_API_TOKEN e CF_ZONE_ID no build.properties)" -ForegroundColor Yellow
        Write-Host "  A URL pode servir a versao anterior ate o cache expirar." -ForegroundColor Yellow
        return $false
    }

    Write-Host "Purgando cache de borda ($($Urls.Count) URL(s))..." -ForegroundColor Yellow
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $purgeResp = Invoke-RestMethod -Method Post `
        -Uri "https://api.cloudflare.com/client/v4/zones/$cfZone/purge_cache" `
        -Headers @{ Authorization = "Bearer $cfToken" } `
        -ContentType 'application/json' `
        -Body (@{ files = $Urls } | ConvertTo-Json) `
        -TimeoutSec 60
    if (-not $purgeResp.success) {
        throw "Purga falhou: $($purgeResp.errors | ConvertTo-Json -Compress)"
    }
    Write-Host "  OK: cache purgado" -ForegroundColor Green
    return $true
}

# Chaves do R2 no AMBIENTE do rclone, nunca na linha de comando: a linha de comando de um processo e
# legivel por qualquer processo do usuario (Gerenciador de Tarefas, Win32_Process.CommandLine) e
# ferramentas de diagnostico a gravam em log (foi assim que as chaves vazaram em 2026-11-10). Durante a
# chamada saem as RCLONE_* herdadas: em DEBUG o rclone imprime o valor que leu do ambiente. No fim tudo
# volta ao que era, para a chave nao ficar no PowerShell de quem rodou o script.
# Uso: Invoke-R2Rclone $rclone $cfg <argumentos do rclone, sem as chaves>
function Invoke-R2Rclone {
    $exe = $args[0]
    $r2 = $args[1]
    $rcloneArgs = @($args | Select-Object -Skip 2)
    $herdadas = @(Get-ChildItem Env: | Where-Object { $_.Name -like 'RCLONE_*' } |
        ForEach-Object { [PSCustomObject]@{ Name = $_.Name; Value = $_.Value } })
    foreach ($v in $herdadas) { Remove-Item -LiteralPath "Env:$($v.Name)" }
    try {
        $env:RCLONE_S3_ACCESS_KEY_ID = $r2.accessKeyId
        $env:RCLONE_S3_SECRET_ACCESS_KEY = $r2.secretAccessKey
        & $exe @rcloneArgs
    } finally {
        Remove-Item -LiteralPath Env:RCLONE_S3_ACCESS_KEY_ID, Env:RCLONE_S3_SECRET_ACCESS_KEY -ErrorAction SilentlyContinue
        foreach ($v in $herdadas) { Set-Item -LiteralPath "Env:$($v.Name)" -Value $v.Value }
    }
}

function Find-Rclone {
    $cmd = Get-Command rclone -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }

    $candidate = Get-ChildItem -Path "$env:LOCALAPPDATA\Microsoft\WinGet\Packages" -Filter "rclone.exe" -Recurse -ErrorAction SilentlyContinue |
        Select-Object -First 1 -ExpandProperty FullName
    if ($candidate) { return $candidate }

    throw "rclone.exe not found. Install with: winget install Rclone.Rclone (then restart shell)."
}

# ─── PREFLIGHT ──────────────────────────────────────
# Resolve AGORA as ferramentas dos passos 2-5. O build leva minutos e nao serve de nada
# se o upload for morrer em seguida por falta de um executavel: ja se perdeu uma rodada
# inteira com "the term 'hf' is not recognized" depois de um build completo.
# Falha em segundos, e nao no fim.
$HfCli = $null
$RcloneExe = $null
if (-not ($SkipHF -and $SkipR2)) {
    Write-Host "Verificando ferramentas de upload..." -ForegroundColor Yellow
    if (-not $SkipHF) {
        if (-not $HF_TOKEN) {
            throw "HF_TOKEN nao definido. Crie build.properties na raiz (veja build.properties.example) ou defina a variavel de ambiente HF_TOKEN."
        }
        $HfCli = Find-HfCli
        Write-Host "  hf     : $HfCli" -ForegroundColor DarkGray
    }
    if (-not $SkipR2) {
        $RcloneExe = Find-Rclone
        Write-Host "  rclone : $RcloneExe" -ForegroundColor DarkGray
    }
}

# --- COMMIT DO BUILD (contrato de publicacao) ---
# Lido ANTES do build: a tag publicado/<versao> vai neste commit, sem commitar o bump (decisao do dono,
# demanda 2026-12-10-build-and-upload-cumpre-o-contrato-de-publicacao). Commit de outra sessao feito
# durante o build nao esta no APK. Com -SkipBuild o commit vem do registro que o build gravou ao lado do APK.
$publishCommit = $null
if (-not $SkipBuild) {
    $buildCommit = Get-PublishBuildCommit -RepoRoot $PROJECT_ROOT
    $publishCommit = $buildCommit.Commit
    if (-not $publishCommit) {
        Write-Host "AVISO: commit do build desconhecido ($($buildCommit.Reason)): a publicacao nao vai por a tag publicado/$VERSION_NAME." -ForegroundColor Yellow
    } elseif ($buildCommit.Dirty.Count -gt 0) {
        Write-Host "AVISO: mudancas sem commit entram no APK, mas nao na tag publicado/$VERSION_NAME ($($publishCommit.Substring(0, 10))):" -ForegroundColor Yellow
        $buildCommit.Dirty | Select-Object -First 10 | ForEach-Object { Write-Host "  $_" -ForegroundColor Yellow }
    }
}

# ─── STEP 1: BUILD ──────────────────────────────────
if (-not $SkipBuild) {
    Print-Step "PASSO 1/5: Build release v$VERSION_NAME (celular + smart TV)"
    & (Join-Path $PROJECT_ROOT "release.ps1")
    if ($LASTEXITCODE -ne 0 -and $null -ne $LASTEXITCODE) {
        throw "release.ps1 falhou com exit code $LASTEXITCODE"
    }
} else {
    Print-Step "PASSO 1/5: Build (SKIPPED - usando APKs existentes em dist\)"
}

$DistApks = @{}
foreach ($abi in $AbiMap.Keys) {
    $path = Join-Path $DIST_DIR "retro-game-system-$($AbiMap[$abi]).apk"
    if (-not (Test-Path -LiteralPath $path)) {
        throw "APK nao encontrado: $path`nExecute sem -SkipBuild, ou rode .\release.ps1 primeiro."
    }
    $DistApks[$abi] = $path
}

# Registro <apk>.commit (ignorado pelo git, como todo o dist\): o -SkipBuild de depois sabe de que commit o
# APK saiu. APK sem registro, ou com outro sha, fica sem tag (aviso no contrato de publicacao).
if (-not $SkipBuild) {
    if ($publishCommit) { Save-PublishBuildRecord -ApkPath $DistApks["arm64-v8a"] -Commit $publishCommit }
} else {
    $publishCommit = Read-PublishBuildRecord -ApkPath $DistApks["arm64-v8a"]
}

# ─── GATE: o APK em dist\ e mesmo a versao que vamos anunciar? ──
# $VERSION_CODE vem do build.gradle.kts, nao do binario. Se o build falhar no
# meio (ex.: OOM do R8 depois do bump ja ter acontecido), dist\ fica com o APK
# ANTERIOR enquanto o .kts ja diz a versao nova - e o anuncio apontaria a versao
# nova para os bytes velhos. O app baixaria, instalaria, continuaria na versao
# antiga e seria avisado de novo no proximo boot: loop de atualizacao infinito.
# Ler o versionCode do proprio APK e o unico jeito de fechar essa porta.
$aapt = Get-ChildItem -Path (Join-Path $env:LOCALAPPDATA "Android\Sdk\build-tools"), `
                            "$env:ANDROID_HOME\build-tools", "$env:ANDROID_SDK_ROOT\build-tools" `
                     -Filter "aapt2.exe" -Recurse -ErrorAction SilentlyContinue |
        Sort-Object FullName | Select-Object -Last 1 -ExpandProperty FullName

if (-not $aapt) {
    Write-Host "AVISO: aapt2 nao encontrado - nao da para conferir o versionCode dentro do APK." -ForegroundColor Yellow
    Write-Host "       Confie no dist\ por sua conta e risco." -ForegroundColor Yellow
} else {
    foreach ($abi in $AbiMap.Keys) {
        $badging = & $aapt dump badging $DistApks[$abi] 2>$null
        $line = $badging | Select-String -Pattern "^package: name='([^']+)' versionCode='(\d+)' versionName='([^']*)'"
        if (-not $line) {
            throw "Nao foi possivel ler o versionCode de $($DistApks[$abi])."
        }
        $apkCode = $line.Matches[0].Groups[2].Value
        $apkName = $line.Matches[0].Groups[3].Value
        if ([int]$apkCode -ne [int]$VERSION_CODE) {
            throw @"
VERIFICACAO FALHOU: o APK em dist\ nao e a versao que seria anunciada.
  esperado (build.gradle.kts): versionCode $VERSION_CODE ($VERSION_NAME)
  encontrado no APK:           versionCode $apkCode ($apkName)
  arquivo:                     $($DistApks[$abi])
Publicar assim faria o anuncio apontar a versao nova para bytes antigos, e o
app entraria em loop de atualizacao. Rode o build (sem -SkipBuild) antes.
"@
        }
        Write-Host "  dist\$(Split-Path $DistApks[$abi] -Leaf): versionCode $apkCode ($apkName) OK" -ForegroundColor Green
    }
}

# ─── STEP 2: HUGGINGFACE UPLOAD (versionado) ───────
if (-not $SkipHF) {
    Print-Step "PASSO 2/5: Upload para HuggingFace (versionado)"

    # Ja resolvido no preflight; refeito aqui so para o caso de o script ser editado
    # e o preflight deixar de rodar.
    if (-not $HfCli) { $HfCli = Find-HfCli }

    Write-Host "Repositorio: $HF_REPO ($HF_REPO_TYPE)" -ForegroundColor Yellow
    Write-Host "Pasta remota: $HF_FOLDER/" -ForegroundColor Yellow
    Write-Host ""

    $env:PYTHONIOENCODING = "utf-8"
    $hfUrls = @{}

    foreach ($abi in $AbiMap.Keys) {
        $suffix = $AbiMap[$abi]
        $versionedName = "retro-game-system-$VERSION_NAME-$suffix.apk"
        $hfRemotePath = "$HF_FOLDER/$versionedName"

        Write-Host "Enviando $($DeviceLabel[$abi]): $versionedName..." -ForegroundColor Yellow

        $savedEAP = $ErrorActionPreference
        $ErrorActionPreference = "Continue"
        try {
            & $HfCli upload $HF_REPO "$($DistApks[$abi])" $hfRemotePath `
                --repo-type $HF_REPO_TYPE --token $HF_TOKEN --commit-message "v$VERSION_NAME ($suffix)" 2>&1
        } finally {
            $ErrorActionPreference = $savedEAP
        }

        if ($LASTEXITCODE -ne 0) {
            throw "Upload para HuggingFace falhou ($abi) com exit code $LASTEXITCODE"
        }

        $hfUrls[$abi] = "https://huggingface.co/datasets/$HF_REPO/blob/main/$hfRemotePath"
        Write-Host "  OK: $($hfUrls[$abi])" -ForegroundColor Green
    }
} else {
    Print-Step "PASSO 2/5: Upload para HuggingFace (SKIPPED)"
}

# $cfg, $publicBase e a URL do anuncio ($versionJsonUrl) foram resolvidos antes
# do bump, junto da trava de versao.

# O "?v=<versionCode>" NAO e enfeite. O cache de borda na frente do R2 continua
# servindo os bytes ANTIGOS na URL canonica por tempo indeterminado depois do
# upload, e ignora Cache-Control/Pragma no-cache do cliente. Medido no projeto
# ARMSX2 em 2026-08-10: o anuncio de versao ja dizia 1.0.9 enquanto a URL do
# APK ainda entregava o binario 1.0.8. A query string muda a chave de cache,
# entao cada release busca bytes frescos. Sem isso o app baixa a versao errada.
#
# [[2026-11-20-publicacao-sobrescreve-apk-antes-do-anuncio]]: a query muda so a
# chave de cache, nao o objeto. Enquanto o app baixava do nome fixo, o upload da
# versao nova sobrescrevia o objeto que o version.json NO AR descrevia, e qualquer
# falha antes do anuncio novo (foi a propria verificacao publica, em 2026-11-20)
# deixava todo cliente com download recusado por tamanho/sha. Por isso o anuncio
# aponta para um nome POR VERSAO, que nenhum anuncio anterior conhece; o nome fixo
# (link do suporte) so e atualizado no ultimo passo, depois do anuncio verificado.
# O ?v= continua na URL versionada: inofensivo, e a chave de cache fica como era.
$r2FixedNames     = @{}   # retro-game-system-<abi>.apk: link fixo do suporte (passo 5)
$r2VersionedNames = @{}   # retro-game-system-<abi>-<code>.apk: o objeto que o anuncio aponta
$r2PublicUrls     = @{}   # versionada com ?v= : e o que vai no JSON, o app usa isso
$r2BareUrls       = @{}   # fixa, sem query: o link que circula para download manual
foreach ($abi in $AbiMap.Keys) {
    $r2FixedNames[$abi]     = "retro-game-system-$($AbiMap[$abi]).apk"
    $r2VersionedNames[$abi] = "retro-game-system-$($AbiMap[$abi])-$($VERSION_CODE).apk"
    $r2BareUrls[$abi]       = "$publicBase/$R2_FOLDER/$($r2FixedNames[$abi])"
    $r2PublicUrls[$abi]     = "$publicBase/$R2_FOLDER/$($r2VersionedNames[$abi])?v=$($VERSION_CODE)"
}

# ─── ANUNCIO DA VERSAO (version.json) ───────────────
# Este arquivo E o mecanismo de atualizacao. O AppUpdateManager do app le esta
# URL, compara o versionCode com o proprio e, se for maior, oferece a atualizacao.
#
# Antes disso, o app apontava para https://emuladores.pythonanywhere.com/app_version,
# uma rota que responde 404: a checagem sempre falhava e ninguem nunca era
# avisado de versao nova. O JSON era so IMPRESSO no fim deste script para ser
# colado a mao naquela rota - passo manual que nunca aconteceu. Agora o proprio
# script publica o anuncio ao lado do APK, entao ele nao tem como dessincronizar
# do binario que esta no ar (mesma logica do ARMSX2, rgs/ps2/version.json).
#
# Formato: "apkUrls" mapeia ABI -> URL (o app escolhe pela Build.SUPPORTED_ABIS),
# com "apkSha256"/"apkSizes" paralelos. Os campos legados "apkUrl"/"sha256"/"size"
# apontam para o arm64 e existem para clientes antigos que so sabem ler isso.
# Os mapas sao paralelos de proposito (e nao objetos aninhados dentro de apkUrls):
# o parser ja instalado em campo le apkUrls[abi] como string, e um objeto
# aninhado viraria uma URL-lixo na mao dele.
$apkSha256 = @{}
$apkSizes  = @{}
foreach ($abi in $AbiMap.Keys) {
    $apkSha256[$abi] = (Get-FileHash -LiteralPath $DistApks[$abi] -Algorithm SHA256).Hash.ToLower()
    $apkSizes[$abi]  = (Get-Item -LiteralPath $DistApks[$abi]).Length
}

# $VERSION_JSON_NAME / $versionJsonFile / $versionJsonUrl: resolvidos antes do bump.
$versionPayload = [ordered]@{
    versionCode = [int]$VERSION_CODE
    versionName = $VERSION_NAME
    channel     = $UPDATE_CHANNEL
    apkUrl      = $r2PublicUrls["arm64-v8a"]
    sha256      = $apkSha256["arm64-v8a"]
    size        = [long]$apkSizes["arm64-v8a"]
    apkUrls     = [ordered]@{
        "arm64-v8a"   = $r2PublicUrls["arm64-v8a"]
        "armeabi-v7a" = $r2PublicUrls["armeabi-v7a"]
    }
    apkSha256   = [ordered]@{
        "arm64-v8a"   = $apkSha256["arm64-v8a"]
        "armeabi-v7a" = $apkSha256["armeabi-v7a"]
    }
    apkSizes    = [ordered]@{
        "arm64-v8a"   = [long]$apkSizes["arm64-v8a"]
        "armeabi-v7a" = [long]$apkSizes["armeabi-v7a"]
    }
} | ConvertTo-Json -Depth 5
$versionPayload | Out-File -FilePath $versionJsonFile -Encoding ascii -Force

# Sidecar de hash por ABI, do link FIXO (sobe no passo 5): deixa o suporte
# descartar download corrompido em segundos.
$shaFiles = @{}
foreach ($abi in $AbiMap.Keys) {
    $apkName  = $r2FixedNames[$abi]
    $shaPath  = Join-Path $DIST_DIR "$apkName.sha256"
    "$($apkSha256[$abi])  $apkName" | Out-File -FilePath $shaPath -Encoding ascii -Force
    $shaFiles[$abi] = $shaPath
}

# Preenchido se o passo 5 (links fixos) falhar: o anuncio ja esta no ar e certo,
# entao o script segue ate o resumo e o lembrete de commit e so no fim sai 1.
$fixedLinksError = $null

# ─── STEP 3: R2 UPLOAD (caminho versionado) ──
if (-not $SkipR2) {
    Print-Step "PASSO 3/5: Upload para R2 (caminho versionado, o que o anuncio aponta)"

    if (-not $cfg) {
        throw "Credenciais R2 nao encontradas. Defina R2_* no build.properties, crie r2-config.json (veja r2-config.example.json), ou garanta que $GODSEND_R2_CONFIG existe."
    }
    if ($usingGodsendFallback) {
        Write-Host "Sem R2_* local: usando credenciais do GODSend (mesmo bucket 'versions')." -ForegroundColor Yellow
        Write-Host "  $GODSEND_R2_CONFIG" -ForegroundColor Yellow
    }

    foreach ($field in @('accessKeyId', 'secretAccessKey', 'endpoint', 'bucket')) {
        if (-not $cfg.$field) {
            throw "Config R2 faltando campo obrigatorio: $field"
        }
    }

    $rclone = Find-Rclone
    $dest = ":s3:$($cfg.bucket)/$R2_FOLDER"
    $s3Flags = @(
        "--s3-provider=Cloudflare",
        "--s3-endpoint=$($cfg.endpoint)",
        "--s3-no-check-bucket"
    )

    # Daqui ate o anuncio, NADA escreve no nome fixo nem no version.json: o anuncio
    # no ar continua apontando para o objeto dele, intacto. Qualquer throw neste
    # passo deixa so um objeto versionado orfao, que nenhum anuncio cita.
    # [[2026-11-20-publicacao-sobrescreve-apk-antes-do-anuncio]]
    foreach ($abi in $AbiMap.Keys) {
        $localFile = $DistApks[$abi]
        $remoteName = $r2VersionedNames[$abi]
        Write-Host "Enviando $(Split-Path $localFile -Leaf) -> bucket '$($cfg.bucket)/$R2_FOLDER/$remoteName'..." -ForegroundColor Yellow
        Invoke-R2Rclone $rclone $cfg copyto $localFile "$dest/$remoteName" @s3Flags --progress
        if ($LASTEXITCODE -ne 0) {
            throw "rclone copyto falhou ($abi -> $remoteName) com exit code $LASTEXITCODE"
        }
    }

    # Verification
    Write-Host ""
    Write-Host "Verificando transferencia..." -ForegroundColor Yellow

    $remoteEntries = Invoke-R2Rclone $rclone $cfg lsjson $dest @s3Flags | ConvertFrom-Json
    $remoteByName = @{}
    foreach ($e in $remoteEntries) {
        if (-not $e.IsDir) { $remoteByName[$e.Name] = $e.Size }
    }

    foreach ($abi in $AbiMap.Keys) {
        $fileName = $r2VersionedNames[$abi]
        $localSize = (Get-Item -LiteralPath $DistApks[$abi]).Length
        if (-not $remoteByName.ContainsKey($fileName)) {
            throw "VERIFICACAO FALHOU: $fileName nao encontrado no remoto."
        }
        $remoteSize = $remoteByName[$fileName]
        if ($remoteSize -ne $localSize) {
            throw "VERIFICACAO FALHOU: tamanho diferente para $fileName (local: $localSize bytes, remoto: $remoteSize bytes)"
        }
        Write-Host "  OK: $fileName ($localSize bytes)" -ForegroundColor Green
    }
    Write-Host "Verificacao passou." -ForegroundColor Green

    # ─── Purga do cache de borda (URLs versionadas) ──
    # Objeto novo raramente esta em cache, mas a URL e exatamente a que o app e a
    # verificacao abaixo buscam: purgar custa uma chamada. Precisa de
    # CF_API_TOKEN e CF_ZONE_ID no build.properties. A permissao no token e de
    # ZONA: "Cache" -> acao "Purge"; token com escopo de conta inteira nem
    # enxerga essa permissao e falha com erro 10000.
    Write-Host ""
    $purgeUrls = @()
    foreach ($abi in $AbiMap.Keys) { $purgeUrls += $r2PublicUrls[$abi] }
    if (Purge-EdgeCache $purgeUrls) { Start-Sleep -Seconds 5 }

    # ─── Verificacao pela URL PUBLICA ───────────────
    # A verificacao acima fala com o R2 pela API S3 e PULA o cache de borda:
    # ela pode passar enquanto o cliente ainda recebe outra coisa. Esta aqui e
    # a unica que prova o que o usuario final baixa, na URL que vai no anuncio.
    # Custa ~200 MB de download por publicacao (os dois APKs); use
    # -SkipPublicVerify pra pular.
    if ($SkipPublicVerify) {
        Write-Host ""
        Write-Host "Verificacao pela URL publica: SKIPPED (-SkipPublicVerify)" -ForegroundColor Yellow
    } else {
        Write-Host ""
        Write-Host "Verificando pela URL publica versionada (o que o cliente recebera)..." -ForegroundColor Yellow
        [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
        $savedProgress = $ProgressPreference
        $ProgressPreference = 'SilentlyContinue'
        try {
            foreach ($abi in $AbiMap.Keys) {
                $localSha = $apkSha256[$abi]
                $localSize = $apkSizes[$abi]

                $probe = Join-Path $env:TEMP "lemuroid-publish-probe-$($AbiMap[$abi]).apk"
                try {
                    Invoke-WebRequest -Uri $r2PublicUrls[$abi] -OutFile $probe -TimeoutSec 600 -Headers @{ 'Cache-Control' = 'no-cache' }
                } catch {
                    throw @"
VERIFICACAO FALHOU: nao foi possivel baixar a URL publica de $abi.
  url:  $($r2PublicUrls[$abi])
  erro: $($_.Exception.Message)
Nada foi anunciado: o version.json no ar e o link fixo continuam como estavam.
Objeto recem-enviado ainda nao servido costuma ser propagacao do R2/borda:
espere alguns minutos e repita.
"@
                }
                $probeSha = (Get-FileHash -LiteralPath $probe -Algorithm SHA256).Hash.ToLower()
                $probeSize = (Get-Item -LiteralPath $probe).Length
                Remove-Item $probe -Force -ErrorAction SilentlyContinue

                if ($probeSha -ne $localSha) {
                    throw @"
VERIFICACAO FALHOU: a URL publica de $abi entregou bytes DIFERENTES do publicado.
  esperado: $localSha ($localSize bytes)
  recebido: $probeSha ($probeSize bytes)
  url:      $($r2PublicUrls[$abi])
O app baixaria a versao errada. Nada foi anunciado: o version.json no ar e o
link fixo continuam como estavam. Purgue o cache do Cloudflare para
$publicBase/$R2_FOLDER/* e repita.
"@
                }
                Write-Host "  OK: $($DeviceLabel[$abi]) entrega os bytes certos ($probeSize bytes)" -ForegroundColor Green
            }
        } finally {
            $ProgressPreference = $savedProgress
        }
    }

    Write-Host ""
    Write-Host "APKs versionados no ar e verificados." -ForegroundColor Green

    # ─── STEP 4: ANUNCIO DA VERSAO ──────────────────
    # E este arquivo que dispara a atualizacao em todos os apps instalados. So vai
    # ao ar depois que os APKs versionados subiram, foram conferidos pela API S3 E
    # provados pela URL publica - assim nenhum cliente ve "versao nova" apontando
    # para bytes que ainda nao estao servidos corretamente. Depois dele so vem o
    # passo 5 (links fixos), que nenhum anuncio cita.
    Print-Step "PASSO 4/5: Anuncio da versao ($VERSION_JSON_NAME)"

    Write-Host "Conteudo:" -ForegroundColor Yellow
    Write-Host $versionPayload -ForegroundColor White
    Write-Host ""

    # TTL curto: o app pede no-cache, mas isso limita quanto tempo um cache
    # intermediario pode segurar o anuncio da versao nova.
    $jsonHeaders = @(
        "--header-upload=Content-Type: application/json; charset=utf-8",
        "--header-upload=Cache-Control: max-age=300"
    )
    Invoke-R2Rclone $rclone $cfg copyto $versionJsonFile "$dest/$VERSION_JSON_NAME" @s3Flags @jsonHeaders
    if ($LASTEXITCODE -ne 0) {
        throw "rclone copyto falhou no $VERSION_JSON_NAME (exit code $LASTEXITCODE)"
    }

    $jsonEntries = Invoke-R2Rclone $rclone $cfg lsjson $dest @s3Flags | ConvertFrom-Json
    $liveJson = $jsonEntries | Where-Object { -not $_.IsDir -and $_.Name -eq $VERSION_JSON_NAME } | Select-Object -First 1
    if (-not $liveJson) {
        throw "VERIFICACAO FALHOU: $VERSION_JSON_NAME nao encontrado no remoto apos o upload."
    }
    Write-Host "  OK: $VERSION_JSON_NAME publicado ($($liveJson.Size) bytes)" -ForegroundColor Green

    # --- CONTRATO DE PUBLICACAO ---
    # Daqui em diante a versao esta no ar. O gancho roda AQUI, e nao no fim: a purga e a conferencia
    # publica logo abaixo ainda podem lancar, e a tag e os problemas conhecidos nao podem depender delas.
    # Tag publicado/<versao>, gerador do pipeline-global, problemas_corrigidos.py do DSG. Nunca lanca.
    # Demanda 2026-12-10-build-and-upload-cumpre-o-contrato-de-publicacao.
    Print-Step "CONTRATO DE PUBLICACAO: tag publicado/$VERSION_NAME e problemas conhecidos"
    $null = Complete-PublishContract -RepoRoot $PROJECT_ROOT -VersionName $VERSION_NAME -Commit $publishCommit
    $global:LASTEXITCODE = 0

    Write-Host ""
    if (Purge-EdgeCache @($versionJsonUrl)) { Start-Sleep -Seconds 5 }

    # Confere o anuncio pela URL publica - e exatamente o GET que o app faz.
    # Um JSON velho aqui significa que ninguem sera avisado da versao nova.
    Write-Host ""
    Write-Host "Verificando o anuncio pela URL publica..." -ForegroundColor Yellow
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    try {
        $publicJson = Invoke-RestMethod -Uri $versionJsonUrl -TimeoutSec 60 -Headers @{ 'Cache-Control' = 'no-cache' }
        if ([int]$publicJson.versionCode -ne [int]$VERSION_CODE) {
            throw "VERIFICACAO FALHOU: $VERSION_JSON_NAME publico anuncia versionCode $($publicJson.versionCode), esperado $VERSION_CODE"
        }
        if ($publicJson.sha256 -ne $apkSha256["arm64-v8a"]) {
            throw "VERIFICACAO FALHOU: $VERSION_JSON_NAME publico anuncia sha256 $($publicJson.sha256), esperado $($apkSha256['arm64-v8a'])"
        }
        # O anuncio tem de apontar para os objetos versionados DESTA publicacao (os
        # que o passo 3 verificou), nunca para o nome fixo.
        if ($publicJson.apkUrl -ne $r2PublicUrls["arm64-v8a"]) {
            throw "VERIFICACAO FALHOU: $VERSION_JSON_NAME publico anuncia apkUrl $($publicJson.apkUrl), esperado $($r2PublicUrls['arm64-v8a'])"
        }
        foreach ($abi in $AbiMap.Keys) {
            if ($publicJson.apkUrls.$abi -ne $r2PublicUrls[$abi]) {
                throw "VERIFICACAO FALHOU: $VERSION_JSON_NAME publico anuncia apkUrls[$abi] $($publicJson.apkUrls.$abi), esperado $($r2PublicUrls[$abi])"
            }
        }
        Write-Host "  OK: o app vera a versao $($publicJson.versionName) (code $($publicJson.versionCode))" -ForegroundColor Green
    } catch [System.Net.WebException] {
        throw "VERIFICACAO FALHOU: nao foi possivel ler $versionJsonUrl - $($_.Exception.Message)"
    }

    # ─── STEP 5: LINKS FIXOS ────────────────────────
    # [[2026-11-20-publicacao-sobrescreve-apk-antes-do-anuncio]]: o nome fixo
    # (retro-game-system-<abi>.apk, o link que o suporte manda no WhatsApp) so e
    # tocado DEPOIS do anuncio verificado. Nenhum anuncio aponta para ele, entao
    # falhar aqui deixa o link manual desatualizado, nunca a atualizacao in-app
    # quebrada. Por isso o erro nao lanca: vai para $fixedLinksError, o resumo e o
    # lembrete de commit rodam (o anuncio JA esta no ar) e o script sai 1 no fim.
    Print-Step "PASSO 5/5: Links fixos (download manual do suporte)"
    try {
        $txtHeaders = @(
            "--header-upload=Content-Type: text/plain; charset=utf-8",
            "--header-upload=Cache-Control: max-age=300"
        )
        foreach ($abi in $AbiMap.Keys) {
            $fixedName = $r2FixedNames[$abi]
            # Copia dentro do bucket a partir do versionado: o link fixo recebe
            # exatamente os bytes ja verificados, sem segundo upload.
            Write-Host "Copiando $($r2VersionedNames[$abi]) -> $fixedName (dentro do bucket)..." -ForegroundColor Yellow
            Invoke-R2Rclone $rclone $cfg copyto "$dest/$($r2VersionedNames[$abi])" "$dest/$fixedName" @s3Flags
            if ($LASTEXITCODE -ne 0) {
                throw "rclone copyto falhou ($($r2VersionedNames[$abi]) -> $fixedName) com exit code $LASTEXITCODE"
            }
            # Sidecar .sha256 do link fixo, depois do APK que ele descreve.
            $shaName = "$fixedName.sha256"
            Invoke-R2Rclone $rclone $cfg copyto $shaFiles[$abi] "$dest/$shaName" @s3Flags @txtHeaders
            if ($LASTEXITCODE -ne 0) {
                throw "rclone copyto falhou no sidecar $shaName (exit code $LASTEXITCODE)"
            }
            Write-Host "  OK: $fixedName + $shaName" -ForegroundColor Green
        }

        $fixedEntries = Invoke-R2Rclone $rclone $cfg lsjson $dest @s3Flags | ConvertFrom-Json
        $fixedByName = @{}
        foreach ($e in $fixedEntries) {
            if (-not $e.IsDir) { $fixedByName[$e.Name] = $e.Size }
        }
        foreach ($abi in $AbiMap.Keys) {
            $fixedName = $r2FixedNames[$abi]
            if (-not $fixedByName.ContainsKey($fixedName)) {
                throw "VERIFICACAO FALHOU: $fixedName nao encontrado no remoto."
            }
            if ($fixedByName[$fixedName] -ne $apkSizes[$abi]) {
                throw "VERIFICACAO FALHOU: tamanho diferente para $fixedName (local: $($apkSizes[$abi]) bytes, remoto: $($fixedByName[$fixedName]) bytes)"
            }
        }

        # Sem a purga o link que circula com os clientes continua entregando o
        # APK da versao anterior por tempo indeterminado.
        Write-Host ""
        $purgeUrls = @()
        foreach ($abi in $AbiMap.Keys) { $purgeUrls += $r2BareUrls[$abi] }
        if (Purge-EdgeCache $purgeUrls) { Start-Sleep -Seconds 5 }

        # Link fixo velho na borda nao quebra nada no app: so AVISO, como sempre foi.
        if (-not $SkipPublicVerify) {
            Write-Host ""
            Write-Host "Conferindo o link manual pela URL publica..." -ForegroundColor Yellow
            $savedProgress = $ProgressPreference
            $ProgressPreference = 'SilentlyContinue'
            try {
                foreach ($abi in $AbiMap.Keys) {
                    try {
                        $bare = Join-Path $env:TEMP "lemuroid-publish-bare-$($AbiMap[$abi]).apk"
                        Invoke-WebRequest -Uri $r2BareUrls[$abi] -OutFile $bare -TimeoutSec 600
                        $bareSha = (Get-FileHash -LiteralPath $bare -Algorithm SHA256).Hash.ToLower()
                        Remove-Item $bare -Force -ErrorAction SilentlyContinue
                        if ($bareSha -ne $apkSha256[$abi]) {
                            Write-Host "  AVISO: o link manual de $abi ainda serve a versao anterior (cache de borda)." -ForegroundColor Yellow
                            Write-Host "         $($r2BareUrls[$abi])" -ForegroundColor Yellow
                            Write-Host "         Purgue o cache no painel Cloudflare para o link manual atualizar." -ForegroundColor Yellow
                        } else {
                            Write-Host "  OK: link manual de $($DeviceLabel[$abi]) com a versao nova" -ForegroundColor Green
                        }
                    } catch {
                        Write-Host "  AVISO: nao foi possivel conferir o link manual de ${abi}: $($_.Exception.Message)" -ForegroundColor Yellow
                    }
                }
            } finally {
                $ProgressPreference = $savedProgress
            }
        }
        Write-Host ""
        Write-Host "Links fixos atualizados." -ForegroundColor Green
    } catch {
        $fixedLinksError = $_.Exception.Message
        Write-Host ""
        Write-Host "==================================================" -ForegroundColor Red
        Write-Host "  PASSO 5 FALHOU: anuncio OK; link manual desatualizado" -ForegroundColor Red
        Write-Host "==================================================" -ForegroundColor Red
        Write-Host "  Erro: $fixedLinksError" -ForegroundColor Red
        Write-Host "  A atualizacao pelo app NAO foi afetada: o $VERSION_JSON_NAME no ar aponta para os" -ForegroundColor Yellow
        Write-Host "  APKs versionados desta publicacao, ja verificados." -ForegroundColor Yellow
        Write-Host "  O link fixo (o que o suporte manda) pode continuar com a versao anterior:" -ForegroundColor Yellow
        foreach ($abi in $AbiMap.Keys) { Write-Host "    $($r2BareUrls[$abi])" -ForegroundColor Yellow }
        Write-Host "  Para refazer (republica o mesmo binario; a trava de versao aceita):" -ForegroundColor Yellow
        Write-Host "    .\build-and-upload.ps1 -SkipBuild -SkipHF" -ForegroundColor Yellow
        Write-Host "==================================================" -ForegroundColor Red
    }

    # ─── LIMPEZA: APKs versionados antigos ──────────
    # Cada publicacao cria dois objetos novos (~364 MB) e nada os apagava. Ficam a
    # versao atual e a que estava anunciada antes dela (quem esta no meio do download).
    # Regra e motivos: Get-ApkRetentionPlan (publish-guard.ps1) e
    # docs/backlog/2026-12-01-retencao-apks-versionados-r2.md.
    # Le os anuncios pela API S3, nao pela URL publica (cache de borda). Na duvida nao
    # apaga nada. Falha aqui e so AVISO: a publicacao ja terminou e esta certa.
    Print-Step "LIMPEZA: APKs versionados antigos no R2"
    if ($fixedLinksError) {
        Write-Host "PULADA: o passo 5 falhou. Nada foi apagado." -ForegroundColor Yellow
    } else {
        try {
            $cleanEntries = Invoke-R2Rclone $rclone $cfg lsjson $dest @s3Flags | ConvertFrom-Json
            if ($LASTEXITCODE -ne 0) { throw "rclone lsjson falhou com exit code $LASTEXITCODE" }
            $cleanNames = @($cleanEntries | Where-Object { -not $_.IsDir } | ForEach-Object { [string]$_.Name })

            # rclone cat de objeto inexistente sai 0 com saida vazia: o exit code nao basta,
            # quem recusa o anuncio vazio e o Get-ApkRetentionPlan.
            $cleanAnnouncements = @{}
            foreach ($name in @($cleanNames | Where-Object { $_ -like 'version*.json' })) {
                $text = (Invoke-R2Rclone $rclone $cfg cat "$dest/$name" @s3Flags) -join "`n"
                if ($LASTEXITCODE -ne 0) { throw "rclone cat falhou em $name com exit code $LASTEXITCODE" }
                $cleanAnnouncements[$name] = $text
            }

            $plan = Get-ApkRetentionPlan -RemoteNames $cleanNames -CurrentCode ([int]$VERSION_CODE) `
                -Previous $announcedVersion -AnnouncementName $VERSION_JSON_NAME -Announcements $cleanAnnouncements
            if ($plan.Reason) {
                Write-Host "Nada a apagar: $($plan.Reason)." -ForegroundColor Yellow
            } elseif ($plan.Delete.Count -eq 0) {
                Write-Host "Nada a apagar: nenhum APK sobrando abaixo da versao $($announcedVersion.versionCode)." -ForegroundColor Green
            } else {
                Write-Host "Mantidas: $VERSION_CODE (atual) e $($announcedVersion.versionCode) (anterior)." -ForegroundColor White
                foreach ($name in $plan.Delete) {
                    # deletefile apaga um unico objeto, pelo nome exato.
                    Invoke-R2Rclone $rclone $cfg deletefile "$dest/$name" @s3Flags
                    if ($LASTEXITCODE -ne 0) { throw "rclone deletefile falhou em $name com exit code $LASTEXITCODE" }
                    Write-Host "  apagado: $name" -ForegroundColor Green
                }

                $afterEntries = Invoke-R2Rclone $rclone $cfg lsjson $dest @s3Flags | ConvertFrom-Json
                if ($LASTEXITCODE -ne 0) { throw "rclone lsjson (conferencia) falhou com exit code $LASTEXITCODE" }
                $afterNames = @($afterEntries | Where-Object { -not $_.IsDir } | ForEach-Object { [string]$_.Name })
                $left = @($plan.Delete | Where-Object { $afterNames -contains $_ })
                if ($left.Count -gt 0) { throw "continuam no R2 depois de apagados: $($left -join ', ')" }
                Write-Host "Limpeza conferida: $($plan.Delete.Count) APK(s) apagado(s)." -ForegroundColor Green
            }
        } catch {
            Write-Host "AVISO: limpeza dos APKs antigos nao concluida: $($_.Exception.Message)" -ForegroundColor Yellow
            Write-Host "  A publicacao esta completa. A proxima publicacao tenta a limpeza de novo." -ForegroundColor Yellow
        }
    }
} else {
    Print-Step "PASSO 3/5: Upload para R2 (SKIPPED)"
    Print-Step "PASSO 4/5: Anuncio da versao (SKIPPED)"
    Print-Step "PASSO 5/5: Links fixos (SKIPPED)"
    Write-Host "Sem o upload do $VERSION_JSON_NAME nenhum usuario e avisado desta versao." -ForegroundColor Yellow
    Write-Host "Gerado localmente em: $versionJsonFile" -ForegroundColor Yellow
}

# ─── SUMMARY ────────────────────────────────────────
Print-Step "RESUMO" "Green"

Write-Host "Versao: $VERSION_NAME (code $VERSION_CODE)" -ForegroundColor Green
Write-Host ""

if (-not $SkipHF) {
    Write-Host "HuggingFace (versionado):" -ForegroundColor Cyan
    foreach ($abi in $AbiMap.Keys) {
        Write-Host "  $($DeviceLabel[$abi]): $($hfUrls[$abi])" -ForegroundColor Cyan
    }
}

Write-Host ""
Write-Host "R2 (versionado) - APK para o qual o anuncio aponta:" -ForegroundColor Cyan
foreach ($abi in $AbiMap.Keys) {
    Write-Host "  $($DeviceLabel[$abi]): $($r2PublicUrls[$abi])" -ForegroundColor Cyan
}

Write-Host ""
Write-Host "R2 (distribuicao) - link para download manual:" -ForegroundColor Cyan
foreach ($abi in $AbiMap.Keys) {
    Write-Host "  $($DeviceLabel[$abi]): $($r2BareUrls[$abi])" -ForegroundColor Cyan
}
if ($fixedLinksError) {
    Write-Host "  DESATUALIZADO: o passo 5 falhou (ver abaixo)." -ForegroundColor Red
}

Write-Host ""
Write-Host "Anuncio da versao (o que o app le para se atualizar):" -ForegroundColor Cyan
Write-Host "  $versionJsonUrl" -ForegroundColor Cyan
if (-not $SkipR2) {
    Write-Host "  Todo usuario em versao anterior a $VERSION_NAME sera avisado na proxima abertura." -ForegroundColor Green
} else {
    Write-Host "  NAO publicado (-SkipR2): ninguem sera avisado desta versao." -ForegroundColor Yellow
}

# Lembrete de commit/push do bump (demanda 2026-11-20-publicacao-manual-sem-commit-versao-duplicada):
# bump publicado sem commit se perde para outra arvore, que repete o versionCode. So depois do
# anuncio (sem -SkipR2); sem git cada consulta vira $null, nunca throw. A tag ja foi posta pelo
# contrato de publicacao, logo depois do anuncio.
if (-not $SkipR2) {
    $gitBranch = $null; $gitDirty = $true
    if (Get-Command git -ErrorAction SilentlyContinue) {
        $savedEap = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        try {
            $out = & git -C $PROJECT_ROOT rev-parse --abbrev-ref HEAD 2>$null
            if ($LASTEXITCODE -eq 0 -and $out) { $gitBranch = ([string]$out).Trim() }
            $out = & git -C $PROJECT_ROOT status --porcelain -- lemuroid-app/build.gradle.kts 2>$null
            if ($LASTEXITCODE -eq 0) { $gitDirty = [bool]$out }
        } catch {
            # sem git utilizavel: o lembrete mostra todos os comandos
        } finally {
            $ErrorActionPreference = $savedEap
        }
    }
    $reminder = Get-PublishCommitReminder -VersionName $VERSION_NAME -Branch $gitBranch -GradleDirty $gitDirty
    Write-Host ""
    if ($reminder.Pending) {
        Write-Host "==================================================" -ForegroundColor Red
        Write-Host "  FALTA COMMITAR A VERSAO PUBLICADA ($VERSION_NAME)" -ForegroundColor Red
        Write-Host "==================================================" -ForegroundColor Red
        foreach ($line in $reminder.Lines) { Write-Host $line -ForegroundColor Yellow }
        Write-Host "==================================================" -ForegroundColor Red
    } else {
        foreach ($line in $reminder.Lines) { Write-Host $line -ForegroundColor Green }
    }
}

Write-Host ""
if ($fixedLinksError) {
    # Sai != 0 para o dono ver; o anuncio esta no ar e certo (passo 4 verificado).
    Write-Host "PUBLICACAO INCOMPLETA: anuncio OK; link manual desatualizado." -ForegroundColor Red
    Write-Host "  Erro no passo 5: $fixedLinksError" -ForegroundColor Red
    Write-Host "  Para refazer os links fixos: .\build-and-upload.ps1 -SkipBuild -SkipHF" -ForegroundColor Yellow
    exit 1
}
Write-Host "Todos os passos concluidos com sucesso!" -ForegroundColor Green
