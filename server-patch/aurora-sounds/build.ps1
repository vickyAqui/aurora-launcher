$ErrorActionPreference = 'Stop'

$project = Split-Path -Parent $MyInvocation.MyCommand.Path
$temp = Join-Path $env:TEMP 'aurora-sounds-build'
$api = 'C:\Users\galax\AppData\Local\Temp\opencode\spigot-api-1.20.1-shaded.jar'

$javacOnPath = Get-Command javac -ErrorAction SilentlyContinue
$jdkBin = if ($javacOnPath) {
  Split-Path $javacOnPath.Source
} elseif ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\javac.exe'))) {
  Join-Path $env:JAVA_HOME 'bin'
} else {
  'C:\Users\galax\AppData\Local\Temp\opencode\jdk17\jdk-17.0.21+9\bin'
}
$javac = Join-Path $jdkBin 'javac.exe'
$jarTool = Join-Path $jdkBin 'jar.exe'

if (-not (Test-Path $javac)) {
  throw "JDK 17 nao encontrado em $javac"
}
if (-not (Test-Path $api)) {
  throw "Spigot API nao encontrado em $api"
}

if (Test-Path $temp) { Remove-Item $temp -Recurse -Force }
New-Item -ItemType Directory -Path (Join-Path $temp 'classes') | Out-Null

& $javac -encoding UTF-8 -cp $api -d (Join-Path $temp 'classes') `
  (Join-Path $project 'src\com\aurorasounds\AuroraSounds.java')
if ($LASTEXITCODE -ne 0) { throw 'javac falhou' }

$jar = Join-Path $project 'aurora-sounds-1.0.0.jar'
if (Test-Path $jar) { Remove-Item $jar -Force }

& $jarTool --create --file $jar `
  -C (Join-Path $temp 'classes') . `
  -C $project 'plugin.yml' `
  -C $project 'config.yml'
if ($LASTEXITCODE -ne 0) { throw 'jar falhou' }

Get-Item $jar | Select-Object FullName, Length
