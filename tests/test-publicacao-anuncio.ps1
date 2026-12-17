<#
.SYNOPSIS
Harness offline da publicacao: roda o build-and-upload.ps1 REAL contra um bucket R2 falso (pasta local)
e confere que o anuncio (version-harness.json) sempre bate com o APK para o qual aponta.

.DESCRIPTION
Demanda: 2026-11-20-publicacao-sobrescreve-apk-antes-do-anuncio. Invariante conferida em todo cenario,
depois de sucesso OU de falha no meio da publicacao:

  para cada ABI, o objeto para o qual o version-harness.json do bucket aponta (apkUrls[abi], e o par
  legado apkUrl) tem exatamente o apkSizes[abi]/apkSha256[abi] anunciados (legado: size/sha256).

Isolamento (nada toca o R2/Cloudflare de producao):
  - cada cenario monta uma raiz nova em $env:TEMP com copias do build-and-upload.ps1, build-env.ps1,
    publish-guard.ps1, lemuroid-app\build.gradle.kts (versionCode/versionName reescritos para os do APK), dist\*.apk e um
    build.properties com R2 falso (endpoint 127.0.0.1:9, chave "fake", bucket "fakebucket"), sem
    CF_API_TOKEN/CF_ZONE_ID (a purga so avisa) e sem HF_TOKEN;
  - o script roda num powershell filho com -SkipBuild -SkipHF, APP_UPDATE_CHANNEL=harness e o PATH
    comecando por <raiz>\bin, onde esta o rclone falso (tests\fake-rclone.ps1 copiado como rclone.ps1);
  - o "cache de borda" e um python -m http.server em 127.0.0.1, servindo o proprio bucket (cache
    coerente) ou uma copia dele tirada antes do script (cache servindo bytes antigos);
  - o harness falha o cenario se o log do rclone falso estiver vazio ou se o script nao tiver
    resolvido o rclone para o falso.

Cenarios:
  cache-velho         servidor serve a copia velha do bucket (o incidente de 2026-11-20 15:59 UTC);
                      esperado: script sai != 0, invariante vale, anuncio e links fixos da semente intactos.
  falha-upload-armv7  o rclone falso falha na chamada que contem "armv7"; esperado: script != 0, invariante,
                      anuncio e links fixos intactos.
  sucesso             sem falha; esperado: exit 0, invariante, o json anuncia o versionCode dos APKs nas URLs
                      versionadas (retro-game-system-<abi>-<code>.apk), o link fixo retro-game-system-<abi>.apk
                      (+ .sha256) tem os bytes novos, e no log do rclone: versionados < json < nomes fixos.
  falha-link-fixo     o rclone falha ao gravar o nome fixo do armv7 (passo 5, depois do anuncio); esperado:
                      script != 0 com "anuncio OK; link manual desatualizado", invariante, anuncio novo.
  skip-r2             -SkipR2; esperado: exit 0, rclone nunca chamado, bucket intacto, dist\version-harness.json
                      com as URLs versionadas.
  limpeza             bucket com APKs versionados antigos e outro canal (version-beta.json); esperado: so somem os
                      abaixo da versao anunciada na semente que nenhum anuncio cita, depois da ultima escrita.
  limpeza-anuncio-invalido, limpeza-falha-ler
                      o anuncio do outro canal e invalido ou nao pode ser lido; esperado: exit 0 com AVISO e
                      nenhum deletefile.
  limpeza-falha-apagar  o rclone falha num deletefile; esperado: exit 0 com AVISO e nada indevido apagado.
  (no falha-link-fixo tambem ha APKs antigos: a limpeza tem de ser pulada)
  contrato            a raiz e um repositorio git (origin --bare descartavel) e o build deixou o registro
                      dist\retro-game-system-arm64.apk.commit; esperado: exit 0, tag publicado/<versionName> no
                      commit do registro, enviada ao origin, e gerador e verificacao falsos chamados depois do
                      version-harness.json e antes dos nomes fixos (demanda
                      2026-12-10-build-and-upload-cumpre-o-contrato-de-publicacao).

Contrato de publicacao em todos os cenarios: USERPROFILE do filho aponta para <raiz>\home, onde estao o
pipeline.py e o problemas_corrigidos.py falsos (registram no log do rclone com o resultado GANCHO); as skills
reais nunca rodam. Sem repositorio git (todos menos o contrato) o gancho so avisa que o commit e desconhecido.

Saida: uma linha PASS/FAIL por cenario com o motivo; exit 0 so se todos passarem.

.PARAMETER ApkArm64
APK arm64-v8a a publicar (padrao: o APK debug da lane).

.PARAMETER ApkArmv7
APK armeabi-v7a a publicar (padrao: o APK debug da lane).

.PARAMETER Cenario
Roda so este cenario.

.PARAMETER ManterRaiz
Nao apaga a raiz temporaria de cada cenario (para inspecao).

.EXAMPLE
./tests/test-publicacao-anuncio.ps1
.EXAMPLE
./tests/test-publicacao-anuncio.ps1 -Cenario cache-velho -ManterRaiz
#>
[CmdletBinding()]
param(
    [string]$ApkArm64 = '',
    [string]$ApkArmv7 = '',
    [string]$Cenario = '',
    [switch]$ManterRaiz
)

$ErrorActionPreference = 'Stop'
# $PSScriptRoot fica vazio nos defaults do param() no Windows PowerShell 5.1: os padroes sao resolvidos aqui.
$repoRoot = [IO.Path]::GetFullPath("$PSScriptRoot/..")
$debugApkDir = Join-Path $repoRoot 'lemuroid-app\build\outputs\apk\freeBundle\debug'
if (-not $ApkArm64) { $ApkArm64 = Join-Path $debugApkDir 'lemuroid-app-free-bundle-arm64-v8a-debug.apk' }
if (-not $ApkArmv7) { $ApkArmv7 = Join-Path $debugApkDir 'lemuroid-app-free-bundle-armeabi-v7a-debug.apk' }
$fakeRcloneSrc = Join-Path $PSScriptRoot 'fake-rclone.ps1'
$R2Folder = 'RetroGameSystem'
$Channel = 'harness'
$JsonName = "version-$Channel.json"
$AbiMap = [ordered]@{ 'arm64-v8a' = 'arm64'; 'armeabi-v7a' = 'armv7' }
$TimeoutScriptSec = 900

# Cada cenario:
#   Servir        pasta que o servidor HTTP serve ('bucket' ou 'cdn-velho')
#   FalharEm      valor de FAKE_RCLONE_FALHAR_EM ($null = sem falha)
#   Saida         'falha' (exit != 0) ou 'sucesso' (exit 0)
#   ArgsExtras    parametros a mais para o build-and-upload.ps1
#   UsaR2         $false = o script nao pode chamar o rclone (-SkipR2)
#   Anuncio       'novo' = o json do bucket anuncia o versionCode dos APKs com URLs versionadas
#                 (retro-game-system-<abi>-<code>.apk); 'semente' = o json do bucket nao mudou; $null = nao confere
#   LinksFixos    'novos' = retro-game-system-<abi>.apk (+ .sha256) com os bytes novos; 'semente' = intactos; $null
#   Mensagem      texto que tem de aparecer na saida do script ($null = nenhum)
#   ConfereOrdem  no log do rclone falso: uploads versionados < version-harness.json < escritas nos nomes fixos
#   BucketIntacto nenhum arquivo do bucket mudou
#   DistJson      dist\version-harness.json gerado com URLs versionadas e sha/tamanho dos APKs
#   OutroCanal    poe no bucket APKs versionados antigos e um version-beta.json 'valido' ou 'invalido'
#   Limpeza       'apaga', 'nada' ou 'parcial' (ver Test-Limpeza); so com OutroCanal
#   Gancho        contrato de publicacao: 'nao' (nao roda), 'sem-commit' (roda e avisa, sem tag nem scripts) ou
#                 'tag' (raiz com git: tag no commit do registro, enviada, gerador e verificacao chamados na ordem)
# A invariante (anuncio do bucket bate com o objeto para o qual aponta) e conferida em todos.
$Cenarios = [ordered]@{
    'cache-velho' = @{
        Descricao = 'cache de borda servindo os bytes antigos (incidente 2026-11-20)'
        Servir = 'cdn-velho'; FalharEm = $null; Saida = 'falha'; ArgsExtras = @(); UsaR2 = $true
        Anuncio = 'semente'; LinksFixos = 'semente'; Mensagem = $null; ConfereOrdem = $false; BucketIntacto = $false; DistJson = $false; Gancho = 'nao'
    }
    'falha-upload-armv7' = @{
        Descricao = 'rclone falha no upload do armv7, depois do arm64'
        Servir = 'bucket'; FalharEm = 'armv7'; Saida = 'falha'; ArgsExtras = @(); UsaR2 = $true
        Anuncio = 'semente'; LinksFixos = 'semente'; Mensagem = $null; ConfereOrdem = $false; BucketIntacto = $false; DistJson = $false; Gancho = 'nao'
    }
    'sucesso' = @{
        Descricao = 'publicacao completa, cache coerente'
        Servir = 'bucket'; FalharEm = $null; Saida = 'sucesso'; ArgsExtras = @(); UsaR2 = $true
        Anuncio = 'novo'; LinksFixos = 'novos'; Mensagem = $null; ConfereOrdem = $true; BucketIntacto = $false; DistJson = $false; Gancho = 'sem-commit'
    }
    # A injecao tem a barra do caminho remoto de proposito: "retro-game-system-armv7.apk" sozinho casaria tambem a
    # ORIGEM do upload versionado (dist\retro-game-system-armv7.apk) e a falha cairia no passo 3, nao no link fixo.
    'falha-link-fixo' = @{
        Descricao = 'rclone falha ao gravar o link fixo do armv7, depois do anuncio'
        Servir = 'bucket'; FalharEm = "$R2Folder/retro-game-system-armv7.apk"; Saida = 'falha'; ArgsExtras = @(); UsaR2 = $true
        Anuncio = 'novo'; LinksFixos = $null; Mensagem = 'anuncio OK; link manual desatualizado'; ConfereOrdem = $false
        BucketIntacto = $false; DistJson = $false; OutroCanal = 'valido'; Limpeza = 'nada'; Gancho = 'sem-commit'
    }
    'skip-r2' = @{
        Descricao = '-SkipR2: so gera o json local, o bucket nao muda'
        Servir = 'bucket'; FalharEm = $null; Saida = 'sucesso'; ArgsExtras = @('-SkipR2'); UsaR2 = $false
        Anuncio = 'semente'; LinksFixos = 'semente'; Mensagem = $null; ConfereOrdem = $false; BucketIntacto = $true; DistJson = $true; Gancho = 'nao'
    }
    'limpeza' = @{
        Descricao = 'apaga so os APKs abaixo da versao que estava anunciada e que nenhum canal cita'
        Servir = 'bucket'; FalharEm = $null; Saida = 'sucesso'; ArgsExtras = @(); UsaR2 = $true
        Anuncio = 'novo'; LinksFixos = 'novos'; Mensagem = 'Limpeza conferida: 4 APK(s)'; ConfereOrdem = $true
        BucketIntacto = $false; DistJson = $false; OutroCanal = 'valido'; Limpeza = 'apaga'; Gancho = 'sem-commit'
    }
    'limpeza-anuncio-invalido' = @{
        Descricao = 'anuncio de outro canal invalido: nada e apagado'
        Servir = 'bucket'; FalharEm = $null; Saida = 'sucesso'; ArgsExtras = @(); UsaR2 = $true
        Anuncio = 'novo'; LinksFixos = 'novos'; Mensagem = 'AVISO: limpeza dos APKs antigos nao concluida'; ConfereOrdem = $false
        BucketIntacto = $false; DistJson = $false; OutroCanal = 'invalido'; Limpeza = 'nada'; Gancho = 'sem-commit'
    }
    'limpeza-falha-ler' = @{
        Descricao = 'rclone falha ao ler o anuncio de outro canal: nada e apagado'
        Servir = 'bucket'; FalharEm = 'version-beta.json'; Saida = 'sucesso'; ArgsExtras = @(); UsaR2 = $true
        Anuncio = 'novo'; LinksFixos = 'novos'; Mensagem = 'AVISO: limpeza dos APKs antigos nao concluida'; ConfereOrdem = $false
        BucketIntacto = $false; DistJson = $false; OutroCanal = 'valido'; Limpeza = 'nada'; Gancho = 'sem-commit'
    }
    # {code-2} vira o versionCode dos APKs menos 2 (so conhecido depois do aapt2).
    'limpeza-falha-apagar' = @{
        Descricao = 'rclone falha ao apagar um APK: so aviso, exit 0'
        Servir = 'bucket'; FalharEm = 'retro-game-system-armv7-{code-2}.apk'; Saida = 'sucesso'; ArgsExtras = @(); UsaR2 = $true
        Anuncio = 'novo'; LinksFixos = 'novos'; Mensagem = 'AVISO: limpeza dos APKs antigos nao concluida'; ConfereOrdem = $false
        BucketIntacto = $false; DistJson = $false; OutroCanal = 'valido'; Limpeza = 'parcial'; Gancho = 'sem-commit'
    }
    'contrato' = @{
        Descricao = 'raiz com git e registro do build: tag, gerador e verificacao depois do anuncio'
        Servir = 'bucket'; FalharEm = $null; Saida = 'sucesso'; ArgsExtras = @(); UsaR2 = $true
        Anuncio = 'novo'; LinksFixos = 'novos'; Mensagem = $null; ConfereOrdem = $true; BucketIntacto = $false; DistJson = $false
        Git = $true; Gancho = 'tag'
    }
}

if ($Cenario -and -not $Cenarios.Contains($Cenario)) {
    throw "Cenario desconhecido: '$Cenario'. Validos: $($Cenarios.Keys -join ', ')"
}

# --- Pre-requisitos ---
. (Join-Path $repoRoot 'build-env.ps1')
Initialize-BuildEnv | Out-Null

$Apks = [ordered]@{}
foreach ($par in @(@('arm64-v8a', $ApkArm64), @('armeabi-v7a', $ApkArmv7))) {
    if (-not (Test-Path -LiteralPath $par[1] -PathType Leaf)) {
        throw "APK $($par[0]) nao encontrado: $($par[1]) (rode o build da lane ou passe -ApkArm64/-ApkArmv7)"
    }
    $Apks[$par[0]] = (Resolve-Path -LiteralPath $par[1]).ProviderPath
}

# Mesma busca do build-and-upload.ps1 (gate do versionCode): o harness precisa do code para o gradle e a semente.
$aapt = Get-ChildItem -Path (Join-Path $env:LOCALAPPDATA 'Android\Sdk\build-tools'), `
                            "$env:ANDROID_HOME\build-tools", "$env:ANDROID_SDK_ROOT\build-tools" `
                     -Filter 'aapt2.exe' -Recurse -ErrorAction SilentlyContinue |
        Sort-Object FullName | Select-Object -Last 1 -ExpandProperty FullName
if (-not $aapt) { throw 'aapt2.exe nao encontrado (ANDROID_HOME/ANDROID_SDK_ROOT)' }

$ApkInfo = @{}
foreach ($abi in $Apks.Keys) {
    $badging = & $aapt dump badging $Apks[$abi] 2>$null
    $line = $badging | Select-String -Pattern "^package: name='([^']+)' versionCode='(\d+)' versionName='([^']*)'"
    if (-not $line) { throw "Nao consegui ler o versionCode de $($Apks[$abi])" }
    $ApkInfo[$abi] = @{
        Code   = [int]$line.Matches[0].Groups[2].Value
        Name   = $line.Matches[0].Groups[3].Value
        Sha256 = (Get-FileHash -LiteralPath $Apks[$abi] -Algorithm SHA256).Hash.ToLower()
        Size   = (Get-Item -LiteralPath $Apks[$abi]).Length
    }
}
if ($ApkInfo['arm64-v8a'].Code -ne $ApkInfo['armeabi-v7a'].Code) {
    throw "Os dois APKs tem versionCode diferente ($($ApkInfo['arm64-v8a'].Code) x $($ApkInfo['armeabi-v7a'].Code))"
}
$ApkCode = $ApkInfo['arm64-v8a'].Code
$ApkName = $ApkInfo['arm64-v8a'].Name
foreach ($c in $Cenarios.Values) {
    if ($c.FalharEm) { $c.FalharEm = $c.FalharEm.Replace('{code-2}', [string]($ApkCode - 2)) }
}

$python = Get-Command python -CommandType Application -ErrorAction SilentlyContinue |
    Where-Object { $_.Source -notlike '*\WindowsApps\*' } | Select-Object -First 1 -ExpandProperty Source
if (-not $python) { throw 'python nao encontrado no PATH (o servidor HTTP local usa python -m http.server)' }

# --- Helpers ---
function Get-Sha256([string]$Path) { (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash.ToLower() }

function Get-FreePort {
    $l = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback, 0)
    $l.Start()
    try { return $l.LocalEndpoint.Port } finally { $l.Stop() }
}

function Write-Utf8NoBom([string]$Path, [string]$Text) {
    [System.IO.File]::WriteAllText($Path, $Text, (New-Object System.Text.UTF8Encoding($false)))
}

function New-RandomFile([string]$Path, [int]$Size) {
    $bytes = New-Object byte[] $Size
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    [System.IO.File]::WriteAllBytes($Path, $bytes)
}

# Monta a raiz temporaria do cenario e devolve um objeto com os caminhos e a URL publica.
function New-HarnessRoot([string]$Nome, [string]$FalharEm, [bool]$Git = $false) {
    # O nome do cenario NAO entra no caminho: FAKE_RCLONE_FALHAR_EM casa com qualquer argumento, e
    # "falha-upload-armv7" no caminho da raiz faria a falha cair ja no upload do arm64.
    $raiz = Join-Path $env:TEMP ("lemuroid-harness-publicacao-" + [guid]::NewGuid().ToString('N').Substring(0, 8))
    if ($FalharEm -and $raiz.Contains($FalharEm)) { throw "a raiz $raiz contem o texto da falha injetada '$FalharEm'" }
    $bucketFolder = Join-Path $raiz "bucket\$R2Folder"
    foreach ($d in @($raiz, (Join-Path $raiz 'lemuroid-app'), (Join-Path $raiz 'dist'), $bucketFolder,
                     (Join-Path $raiz 'bin'), (Join-Path $raiz 'tmp'))) {
        New-Item -ItemType Directory -Force -Path $d | Out-Null
    }
    $port = Get-FreePort
    $publicBase = "http://127.0.0.1:$port"

    Copy-Item -LiteralPath (Join-Path $repoRoot 'build-and-upload.ps1') -Destination $raiz
    Copy-Item -LiteralPath (Join-Path $repoRoot 'build-env.ps1') -Destination $raiz
    # Dot-source do build-and-upload.ps1 (trava de versao, TASK-0011); sem ele o script morre na linha do ". ".
    Copy-Item -LiteralPath (Join-Path $repoRoot 'publish-guard.ps1') -Destination $raiz
    Copy-Item -LiteralPath $fakeRcloneSrc -Destination (Join-Path $raiz 'bin\rclone.ps1')

    # O script confere o versionCode do build.gradle.kts contra o do APK (aapt2): reescreve para o do APK.
    # -SkipBuild pula o bump, entao este arquivo nao muda durante o cenario.
    $gradle = [System.IO.File]::ReadAllText((Join-Path $repoRoot 'lemuroid-app\build.gradle.kts'))
    $gradle = [regex]::Replace($gradle, '(?m)^(\s*versionCode\s*=\s*)\d+', "`${1}$ApkCode", 1)
    $gradle = [regex]::Replace($gradle, '(?m)^(\s*versionName\s*=\s*)"[^"]*"', "`${1}`"$ApkName`"", 1)
    Write-Utf8NoBom (Join-Path $raiz 'lemuroid-app\build.gradle.kts') $gradle

    foreach ($abi in $AbiMap.Keys) {
        Copy-Item -LiteralPath $Apks[$abi] -Destination (Join-Path $raiz "dist\retro-game-system-$($AbiMap[$abi]).apk")
    }

    # R2 falso. Sem CF_API_TOKEN/CF_ZONE_ID (Purge-EdgeCache so avisa) e sem HF_TOKEN.
    Write-Utf8NoBom (Join-Path $raiz 'build.properties') (@(
        'R2_ACCESS_KEY_ID=fake'
        'R2_SECRET_ACCESS_KEY=fake'
        'R2_ENDPOINT=http://127.0.0.1:9'
        'R2_BUCKET=fakebucket'
        "R2_PUBLIC_URL=$publicBase"
    ) -join "`r`n")

    # Semente = producao como esta hoje: versao anterior (code - 1) publicada nos caminhos fixos,
    # com bytes distintos dos APKs novos, sidecars e o anuncio no formato que o script gera.
    $prevCode = $ApkCode - 1
    $seed = @{}
    $tamanho = 4096
    foreach ($abi in $AbiMap.Keys) {
        $nome = "retro-game-system-$($AbiMap[$abi]).apk"
        $arq = Join-Path $bucketFolder $nome
        New-RandomFile $arq $tamanho
        $tamanho += 1024
        $sha = Get-Sha256 $arq
        Write-Utf8NoBom "$arq.sha256" "$sha  $nome`r`n"
        $seed[$abi] = @{ Url = "$publicBase/$R2Folder/$($nome)?v=$prevCode"; Sha256 = $sha; Size = (Get-Item -LiteralPath $arq).Length }
    }
    $seedJson = [ordered]@{
        versionCode = $prevCode
        versionName = 'semente'
        channel     = $Channel
        apkUrl      = $seed['arm64-v8a'].Url
        sha256      = $seed['arm64-v8a'].Sha256
        size        = [long]$seed['arm64-v8a'].Size
        apkUrls     = [ordered]@{ 'arm64-v8a' = $seed['arm64-v8a'].Url; 'armeabi-v7a' = $seed['armeabi-v7a'].Url }
        apkSha256   = [ordered]@{ 'arm64-v8a' = $seed['arm64-v8a'].Sha256; 'armeabi-v7a' = $seed['armeabi-v7a'].Sha256 }
        apkSizes    = [ordered]@{ 'arm64-v8a' = [long]$seed['arm64-v8a'].Size; 'armeabi-v7a' = [long]$seed['armeabi-v7a'].Size }
    } | ConvertTo-Json -Depth 5
    Write-Utf8NoBom (Join-Path $bucketFolder $JsonName) $seedJson

    # "Cache de borda" velho: copia do bucket ANTES de o script rodar.
    Copy-Item -LiteralPath (Join-Path $raiz 'bucket') -Destination (Join-Path $raiz 'cdn-velho') -Recurse

    # Contrato de publicacao: $HOME do filho = <raiz>\home, com o gerador e a verificacao falsos. Cada um so
    # registra a chamada no log do rclone (resultado GANCHO) e sai 0: as skills reais nunca rodam aqui.
    $falso = @'
import os, sys
with open(os.environ["FAKE_RCLONE_LOG"], "a", encoding="utf-8") as f:
    f.write("00:00:00.000\tGANCHO\t" + " | ".join([os.path.basename(sys.argv[0])] + sys.argv[1:]) + "\n")
'@
    foreach ($rel in @('pipeline-global\scripts\pipeline.py', 'problemas-corrigidos\scripts\problemas_corrigidos.py')) {
        $arq = Join-Path $raiz "home\.claude\skills\$rel"
        New-Item -ItemType Directory -Force -Path (Split-Path -Parent $arq) | Out-Null
        Write-Utf8NoBom $arq $falso
    }

    $commit = $null
    if ($Git) {
        # Raiz como repositorio, com origin --bare descartavel: a tag nunca sai da pasta temporaria.
        Write-Utf8NoBom (Join-Path $raiz '.gitignore') ((@('/bucket/', '/cdn-velho/', '/dist/', '/tmp/', '/bin/', '/home/',
            '/origin.git/', '*.log', 'build.properties') -join "`n") + "`n")
        $runGit = {
            $saved = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
            try { $o = & git -C $raiz @args 2>&1 } finally { $ErrorActionPreference = $saved }
            if ($LASTEXITCODE -ne 0) { throw "git $($args -join ' '): $o" }
            return $o
        }
        & $runGit init -q | Out-Null
        & $runGit init -q --bare (Join-Path $raiz 'origin.git') | Out-Null
        & $runGit config user.name harness | Out-Null
        & $runGit config user.email harness@example.invalid | Out-Null
        & $runGit remote add origin (Join-Path $raiz 'origin.git') | Out-Null
        & $runGit add -A | Out-Null
        & $runGit commit -q -m harness | Out-Null
        $commit = ([string](& $runGit rev-parse HEAD)).Trim()
        # O que o build grava ao lado do APK (Save-PublishBuildRecord): commit e sha256 do arm64.
        $arm64 = Join-Path $raiz 'dist\retro-game-system-arm64.apk'
        Write-Utf8NoBom "$arm64.commit" "$commit $(Get-Sha256 $arm64)`n"
    }

    return [PSCustomObject]@{
        Commit = $commit
        Raiz = $raiz; Port = $port; PublicBase = $publicBase
        Bucket = Join-Path $raiz 'bucket'; BucketFolder = $bucketFolder
        RcloneLog = Join-Path $raiz 'rclone.log'; FakeRclone = Join-Path $raiz 'bin\rclone.ps1'
        Seed = $seed
    }
}

function Start-HttpServer([string]$Dir, [int]$Port, [string]$Raiz) {
    $p = Start-Process -FilePath $python -PassThru -NoNewWindow `
        -ArgumentList @('-I', '-m', 'http.server', "$Port", '--bind', '127.0.0.1', '--directory', "`"$Dir`"") `
        -RedirectStandardOutput (Join-Path $Raiz 'http.out.log') -RedirectStandardError (Join-Path $Raiz 'http.err.log')
    $limite = (Get-Date).AddSeconds(15)
    while ((Get-Date) -lt $limite) {
        if ($p.HasExited) { throw "servidor HTTP saiu com codigo $($p.ExitCode) (ver $Raiz\http.err.log)" }
        $c = New-Object System.Net.Sockets.TcpClient
        try { $c.Connect('127.0.0.1', $Port); return $p } catch { Start-Sleep -Milliseconds 200 } finally { $c.Close() }
    }
    Stop-Process -Id $p.Id -Force -ErrorAction SilentlyContinue
    throw "servidor HTTP nao abriu a porta $Port em 15 s"
}

function Stop-HttpServer($Proc) {
    if ($Proc -and -not $Proc.HasExited) {
        Stop-Process -Id $Proc.Id -Force -ErrorAction SilentlyContinue
        [void]$Proc.WaitForExit(10000)
    }
}

# Roda o build-and-upload.ps1 da raiz num powershell filho. Devolve o exit code.
function Invoke-PublishScript($H, $Cfg) {
    $envVars = [ordered]@{
        Path                   = "$($H.Raiz)\bin;$env:Path"
        APP_UPDATE_CHANNEL     = $Channel
        FAKE_RCLONE_BUCKET_DIR = $H.Bucket
        FAKE_RCLONE_BUCKET     = 'fakebucket'
        FAKE_RCLONE_LOG        = $H.RcloneLog
        FAKE_RCLONE_FALHAR_EM  = $Cfg.FalharEm
        TEMP                   = Join-Path $H.Raiz 'tmp'
        TMP                    = Join-Path $H.Raiz 'tmp'
        HF_TOKEN               = $null
        # $HOME do filho: skills falsas do contrato de publicacao. GIT_* de um hook apontariam para o repo real.
        USERPROFILE            = Join-Path $H.Raiz 'home'
        GIT_DIR                = $null
        GIT_WORK_TREE          = $null
        GIT_INDEX_FILE         = $null
    }
    $salvas = @{}
    foreach ($k in $envVars.Keys) { $salvas[$k] = [Environment]::GetEnvironmentVariable($k, 'Process') }
    try {
        foreach ($k in $envVars.Keys) { [Environment]::SetEnvironmentVariable($k, $envVars[$k], 'Process') }
        $argList = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', "`"$($H.Raiz)\build-and-upload.ps1`"",
                     '-SkipBuild', '-SkipHF') + @($Cfg.ArgsExtras)
        $p = Start-Process -FilePath 'powershell.exe' -ArgumentList $argList -PassThru -NoNewWindow `
            -WorkingDirectory $H.Raiz `
            -RedirectStandardOutput (Join-Path $H.Raiz 'script.out.log') `
            -RedirectStandardError (Join-Path $H.Raiz 'script.err.log')
        $null = $p.Handle   # sem isto o ExitCode volta vazio no Windows PowerShell 5.1
    } finally {
        foreach ($k in $salvas.Keys) { [Environment]::SetEnvironmentVariable($k, $salvas[$k], 'Process') }
    }
    if (-not $p.WaitForExit($TimeoutScriptSec * 1000)) {
        Stop-Process -Id $p.Id -Force -ErrorAction SilentlyContinue
        throw "build-and-upload.ps1 nao terminou em $TimeoutScriptSec s"
    }
    $p.WaitForExit()
    return $p.ExitCode
}

# A invariante. Devolve a lista de divergencias (vazia = vale).
function Test-AnuncioCoerente($H) {
    $erros = @()
    $jsonPath = Join-Path $H.BucketFolder $JsonName
    if (-not (Test-Path -LiteralPath $jsonPath)) { return @("$JsonName ausente no bucket") }
    $json = Get-Content -LiteralPath $jsonPath -Raw | ConvertFrom-Json
    $alvos = @()
    foreach ($abi in $AbiMap.Keys) {
        $alvos += @{ Rotulo = "apkUrls[$abi]"; Url = $json.apkUrls.$abi; Sha = $json.apkSha256.$abi; Size = $json.apkSizes.$abi }
    }
    $alvos += @{ Rotulo = 'apkUrl (legado)'; Url = $json.apkUrl; Sha = $json.sha256; Size = $json.size }
    foreach ($a in $alvos) {
        if (-not $a.Url -or -not $a.Sha -or $null -eq $a.Size) {
            $erros += "$($a.Rotulo): anuncio incompleto (url='$($a.Url)' sha='$($a.Sha)' size='$($a.Size)')"
            continue
        }
        $semQuery = ([string]$a.Url).Split('?')[0]
        $prefixo = "$($H.PublicBase)/"
        if (-not $semQuery.StartsWith($prefixo)) {
            $erros += "$($a.Rotulo): URL fora do bucket: $($a.Url)"
            continue
        }
        $local = $H.Bucket
        foreach ($parte in ($semQuery.Substring($prefixo.Length) -split '/' | Where-Object { $_ -ne '' })) {
            $local = Join-Path $local ([Uri]::UnescapeDataString($parte))
        }
        $anunciado = "$(([string]$a.Sha).ToLower()) ($($a.Size) B)"
        if (-not (Test-Path -LiteralPath $local -PathType Leaf)) {
            $erros += "$($a.Rotulo) -> $($semQuery.Substring($prefixo.Length)): anunciado $anunciado | encontrado: AUSENTE"
            continue
        }
        $sha = Get-Sha256 $local
        $size = (Get-Item -LiteralPath $local).Length
        if ($sha -ne ([string]$a.Sha).ToLower() -or [long]$size -ne [long]$a.Size) {
            $erros += "$($a.Rotulo) -> $($semQuery.Substring($prefixo.Length)): anunciado $anunciado | encontrado $sha ($size B)"
        }
    }
    return $erros
}

# Link fixo (o que o suporte manda) e sidecar: $Esperado = 'novos' (bytes dos APKs) ou 'semente' (intactos).
function Test-LinksFixos($H, [string]$Esperado) {
    $erros = @()
    foreach ($abi in $AbiMap.Keys) {
        $alvo = if ($Esperado -eq 'novos') { $ApkInfo[$abi].Sha256 } else { $H.Seed[$abi].Sha256 }
        $rotulo = if ($Esperado -eq 'novos') { 'APK novo' } else { 'semente' }
        $nome = "retro-game-system-$($AbiMap[$abi]).apk"
        $arq = Join-Path $H.BucketFolder $nome
        if (-not (Test-Path -LiteralPath $arq)) { $erros += "$($nome): ausente"; continue }
        $sha = Get-Sha256 $arq
        if ($sha -ne $alvo) { $erros += "$($nome): $sha, esperado $alvo ($rotulo)" }
        $side = "$arq.sha256"
        if (-not (Test-Path -LiteralPath $side)) { $erros += "$nome.sha256: ausente"; continue }
        $sideSha = ((Get-Content -LiteralPath $side -Raw).Trim() -split '\s+')[0].ToLower()
        if ($sideSha -ne $alvo) { $erros += "$nome.sha256: $sideSha, esperado $alvo ($rotulo)" }
    }
    return $erros
}

# Caminho relativo -> sha256 de todo arquivo sob $Dir.
function Get-DirSnapshot([string]$Dir) {
    $snap = @{}
    $base = (Resolve-Path -LiteralPath $Dir).ProviderPath.TrimEnd('\') + '\'
    foreach ($f in (Get-ChildItem -LiteralPath $Dir -Recurse -File)) {
        $snap[$f.FullName.Substring($base.Length)] = Get-Sha256 $f.FullName
    }
    return $snap
}

function Compare-DirSnapshot($Antes, $Depois) {
    $erros = @()
    foreach ($k in $Antes.Keys) {
        if (-not $Depois.ContainsKey($k)) { $erros += "$($k): apagado" }
        elseif ($Depois[$k] -ne $Antes[$k]) { $erros += "$($k): mudou ($($Antes[$k]) -> $($Depois[$k]))" }
    }
    foreach ($k in $Depois.Keys) { if (-not $Antes.ContainsKey($k)) { $erros += "$($k): criado" } }
    return $erros
}

# URL versionada que o anuncio desta publicacao tem de usar (sem a query).
function Get-UrlVersionada($H, [string]$Abi) {
    return "$($H.PublicBase)/$R2Folder/retro-game-system-$($AbiMap[$Abi])-$ApkCode.apk"
}

# Anuncio (do bucket ou o gerado em dist\) e o desta publicacao: versionCode dos APKs, URLs versionadas e
# sha/tamanho dos APKs. A invariante confere os bytes; aqui se confere PARA ONDE ele aponta.
function Test-AnuncioNovo($H, [string]$JsonPath) {
    if (-not (Test-Path -LiteralPath $JsonPath)) { return @("$JsonPath ausente") }
    $json = Get-Content -LiteralPath $JsonPath -Raw | ConvertFrom-Json
    $erros = @()
    if ([int]$json.versionCode -ne $ApkCode) { $erros += "versionCode $($json.versionCode), esperado $ApkCode" }
    $pares = @()
    foreach ($abi in $AbiMap.Keys) {
        $pares += @{ Rotulo = "apkUrls[$abi]"; Abi = $abi; Url = $json.apkUrls.$abi; Sha = $json.apkSha256.$abi; Size = $json.apkSizes.$abi }
    }
    $pares += @{ Rotulo = 'apkUrl (legado)'; Abi = 'arm64-v8a'; Url = $json.apkUrl; Sha = $json.sha256; Size = $json.size }
    foreach ($p in $pares) {
        $esperada = Get-UrlVersionada $H $p.Abi
        $semQuery = ([string]$p.Url).Split('?')[0]
        if ($semQuery -ne $esperada) { $erros += "$($p.Rotulo) = '$($p.Url)', esperado '$esperada[?v=...]' (URL versionada)" }
        if (([string]$p.Sha).ToLower() -ne $ApkInfo[$p.Abi].Sha256) { $erros += "$($p.Rotulo): sha $($p.Sha), esperado $($ApkInfo[$p.Abi].Sha256)" }
        if ([long]$p.Size -ne [long]$ApkInfo[$p.Abi].Size) { $erros += "$($p.Rotulo): size $($p.Size), esperado $($ApkInfo[$p.Abi].Size)" }
    }
    return $erros
}

# Ordem das escritas no log do rclone falso: os dois uploads versionados antes do anuncio, e toda escrita no
# nome fixo (APK e .sha256) depois dele. Linha do log: hora <TAB> resultado <TAB> args separados por " | ".
function Test-OrdemEscritas($H) {
    $linhas = @(Get-UltimasLinhas $H.RcloneLog 100000)
    $versionados = @(); $json = @(); $fixos = @()
    for ($i = 0; $i -lt $linhas.Count; $i++) {
        $campos = $linhas[$i] -split "`t", 3
        if ($campos.Count -lt 3 -or $campos[1] -ne 'OK') { continue }
        $pos = @($campos[2] -split ' \| ' | Where-Object { -not $_.StartsWith('--') })
        if ($pos.Count -lt 3 -or $pos[0] -notin @('copy', 'copyto')) { continue }
        $destino = $pos[$pos.Count - 1]
        foreach ($abi in $AbiMap.Keys) {
            $s = $AbiMap[$abi]
            if ($destino.EndsWith("/retro-game-system-$s-$ApkCode.apk")) { $versionados += $i }
            if ($destino.EndsWith("/retro-game-system-$s.apk") -or $destino.EndsWith("/retro-game-system-$s.apk.sha256")) { $fixos += $i }
        }
        if ($destino.EndsWith("/$JsonName")) { $json += $i }
    }
    $erros = @()
    if ($versionados.Count -ne 2) { $erros += "uploads versionados no log: $($versionados.Count), esperado 2" }
    if ($json.Count -ne 1) { $erros += "escritas do $JsonName no log: $($json.Count), esperado 1" }
    if ($fixos.Count -ne 4) { $erros += "escritas nos nomes fixos (APK + .sha256) no log: $($fixos.Count), esperado 4" }
    if ($erros.Count -gt 0) { return $erros }
    $ultimoVersionado = ($versionados | Measure-Object -Maximum).Maximum
    $primeiroFixo = ($fixos | Measure-Object -Minimum).Minimum
    if ($ultimoVersionado -gt $json[0]) { $erros += "upload versionado (linha $($ultimoVersionado + 1)) DEPOIS do $JsonName (linha $($json[0] + 1))" }
    if ($primeiroFixo -lt $json[0]) { $erros += "escrita no nome fixo (linha $($primeiroFixo + 1)) ANTES do $JsonName (linha $($json[0] + 1))" }
    return $erros
}

function Get-UltimasLinhas([string]$Path, [int]$N) {
    if (-not (Test-Path -LiteralPath $Path)) { return @() }
    return @(Get-Content -LiteralPath $Path | Where-Object { $_.Trim() -ne '' } | Select-Object -Last $N)
}

# APKs versionados que ja estavam no bucket. Devolve os nomes que a limpeza pode apagar (code-3 e code-2).
# Ficam: code-1 (a anunciada na semente), code-4 (citado pelo version-beta.json), code+1 e nomes parecidos.
function Add-ApksAntigos($H, [string]$OutroCanal) {
    $apagaveis = @()
    $nomes = @("retro-game-system-arm64-$($ApkCode - 2).apk.sha256", "retro-game-system-x86-$($ApkCode - 2).apk",
               "outro-app-arm64-$($ApkCode - 2).apk", 'retro-game-system-arm64-antiga.apk')
    foreach ($s in $AbiMap.Values) {
        foreach ($d in @(-4, -1, 1)) { $nomes += "retro-game-system-$s-$($ApkCode + $d).apk" }
        foreach ($d in @(-3, -2)) { $apagaveis += "retro-game-system-$s-$($ApkCode + $d).apk" }
    }
    foreach ($n in ($nomes + $apagaveis)) { New-RandomFile (Join-Path $H.BucketFolder $n) 512 }

    $beta = '<html>erro</html>'
    if ($OutroCanal -eq 'valido') {
        $c = $ApkCode - 4
        $base = "$($H.PublicBase)/$R2Folder/retro-game-system"
        $beta = [ordered]@{
            versionCode = $c; versionName = 'beta'; channel = 'beta'; apkUrl = "$base-arm64-$c.apk?v=$c"
            apkUrls = [ordered]@{ 'arm64-v8a' = "$base-arm64-$c.apk?v=$c"; 'armeabi-v7a' = "$base-armv7-$c.apk?v=$c" }
        } | ConvertTo-Json -Depth 5
    }
    Write-Utf8NoBom (Join-Path $H.BucketFolder 'version-beta.json') $beta
    return $apagaveis
}

# $Modo: 'apaga' = sumiram exatamente os apagaveis; 'nada' = nada sumiu; 'parcial' = so apagaveis sumiram, e nao
# o da falha injetada. Tambem confere que toda chamada de deletefile veio depois da ultima escrita.
function Test-Limpeza($H, $Antes, [string[]]$Apagaveis, [string]$Modo, [string]$FalharEm) {
    $erros = @()
    $sumiram = @($Antes.Keys | Where-Object { -not (Test-Path -LiteralPath (Join-Path $H.Bucket $_)) } |
        ForEach-Object { Split-Path -Leaf $_ } | Sort-Object)
    $indevidos = @($sumiram | Where-Object { $Apagaveis -notcontains $_ })
    if ($indevidos.Count -gt 0) { $erros += "apagado sem poder: $($indevidos -join ', ')" }
    if ($Modo -eq 'nada' -and $sumiram.Count -gt 0) { $erros += "esperado nada apagado, sumiram: $($sumiram -join ', ')" }
    if ($Modo -eq 'apaga') {
        $ficaram = @($Apagaveis | Where-Object { $sumiram -notcontains $_ })
        if ($ficaram.Count -gt 0) { $erros += "deviam ter sido apagados: $($ficaram -join ', ')" }
    }
    if ($Modo -eq 'parcial' -and $sumiram -contains $FalharEm) { $erros += "$FalharEm sumiu apesar da falha injetada" }

    $ultimaEscrita = -1; $primeiroDelete = -1
    $linhas = @(Get-UltimasLinhas $H.RcloneLog 100000)
    for ($i = 0; $i -lt $linhas.Count; $i++) {
        $campos = $linhas[$i] -split "`t", 3
        if ($campos.Count -lt 3) { continue }
        $cmd = ($campos[2] -split ' \| ')[0]
        if ($cmd -in @('copy', 'copyto')) { $ultimaEscrita = $i }
        if ($cmd -eq 'deletefile' -and $primeiroDelete -lt 0) { $primeiroDelete = $i }
    }
    if ($Modo -eq 'nada' -and $primeiroDelete -ge 0) { $erros += 'deletefile foi chamado, esperado nenhuma vez' }
    if ($Modo -ne 'nada' -and $primeiroDelete -lt 0) { $erros += 'deletefile nao foi chamado' }
    if ($primeiroDelete -ge 0 -and $primeiroDelete -lt $ultimaEscrita) { $erros += 'deletefile ANTES da ultima escrita' }
    return $erros
}

function Invoke-Cenario([string]$Nome, $Cfg) {
    $H = $null
    $srv = $null
    $motivos = @()
    $exit = $null
    $antes = $null
    $apagaveis = @()
    try {
        $H = New-HarnessRoot $Nome $Cfg.FalharEm ([bool]$Cfg.Git)
        Write-Host "[$Nome] raiz: $($H.Raiz)" -ForegroundColor DarkGray
        if ($Cfg.OutroCanal) { $apagaveis = @(Add-ApksAntigos $H $Cfg.OutroCanal) }
        $antes = Get-DirSnapshot $H.Bucket   # so a semente (alguns KB)
        $servir = if ($Cfg.Servir -eq 'cdn-velho') { Join-Path $H.Raiz 'cdn-velho' } else { $H.Bucket }
        $srv = Start-HttpServer $servir $H.Port $H.Raiz
        $exit = Invoke-PublishScript $H $Cfg
    } catch {
        $motivos += "erro do harness: $($_.Exception.Message)"
    } finally {
        Stop-HttpServer $srv
    }

    if ($H -and $null -ne $exit) {
        $log = Get-UltimasLinhas $H.RcloneLog 100000
        $out = if (Test-Path -LiteralPath (Join-Path $H.Raiz 'script.out.log')) { Get-Content -LiteralPath (Join-Path $H.Raiz 'script.out.log') -Raw } else { '' }
        if ($null -eq $out) { $out = '' }
        if ($Cfg.UsaR2) {
            # Quem rodou foi o falso?
            if ($log.Count -eq 0) { $motivos += 'o rclone falso nao foi chamado (log vazio)' }
            if ($Cfg.FalharEm -and -not ($log | Where-Object { $_ -match "`tFALHA-INJETADA`t" })) {
                $motivos += "a falha injetada ('$($Cfg.FalharEm)') nao disparou: o cenario nao testou o que diz"
            }
            if (-not $out.Contains("rclone : $($H.FakeRclone)")) {
                $motivos += "o script nao resolveu o rclone para o falso ($($H.FakeRclone))"
            }
        } elseif ($log.Count -gt 0) {
            $motivos += "o rclone foi chamado $($log.Count) vez(es), esperado nenhuma (sem R2)"
        }

        if ($Cfg.Saida -eq 'sucesso' -and $exit -ne 0) { $motivos += "script saiu $exit, esperado 0" }
        if ($Cfg.Saida -eq 'falha' -and $exit -eq 0) { $motivos += 'script saiu 0, esperado != 0' }

        $div = @(Test-AnuncioCoerente $H)
        if ($div.Count -gt 0) {
            $motivos += 'invariante QUEBRADA: o anuncio nao bate com o objeto para o qual aponta'
            $motivos += @($div | ForEach-Object { "  $_" })
        }

        $jsonRel = "$R2Folder\$JsonName"
        if ($Cfg.Anuncio -eq 'novo') {
            $an = @(Test-AnuncioNovo $H (Join-Path $H.BucketFolder $JsonName))
            if ($an.Count -gt 0) {
                $motivos += 'o anuncio do bucket nao e o desta publicacao (versionCode/URL versionada/sha/tamanho):'
                $motivos += @($an | ForEach-Object { "  $_" })
            }
        } elseif ($Cfg.Anuncio -eq 'semente') {
            $jsonPath = Join-Path $H.BucketFolder $JsonName
            if (-not (Test-Path -LiteralPath $jsonPath) -or (Get-Sha256 $jsonPath) -ne $antes[$jsonRel]) {
                $motivos += "o $JsonName do bucket mudou; esperado o da semente (nada anunciado)"
            }
        }

        if ($Cfg.LinksFixos) {
            $fix = @(Test-LinksFixos $H $Cfg.LinksFixos)
            if ($fix.Count -gt 0) {
                $motivos += "link fixo diferente do esperado ($($Cfg.LinksFixos)):"
                $motivos += @($fix | ForEach-Object { "  $_" })
            }
        }

        if ($Cfg.Mensagem -and -not $out.Contains($Cfg.Mensagem)) {
            $motivos += "a saida do script nao traz '$($Cfg.Mensagem)'"
        }

        if ($Cfg.ConfereOrdem) {
            $ord = @(Test-OrdemEscritas $H)
            if ($ord.Count -gt 0) {
                $motivos += 'ordem das escritas no bucket errada:'
                $motivos += @($ord | ForEach-Object { "  $_" })
            }
        }

        if ($Cfg.Limpeza) {
            $lim = @(Test-Limpeza $H $antes $apagaveis $Cfg.Limpeza $Cfg.FalharEm)
            if ($lim.Count -gt 0) {
                $motivos += "limpeza diferente do esperado ($($Cfg.Limpeza)):"
                $motivos += @($lim | ForEach-Object { "  $_" })
            }
        }

        if ($Cfg.BucketIntacto) {
            $dif = @(Compare-DirSnapshot $antes (Get-DirSnapshot $H.Bucket))
            if ($dif.Count -gt 0) {
                $motivos += 'o bucket mudou:'
                $motivos += @($dif | ForEach-Object { "  $_" })
            }
        }

        $gancho = @($log | Where-Object { ($_ -split "`t", 3)[1] -eq 'GANCHO' })
        if ($Cfg.Gancho -eq 'nao') {
            if ($out.Contains('CONTRATO DE PUBLICACAO')) { $motivos += 'o contrato de publicacao rodou sem anuncio' }
            if ($gancho.Count -gt 0) { $motivos += "gerador/verificacao chamados sem anuncio: $($gancho -join ' || ')" }
        } elseif ($Cfg.Gancho -eq 'sem-commit') {
            if (-not $out.Contains('nao se sabe de que commit saiu este APK')) { $motivos += 'o contrato nao rodou ou nao avisou do commit desconhecido' }
            if ($gancho.Count -gt 0) { $motivos += "gerador/verificacao chamados sem tag: $($gancho -join ' || ')" }
        } elseif ($Cfg.Gancho -eq 'tag') {
            $tag = "publicado/$ApkName"
            $saved = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
            try {
                $tagCommit = ([string](& git -C $H.Raiz rev-parse -q --verify "refs/tags/$tag^{commit}" 2>$null)).Trim()
                $remota = [string](& git -C $H.Raiz ls-remote --tags origin $tag 2>$null)
            } finally { $ErrorActionPreference = $saved }
            if ($tagCommit -ne $H.Commit) { $motivos += "tag $tag em '$tagCommit', esperado o commit do registro $($H.Commit)" }
            if ($remota -notlike "*refs/tags/$tag*") { $motivos += "tag $tag nao chegou ao origin descartavel" }
            $linhas = @(Get-UltimasLinhas $H.RcloneLog 100000)
            $iGen = -1; $iProb = -1; $iJson = -1; $iFixo = -1
            for ($i = 0; $i -lt $linhas.Count; $i++) {
                $c = $linhas[$i] -split "`t", 3
                if ($c.Count -lt 3) { continue }
                if ($c[1] -eq 'GANCHO' -and $c[2] -like 'pipeline.py | gerar | --finalizacao | --projeto | *') { $iGen = $i }
                if ($c[1] -eq 'GANCHO' -and $c[2] -eq 'problemas_corrigidos.py | --executar | --gatilho | lemuroid') { $iProb = $i }
                if ($c[1] -eq 'OK' -and $c[2] -like "copyto | *$JsonName | *" -and $iJson -lt 0) { $iJson = $i }
                if ($c[1] -eq 'OK' -and $c[2] -like "copyto | *retro-game-system-arm64.apk | *" -and $iFixo -lt 0 -and $c[2] -like '*:s3:*:s3:*') { $iFixo = $i }
            }
            if ($iGen -lt 0 -or $iProb -lt 0) { $motivos += "gerador ($iGen) ou verificacao ($iProb) nao chamados com os argumentos do contrato: $($gancho -join ' || ')" }
            elseif (-not ($iJson -ge 0 -and $iJson -lt $iGen -and $iGen -lt $iProb -and ($iFixo -lt 0 -or $iProb -lt $iFixo))) {
                $motivos += "ordem errada: json=$iJson gerador=$iGen verificacao=$iProb link fixo=$iFixo"
            }
        }

        if ($Cfg.DistJson) {
            $dj = @(Test-AnuncioNovo $H (Join-Path $H.Raiz "dist\$JsonName"))
            if ($dj.Count -gt 0) {
                $motivos += "dist\$JsonName nao e o anuncio desta publicacao:"
                $motivos += @($dj | ForEach-Object { "  $_" })
            }
        }
    }

    $resultado = [PSCustomObject]@{ Nome = $Nome; Passou = ($motivos.Count -eq 0); Exit = $exit; Motivos = $motivos }
    $exitTxt = if ($null -eq $exit) { 'n/a' } else { $exit }
    if ($resultado.Passou) {
        Write-Host "PASS $Nome ($($Cfg.Descricao)): script exit $exitTxt, anuncio coerente" -ForegroundColor Green
    } else {
        Write-Host "FAIL $Nome ($($Cfg.Descricao)): script exit $exitTxt" -ForegroundColor Red
        foreach ($m in $motivos) { Write-Host "  $m" -ForegroundColor Red }
        if ($H) {
            $err = Get-UltimasLinhas (Join-Path $H.Raiz 'script.err.log') 6
            if ($err.Count -gt 0) {
                Write-Host '  ultimas linhas de erro do script:' -ForegroundColor DarkGray
                foreach ($l in $err) { Write-Host "    $l" -ForegroundColor DarkGray }
            }
        }
    }

    if ($H) {
        if ($ManterRaiz) {
            Write-Host "  raiz mantida: $($H.Raiz)" -ForegroundColor DarkGray
        } else {
            Remove-Item -LiteralPath $H.Raiz -Recurse -Force -ErrorAction SilentlyContinue
            if (Test-Path -LiteralPath $H.Raiz) { Write-Host "  AVISO: nao consegui apagar $($H.Raiz)" -ForegroundColor Yellow }
        }
    }
    return $resultado
}

# --- Execucao ---
Write-Host "APKs: versionCode $ApkCode ($ApkName)"
foreach ($abi in $Apks.Keys) { Write-Host "  $abi : $($ApkInfo[$abi].Sha256) ($($ApkInfo[$abi].Size) B)  $($Apks[$abi])" }
Write-Host ''

$nomes = if ($Cenario) { @($Cenario) } else { @($Cenarios.Keys) }
$resultados = @()
foreach ($n in $nomes) { $resultados += Invoke-Cenario $n $Cenarios[$n] }

$falhas = @($resultados | Where-Object { -not $_.Passou })
Write-Host ''
Write-Host "$($resultados.Count - $falhas.Count)/$($resultados.Count) cenario(s) passaram."
if ($falhas.Count -gt 0) { exit 1 }
exit 0
