$ErrorActionPreference = 'Continue'
$env:JAVA_HOME = 'C:\Users\galax\AppData\Local\Temp\opencode\jdk17\jdk-17.0.21+9'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$env:AURORA_BOOKS_SELFTEST = '1'
$log = 'run\logs\latest.log'
Remove-Item $log -ErrorAction SilentlyContinue
$p = Start-Process -FilePath '.\gradlew.bat' -ArgumentList 'runClient','--no-daemon' -PassThru -NoNewWindow -RedirectStandardOutput 'run\selftest.out' -RedirectStandardError 'run\selftest.err'
$deadline = (Get-Date).AddMinutes(9)
$found = $false
while ((Get-Date) -lt $deadline) {
    Start-Sleep -Seconds 5
    if (Test-Path $log) {
        $content = Get-Content $log -Raw
        if ($content -match '\[selftest\] (loaded|failed)') { $found = $true; break }
        if ($content -match 'Mixin apply failed') { $found = $true; break }
    }
    if ($p.HasExited) { break }
}
Start-Sleep -Seconds 4
Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -match 'forgeclient' -or $_.CommandLine -match 'net.minecraftforge' } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
if (-not $p.HasExited) { Stop-Process -Id $p.Id -Force -ErrorAction SilentlyContinue }
Write-Output "SELFTEST_FOUND=$found"
if (Test-Path $log) {
    Write-Output '--- selftest/mixin/error lines ---'
    Get-Content $log | Select-String -Pattern '\[selftest\]|Mixin apply failed|MixinApplyError|InvalidMixinException|Caused by' | Select-Object -First 100 | ForEach-Object { $_.Line }
}
if (Test-Path 'run\selftest.err') {
    Write-Output '--- stderr tail ---'
    Get-Content 'run\selftest.err' -Tail 30
}
