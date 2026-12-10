$ErrorActionPreference = 'Continue'

# Smoke test separado do launcher: usa a instancia AuroraBooksTest
# (Scholar + Aurora Books em producao, mappings SRG), nao o runClient.
# O runClient quebra no mixin do proprio Scholar em ambiente dev (official
# mappings), antes mesmo de o Aurora Books carregar. Nada aqui toca o
# modpack/launcher/servidor, e o encerramento atinge somente o processo
# java da instancia de teste (brand aurora-books-test).
$testDir = 'C:\Users\galax\Desktop\AuroraBooksTest'
$env:AURORA_BOOKS_SELFTEST = '1'
$log = Join-Path $testDir 'logs\latest.log'
Remove-Item $log -ErrorAction SilentlyContinue

$p = Start-Process -FilePath 'python' -ArgumentList 'launch.py' -WorkingDirectory $testDir -PassThru -NoNewWindow `
    -RedirectStandardOutput (Join-Path $testDir 'logs\selftest.out') `
    -RedirectStandardError (Join-Path $testDir 'logs\selftest.err')

$deadline = (Get-Date).AddMinutes(4)
$found = $false
while ((Get-Date) -lt $deadline) {
    Start-Sleep -Seconds 5
    if (Test-Path $log) {
        $content = Get-Content $log -Raw -ErrorAction SilentlyContinue
        if ($content -match '\[selftest\] (done|.*failed)') { $found = $true; break }
        if ($content -match 'Mixin apply failed') { $found = $true; break }
    }
    if ($p.HasExited) { break }
}
Start-Sleep -Seconds 4

Get-CimInstance Win32_Process |
    Where-Object { $_.Name -eq 'java.exe' -and $_.CommandLine -like '*aurora-books-test*' -and $_.ProcessId -ne $PID } |
    ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
if (-not $p.HasExited) { Stop-Process -Id $p.Id -Force -ErrorAction SilentlyContinue }

Write-Output "SELFTEST_FOUND=$found"
if (Test-Path $log) {
    Write-Output '--- selftest/mixin/error lines ---'
    Get-Content $log | Select-String -Pattern '\[selftest\]|Mixin apply failed|MixinApplyError|InvalidMixinException|Caused by' | Select-Object -First 100 | ForEach-Object { $_.Line }
}
$err = Join-Path $testDir 'logs\selftest.err'
if (Test-Path $err) {
    Write-Output '--- stderr tail ---'
    Get-Content $err -Tail 30
}
