# Trava de versao e retencao de APKs da publicacao. Dot-source no build-and-upload.ps1, como o build-env.ps1:
#     . (Join-Path $PROJECT_ROOT "publish-guard.ps1")
#
# Por que existe (demanda 2026-11-20-publicacao-manual-sem-commit-versao-duplicada): o
# build-and-upload.ps1 sobe o versionCode no build.gradle.kts e publica, mas nao commita o bump.
# Em 19/11 e 20/11/2026 duas arvores partiram do mesmo 267 e cada uma publicou a SUA 268 (bytes
# diferentes). O app compara so o versionCode: quem instalou a primeira 268 nunca seria avisado
# da segunda. A trava le o version.json que esta no ar ANTES do bump e recusa gerar um numero que
# nao passe dele.
#
# Arquivo so em ASCII de proposito: o Windows PowerShell 5.1 le .ps1 sem BOM como ANSI.

function ConvertFrom-AnnouncementJson {
    <#
    .SYNOPSIS
    Converte o texto do version.json no objeto da trava; lanca se o JSON nao serve.

    .DESCRIPTION
    Devolve [PSCustomObject] com versionCode ([int] > 0), versionName e sha256 (o do arm64, campo
    legado que o anuncio sempre traz). JSON invalido ou sem versionCode inteiro lanca: um anuncio
    que nao da para ler nao prova que o numero esta livre.
    #>
    param(
        [AllowEmptyString()][string]$Content,
        [string]$Url = ''
    )
    $text = if ($null -eq $Content) { '' } else { $Content.TrimStart([char]0xFEFF).Trim() }
    if (-not $text) {
        throw "Anuncio da versao vazio em ${Url}: nao da para saber qual versao esta no ar."
    }
    try {
        $json = $text | ConvertFrom-Json
    } catch {
        throw "Anuncio da versao em $Url nao e JSON valido ($($_.Exception.Message)); nao da para saber qual versao esta no ar."
    }
    $code = $null
    if ($json -and ($json.PSObject.Properties.Name -contains 'versionCode')) { $code = $json.versionCode }
    $isInteger = ($code -is [int]) -or ($code -is [long])
    if (-not $isInteger -or $code -le 0 -or $code -gt [int]::MaxValue) {
        throw "Anuncio da versao em $Url sem versionCode inteiro (veio: '$code'); nao da para saber qual versao esta no ar."
    }
    return [PSCustomObject]@{
        versionCode = [int]$code
        versionName = [string]$json.versionName
        sha256      = [string]$json.sha256
    }
}

function Get-AnnouncedVersion {
    <#
    .SYNOPSIS
    Le o version.json publico do canal. $null SO quando o servidor responde 404 (canal sem anuncio).

    .DESCRIPTION
    GET com cache-busting (?t=<ticks>) e Cache-Control: no-cache: o cache de borda segura o
    anuncio velho, e uma trava que le a versao anterior deixaria passar exatamente o numero que
    ja esta no ar. Qualquer falha que nao seja 404 (sem rede, DNS, 5xx, 403, JSON sem
    versionCode inteiro) LANCA: seguir as cegas reabre o bug, e sem rede a publicacao morreria
    adiante de qualquer jeito.

    O status vem do objeto de resposta, nunca do texto da mensagem (que muda com o idioma do
    Windows): no 5.1 e System.Net.WebException com .Response.StatusCode; no 7 e
    HttpResponseException com a mesma propriedade.
    #>
    param(
        [Parameter(Mandatory = $true)][string]$Url,
        [int]$TimeoutSec = 30
    )
    [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
    $sep = if ($Url.Contains('?')) { '&' } else { '?' }
    $fetchUrl = "$Url${sep}t=$([DateTime]::UtcNow.Ticks)"

    $savedProgress = $ProgressPreference
    $ProgressPreference = 'SilentlyContinue'
    try {
        $resp = Invoke-WebRequest -Uri $fetchUrl -UseBasicParsing -TimeoutSec $TimeoutSec `
            -Headers @{ 'Cache-Control' = 'no-cache'; 'Pragma' = 'no-cache' }
    } catch {
        $status = $null
        $response = $_.Exception.Response
        if ($null -ne $response) {
            try { $status = [int]$response.StatusCode } catch { $status = $null }
        }
        if ($status -eq 404) { return $null }
        $detail = if ($null -ne $status) { "HTTP $status" } else { $_.Exception.Message }
        throw "Nao foi possivel ler o anuncio da versao em $Url ($detail). A trava de versao precisa dele para nao repetir um versionCode ja publicado; confira a conexao e repita."
    } finally {
        $ProgressPreference = $savedProgress
    }

    $content = $resp.Content
    if ($content -is [byte[]]) { $content = [System.Text.Encoding]::UTF8.GetString($content) }
    return ConvertFrom-AnnouncementJson -Content $content -Url $Url
}

function Test-PublishVersionGate {
    <#
    .SYNOPSIS
    Funcao pura: $null = pode seguir; texto = motivo para abortar.

    .DESCRIPTION
    | Modo      | Anuncio | Regra                                                              |
    |-----------|---------|--------------------------------------------------------------------|
    | qualquer  | $null   | segue (canal sem anuncio; o chamador avisa)                        |
    | Bump      | existe  | TargetCode (ja com o +1) <= anunciado -> aborta                    |
    | NoBump    | existe  | TargetCode <= anunciado -> aborta (mesmo numero, bytes novos)      |
    | SkipBuild | existe  | < anunciado -> aborta; == anunciado so segue se DistSha == sha256  |
    |           |         | anunciado (republicacao do mesmo binario), senao aborta            |
    #>
    param(
        [Parameter(Mandatory = $true)][int]$TargetCode,
        [Parameter(Mandatory = $true)][ValidateSet('Bump', 'NoBump', 'SkipBuild')][string]$Mode,
        [AllowNull()]$Announced = $null,
        [AllowNull()][AllowEmptyString()][string]$DistSha = $null
    )
    if ($null -eq $Announced) { return $null }
    $live = [int]$Announced.versionCode

    switch ($Mode) {
        'Bump' {
            if ($TargetCode -le $live) {
                return "o bump geraria o versionCode $TargetCode, que nao passa do $live que ja esta no ar."
            }
        }
        'NoBump' {
            if ($TargetCode -le $live) {
                return "-NoBump recompilaria o versionCode $TargetCode, que nao passa do $live que ja esta no ar (mesmo numero com bytes novos e o que o app nunca oferece)."
            }
        }
        'SkipBuild' {
            if ($TargetCode -lt $live) {
                return "-SkipBuild publicaria o versionCode $TargetCode, abaixo do $live que ja esta no ar."
            }
            if ($TargetCode -eq $live) {
                $liveSha = [string]$Announced.sha256
                $sameBinary = $DistSha -and $liveSha -and ($DistSha.Trim().ToLowerInvariant() -eq $liveSha.Trim().ToLowerInvariant())
                if (-not $sameBinary) {
                    $shown = if ($DistSha) { $DistSha } else { '(sem dist\retro-game-system-arm64.apk)' }
                    return "-SkipBuild republicaria o versionCode $TargetCode, que ja esta no ar com OUTRO binario (anunciado sha256 $liveSha; dist\ arm64 $shown)."
                }
            }
        }
    }
    return $null
}

function Get-PublishCheckoutState {
    <#
    .SYNOPSIS
    Commit de partida e se o build.gradle.kts tem mudanca nao commitada, para a mensagem da trava.

    .DESCRIPTION
    Devolve 'desconhecido' quando nao ha git, quando RepoRoot nao e a raiz de um repositorio
    (copia de rascunho do script) ou quando o git falha. Nunca lanca: a mensagem de aborto nao
    pode virar outro erro.
    #>
    param(
        [Parameter(Mandatory = $true)][string]$RepoRoot,
        [string]$RelativeFile = 'lemuroid-app/build.gradle.kts'
    )
    $state = [PSCustomObject]@{ Commit = 'desconhecido'; FileDirty = 'desconhecido' }
    if (-not (Get-Command git -ErrorAction SilentlyContinue)) { return $state }

    # No 5.1, stderr de executavel nativo com EAP=Stop vira excecao; aqui erro de git e so "desconhecido".
    $savedEap = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $top = & git -C $RepoRoot rev-parse --show-toplevel 2>$null
        if ($LASTEXITCODE -ne 0 -or -not $top) { return $state }
        $topFull = [IO.Path]::GetFullPath(([string]$top).Trim()).TrimEnd('\', '/')
        $rootFull = [IO.Path]::GetFullPath($RepoRoot).TrimEnd('\', '/')
        if ($topFull -ne $rootFull) { return $state }   # -ne em string ja ignora caixa

        $head = & git -C $RepoRoot rev-parse --short HEAD 2>$null
        if ($LASTEXITCODE -eq 0 -and $head) { $state.Commit = ([string]$head).Trim() }

        $dirty = & git -C $RepoRoot status --porcelain -- $RelativeFile 2>$null
        if ($LASTEXITCODE -eq 0) { $state.FileDirty = if ($dirty) { 'sim' } else { 'nao' } }
    } catch {
        # fica 'desconhecido'
    } finally {
        $ErrorActionPreference = $savedEap
    }
    return $state
}

function Format-PublishGateMessage {
    <#
    .SYNOPSIS
    Texto do aborto: o que esta no ar, o que seria gerado, de onde o script partiu e o que fazer.
    #>
    param(
        [Parameter(Mandatory = $true)][string]$Reason,
        [Parameter(Mandatory = $true)]$Announced,
        [Parameter(Mandatory = $true)][string]$AnnouncementUrl,
        [Parameter(Mandatory = $true)][int]$TargetCode,
        [string]$TargetName = '',
        [Parameter(Mandatory = $true)][ValidateSet('Bump', 'NoBump', 'SkipBuild')][string]$Mode,
        [string]$Commit = 'desconhecido',
        [string]$FileDirty = 'desconhecido'
    )
    $liveCode = [int]$Announced.versionCode
    $liveName = [string]$Announced.versionName
    $todo = switch ($Mode) {
        'Bump' {
            "O bump da versao no ar nao esta neste checkout: traga o commit 'chore(versao): publicado/$liveName' (git pull),`n" +
            "ou edite o versionCode de lemuroid-app/build.gradle.kts para $liveCode ou mais (o bump soma 1)`n" +
            "e passe -VersionName com um nome acima de $liveName."
        }
        'NoBump' {
            "Rode sem -NoBump depois de trazer o commit 'chore(versao): publicado/$liveName' (git pull),`n" +
            "ou edite lemuroid-app/build.gradle.kts para um versionCode acima de $liveCode e um versionName acima de $liveName."
        }
        'SkipBuild' {
            "dist\ nao tem o binario que esta no ar com esse numero. Rode sem -SkipBuild (com o bump) para`n" +
            "publicar uma versao acima de $liveCode; se o .kts estiver para tras, traga antes o commit 'chore(versao): publicado/$liveName'."
        }
    }
    $target = if ($TargetName) { "versionCode $TargetCode ($TargetName)" } else { "versionCode $TargetCode" }
    return @"
TRAVA DE VERSAO: $Reason
  no ar:                  versionCode $liveCode ($liveName) em $AnnouncementUrl
  seria gerada/publicada: $target
  commit de partida:      $Commit
  lemuroid-app/build.gradle.kts com mudanca nao commitada: $FileDirty
Nada foi escrito: o build.gradle.kts e o dist\ estao como estavam.
$todo
"@
}

function Assert-PublishVersionGate {
    <#
    .SYNOPSIS
    Aplica a trava: lanca com a mensagem completa quando Test-PublishVersionGate manda abortar.
    #>
    param(
        [Parameter(Mandatory = $true)][int]$TargetCode,
        [string]$TargetName = '',
        [Parameter(Mandatory = $true)][ValidateSet('Bump', 'NoBump', 'SkipBuild')][string]$Mode,
        [AllowNull()]$Announced = $null,
        [AllowNull()][AllowEmptyString()][string]$DistSha = $null,
        [Parameter(Mandatory = $true)][string]$AnnouncementUrl,
        [Parameter(Mandatory = $true)][string]$RepoRoot
    )
    $reason = Test-PublishVersionGate -TargetCode $TargetCode -Mode $Mode -Announced $Announced -DistSha $DistSha
    if ($null -eq $reason) { return }
    $state = Get-PublishCheckoutState -RepoRoot $RepoRoot
    throw (Format-PublishGateMessage -Reason $reason -Announced $Announced -AnnouncementUrl $AnnouncementUrl `
            -TargetCode $TargetCode -TargetName $TargetName -Mode $Mode -Commit $state.Commit -FileDirty $state.FileDirty)
}

function Get-ApkRetentionPlan {
    <#
    .SYNOPSIS
    Funcao pura: quais APKs versionados antigos podem sair do R2. Lanca se nao da para ter certeza.

    .DESCRIPTION
    Regra (docs/backlog/2026-12-01-retencao-apks-versionados-r2.md). So e apagado o objeto que:
      1. se chama exatamente retro-game-system-(arm64|armv7)-<numero>.apk;
      2. tem numero MENOR que o versionCode anunciado antes desta publicacao (Previous). "Anterior" e
         a que estava anunciada, nao o segundo maior numero: uma publicacao interrompida deixa um
         objeto que ninguem baixou, e ele tomaria o lugar da versao que os clientes usavam;
      3. nao e citado por nenhum version*.json da pasta (todos os canais usam a mesma pasta).
    Anuncio ausente, vazio, invalido ou sem URL de APK lanca, e quem chama nao apaga nada. O vazio
    importa: "rclone cat" de objeto inexistente sai com codigo 0 e saida vazia.

    Announcements: hashtable nome -> texto de cada version*.json.
    Devolve [PSCustomObject] @{ Delete = [string[]]; Reason = [string] }; Reason explica quando a
    limpeza nao se aplica (canal novo ou republicacao da mesma versao) e fica vazio nos outros casos.
    #>
    param(
        [Parameter(Mandatory = $true)][AllowEmptyCollection()][string[]]$RemoteNames,
        [Parameter(Mandatory = $true)][int]$CurrentCode,
        [AllowNull()]$Previous = $null,
        [Parameter(Mandatory = $true)][string]$AnnouncementName,
        [Parameter(Mandatory = $true)][hashtable]$Announcements
    )
    if ($null -eq $Previous) {
        return [PSCustomObject]@{ Delete = [string[]]@(); Reason = 'canal sem anuncio anterior' }
    }
    $previousCode = [int]$Previous.versionCode
    if ($previousCode -ge $CurrentCode) {
        return [PSCustomObject]@{
            Delete = [string[]]@()
            Reason = "republicacao da $CurrentCode (nao da para saber qual era a anterior); a proxima publicacao limpa"
        }
    }

    $announcementNames = @($RemoteNames | Where-Object { $_ -like 'version*.json' })
    if ($announcementNames -notcontains $AnnouncementName) {
        throw "$AnnouncementName nao aparece na listagem do R2."
    }
    $texts = @()
    foreach ($name in $announcementNames) {
        if (-not $Announcements.ContainsKey($name)) { throw "o anuncio $name nao foi lido." }
        $text = [string]$Announcements[$name]
        $parsed = ConvertFrom-AnnouncementJson -Content $text -Url $name
        if ($name -eq $AnnouncementName -and $parsed.versionCode -ne $CurrentCode) {
            throw "$name anuncia $($parsed.versionCode), esperado $CurrentCode (outra publicacao em andamento?)."
        }
        $json = $text.TrimStart([char]0xFEFF) | ConvertFrom-Json
        $urls = @([string]$json.apkUrl)
        if ($json.apkUrls) { $urls += @($json.apkUrls.PSObject.Properties | ForEach-Object { [string]$_.Value }) }
        if (@($urls | Where-Object { $_ -like '*.apk*' }).Count -eq 0) {
            throw "o anuncio $name nao tem URL de APK; nao da para saber o que ele usa."
        }
        $texts += $text
    }

    $delete = New-Object System.Collections.Generic.List[string]
    foreach ($name in $RemoteNames) {
        if ($name -cnotmatch '^retro-game-system-(?:arm64|armv7)-([0-9]{1,9})\.apk$') { continue }
        if ([int]$matches[1] -ge $previousCode) { continue }
        $cited = $false
        foreach ($text in $texts) {
            if ($text.IndexOf($name, [StringComparison]::OrdinalIgnoreCase) -ge 0) { $cited = $true; break }
        }
        if (-not $cited) { $delete.Add($name) }
    }
    return [PSCustomObject]@{ Delete = [string[]]$delete.ToArray(); Reason = '' }
}

function Get-PublishCommitReminder {
    <#
    .SYNOPSIS
    Funcao pura: linhas do lembrete de commit/tag/push do bump publicado.

    .DESCRIPTION
    O script nao commita o bump (a arvore do dono e compartilhada com outras sessoes); ele so diz o
    que falta. Demanda 2026-11-20-publicacao-manual-sem-commit-versao-duplicada: o bump da 268 ficou
    ~35 h sem commit e a proxima publicacao repetiu o numero.
    A tag publicado/<versao> e do Complete-PublishContract (demanda
    2026-12-10-build-and-upload-cumpre-o-contrato-de-publicacao): o lembrete so cobre o commit e o
    envio do bump.
    Devolve [PSCustomObject] @{ Pending = [bool]; Lines = [string[]] }.
    #>
    param(
        [Parameter(Mandatory = $true)][string]$VersionName,
        [AllowNull()][AllowEmptyString()][string]$Branch = '',
        [bool]$GradleDirty = $false
    )
    $lines = New-Object System.Collections.Generic.List[string]
    if (-not $GradleDirty) {
        $lines.Add("versao $VersionName ja commitada.")
        return [PSCustomObject]@{ Pending = $false; Lines = [string[]]$lines.ToArray() }
    }

    $b = if ($null -eq $Branch) { '' } else { $Branch.Trim() }
    if (-not $b -or $b -eq 'HEAD') {
        $lines.Add("AVISO: o checkout nao esta num branch (detached ou sem git); troque <branch> pelo branch de publicacao.")
        $b = '<branch>'
    }
    $lines.Add("Commite SO o build.gradle.kts (nunca git add -A: a arvore tem trabalho de outras sessoes):")
    $lines.Add("  git add lemuroid-app/build.gradle.kts")
    $lines.Add("  git commit -m `"chore(versao): publicado/$VersionName`"")
    $lines.Add("  git push origin $b")
    return [PSCustomObject]@{ Pending = $true; Lines = [string[]]$lines.ToArray() }
}

# --- Contrato de publicacao --------------------------------------------------------------------
# Demanda docs/manutencao/aberto/2026-12-10-build-and-upload-cumpre-o-contrato-de-publicacao (EARS-17
# do digitalstoregamesproject). Depois do anuncio no ar, nesta ordem:
#   1. tag anotada publicado/<versionName> no commit lido ANTES do build, enviada ao origin;
#   2. pipeline.py gerar --finalizacao (pipeline-global) e commit so do que o gerador mudou;
#   3. problemas_corrigidos.py --executar --gatilho lemuroid (tela whatsapp-problemas do DSG).
# A tag vai no HEAD de antes do build, sem commitar o bump (decisao do dono, 2026-12-10). Nada aqui
# lanca: a versao ja esta no ar, e falha vira AVISO.

$script:PublishBuildRecordSuffix = '.commit'

function Invoke-PublishGit {
    <#
    .SYNOPSIS
    Roda o git na raiz e devolve as linhas da saida; lanca se o codigo nao estiver em OkCodes.
    #>
    param(
        [Parameter(Mandatory = $true)][string]$RepoRoot,
        [Parameter(Mandatory = $true)][string[]]$GitArgs,
        [int[]]$OkCodes = @(0)
    )
    $savedEap = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'   # no 5.1, stderr de executavel nativo com Stop vira excecao
    $savedEnc = $null
    try { $savedEnc = [Console]::OutputEncoding; [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false) } catch { $savedEnc = $null }
    $savedLiteral = $env:GIT_LITERAL_PATHSPECS
    $savedPrompt = $env:GIT_TERMINAL_PROMPT
    try {
        $env:GIT_LITERAL_PATHSPECS = '1'
        $env:GIT_TERMINAL_PROMPT = '0'
        $out = & git -C $RepoRoot -c core.quotepath=false @GitArgs 2>&1
        $code = $LASTEXITCODE
    } finally {
        $env:GIT_LITERAL_PATHSPECS = $savedLiteral
        $env:GIT_TERMINAL_PROMPT = $savedPrompt
        if ($null -ne $savedEnc) { try { [Console]::OutputEncoding = $savedEnc } catch { } }
        $ErrorActionPreference = $savedEap
    }
    $stdout = @($out | Where-Object { $_ -isnot [System.Management.Automation.ErrorRecord] } | ForEach-Object { [string]$_ })
    $stderr = @($out | Where-Object { $_ -is [System.Management.Automation.ErrorRecord] } | ForEach-Object { [string]$_ })
    if ($OkCodes -notcontains $code) {
        $detail = (($stderr + $stdout) -join ' ').Trim()
        if ($detail.Length -gt 400) { $detail = $detail.Substring($detail.Length - 400) }
        throw "git $($GitArgs[0]) saiu $code`: $detail"
    }
    return $stdout
}

function Get-PublishBuildCommit {
    <#
    .SYNOPSIS
    Commit (sha completo) de onde o build vai sair, lido ANTES do build, e os arquivos sujos que entram no APK sem
    entrar na tag.

    .DESCRIPTION
    Devolve [PSCustomObject] @{ Commit; Dirty = [string[]]; Reason }. Commit $null quando nao ha git, quando RepoRoot
    nao e a raiz do repositorio (copia do script em outra pasta) ou quando o git falha; Reason diz por que. Dirty lista
    o que esta mudado e rastreado fora de docs/, sem o build.gradle.kts (o bump) e sem o ponteiro do lemuroid-cores.
    Nunca lanca.
    #>
    param([Parameter(Mandatory = $true)][string]$RepoRoot)
    $result = [PSCustomObject]@{ Commit = $null; Dirty = [string[]]@(); Reason = '' }
    if (-not (Get-Command git -ErrorAction SilentlyContinue)) { $result.Reason = 'git nao encontrado'; return $result }
    try {
        $top = @(Invoke-PublishGit -RepoRoot $RepoRoot -GitArgs @('rev-parse', '--show-toplevel'))
        $topFull = [IO.Path]::GetFullPath(([string]$top[0]).Trim()).TrimEnd('\', '/')
        $rootFull = [IO.Path]::GetFullPath($RepoRoot).TrimEnd('\', '/')
        if ($topFull -ne $rootFull) { $result.Reason = "$RepoRoot nao e a raiz de um repositorio git"; return $result }
        $head = @(Invoke-PublishGit -RepoRoot $RepoRoot -GitArgs @('rev-parse', 'HEAD'))
        $result.Commit = ([string]$head[0]).Trim()
        $status = @(Invoke-PublishGit -RepoRoot $RepoRoot -GitArgs @('status', '--porcelain', '--untracked-files=no'))
        $result.Dirty = [string[]]@($status | Where-Object { $_.Length -gt 3 } | ForEach-Object { $_.Substring(3) } |
            Where-Object { $_ -notlike 'docs/*' -and $_ -ne 'lemuroid-app/build.gradle.kts' -and $_ -ne 'lemuroid-cores' })
    } catch {
        $result.Commit = $null
        $result.Reason = $_.Exception.Message
    }
    return $result
}

function Save-PublishBuildRecord {
    <#
    .SYNOPSIS
    Grava <apk>.commit com "<commit> <sha256 do APK>": o -SkipBuild de depois sabe de que commit o APK saiu.
    #>
    param(
        [Parameter(Mandatory = $true)][string]$ApkPath,
        [Parameter(Mandatory = $true)][string]$Commit
    )
    $sha = (Get-FileHash -LiteralPath $ApkPath -Algorithm SHA256).Hash.ToLower()
    [IO.File]::WriteAllText("$ApkPath$($script:PublishBuildRecordSuffix)", "$Commit $sha`n", (New-Object System.Text.UTF8Encoding($false)))
}

function Read-PublishBuildRecord {
    <#
    .SYNOPSIS
    Commit gravado pelo build para este APK; $null se nao ha registro ou se o APK nao e mais o mesmo. Nunca lanca.
    #>
    param([Parameter(Mandatory = $true)][string]$ApkPath)
    try {
        $file = "$ApkPath$($script:PublishBuildRecordSuffix)"
        if (-not (Test-Path -LiteralPath $file) -or -not (Test-Path -LiteralPath $ApkPath)) { return $null }
        $parts = ([IO.File]::ReadAllText($file)).Trim() -split '\s+'
        if ($parts.Count -ne 2 -or $parts[0] -notmatch '^[0-9a-f]{40}$') { return $null }
        $sha = (Get-FileHash -LiteralPath $ApkPath -Algorithm SHA256).Hash.ToLower()
        if ($parts[1].ToLower() -ne $sha) { return $null }
        return $parts[0]
    } catch {
        return $null
    }
}

function ConvertFrom-PorcelainZ {
    <#
    .SYNOPSIS
    Linhas de "git status --porcelain -z --no-renames" -> hashtable caminho -> XY.
    #>
    param([AllowEmptyCollection()][string[]]$Lines)
    $map = @{}
    $text = (@($Lines) -join "`n")
    foreach ($item in ($text -split "`0")) {
        if ($item.Length -gt 3) { $map[$item.Substring(3)] = $item.Substring(0, 2) }
    }
    return $map
}

function Get-GeneratorChanges {
    <#
    .SYNOPSIS
    Funcao pura (porte de mudancas_do_gerador, contrato_publicacao.py do retrobatnew): o que commitar depois do
    gerador do pipeline.

    .DESCRIPTION
    Before/After: hashtable caminho -> XY do git status de docs/, antes e depois do gerador. So entra o que mudou de
    estado e o gerador escreve: docs/STATUS.md (se estava limpo), o README.md de uma demanda e os arquivos de uma
    demanda que ele moveu de pasta. Demanda que ja tinha mudanca sem commit fica fora inteira: e de outra sessao.
    Devolve [PSCustomObject] @{ Take = [string[]]; Skipped = [string[]]; Moved = hashtable id -> "velho -> novo" }.
    #>
    param(
        [Parameter(Mandatory = $true)][hashtable]$Before,
        [Parameter(Mandatory = $true)][hashtable]$After
    )
    $rx = '^docs/(bugs|features|manutencao)/([^/]+)/([^/]+)/(.+)$'
    $changed = @{}
    foreach ($k in $After.Keys) {
        if (-not $Before.ContainsKey($k) -or $Before[$k] -ne $After[$k]) { $changed[$k] = $After[$k] }
    }
    $dirtyDemands = @{}
    foreach ($k in $Before.Keys) { if ($k -match $rx) { $dirtyDemands["$($matches[1])/$($matches[3])"] = $true } }

    $left = @{}; $entered = @{}
    foreach ($k in $changed.Keys) {
        if ($k -match $rx) {
            $d = "$($matches[1])/$($matches[3])"
            $target = if ($changed[$k].Contains('D')) { $left } else { $entered }
            if (-not $target.ContainsKey($d)) { $target[$d] = @{} }
            $target[$d][$matches[2]] = $true
        }
    }
    $take = New-Object System.Collections.Generic.List[string]
    $skipped = @{}
    foreach ($k in ($changed.Keys | Sort-Object)) {
        if ($k -match $rx) {
            $d = "$($matches[1])/$($matches[3])"
            if ($dirtyDemands.ContainsKey($d)) { $skipped[$matches[3]] = $true }
            elseif ($left.ContainsKey($d) -or $matches[4] -eq 'README.md') { $take.Add($k) }
        } elseif ($k -eq 'docs/STATUS.md' -and -not $Before.ContainsKey($k)) {
            $take.Add($k)
        }
    }
    $moved = @{}
    foreach ($d in $left.Keys) {
        if ($dirtyDemands.ContainsKey($d)) { continue }
        $old = @($left[$d].Keys)
        $new = @()
        if ($entered.ContainsKey($d)) { $new = @($entered[$d].Keys | Where-Object { $old -notcontains $_ }) }
        if ($old.Count -eq 1 -and $new.Count -eq 1) { $moved[($d -split '/', 2)[1]] = "$($old[0]) -> $($new[0])" }
    }
    return [PSCustomObject]@{
        Take    = [string[]]$take.ToArray()
        Skipped = [string[]]@($skipped.Keys | Sort-Object)
        Moved   = $moved
    }
}

function Invoke-PublishPython {
    <#
    .SYNOPSIS
    Roda um script Python de outro repositorio; devolve @{ Code; Lines }. Lanca se o python nao roda.
    #>
    param(
        [Parameter(Mandatory = $true)][string]$Python,
        [Parameter(Mandatory = $true)][string[]]$ScriptArgs,
        [Parameter(Mandatory = $true)][string]$WorkDir
    )
    $savedEap = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    $savedEnc = $null
    try { $savedEnc = [Console]::OutputEncoding; [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false) } catch { $savedEnc = $null }
    $savedIo = $env:PYTHONIOENCODING
    Push-Location -LiteralPath $WorkDir
    try {
        $env:PYTHONIOENCODING = 'utf-8'
        $out = & $Python @ScriptArgs 2>&1
        $code = $LASTEXITCODE
    } finally {
        Pop-Location
        $env:PYTHONIOENCODING = $savedIo
        if ($null -ne $savedEnc) { try { [Console]::OutputEncoding = $savedEnc } catch { } }
        $ErrorActionPreference = $savedEap
    }
    return [PSCustomObject]@{ Code = $code; Lines = [string[]]@($out | ForEach-Object { [string]$_ }) }
}

function Complete-PublishContract {
    <#
    .SYNOPSIS
    Os tres passos do contrato de publicacao, depois do anuncio no ar. Nunca lanca.

    .DESCRIPTION
    Commit = sha completo de onde o APK saiu ($null = desconhecido: aviso e nada roda). Tag ja no mesmo commit (leve
    ou anotada) segue; noutro commit, aviso e os passos 2 e 3 nao rodam (tag publicada nunca se move). Push da tag
    que falha so avisa: a tag local basta para os passos 2 e 3. Os passos 2 e 3 sao independentes entre si.
    SkillsRoot e o $HOME\.claude\skills fixo (decisao do dono, 2026-12-10: sem configuracao por maquina); os testes
    o trocam.
    Devolve [PSCustomObject] @{ Tag; TagPushed; Generator; Problems } com 'ok', 'aviso' ou 'pulado' nos dois ultimos.
    #>
    param(
        [Parameter(Mandatory = $true)][string]$RepoRoot,
        [Parameter(Mandatory = $true)][string]$VersionName,
        [AllowNull()][AllowEmptyString()][string]$Commit,
        [string]$SkillsRoot = (Join-Path $HOME '.claude\skills'),
        [string]$Product = 'lemuroid',
        [string]$Python = 'python',
        [string]$Remote = 'origin'
    )
    $tag = "publicado/$VersionName"
    $r = [PSCustomObject]@{ Tag = $null; TagPushed = $false; Generator = 'pulado'; Problems = 'pulado' }
    $aviso = { param([string]$m) Write-Host "AVISO: $m" -ForegroundColor Yellow }

    # 1. Tag
    try {
        if (-not $Commit) { throw "nao se sabe de que commit saiu este APK (build de outra pasta, APK trocado ou sem o registro $($script:PublishBuildRecordSuffix))" }
        $existing = @(Invoke-PublishGit -RepoRoot $RepoRoot -GitArgs @('rev-parse', '-q', '--verify', "refs/tags/$tag^{commit}") -OkCodes @(0, 1))
        $existingSha = if ($existing.Count -gt 0) { ([string]$existing[0]).Trim() } else { '' }
        if ($existingSha -and $existingSha -ne $Commit) {
            throw "a tag $tag ja existe noutro commit ($($existingSha.Substring(0, 10))); tag publicada nunca se move"
        }
        if (-not $existingSha) {
            Invoke-PublishGit -RepoRoot $RepoRoot -GitArgs @('tag', '-a', $tag, '-m', "Retro Game System $VersionName publicado", $Commit) | Out-Null
            Write-Host "  tag $tag criada em $($Commit.Substring(0, 10))" -ForegroundColor Green
        } else {
            Write-Host "  tag $tag ja estava em $($Commit.Substring(0, 10))" -ForegroundColor Green
        }
        $r.Tag = $tag
    } catch {
        & $aviso "$($_.Exception.Message). Tag e problemas conhecidos nao foram atualizados."
        & $aviso "para refazer: git tag -a $tag <commit do build> -m `"Retro Game System $VersionName publicado`"; git push $Remote $tag; depois rode o problemas_corrigidos.py --executar --gatilho $Product"
        return $r
    }
    try {
        Invoke-PublishGit -RepoRoot $RepoRoot -GitArgs @('push', '-q', $Remote, "refs/tags/$tag") | Out-Null
        $r.TagPushed = $true
        Write-Host "  tag $tag enviada ao $Remote" -ForegroundColor Green
    } catch {
        & $aviso "a tag $tag nao foi enviada ($($_.Exception.Message)). Envie com: git push $Remote $tag"
    }

    # 2. Gerador do pipeline-global e commit so do que ele mudou
    try {
        $gen = Join-Path $SkillsRoot 'pipeline-global\scripts\pipeline.py'
        if (-not (Test-Path -LiteralPath $gen)) { throw "gerador do pipeline nao instalado nesta maquina ($gen)" }
        $statusArgs = @('status', '--porcelain', '-z', '--no-renames', '--untracked-files=all', '--', 'docs')
        $before = ConvertFrom-PorcelainZ (Invoke-PublishGit -RepoRoot $RepoRoot -GitArgs $statusArgs)
        $run = Invoke-PublishPython -Python $Python -ScriptArgs @($gen, 'gerar', '--finalizacao', '--projeto', $RepoRoot) -WorkDir $RepoRoot
        foreach ($line in $run.Lines) { if ($line.StartsWith('AVISO:')) { Write-Host "  $line" -ForegroundColor Yellow } }
        if ($run.Code -ne 0) {
            $tail = (($run.Lines | Select-Object -Last 6) -join ' ').Trim()
            throw "o gerador do pipeline saiu $($run.Code): $tail"
        }
        $after = ConvertFrom-PorcelainZ (Invoke-PublishGit -RepoRoot $RepoRoot -GitArgs $statusArgs)
        $ch = Get-GeneratorChanges -Before $before -After $after
        foreach ($id in ($ch.Moved.Keys | Sort-Object)) { Write-Host "  $id`: $($ch.Moved[$id])" -ForegroundColor Green }
        Write-Host "  $($ch.Moved.Count) demanda(s) mudaram de pasta" -ForegroundColor Green
        if ($ch.Skipped.Count -gt 0) {
            & $aviso "ja tinham mudanca de outra sessao e ficaram sem commit: $($ch.Skipped -join ', ')"
        }
        if ($ch.Take.Count -gt 0) {
            $new = @($ch.Take | Where-Object { $after[$_] -eq '??' })
            if ($new.Count -gt 0) { Invoke-PublishGit -RepoRoot $RepoRoot -GitArgs (@('add', '--') + $new) | Out-Null }
            $msg = "docs(bugs): gerador do motor apos a publicacao de $tag (build-and-upload.ps1)"
            Invoke-PublishGit -RepoRoot $RepoRoot -GitArgs (@('commit', '-q', '-m', $msg, '--') + $ch.Take) | Out-Null
            Write-Host "  commit de docs: $($ch.Take.Count) caminho(s); envie com o ramo (git push $Remote <ramo>)" -ForegroundColor Green
        }
        $r.Generator = 'ok'
    } catch {
        $r.Generator = 'aviso'
        & $aviso "demandas publicadas (gerador do pipeline): $($_.Exception.Message)"
    }

    # 3. Problemas conhecidos do DSG
    try {
        $ver = Join-Path $SkillsRoot 'problemas-corrigidos\scripts\problemas_corrigidos.py'
        if (-not (Test-Path -LiteralPath $ver)) {
            throw "verificacao nao instalada nesta maquina ($ver): rode o scripts/bootstrap-maquina.ps1 do retrobatnew"
        }
        $run = Invoke-PublishPython -Python $Python -ScriptArgs @($ver, '--executar', '--gatilho', $Product) -WorkDir $RepoRoot
        foreach ($line in $run.Lines) { Write-Host "  $line" }
        if ($run.Code -ne 0) { throw "saiu com codigo $($run.Code)" }
        $r.Problems = 'ok'
    } catch {
        $r.Problems = 'aviso'
        & $aviso "verificacao dos problemas conhecidos: $($_.Exception.Message)"
    }
    return $r
}
