<#
.SYNOPSIS
Testa o Complete-PublishContract (publish-guard.ps1) num repositorio git temporario, com origin descartavel e
gerador do pipeline e verificacao do DSG falsos.
.DESCRIPTION
Demanda docs/manutencao/aberto/2026-12-10-build-and-upload-cumpre-o-contrato-de-publicacao. Nada aqui fala com o
GitHub nem com o DSG: o origin e um repositorio --bare em %TEMP% e os dois scripts Python sao falsos, num
SkillsRoot temporario. As variaveis GIT_* do processo sao limpas antes (dentro de um hook do git elas apontariam
para o repositorio real).

Casos: sucesso completo (tag anotada no commit de ANTES do build, nao no HEAD; tag enviada; commit so do que o
gerador mudou; trabalho de outra sessao intocado), tag leve ja no mesmo commit, tag noutro commit (nao move, passos
2 e 3 nao rodam), commit desconhecido, skills ausentes, gerador e verificacao que falham, push que falha. Em todos:
o gancho nunca lanca.
.EXAMPLE
powershell -NoProfile -File tests/test-contrato-publicacao.ps1
#>
$ErrorActionPreference = 'Stop'
$repoRoot = [IO.Path]::GetFullPath("$PSScriptRoot/..")
. (Join-Path $repoRoot 'publish-guard.ps1')

foreach ($v in @(Get-ChildItem Env: | Where-Object { $_.Name -like 'GIT_*' })) { Remove-Item -LiteralPath "Env:$($v.Name)" }

$script:passed = 0
function Fail([string]$Name, [string]$Detail) {
    Write-Host "FALHOU: $Name" -ForegroundColor Red
    Write-Host "  $Detail" -ForegroundColor Red
    exit 1
}
function Assert-True([string]$Name, [bool]$Condition, [string]$Detail = '') {
    if (-not $Condition) { Fail $Name $Detail }
    $script:passed++
    Write-Host "ok   $Name" -ForegroundColor Green
}

function Invoke-G([string]$Repo) {
    $saved = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try { $out = & git -C $Repo @args 2>$null } finally { $ErrorActionPreference = $saved }
    if ($LASTEXITCODE -ne 0) { throw "git $($args -join ' ') saiu $LASTEXITCODE em $Repo" }
    return $out
}
function Write-Text([string]$Path, [string]$Text) {
    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $Path) | Out-Null
    [IO.File]::WriteAllText($Path, $Text, (New-Object System.Text.UTF8Encoding($false)))
}

$base = Join-Path ([IO.Path]::GetTempPath()) "lemuroid-contrato-$([guid]::NewGuid().ToString('N').Substring(0, 8))"
New-Item -ItemType Directory -Path $base | Out-Null

# Skills falsas: o gerador move docs/bugs/testado/d1 para no-ar/, reescreve o README da d2 (suja de outra sessao)
# e o docs/STATUS.md; os dois registram os argumentos em $env:FAKE_LOG e saem com o codigo pedido.
$skills = Join-Path $base 'skills'
Write-Text (Join-Path $skills 'pipeline-global\scripts\pipeline.py') @'
import os, sys, shutil, pathlib
with open(os.environ["FAKE_LOG"], "a", encoding="utf-8") as f:
    f.write("gerador " + " ".join(sys.argv[1:]) + "\n")
raiz = pathlib.Path(sys.argv[sys.argv.index("--projeto") + 1])
src = raiz / "docs/bugs/testado/d1"
if src.exists():
    dst = raiz / "docs/bugs/no-ar/d1"
    dst.parent.mkdir(parents=True, exist_ok=True)
    shutil.move(str(src), str(dst))
    (dst / "README.md").write_text("no-ar\n", encoding="utf-8")
(raiz / "docs/bugs/aberto/d2/README.md").write_text("gerado de novo\n", encoding="utf-8")
(raiz / "docs/STATUS.md").write_text("status novo\n", encoding="utf-8")
print("AVISO: aviso do gerador falso")
sys.exit(int(os.environ.get("FAKE_GEN_EXIT", "0")))
'@
Write-Text (Join-Path $skills 'problemas-corrigidos\scripts\problemas_corrigidos.py') @'
import os, sys
with open(os.environ["FAKE_LOG"], "a", encoding="utf-8") as f:
    f.write("problemas " + " ".join(sys.argv[1:]) + "\n")
print("resumo da verificacao falsa")
sys.exit(int(os.environ.get("FAKE_PROB_EXIT", "0")))
'@
$noSkills = Join-Path $base 'sem-skills'
New-Item -ItemType Directory -Path $noSkills | Out-Null

# Repositorio novo: c1 (o commit do build) e c2 (commit de outra sessao durante o build). Origin --bare.
# Trabalho de outra sessao: src/a.kt mudado, src/staged.kt no indice, docs da d2 mudado.
function New-TestRepo([string]$Name) {
    $repo = Join-Path $base $Name
    $origin = Join-Path $base "$Name-origin.git"
    Invoke-G $base init -q --bare $origin | Out-Null
    Invoke-G $base init -q $repo | Out-Null
    Invoke-G $repo config user.name teste | Out-Null
    Invoke-G $repo config user.email teste@example.invalid | Out-Null
    Invoke-G $repo config core.autocrlf false | Out-Null
    Invoke-G $repo remote add origin $origin | Out-Null
    Write-Text "$repo\src\a.kt" "a`n"
    Write-Text "$repo\src\staged.kt" "s`n"
    Write-Text "$repo\docs\STATUS.md" "status`n"
    Write-Text "$repo\docs\bugs\testado\d1\d1.md" "d1`n"
    Write-Text "$repo\docs\bugs\testado\d1\README.md" "testado`n"
    Write-Text "$repo\docs\bugs\aberto\d2\d2.md" "d2`n"
    Write-Text "$repo\docs\bugs\aberto\d2\README.md" "aberto`n"
    Invoke-G $repo add -A | Out-Null
    Invoke-G $repo commit -q -m c1 | Out-Null
    $c1 = ([string](Invoke-G $repo rev-parse HEAD)).Trim()
    Write-Text "$repo\src\b.kt" "b`n"
    Invoke-G $repo add -- src/b.kt | Out-Null
    Invoke-G $repo commit -q -m c2 | Out-Null
    Write-Text "$repo\src\a.kt" "a mudado`n"
    Write-Text "$repo\src\staged.kt" "s mudado`n"
    Invoke-G $repo add -- src/staged.kt | Out-Null
    Write-Text "$repo\docs\bugs\aberto\d2\d2.md" "d2 de outra sessao`n"
    return [PSCustomObject]@{ Repo = $repo; Origin = $origin; C1 = $c1 }
}

function Invoke-Contract($R, [string]$Commit, [string]$Skills = $skills, [string]$GenExit = '0', [string]$ProbExit = '0') {
    $log = Join-Path $base "log-$([guid]::NewGuid().ToString('N').Substring(0, 6)).txt"
    $env:FAKE_LOG = $log; $env:FAKE_GEN_EXIT = $GenExit; $env:FAKE_PROB_EXIT = $ProbExit
    $threw = $null
    $res = $null
    try {
        $res = Complete-PublishContract -RepoRoot $R.Repo -VersionName '9.9.9' -Commit $Commit -SkillsRoot $Skills 6>&1 |
            Where-Object { $_ -isnot [System.Management.Automation.InformationRecord] }
    } catch { $threw = $_.Exception.Message }
    $lines = if (Test-Path -LiteralPath $log) { @(Get-Content -LiteralPath $log) } else { @() }
    return [PSCustomObject]@{ Result = $res; Threw = $threw; Log = $lines }
}

function Get-TagCommit($R) {
    $saved = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    try { $o = & git -C $R.Repo rev-parse -q --verify 'refs/tags/publicado/9.9.9^{commit}' 2>$null } finally { $ErrorActionPreference = $saved }
    if ($LASTEXITCODE -ne 0) { return '' }
    return ([string]$o).Trim()
}

try {
    Write-Host '--- sucesso completo ---'
    $R = New-TestRepo 'sucesso'
    $headAntes = ([string](Invoke-G $R.Repo rev-parse HEAD)).Trim()
    $x = Invoke-Contract $R $R.C1
    Assert-True 'nao lanca' ($null -eq $x.Threw) $x.Threw
    Assert-True 'tag no commit de antes do build (c1), nao no HEAD' ((Get-TagCommit $R) -eq $R.C1) "tag em $(Get-TagCommit $R), c1 $($R.C1)"
    Assert-True 'tag anotada' (([string](Invoke-G $R.Repo cat-file -t refs/tags/publicado/9.9.9)).Trim() -eq 'tag') ''
    $remota = [string](Invoke-G $R.Repo ls-remote --tags origin 'publicado/9.9.9')
    Assert-True 'tag enviada ao origin' ($remota -like '*refs/tags/publicado/9.9.9*') $remota
    Assert-True 'resultado: tag enviada, gerador e verificacao ok' ($x.Result.TagPushed -and $x.Result.Generator -eq 'ok' -and $x.Result.Problems -eq 'ok') ($x.Result | ConvertTo-Json -Compress)
    $logTxt = $x.Log -join "`n"
    Assert-True 'gerador chamado com gerar --finalizacao --projeto <raiz>' ($logTxt -like "*gerador gerar --finalizacao --projeto $($R.Repo)*") $logTxt
    Assert-True 'verificacao chamada com --executar --gatilho lemuroid' ($logTxt -like '*problemas --executar --gatilho lemuroid*') $logTxt
    Assert-True 'gerador antes da verificacao' ($x.Log.Count -eq 2 -and $x.Log[0] -like 'gerador*' -and $x.Log[1] -like 'problemas*') $logTxt
    $novos = @(Invoke-G $R.Repo rev-list "$headAntes..HEAD")
    Assert-True 'um commit novo (o de docs)' ($novos.Count -eq 1) "commits novos: $($novos.Count)"
    $noCommit = @(Invoke-G $R.Repo show --name-only --no-renames --format= HEAD | Where-Object { $_ } | Sort-Object)
    $esperado = @('docs/STATUS.md', 'docs/bugs/no-ar/d1/README.md', 'docs/bugs/no-ar/d1/d1.md', 'docs/bugs/testado/d1/README.md', 'docs/bugs/testado/d1/d1.md') | Sort-Object
    Assert-True 'commit leva so a demanda movida e o STATUS' (($noCommit -join ',') -ceq ($esperado -join ',')) ($noCommit -join ', ')
    $status = @(Invoke-G $R.Repo status --porcelain)
    Assert-True 'src/a.kt de outra sessao continua mudado' ($status -contains ' M src/a.kt') ($status -join ' | ')
    Assert-True 'src/staged.kt de outra sessao continua no indice' ($status -contains 'M  src/staged.kt') ($status -join ' | ')
    Assert-True 'd2 (suja de outra sessao) fica sem commit' (($status -contains ' M docs/bugs/aberto/d2/d2.md') -and ($status -contains ' M docs/bugs/aberto/d2/README.md')) ($status -join ' | ')
    Assert-True 'commit de docs nao enviado (vai com o ramo)' (-not ([string](Invoke-G $R.Repo ls-remote origin)).Contains($novos[0])) ''

    Write-Host '--- tag leve ja no mesmo commit ---'
    $R = New-TestRepo 'leve'
    Invoke-G $R.Repo tag publicado/9.9.9 $R.C1 | Out-Null
    $x = Invoke-Contract $R $R.C1
    Assert-True 'segue: tag continua leve e no mesmo commit' (($null -eq $x.Threw) -and (Get-TagCommit $R) -eq $R.C1 -and ([string](Invoke-G $R.Repo cat-file -t refs/tags/publicado/9.9.9)).Trim() -eq 'commit') "$($x.Threw)"
    Assert-True 'passos 2 e 3 rodam' ($x.Log.Count -eq 2 -and $x.Result.Generator -eq 'ok' -and $x.Result.Problems -eq 'ok') ($x.Log -join ' | ')

    Write-Host '--- tag noutro commit ---'
    $R = New-TestRepo 'outro'
    $c2 = ([string](Invoke-G $R.Repo rev-parse HEAD)).Trim()
    Invoke-G $R.Repo tag -a publicado/9.9.9 -m x $c2 | Out-Null
    $x = Invoke-Contract $R $R.C1
    Assert-True 'nao lanca e nao move a tag' (($null -eq $x.Threw) -and (Get-TagCommit $R) -eq $c2) "$($x.Threw) tag em $(Get-TagCommit $R)"
    Assert-True 'passos 2 e 3 nao rodam' ($x.Log.Count -eq 0 -and $null -eq $x.Result.Tag -and $x.Result.Generator -eq 'pulado' -and $x.Result.Problems -eq 'pulado') ($x.Log -join ' | ')
    Assert-True 'nada enviado ao origin' (-not ([string](Invoke-G $R.Repo ls-remote --tags origin))) ''

    Write-Host '--- commit desconhecido ---'
    $R = New-TestRepo 'semcommit'
    $x = Invoke-Contract $R $null
    Assert-True 'sem tag e sem passos 2 e 3' (($null -eq $x.Threw) -and -not (Get-TagCommit $R) -and $x.Log.Count -eq 0) "$($x.Threw) $($x.Log -join ' | ')"

    Write-Host '--- skills ausentes ---'
    $R = New-TestRepo 'semskills'
    $x = Invoke-Contract $R $R.C1 -Skills $noSkills
    Assert-True 'tag sai; gerador e verificacao viram aviso' (($null -eq $x.Threw) -and (Get-TagCommit $R) -eq $R.C1 -and $x.Result.Generator -eq 'aviso' -and $x.Result.Problems -eq 'aviso') "$($x.Threw) $($x.Result | ConvertTo-Json -Compress)"

    Write-Host '--- gerador falha ---'
    $R = New-TestRepo 'genfalha'
    $headAntes = ([string](Invoke-G $R.Repo rev-parse HEAD)).Trim()
    $x = Invoke-Contract $R $R.C1 -GenExit '2'
    Assert-True 'gerador aviso, verificacao roda mesmo assim' (($null -eq $x.Threw) -and $x.Result.Generator -eq 'aviso' -and $x.Result.Problems -eq 'ok') "$($x.Threw) $($x.Result | ConvertTo-Json -Compress)"
    Assert-True 'gerador que falha nao gera commit' ((([string](Invoke-G $R.Repo rev-parse HEAD)).Trim()) -eq $headAntes) ''

    Write-Host '--- verificacao falha ---'
    $R = New-TestRepo 'probfalha'
    $x = Invoke-Contract $R $R.C1 -ProbExit '3'
    Assert-True 'verificacao vira aviso, sem lancar' (($null -eq $x.Threw) -and $x.Result.Problems -eq 'aviso' -and $x.Result.Generator -eq 'ok') "$($x.Threw) $($x.Result | ConvertTo-Json -Compress)"

    Write-Host '--- push falha ---'
    $R = New-TestRepo 'semorigin'
    Remove-Item -LiteralPath $R.Origin -Recurse -Force
    $x = Invoke-Contract $R $R.C1
    Assert-True 'tag local fica, push vira aviso, passos 2 e 3 rodam' (($null -eq $x.Threw) -and (Get-TagCommit $R) -eq $R.C1 -and -not $x.Result.TagPushed -and $x.Result.Generator -eq 'ok' -and $x.Result.Problems -eq 'ok') "$($x.Threw) $($x.Result | ConvertTo-Json -Compress)"

    Write-Host '--- Get-PublishBuildCommit e registro do build ---'
    $R = New-TestRepo 'buildcommit'
    $bc = Get-PublishBuildCommit -RepoRoot $R.Repo
    $headR = ([string](Invoke-G $R.Repo rev-parse HEAD)).Trim()
    Assert-True 'commit = HEAD completo' ($bc.Commit -eq $headR) "$($bc.Commit) x $headR"
    Assert-True 'lista o codigo sujo, sem docs/' ((@($bc.Dirty) -contains 'src/a.kt') -and (@($bc.Dirty) -contains 'src/staged.kt') -and -not (@($bc.Dirty) | Where-Object { $_ -like 'docs/*' })) ($bc.Dirty -join ', ')
    $sub = Join-Path $R.Repo 'src'
    Assert-True 'pasta que nao e a raiz: commit desconhecido' ($null -eq (Get-PublishBuildCommit -RepoRoot $sub).Commit) ''
    $fora = Join-Path $base 'fora-do-git'
    New-Item -ItemType Directory -Path $fora | Out-Null
    Assert-True 'fora do git: commit desconhecido' ($null -eq (Get-PublishBuildCommit -RepoRoot $fora).Commit) ''
    $apk = Join-Path $base 'x.apk'
    [IO.File]::WriteAllBytes($apk, [byte[]](1, 2, 3))
    Assert-True 'sem registro: $null' ($null -eq (Read-PublishBuildRecord -ApkPath $apk)) ''
    Save-PublishBuildRecord -ApkPath $apk -Commit $headR
    Assert-True 'registro devolve o commit do mesmo APK' ((Read-PublishBuildRecord -ApkPath $apk) -eq $headR) ''
    [IO.File]::WriteAllBytes($apk, [byte[]](9, 9))
    Assert-True 'APK trocado: $null' ($null -eq (Read-PublishBuildRecord -ApkPath $apk)) ''
} finally {
    Remove-Item Env:FAKE_LOG, Env:FAKE_GEN_EXIT, Env:FAKE_PROB_EXIT -ErrorAction SilentlyContinue
    Remove-Item -LiteralPath $base -Recurse -Force -ErrorAction SilentlyContinue
}

Write-Host ""
Write-Host "Todos os $($script:passed) casos passaram." -ForegroundColor Green
exit 0
